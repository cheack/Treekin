package app.familygem.geni.ui

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import app.familygem.geni.GeniSettings

/**
 * The Treekin color tokens as plain ARGB ints, the single source for the View screens in this module and for the Compose theme in `:app`
 * (`TreekinColors` is built from these). [LIGHT] and [DARK] are the frozen brand values (docs/superpowers/plans/ui-foundation/tokens.md);
 * [current] is what a new screen paints with: the brand values, or the same roles taken from the wallpaper when the user chose so.
 */
class TreekinPalette(
    val background: Int, val onBackground: Int, val surface: Int, val onSurfaceVariant: Int, val container: Int,
    val primary: Int, val onPrimary: Int, val primaryContainer: Int, val onPrimaryContainer: Int,
    val warningContainer: Int, val onWarningContainer: Int,
    val error: Int, val onError: Int, val errorContainer: Int, val onErrorContainer: Int,
    val outline: Int, val outlineStrong: Int, val navigation: Int,
    val portraits: List<Int>, val portraitText: Int
) {
    companion object {
        val LIGHT = TreekinPalette(
            background = 0xFFF6F8F3.toInt(), onBackground = 0xFF191D19.toInt(), surface = 0xFFFFFFFF.toInt(), onSurfaceVariant = 0xFF414941.toInt(),
            container = 0xFFE8EEE4.toInt(), primary = 0xFF2E6A3F.toInt(), onPrimary = 0xFFFFFFFF.toInt(),
            primaryContainer = 0xFFB7F0C0.toInt(), onPrimaryContainer = 0xFF002110.toInt(),
            warningContainer = 0xFFFFDDB0.toInt(), onWarningContainer = 0xFF2A1800.toInt(),
            error = 0xFFBA1A1A.toInt(), onError = 0xFFFFFFFF.toInt(), errorContainer = 0xFFFFDAD6.toInt(), onErrorContainer = 0xFF410002.toInt(),
            outline = 0xFFC9D2C6.toInt(), outlineStrong = 0xFF727970.toInt(), navigation = 0xFFE8EEE4.toInt(),
            portraits = listOf(0xFFDCE5F5.toInt(), 0xFFC9D8BE.toInt(), 0xFFFFDDB0.toInt(), 0xFFB7F0C0.toInt()), portraitText = 0xFF191D19.toInt()
        )
        val DARK = TreekinPalette(
            background = 0xFF101410.toInt(), onBackground = 0xFFE1E4DD.toInt(), surface = 0xFF1A211C.toInt(), onSurfaceVariant = 0xFFC1C9BE.toInt(),
            container = 0xFF232B25.toInt(), primary = 0xFF9CDDAA.toInt(), onPrimary = 0xFF00391B.toInt(),
            primaryContainer = 0xFF14522C.toInt(), onPrimaryContainer = 0xFFB7F0C0.toInt(),
            warningContainer = 0xFF5A3A00.toInt(), onWarningContainer = 0xFFFFDDB0.toInt(),
            error = 0xFFFFB4AB.toInt(), onError = 0xFF690005.toInt(), errorContainer = 0xFF5C2B2E.toInt(), onErrorContainer = 0xFFFFDAD6.toInt(),
            outline = 0xFF3B443C.toInt(), outlineStrong = 0xFF8B998C.toInt(), navigation = 0xFF1D211D.toInt(),
            portraits = listOf(0xFF26364D.toInt(), 0xFF2F3B31.toInt(), 0xFF5A3A00.toInt(), 0xFF14522C.toInt()), portraitText = 0xFFE1E4DD.toInt()
        )

        /**
         * The palette every new Treekin screen paints with, Compose or Views: the wallpaper palette on Android 12 and above when the
         * "Wallpaper colors" option is on, else the brand palette. A screen reads it when it is built.
         */
        fun current(context: Context, dark: Boolean): TreekinPalette = of(context, dark, GeniSettings.wallpaperColors(context))

        /** The wallpaper palette when [wallpaperColors] is asked for and the device has one (Android 12+), else the brand palette. */
        fun of(context: Context, dark: Boolean, wallpaperColors: Boolean): TreekinPalette =
            if (wallpaperColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) wallpaper(SystemTones(context), dark)
            else if (dark) DARK else LIGHT

        /**
         * The Treekin roles from the system's tonal palettes (the wallpaper colors), with the tones of the brand palette: primary from the
         * first accent, warning from the third, surfaces from the neutrals. Tones between the system's steps are blended from the two around them.
         */
        fun wallpaper(tones: Tones, dark: Boolean): TreekinPalette {
            fun a1(step: Int) = tones.of(Tone.ACCENT1, step)
            fun a2(step: Int) = tones.of(Tone.ACCENT2, step)
            fun a3(step: Int) = tones.of(Tone.ACCENT3, step)
            fun n1(step: Int) = tones.of(Tone.NEUTRAL1, step)
            fun n2(step: Int) = tones.of(Tone.NEUTRAL2, step)
            fun mix(from: Int, to: Int, ratio: Float) = blend(from, to, ratio)
            val brand = if (dark) DARK else LIGHT // Error colors are not in the wallpaper: they stay the brand's
            return if (!dark) TreekinPalette(
                background = mix(n1(10), n1(50), 0.5f), onBackground = n1(900), surface = n1(0), onSurfaceVariant = n2(700),
                container = mix(n2(50), n2(100), 0.6f), primary = a1(600), onPrimary = a1(0), primaryContainer = a1(100), onPrimaryContainer = a1(900),
                warningContainer = a3(100), onWarningContainer = a3(900),
                error = brand.error, onError = brand.onError, errorContainer = brand.errorContainer, onErrorContainer = brand.onErrorContainer,
                outline = n2(200), outlineStrong = n2(500), navigation = mix(n2(50), n2(100), 0.6f),
                portraits = listOf(a1(100), a2(100), a3(100), n2(100)), portraitText = n1(900)
            ) else TreekinPalette(
                background = mix(n1(1000), n1(900), 0.6f), onBackground = n1(100), surface = mix(n1(900), n1(800), 0.2f), onSurfaceVariant = n2(200),
                container = mix(n2(900), n2(800), 0.6f), primary = a1(200), onPrimary = a1(800), primaryContainer = a1(700), onPrimaryContainer = a1(100),
                warningContainer = a3(700), onWarningContainer = a3(100),
                error = brand.error, onError = brand.onError, errorContainer = brand.errorContainer, onErrorContainer = brand.onErrorContainer,
                outline = mix(n2(800), n2(700), 0.5f), outlineStrong = n2(400), navigation = mix(n1(900), n1(800), 0.4f),
                portraits = listOf(a1(700), a2(700), a3(700), n2(700)), portraitText = n1(100)
            )
        }
    }

    /** True for the brand palettes: screens that keep extra colors of their own (Profile, Sync backlog, Conflict) use them only then. */
    val isBrand: Boolean get() = this === LIGHT || this === DARK
}

/** [from] moved [ratio] of the way to [to], channel by channel (opaque); plain arithmetic, so it runs in JVM unit tests. */
internal fun blend(from: Int, to: Int, ratio: Float): Int {
    fun channel(shift: Int) = ((from shr shift and 0xFF) * (1 - ratio) + (to shr shift and 0xFF) * ratio + 0.5f).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}

/**
 * A tile that stands out from [card] and keeps [text] readable on it (at least 4.5:1): a step from the card towards the text while the
 * text stays readable, else a step away from it. For a portrait tile on a colored card (Home's first upcoming card, the Sync list).
 */
fun tileOn(card: Int, text: Int): Int {
    for (ratio in floatArrayOf(0.25f, 0.2f, 0.15f, 0.1f)) blend(card, text, ratio).let { if (contrast(it, text) >= 4.5) return it }
    return blend(card, if (luminance(text) > luminance(card)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt(), 0.3f)
}

/** WCAG relative luminance of an opaque color. */
internal fun luminance(color: Int): Double {
    fun linear(c: Int) = (c / 255.0).let { if (it <= 0.03928) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
    return 0.2126 * linear(color shr 16 and 0xFF) + 0.7152 * linear(color shr 8 and 0xFF) + 0.0722 * linear(color and 0xFF)
}

/** WCAG contrast ratio of two opaque colors, 1 to 21. */
internal fun contrast(a: Int, b: Int): Double {
    val la = luminance(a)
    val lb = luminance(b)
    return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
}

/**
 * A View screen that reads [TreekinPalette.current] when it is built. It cannot follow a change of the wallpaper colors option while it
 * lives, so `GeniAppearance` rebuilds it when it comes back after one; Compose screens follow the option live and need no marker.
 */
interface WallpaperPainted

/** The five tonal palettes of Android 12's dynamic colors. */
enum class Tone(val resourceName: String) { ACCENT1("accent1"), ACCENT2("accent2"), ACCENT3("accent3"), NEUTRAL1("neutral1"), NEUTRAL2("neutral2") }

/** A tone of a tonal palette: [step] is the system's step, 0 (white) to 1000 (black): 0, 10, 50, 100, 200 ... 900, 1000. */
fun interface Tones {
    fun of(tone: Tone, step: Int): Int
}

/** The device's tones, `android.R.color.system_<palette>_<step>` (Android 12 and above). */
private class SystemTones(private val context: Context) : Tones {
    @SuppressLint("DiscouragedApi") // 65 color resources named by palette and step: looking them up by name keeps one mapping
    override fun of(tone: Tone, step: Int): Int {
        val id = context.resources.getIdentifier("system_${tone.resourceName}_$step", "color", "android")
        return context.getColor(id)
    }
}
