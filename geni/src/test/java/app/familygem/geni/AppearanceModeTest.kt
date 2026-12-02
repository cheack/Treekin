package app.familygem.geni

import androidx.appcompat.app.AppCompatDelegate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceModeTest {

    @Test
    fun storedValuesAreStable() {
        assertEquals("geni_light", AppearanceMode.GENI_LIGHT.stored)
        assertEquals("geni_dark", AppearanceMode.GENI_DARK.stored)
    }

    @Test
    fun parsesEveryStoredValue() {
        for (mode in AppearanceMode.entries) assertEquals(mode, AppearanceMode.fromStored(mode.stored))
    }

    @Test
    fun savedChoicesStayReadable() {
        assertEquals(AppearanceMode.GENI_LIGHT, AppearanceMode.fromStored("geni_light"))
        assertEquals(AppearanceMode.GENI_DARK, AppearanceMode.fromStored("geni_dark"))
        assertEquals(AppearanceMode.GENI_LIGHT, AppearanceMode.fromStored("original")) // Retired: falls back to the default
    }

    @Test
    fun missingOrUnknownIsLight() {
        assertEquals(AppearanceMode.GENI_LIGHT, AppearanceMode.fromStored(null))
        assertEquals(AppearanceMode.GENI_LIGHT, AppearanceMode.fromStored(""))
        assertEquals(AppearanceMode.GENI_LIGHT, AppearanceMode.fromStored("GENI_DARK"))
        assertEquals(AppearanceMode.GENI_LIGHT, AppearanceMode.fromStored("Original"))
        assertEquals(AppearanceMode.GENI_LIGHT, AppearanceMode.fromStored("sepia"))
    }

    @Test
    fun mapsToNightModes() {
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, AppearanceMode.GENI_LIGHT.nightMode)
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, AppearanceMode.GENI_DARK.nightMode)
    }

    @Test
    fun everyModeUsesTheTreekinLook() {
        assertTrue(AppearanceMode.entries.all { it.isGeni })
    }
}
