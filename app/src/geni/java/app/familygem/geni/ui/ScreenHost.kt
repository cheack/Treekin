package app.familygem.geni.ui

import android.view.View
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import app.familygem.geni.GeniSettings
import app.familygem.geni.ui.theme.treekinColors
import app.familygem.geni.ui.theme.TreekinPreferredTheme
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.geni.ui.theme.TreekinThemeMode

/**
 * Renders a Compose screen inside the existing fragment stack. The fragment keeps what belongs to `MainActivity`: the drawer, the toolbar
 * and Back (a Compose screen registers no back callback of its own, so the normal and the predictive Back gestures reach the activity).
 *
 * Usage in a fragment's `onViewCreated`:
 * ```
 * ScreenHost.setContent(composeView) { MyScreen(...) }
 * interfacer = ScreenHost.insets(composeView) { keyboardOpen = it }
 * ViewCompat.requestApplyInsets(view)
 * ```
 */
object ScreenHost {

    /** Per page view: the space its content leaves at the bottom for the main bar lying over it, in px. */
    private val underBar = java.util.WeakHashMap<View, androidx.compose.runtime.MutableIntState>()

    private fun underBar(view: View) = underBar.getOrPut(view) { androidx.compose.runtime.mutableIntStateOf(0) }

    /** Per page view: the space its content leaves at the top for the status bar, in px, when the page draws there itself. */
    private val underStatus = java.util.WeakHashMap<View, androidx.compose.runtime.MutableIntState>()

    private fun underStatus(view: View) = underStatus.getOrPut(view) { androidx.compose.runtime.mutableIntStateOf(0) }

    /**
     * Sets the content of [view] inside [TreekinPreferredTheme]. The view is disposed with the lifecycle of the fragment's view,
     * and its background is the theme background so the inset padding is not left transparent over the toolbar color.
     * A screen that still has its own theme passes `themed = false` and gets only the lifecycle, background and insets.
     */
    fun setContent(view: ComposeView, themed: Boolean = true, content: @Composable () -> Unit) {
        view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        val night = (view.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val mode = TreekinThemeMode.fromStored(GeniSettings.storedAppearance(view.context))
        // The same resolution as TreekinPreferredTheme, wallpaper colors included, so no brand strip is left around the content
        val dark = mode.isDark(night)
        view.setBackgroundColor(treekinColors(view.context, dark, themed && GeniSettings.wallpaperColors(view.context)).background.toArgb())
        view.setContent {
            if (themed) TreekinPreferredTheme {
                // The theme follows the wallpaper colors option live: the background behind the insets follows with it
                val background = TreekinTheme.colors.background
                SideEffect { view.setBackgroundColor(background.toArgb()) }
                Provide(view, content)
            } else Provide(view, content)
        }
    }

    @Composable
    private fun Provide(view: View, content: @Composable () -> Unit) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val bottom = with(density) { underBar(view).intValue.toDp() }
        val top = with(density) { underStatus(view).intValue.toDp() }
        androidx.compose.runtime.CompositionLocalProvider(LocalBottomBar provides bottom, LocalStatusBar provides top, content = content)
    }

    /**
     * The callback for `BaseFragment.interfacer`: pads [view] for the system bars and the display cutout once. The top inset is padded only
     * while [top] answers true, that is while no toolbar above the page took it. [keyboard] receives whether the soft keyboard is shown,
     * which hides bottom bars. The keyboard of a dialog can hide without a last insets pass that drops its height, so its height counts
     * only while it is shown.
     */
    fun insets(view: ComposeView, top: () -> Boolean = { false }, keyboard: (Boolean) -> Unit): (Insets) -> Unit = { insets ->
        val root = ViewCompat.getRootWindowInsets(view)
        val open = root?.isVisible(WindowInsetsCompat.Type.ime()) == true
        keyboard(open)
        val system = root?.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())?.bottom
        // More than the system bars left at the bottom: the main bar lies over the page. The content leaves that space itself
        // ([LocalBottomBar]), so it scrolls under the bar; the view is not padded there
        val bar = !open && system != null && insets.bottom > system
        underBar(view).intValue = if (bar) insets.bottom else 0
        // The status bar the same way: a page that draws there itself leaves the space in its content, which scrolls under the blurred strip
        underStatus(view).intValue = if (top()) insets.top else 0
        view.updatePadding(insets.left, 0, insets.right, if (bar) 0 else insets.bottom)
    }
}

/**
 * The height of the main bar lying over the bottom of the page, system bar included; zero where there is none. A page that scrolls adds it
 * after its last item, and keeps its floating buttons above it.
 */
val LocalBottomBar = androidx.compose.runtime.staticCompositionLocalOf { androidx.compose.ui.unit.Dp(0f) }

/**
 * The height of the status bar over a page that has no toolbar and draws under the status bar itself; zero under a toolbar. A page adds it
 * before its first item, so its title starts below the status bar and scrolls under it.
 */
val LocalStatusBar = androidx.compose.runtime.staticCompositionLocalOf { androidx.compose.ui.unit.Dp(0f) }
