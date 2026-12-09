package app.familygem.geni.family

import android.content.Intent
import android.util.Log
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.familygem.Global
import app.familygem.Memory
import app.familygem.PersonEditorActivity
import app.familygem.R
import app.familygem.U
import app.familygem.constant.Choice
import app.familygem.constant.Extra
import app.familygem.constant.Relation
import app.familygem.detail.EventActivity
import app.familygem.detail.FamilyActivity
import app.familygem.geni.ui.ScreenHost
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.main.MainActivity
import app.familygem.profile.ProfileActivity
import app.familygem.util.TreeUtil
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Family
import java.util.WeakHashMap

/**
 * Puts the Treekin Family card over [FamilyActivity]. The activity and its rows stay underneath: the card hands every tap that changes
 * the tree to the same code the old screen runs (the event screens, the context menu of a member, the person editor), and "All details"
 * uncovers the old screen for notes, sources, media, other events and the options of the family. Back then brings the card again.
 */
object FamilyOverviewHost {

    private class Holder(val view: ComposeView, val rows: View?) {
        var overview by mutableStateOf<FamilyOverview?>(null)
        var insets by mutableStateOf(intArrayOf(0, 0, 0, 0))
        var family: Family? = null
        lateinit var back: OnBackPressedCallback
    }

    private val holders = WeakHashMap<FamilyActivity, Holder>()

    /** Called at the end of the activity's `format`, so also after every refresh: the first call adds the card, the next ones rebuild it. */
    fun attach(activity: FamilyActivity, family: Family) {
        val existing = holders[activity]
        if (existing != null) {
            existing.family = family
            rebuild(activity, existing)
            return
        }
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        val view = ComposeView(activity).apply {
            isClickable = true
            elevation = 100f // Above the toolbar and the floating button of the old screen
        }
        val rows = content.getChildAt(0)
        val holder = Holder(view, rows)
        holder.family = family
        holders[activity] = holder
        rows?.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        (rows as? ViewGroup)?.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS // Keyboard focus must not reach the rows under the card
        activity.lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onDestroy(owner: androidx.lifecycle.LifecycleOwner) {
                holders.remove(activity)
            }
        })
        holder.back = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = show(activity, holder)
        }
        activity.onBackPressedDispatcher.addCallback(activity, holder.back)
        fun read(insets: WindowInsetsCompat) {
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            holder.insets = intArrayOf(bars.left, bars.top, bars.right, bars.bottom)
        }
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets -> read(insets); insets }
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                ViewCompat.getRootWindowInsets(v)?.let(::read)
                ViewCompat.requestApplyInsets(v)
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        })
        val actions = Actions(activity, holder)
        ScreenHost.setContent(view) {
            CompositionLocalProvider(LocalContentColor provides TreekinTheme.colors.onBackground) {
                holder.overview?.let { FamilyOverviewScreen(it, holder.insets, actions) }
            }
        }
        content.addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        rebuild(activity, holder)
    }

    private fun rebuild(activity: FamilyActivity, holder: Holder) {
        val family = holder.family ?: return
        val gedcom = Global.gc ?: return
        try {
            holder.overview = FamilyOverviewModel.build(activity, gedcom, family) { activity.writeEventTitle(family, it) }
        } catch (e: Exception) {
            Log.e("GeniFamily", "Family card of ${family.id} not built", e)
        }
    }

    private fun hide(activity: FamilyActivity, holder: Holder) {
        holder.view.visibility = View.GONE
        holder.rows?.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        (holder.rows as? ViewGroup)?.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        // The dispatcher asks the last added callback first and upstream's own was added after ours: ours goes on top again, or upstream's
        // would pop the Memory stack before the card came back
        holder.back.remove()
        activity.onBackPressedDispatcher.addCallback(activity, holder.back)
        holder.back.isEnabled = true
    }

    private fun show(activity: FamilyActivity, holder: Holder) {
        holder.back.isEnabled = false
        holder.view.visibility = View.VISIBLE
        holder.rows?.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        (holder.rows as? ViewGroup)?.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        rebuild(activity, holder)
    }

    private class Actions(val activity: FamilyActivity, val holder: Holder) : FamilyActions {
        private val family get() = holder.family!!

        /** The row the old screen placed for [tag] (a member's reference, an event): its own click and context menu do the work. */
        private fun row(tag: Any): View? {
            val box = activity.findViewById<ViewGroup>(R.id.detail_box) ?: return null
            for (i in 0 until box.childCount) {
                val child = box.getChildAt(i)
                if (child.getTag(R.id.tag_ref) === tag || child.getTag(R.id.tag_object) === tag) return child
            }
            return null
        }

        override fun back() = activity.onBackPressedDispatcher.onBackPressed()

        override fun openPerson(member: FamilyMember) {
            Memory.setLeader(member.person)
            activity.startActivity(Intent(activity, ProfileActivity::class.java))
        }

        override fun memberMenu(member: FamilyMember) {
            row(member.ref)?.showContextMenu()
        }

        override fun openEvent(event: EventFact) {
            row(event)?.performClick() ?: run {
                Memory.add(event)
                activity.startActivity(Intent(activity, EventActivity::class.java))
            }
        }

        override fun addMarriage() = placeEvent("MARR")

        override fun addDivorce() = placeEvent("DIV")

        /** A new, empty event of the family, opened in its own screen (as the old floating menu does). */
        private fun placeEvent(tag: String) {
            val event = EventFact()
            event.tag = tag
            event.date = ""
            if (tag == "MARR") {
                event.place = ""
                event.type = ""
            }
            family.addEventFact(event)
            Memory.add(event)
            activity.startActivity(Intent(activity, EventActivity::class.java))
            TreeUtil.save(true, Memory.getLeaderObject())
        }

        override fun addPartner(relation: Relation) = newMember(relation)

        override fun addChild() = newMember(Relation.CHILD)

        private fun newMember(relation: Relation) {
            activity.startActivity(
                Intent(activity, PersonEditorActivity::class.java).putExtra(Extra.FAMILY_ID, family.id)
                    .putExtra(Extra.RELATION, relation).putExtra(Extra.FROM_FAMILY, true)
            )
        }

        override fun linkChild() {
            @Suppress("DEPRECATION") // The activity's own onActivityResult handles the chosen person (request 34417)
            activity.startActivityForResult(
                Intent(activity, MainActivity::class.java).putExtra(Choice.PERSON, true).putExtra(Extra.RELATION, Relation.CHILD)
                    .putExtra(Extra.FAMILY_ID, family.id), 34417 // The picker greys out who is in the family already
            )
        }

        override fun openParents(parents: FamilyParents) = U.whichParentsToShow(activity, parents.partner, 2)

        override fun showDetails() = hide(activity, holder)
    }
}
