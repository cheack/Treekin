package app.familygem.geni.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.familygem.geni.ui.TreekinPalette

/**
 * The colors of the Treekin design, light or dark. Values are measured from the design artboards and match the shipped screens;
 * where the Stage 0 draft differs, see docs/superpowers/plans/ui-foundation/tokens.md.
 */
@Immutable
class TreekinColors(
    val background: Color,
    val onBackground: Color,
    /** Cards and rows. */
    val surface: Color,
    /** Secondary text and icons on [background] and [surface]. */
    val onSurfaceVariant: Color,
    /** Chips, bars and fields that sit on [background]. */
    val container: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    /** Hairlines between rows and around cards. */
    val outline: Color,
    /** Borders of fields and controls: contrast of at least 3:1 against the background. */
    val outlineStrong: Color,
    val navigation: Color,
    /** Backgrounds of the portrait placeholders, with the matching [portraitText]. */
    val portraits: List<Color>,
    val portraitText: Color,
    val isDark: Boolean
) {
    companion object {
        /**
         * The Treekin roles taken from a Material [scheme] (the wallpaper colors), so that shared components and Material widgets on one
         * screen use the same palette. Warning maps to the tertiary container, hairlines to the outline variant.
         */
        fun fromScheme(scheme: ColorScheme, dark: Boolean) = TreekinColors(
            background = scheme.background, onBackground = scheme.onBackground,
            surface = if (dark) scheme.surfaceContainer else scheme.surfaceContainerLowest, onSurfaceVariant = scheme.onSurfaceVariant,
            container = scheme.surfaceContainerHigh, primary = scheme.primary, onPrimary = scheme.onPrimary,
            primaryContainer = scheme.primaryContainer, onPrimaryContainer = scheme.onPrimaryContainer,
            warningContainer = scheme.tertiaryContainer, onWarningContainer = scheme.onTertiaryContainer,
            error = scheme.error, onError = scheme.onError, errorContainer = scheme.errorContainer, onErrorContainer = scheme.onErrorContainer,
            outline = scheme.outlineVariant, outlineStrong = scheme.outline, navigation = scheme.surfaceContainer,
            portraits = listOf(scheme.primaryContainer, scheme.secondaryContainer, scheme.tertiaryContainer, scheme.surfaceContainerHighest),
            portraitText = scheme.onSurface, isDark = dark
        )

        val light = of(TreekinPalette.LIGHT, false)
        val dark = of(TreekinPalette.DARK, true)

        private fun of(p: TreekinPalette, dark: Boolean) = TreekinColors(
            background = Color(p.background), onBackground = Color(p.onBackground), surface = Color(p.surface),
            onSurfaceVariant = Color(p.onSurfaceVariant), container = Color(p.container), primary = Color(p.primary), onPrimary = Color(p.onPrimary),
            primaryContainer = Color(p.primaryContainer), onPrimaryContainer = Color(p.onPrimaryContainer),
            warningContainer = Color(p.warningContainer), onWarningContainer = Color(p.onWarningContainer),
            error = Color(p.error), onError = Color(p.onError), errorContainer = Color(p.errorContainer), onErrorContainer = Color(p.onErrorContainer),
            outline = Color(p.outline), outlineStrong = Color(p.outlineStrong), navigation = Color(p.navigation),
            portraits = p.portraits.map { Color(it) }, portraitText = Color(p.portraitText), isDark = dark
        )
    }
}

/** Spacing in dp: a 4 dp grid plus the 14 dp the design uses between a portrait and its text. */
@Immutable
object TreekinSpacing {
    val xxs: Dp = 2.dp
    val xs: Dp = 4.dp
    val s: Dp = 8.dp
    val m: Dp = 12.dp
    val m14: Dp = 14.dp
    val l: Dp = 16.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
    /** Side margin of a screen. */
    val screen: Dp = 16.dp
    /** The smallest size of anything the user taps. */
    val touchTarget: Dp = 48.dp
}

/** Corner radii of the design: 14 fields, 20 rows and tiles, 28 cards and sheets, fully rounded chips and portraits. */
object TreekinShapes {
    val field = RoundedCornerShape(14.dp)
    val row = RoundedCornerShape(20.dp)
    val card = RoundedCornerShape(28.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val tile = RoundedCornerShape(12.dp)
    val chip = CircleShape
    val portrait = CircleShape
}

/** Durations in milliseconds; both are 0 when the user turned animations off. */
@Immutable
class TreekinMotion(val reduced: Boolean) {
    val state: Int = if (reduced) 0 else 150
    val navigation: Int = if (reduced) 0 else 250
}

/** What a sync indicator says. */
enum class SyncStatus { SYNCED, WAITING, FAILED, CONFLICT }
