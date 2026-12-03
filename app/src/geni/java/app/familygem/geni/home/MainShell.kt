package app.familygem.geni.home

import android.content.res.Configuration
import android.view.View
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import app.familygem.constant.Choice
import app.familygem.geni.GeniSettings
import app.familygem.geni.people.PeopleFragment
import app.familygem.geni.ui.ScreenHost
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.geni.ui.theme.TreekinThemeMode
import app.familygem.main.BaseFragment
import app.familygem.main.DiagramFragment
import app.familygem.main.MainActivity

/**
 * The navigation of the main screen, outside the pages: a bottom bar below 600 dp of window width, a start rail from 600 dp.
 * It shows for the four destinations (Home, Tree, People, Account) of a normal session; a picker, or a drawer page like Media, has none.
 * It also tells the page on screen which insets are left for it, so the system bars are padded once: the bar takes the bottom inset, the rail the
 * start one. A phone's keyboard hides the bar; the rail stays.
 * Home, People and Account have their own titles: the shared [toolbar] is hidden for them and they take the top inset themselves;
 * the drawer opens from the Tree's menu button.
 */
class MainShell(private val main: MainActivity, private val bar: ComposeView, private val rail: ComposeView, private val toolbar: View) {

    private var tab by mutableStateOf<MainTab?>(null)
    private var wide = main.resources.configuration.screenWidthDp >= WIDE_DP
    private var keyboard = false

    init {
        ScreenHost.setContent(bar) {
            val c = TreekinTheme.colors
            SideEffect { bar.setBackgroundColor(c.navigation.toArgb()) } // Behind the padding for the system bars
            tab?.let { MainNavigationBar(it, c.navigation, c.primaryContainer, c.onBackground, c.onSurfaceVariant) { to -> MainTabs.show(main, to) } }
        }
        ScreenHost.setContent(rail) {
            val c = TreekinTheme.colors
            SideEffect { rail.setBackgroundColor(c.navigation.toArgb()) }
            tab?.let {
                MainNavigationRail(it, c.navigation, c.primaryContainer, c.onBackground, c.onSurfaceVariant, c.primary, c.onPrimary) { to -> MainTabs.show(main, to) }
            }
        }
        apply()
    }

    private val barShown get() = tab != null && !wide && !keyboard
    private val railShown get() = tab != null && wide

    /** The page on screen changed. */
    fun show(front: BaseFragment) {
        tab = tabOf(main, front)
        apply()
        toolbar.visibility = if (toolbarShown(front)) View.VISIBLE else View.GONE
        statusIcons(front, covered = false)
    }

    /**
     * Status bar icons: light over the dark toolbar, the palette's own over a page drawn under the status bar, and the palette's own
     * while the drawer panel [covered] the page.
     */
    fun statusIcons(front: BaseFragment, covered: Boolean) {
        val night = (main.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val dark = TreekinThemeMode.fromStored(GeniSettings.storedAppearance(main)).isDark(night)
        WindowCompat.getInsetsController(main.window, main.window.decorView).isAppearanceLightStatusBars =
            (covered || !toolbarShown(front)) && !dark
    }

    /** False for the pages that draw under the status bar: the Tree (its own buttons), Home, People and Account (their own titles). */
    fun toolbarShown(front: BaseFragment) = front !is DiagramFragment && !ownsTop(main, front)

    /** The window got narrower or wider (split screen, a foldable). True if the layout changed and the insets must be dispatched again. */
    fun resized(widthPx: Int): Boolean {
        val isWide = widthPx / main.resources.displayMetrics.density >= WIDE_DP
        if (isWide == wide) return false
        wide = isWide
        apply()
        return true
    }

    private fun apply() {
        bar.visibility = if (barShown) View.VISIBLE else View.GONE
        rail.visibility = if (railShown) View.VISIBLE else View.GONE
    }

    /**
     * Pads the bar or rail for the system bars and returns what is left of [insets] for the page: no bottom inset above the bar, no start inset beside the rail.
     * [window] tells whether the keyboard is shown.
     */
    fun adjust(insets: Insets, window: WindowInsetsCompat?): Insets {
        val typed = window?.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()) ?: insets
        val open = window?.isVisible(WindowInsetsCompat.Type.ime()) == true
        if (open != keyboard) {
            keyboard = open
            apply()
        }
        val rtl = ViewCompat.getLayoutDirection(rail) == ViewCompat.LAYOUT_DIRECTION_RTL
        bar.updatePadding(left = typed.left, right = typed.right, bottom = typed.bottom)
        rail.updatePadding(left = if (rtl) 0 else typed.left, top = typed.top, right = if (rtl) typed.right else 0, bottom = typed.bottom)
        var left = insets.left
        var right = insets.right
        var bottom = insets.bottom
        if (barShown) bottom = 0
        if (railShown) if (rtl) right = 0 else left = 0
        return Insets.of(left, insets.top, right, bottom)
    }

    companion object {
        private const val WIDE_DP = 600

        /** The tab of [front] when the bar or rail shows for it; null for a picker and for pages without a tab (Media, Tree settings). */
        fun tabOf(main: MainActivity, front: BaseFragment): MainTab? = if (picker(main)) null else when (front) {
            is HomeFragment -> MainTab.HOME
            is DiagramFragment -> MainTab.TREE
            is PeopleFragment -> MainTab.PEOPLE
            is AccountFragment -> MainTab.ACCOUNT
            else -> null
        }

        private fun picker(main: MainActivity) =
            listOf(Choice.PERSON, Choice.MEDIA, Choice.NOTE, Choice.SOURCE, Choice.REPOSITORY).any { main.intent.getBooleanExtra(it, false) }

        /** Opens the drawer: the button of a page without a toolbar. */
        fun openDrawer(main: MainActivity) =
            main.findViewById<androidx.drawerlayout.widget.DrawerLayout>(app.familygem.R.id.main_layout).openDrawer(androidx.core.view.GravityCompat.START)

        /** What the drawer button before the title of [page] does; null where the toolbar is shown (it has the drawer button then). */
        fun drawerAction(main: MainActivity, page: BaseFragment): (() -> Unit)? = if (ownsTop(main, page)) ({ openDrawer(main) }) else null

        /** True if [page] has no toolbar above it and pads itself for the status bar and the cutout. A picker keeps the toolbar on every page. */
        fun ownsTop(main: MainActivity, page: BaseFragment) =
            !picker(main) && (page is HomeFragment || page is PeopleFragment || page is AccountFragment)
    }
}
