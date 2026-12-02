package app.familygem.geni.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import app.familygem.geni.GeniAppearance
import app.familygem.geni.GeniSettings
import app.familygem.geni.ui.theme.resolveColors
import app.familygem.geni.ui.theme.wallpaperScheme
import app.familygem.geni.ui.theme.TreekinPreferredTheme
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
        val wallpaperColors = GeniSettings.wallpaperColors(view.context)
        val wallpaper = if (themed) wallpaperScheme(view.context, dark, wallpaperColors) else null
        // The activity is rebuilt when it comes back after the option changed; activities without a themed screen are left alone
        if (themed) view.context.activity()?.let { GeniAppearance.wallpaperShown(it, wallpaperColors) }
        view.setBackgroundColor(resolveColors(wallpaper, dark).background.toArgb())
        view.setContent { if (themed) TreekinPreferredTheme(content) else content() }
    }

    private tailrec fun Context.activity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.activity()
        else -> null
    }

    /**
     * The callback for `BaseFragment.interfacer`: pads [view] for the system bars and the display cutout once (the toolbar already took
     * the top inset). [keyboard] receives whether the soft keyboard is shown, which hides bottom bars. The keyboard of a dialog can hide
     * without a last insets pass that drops its height, so its height counts only while it is shown.
     */
    fun insets(view: ComposeView, keyboard: (Boolean) -> Unit): (Insets) -> Unit = { insets ->
        val root = ViewCompat.getRootWindowInsets(view)
        val open = root?.isVisible(WindowInsetsCompat.Type.ime()) == true
        keyboard(open)
        val bottom = if (open || root == null) insets.bottom
        else root.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()).bottom
        view.updatePadding(insets.left, 0, insets.right, bottom)
    }
}
