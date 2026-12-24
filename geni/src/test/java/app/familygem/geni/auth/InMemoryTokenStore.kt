package app.familygem.geni.auth

/** Token store for tests; thread-safe, as a test server's thread may save a login while the client reads it. */
class InMemoryTokenStore : TokenStore {
    @Volatile private var token: AuthResult.Success? = null
    override fun get() = token
    @Volatile override var sessionEnded = false
        private set
    @Synchronized override fun save(token: AuthResult.Success) {
        this.token = token
        sessionEnded = false
    }
    @Synchronized override fun clear() {
        token = null
        sessionEnded = false
    }
    @Synchronized override fun replace(expected: AuthResult.Success, token: AuthResult.Success): Boolean {
        if (this.token != expected) return false
        this.token = token
        return true
    }
    @Synchronized override fun clearIf(expected: AuthResult.Success): Boolean {
        if (token != expected) return false
        token = null
        sessionEnded = true
        return true
    }
    override var pendingState: String? = null
    override var pendingVerifier: String? = null
}
