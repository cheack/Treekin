package app.familygem.geni.report

import app.familygem.geni.api.GeniApiException
import app.familygem.geni.api.GeniAuthRequiredException
import io.sentry.Breadcrumb
import io.sentry.ScreenshotStrategyType
import io.sentry.SentryEvent
import io.sentry.SentryOptions
import io.sentry.SentryReplayEvent
import io.sentry.protocol.Device
import io.sentry.protocol.Message
import io.sentry.protocol.SentryException
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileNotFoundException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Date

/** Nothing about a person leaves the device in an automatic error report. */
class ErrorReportsTest {

    private fun clean(text: String) = ErrorText.clean(text)

    @Test
    fun quotedValuesGo() {
        assertEquals("For input string: […]", clean("For input string: \"Ivan Petrov\""))
        assertEquals("Text […] could not be parsed at index 0", clean("Text 'John Smith' could not be parsed at index 0"))
        assertEquals("No value for […]", clean("No value for «Анна»"))
    }

    @Test
    fun filesAndLinksGo() {
        assertEquals("[…]: open failed: ENOENT (No such file or directory)",
            clean("/storage/emulated/0/Family/Ivan Petrov 1950.jpg: open failed: ENOENT (No such file or directory)"))
        assertEquals("Cannot decode: […]", clean("Cannot decode: Ivan Petrov.jpg"))
        assertEquals("No content provider: […]", clean("No content provider: content://media/Ivan%20Petrov/5"))
        assertFalse(clean("/data/user/0/net.cheack.treekin/files/Ivan Petrov").contains("Petrov"))
    }

    @Test
    fun otherAlphabetsAndIdsGo() {
        assertEquals("Person […] not found", clean("Person Иван Петров not found"))
        assertFalse(clean("Müller-Lüdenscheidt missing").contains("denscheidt"))
        assertEquals("Removing profile-N from tree 1 failed", clean("Removing profile-3401234 from tree 1 failed"))
        assertEquals("guid N", clean("guid 6000000012345678901"))
    }

    @Test
    fun secretsAndJsonGo() {
        val text = clean("GET failed {\"name\": \"Ivan\", \"access_token\": \"s3cret\"} someone@example.com access_token=abc")
        listOf("Ivan", "s3cret", "example", "abc").forEach { assertFalse(text, text.contains(it)) }
    }

    @Test
    fun technicalTextStays() {
        val npe = "Attempt to invoke virtual method on a null object reference"
        assertEquals(npe, clean(npe))
        assertEquals("Error in zm", clean("Error in zm@8f066a9"))
        assertEquals("Index 5 out of bounds for length 3", clean("Index 5 out of bounds for length 3"))
        assertEquals("Can't toast on a thread that isn't ready", clean("Can't toast on a thread that isn't ready"))
    }

    @Test
    fun failureKeepsItsFixedPart() {
        assertEquals("the photo file is missing", ErrorText.failure("the photo file is missing: Ivan Petrov.jpg"))
        assertEquals("cannot read the photo", ErrorText.failure("cannot read the photo: Ivan"))
        assertEquals("connection lost while adding", ErrorText.failure("connection lost while adding; check on Geni"))
        assertEquals("Geni created profile-N but the app could not save the link",
            ErrorText.failure("Geni created profile-12 but the app could not save the link (Ivan); check on Geni"))
    }

    private fun event(error: Throwable?, vararg values: String) = SentryEvent(error).apply {
        exceptions = values.map { SentryException().apply { type = "x"; value = it } }
    }

    @Test
    fun geniAnswerBecomesItsCode() {
        val answer = GeniApiException(403, "John Smith cannot be changed")
        val event = event(IllegalStateException(answer.toString(), answer), "John Smith cannot be changed", answer.toString())
        ErrorReports.clean(event, 0)
        assertEquals(listOf("HTTP 403", "HTTP 403"), event.exceptions!!.map { it.value })
    }

    @Test
    fun eventLosesPersonalParts() {
        val event = event(null, "For input string: \"Ivan\"")
        event.message = Message().apply { message = "Profile of \"Ivan\""; params = listOf("Ivan") }
        event.contexts.setDevice(Device().apply { name = "Ivan's phone"; model = "Pixel"; timezone = java.util.TimeZone.getTimeZone("Europe/Belgrade") })
        event.serverName = "ivan-phone"
        event.breadcrumbs = listOf(
            Breadcrumb().apply { category = "ui.lifecycle"; message = "Ivan"; setData("screen", "ProfileActivity"); setData("extra", "Ivan") },
            Breadcrumb().apply { category = "http"; setData("url", "https://www.geni.com/people/Ivan") })
        assertNotNull(ErrorReports.clean(event, 0))
        assertEquals("For input string: […]", event.exceptions!!.single().value)
        assertEquals("Profile of […]", event.message!!.formatted)
        assertNull(event.message!!.params)
        assertNull(event.contexts.device!!.name)
        assertNull(event.contexts.device!!.timezone)
        assertEquals("Pixel", event.contexts.device!!.model)
        assertNull(event.serverName)
        val crumb = event.breadcrumbs!!.single()
        assertNull(crumb.message)
        assertEquals(setOf("screen"), crumb.data.keys)
    }

    @Test
    fun recordingLosesPersonalParts() {
        val event = SentryReplayEvent()
        event.contexts.setDevice(Device().apply { name = "Ivan's phone"; model = "Pixel" })
        ErrorReports.cleanCommon(event)
        assertNull(event.contexts.device!!.name)
        assertEquals("Pixel", event.contexts.device!!.model)
    }

    /** Only with an error, and with the strategy that cannot draw texts and pictures. */
    @Test
    fun recordingsAreForErrorsAndWithoutTexts() {
        fun recordings(android: Int) = SentryOptions().also { ScreenRecording.configure(it, DailyLimit(1, { 1 }, { "" }, {}), android) }.sessionReplay
        val options = recordings(29)
        assertFalse(options.isSessionReplayEnabled)
        assertTrue(options.isSessionReplayForErrorsEnabled)
        assertEquals(ScreenshotStrategyType.CANVAS, options.screenshotStrategy)
        assertFalse(recordings(28).isSessionReplayForErrorsEnabled) // Android 9 cannot make them
    }

    @Test
    fun nothingFromBeforeTheAgreement() {
        val event = event(null, "x").apply { timestamp = Date(1_000) }
        assertNull(ErrorReports.clean(event, 2_000))
        assertNotNull(ErrorReports.clean(event, 1_000))
    }

    @Test
    fun onlyFaultsAreSent() {
        listOf(UnknownHostException(), SocketTimeoutException(), CancellationException(), GeniAuthRequiredException(), GeniApiException(503, ""),
            GeniApiException(429, ""), IllegalStateException(UnknownHostException())).forEach { assertFalse("$it", ErrorReports.isFault(it)) }
        listOf(IllegalStateException(), IOException("The tree file 1.json was not written"), FileNotFoundException(), GeniApiException(403, ""))
            .forEach { assertTrue("$it", ErrorReports.isFault(it)) }
    }

    /** The build script makes the same ID from the name of the mapping file (`uploadReleaseMapping` in app/geni.gradle). */
    @Test
    fun mappingIdFollowsVersionAndCommit() {
        assertEquals(java.util.UUID.nameUUIDFromBytes("treekin-0.1.0-abc1234".toByteArray()).toString(), ErrorReports.mappingId("0.1.0", "abc1234"))
    }
}
