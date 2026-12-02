package app.familygem.geni.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/** The wallpaper palette keeps the brand's structure: readable text on every surface it pairs, and surfaces in the brand's order. */
class WallpaperPaletteTest {

    /**
     * A wallpaper with a hue per palette. As in the system palettes, step S is the CIE lightness L* = 100 - S / 10 (0 white, 1000 black);
     * each palette tints that gray towards its hue, most in the mid tones.
     */
    private val tones = Tones { tone, step ->
        val lightness = 100.0 - step / 10.0
        val y = if (lightness > 8) ((lightness + 16) / 116).pow(3) else lightness / 903.3
        val gray = (if (y <= 0.0031308) 12.92 * y else 1.055 * y.pow(1 / 2.4) - 0.055)
        val (r, g, b) = when (tone) {
            Tone.ACCENT1 -> Triple(-0.15, 0.0, 0.2)
            Tone.ACCENT2 -> Triple(0.05, -0.05, 0.12)
            Tone.ACCENT3 -> Triple(0.2, 0.0, -0.1)
            Tone.NEUTRAL1 -> Triple(0.0, 0.0, 0.02)
            Tone.NEUTRAL2 -> Triple(-0.02, 0.0, 0.04)
        }
        val tint = sin(PI * lightness / 100)
        fun channel(shift: Double) = ((gray + shift * tint).coerceIn(0.0, 1.0) * 255 + 0.5).toInt()
        (0xFF shl 24) or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
    }

    private fun luminance(color: Int): Double {
        fun linear(c: Int) = (c / 255.0).let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * linear(color shr 16 and 0xFF) + 0.7152 * linear(color shr 8 and 0xFF) + 0.0722 * linear(color and 0xFF)
    }

    private fun contrast(a: Int, b: Int): Double {
        val (light, dark) = luminance(a).let { la -> luminance(b).let { lb -> if (la > lb) la to lb else lb to la } }
        return (light + 0.05) / (dark + 0.05)
    }

    private fun readable(p: TreekinPalette, look: String) {
        val pairs = mapOf(
            "onBackground/background" to (p.onBackground to p.background), "onBackground/surface" to (p.onBackground to p.surface),
            "onSurfaceVariant/surface" to (p.onSurfaceVariant to p.surface), "onBackground/container" to (p.onBackground to p.container),
            "onPrimary/primary" to (p.onPrimary to p.primary), "onPrimaryContainer/primaryContainer" to (p.onPrimaryContainer to p.primaryContainer),
            "onWarningContainer/warningContainer" to (p.onWarningContainer to p.warningContainer),
            "portraitText/portraits" to (p.portraitText to p.portraits.first())
        )
        for ((name, pair) in pairs) assertTrue("$look $name ${contrast(pair.first, pair.second)}", contrast(pair.first, pair.second) >= 4.5)
    }

    @Test fun lightIsReadableAndOrdered() {
        val p = TreekinPalette.wallpaper(tones, dark = false)
        readable(p, "light")
        assertTrue("cards lighter than the background", luminance(p.surface) > luminance(p.background))
        assertTrue("containers darker than the background", luminance(p.container) < luminance(p.background))
        assertEquals(4, p.portraits.size)
    }

    @Test fun darkIsReadableAndOrdered() {
        val p = TreekinPalette.wallpaper(tones, dark = true)
        readable(p, "dark")
        assertTrue("cards lighter than the background", luminance(p.surface) > luminance(p.background))
        assertTrue("containers lighter than the cards", luminance(p.container) > luminance(p.surface))
    }

    @Test fun errorsStayTheBrands() {
        assertEquals(TreekinPalette.LIGHT.error, TreekinPalette.wallpaper(tones, false).error)
        assertEquals(TreekinPalette.DARK.errorContainer, TreekinPalette.wallpaper(tones, true).errorContainer)
    }

    @Test fun onlyTheBrandPalettesAreBrand() {
        assertSame(true, TreekinPalette.LIGHT.isBrand)
        assertSame(false, TreekinPalette.wallpaper(tones, false).isBrand)
    }

    @Test fun portraitTilesOnTheWarningCardKeepTheirInitialsReadable() {
        for (dark in listOf(false, true)) {
            val p = TreekinPalette.wallpaper(tones, dark)
            val tile = tileOn(p.warningContainer, p.onWarningContainer)
            assertTrue("dark=$dark ${contrast(tile, p.onWarningContainer)}", contrast(tile, p.onWarningContainer) >= 4.5)
            assertTrue("dark=$dark the tile stands out from the card", tile != p.warningContainer)
        }
        // A card whose text is already at the limit: the tile steps away from the text instead
        val card = 0xFF6B6B6B.toInt()
        val text = 0xFFFFFFFF.toInt()
        assertTrue(contrast(tileOn(card, text), text) >= contrast(card, text))
    }

    @Test fun blendIsChannelByChannel() {
        assertEquals(0xFF808080.toInt(), blend(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0.5f))
        assertEquals(0xFF102030.toInt(), blend(0xFF102030.toInt(), 0xFFFFFFFF.toInt(), 0f))
    }
}
