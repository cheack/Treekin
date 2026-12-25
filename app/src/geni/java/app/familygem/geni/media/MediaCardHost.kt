package app.familygem.geni.media

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.familygem.FileUri
import app.familygem.Global
import app.familygem.Memory
import app.familygem.R
import app.familygem.constant.Image
import app.familygem.detail.MediaActivity
import app.familygem.detail.NoteActivity
import app.familygem.geni.Geni
import app.familygem.geni.GeniGlue
import app.familygem.geni.GeniTrees
import app.familygem.geni.auth.EncryptedTokenStore
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.familygem.geni.GeniPhotoEditor
import app.familygem.geni.profile.ProfileIcons
import app.familygem.geni.map.GeniMapper
import app.familygem.geni.sync.PhotoSync
import app.familygem.geni.ui.ScreenHost
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.profile.ProfileActivity
import app.familygem.visitor.MediaContainers
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Media
import org.folg.gedcom.model.Note
import org.folg.gedcom.model.Person
import org.folg.gedcom.model.Source
import org.folg.gedcom.model.SourceCitation
import java.io.File
import java.util.WeakHashMap
import timber.log.Timber

/**
 * Puts the Treekin Media card over [MediaActivity]. The activity and its rows stay underneath: the card's actions are the old menu's
 * (choose file, media folders, delete) and the Geni ones of the Media page, and the preview runs the old image's tap.
 */
object MediaCardHost {

    /** The tag the old screen puts on its image (see [MediaActivity]). */
    private const val IMAGE_TAG = 43614

    private class Holder(val view: ComposeView, val rows: View?) {
        var card by mutableStateOf<MediaCard?>(null)
        var menu by mutableStateOf<List<MediaCardAction>>(emptyList())
        var insets by mutableStateOf(intArrayOf(0, 0, 0, 0))
        var media: Media? = null
        /** Geni's tags of the media shown, by its Geni ID: kept so that a rebuild shows them at once while they are read again. */
        var tags: Pair<String, List<app.familygem.geni.api.GeniTagged>>? = null
        var reading: kotlinx.coroutines.Job? = null
        /** The large copy of the Geni photo shown, once it is here; the tree itself keeps a small one. */
        var large by mutableStateOf<File?>(null)
        var enlarging: kotlinx.coroutines.Job? = null
    }

    private val holders = WeakHashMap<MediaActivity, Holder>()

    /** Called at the end of the activity's `format`, so also after every refresh: the first call adds the card, the next ones rebuild it. */
    fun attach(activity: MediaActivity, media: Media) {
        val existing = holders[activity]
        if (existing != null) {
            existing.media = media
            rebuild(activity, existing)
            return
        }
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        val view = ComposeView(activity).apply {
            isClickable = true
            isFocusable = false // Clickable makes a view focusable: the keyboard goes to the controls inside
            elevation = 100f // Above the toolbar and the floating button of the old screen
        }
        val rows = content.getChildAt(0)
        val holder = Holder(view, rows)
        holder.media = media
        holders[activity] = holder
        rows?.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        (rows as? ViewGroup)?.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        activity.lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onDestroy(owner: androidx.lifecycle.LifecycleOwner) {
                holders.remove(activity)
            }
        })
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
                holder.card?.let { MediaCardScreen(it, holder.menu, holder.insets, actions, holder.large) }
            }
        }
        content.addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        rebuild(activity, holder)
    }

    private fun rebuild(activity: MediaActivity, holder: Holder) {
        val media = holder.media ?: return
        val gedcom = Global.gc ?: return
        try {
            // As the old screen: a media inside a source shows the source placeholder; a simple media is inside the record it was opened from
            val insideSource = if (media.id != null) MediaContainers(gedcom, media).firstContainer().let { it is Source || it is SourceCitation }
            else Memory.getLeaderObject() is Source || Memory.getSecondToLastObject() is SourceCitation
            val inside = if (media.id == null) Memory.getLeaderObject()?.takeIf { it !== media } else null
            val card = MediaCardModel.build(activity, gedcom, media, if (insideSource) Image.SOURCE else 0, inside)
            val known = holder.tags?.takeIf { it.first == card.geniId }?.second
            holder.card = if (known != null) MediaCardModel.withGeniTags(activity, gedcom, card, known) else card
            holder.menu = menu(activity, media, inside as? Person) + geniMenu(activity, media, inside as? Person)
            readTags(activity, holder, card)
            readLarge(activity, holder, media)
        } catch (e: Exception) {
            Timber.tag("GeniMedia").e(e, "Media card not built")
        }
    }

    /**
     * Reads from Geni everyone tagged in a Geni photo, document or video and shows them, people outside the tree included.
     * Offline or signed out, the card keeps the people of the tree who hold the media, with a note that says so.
     */
    private fun readTags(activity: MediaActivity, holder: Holder, card: MediaCard) {
        val geniId = card.geniId ?: return
        holder.reading?.cancel()
        if (!canAskGeni(activity)) {
            holder.card = MediaCardModel.withoutGeniTags(card)
            return
        }
        holder.reading = activity.lifecycleScope.launch {
            val tags = try {
                withContext(Dispatchers.IO) { Geni.client(activity).tagged(geniId) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag("GeniMedia").w(e, "Tags of $geniId not read")
                null
            }
            val gedcom = Global.gc ?: return@launch
            if (holder.card?.geniId != geniId) return@launch // Another media by now
            if (tags != null) {
                holder.tags = geniId to tags
                holder.card = MediaCardModel.withGeniTags(activity, gedcom, card, tags)
            } else if (holder.tags?.first != geniId) holder.card = MediaCardModel.withoutGeniTags(card)
        }
    }

    private fun canAskGeni(activity: MediaActivity) =
        GeniTrees.mayBeGeni(Global.settings.openTree) && Geni.isConfigured && EncryptedTokenStore(activity.applicationContext).get() != null

    /** Shows the large copy of a Geni photo in place of the small one of the tree; without it (offline, an error) the small one stays. */
    private fun readLarge(activity: MediaActivity, holder: Holder, media: Media) {
        holder.enlarging?.cancel()
        val geniId = GeniMapper.getTag(media, PhotoSync.PHOTO_TAG)
        val local = if (geniId == null) null else FileUri(activity, media, Global.settings.openTree).takeIf { it.exists() }?.file
        if (geniId == null || local == null) {
            holder.large = null
            return
        }
        val online = canAskGeni(activity)
        holder.enlarging = activity.lifecycleScope.launch {
            holder.large = try {
                Geni.largePhotos(activity).find(geniId, local, online)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag("GeniMedia").w(e, "Large copy of $geniId not read")
                null
            }
        }
    }

    /**
     * The old screen's options menu as card actions; each runs the activity's own handler. Delete of a Geni photo, document or video
     * of [person] first asks Geni's rules, as on the Media page.
     */
    private fun menu(activity: MediaActivity, media: Media, person: Person?): List<MediaCardAction> {
        val menu = PopupMenu(activity, activity.window.decorView).menu
        activity.onCreateOptionsMenu(menu)
        menu.removeItem(7) // No "Make media" nor "Make shared media": every media stays as it is
        menu.removeItem(8)
        // No "Choose file" for a photo, document or video from Geni: another file would change only the copy here, not the one on Geni
        if (MediaCardModel.geniId(media) != null) menu.removeItem(5)
        return (0 until menu.size()).map { menu.getItem(it) }.map { item ->
            val icon = when (item.itemId) {
                5 -> ProfileIcons.photo // Choose file
                6 -> ProfileIcons.document // Media folders
                else -> ProfileIcons.trash
            }
            MediaCardAction(item.title.toString(), icon, item.itemId == 20) {
                val geni = item.itemId == 20 && person != null &&
                    GeniGlue.handleDeleteMedia(activity, person, media) { if (!activity.isFinishing) activity.onBackPressedDispatcher.onBackPressed() } // The media is gone: back, as the old screen leaves (its Memory step too)
                if (!geni) activity.onOptionsItemSelected(item)
            }
        }
    }

    /** The Geni actions of a Geni photo, document or video of a person (edit details, set as main, tag, untag), as the Media page offers them. */
    private fun geniMenu(activity: MediaActivity, media: Media, person: Person?): List<MediaCardAction> {
        if (person == null) return emptyList()
        val menu = PopupMenu(activity, activity.window.decorView).menu
        GeniPhotoEditor.addMenuItem(activity, menu, person, media) { if (!activity.isFinishing) activity.refresh() }
        menu.removeItem(7) // No "Make media" nor "Make shared media": every media stays as it is
        menu.removeItem(8)
        return (0 until menu.size()).map { menu.getItem(it) }.map { item ->
            MediaCardAction(item.title.toString(), ProfileIcons.edit, false) { menu.performIdentifierAction(item.itemId, 0) }
        }
    }

    private class Actions(val activity: MediaActivity, val holder: Holder) : MediaCardActions {

        private fun find(root: View?, match: (View) -> Boolean): View? {
            if (root == null) return null
            if (match(root)) return root
            if (root is ViewGroup) for (i in 0 until root.childCount) find(root.getChildAt(i), match)?.let { return it }
            return null
        }

        private val box get() = activity.findViewById<ViewGroup>(R.id.detail_box)

        override fun back() = activity.onBackPressedDispatcher.onBackPressed()

        override fun openFile() {
            find(box) { it.getTag(R.id.tag_object) == IMAGE_TAG }?.performClick()
        }

        override fun openUser(user: MediaUser) {
            user.geniUrl?.let { url -> // A profile tagged on Geni, not in the tree: its page there
                val safe = runCatching { java.net.URI(url) }.getOrNull()?.let { it.scheme == "https" && it.host.equals(Geni.config.host, ignoreCase = true) } == true
                if (safe) runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
                return
            }
            val person = user.person
            if (person != null) { // The Profile card, not the old Facts page the old row opens
                Memory.setLeader(person)
                activity.startActivity(Intent(activity, ProfileActivity::class.java))
                return
            }
            // The old cabinet row, when the old screen placed one (a shared media, or a simple one opened alone)
            val index = holder.card?.users?.indexOf(user) ?: return
            val cabinet = find(box) { it.id == R.id.cabinet_box } as? ViewGroup
            cabinet?.getChildAt(index)?.let { it.performClick(); return }
            val screen = when (user.record) {
                is Family -> app.familygem.detail.FamilyActivity::class.java
                is Source -> app.familygem.detail.SourceActivity::class.java
                is Note -> NoteActivity::class.java
                is Media -> MediaActivity::class.java
                else -> return
            }
            Memory.setLeader(user.record)
            activity.startActivity(Intent(activity, screen))
        }

        override fun openNote(note: Note) {
            find(box) { it.getTag(R.id.tag_object) === note }?.performClick() ?: run {
                Memory.add(note)
                activity.startActivity(Intent(activity, NoteActivity::class.java))
            }
        }
    }
}
