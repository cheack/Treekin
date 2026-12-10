package app.familygem.geni.auth

import app.familygem.geni.GeniConfig
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OAuthTest {

    private val REDIR = "geni123://authorize"

    private val config = GeniConfig(appId = "123", host = "sandbox.geni.com", redirectUri = "geni123://authorize")

    @Test
    fun authorizeUrlAsksForCodeWithPkce() {
        val url = OAuth.authorizeUrl(config, state = "s1", challenge = "ch").toHttpUrl()
        assertEquals("sandbox.geni.com", url.host)
        assertEquals("/platform/oauth/authorize", url.encodedPath)
        assertEquals("123", url.queryParameter("client_id"))
        assertEquals("geni123://authorize", url.queryParameter("redirect_uri"))
        assertEquals("code", url.queryParameter("response_type"))
        assertEquals("ch", url.queryParameter("code_challenge"))
        assertEquals("S256", url.queryParameter("code_challenge_method"))
        assertEquals("mobile", url.queryParameter("display"))
        assertEquals("s1", url.queryParameter("state"))
    }

    /** The example of RFC 7636, appendix B. */
    @Test
    fun challengeIsS256OfVerifier() =
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", OAuth.challengeOf("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))

    @Test
    fun verifierIsLongRandomAndUrlSafe() {
        val a = OAuth.newVerifier()
        assertEquals(43, a.length)
        assertTrue(a.all { it.isLetterOrDigit() || it == '-' || it == '_' })
        assertNotEquals(a, OAuth.newVerifier())
    }

    @Test
    fun parsesCodeFromQuery() = assertEquals(
        AuthResult.Code("c1"),
        OAuth.parseRedirect("geni123://authorize?code=c1&expires_in=600&scope=basic&state=s1", nowMillis = 1_000L, expectedState = "s1", redirectUri = REDIR)
    )

    @Test
    fun rejectsCodeWithOtherState() = assertEquals(
        AuthResult.Invalid,
        OAuth.parseRedirect("geni123://authorize?code=c1&state=s2", nowMillis = 1_000L, expectedState = "s1", redirectUri = REDIR)
    )

    @Test
    fun parsesTokenFromFragment() = assertEquals(
        AuthResult.Success("abc", 1_000L + 86_400_000L),
        OAuth.parseRedirect("geni123://authorize#access_token=abc&expires_in=86400&state=s1", nowMillis = 1_000L, expectedState = "s1", redirectUri = REDIR, expectCode = false)
    )

    @Test
    fun parsesTokenFromQuery() = assertEquals(
        AuthResult.Success("abc", 1_000L + 86_400_000L),
        OAuth.parseRedirect("geni123://authorize?access_token=abc&expires_in=86400&state=s1", nowMillis = 1_000L, expectedState = "s1", redirectUri = REDIR, expectCode = false)
    )

    @Test
    fun parsesDenial() = assertEquals(
        AuthResult.Denied("unauthorized"),
        OAuth.parseRedirect("geni123://authorize?status=unauthorized&message=user+canceled&state=s1", nowMillis = 0L, expectedState = "s1", redirectUri = REDIR)
    )

    @Test
    fun parsesOAuthError() = assertEquals(
        AuthResult.Denied("access_denied"),
        OAuth.parseRedirect("geni123://authorize?error=access_denied&error_description=No&state=s1", nowMillis = 0L, expectedState = "s1", redirectUri = REDIR)
    )

    @Test
    fun missingTokenIsInvalid() =
        assertEquals(AuthResult.Invalid, OAuth.parseRedirect("geni123://authorize", nowMillis = 0L, expectedState = "s1", redirectUri = REDIR))

    @Test
    fun wrongStateIsInvalid() = assertEquals(
        AuthResult.Invalid,
        OAuth.parseRedirect("geni123://authorize#access_token=evil&state=other", nowMillis = 0L, expectedState = "s1", redirectUri = REDIR, expectCode = false)
    )

    @Test
    fun redirectWithoutPendingLoginIsInvalid() = assertEquals(
        AuthResult.Invalid,
        OAuth.parseRedirect("geni123://authorize#access_token=evil&state=s1", nowMillis = 0L, expectedState = null, redirectUri = REDIR, expectCode = false)
    )

    /** A redirect of a login started by an older version (implicit grant), where the guards below are about the token. */
    private fun parse(uri: String, pending: String? = "s1") = OAuth.parseRedirect(uri, nowMillis = 0L, expectedState = pending, redirectUri = REDIR, expectCode = false)

    /** A code login must go through the exchange: a token in its redirect would skip the verifier. */
    @Test
    fun tokenForCodeLoginIsInvalid() = assertEquals(
        AuthResult.Invalid,
        OAuth.parseRedirect("geni123://authorize#access_token=abc&state=s1", nowMillis = 0L, expectedState = "s1", redirectUri = REDIR, expectCode = true)
    )

    @Test
    fun codeWithTokenIsInvalid() = assertEquals(
        AuthResult.Invalid,
        OAuth.parseRedirect("geni123://authorize?code=c1&access_token=abc&state=s1", nowMillis = 0L, expectedState = "s1", redirectUri = REDIR, expectCode = true)
    )

    @Test
    fun codeForOldLoginIsInvalid() = assertEquals(AuthResult.Invalid, parse("geni123://authorize?code=c1&state=s1"))

    @Test
    fun missingStateIsInvalid() = assertEquals(AuthResult.Invalid, parse("geni123://authorize#access_token=abc"))

    @Test
    fun missingStateDenialIsInvalid() = assertEquals(AuthResult.Invalid, parse("geni123://authorize?status=unauthorized"))

    @Test
    fun blankStateIsInvalid() = assertEquals(AuthResult.Invalid, parse("geni123://authorize#access_token=abc&state=", pending = ""))

    @Test
    fun duplicateStateIsInvalid() {
        assertEquals(AuthResult.Invalid, parse("geni123://authorize#access_token=abc&state=s1&state=s1"))
        assertEquals(AuthResult.Invalid, parse("geni123://authorize?state=s1#access_token=abc&state=s1"))
    }

    @Test
    fun duplicateTokenIsInvalid() =
        assertEquals(AuthResult.Invalid, parse("geni123://authorize#access_token=a&access_token=b&state=s1"))

    @Test
    fun wrongDestinationIsInvalid() {
        assertEquals(AuthResult.Invalid, parse("evil://authorize#access_token=abc&state=s1"))
        assertEquals(AuthResult.Invalid, parse("geni123://other#access_token=abc&state=s1"))
        assertEquals(AuthResult.Invalid, parse("geni123://authorize/x#access_token=abc&state=s1"))
    }

    @Test
    fun malformedEncodingIsInvalid() = assertEquals(
        AuthResult.Invalid,
        OAuth.parseRedirect("geni123://authorize?status=x&message=100%&state=s1", nowMillis = 0L, expectedState = "s1", redirectUri = REDIR)
    )
}
