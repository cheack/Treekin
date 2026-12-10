package app.familygem.geni.report

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportLinksTest {

    private val info = ReportInfo("0.1.0", 30, "debug", "a0aab62", "16", 36, "Google Pixel 8", "ru", "411x914 dp", "sandbox.geni.com",
        signedIn = true, trees = 2, queued = 3, exitReasons = true)

    @Test
    fun githubUrlHasFields() {
        val url = ReportLinks.githubIssue(info, "java.lang.IllegalStateException: boom\n\tat a.B.c(B.kt:1)").toHttpUrl()
        assertEquals("github.com", url.host)
        assertEquals("/cheack/Treekin/issues/new", url.encodedPath)
        assertEquals("bug_report.yml", url.queryParameter("template"))
        assertEquals("0.1.0 (30)", url.queryParameter("version"))
        assertEquals("16, API 36", url.queryParameter("android"))
        assertEquals("Google Pixel 8", url.queryParameter("device"))
        assertEquals("Problem: java.lang.IllegalStateException: boom", url.queryParameter("title"))
        assertTrue(url.queryParameter("error")!!.contains("at a.B.c(B.kt:1)"))
    }

    @Test
    fun githubUrlWithoutError() {
        val url = ReportLinks.githubIssue(info, null).toHttpUrl()
        assertEquals("Problem report", url.queryParameter("title"))
        assertEquals(null, url.queryParameter("error"))
    }

    @Test
    fun githubUrlStaysUnderLimit() {
        val url = ReportLinks.githubIssue(info, "x".repeat(20_000) + " ü€")
        assertTrue(url.length.toString(), url.length < ReportLinks.MAX_URL)
        assertEquals("0.1.0 (30)", url.toHttpUrl().queryParameter("version"))
        assertTrue(url.toHttpUrl().queryParameter("title")!!.length <= 120)
    }

    @Test
    fun githubUrlErrorIsRedacted() {
        val url = ReportLinks.githubIssue(info, "IOException: POST refresh_token=abc failed for me@example.org")
        assertFalse(url, url.contains("abc"))
        assertFalse(url, url.contains("example.org"))
    }

    @Test
    fun emailSubjectFormat() {
        assertEquals("Treekin 0.1.0 (30) report", ReportLinks.emailSubject(info))
    }
}
