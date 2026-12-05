package app.familygem.geni.auth

import app.familygem.geni.GeniConfig
import okhttp3.HttpUrl
import java.net.URLDecoder
import java.util.UUID

/** Result of the OAuth redirect back to the app. */
sealed interface AuthResult {
    data class Success(val token: String, val expiresAtMillis: Long) : AuthResult
    data class Denied(val message: String) : AuthResult
    data object Invalid : AuthResult
}

/** Geni OAuth 2.0 mobile flow: implicit grant, no client secret, no refresh token. */
object OAuth {

    private const val DEFAULT_EXPIRES_IN_SECONDS = 86_400L

    /** Random value that ties a redirect to the login started by this app. */
    fun newState(): String = UUID.randomUUID().toString()

    /** URL of the Geni login page to open in the browser. */
    fun authorizeUrl(config: GeniConfig, state: String): String = HttpUrl.Builder()
        .scheme("https")
        .host(config.host)
        .addPathSegments("platform/oauth/authorize")
        .addQueryParameter("client_id", config.appId)
        .addQueryParameter("redirect_uri", config.redirectUri)
        .addQueryParameter("response_type", "token")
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
     */
    fun parseRedirect(uri: String, nowMillis: Long, expectedState: String?, redirectUri: String): AuthResult {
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
        val token = params["access_token"]
        if (!token.isNullOrBlank()) {
            val expiresIn = params["expires_in"]?.toLongOrNull() ?: DEFAULT_EXPIRES_IN_SECONDS
            return AuthResult.Success(token, nowMillis + expiresIn * 1000)
        }
        val status = params["status"]
        if (status != null) return AuthResult.Denied(params["message"] ?: status)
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
