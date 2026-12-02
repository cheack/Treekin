package app.familygem.geni.ui

import app.familygem.geni.ui.components.initialsOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The one initials rule of every portrait (shared components, Home, People, Profile). */
class InitialsTest {

    @Test
    fun singleScriptNamesTakeTheFirstAndLastWord() {
        assertEquals("MP", initialsOf("Mary Ann Petrova"))
        assertEquals("IP", initialsOf("  Ivan   Petrov "))
        assertEquals("ЮГ", initialsOf("юрий алексеевич гагарин"))
    }

    @Test
    fun mixedScriptNamesStayInTheScriptOfTheFirstWord() {
        assertEquals("YA", initialsOf("Yosef יוסף Al-Qasim القاسم"))
        assertEquals("YA", initialsOf("Yosef Al-Qasim القاسم"))
        assertEquals("יכ", initialsOf("יוסף Yosef כהן"))
        assertEquals("И", initialsOf("Иван Ivan Petrov"))
    }

    @Test
    fun rightToLeftNamesKeepTheirOwnLetters() {
        assertEquals("يا", initialsOf("يوسف القاسم"))
        assertEquals("יכ", initialsOf("יוסף כהן"))
    }

    @Test
    fun oneWordGivesOneLetter() {
        assertEquals("A", initialsOf("anna"))
        assertEquals("A", initialsOf("Anna [unknown]"))
        assertEquals("Y", initialsOf("Yosef יוסף"))
    }

    @Test
    fun blankOrUnusableNamesGiveNone() {
        assertNull(initialsOf(""))
        assertNull(initialsOf("   "))
        assertNull(initialsOf("[no name]"))
        assertNull(initialsOf("? ?"))
    }

    @Test
    fun lettersOutsideTheBasicPlaneStayWhole() {
        // Deseret small letters (two UTF-16 units each) give their capitals, never half a surrogate pair
        val name = String(intArrayOf(0x10428, 0x1042F, ' '.code, 0x10436, 0x10432), 0, 5)
        assertEquals(String(intArrayOf(0x10400, 0x1040E), 0, 2), initialsOf(name))
    }
}
