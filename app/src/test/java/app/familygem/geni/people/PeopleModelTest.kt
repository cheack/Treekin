package app.familygem.geni.people

import org.folg.gedcom.model.Person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PeopleModelTest {

    private fun person(id: String) = Person().apply { this.id = id }

    private fun entry(id: String, text: String? = id, birth: String? = null, places: String = "", name: String? = null, date: Int = Int.MAX_VALUE,
                      age: Int = Int.MAX_VALUE, birthday: Int = Int.MIN_VALUE, relatives: Int = 0) =
        PersonEntry(person(id), text, name, date, age, birthday, relatives, BirthYears.of(birth), places)

    private fun ids(list: List<PersonEntry>) = list.map { it.person.id }

    @Test
    fun birthYearsOfSingleDates() {
        assertEquals(YearSpan(1905, 1905), BirthYears.of("1905"))
        assertEquals(YearSpan(1905, 1905), BirthYears.of("12 MAR 1905"))
        assertEquals(YearSpan(1972, 1972), BirthYears.of("ABT 1972"))
        assertEquals(YearSpan(1880, 1880), BirthYears.of("EST 1880"))
        assertEquals(YearSpan(1880, 1880), BirthYears.of("CAL 1880"))
        assertEquals(YearSpan(1900, 1900), BirthYears.of("INT 1900 (about then)"))
    }

    @Test
    fun birthYearsOfRangesAndOpenDates() {
        assertEquals(YearSpan(1850, 1860), BirthYears.of("BET 1850 AND 1860"))
        assertEquals(YearSpan(1850, 1860), BirthYears.of("BET 1860 AND 1850"))
        assertEquals(YearSpan(1850, 1860), BirthYears.of("FROM 1850 TO 1860"))
        assertEquals(YearSpan(1900, YearSpan.OPEN_END), BirthYears.of("AFT 1900"))
        assertEquals(YearSpan(YearSpan.OPEN_START, 1900), BirthYears.of("BEF 1900"))
        assertEquals(YearSpan(YearSpan.OPEN_START, 1900), BirthYears.of("TO 1900"))
        assertEquals(YearSpan(1850, 1860), BirthYears.of("BET ABT 1850 AND 1860"))
    }

    @Test
    fun noBirthYear() {
        assertNull(BirthYears.of(null))
        assertNull(BirthYears.of(""))
        assertNull(BirthYears.of("   "))
        assertNull(BirthYears.of("(unknown)"))
        assertNull(BirthYears.of("12 MAR")) // No year
        assertNull(BirthYears.of("MAR"))
    }

    @Test
    fun bornFilterIsInclusiveAndUsesTheBirthRecord() {
        val all = listOf(
            entry("exact", birth = "1900"), entry("edge", birth = "1950"), entry("out", birth = "1951"), entry("approx", birth = "ABT 1920"),
            entry("range", birth = "BET 1940 AND 1960"), entry("before", birth = "BEF 1890"), entry("after", birth = "AFT 1949"),
            entry("unknown"), entry("phrase", birth = "(unknown)")
        )
        val found = PeopleSearch.filter(all, PeopleFilter(bornFrom = 1900, bornTo = 1950))
        assertEquals(listOf("exact", "edge", "approx", "range", "after"), ids(found))
        assertEquals(listOf("before"), ids(PeopleSearch.filter(all, PeopleFilter(bornTo = 1850))))
        assertEquals(listOf("out", "range", "after"), ids(PeopleSearch.filter(all, PeopleFilter(bornFrom = 1951))))
        assertEquals(all.size, PeopleSearch.filter(all, PeopleFilter()).size)
    }

    @Test
    fun queryMatchesEveryWordAndPlaceAndBornCombine() {
        val all = listOf(
            entry("I1", text = "fyodor petrov 1905 tula", birth = "1905", places = "tula"),
            entry("I2", text = "ivan petrov 1960 moscow", birth = "1960", places = "moscow\ntula, russia"),
            entry("I3", text = "anna orlova 1930 tula", birth = "1930", places = "tula"),
            entry("I4", text = null)
        )
        assertEquals(listOf("I1", "I2"), ids(PeopleSearch.filter(all, PeopleFilter(query = "  PETROV "))))
        assertEquals(listOf("I1"), ids(PeopleSearch.filter(all, PeopleFilter(query = "petrov tula"))))
        assertEquals(listOf("I1", "I2", "I3"), ids(PeopleSearch.filter(all, PeopleFilter(place = "TULA"))))
        assertEquals(listOf("I2"), ids(PeopleSearch.filter(all, PeopleFilter(query = "petrov", place = "russia", bornFrom = 1950))))
        assertEquals(emptyList<String>(), ids(PeopleSearch.filter(all, PeopleFilter(query = "petrov", bornTo = 1900))))
        assertEquals(listOf("I1"), ids(PeopleSearch.filter(all, PeopleFilter(query = "petrov", bornTo = 1950))))
    }

    @Test
    fun filteringFlags() {
        assertEquals(false, PeopleFilter().isFiltering)
        assertEquals(false, PeopleFilter(query = "  ").isFiltering)
        assertEquals(true, PeopleFilter(bornTo = 1900).isFiltering)
        assertEquals(true, PeopleFilter(place = "x").isFiltering)
    }

    @Test
    fun sortPutsMissingValuesLastInBothDirections() {
        val all = listOf(entry("a", name = "b"), entry("b"), entry("c", name = "a"))
        assertEquals(listOf("c", "a", "b"), ids(PeopleSort.sort(all, PeopleOrder(SortKey.SURNAME), true)))
        assertEquals(listOf("a", "c", "b"), ids(PeopleSort.sort(all, PeopleOrder(SortKey.SURNAME, descending = true), true)))
        val dated = listOf(entry("a", date = 19500101), entry("b"), entry("c", date = 19000101))
        assertEquals(listOf("c", "a", "b"), ids(PeopleSort.sort(dated, PeopleOrder(SortKey.DATE), true)))
        assertEquals(listOf("a", "c", "b"), ids(PeopleSort.sort(dated, PeopleOrder(SortKey.DATE, true), true)))
        val aged = listOf(entry("a", age = 100), entry("b"), entry("c", age = 5))
        assertEquals(listOf("c", "a", "b"), ids(PeopleSort.sort(aged, PeopleOrder(SortKey.AGE), true)))
        assertEquals(listOf("a", "c", "b"), ids(PeopleSort.sort(aged, PeopleOrder(SortKey.AGE, true), true)))
    }

    @Test
    fun sortBirthdayRelativesAndIds() {
        val birthdays = listOf(entry("far", birthday = -300), entry("none"), entry("soon", birthday = -3), entry("today", birthday = 0))
        assertEquals(listOf("today", "soon", "far", "none"), ids(PeopleSort.sort(birthdays, PeopleOrder(SortKey.BIRTHDAY), true)))
        assertEquals(listOf("far", "soon", "today", "none"), ids(PeopleSort.sort(birthdays, PeopleOrder(SortKey.BIRTHDAY, true), true)))
        val kin = listOf(entry("a", relatives = 2), entry("b", relatives = 9), entry("c", relatives = 2))
        assertEquals(listOf("a", "c", "b"), ids(PeopleSort.sort(kin, PeopleOrder(SortKey.RELATIVES), true)))
        assertEquals(listOf("b", "a", "c"), ids(PeopleSort.sort(kin, PeopleOrder(SortKey.RELATIVES, true), true)))
        val numbered = listOf(entry("I10"), entry("I2"), entry("I1"))
        assertEquals(listOf("I1", "I2", "I10"), ids(PeopleSort.sort(numbered, PeopleOrder(SortKey.ID), true)))
        assertEquals(listOf("I1", "I10", "I2"), ids(PeopleSort.sort(numbered, PeopleOrder(SortKey.ID), false)))
        assertEquals(listOf("I10", "I2", "I1"), ids(PeopleSort.sort(numbered, PeopleOrder(SortKey.ID, true), true)))
        assertEquals(ids(numbered), ids(PeopleSort.sort(numbered, null, true)))
    }

    @Test
    fun choosingTheSameSortTurnsItOver() {
        assertEquals(PeopleOrder(SortKey.AGE, true), PeopleOrder(SortKey.AGE).choose(SortKey.AGE))
        assertEquals(PeopleOrder(SortKey.AGE), PeopleOrder(SortKey.AGE, true).choose(SortKey.AGE))
        assertEquals(PeopleOrder(SortKey.DATE), PeopleOrder(SortKey.AGE, true).choose(SortKey.DATE))
    }

    @Test
    fun numericIds() {
        assertEquals(true, PeopleSearch.idsAreNumeric(listOf("I1", "P22")))
        assertEquals(false, PeopleSearch.idsAreNumeric(listOf("I1", "ABC")))
    }

    private fun details(birth: String?, death: String?, place: String?) =
        PeopleEntries.details(LifeLine(birth, death, place), { "born $it" }, { "died $it" })

    @Test
    fun detailsIsolateDatesAndPlaces() {
        val lri = '\u2066'; val fsi = '\u2068'; val pdi = '\u2069'
        // A range is one left-to-right run: in a right-to-left row it still reads 1905 – 1972 with "?" on 1972
        assertEquals("${lri}1905 – 1972?$pdi · ${fsi}Tula$pdi", details("1905", "1972?", "Tula"))
        // A single date: the label keeps its own direction, the year inside it is left-to-right
        assertEquals("${fsi}born ${lri}1965$pdi$pdi", details("1965", null, null))
        assertEquals("${fsi}died ${lri}2001?$pdi$pdi", details(null, "2001?", null))
        // An Arabic place takes its own direction
        assertEquals("${fsi}born ${lri}1975$pdi$pdi · ${fsi}حيفا$pdi", details("1975", null, "حيفا"))
        assertEquals("${fsi}Tula$pdi", details(null, null, "Tula"))
        assertEquals("", details(null, null, null))
    }
}
