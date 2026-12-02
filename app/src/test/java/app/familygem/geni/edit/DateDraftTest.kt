package app.familygem.geni.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DateDraftTest {

    private fun roundTrip(text: String) = assertEquals(text, DateDraft.parse(text).gedcom())

    @Test
    fun supportedFormsAreTakenApartAndWrittenBackTheSame() {
        listOf(
            "1937", "MAR 1990", "12 MAR 1960", "ABT 1950", "BEF MAR 1990", "AFT 1901", "BET 1937 AND 1938",
            "BET ABT 1846 AND 1847", "FROM 1850 TO 12 JUN 1855"
        ).forEach(::roundTrip)
        val between = DateDraft.parse("BET ABT 1846 AND 1847")
        assertEquals(DateMode.BETWEEN, between.mode)
        assertEquals(DatePoint(year = "1846", circa = true), between.start)
        assertEquals(DatePoint(year = "1847"), between.end)
        assertEquals(DateMode.FROM_TO, DateDraft.parse("from 1850 to 1855").mode)
    }

    @Test
    fun textTheFormCannotTakeApartIsKeptAsWritten() {
        listOf("FROM 1870", "spring 1871", "EST 1900", "CAL 1890", "INT 1900 (about then)").forEach {
            val draft = DateDraft.parse(it)
            assertEquals(DateMode.TEXT, draft.mode)
            assertEquals(it, draft.gedcom())
        }
        assertFalse(DateDraft.parse("FROM 1870").isSupported)
        assertFalse(DateDraft.parse("spring 1871").isSupported)
    }

    @Test
    fun aModeChosenOverATextStartsEmpty() {
        val draft = DateDraft.parse("spring 1871").withMode(DateMode.BEFORE)
        assertEquals(DateDraft(DateMode.BEFORE), draft)
        assertEquals("", draft.gedcom())
    }

    @Test
    fun switchingModesKeepsThePoints() {
        val draft = DateDraft.parse("BET 1937 AND 1938")
        assertEquals("BEF 1937", draft.withMode(DateMode.BEFORE).gedcom())
        assertEquals("FROM 1937 TO 1938", draft.withMode(DateMode.FROM_TO).gedcom())
    }

    @Test
    fun emptyDatesAreClearsAndHalfRangesAreRefused() {
        assertEquals("", DateDraft().gedcom())
        assertTrue(DateDraft().isSupported)
        assertEquals("", DateDraft(DateMode.BETWEEN).gedcom())
        val half = DateDraft(DateMode.BETWEEN, DatePoint(year = "1937"))
        assertEquals("BET 1937 AND ", half.gedcom())
        assertFalse(half.isSupported)
        // A day needs its month: Geni cannot store "12 1960"
        assertFalse(DateDraft(DateMode.EXACT, DatePoint(day = "12", year = "1960")).isSupported)
        assertTrue(DateDraft(DateMode.EXACT, DatePoint(day = "12", month = 3, year = "1960")).isSupported)
    }

    @Test
    fun aLoneDayOrMonthIsNotAYear() {
        // "12" alone would read as the year 12
        assertFalse(DateDraft(DateMode.EXACT, DatePoint(day = "12")).isSupported)
        assertFalse(DateDraft(DateMode.EXACT, DatePoint(month = 3)).isSupported)
        assertFalse(DateDraft(DateMode.BEFORE, DatePoint(day = "12")).isSupported)
        assertFalse(DateDraft(DateMode.BETWEEN, DatePoint(year = "1937"), DatePoint(day = "3")).isSupported)
        assertFalse(DateDraft(DateMode.EXACT, DatePoint(day = "40", month = 3, year = "1960")).isSupported)
        assertTrue(DateDraft(DateMode.EXACT, DatePoint(month = 3, year = "1960")).isSupported)
        assertTrue(DateDraft(DateMode.EXACT, DatePoint(year = "12")).isSupported) // A year typed as such stays possible
    }
}
