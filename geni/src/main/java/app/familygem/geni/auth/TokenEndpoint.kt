package app.familygem.geni.auth

import app.familygem.geni.api.GeniApiException
import app.familygem.geni.api.GeniAuthRequiredException
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Geni's token endpoint (`platform/oauth/request_token`) for a public client: no secret, only the app ID.
 * A refused code or refresh token (HTTP 400 or 401) throws [GeniAuthRequiredException], as the user has to log in again;
 * a network failure throws an IOException and leaves the stored login alone.
 */
class TokenEndpoint(
    private val baseUrl: HttpUrl,
    private val clientId: String,
    private val redirectUri: String,
    // A token answer must not go anywhere else: Geni does not redirect it
    private val http: OkHttpClient = OkHttpClient.Builder().retryOnConnectionFailure(false).followRedirects(false).followSslRedirects(false).build(),
    private val now: () -> Long = System::currentTimeMillis
) {

    /** Exchanges the authorization code of a login for its tokens, proving it with the login's PKCE [verifier]. */
    suspend fun exchange(code: String, verifier: String): AuthResult.Success = request(null, java.util.UUID.randomUUID().toString()) {
        add("grant_type", "authorization_code")
        add("code", code)
        add("code_verifier", verifier)
        add("redirect_uri", redirectUri)
    }

    /**
     * A new login from [refreshToken]. Geni replaces the refresh token on every use, so the result must be stored at once;
     * an answer without one keeps [refreshToken]. The result keeps [loginId]: it is the same sign-in.
     */
    suspend fun refresh(refreshToken: String, loginId: String?): AuthResult.Success = request(refreshToken, loginId) {
        add("grant_type", "refresh_token")
        add("refresh_token", refreshToken)
    }

    private suspend fun request(previousRefresh: String?, loginId: String?, fields: FormBody.Builder.() -> Unit): AuthResult.Success {
        val form = FormBody.Builder().add("client_id", clientId).apply(fields).build()
        val request = Request.Builder().url(baseUrl.newBuilder().addPathSegments("platform/oauth/request_token").build()).post(form).build()
        val started = now()
        val (code, body) = withContext(Dispatchers.IO) {
            http.newCall(request).execute().use { it.code to it.body.string() }
        }
        if (code == 400 || code == 401) throw GeniAuthRequiredException()
        if (code !in 200..299) throw GeniApiException(code, "Token request failed: HTTP $code")
        val json = try {
            JsonParser.parseString(body).asJsonObject
        } catch (e: Exception) {
            throw GeniApiException(code, "Token answer is not JSON")
        }
        val token = json.get("access_token")?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
            ?: throw GeniApiException(code, "Token answer without access_token")
        val expiresIn = json.get("expires_in")?.takeIf { it.isJsonPrimitive }?.asString?.toLongOrNull() ?: DEFAULT_EXPIRES_IN_SECONDS
        val refresh = json.get("refresh_token")?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() } ?: previousRefresh
        // Counted from the request: the token may have been issued before the answer arrived
        return AuthResult.Success(token, started + expiresIn * 1000, refresh, loginId)
    }

    private companion object {
        const val DEFAULT_EXPIRES_IN_SECONDS = 86_400L
    }
}
