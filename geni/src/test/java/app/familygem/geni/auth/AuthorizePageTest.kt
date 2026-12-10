package app.familygem.geni.auth

import okhttp3.Headers.Companion.headersOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthorizePageTest {

    private val host = "sandbox.geni.com"

    @Test
    fun matchesOnlyGetsOfTheAuthorizePageOnGeni() {
        assertTrue(AuthorizePage.matches("https://sandbox.geni.com/platform/oauth/authorize?client_id=1&state=x", "GET", host))
        assertTrue(AuthorizePage.matches("https://sandbox.geni.com/oauth/authorize?client_id=1", "get", host))
        assertTrue(AuthorizePage.matches("https://www.geni.com/oauth/authorize/", "GET", host))
        assertFalse(AuthorizePage.matches("https://sandbox.geni.com/oauth/authorize", "POST", host))
        assertFalse(AuthorizePage.matches("http://sandbox.geni.com/oauth/authorize", "GET", host))
        assertFalse(AuthorizePage.matches("https://sandbox.geni.com/login", "GET", host))
        assertFalse(AuthorizePage.matches("https://evilgeni.com/oauth/authorize", "GET", host))
        assertFalse(AuthorizePage.matches("https://geni.com.evil.org/oauth/authorize", "GET", host))
        assertFalse(AuthorizePage.matches("not a url", "GET", host))
    }

    @Test
    fun headersLoseThePolicyAndWhatOkHttpApplied() {
        val headers = AuthorizePage.headers(headersOf(
            "Content-Security-Policy", "script-src 'nonce-1'",
            "Content-Type", "text/html; charset=utf-8",
            "Set-Cookie", "a=1",
            "Content-Encoding", "gzip",
            "Cache-Control", "no-cache",
            "Cache-Control", "no-store",
        ))
        assertEquals(mapOf("Content-Type" to "text/html; charset=utf-8", "Cache-Control" to "no-cache, no-store"), headers)
    }

    @Test
    fun metaPolicyIsRemovedAndTheRestKept() {
        val html = """<head><meta charset="utf-8"><META HTTP-EQUIV='Content-Security-Policy' content="script-src 'self'"><title>t</title></head>"""
        assertEquals("""<head><meta charset="utf-8"><title>t</title></head>""", AuthorizePage.withoutPolicy(html))
    }
}
