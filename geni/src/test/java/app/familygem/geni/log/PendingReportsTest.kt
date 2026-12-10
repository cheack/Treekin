package app.familygem.geni.log

import app.familygem.geni.log.ExitEntry.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PendingReportsTest {

    @Test
    fun newestUnseenCrash() {
        val report = PendingReports.select(listOf(ExitEntry(100, Kind.CRASH, null), ExitEntry(200, Kind.ANR, "Input dispatching timed out")), null, 150)!!
        assertEquals(200L, report.timestamp)
        assertEquals(Kind.ANR, report.kind)
        assertEquals("Input dispatching timed out", report.summary)
    }

    @Test
    fun seenGivesNull() {
        assertNull(PendingReports.select(listOf(ExitEntry(100, Kind.CRASH, null), ExitEntry(150, Kind.ANR, null)), null, 150))
    }

    @Test
    fun markerAndExitEntryAreOneReport() {
        val report = PendingReports.select(listOf(ExitEntry(12_000, Kind.CRASH, "crash")), 10_000L to "IllegalStateException: x", 0)!!
        assertEquals(12_000L, report.timestamp)
        assertEquals(Kind.CRASH, report.kind)
        assertEquals("IllegalStateException: x", report.summary)
    }

    @Test
    fun markerAloneIsCrash() {
        val report = PendingReports.select(emptyList(), 10_000L to "IllegalStateException: x", 0)!!
        assertEquals(10_000L, report.timestamp)
        assertEquals(Kind.CRASH, report.kind)
        assertEquals("IllegalStateException: x", report.summary)
    }

    @Test
    fun seenMarkerGivesNull() {
        assertNull(PendingReports.select(emptyList(), 10_000L to "x", 10_000))
    }

    @Test
    fun lowMemoryIsNoReport() {
        assertNull(PendingReports.select(listOf(ExitEntry(300, Kind.LOW_MEMORY, null)), null, 0))
    }

    @Test
    fun anrAfterMarkerWins() {
        // A crash, then later a freeze: the newest is offered (one offer per start)
        val report = PendingReports.select(listOf(ExitEntry(50_000, Kind.ANR, null)), 10_000L to "x", 0)!!
        assertEquals(Kind.ANR, report.kind)
    }
}
