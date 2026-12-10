package app.familygem.geni.home

import android.view.View
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import app.familygem.constant.Choice
import app.familygem.geni.families.FamilyListFragment
import app.familygem.geni.people.PeopleFragment
import app.familygem.geni.ui.BackdropBlurView
import app.familygem.geni.ui.ScreenHost
import app.familygem.geni.ui.SystemBars
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.main.BaseFragment
import app.familygem.main.DiagramFragment
import app.familygem.main.MainActivity

/**
 * The navigation of the main screen, outside the pages: a bottom bar below 600 dp of window width, a start rail from 600 dp.
 * It shows for the four destinations (Home, Tree, People, Account) of a normal session; a picker, or a drawer page like Media, has none.
 * It also tells the page on screen which insets are left for it, so the system bars are padded once: the rail takes the start inset; the bar lies
 * over the bottom of the page, which gets the bar's height as its bottom inset and can scroll under it. From Android 12 the bar shows the page
 * blurred through its palette color ([BackdropBlurView]); before, the color is opaque. A phone's keyboard hides the bar; the rail stays.
 * Home, People and Account have their own titles: the shared [toolbar] is hidden for them and they take the top inset themselves;
 * the drawer opens from the Tree's menu button.
 */
class MainShell(private val main: MainActivity, private val bar: ComposeView, private val rail: ComposeView, private val toolbar: View) {

    private var tab by mutableStateOf<MainTab?>(null)
    private var wide = isWide(main.resources.configuration.screenWidthDp.toFloat())
    private var keyboard = false
    /** The Tree in full screen: no bar, rail or status strip, and the system bars hidden until swiped in. */
    private var fullScreen = false
    private var fullScreenEnded: (() -> Unit)? = null

    /** The bar and its blurred background. */
    private val box = bar.parent as View
    private val blur = box.findViewById<BackdropBlurView>(app.familygem.R.id.main_bar_blur)
    /** The strip under the status bar, over a page that draws there itself (its own title, no toolbar). */
    private val status = main.findViewById<BackdropBlurView>(app.familygem.R.id.main_status_blur)
    private var statusShown = false

    init {
        blur.source = main.findViewById(app.familygem.R.id.main_content)
        status.source = blur.source
        ScreenHost.setContent(bar) {
            val c = TreekinTheme.colors
            SideEffect {
                bar.setBackgroundColor(android.graphics.Color.TRANSPARENT) // The blur view paints behind the bar and its padding for the system bars
                blur.tint = c.navigation.copy(alpha = BLUR_ALPHA).toArgb()
                blur.opaqueTint = c.navigation.toArgb()
                // The page's own background: with nothing under it the strip is the page itself
                status.tint = c.background.copy(alpha = BLUR_ALPHA).toArgb()
                status.opaqueTint = c.background.toArgb()
            }
            tab?.let { MainNavigationBar(it, Color.Transparent, c.primaryContainer, c.onBackground, c.onSurfaceVariant) { to -> MainTabs.show(main, to) } }
        }
        // The page's bottom inset is the bar's height: a new height (larger text, a wide bar) dispatches the insets again
        box.addOnLayoutChangeListener { v, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) ViewCompat.requestApplyInsets(v.rootView)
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

    private val barShown get() = tab != null && !wide && !keyboard && !fullScreen
    private val railShown get() = tab != null && wide && !fullScreen

    /**
     * Full screen for the Tree, on or off. [ended] runs when it ends from here because another page came on screen, so the Tree can
     * show its own buttons again; it does not run for a call with false.
     */
    fun setFullScreen(on: Boolean, ended: (() -> Unit)? = null) {
        fullScreenEnded = if (on) ended else null
        if (on == fullScreen) return
        fullScreen = on
        val controller = WindowCompat.getInsetsController(main.window, main.window.decorView)
        if (on) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else controller.show(WindowInsetsCompat.Type.systemBars())
        apply()
        ViewCompat.requestApplyInsets(box.rootView) // The page loses or gets back the bar's inset
    }

    /** The page on screen changed. */
    fun show(front: BaseFragment) {
        if (fullScreen && front !is DiagramFragment) {
            val ended = fullScreenEnded
            setFullScreen(false)
            ended?.invoke()
        }
        tab = tabOf(main, front)
        statusShown = ownsTop(main, front)
        apply()
        toolbar.visibility = if (toolbarShown(front)) View.VISIBLE else View.GONE
        statusIcons(front, covered = false)
    }

    /**
     * Status bar icons: light over the dark toolbar, the palette's own over a page drawn under the status bar, and the palette's own
     * while the drawer panel [covered] the page.
     */
    fun statusIcons(front: BaseFragment, covered: Boolean) {
        SystemBars.setIcons(main, status = if (covered || !toolbarShown(front)) SystemBars.Behind.SURFACE else SystemBars.Behind.DARK)
    }

    /** False for the pages that draw under the status bar: the Tree (its own buttons), Home, People and Account (their own titles). */
    fun toolbarShown(front: BaseFragment) = front !is DiagramFragment && !ownsTop(main, front)

    /** The window got narrower or wider (split screen, a foldable). True if the layout changed and the insets must be dispatched again. */
    fun resized(widthPx: Int): Boolean {
        val isWide = isWide(widthPx / main.resources.displayMetrics.density)
        if (isWide == wide) return false
        wide = isWide
        apply()
        return true
    }

    /** The rail from 600 dp, and beside a Profile in a split ([ProfileSplit]), where the window is narrower but the screen is wide. */
    private fun isWide(widthDp: Float) = widthDp >= WIDE_DP || ProfileSplit.isEmbedded(main)

    private fun apply() {
        box.visibility = if (barShown) View.VISIBLE else View.GONE
        rail.visibility = if (railShown) View.VISIBLE else View.GONE
        status.visibility = if (statusShown && !fullScreen) View.VISIBLE else View.GONE
    }

    /**
     * Pads the bar or rail for the system bars and returns what is left of [insets] for the page: the bar's height (system bar included) at the
     * bottom while the bar lies over the page, no start inset beside the rail.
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
        if (status.layoutParams.height != typed.top) status.layoutParams = status.layoutParams.apply { height = typed.top }
        rail.updatePadding(left = if (rtl) 0 else typed.left, top = typed.top, right = if (rtl) typed.right else 0, bottom = typed.bottom)
        var left = insets.left
        var right = insets.right
        var bottom = insets.bottom
        if (barShown) bottom = box.height.takeIf { it > 0 } ?: (typed.bottom + (BAR_DP * main.resources.displayMetrics.density).toInt())
        if (railShown) if (rtl) right = 0 else left = 0
        return Insets.of(left, insets.top, right, bottom)
    }

    companion object {
        private const val WIDE_DP = 600
        /** The bar's height before it was measured: Material's 80 dp. */
        private const val BAR_DP = 80
        /** How much of the palette's navigation color covers the blurred page. */
        private const val BLUR_ALPHA = 0.7f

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

        /** True if [page] has no toolbar above it and pads itself for the status bar and the cutout. A picker keeps the toolbar on every page, except the People list of a person picker and the Media grid of a media picker, which have their own header with a back arrow. */
        fun ownsTop(main: MainActivity, page: BaseFragment) =
            (main.intent.getBooleanExtra(Choice.PERSON, false) && page is PeopleFragment) ||
                (main.intent.getBooleanExtra(Choice.MEDIA, false) && page is app.familygem.geni.media.MediaListFragment) ||
                !picker(main) && (page is HomeFragment || page is PeopleFragment || page is AccountFragment || page is FamilyListFragment ||
                    page is app.familygem.geni.media.MediaListFragment)
    }
}
