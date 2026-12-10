package app.familygem.geni.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadPolicyTest {

    private val day = 24 * 3600 * 1000L
    private fun link(loaded: Boolean, at: Long) = GeniLink(1, "profile-1", "I1", loaded, null, null, at)

    @Test
    fun notLoadedPersonLoads() = assertTrue(LoadPolicy.shouldLoad(link(false, 0), nowMillis = 10 * day))

    @Test
    fun freshPersonSkips() = assertFalse(LoadPolicy.shouldLoad(link(true, 10 * day - 1000), nowMillis = 10 * day))

    @Test
    fun stalePersonLoads() = assertTrue(LoadPolicy.shouldLoad(link(true, 8 * day), nowMillis = 10 * day))

    @Test
    fun personWithoutLinkSkips() = assertFalse(LoadPolicy.shouldLoad(null, nowMillis = 10 * day))

    @Test
    fun openedCardRefreshesAfterAnHour() {
        val hour = 3600 * 1000L
        assertFalse(LoadPolicy.shouldLoad(link(true, 10 * day - hour + 1000), 10 * day, LoadPolicy.OPEN_REFRESH_MILLIS))
        assertTrue(LoadPolicy.shouldLoad(link(true, 10 * day - hour - 1000), 10 * day, LoadPolicy.OPEN_REFRESH_MILLIS))
    }

    @Test
    fun dailyRefreshOnlyOnceADayAndNotOnMeteredNetwork() {
        assertTrue(LoadPolicy.dailyRefreshDue(lastMillis = null, nowMillis = 10 * day, metered = false))
        assertTrue(LoadPolicy.dailyRefreshDue(lastMillis = 9 * day - 1, nowMillis = 10 * day, metered = false))
        assertFalse(LoadPolicy.dailyRefreshDue(lastMillis = 9 * day + 1, nowMillis = 10 * day, metered = false))
        assertFalse(LoadPolicy.dailyRefreshDue(lastMillis = null, nowMillis = 10 * day, metered = true))
    }

    @Test
    fun dailyPassCountsOnlyForTheRootAndDepthItCovered() {
        val info = GeniTreeInfo(1, "profile-1", prefetchDepth = 2)
        val scope = LoadPolicy.dailyRefreshScope(info)
        assertEquals(5L, LoadPolicy.dailyRefreshLast(5L, scope, info))
        assertEquals(null, LoadPolicy.dailyRefreshLast(5L, scope, info.copy(rootGeniId = "profile-7")))
        assertEquals(null, LoadPolicy.dailyRefreshLast(5L, scope, info.copy(prefetchDepth = 3)))
        assertEquals(null, LoadPolicy.dailyRefreshLast(5L, null, info)) // Saved for an older tree with the same ID, or before scopes
    }
}
