package app.familygem.geni.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import app.familygem.geni.ui.theme.TreekinColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wallpaper colors: the shared Treekin roles come from the same scheme as the Material widgets. */
class TreekinSchemeTest {

    @Test fun rolesFollowTheScheme() {
        val scheme = lightColorScheme(primary = Color(0xFF123456), background = Color(0xFFABCDEF), onBackground = Color(0xFF010203),
            primaryContainer = Color(0xFF111111), tertiaryContainer = Color(0xFF222222), error = Color(0xFF333333))
        val colors = TreekinColors.fromScheme(scheme, dark = false)
        assertEquals(scheme.primary, colors.primary)
        assertEquals(scheme.background, colors.background)
        assertEquals(scheme.onBackground, colors.onBackground)
        assertEquals(scheme.primaryContainer, colors.primaryContainer)
        assertEquals(scheme.tertiaryContainer, colors.warningContainer)
        assertEquals(scheme.error, colors.error)
        assertTrue(!colors.isDark)
    }

    @Test fun darkSchemeIsDark() {
        val colors = TreekinColors.fromScheme(darkColorScheme(), dark = true)
        assertTrue(colors.isDark)
        assertEquals(4, colors.portraits.size)
    }

    @Test fun hostBackgroundFollowsTheSameResolution() {
        // The host paints the window behind the content from resolveColors: the wallpaper scheme when there is one, the brand palette otherwise
        val scheme = lightColorScheme(background = Color(0xFFABCDEF))
        assertEquals(Color(0xFFABCDEF), app.familygem.geni.ui.theme.resolveColors(scheme, false).background)
        assertEquals(TreekinColors.light.background, app.familygem.geni.ui.theme.resolveColors(null, false).background)
        assertEquals(TreekinColors.dark.background, app.familygem.geni.ui.theme.resolveColors(null, true).background)
    }
}
