package app.familygem.geni.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TreeSettingsStateTest {

    private fun state() = TreeSettingsState().apply { reset() }

    @Test fun storedScaleRoundTrips() {
        for (stored in listOf(0, 1, 2, 3, 4, 5, 10, 20, 50, 100)) {
            assertEquals(stored, TreeSettingsState.convert(TreeSettingsState.decode(stored)))
        }
        assertEquals(9, TreeSettingsState.decode(100))
    }

    @Test fun noAncestorsClearsSiblingsAndCousins() {
        val s = state().apply { moveAncestors(0) }
        assertEquals(0, s.uncles)
        assertEquals(0, s.siblings)
        assertEquals(0, s.cousins)
    }

    @Test fun unclesPullAncestorsUp() {
        val s = state().apply { moveAncestors(1); moveUncles(4) }
        assertEquals(4, s.ancestors)
    }

    @Test fun siblingsAndCousinsNeedAnAncestor() {
        val s = state().apply { moveAncestors(0); moveSiblings(1) }
        assertEquals(1, s.ancestors)
        val t = state().apply { moveAncestors(0); moveCousins(2) }
        assertEquals(1, t.ancestors)
    }

    @Test fun releasingUnclesOrCousinsBringsTheOther() {
        val s = state().apply { moveUncles(0); moveCousins(0); moveUncles(2); finishUncles() }
        assertEquals(1, s.cousins)
        val t = state().apply { moveUncles(0); moveCousins(2); finishCousins() }
        assertEquals(1, t.uncles)
    }

    @Test fun resetRestoresUpstreamDefaults() {
        val s = TreeSettingsState().apply { moveAncestors(9); descendants = 9; duplicates = true; numbers = false; reset() }
        assertEquals(3, s.ancestors)
        assertEquals(3, s.descendants)
        assertTrue(s.partners && s.numbers && !s.duplicates)
    }
}
