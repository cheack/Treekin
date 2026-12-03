package app.familygem.geni.ui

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
                content()
            } else content()
        }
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
        // Never more than the activity left for the page: with the bar shown that is nothing
        val bottom = if (open || root == null) insets.bottom
        else minOf(insets.bottom, root.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()).bottom)
        view.updatePadding(insets.left, if (top()) insets.top else 0, insets.right, bottom)
    }
}
