package app.familygem.geni.ui

import android.content.res.Configuration
import android.graphics.Color
import android.util.TypedValue
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import app.familygem.geni.R

/**
 * The window setup of every Treekin screen, the one App settings had first: edge to edge, transparent status bar, transparent gesture bar
 * and the system's translucent contrast layer behind the three-button bar, with icons that stay readable on the surface behind them.
 *
 * Call [apply] at the start of `onCreate`, before the content is set, so the bars are right in the first frame. The insets stay with the
 * screens (`MainShell.adjust`, `InsetsUtil`, `fitsSystemWindows`, the Login insets listener): this only decides what the bars look like.
 */
object SystemBars {

    /** What shows behind a system bar, which decides its icon color. */
    enum class Behind {
        /** The screen's own palette background (Light, Dark, wallpaper colors): icons follow its luminance. */
        SURFACE,

        /** A dark toolbar, a photo or a black viewer, in Light and Dark alike: icons are always light. */
        DARK
    }

    // Same translucent layers as androidx.activity.enableEdgeToEdge() draws behind the three-button navigation bar
    private val LIGHT_SCRIM = Color.argb(0xE6, 0xFF, 0xFF, 0xFF)
    private val DARK_SCRIM = Color.argb(0x80, 0x1B, 0x1B, 0x1B)

    /**
     * True when the surfaces of [activity] are dark: the app's own Light or Dark, which is not always the system's night mode.
     * Read from the palette overlay `GeniAppearance` applied to the activity theme, so Compose and View screens agree.
     */
    fun isDark(activity: ComponentActivity): Boolean {
        val value = TypedValue()
        return if (activity.theme.resolveAttribute(R.attr.geni_background, value, true) &&
            value.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT
        ) ColorUtils.calculateLuminance(value.data) < 0.5
        else activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }

    /** True when the palette background behind the bars is dark: the brand palette of [isDark], or the wallpaper colors of that mode. */
    fun surfaceIsDark(activity: ComponentActivity): Boolean =
        ColorUtils.calculateLuminance(TreekinPalette.current(activity, isDark(activity)).background) < 0.5

    /**
     * Makes the window edge to edge and sets the icon color of each bar from what is [behind] it.
     * A bar over [Behind.DARK] gets no light contrast layer in Light mode, which would hide its light icons.
     */
    fun apply(activity: ComponentActivity, status: Behind = Behind.SURFACE, navigation: Behind = Behind.SURFACE) {
        val surfaceDark = surfaceIsDark(activity)
        val statusDark = status == Behind.DARK || surfaceDark
        val navigationDark = navigation == Behind.DARK || surfaceDark
        activity.enableEdgeToEdge(
            SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { statusDark },
            SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { navigationDark }
        )
        setIcons(activity, status, navigation)
    }

    /** Sets only the icon colors, for a screen whose [Behind] changes while it is open (a toolbar that comes and goes). */
    fun setIcons(activity: ComponentActivity, status: Behind = Behind.SURFACE, navigation: Behind = Behind.SURFACE) {
        val surfaceDark = surfaceIsDark(activity)
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            isAppearanceLightStatusBars = status == Behind.SURFACE && !surfaceDark
            isAppearanceLightNavigationBars = navigation == Behind.SURFACE && !surfaceDark
        }
    }
}
