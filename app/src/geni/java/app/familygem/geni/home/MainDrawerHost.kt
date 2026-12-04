package app.familygem.geni.home

import android.content.Intent
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.ImageButton
import androidx.appcompat.widget.Toolbar
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.updatePadding
import androidx.drawerlayout.widget.DrawerLayout
import app.familygem.Global
import app.familygem.R
import app.familygem.SettingsActivity
import app.familygem.geni.families.FamilyListFragment
import app.familygem.geni.people.PeopleFragment
import app.familygem.geni.ui.GeniSyncBacklogActivity
import app.familygem.geni.ui.ScreenHost
import app.familygem.geni.ui.components.DrawerOpener
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.main.BaseFragment
import app.familygem.main.DiagramFragment
import app.familygem.main.GalleryFragment
import app.familygem.main.MainActivity
import app.familygem.main.PersonsFragment
import app.familygem.main.TreeSettingsFragment
import app.familygem.util.TreeUtil
import app.familygem.visitor.MediaList
import app.familygem.geni.R as GR

/**
 * Puts [MainDrawer] in the main screen's drawer panel ([panel], inside [layout], which keeps the gestures, the scrim and Back) and keeps it
 * up to date with the page on screen and the open tree. Navigation and changes to the tree stay in [MainActivity]: the drawer only calls it.
 * The panel pads itself for the system bars and the cutout on its own edge (the right one in right-to-left), takes the keyboard focus to
 * its Close button when it opens and gives it back to the button that opened it when it closes.
 */
class MainDrawerHost(
    private val main: MainActivity, private val shell: MainShell, private val layout: DrawerLayout, private val panel: ComposeView, private val toolbar: Toolbar
) {

    private val state = MainDrawerState()
    private var closeFocus: FocusRequester? = null
    /** What had the focus when the drawer started to open, if it was a View (a toolbar button): it gets it back on close. */
    private var opener: View? = null
    /** The panel covers the page, for the status bar icons. */
    private var covered = false

    private val actions = object : MainDrawerActions {
        override fun close() = layout.closeDrawer(GravityCompat.START)
        override fun rename() = TreeUtil.renameTree(main, Global.settings.openTree) { main.refreshInterface() }
        override fun save() {
            close()
            main.saveTree()
        }

        override fun revert() = main.revertTree()
        override fun open(destination: DrawerDestination) {
            leave()
            when (destination) {
                DrawerDestination.HOME -> MainTabs.show(main, MainTab.HOME)
                DrawerDestination.TREE -> MainTabs.show(main, MainTab.TREE)
                DrawerDestination.PEOPLE -> MainTabs.show(main, MainTab.PEOPLE)
                DrawerDestination.ACCOUNT -> MainTabs.show(main, MainTab.ACCOUNT)
                DrawerDestination.FAMILIES -> main.openMenuItem(R.id.menu_families)
                DrawerDestination.MEDIA -> main.openMenuItem(R.id.menu_media)
                DrawerDestination.TREE_SETTINGS -> main.openMenuItem(R.id.menu_settings)
            }
        }

        override fun goToRoot() {
            leave()
            main.openMenuItem(R.id.menu_diagram) // On the Tree it brings back the root, asking which parents when there are several
        }

        override fun syncBacklog() {
            leave()
            main.startActivity(Intent(main, GeniSyncBacklogActivity::class.java))
        }

        override fun settings() {
            leave()
            main.startActivity(Intent(main, SettingsActivity::class.java))
        }
    }

    /** Closes the drawer for another page or screen: the focus is not given back to a button left behind. */
    private fun leave() {
        DrawerOpener.last = null
        opener = null
        layout.closeDrawer(GravityCompat.START)
    }

    init {
        ScreenHost.setContent(panel) {
            val c = TreekinTheme.colors
            SideEffect { panel.setBackgroundColor(c.navigation.toArgb()) } // Behind the padding for the system bars
            val focus = remember { FocusRequester() }
            closeFocus = focus
            MainDrawer(state, actions, focus)
        }
        // A touch on the panel that no control takes must not reach the page under it
        panel.setOnTouchListener { _, _ -> true }
        layout.setDrawerTitle(GravityCompat.START, main.getString(GR.string.geni_drawer_title))
        layout.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerStateChanged(newState: Int) {
                // Starting to open: remember who had the focus
                if (newState != DrawerLayout.STATE_IDLE && !layout.isDrawerVisible(GravityCompat.START)) opener = main.currentFocus
            }

            override fun onDrawerSlide(drawerView: View, slideOffset: Float) = statusIcons(slideOffset > 0f)

            override fun onDrawerOpened(drawerView: View) {
                refresh()
                panel.post { runCatching { closeFocus?.requestFocus() } }
            }

            override fun onDrawerClosed(drawerView: View) {
                statusIcons(false)
                giveFocusBack()
            }
        })
    }

    /** The status bar icons follow the panel while it covers the page (the toolbar pages have light icons), then the page on screen. */
    private fun statusIcons(cover: Boolean) {
        if (cover == covered) return
        covered = cover
        runCatching { main.frontFragment }.getOrNull()?.let { shell.statusIcons(it, cover) }
    }

    /** The button that opened the drawer gets the focus again: a page's own drawer button, else the toolbar's, else what had it before. */
    private fun giveFocusBack() {
        val before = opener
        opener = null
        if (DrawerOpener.restore()) return
        val target = before?.takeIf { it.isAttachedToWindow && it.isShown } ?: toolbarButton()
        target ?: return
        target.requestFocus()
        val accessibility = main.getSystemService(AccessibilityManager::class.java)
        if (accessibility?.isTouchExplorationEnabled == true)
            target.performAccessibilityAction(AccessibilityNodeInfoCompat.ACTION_ACCESSIBILITY_FOCUS, null)
    }

    /** The toolbar's drawer button, when the toolbar is shown. */
    private fun toolbarButton(): View? {
        if (!toolbar.isShown) return null
        val description = toolbar.navigationContentDescription
        return (0 until toolbar.childCount).map { toolbar.getChildAt(it) }
            .firstOrNull { it is ImageButton && it.contentDescription == description }
    }

    /** Pads the panel for the system bars and the cutout of [window] on its own edges: top, bottom and the start of the screen. */
    fun pad(window: WindowInsetsCompat?) {
        val insets = window?.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()) ?: return
        val rtl = ViewCompat.getLayoutDirection(layout) == ViewCompat.LAYOUT_DIRECTION_RTL
        panel.updatePadding(left = if (rtl) 0 else insets.left, top = insets.top, right = if (rtl) insets.right else 0, bottom = insets.bottom)
    }

    /** Reads the open tree and the page on screen again: tree name, counts, unsaved edits, the selected row and what is listed. */
    fun refresh() {
        val front = runCatching { main.frontFragment }.getOrNull()
        val gedcom = Global.gc
        state.treeName = if (gedcom != null) Global.settings.currentTree?.title ?: "" else null
        if (gedcom != null) {
            state.families = gedcom.families.size
            state.media = MediaList(gedcom).also { gedcom.accept(it) }.list.size
        }
        state.unsaved = gedcom != null && Global.shouldSave
        // By the page and the picker mode, never by the keyboard, which only hides the bar for a while
        state.destinations = front == null || MainShell.tabOf(main, front) == null
        state.selected = front?.let { destinationOf(it) }
        state.rootAction = front is DiagramFragment && gedcom != null && Global.settings.currentTree?.root?.let { gedcom.getPerson(it) } != null
    }

    /** True while the drawer is open or opening. */
    val isOpen get() = layout.isDrawerVisible(GravityCompat.START)

    /** The state shown, for the tests. */
    val shown: MainDrawerState get() = state

    companion object {
        fun destinationOf(page: BaseFragment): DrawerDestination? = when (page) {
            is HomeFragment -> DrawerDestination.HOME
            is DiagramFragment -> DrawerDestination.TREE
            is PeopleFragment, is PersonsFragment -> DrawerDestination.PEOPLE
            is AccountFragment -> DrawerDestination.ACCOUNT
            is FamilyListFragment -> DrawerDestination.FAMILIES
            is GalleryFragment -> DrawerDestination.MEDIA
            is TreeSettingsFragment -> DrawerDestination.TREE_SETTINGS
            else -> null
        }
    }
}
