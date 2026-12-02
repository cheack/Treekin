package app.familygem.geni.ui

import app.familygem.geni.AppearanceMode
import app.familygem.geni.ui.theme.TreekinThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TreekinThemeModeTest {

    @Test fun storedValuesKeepTheirMeaning() {
        assertEquals(TreekinThemeMode.LIGHT, TreekinThemeMode.fromStored("geni_light"))
        assertEquals(TreekinThemeMode.DARK, TreekinThemeMode.fromStored("geni_dark"))
        assertEquals(TreekinThemeMode.SYSTEM, TreekinThemeMode.fromStored("original"))
    }

    @Test fun missingAndUnknownAreLight() {
        assertEquals(TreekinThemeMode.LIGHT, TreekinThemeMode.fromStored(null))
        assertEquals(TreekinThemeMode.LIGHT, TreekinThemeMode.fromStored(""))
        assertEquals(TreekinThemeMode.LIGHT, TreekinThemeMode.fromStored("sepia"))
        assertEquals(AppearanceMode.GENI_LIGHT, AppearanceMode.fromStored("sepia")) // The View screens agree
    }

    @Test fun storedStringsOfTheViewModesAreTheOnesTheThemeReads() {
        assertEquals(TreekinThemeMode.LIGHT, TreekinThemeMode.fromStored(AppearanceMode.GENI_LIGHT.stored))
        assertEquals(TreekinThemeMode.DARK, TreekinThemeMode.fromStored(AppearanceMode.GENI_DARK.stored))
    }

    @Test fun systemFollowsTheDevice() {
        assertTrue(TreekinThemeMode.SYSTEM.isDark(true))
        assertFalse(TreekinThemeMode.SYSTEM.isDark(false))
        assertFalse(TreekinThemeMode.LIGHT.isDark(true))
        assertTrue(TreekinThemeMode.DARK.isDark(false))
    }

    @Test fun nightModeFollowsTheMode() {
        assertEquals(androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO, TreekinThemeMode.LIGHT.nightMode)
        assertEquals(androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES, TreekinThemeMode.DARK.nightMode)
        assertEquals(androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, TreekinThemeMode.SYSTEM.nightMode)
        // The retired stored value reaches the Views as System too, not as Light
        assertEquals(androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, TreekinThemeMode.fromStored("original").nightMode)
    }
}
