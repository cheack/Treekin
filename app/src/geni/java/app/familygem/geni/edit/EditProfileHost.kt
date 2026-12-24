package app.familygem.geni.edit

import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.ViewModelProvider
import app.familygem.Global
import app.familygem.PersonEditorActivity
import app.familygem.U
import app.familygem.constant.Extra
import app.familygem.constant.Gender
import app.familygem.constant.Relation
import app.familygem.geni.Geni
import app.familygem.geni.GeniFacts
import app.familygem.geni.GeniLocations
import app.familygem.geni.R
import app.familygem.geni.map.GeniMapper
import app.familygem.geni.map.LocationParts
import app.familygem.geni.map.ProfileFields
import app.familygem.geni.ui.ScreenHost
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.util.FamilyUtil
import app.familygem.util.TreeUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Person
import timber.log.Timber

/**
 * Puts the Compose Edit profile screen in [PersonEditorActivity] for a person of a Geni tree (one GENI-HOOK at the start of `onCreate`).
 * The activity keeps its entry points and extras: [Extra.PERSON_ID] (the person, or with [Extra.RELATION] the pivot of a new relative),
 * [Extra.FAMILY_ID], [Extra.RELATION], [Extra.FROM_FAMILY], [Extra.DESTINATION] and [EXTRA_DEAD]. Saving writes the draft once and ends
 * with the same `TreeUtil.save(true, modifications)` as upstream's form; Close and Back discard it. A tree that is not a Geni tree gets the
 * form only from [open] ([EXTRA_ANY_TREE], see [ProfileDraft.local]); its other entry points keep upstream's form.
 */
object EditProfileHost {

    /** Opens the form with Deceased switched on, in the form only: nothing is saved until Save. */
    const val EXTRA_DEAD = "app.familygem.geni.dead"

    /** Opens the form for a person of any tree, not only a Geni tree: the profile's Edit and relatives. */
    const val EXTRA_ANY_TREE = "app.familygem.geni.anyTree"

    /** Edit profile of an existing person, from the profile's Edit button. */
    @JvmStatic
    fun open(context: android.content.Context, personId: String) {
        context.startActivity(android.content.Intent(context, PersonEditorActivity::class.java)
            .putExtra(Extra.PERSON_ID, personId).putExtra(EXTRA_ANY_TREE, true))
    }

    /** True when the activity now shows the Compose form; false leaves upstream's form. */
    @JvmStatic
    fun attach(activity: PersonEditorActivity): Boolean {
        if (!GeniFacts.isGeniTree() && !activity.intent.getBooleanExtra(EXTRA_ANY_TREE, false)) return false
        val model = ViewModelProvider(activity)[EditProfileViewModel::class.java]
        val view = ComposeView(activity)
        activity.setContentView(view)
        // The form pads itself for the keyboard (safe drawing insets): the window must resize, not pan the header out of sight
        @Suppress("DEPRECATION")
        activity.window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val host = Host(activity, model)
        activity.onBackPressedDispatcher.addCallback(activity, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = host.back()
        })
        ScreenHost.setContent(view) {
            CompositionLocalProvider(LocalContentColor provides TreekinTheme.colors.onBackground) {
                EditProfileScreen(model, host.title(), host, host.subtitle())
            }
        }
        // The GEDCOM may be still loading after a restart of the process: the form is filled once it is there
        if (TreeUtil.isGlobalGedcomOk { host.fill() }) host.fill()
        return true
    }

    private class Host(val activity: PersonEditorActivity, val model: EditProfileViewModel) : EditProfileActions {
        private val intent = activity.intent
        private val personId: String? = intent.getStringExtra(Extra.PERSON_ID)
        private val familyId: String? = intent.getStringExtra(Extra.FAMILY_ID)
        private val relation = intent.getSerializableExtra(Extra.RELATION) as Relation?
        private val fromFamily = intent.getBooleanExtra(Extra.FROM_FAMILY, false)
        private val creating get() = personId == null || relation != null
        /** Not a Geni tree: no Geni version is looked up, nothing Geni's is written. */
        private val local = !GeniFacts.isGeniTree()

        /** Geni's last version of [id] and whether it is unreadable; nothing for a local tree. */
        private fun lookup(id: String) = if (local) GeniLocations.Lookup(false, null) else GeniLocations.lookup(activity, id)

        /** The names in the title come from the tree, which a restored form shows before. */
        private var treeLoaded by mutableStateOf(Global.gc != null)

        /** The person being edited; a new one is made fresh for each Save, so a refused or failed Save leaves nothing behind. */
        private fun existing(): Person? = if (creating) null else Global.gc?.getPerson(personId)

        /** "Add a child" and the like for a new relative, "Add a person" for a new one alone, else "Edit <name>". */
        fun title(): String = activity.getString(R.string.geni_edit_title).let { generic ->
            if (creating) return activity.getString(
                when (relation) {
                    Relation.CHILD -> R.string.geni_family_add_child
                    Relation.PARENT -> R.string.geni_family_add_parent
                    Relation.PARTNER -> R.string.geni_family_add_partner
                    Relation.SIBLING -> R.string.geni_edit_add_sibling
                    else -> R.string.geni_edit_add_person
                }
            )
            val person = existing().takeIf { treeLoaded } ?: return generic
            runCatching { activity.getString(R.string.geni_edit_title_of, U.properName(person)) }.getOrDefault(generic)
        }

        /** "of Nikolai and Anna" under the title of a relative added to a family, "of Anna" for one added to a person. */
        fun subtitle(): String? {
            val gedcom = Global.gc.takeIf { treeLoaded } ?: return null
            if (relation == null) return null
            fun given(person: Person) = person.names.orEmpty().firstOrNull()?.let { it.given ?: it.value?.substringBefore('/') }?.trim()?.takeIf { it.isNotEmpty() } ?: U.properName(person)
            val people: List<Person> = if (fromFamily) gedcom.getFamily(familyId)?.let { it.getHusbands(gedcom) + it.getWives(gedcom) }.orEmpty()
            else listOfNotNull(personId?.let { gedcom.getPerson(it) })
            val names = people.map(::given).filter { it.isNotBlank() }
            val who = when (names.size) {
                0 -> return null
                1 -> names[0]
                else -> activity.getString(R.string.geni_family_and, names[0], names[1])
            }
            return activity.getString(R.string.geni_edit_add_of, who)
        }

        fun fill() {
            val gedcom = Global.gc ?: return
            treeLoaded = true
            if (activity.isFinishing || model.state != null) return
            val person = existing() ?: Person()
            if (!creating && existing() == null) {
                activity.finish() // The person is gone (deleted meanwhile)
                return
            }
            val newRelative = creating && (relation != null || fromFamily)
            val start = ProfileDraft.Companion.Start(
                lookup = if (creating) GeniLocations.Lookup(false, null) else lookup(person.id),
                surname = if (relation != null) proposedSurname(gedcom) else null,
                newRelative = newRelative,
                lineageOffered = creating && (relation == Relation.CHILD || relation == Relation.SIBLING),
                dead = intent.getBooleanExtra(EXTRA_DEAD, false),
                local = local
            )
            model.state = EditState(ProfileDraft.of(person, start))
        }

        /** Upstream's surname for a new relative: a sibling's, or a child's father's. */
        private fun proposedSurname(gedcom: org.folg.gedcom.model.Gedcom): String? {
            // A child added from a family card comes with the family alone, without a pivot person
            if (relation == Relation.CHILD && fromFamily) {
                val family: Family? = gedcom.getFamily(familyId)
                return family?.getHusbands(gedcom)?.firstOrNull()?.let { U.surname(it) } ?: family?.getChildren(gedcom)?.firstOrNull()?.let { U.surname(it) }
            }
            val pivot = personId?.let { gedcom.getPerson(it) } ?: return null
            return when (relation) {
                Relation.SIBLING -> U.surname(pivot)
                Relation.CHILD -> if (Gender.isMale(pivot)) U.surname(pivot)
                else familyId?.let { gedcom.getFamily(it) }?.getHusbands(gedcom)?.firstOrNull()?.let { U.surname(it) }
                else -> null
            }
        }

        fun back() {
            val state = model.state
            if (state != null && (state.locale != null || state.event != null || state.pickingLocale)) model.closeChild() else close()
        }

        override fun close() {
            activity.finish()
        }

        override fun applyEvent(): Boolean {
            val state = model.state ?: return true
            val event = state.event ?: return true
            if (event.tag == ProfileDraft.DEATH && !state.draft.dead) return model.applyEvent(emptySet())
            val (location, legacy) = current(event.tag)
            return model.applyEvent(event.errors(location, legacy))
        }

        /** The location the person's fact has now, and whether its parts are unknown (linked, version unreadable, no parts stored). */
        private fun current(tag: String): Pair<LocationParts, Boolean> {
            val draft = model.state?.draft
            val fact = existing()?.eventsFacts.orEmpty().firstOrNull { it.tag == tag }
            val lookup = existing()?.let { lookup(it.id) }
            val baseline = lookup?.snapshot?.let { ProfileFields.ofSnapshot(it) }?.event(tag)
            val legacy = (draft?.unavailable == true || lookup?.unavailable == true) && fact != null && GeniMapper.getLocation(fact) == null
            return GeniLocations.effective(fact, baseline) to legacy
        }

        override fun save() {
            if (model.saving) return
            if (!TreeUtil.isGlobalGedcomOk { save() }) return
            // An event open beside the form (wide layout) goes into the draft first; its errors keep it open
            if (model.state?.event != null && !applyEvent()) return
            val state = model.state ?: return
            val errors = state.draft.errors(::current)
            if (errors.isNotEmpty()) {
                model.update { it.copy(errors = errors) }
                return
            }
            model.saving = true
            try {
                if (commit(state.draft)) activity.finish() else model.saving = false
            } catch (e: Exception) {
                model.saving = false
                Timber.tag("GeniEdit").e(e, "Profile not saved")
                Toast.makeText(activity, e.localizedMessage ?: e.toString(), Toast.LENGTH_LONG).show()
            }
        }

        /** Writes the draft and saves the tree; false when the form must stay open (the email of a new relative could not be kept). */
        private fun commit(draft: ProfileDraft): Boolean {
            val gedcom = Global.gc
            if (!creating) {
                // The person may have gone since the form opened (deleted, or merged by a refresh): never save the draft as someone new
                val person = existing() ?: run {
                    Toast.makeText(activity, R.string.geni_edit_person_gone, Toast.LENGTH_LONG).show()
                    activity.finish()
                    return false
                }
                val lookup = lookup(person.id)
                draft.applyTo(person, lookup.snapshot?.let { ProfileFields.ofSnapshot(it) }, lookup.unavailable)
                Global.indi = person.id // To show the person then in the diagram
                TreeUtil.save(true, person, null)
                return true
            }
            // Finalization of a new person, as upstream's form does it
            val newPerson = Person()
            val newId = U.newID(gedcom, Person::class.java)
            // The email of a new relative is kept for the Geni add before anything else is written, so the add never goes without it
            draft.email?.let { email ->
                try {
                    runBlocking(Dispatchers.IO) { Geni.store(activity).saveNewEmail(Global.settings.openTree, newId, email) }
                } catch (e: Exception) {
                    Timber.tag("GeniSync").w(e, "Email of $newId not stored")
                    Toast.makeText(activity, R.string.geni_email_not_saved, Toast.LENGTH_LONG).show()
                    return false
                }
            }
            draft.applyTo(newPerson, null)
            newPerson.id = newId
            gedcom.addPerson(newPerson)
            if (Global.settings.currentTree.root == null) Global.settings.currentTree.root = newId
            Global.settings.save()
            var modifications: Array<Any?> = arrayOf(newPerson, null)
            if (fromFamily) {
                val family = gedcom.getFamily(familyId)
                FamilyUtil.linkPerson(newPerson, family, relation!!)
                modifications[1] = family
            } else if (relation != null) {
                modifications = PersonEditorActivity.addRelative(personId, newId, familyId, relation, intent.getStringExtra(Extra.DESTINATION))
            }
            draft.applyLineage(newPerson) // The adopted or foster link of a new child, before the save
            TreeUtil.save(true, *modifications)
            return true
        }
    }
}
