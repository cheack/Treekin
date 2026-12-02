package app.familygem.geni.ui

import app.familygem.geni.ui.theme.TreekinColors
import app.familygem.geni.ui.theme.treekinColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** One palette for everything: the Treekin roles come from a TreekinPalette, and Material's scheme from those roles. */
class TreekinSchemeTest {

    private val wallpaper = TreekinPalette.wallpaper({ tone, step -> (0xFF shl 24) or ((tone.ordinal * 40) shl 16) or (255 - step / 4) }, dark = false)

    @Test fun rolesComeFromThePalette() {
        val colors = TreekinColors.of(wallpaper, dark = false)
        assertEquals(wallpaper.primary, colors.primary.toArgbInt())
        assertEquals(wallpaper.background, colors.background.toArgbInt())
        assertEquals(wallpaper.warningContainer, colors.warningContainer.toArgbInt())
        assertEquals(wallpaper.portraits, colors.portraits.map { it.toArgbInt() })
        assertTrue(!colors.isDark)
    }

    @Test fun brandColorsAreTheBrandPalette() {
        assertEquals(TreekinPalette.LIGHT.background, TreekinColors.light.background.toArgbInt())
        assertEquals(TreekinPalette.DARK.primary, TreekinColors.dark.primary.toArgbInt())
        assertTrue(TreekinColors.dark.isDark)
    }

    @Test fun materialWidgetsUseTheSameRoles() {
        val colors = TreekinColors.of(wallpaper, dark = false)
        val scheme = treekinColorScheme(colors)
        assertEquals(colors.primary, scheme.primary)
        assertEquals(colors.background, scheme.background)
        assertEquals(colors.primaryContainer, scheme.primaryContainer)
    }

    private fun androidx.compose.ui.graphics.Color.toArgbInt() = (alpha * 255 + 0.5f).toInt() shl 24 or ((red * 255 + 0.5f).toInt() shl 16) or
        ((green * 255 + 0.5f).toInt() shl 8) or (blue * 255 + 0.5f).toInt()
}
