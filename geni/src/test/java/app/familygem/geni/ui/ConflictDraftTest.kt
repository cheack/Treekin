package app.familygem.geni.ui

import app.familygem.geni.sync.FieldConflict
import org.junit.Assert.assertEquals
import org.junit.Test

class ConflictDraftTest {

    private val death = FieldConflict("DEATH", "1960, Tula", "1961, Moscow")
    private val name = FieldConflict("NAMES", "Ivan", "Ivan Petrovich", "Ivan" to "Petrovich", "Ivan Petrovich" to null)

    private fun draft(vararg fields: FieldConflict, mine: Set<String>) = ConflictDraft(fields.associateBy { it.group }, mine)

    @Test
    fun choicesStayWhereTheValuesAreTheSame() {
        val (kept, review) = draft(death, name, mine = setOf("DEATH")).restore(listOf(name, death))
        assertEquals(setOf("DEATH"), kept)
        assertEquals(emptySet<String>(), review)
    }

    @Test
    fun aChangedGroupGoesBackToGeniAndIsListedForReview() {
        val changed = death.copy(geni = "1962, Kazan")
        val (kept, review) = draft(death, name, mine = setOf("DEATH", "NAMES")).restore(listOf(changed, name))
        assertEquals(setOf("NAMES"), kept)
        assertEquals(setOf("DEATH"), review)
    }

    @Test
    fun aChangedNameSplitCountsAsChangedValues() {
        val resplit = name.copy(geniSplit = "Ivan" to "Petrovich")
        val (kept, review) = draft(name, mine = setOf("NAMES")).restore(listOf(resplit))
        assertEquals(emptySet<String>(), kept)
        assertEquals(setOf("NAMES"), review)
    }

    @Test
    fun aGroupStillToReviewStaysToReviewUntilChosenAgain() {
        val changed = death.copy(geni = "1962, Kazan")
        val first = draft(death, mine = setOf("DEATH")).restore(listOf(changed))
        assertEquals(setOf("DEATH"), first.second)
        // Deferred with the new values and the warning outstanding
        val (kept, review) = ConflictDraft(mapOf("DEATH" to changed), emptySet(), first.second).restore(listOf(changed))
        assertEquals(emptySet<String>(), kept)
        assertEquals(setOf("DEATH"), review)
    }

    @Test
    fun aNewGroupStartsOnGeniWithoutReview() {
        val (kept, review) = draft(death, mine = setOf("DEATH")).restore(listOf(death, name))
        assertEquals(setOf("DEATH"), kept)
        assertEquals(emptySet<String>(), review)
    }
}
