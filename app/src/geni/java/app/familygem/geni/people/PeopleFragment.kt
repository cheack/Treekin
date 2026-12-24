package app.familygem.geni.people

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.View
import androidx.appcompat.app.ActionBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.familygem.Global
import app.familygem.Memory
import app.familygem.PersonEditorActivity
import app.familygem.R
import app.familygem.geni.R as GR
import app.familygem.U
import app.familygem.constant.Choice
import app.familygem.constant.Extra
import app.familygem.constant.Relation
import app.familygem.geni.Geni
import app.familygem.geni.GeniGlue
import app.familygem.geni.home.MainTabs
import app.familygem.geni.ui.ScreenHost
import app.familygem.geni.sync.JobKind
import app.familygem.geni.sync.QueueStatus
import app.familygem.main.BaseFragment
import app.familygem.main.MainActivity
import app.familygem.profile.ProfileActivity
import app.familygem.util.TreeUtil
import app.familygem.util.Util
import app.familygem.util.countRelatives
import app.familygem.util.delete
import app.familygem.util.getFamilyLabels
import app.familygem.util.getSpouseRefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Person
import org.joda.time.LocalDate
import timber.log.Timber

/**
 * Treekin's People screen: the people of the open tree with search, filters and sort, all local so it works offline.
 * A tap opens the person's profile. Launched as a picker (`Choice.PERSON`, to link a relative, choose a root...) a tap
 * returns the person instead, as upstream's `PersonsFragment` did; the add button and the row menu are not offered then.
 */
class PeopleFragment : BaseFragment(R.layout.geni_people_fragment), PeopleActions {

    companion object {
        private const val FOCUS_SEARCH = "focusSearch"
        private const val SHOWN_ID = "shownId"

        /** People with the search field focused and the keyboard open: Home's search button. */
        @JvmStatic
        fun withSearchFocus() = PeopleFragment().apply { arguments = bundleOf(FOCUS_SEARCH to true) }
    }

    private var entries by mutableStateOf<List<PersonEntry>?>(null)
    private var idsNumeric by mutableStateOf(true)
    private var syncStates by mutableStateOf<Map<String, PersonSync>>(emptyMap())
    private var focusSearch by mutableStateOf(false)
    /** The person last opened, and whether their Profile shows beside the list on a wide window ([app.familygem.geni.home.ProfileSplit]). */
    private var shownId by mutableStateOf<String?>(null)
    private var beside by mutableStateOf(false)
    private var building: Job? = null

    /** In a picker: who cannot be chosen (the person itself, close relatives, ancestors, descendants) and why. */
    private var unavailable by mutableStateOf<Map<String, Unavailable>>(emptyMap())

    /** The activity was opened to choose a person (`Choice.PERSON`). */
    private val picking get() = activity?.intent?.getBooleanExtra(Choice.PERSON, false) == true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only the first showing focuses the search: not a rotation, not a return
        focusSearch = savedInstanceState == null && arguments?.getBoolean(FOCUS_SEARCH) == true
        // Opening a Profile beside the list narrows the window: the activity is made again and the selection must come along
        shownId = savedInstanceState?.getString(SHOWN_ID)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(SHOWN_ID, shownId)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val composeView = view.findViewById<ComposeView>(R.id.geni_people_content)
        // The host disposes the view with the fragment's view, sets the background behind the inset padding and pads for the system bars
        ScreenHost.setContent(composeView) {
            PeopleScreen(entries, syncStates, idsNumeric, Global.settings.expert, focusSearch, { focusSearch = false }, this,
                if (picking) null else app.familygem.geni.home.MainShell.drawerAction(requireActivity() as app.familygem.main.MainActivity, this),
                picking, unavailable, if (picking) ({ requireActivity().onBackPressedDispatcher.onBackPressed() }) else null, shownId.takeIf { beside })
        }
        // Side margins live in the list; the shared bar is outside the page and the keyboard hides it; no toolbar above, so the page pads the status bar
        interfacer = ScreenHost.insets(composeView, top = { app.familygem.geni.home.MainShell.ownsTop(requireActivity() as app.familygem.main.MainActivity, this) }) {}
        ViewCompat.requestApplyInsets(view)
        observeSync()
        // The daily refresh often ends while this screen is open
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                Geni.downloads.finished { Global.settings.openTree }.collect { showContent() }
            }
        }
        if (!picking) viewLifecycleOwner.lifecycleScope.launch {
            app.familygem.geni.home.ProfileSplit.beside(requireActivity()).collect { beside = it }
        }
    }

    /** Waiting, failed and conflicting people of this tree, from the stored upload jobs. */
    private fun observeSync() = viewLifecycleOwner.lifecycleScope.launch {
        try {
            val context = requireContext().applicationContext
            val store = Geni.store(context)
            val queue = Geni.queueOrNull(context)
            combine(store.observeJobs(), queue?.status ?: MutableStateFlow(QueueStatus()), Geni.uploadWaits.waits) { jobs, status, waits ->
                Triple(jobs, status, waits)
            }.collect { (jobs, status, waits) ->
                // A failed emission clears the marks but does not end the collection
                try {
                    val treeId = Global.settings.openTree
                    // A profile update names the person by Geni ID: only then the links are read
                    val links = if (jobs.any { it.treeId == treeId && it.kind == JobKind.UPDATE_PROFILE })
                        withContext(Dispatchers.IO) { store.links(treeId) }.associate { it.geniId to it.gedcomId } else emptyMap()
                    syncStates = PeopleSync.states(treeId, jobs, status, waits, { queue?.waitReason(it) }, links::get)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.tag("GeniPeople").w(e, "Sync state not read")
                    syncStates = emptyMap() // No sync marks rather than wrong ones
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag("GeniPeople").w(e, "Sync state not read")
            syncStates = emptyMap()
        }
    }

    override fun onDestroyView() {
        // Nothing may keep the destroyed views: the insets callback captures the list.
        interfacer = null
        building?.cancel()
        super.onDestroyView()
    }

    /** The screen has its own header, so the toolbar keeps only the drawer button. */
    override fun updateToolbar(bar: ActionBar, menu: Menu, inflater: MenuInflater) {
        bar.title = ""
    }

    /** Rebuilt at every return, and when a download ends: edits, deletions and newly loaded relatives show up at once. */
    override fun onResume() {
        mayShow = true
        super.onResume()
    }

    /** Prepares everyone's search text and sort values off the main thread; an older preparation is dropped. */
    override fun showContent() {
        val gedcom = Global.gc ?: return
        unavailable = if (picking) pickerRules(gedcom) else emptyMap()
        val people = gedcom.people.toList()
        val relatives = people.map { it.countRelatives() } // Walks Global.gc: main thread only
        val expert = Global.settings.expert
        val settings = Global.settings.currentTree.settings
        val now = if (settings.customDate) LocalDate(settings.fixedDate) else LocalDate.now()
        val lifeSpan = settings.lifeSpan
        building?.cancel()
        building = viewLifecycleOwner.lifecycleScope.launch {
            val built = withContext(Dispatchers.Default) {
                people.mapIndexed { index, person ->
                    ensureActive()
                    PeopleEntries.build(person, expert, now, lifeSpan, relatives[index])
                }
            }
            idsNumeric = PeopleSearch.idsAreNumeric(people.map { it.id })
            entries = built
        }
    }

    // PeopleActions

    override fun open(person: Person) {
        if (picking) return pick(person)
        Memory.setLeader(person)
        shownId = person.id
        startActivity(Intent(context, ProfileActivity::class.java))
    }

    /** Who the asker must not get: the person to link relatives to, or the family to add a member to, comes in the intent. */
    private fun pickerRules(gedcom: Gedcom): Map<String, Unavailable> {
        val intent = activity?.intent ?: return emptyMap()
        val pivot = intent.getStringExtra(Extra.PERSON_ID)?.let { gedcom.getPerson(it) }
        if (pivot != null) return PickerRules.forPerson(gedcom, pivot)
        val family = intent.getStringExtra(Extra.FAMILY_ID)?.let { gedcom.getFamily(it) }
        return if (family != null) PickerRules.forFamily(gedcom, family) else emptyMap()
    }

    /** A tap in a picker asks first, when the asker wants a relative ("Add Anna as sibling of Ivan?"); other pickers (a root, a share) return at once. */
    private fun pick(relative: Person) {
        val intent = requireActivity().intent
        val relation = intent.getSerializableExtra(Extra.RELATION) as? Relation
        if (unavailable.containsKey(relative.id)) return // Not offered, so only a stale tap gets here
        if (relation == null) return choose(relative, null)
        val gedcom = Global.gc
        val pivot = intent.getStringExtra(Extra.PERSON_ID)?.let { gedcom.getPerson(it) }
        val word = getString(when (relation) {
            Relation.PARENT -> R.string.parent
            Relation.SIBLING -> R.string.sibling
            Relation.PARTNER -> R.string.partner
            else -> R.string.child
        }).lowercase()
        val name = U.properName(relative)
        val done = if (pivot != null) getString(GR.string.geni_people_pick_done, name, word, U.properName(pivot)) else getString(GR.string.geni_people_pick_done_family, name, word)
        val ask = if (pivot != null) getString(GR.string.geni_people_pick_confirm, name, word, U.properName(pivot)) else getString(GR.string.geni_people_pick_confirm_family, name, word)
        androidx.appcompat.app.AlertDialog.Builder(requireContext()).setMessage(ask)
            .setPositiveButton(android.R.string.ok) { _, _ -> choose(relative, done) }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    /**
     * Returns [relative] to the screen that asked (DiagramFragment, ProfileActivity, FamilyActivity or SharingActivity), as the upstream list does,
     * after showing [confirmation] if there is one. When the asker wants an existing family to host the person, the family of the relative that
     * can take them is looked for first.
     */
    private fun choose(relative: Person, confirmation: String?) {
        val activity = requireActivity()
        val intent = activity.intent
        if (confirmation != null) android.widget.Toast.makeText(activity.applicationContext, confirmation, android.widget.Toast.LENGTH_LONG).show()
        intent.putExtra(Extra.RELATIVE_ID, relative.id)
        if (intent.getStringExtra(Extra.DESTINATION) == "EXISTING_FAMILY") {
            val familyId = when (intent.getSerializableExtra(Extra.RELATION) as? Relation) {
                Relation.PARENT -> relative.spouseFamilyRefs.firstOrNull { it.ref != null }?.ref
                Relation.SIBLING -> relative.parentFamilyRefs.firstOrNull { it.ref != null }?.ref
                Relation.PARTNER -> relative.getSpouseFamilies(Global.gc).firstOrNull { it.getSpouseRefs().size < 2 }?.id
                Relation.CHILD -> relative.getParentFamilies(Global.gc).firstOrNull { it.getSpouseRefs().size < 2 }?.id
                else -> null
            }
            if (familyId != null) intent.putExtra(Extra.FAMILY_ID, familyId) // addRelative() uses the found family
            else intent.removeExtra(Extra.DESTINATION) // addRelative() creates a new family
        }
        activity.setResult(Activity.RESULT_OK, intent)
        activity.finish()
    }

    override fun showDiagram(person: Person) = U.whichParentsToShow(context, person, 1)
    override fun showParents(person: Person) = U.whichParentsToShow(context, person, 2)
    override fun showSpouses(person: Person) = U.whichSpousesToShow(context, person)

    override fun edit(person: Person) {
        startActivity(Intent(context, PersonEditorActivity::class.java).putExtra(Extra.PERSON_ID, person.id))
    }

    override fun canEdit(person: Person) = app.familygem.geni.profile.ProfileOverviewModel.canEditPerson(requireContext(), person)

    override fun editId(person: Person) = U.editId(context, person) { showContent() }

    override fun delete(person: Person) {
        val main = requireActivity() as MainActivity
        if (GeniGlue.handleDelete(requireContext(), person) { if (isAdded) main.refreshInterface() }) return
        Util.confirmDelete(requireContext()) {
            val families = person.delete()
            showContent()
            main.refreshInterface()
            U.deleteEmptyFamilies(context, null, false, *families)
        }
    }

    override fun familyLabels(person: Person) = person.getFamilyLabels(requireContext(), null)

    override fun saveSort(people: List<Person>) {
        if (people.size != Global.gc.people.size) return // The list is out of date: it is rebuilt first
        Global.gc.people = people
        TreeUtil.save(false) // Immediately saves persons sorting
        if (!Global.settings.autoSave) (requireActivity() as MainActivity).furnishMenu() // Displays the Save button
    }
}
