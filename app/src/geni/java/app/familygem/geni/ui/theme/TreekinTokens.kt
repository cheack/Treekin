package app.familygem.geni.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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

        val light = TreekinColors(
            background = Color(0xFFF6F8F3), onBackground = Color(0xFF191D19), surface = Color.White, onSurfaceVariant = Color(0xFF414941),
            container = Color(0xFFE8EEE4), primary = Color(0xFF2E6A3F), onPrimary = Color.White,
            primaryContainer = Color(0xFFB7F0C0), onPrimaryContainer = Color(0xFF002110),
            warningContainer = Color(0xFFFFDDB0), onWarningContainer = Color(0xFF2A1800),
            error = Color(0xFFBA1A1A), onError = Color.White, errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
            outline = Color(0xFFC9D2C6), outlineStrong = Color(0xFF727970), navigation = Color(0xFFE8EEE4),
            portraits = listOf(Color(0xFFDCE5F5), Color(0xFFC9D8BE), Color(0xFFFFDDB0), Color(0xFFB7F0C0)), portraitText = Color(0xFF191D19), isDark = false
        )
        val dark = TreekinColors(
            background = Color(0xFF101410), onBackground = Color(0xFFE1E4DD), surface = Color(0xFF1A211C), onSurfaceVariant = Color(0xFFC1C9BE),
            container = Color(0xFF232B25), primary = Color(0xFF9CDDAA), onPrimary = Color(0xFF00391B),
            primaryContainer = Color(0xFF14522C), onPrimaryContainer = Color(0xFFB7F0C0),
            warningContainer = Color(0xFF5A3A00), onWarningContainer = Color(0xFFFFDDB0),
            error = Color(0xFFFFB4AB), onError = Color(0xFF690005), errorContainer = Color(0xFF5C2B2E), onErrorContainer = Color(0xFFFFDAD6),
            outline = Color(0xFF3B443C), outlineStrong = Color(0xFF8B998C), navigation = Color(0xFF1D211D),
            portraits = listOf(Color(0xFF26364D), Color(0xFF2F3B31), Color(0xFF5A3A00), Color(0xFF14522C)), portraitText = Color(0xFFE1E4DD), isDark = true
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
