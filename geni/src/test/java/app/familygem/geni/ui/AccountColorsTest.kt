package app.familygem.geni.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** The Account screen now takes its colors from [TreekinPalette]; they must stay the values of the Account artboard. */
class AccountColorsTest {

    @Test fun lightKeepsTheArtboardValues() {
        val c = AccountColors.LIGHT
        assertEquals(0xFFF6F8F3.toInt(), c.background); assertEquals(0xFF191D19.toInt(), c.text); assertEquals(0xFF414941.toInt(), c.variant)
        assertEquals(0xFF2E6A3F.toInt(), c.primary); assertEquals(0xFFFFFFFF.toInt(), c.onPrimary); assertEquals(0xFFE8EEE4.toInt(), c.container)
        assertEquals(0xFFFFFFFF.toInt(), c.card); assertEquals(0xFFB7F0C0.toInt(), c.accent); assertEquals(0xFFBA1A1A.toInt(), c.error)
        assertEquals(0xFFFFFFFF.toInt(), c.onError); assertEquals(0xFF727970.toInt(), c.outline); assertEquals(0xFFE8EEE4.toInt(), c.navigation)
    }

    @Test fun darkKeepsTheArtboardValuesExceptOnPrimary() {
        val c = AccountColors.DARK
        assertEquals(0xFF101410.toInt(), c.background); assertEquals(0xFFE1E4DD.toInt(), c.text); assertEquals(0xFFC1C9BE.toInt(), c.variant)
        assertEquals(0xFF9CDDAA.toInt(), c.primary); assertEquals(0xFF232B25.toInt(), c.container); assertEquals(0xFF1A211C.toInt(), c.card)
        assertEquals(0xFF14522C.toInt(), c.accent); assertEquals(0xFFFFB4AB.toInt(), c.error); assertEquals(0xFF690005.toInt(), c.onError)
        assertEquals(0xFF8B998C.toInt(), c.outline); assertEquals(0xFF1D211D.toInt(), c.navigation)
        // The one deliberate change: the shared token (00391B) replaces the Account's 003919, two steps of blue apart
        assertEquals(0xFF00391B.toInt(), c.onPrimary)
    }
}
