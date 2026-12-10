package app.familygem.geni.auth

/** Token store for tests. */
class InMemoryTokenStore : TokenStore {
    private var token: AuthResult.Success? = null
    override fun get() = token
    override var sessionEnded = false
        private set
    override fun save(token: AuthResult.Success) {
        this.token = token
        sessionEnded = false
    }
    override fun clear() {
        token = null
        sessionEnded = false
    }
    override fun replace(expected: AuthResult.Success, token: AuthResult.Success): Boolean {
        if (this.token != expected) return false
        this.token = token
        return true
    }
    override fun clearIf(expected: AuthResult.Success): Boolean {
        if (token != expected) return false
        token = null
        sessionEnded = true
        return true
    }
    override var pendingState: String? = null
    override var pendingVerifier: String? = null
}
