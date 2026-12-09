package app.familygem.geni.media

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
import androidx.core.view.ViewCompat
import androidx.lifecycle.lifecycleScope
import app.familygem.Global
import app.familygem.Memory
import app.familygem.R
import app.familygem.constant.Choice
import app.familygem.constant.Extra
import app.familygem.detail.MediaActivity
import app.familygem.geni.home.MainShell
import app.familygem.geni.ui.ScreenHost
import app.familygem.main.BaseFragment
import app.familygem.main.MainActivity
import app.familygem.util.MediaUtil
import app.familygem.util.TreeUtil
import app.familygem.util.Util
import app.familygem.visitor.FindStack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Treekin's Media screen: the tree's photos and documents in a grid. A tap opens the Media card, a long press offers Delete.
 * Launched as a media picker (`Choice.MEDIA`) it lists the shared media and a tap returns the chosen one.
 * It takes the place of upstream's `GalleryFragment` on the same drawer entry and in the picker.
 */
class MediaListFragment : BaseFragment(R.layout.geni_media_list_fragment), MediaListActions {

    private var entries by mutableStateOf<List<MediaEntry>?>(null)
    private var building: Job? = null

    /** The activity was opened to choose a shared media. */
    private val picking get() = activity?.intent?.getBooleanExtra(Choice.MEDIA, false) == true

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val composeView = view.findViewById<ComposeView>(R.id.geni_media_list_content)
        val main = requireActivity() as MainActivity
        ScreenHost.setContent(composeView) {
            MediaListScreen(entries, this, if (picking) null else MainShell.drawerAction(main, this),
                if (picking) ({ requireActivity().onBackPressedDispatcher.onBackPressed() }) else null)
        }
        // No toolbar above: the page pads the status bar itself. The side margins live in the grid
        interfacer = ScreenHost.insets(composeView, top = { MainShell.ownsTop(main, this) }) {}
        ViewCompat.requestApplyInsets(view)
    }

    override fun onDestroyView() {
        // Nothing may keep the destroyed views: the insets callback captures the grid
        interfacer = null
        building?.cancel()
        super.onDestroyView()
    }

    /** The screen has its own header. */
    override fun updateToolbar(bar: ActionBar, menu: Menu, inflater: MenuInflater) {
        bar.title = ""
    }

    /** Rebuilt at every return: a media edited, added or deleted elsewhere shows up at once. */
    override fun onResume() {
        mayShow = true
        super.onResume()
    }

    /** Collects the media and their owners off the main thread; an older collection is dropped. */
    override fun showContent() {
        val gedcom = Global.gc ?: return
        val sharedOnly = picking
        val unnamed = getString(R.string.no_name)
        building?.cancel()
        building = viewLifecycleOwner.lifecycleScope.launch {
            entries = withContext(Dispatchers.Default) { MediaEntries.build(gedcom, sharedOnly, unnamed) }
        }
    }

    // MediaListActions

    override fun open(entry: MediaEntry) {
        val media = entry.media
        if (picking) { // Returns the ID of the shared media to the asker
            requireActivity().apply {
                setResult(Activity.RESULT_OK, Intent().putExtra(Extra.MEDIA_ID, media.id))
                finish()
            }
            return
        }
        val intent = Intent(context, MediaActivity::class.java)
        if (media.id != null) Memory.setLeader(media) // A shared media
        else { // A simple media: its stack leads to the record that holds it
            FindStack(Global.gc, media, true)
            intent.putExtra(Extra.ALONE, true)
        }
        startActivity(intent)
    }

    override fun delete(entry: MediaEntry) {
        Util.confirmDelete(requireContext()) {
            TreeUtil.save(true, *MediaUtil.deleteMedia(entry.media))
            showContent()
            (requireActivity() as MainActivity).refreshInterface()
        }
    }
}
