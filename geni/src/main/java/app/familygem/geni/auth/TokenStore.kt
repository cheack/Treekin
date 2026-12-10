package app.familygem.geni.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import timber.log.Timber

/** Keeps the Geni login: the access token and, for a login of the code flow, its refresh token. */
interface TokenStore {
    fun get(): AuthResult.Success?
    fun save(token: AuthResult.Success)
    fun clear()

    /** Stores [token] only while [expected] is the stored login, in one step: a sign-out or a newer login in between wins. */
    fun replace(expected: AuthResult.Success, token: AuthResult.Success): Boolean

    /** Clears the login only while [expected] is the stored one, in one step; for a login Geni ended, so it sets [sessionEnded]. */
    fun clearIf(expected: AuthResult.Success): Boolean

    /** True after [clearIf] dropped the login (Geni refused or ended it), until the next [save] or [clear] (the user's own logout). */
    val sessionEnded: Boolean

    /** State of the login started in the browser, null when no login is pending. */
    var pendingState: String?

    /** PKCE code verifier of the login started in the browser, null when none is pending. */
    var pendingVerifier: String?
}

/** Token store in encrypted shared preferences. */
@Suppress("DEPRECATION") // security-crypto has no replacement yet; the app module uses it too
class EncryptedTokenStore(context: Context) : TokenStore {

    private val preferences: SharedPreferences = opened(context.applicationContext)

    // Every instance of the process writes the same file: one lock makes replace and clearIf atomic against save and clear
    override fun get(): AuthResult.Success? = synchronized(LOCK) {
        val token = preferences.getString(TOKEN, null) ?: return null
        AuthResult.Success(token, preferences.getLong(EXPIRES_AT, 0), preferences.getString(REFRESH_TOKEN, null), preferences.getString(LOGIN_ID, null))
    }

    override fun save(token: AuthResult.Success) = synchronized(LOCK) {
        // commit: the next get() of any instance, and a process death right after, see the new login
        preferences.edit(commit = true) {
            putString(TOKEN, token.token)
            putLong(EXPIRES_AT, token.expiresAtMillis)
            if (token.refreshToken != null) putString(REFRESH_TOKEN, token.refreshToken) else remove(REFRESH_TOKEN)
            if (token.loginId != null) putString(LOGIN_ID, token.loginId) else remove(LOGIN_ID)
            remove(SESSION_ENDED)
        }
        Timber.tag("GeniAuth").i("Login stored (%s)", if (token.refreshToken != null) "renewable" else "not renewable")
    }

    override fun clear() = clear(ended = false)

    private fun clear(ended: Boolean) = synchronized(LOCK) {
        preferences.edit(commit = true) {
            remove(TOKEN)
            remove(EXPIRES_AT)
            remove(REFRESH_TOKEN)
            remove(LOGIN_ID)
            if (ended) putBoolean(SESSION_ENDED, true) else remove(SESSION_ENDED)
        }
        Timber.tag("GeniAuth").i(if (ended) "Login ended by Geni" else "Login removed")
    }

    override val sessionEnded: Boolean get() = preferences.getBoolean(SESSION_ENDED, false)

    override fun replace(expected: AuthResult.Success, token: AuthResult.Success): Boolean = synchronized(LOCK) {
        if (get() != expected) return false
        save(token)
        true
    }

    override fun clearIf(expected: AuthResult.Success): Boolean = synchronized(LOCK) {
        if (get() != expected) return false
        clear(ended = true)
        true
    }

    override var pendingState: String?
        get() = preferences.getString(PENDING_STATE, null)
        set(value) = preferences.edit { putString(PENDING_STATE, value) }

    override var pendingVerifier: String?
        get() = preferences.getString(PENDING_VERIFIER, null)
        set(value) = preferences.edit { putString(PENDING_VERIFIER, value) }

    companion object {
        /** Opens the file now, off the main thread, so the screens that check the login later do not wait for the Keystore. */
        fun warm(context: Context) {
            try {
                opened(context.applicationContext)
            } catch (e: Exception) {
                Timber.tag("GeniAuth").w(e, "Login store not opened")
            }
        }

        // Opening costs Keystore work: once per process, every instance shares the file
        @Volatile
        private var shared: SharedPreferences? = null

        // A keyset that no longer matches the Keystore key (after restore, device transfer or Keystore reset)
        // makes create() throw: the stored token is lost anyway, so the file is deleted and the user logs in again
        private fun opened(context: Context): SharedPreferences = shared ?: synchronized(LOCK) {
            shared ?: openOrReset(
                open = {
                    EncryptedSharedPreferences.create(
                        context,
                        FILE_NAME,
                        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
                        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                    )
                },
                reset = { context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE).edit(commit = true) { clear() } }
            ).also { shared = it }
        }

        private const val FILE_NAME = "geni_auth"
        private const val TOKEN = "token"
        private const val EXPIRES_AT = "expiresAt"
        private const val PENDING_STATE = "pendingState"
        private const val REFRESH_TOKEN = "refreshToken"
        private const val LOGIN_ID = "loginId"
        private const val SESSION_ENDED = "sessionEnded"
        private val LOCK = Any()
        private const val PENDING_VERIFIER = "pendingVerifier"
    }
}

/** Opens a storage; if that fails, resets it and opens it again. */
internal fun <T> openOrReset(open: () -> T, reset: () -> Unit): T = try {
    open()
} catch (e: Exception) {
    reset()
    open()
}
