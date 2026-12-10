package app.familygem.geni.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import app.familygem.geni.GeniSettings
import app.familygem.geni.ui.TreekinPalette

private val LocalColors = staticCompositionLocalOf { TreekinColors.light }
private val LocalTypography = staticCompositionLocalOf<TreekinTypography> { error("No TreekinTheme") }
private val LocalMotion = staticCompositionLocalOf { TreekinMotion(false) }

/** Access to the Treekin roles of the current theme, next to `MaterialTheme`. */
object TreekinTheme {
    val colors: TreekinColors @Composable @ReadOnlyComposable get() = LocalColors.current
    val typography: TreekinTypography @Composable @ReadOnlyComposable get() = LocalTypography.current
    val motion: TreekinMotion @Composable @ReadOnlyComposable get() = LocalMotion.current
    val spacing get() = TreekinSpacing
    val shapes get() = TreekinShapes

    /** True when the user turned animations off in the system settings. */
    fun reducedMotion(context: Context): Boolean = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
}

/** The Material scheme with the Treekin roles in the slots Material components read. */
internal fun treekinColorScheme(c: TreekinColors): ColorScheme {
    // The one place that names the slots, so a light/dark pair cannot drift apart
    return if (c.isDark) darkColorScheme(
        primary = c.primary, onPrimary = c.onPrimary, primaryContainer = c.primaryContainer, onPrimaryContainer = c.onPrimaryContainer,
        secondary = c.primary, onSecondary = c.onPrimary, secondaryContainer = c.primaryContainer, onSecondaryContainer = c.onPrimaryContainer,
        tertiary = c.primary, onTertiary = c.onPrimary, tertiaryContainer = c.warningContainer, onTertiaryContainer = c.onWarningContainer,
        background = c.background, onBackground = c.onBackground, surface = c.background, onSurface = c.onBackground,
        surfaceVariant = c.container, onSurfaceVariant = c.onSurfaceVariant, error = c.error, onError = c.onError,
        errorContainer = c.errorContainer, onErrorContainer = c.onErrorContainer, outline = c.outlineStrong, outlineVariant = c.outline,
        surfaceContainerLowest = c.background, surfaceContainerLow = c.background, surfaceContainer = c.container,
        surfaceContainerHigh = c.surface, surfaceContainerHighest = c.container
    ) else lightColorScheme(
        primary = c.primary, onPrimary = c.onPrimary, primaryContainer = c.primaryContainer, onPrimaryContainer = c.onPrimaryContainer,
        secondary = c.primary, onSecondary = c.onPrimary, secondaryContainer = c.primaryContainer, onSecondaryContainer = c.onPrimaryContainer,
        tertiary = c.primary, onTertiary = c.onPrimary, tertiaryContainer = c.warningContainer, onTertiaryContainer = c.onWarningContainer,
        background = c.background, onBackground = c.onBackground, surface = c.background, onSurface = c.onBackground,
        surfaceVariant = c.container, onSurfaceVariant = c.onSurfaceVariant, error = c.error, onError = c.onError,
        errorContainer = c.errorContainer, onErrorContainer = c.onErrorContainer, outline = c.outlineStrong, outlineVariant = c.outline,
        surfaceContainerLowest = c.background, surfaceContainerLow = c.background, surfaceContainer = c.container,
        surfaceContainerHigh = c.surface, surfaceContainerHighest = c.container
    )
}

/**
 * The Treekin roles of the palette the View screens use too (`TreekinPalette.of`): the wallpaper's when [wallpaperColors] is on (Android 12+),
 * the brand's otherwise. One source for the theme, the Material widgets and the host's background.
 */
internal fun treekinColors(context: Context, dark: Boolean, wallpaperColors: Boolean): TreekinColors {
    val palette = TreekinPalette.of(context, dark, wallpaperColors)
    // The brand objects themselves: screens with colors of their own (Profile) keep those exactly with the brand palette
    return if (palette.isBrand) (if (dark) TreekinColors.dark else TreekinColors.light) else TreekinColors.of(palette, dark)
}

/**
 * The Treekin theme for Compose screens.
 * @param dark Dark colors; by default the device setting, which already follows the stored appearance through the AppCompat night mode
 * @param wallpaperColors True on Android 12 and above takes the colors from the wallpaper instead of the brand colors (opt-in)
 * @param reducedMotion Zero animation durations; by default the system animation setting
 */
@Composable
fun TreekinTheme(
    dark: Boolean = isSystemInDarkTheme(),
    wallpaperColors: Boolean = false,
    reducedMotion: Boolean = TreekinTheme.reducedMotion(LocalContext.current),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colors = remember(context, dark, wallpaperColors) { treekinColors(context, dark, wallpaperColors) }
    val scheme = remember(colors) { treekinColorScheme(colors) }
    val typography = remember(context) { TreekinTypography.of(context) }
    val shapes = remember {
        // Material's own corner sizes: widgets keep their shape; Treekin shapes come from TreekinShapes
        Shapes()
    }
    CompositionLocalProvider(LocalColors provides colors, LocalTypography provides typography, LocalMotion provides TreekinMotion(reducedMotion)) {
        MaterialTheme(colorScheme = scheme, typography = typography.material(), shapes = shapes) {
            val indication = remember(colors) { FocusRing(colors.primary, colors.background, ripple()) }
            CompositionLocalProvider(LocalIndication provides indication, content = content)
        }
    }
}

/** The theme chosen in the settings: Light, Dark or System, and the wallpaper colors option. */
@Composable
fun TreekinPreferredTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val mode = TreekinThemeMode.fromStored(GeniSettings.storedAppearance(context))
    TreekinTheme(dark = mode.isDark(isSystemInDarkTheme()), wallpaperColors = rememberWallpaperColors(), content = content)
}

/**
 * The wallpaper colors option as state: a screen already built recomposes in the new colors when the option changes (Account), so
 * no activity has to be rebuilt for it.
 */
@Composable
fun rememberWallpaperColors(): Boolean {
    val context = LocalContext.current
    val on = remember { mutableStateOf(GeniSettings.wallpaperColors(context)) }
    DisposableEffect(context) {
        on.value = GeniSettings.wallpaperColors(context) // A change between the first read and the listener
        val stop = GeniSettings.observeWallpaperColors(context) { on.value = it }
        onDispose { stop() }
    }
    return on.value
}
