package app.familygem.geni.profile

import android.content.Intent
import android.net.Uri
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.graphics.Insets
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.familygem.Global
import app.familygem.Memory
import app.familygem.PersonEditorActivity
import app.familygem.U
import app.familygem.constant.Extra
import app.familygem.detail.MediaActivity
import app.familygem.geni.Geni
import app.familygem.geni.GeniGlue
import app.familygem.geni.people.PeopleSync
import app.familygem.geni.ui.ScreenHost
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.geni.people.PersonSync
import app.familygem.geni.sync.JobKind
import app.familygem.geni.sync.QueueStatus
import app.familygem.profile.ProfileActivity
import app.familygem.util.FileUtil
import app.familygem.visitor.FindStack
import app.familygem.visitor.MediaContainerList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.folg.gedcom.model.Media
import org.folg.gedcom.model.Person
import java.util.WeakHashMap
import app.familygem.R as AppR
import app.familygem.geni.R as GR

/**
 * Puts the Treekin Profile card over [ProfileActivity]. The activity and its three pages stay underneath: "See all" and the
 * Life heading uncover the matching page, and Back brings the card again. A launch that names a page ([Extra.PAGE]) gets no card.
 */
object ProfileOverviewHost {

    private class Holder(val view: ComposeView, val pages: View?) {
        var overview by mutableStateOf<ProfileOverview?>(null)
        var insets by mutableStateOf(intArrayOf(0, 0, 0, 0))
        var sheet by mutableStateOf<Sheet?>(null)
        var canLink by mutableStateOf(false)
        var sync: PersonSync? = null
        var person: Person? = null
        lateinit var back: OnBackPressedCallback
    }

    private class Sheet(val main: List<SheetItem>, val last: List<SheetItem>)

    private val holders = WeakHashMap<ProfileActivity, Holder>()
    private val pendingInsets = WeakHashMap<ProfileActivity, IntArray>()

    fun onInsets(activity: ProfileActivity, insets: Insets) {
        val array = intArrayOf(insets.left, insets.top, insets.right, insets.bottom)
        val holder = holders[activity]
        if (holder != null) holder.insets = array else pendingInsets[activity] = array
    }

    fun attach(activity: ProfileActivity, person: Person) {
        if (activity.intent.hasExtra(Extra.PAGE)) return
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        val view = ComposeView(activity).apply {
            isClickable = true
            elevation = 100f // Above the toolbar and the floating button of the pages
        }
        val pages = content.getChildAt(0)
        val holder = Holder(view, pages)
        holders[activity] = holder
        // The pages underneath stay out of accessibility while the card covers them; the singleton must not keep the activity
        pages?.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        activity.lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onDestroy(owner: androidx.lifecycle.LifecycleOwner) {
                holders.remove(activity)
                pendingInsets.remove(activity)
            }
        })
        holder.person = person
        pendingInsets.remove(activity)?.let { holder.insets = it } ?: run {
            val i = activity.insets
            holder.insets = intArrayOf(i.left, i.top, i.right, i.bottom)
        }
        holder.back = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = show(activity, holder)
        }
        activity.onBackPressedDispatcher.addCallback(activity, holder.back)
        val actions = Actions(activity, holder)
        ScreenHost.setContent(view) {
            // Texts that set no color of their own take the screen's text color
            CompositionLocalProvider(LocalContentColor provides TreekinTheme.colors.onBackground) {
                val overview = holder.overview
                if (overview != null) {
                    ProfileOverviewScreen(overview, holder.insets, actions)
                    holder.sheet?.let { ProfileMoreSheet(overview, it.main, it.last) { holder.sheet = null } }
                }
            }
        }
        content.addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        rebuild(activity, holder)
        observeSync(activity, holder, person)
    }

    /** What the card of [activity] does on a tap; null when the activity has no card. For tests. */
    internal fun actionsOf(activity: ProfileActivity): ProfileActions? = holders[activity]?.let { Actions(activity, it) }

    /** Rebuilds the card after an edit, a refresh from Geni or a new main portrait; the scroll position stays. */
    fun refresh(activity: ProfileActivity, person: Person?) {
        val holder = holders[activity] ?: return
        holder.person = person
        rebuild(activity, holder)
    }

    private fun rebuild(activity: ProfileActivity, holder: Holder) {
        val person = holder.person ?: return
        val gedcom = Global.gc ?: return
        try {
            holder.canLink = U.linkablePersons(person)
            holder.overview = ProfileOverviewModel.build(activity, gedcom, person, holder.sync)
        } catch (e: Exception) {
            Log.e("GeniProfile", "Profile card of ${person.id} not built", e)
        }
    }

    private fun hide(holder: Holder) {
        holder.view.visibility = View.GONE
        holder.pages?.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        holder.back.isEnabled = true
    }

    private fun show(activity: ProfileActivity, holder: Holder) {
        holder.back.isEnabled = false
        holder.view.visibility = View.VISIBLE
        holder.pages?.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        rebuild(activity, holder)
    }

    /** Waiting, failed and conflicting changes of this person, from the stored upload jobs (as the People list shows them). */
    private fun observeSync(activity: ProfileActivity, holder: Holder, person: Person) {
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    val context = activity.applicationContext
                    val store = Geni.store(context)
                    val queue = Geni.queueOrNull(context)
                    combine(store.observeJobs(), queue?.status ?: MutableStateFlow(QueueStatus()), Geni.uploadWaits.waits) { jobs, status, waits ->
                        Triple(jobs, status, waits)
                    }.collect { (jobs, status, waits) ->
                        try {
                            val treeId = Global.settings.openTree
                            val links = if (jobs.any { it.treeId == treeId && it.kind == JobKind.UPDATE_PROFILE })
                                withContext(Dispatchers.IO) { store.links(treeId) }.associate { it.geniId to it.gedcomId } else emptyMap()
                            val current = holder.person ?: person
                            holder.sync = PeopleSync.states(treeId, jobs, status, waits, { queue?.waitReason(it) }, links::get)[current.id]
                            rebuild(activity, holder)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w("GeniProfile", "Sync state not read", e)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("GeniProfile", "Sync state not observed", e)
                }
            }
        }
    }

    private class Actions(val activity: ProfileActivity, val holder: Holder) : ProfileActions {
        private val person get() = holder.person!!

        override val canLink get() = holder.canLink

        override fun back() = activity.onBackPressedDispatcher.onBackPressed()

        override fun more() = openSheet()

        override fun edit() {
            activity.startActivity(Intent(activity, PersonEditorActivity::class.java).putExtra(Extra.PERSON_ID, person.id))
        }

        override fun newRelative() = activity.newRelative()

        override fun linkRelative() = activity.linkRelative()

        private fun showPage(page: Int) {
            activity.selectPage(page)
            hide(holder)
        }

        override fun showLife() = showPage(1)
        override fun showFamily() = showPage(2)
        override fun showMedia() = showPage(0)

        /** Opens a relative's card: like the Relatives page, but on the card itself. */
        override fun openRelative(person: Person) {
            Memory.setLeader(person) // The source profile stays on the Back stack
            activity.startActivity(Intent(activity, ProfileActivity::class.java))
        }

        /** Opens a media of the person like the Media page does. */
        override fun openMedia(media: MediaContainerList.MediaWrapper) {
            if (media.media.id != null) Memory.setLeader(media.media)
            else if (media.container is Person) Memory.add(media.media)
            else FindStack(Global.gc, media.media, true)
            activity.startActivity(Intent(activity, MediaActivity::class.java))
        }

        override fun openPortrait() {
            val main: Media = FileUtil.selectMainMedia(person)?.media ?: return
            FindStack(Global.gc, main, true)
            activity.startActivity(Intent(activity, MediaActivity::class.java))
        }

        override fun openGeni(url: String) {
            try {
                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (e: Exception) {
                Toast.makeText(activity, url, Toast.LENGTH_LONG).show()
            }
        }

        /**
         * The sheet is made from the activity's own menu, so every action and every visibility rule stays the one of the old card:
         * diagram, families and delete come from upstream (delete keeps the local or Geni choice), the Geni ones from [GeniGlue].
         */
        private fun openSheet() {
            val overview = holder.overview ?: return
            val menu = PopupMenu(activity, holder.view).menu
            activity.onCreateOptionsMenu(menu)
            val geni = GeniGlue.profileActions(activity, person)
            val upstream = (0 until menu.size() - geni.size).map { menu.getItem(it) }
            fun dismissThen(run: () -> Unit): () -> Unit = { holder.sheet = null; run() }
            val main = mutableListOf<SheetItem>()
            var delete: SheetItem? = null
            for (item in upstream) {
                val title = item.title.toString()
                when (item.itemId) {
                    0 -> main += SheetItem(ProfileIcons.diagram, title, action = dismissThen { activity.onOptionsItemSelected(item) })
                    1, 2 -> main += SheetItem(ProfileIcons.family, title, action = dismissThen { activity.onOptionsItemSelected(item) })
                    5 -> delete = SheetItem(ProfileIcons.trash, title, danger = true, action = dismissThen { activity.onOptionsItemSelected(item) })
                }
            }
            for (action in geni) {
                val (icon, hint) = when (action.key) {
                    "album" -> ProfileIcons.photo to null
                    "documents" -> ProfileIcons.document to null
                    "videos" -> ProfileIcons.video to null
                    "merge" -> ProfileIcons.merge to activity.getString(GR.string.geni_profile_merge_hint)
                    else -> ProfileIcons.download to activity.getString(GR.string.geni_profile_offline_hint)
                }
                main += SheetItem(icon, action.title, hint, action = dismissThen(action.run))
            }
            val last = mutableListOf<SheetItem>()
            overview.geniUrl?.let { url -> last += SheetItem(ProfileIcons.external, activity.getString(GR.string.geni_profile_open_on_geni), action = dismissThen { openGeni(url) }) }
            delete?.let { last += it }
            holder.sheet = Sheet(main, last)
        }
    }
}
