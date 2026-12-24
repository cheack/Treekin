package app.familygem.geni.report

import io.sentry.SentryEvent
import io.sentry.protocol.Message
import io.sentry.protocol.SentryException
import io.sentry.protocol.SentryStackFrame
import io.sentry.protocol.SentryStackTrace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One device cannot use up the free plan, however often the app is started again. */
class DailyLimitTest {

    private var stored = ""
    private var day = 20_000L

    /** As after a restart of the app: only what was stored is known. */
    private fun limit(version: Long = 1) = DailyLimit(version, { day }, { stored }, { stored = it })

    private fun crash(line: Int, type: String = "IllegalStateException") = SentryEvent().apply {
        exceptions = listOf(SentryException().apply {
            this.type = type
            value = "text $line ${System.nanoTime()}" // Not part of the place
            stacktrace = SentryStackTrace(listOf(SentryStackFrame().apply { module = "app.familygem.X"; function = "f"; lineno = line }))
        })
    }

    private fun text(text: String) = SentryEvent().apply { message = Message().apply { formatted = text } }

    @Test
    fun theSameErrorGoesOnceADayAcrossRestarts() {
        assertTrue(limit().event(crash(1)))
        assertFalse(limit().event(crash(1)))
        assertTrue(limit().event(crash(2)))
        assertTrue(limit().event(crash(1, "NullPointerException")))
        day++
        assertTrue(limit().event(crash(1)))
    }

    @Test
    fun anUpdateReportsItAgain() {
        assertTrue(limit(1).event(crash(1)))
        assertTrue(limit(2).event(crash(1)))
    }

    @Test
    fun differentErrorsAreCappedForTheDay() {
        assertEquals(DailyLimit.EVENTS, (1..50).count { limit().event(crash(it)) })
        day++
        assertTrue(limit().event(crash(50)))
    }

    @Test
    fun recordingsHaveTheirOwnCap() {
        assertTrue(limit().event(crash(1)))
        assertEquals(DailyLimit.RECORDINGS, (1..10).count { limit().recording() })
        assertFalse(limit().event(crash(1))) // Counting recordings keeps what was sent
        assertTrue(limit().event(crash(2)))
        day++
        assertTrue(limit().recording())
    }

    @Test
    fun errorsWithoutAStackTraceDifferByTheirTextOrFingerprint() {
        assertTrue(limit().event(text("a")))
        assertTrue(limit().event(text("b")))
        assertFalse(limit().event(text("a")))
        assertTrue(limit().event(text("a").apply { fingerprints = listOf("upload", "ADD_PHOTO", "HTTP 403") }))
        assertFalse(limit().event(text("c").apply { fingerprints = listOf("upload", "ADD_PHOTO", "HTTP 403") }))
    }

    @Test
    fun aBrokenStoreStartsOver() {
        stored = "nonsense"
        assertTrue(limit().event(crash(1)))
        assertFalse(limit().event(crash(1)))
    }
}
