package app.familygem.geni.auth

import app.familygem.geni.GeniConfig
import okhttp3.HttpUrl
import java.net.URLDecoder
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import java.security.SecureRandom
import java.util.UUID

/** Result of the OAuth redirect back to the app. */
sealed interface AuthResult {
    /**
     * A login. [refreshToken] renews it without the browser; null for a login of the old implicit flow, which ends with its token.
     * [loginId] names one sign-in and is kept by its renewals, so a renewal can tell its own login from a newer one (null for the old flow).
     */
    data class Success(val token: String, val expiresAtMillis: Long, val refreshToken: String? = null, val loginId: String? = null) : AuthResult {
        override fun toString() = "Success(expiresAtMillis=$expiresAtMillis)" // Never the tokens, also not in a log
    }
    /** An authorization code, to be exchanged with the code verifier of the pending login (see [TokenEndpoint.exchange]). */
    data class Code(val code: String) : AuthResult {
        override fun toString() = "Code"
    }
    /** Geni refused the login; [code] is its short status (`unauthorized`) or OAuth error (`access_denied`), shown to the user. */
    data class Denied(val code: String) : AuthResult
    data object Invalid : AuthResult
}

/**
 * Geni OAuth 2.0 for a mobile app, without the client secret: the authorization code with PKCE (S256), which also gives a refresh token.
 * Geni does not document PKCE; checked on the sandbox on 2026-12-09 (a wrong verifier is refused). The implicit grant (a token in the
 * redirect, no refresh token) is still read, for a redirect of a login started by an older version.
 */
object OAuth {

    private const val DEFAULT_EXPIRES_IN_SECONDS = 86_400L

    /** Random value that ties a redirect to the login started by this app. */
    fun newState(): String = UUID.randomUUID().toString()

    /** A PKCE code verifier: 32 random bytes, base64url without padding (43 characters). */
    fun newVerifier(): String = ByteArray(32).also { SecureRandom().nextBytes(it) }.toByteString().base64Url().trimEnd('=')

    /** The S256 code challenge of [verifier]. */
    fun challengeOf(verifier: String): String = verifier.encodeUtf8().sha256().base64Url().trimEnd('=')

    /** URL of the Geni login page to open in the browser: it sends back an authorization code tied to the verifier of [challenge]. */
    fun authorizeUrl(config: GeniConfig, state: String, challenge: String): String = HttpUrl.Builder()
        .scheme("https")
        .host(config.host)
        .addPathSegments("platform/oauth/authorize")
        .addQueryParameter("client_id", config.appId)
        .addQueryParameter("redirect_uri", config.redirectUri)
        .addQueryParameter("response_type", "code")
        .addQueryParameter("code_challenge", challenge)
        .addQueryParameter("code_challenge_method", "S256")
        .addQueryParameter("display", "mobile")
        .addQueryParameter("state", state)
        .build().toString()

    /**
     * Reads the redirect URI that Geni sends back to the app.
     * Parameters may be in the fragment or in the query string.
     * @param expectedState State of the login started by this app, null if no login is pending.
     * @param redirectUri The registered callback URI: a redirect to another destination is rejected.
     * A redirect is accepted only with a pending login, the right destination and exactly one matching state,
     * for a denial as well as for a token. Repeated parameters are ambiguous and rejected.
     * @param expectCode True for a login started with a PKCE verifier: only a code is accepted, never a token that would skip the exchange.
     * False for a login started by an older version (implicit grant): only a token is accepted.
     */
    fun parseRedirect(uri: String, nowMillis: Long, expectedState: String?, redirectUri: String, expectCode: Boolean = true): AuthResult {
        if (expectedState.isNullOrBlank()) return AuthResult.Invalid
        if (destination(uri) != destination(redirectUri)) return AuthResult.Invalid
        val params = try {
            val query = parameters(uri.substringAfter('?', "").substringBefore('#'))
            val fragment = parameters(uri.substringAfter('#', ""))
            if (query.keys.any { it in fragment }) return AuthResult.Invalid
            query + fragment
        } catch (e: IllegalArgumentException) { // Malformed percent encoding or repeated parameter
            return AuthResult.Invalid
        }
        val state = params["state"]
        if (state.isNullOrBlank() || state != expectedState) return AuthResult.Invalid
        val code = params["code"]
        val token = params["access_token"]
        if (!code.isNullOrBlank()) return if (expectCode && token == null) AuthResult.Code(code) else AuthResult.Invalid
        if (!token.isNullOrBlank()) {
            if (expectCode) return AuthResult.Invalid
            val expiresIn = params["expires_in"]?.toLongOrNull() ?: DEFAULT_EXPIRES_IN_SECONDS
            return AuthResult.Success(token, nowMillis + expiresIn * 1000)
        }
        val status = params["status"] ?: params["error"]
        if (!status.isNullOrBlank()) return AuthResult.Denied(status)
        return AuthResult.Invalid
    }

    /** The URI without query and fragment, scheme and host in lower case. */
    private fun destination(uri: String): String {
        val base = uri.substringBefore('#').substringBefore('?')
        val scheme = base.substringBefore("://", "")
        val rest = base.substringAfter("://", base)
        val host = rest.substringBefore('/')
        return scheme.lowercase() + "://" + host.lowercase() + rest.removePrefix(host)
    }

    private fun parameters(text: String): Map<String, String> {
        val result = HashMap<String, String>()
        for (pair in text.split('&').filter { it.contains('=') }) {
            val key = decode(pair.substringBefore('='))
            require(result.put(key, decode(pair.substringAfter('='))) == null) { "Repeated parameter" }
        }
        return result
    }

    private fun decode(text: String): String = URLDecoder.decode(text, "UTF-8")
}
