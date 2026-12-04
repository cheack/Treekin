package app.familygem.geni.families

import org.folg.gedcom.model.Family
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FamilyListModelTest {

    private fun entry(id: String, text: String = id, surname: String? = null, members: Int = 0) =
        FamilyEntry(Family().apply { this.id = id }, id, text = text.lowercase(), surname = surname, members = members)

    private fun ids(list: List<FamilyEntry>) = list.map { it.id }

    private val families = listOf(
        entry("F2", "nikolai petrov anna orlova married tula", "Petrov", 5),
        entry("F10", "pyotr orlov maria orlova", "Orlov", 3),
        entry("F1", "pavel petrov", "Petrov", 2),
        entry("F3", "", null, 0)
    )

    @Test
    fun searchNeedsEveryWordAnywhere() {
        assertEquals(listOf("F2", "F10", "F1", "F3"), ids(FamilySearch.filter(families, "  ")))
        assertEquals(listOf("F2", "F1"), ids(FamilySearch.filter(families, "PETROV")))
        assertEquals(listOf("F2"), ids(FamilySearch.filter(families, "petrov   orlova")))
        assertEquals(listOf("F2"), ids(FamilySearch.filter(families, "tula anna")))
        assertTrue(FamilySearch.filter(families, "petrov maria").isEmpty())
    }

    @Test
    fun idSortIsNumericWhenEveryIdHasDigits() {
        assertEquals(listOf("F1", "F2", "F3", "F10"), ids(FamilySort.sort(families, FamilyOrder(FamilySortKey.ID), true)))
        assertEquals(listOf("F10", "F3", "F2", "F1"), ids(FamilySort.sort(families, FamilyOrder(FamilySortKey.ID, true), true)))
        // As text, "F10" comes before "F2"
        assertEquals(listOf("F1", "F10", "F2", "F3"), ids(FamilySort.sort(families, FamilyOrder(FamilySortKey.ID), false)))
    }

    @Test
    fun surnameSortPutsFamiliesWithoutOneLastInBothDirections() {
        assertEquals(listOf("F10", "F2", "F1", "F3"), ids(FamilySort.sort(families, FamilyOrder(FamilySortKey.SURNAME), true)))
        assertEquals(listOf("F2", "F1", "F10", "F3"), ids(FamilySort.sort(families, FamilyOrder(FamilySortKey.SURNAME, true), true)))
    }

    @Test
    fun membersSortKeepsEqualFamiliesInTheirOrder() {
        val tied = listOf(entry("F1", members = 2), entry("F2", members = 1), entry("F3", members = 2))
        assertEquals(listOf("F2", "F1", "F3"), ids(FamilySort.sort(tied, FamilyOrder(FamilySortKey.MEMBERS), true)))
        assertEquals(listOf("F1", "F3", "F2"), ids(FamilySort.sort(tied, FamilyOrder(FamilySortKey.MEMBERS, true), true)))
    }

    @Test
    fun noOrderKeepsTheTreeOrder() {
        assertEquals(ids(families), ids(FamilySort.sort(families, null, true)))
    }

    @Test
    fun choosingTheSameKeyAgainTurnsTheDirection() {
        val first = FamilyOrder(FamilySortKey.SURNAME)
        assertFalse(first.descending)
        assertTrue(first.choose(FamilySortKey.SURNAME).descending)
        assertFalse(first.choose(FamilySortKey.SURNAME).choose(FamilySortKey.SURNAME).descending)
        assertEquals(FamilyOrder(FamilySortKey.MEMBERS), first.choose(FamilySortKey.MEMBERS))
    }
}
