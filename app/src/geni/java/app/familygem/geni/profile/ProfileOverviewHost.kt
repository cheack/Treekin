package app.familygem.geni.profile

import android.content.Intent
import android.net.Uri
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
import app.familygem.geni.map.GeniMapper
import app.familygem.geni.GeniTrees
import app.familygem.geni.api.GeniDocument
import app.familygem.geni.api.GeniPhoto
import app.familygem.geni.api.GeniVideo
import androidx.appcompat.app.AlertDialog
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Media
import org.folg.gedcom.model.Person
import java.util.WeakHashMap
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import app.familygem.constant.Destination
import app.familygem.util.TreeUtil
import app.familygem.R as AppR
import app.familygem.geni.R as GR
import timber.log.Timber

/**
 * Puts the Treekin Profile card over [ProfileActivity]. The activity and its three pages stay underneath: "See all" of Family
 * and of Photos and documents slide a screen over the card, and Back brings the card again. A launch that names a page ([Extra.PAGE]) gets no card.
 */
object ProfileOverviewHost {

    private class Holder(val view: ComposeView, val pages: View?) {
        var overview by mutableStateOf<ProfileOverview?>(null)
        var insets by mutableStateOf(intArrayOf(0, 0, 0, 0))
        var sheet by mutableStateOf<Sheet?>(null)
        var canLink by mutableStateOf(false)
        var sync: PersonSync? = null
        var person: Person? = null
        /** The Relatives screen: its own view over the card, made when "See all" of Family is first tapped. */
        var relativesView: ComposeView? = null
        var relatives by mutableStateOf<RelativesOverview?>(null)
        var relativesBack: OnBackPressedCallback? = null
        /** The Photos and documents screen, made when "See all" of Photos and documents is first tapped. */
        var mediaView: ComposeView? = null
        var media by mutableStateOf<MediaOverview?>(null)
        var mediaBack: OnBackPressedCallback? = null
        /** The photos, documents and videos of a Geni person still on Geni only; listed each time the screen opens. */
        var geni by mutableStateOf<GeniMediaState?>(null)
        var geniJob: Job? = null
        /** The file chooser of "Add a photo or document"; registered in `attach`, while the activity is being created. */
        lateinit var addMedia: ActivityResultLauncher<Intent>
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
            isClickable = true // Taps stop here and do not reach the pages
            isFocusable = false // A clickable view is focusable by default: the keyboard goes to the controls inside
            elevation = 100f // Above the toolbar and the floating button of the pages
        }
        val pages = content.getChildAt(0)
        val holder = Holder(view, pages)
        holders[activity] = holder
        // The pages underneath stay out of accessibility while the card covers them; the singleton must not keep the activity
        pages?.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        // ... and out of Tab and D-pad: the keyboard would walk the hidden tabs, facts and floating button instead of the card
        (pages as? ViewGroup)?.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        pages?.findFocus()?.clearFocus()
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
        // As the Media page's "New media": a simple media of the person, with the file chosen and maybe cropped
        holder.addMedia = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val current = holder.person ?: return@registerForActivityResult
            if (result.resultCode != android.app.Activity.RESULT_OK) return@registerForActivityResult
            val media = Media().apply { fileTag = "FILE" }
            current.addMedia(media)
            if (FileUtil.setFileAndProposeCropping(activity, result.data, media)) {
                TreeUtil.save(true, current)
                activity.refresh()
            } else current.media.remove(media)
        }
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

    /** What the Relatives screen of [activity] does on a tap; null before "See all" of Family was first tapped. For tests. */
    internal fun relativesActionsOf(activity: ProfileActivity): app.familygem.geni.profile.RelativesActions? =
        holders[activity]?.takeIf { it.relativesView != null }?.let { RelativesActor(activity, it, Actions(activity, it)) }

    /** What the Photos and documents screen of [activity] does on a tap; null before it was first opened. For tests. */
    internal fun mediaActionsOf(activity: ProfileActivity): MediaActions? =
        holders[activity]?.takeIf { it.mediaView != null }?.let { MediaActor(activity, it, Actions(activity, it)) }

    /** True while the Photos and documents screen covers the card of [activity]. For tests. */
    internal fun mediaShown(activity: ProfileActivity): Boolean = holders[activity]?.mediaView?.visibility == View.VISIBLE

    /** True while the Relatives screen covers the card of [activity]. For tests. */
    internal fun relativesShown(activity: ProfileActivity): Boolean = holders[activity]?.relativesView?.visibility == View.VISIBLE

    /** Rebuilds the card after an edit, a refresh from Geni or a new main portrait; the scroll position stays. */
    fun refresh(activity: ProfileActivity, person: Person?) {
        val holder = holders[activity] ?: return
        holder.person = person
        rebuild(activity, holder)
    }

    private fun rebuild(activity: ProfileActivity, holder: Holder) {
        val person = holder.person ?: return
        val gedcom = Global.gc ?: return
        if (holder.relativesView?.visibility == View.VISIBLE) try {
            holder.relatives = RelativesOverviewModel.build(activity, gedcom, person)
        } catch (e: Exception) {
            Timber.tag("GeniProfile").e(e, "Relatives of ${person.id} not built")
        }
        if (holder.mediaView?.visibility == View.VISIBLE) try {
            holder.media = MediaOverviewModel.build(gedcom, person)
        } catch (e: Exception) {
            Timber.tag("GeniProfile").e(e, "Media of ${person.id} not built")
        }
        try {
            holder.canLink = U.linkablePersons(person)
            holder.overview = ProfileOverviewModel.build(activity, gedcom, person, holder.sync)
        } catch (e: Exception) {
            Timber.tag("GeniProfile").e(e, "Profile card of ${person.id} not built")
        }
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
                            Timber.tag("GeniProfile").w(e, "Sync state not read")
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.tag("GeniProfile").w(e, "Sync state not observed")
                }
            }
        }
    }

    private fun closeRelatives(holder: Holder) {
        holder.relativesBack?.isEnabled = false
        holder.relativesView?.let { slideOut(it, holder.view) }
        cover(holder.view, false)
    }

    private fun closeMedia(holder: Holder) {
        holder.mediaBack?.isEnabled = false
        holder.mediaView?.let { slideOut(it, holder.view) }
        cover(holder.view, false)
    }

    /**
     * Lists what a Geni person has on Geni (photos, documents and videos: three calls) and keeps what is not on the device.
     * As the old lists did, a listing first removes from the person what was deleted on Geni; the card is then rebuilt.
     */
    private fun listGeni(activity: ProfileActivity, holder: Holder) {
        val person = holder.person ?: return
        val geniId = GeniMapper.getGeniId(person) ?: return
        val treeId = Global.settings.openTree
        if (!GeniTrees.isGeni(treeId) || holder.geniJob?.isActive == true) return
        GeniGlue.install()
        holder.geni = (holder.geni ?: GeniMediaState()).copy(loading = true, failure = null)
        holder.geniJob = activity.lifecycleScope.launch {
            val context = activity.applicationContext
            var failure: String? = null
            suspend fun <T> attempt(what: String, list: suspend () -> T): T? = try {
                list()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag("GeniProfile").w(e, "Geni $what of $geniId not listed")
                failure = e.message ?: e.javaClass.simpleName
                null
            }
            val (album, documents, videos) = coroutineScope {
                val album = async { attempt("photos") { Geni.albumLoader(context).list(treeId, geniId, person.id) } }
                val documents = async { attempt("documents") { Geni.documentLoader(context).list(treeId, geniId, person.id) } }
                val videos = async { attempt("videos") { Geni.videoLoader(context).list(treeId, geniId, person.id) } }
                Triple(album.await(), documents.await(), videos.await())
            }
            val items = album?.entries.orEmpty().filter { !it.downloaded }.map {
                GeniMediaItem(it.photo.id, GeniMediaKind.PHOTO, it.photo.title, it.photo.urlFor("medium", "small", "thumb"), true, it.photo)
            } + documents?.entries.orEmpty().filter { !it.downloaded }.map {
                GeniMediaItem(it.document.id, GeniMediaKind.DOCUMENT, it.document.title, it.document.urlFor("medium", "small", "thumb"), it.hasFile, it.document)
            } + videos?.entries.orEmpty().filter { !it.downloaded }.map {
                GeniMediaItem(it.video.id, GeniMediaKind.VIDEO, it.video.title, it.video.urls["medium"] ?: it.video.posterUrl, it.playable, it.video)
            }
            holder.geni = GeniMediaState(items = items, failure = failure.takeIf { items.isEmpty() })
            if ((album?.removed ?: 0) + (documents?.removed ?: 0) + (videos?.removed ?: 0) > 0) activity.refresh()
        }
    }

    private val windowCurve = android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f) // fast_out_slow_in, as the window slide of the other screens

    /**
     * The window slide of the other screens (`geni_slide_in` and `geni_slide_out`): the Relatives screen comes from the right edge while the
     * card moves a quarter of the width to the left; 300 ms, no fade. Android's animator scale applies, so it is off with animations off.
     */
    /** While a screen covers the card, the card is out of accessibility and out of the keyboard's reach; [covered] false gives both back. */
    private fun cover(card: ComposeView, covered: Boolean) {
        card.importantForAccessibility = if (covered) View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        card.descendantFocusability = if (covered) ViewGroup.FOCUS_BLOCK_DESCENDANTS else ViewGroup.FOCUS_BEFORE_DESCENDANTS
        if (covered) card.findFocus()?.clearFocus()
    }

    private fun slideIn(view: View, card: View) {
        view.animate().cancel()
        card.animate().cancel()
        view.visibility = View.VISIBLE
        view.translationX = view.width.takeIf { it > 0 }?.toFloat() ?: view.resources.displayMetrics.widthPixels.toFloat()
        view.animate().translationX(0f).setDuration(300).setInterpolator(windowCurve).start()
        card.animate().translationX(-card.width * 0.25f).setDuration(300).setInterpolator(windowCurve).start()
    }

    /** The reverse (`geni_slide_back_in` and `geni_slide_back_out`). */
    private fun slideOut(view: View, card: View) {
        view.animate().cancel()
        card.animate().cancel()
        view.animate().translationX(view.width.toFloat()).setDuration(300).setInterpolator(windowCurve)
            .withEndAction { view.visibility = View.GONE; view.translationX = 0f }.start()
        card.animate().translationX(0f).setDuration(300).setInterpolator(windowCurve).start()
    }

    /** What the Relatives screen does on a tap: the same code the old Relatives page runs, reached through its own rows. */
    private class RelativesActor(val activity: ProfileActivity, val holder: Holder, val card: ProfileActions) : app.familygem.geni.profile.RelativesActions {
        override val canLink get() = card.canLink
        override fun back() = activity.onBackPressedDispatcher.onBackPressed()
        override fun openRelative(member: RelativeMember) = card.openRelative(member.person)
        override fun newRelative() = card.newRelative()
        override fun linkRelative() = card.linkRelative()

        override fun openFamily(group: RelativesGroup) {
            Memory.setLeader(group.family)
            activity.startActivity(Intent(activity, app.familygem.detail.FamilyActivity::class.java))
        }

        override fun memberMenu(group: RelativesGroup, member: RelativeMember) {
            find { it.tag == member.person.id && (it.getTag(AppR.id.tag_family) as? Family)?.id == group.family.id }?.showContextMenu()
        }

        override fun groupMenu(group: RelativesGroup) {
            find { it.getTag(AppR.id.tag_object) != null && (it.getTag(AppR.id.tag_family) as? Family)?.id == group.family.id }?.showContextMenu()
        }

        /** The row or the group title the old Relatives page placed; it carries the context menu. */
        private fun find(match: (View) -> Boolean): View? {
            fun search(view: View): View? {
                if (match(view)) return view
                if (view is ViewGroup) for (i in 0 until view.childCount) search(view.getChildAt(i))?.let { return it }
                return null
            }
            return activity.getPageFragment(2).view?.let(::search)
        }
    }

    /** What the Photos and documents screen does on a tap: the old Media page's tiles carry the context menus; its floating button adds. */
    private class MediaActor(val activity: ProfileActivity, val holder: Holder, val card: ProfileActions) : MediaActions {
        override fun back() = activity.onBackPressedDispatcher.onBackPressed()
        override fun open(item: MediaItem) = card.openMedia(item.wrapper)
        override fun add() = FileUtil.displayFileChooser(activity, holder.addMedia, Destination.SIMPLE_MEDIA)

        /** As the old Geni photos, documents and videos lists did on a tap, without opening the file afterwards: it shows as a tile. */
        override fun download(item: GeniMediaItem) {
            val state = holder.geni ?: return
            val person = holder.person ?: return
            val geniId = GeniMapper.getGeniId(person) ?: return
            if (item.id in state.busy) return
            if (!item.available) {
                if (item.kind == GeniMediaKind.DOCUMENT) AlertDialog.Builder(activity)
                    .setMessage(activity.getString(GR.string.geni_document_text_message, item.title ?: item.id)).setPositiveButton(android.R.string.ok, null).show()
                else Toast.makeText(activity, GR.string.geni_video_unavailable_message, Toast.LENGTH_LONG).show()
                return
            }
            val treeId = Global.settings.openTree
            holder.geni = state.copy(busy = state.busy + item.id)
            activity.lifecycleScope.launch {
                val done = try {
                    val context = activity.applicationContext
                    when (val source = item.source) {
                        is GeniPhoto -> Geni.albumLoader(context).download(treeId, geniId, person.id, source)
                        is GeniDocument -> Geni.documentLoader(context).download(treeId, geniId, person.id, source)
                        is GeniVideo -> Geni.videoLoader(context).download(treeId, geniId, person.id, source)
                        else -> false
                    }
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val failed = when (item.kind) {
                        GeniMediaKind.PHOTO -> GR.string.geni_album_photo_failed
                        GeniMediaKind.DOCUMENT -> GR.string.geni_document_download_failed
                        GeniMediaKind.VIDEO -> GR.string.geni_video_download_failed
                    }
                    Toast.makeText(activity, activity.getString(failed, e.message ?: e.javaClass.simpleName), Toast.LENGTH_LONG).show()
                    false
                }
                val now = holder.geni ?: return@launch
                holder.geni = now.copy(items = if (done) now.items.filter { it !== item } else now.items, busy = now.busy - item.id)
                if (done) activity.refresh()
            }
        }

        override fun menu(item: MediaItem) {
            val list = activity.getPageFragment(0).view?.let(::recycler) ?: return
            val position = holder.media?.items?.indexOf(item)?.takeIf { it >= 0 } ?: return
            list.scrollToPosition(position) // A tile off the screen has no view yet
            list.post { list.findViewHolderForAdapterPosition(position)?.itemView?.showContextMenu() }
        }

        private fun recycler(view: View): androidx.recyclerview.widget.RecyclerView? {
            if (view is androidx.recyclerview.widget.RecyclerView) return view
            if (view is ViewGroup) for (i in 0 until view.childCount) recycler(view.getChildAt(i))?.let { return it }
            return null
        }
    }

    private class Actions(val activity: ProfileActivity, val holder: Holder) : ProfileActions {
        private val person get() = holder.person!!

        override val canLink get() = holder.canLink

        override fun back() = activity.onBackPressedDispatcher.onBackPressed()

        override fun more() = openSheet()

        override fun edit() {
            app.familygem.geni.edit.EditProfileHost.open(activity, person.id) // The Compose Edit profile, on any tree
        }

        override fun newRelative() = activity.newRelative()

        override fun linkRelative() = activity.linkRelative()

        /** The Relatives screen over the card. The Relatives page is selected underneath: its rows and context menus do the editing. */
        override fun showFamily() {
            activity.selectPage(2)
            val content = activity.findViewById<ViewGroup>(android.R.id.content)
            val view = holder.relativesView ?: ComposeView(activity).apply {
                isClickable = true
                isFocusable = false
                elevation = 110f // Above the card
                holder.relativesView = this
                val relatives = RelativesActor(activity, holder, this@Actions)
                holder.relativesBack = object : OnBackPressedCallback(false) {
                    override fun handleOnBackPressed() = closeRelatives(holder)
                }.also { activity.onBackPressedDispatcher.addCallback(activity, it) }
                ScreenHost.setContent(this) {
                    CompositionLocalProvider(LocalContentColor provides TreekinTheme.colors.onBackground) {
                        holder.relatives?.let { RelativesOverviewScreen(it, holder.insets, relatives) }
                    }
                }
                content.addView(this, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
            slideIn(view, holder.view)
            cover(holder.view, true)
            holder.relativesBack?.isEnabled = true
            rebuild(activity, holder)
        }

        /** The Photos and documents screen over the card. The Media page is selected underneath: its tiles and menus do the editing. */
        override fun showMedia() {
            activity.selectPage(0)
            val content = activity.findViewById<ViewGroup>(android.R.id.content)
            val view = holder.mediaView ?: ComposeView(activity).apply {
                isClickable = true
                isFocusable = false
                elevation = 110f // Above the card
                holder.mediaView = this
                val media = MediaActor(activity, holder, this@Actions)
                holder.mediaBack = object : OnBackPressedCallback(false) {
                    override fun handleOnBackPressed() = closeMedia(holder)
                }.also { activity.onBackPressedDispatcher.addCallback(activity, it) }
                ScreenHost.setContent(this) {
                    CompositionLocalProvider(LocalContentColor provides TreekinTheme.colors.onBackground) {
                        holder.media?.let { MediaOverviewScreen(it, holder.insets, media, holder.geni) }
                    }
                }
                content.addView(this, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
            slideIn(view, holder.view)
            cover(holder.view, true)
            holder.mediaBack?.isEnabled = true
            rebuild(activity, holder)
            listGeni(activity, holder)
        }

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
