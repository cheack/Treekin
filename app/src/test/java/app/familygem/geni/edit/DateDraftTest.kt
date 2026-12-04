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

    private fun local(text: String) = DateDraft.parse(text, local = true)

    @Test
    fun aLocalTreeTakesApartEstimatedCalculatedOpenAndPhraseDates() {
        assertEquals(DatePoint(year = "1900", qualifier = "EST"), local("EST 1900").start)
        assertEquals(DatePoint(day = "3", month = 5, year = "1900", qualifier = "CAL"), local("CAL 3 MAY 1900").start)
        assertEquals(DateMode.FROM, local("FROM 1870").mode)
        assertEquals(DateMode.TO, local("TO 1900").mode)
        assertEquals(DateDraft(DateMode.PHRASE, text = "spring 1871"), local("(spring 1871)"))
        listOf("EST 1900", "CAL 3 MAY 1900", "FROM 1870", "TO MAR 1900", "(spring 1871)", "INT 1900 (about then)", "BET EST 1900 AND 1910", "FROM 1850 TO 1855")
            .forEach { assertEquals(it, local(it).gedcom()) }
        assertEquals("(c. 1871)", DateDraft(DateMode.PHRASE, text = " c. 1871 ").gedcom())
        assertEquals("", DateDraft(DateMode.PHRASE).gedcom())
        // A form this editor cannot take apart stays a text
        assertEquals(DateMode.TEXT, local("INT (about then)").mode)
    }

    @Test
    fun aGeniTreeKeepsThoseFormsAsTexts() {
        listOf("EST 1900", "CAL 1900", "FROM 1870", "TO 1900", "(spring 1871)").forEach {
            assertEquals(it, DateMode.TEXT, DateDraft.parse(it).mode)
            assertEquals(it, DateDraft.parse(it).gedcom())
        }
    }

    @Test
    fun aQualifierReplacesAboutAndTheModeChangeKeepsThePoint() {
        assertEquals("EST 1900", DatePoint(year = "1900", qualifier = "EST").gedcom())
        assertEquals("ABT 1900", DatePoint(year = "1900", circa = true, qualifier = "EST").gedcom())
        assertEquals("FROM EST 1900", local("EST 1900").withMode(DateMode.FROM).gedcom())
        assertEquals(DateDraft(DateMode.EXACT), local("(spring 1871)").withMode(DateMode.EXACT)) // A phrase has no points to keep
    }

    @Test
    fun interpretedDateIsTakenApartAndRoundTrips() {
        val draft = local("INT 12 MAR 1900 (About Then)")
        assertEquals(DateMode.INTERPRETED, draft.mode)
        assertEquals(DatePoint("12", 3, "1900"), draft.start)
        assertEquals("About Then", draft.text)
        assertEquals("INT 12 MAR 1900 (About Then)", draft.gedcom())
        assertEquals("INT 1900", DateDraft(DateMode.INTERPRETED, DatePoint(year = "1900")).gedcom())
        assertEquals("", DateDraft(DateMode.INTERPRETED, text = "x").gedcom())
        assertEquals(DateMode.TEXT, DateDraft.parse("INT 1900 (about then)").mode) // Not on a Geni tree
    }

    @Test
    fun selectingTheCurrentModeChangesNothing() {
        val phrase = DateDraft(DateMode.PHRASE, text = "spring 1871")
        assertEquals(phrase, phrase.withMode(DateMode.PHRASE))
        val range = DateDraft(DateMode.BETWEEN, DatePoint(year = "1937"), DatePoint(year = "1938"))
        assertEquals(range, range.withMode(DateMode.BETWEEN))
    }

    @Test
    fun wellFormedChecksTheFieldsWithoutGeni() {
        assertFalse(DateDraft(DateMode.EXACT, DatePoint(day = "12")).isWellFormed) // Would read as the year 12
        assertFalse(DateDraft(DateMode.EXACT, DatePoint(month = 3)).isWellFormed)
        assertFalse(DateDraft(DateMode.BETWEEN, DatePoint(year = "1937")).isWellFormed) // Half a range
        assertFalse(DateDraft(DateMode.FROM, DatePoint(day = "3", year = "1900")).isWellFormed)
        assertFalse(DateDraft(DateMode.INTERPRETED, DatePoint(day = "3")).isWellFormed)
        assertTrue(DateDraft().isWellFormed)
        assertTrue(DateDraft(DateMode.PHRASE, text = "spring").isWellFormed)
        assertTrue(DateDraft(DateMode.EXACT, DatePoint(year = "1900", qualifier = "EST")).isWellFormed)
        assertTrue(DateDraft(DateMode.FROM, DatePoint(year = "1870")).isWellFormed) // Geni cannot read it, GEDCOM can
        assertTrue(DateDraft(DateMode.BETWEEN, DatePoint(year = "1937"), DatePoint(year = "1938")).isWellFormed)
    }
}
