package app.familygem.geni.log

/**
 * Removes secrets and personal contact data from log text: every line of the app log and of a problem report passes through it,
 * because a report may end up in a public GitHub issue.
 * Names of people cannot be recognized here: Geni code logs IDs instead of them.
 */
object Redactor {

    const val REMOVED = "[removed]"

    private const val SECRET_NAMES = "access_token|refresh_token|code|code_verifier|client_secret|hash"

    /** A header that carries a login: the rest of the line goes. */
    private val HEADER = Regex("(?i)\\b(Authorization|Proxy-Authorization|Cookie|Set-Cookie)(\\s*:\\s*)[^\\r\\n]+")

    private val BEARER = Regex("(?i)\\bBearer\\s+[A-Za-z0-9._~+/=-]+")

    /** `name=value` in a query or a form; the name must start the word, so `encoded=` is not taken for `code=`. */
    private val PARAM = Regex("(?i)(?<![\\w])($SECRET_NAMES)=([^&\\s\"'<>]+)")

    /** `"name": "value"` in JSON. */
    private val JSON = Regex("(?i)\"($SECRET_NAMES)\"(\\s*:\\s*)\"[^\"]*\"")

    private val EMAIL = Regex("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+")

    fun redact(text: String): String = text
        .replace(HEADER) { "${it.groupValues[1]}${it.groupValues[2]}$REMOVED" }
        .replace(BEARER, "Bearer $REMOVED")
        .replace(JSON) { "\"${it.groupValues[1]}\"${it.groupValues[2]}\"$REMOVED\"" }
        .replace(PARAM) { "${it.groupValues[1]}=$REMOVED" }
        .replace(EMAIL, REMOVED)

    /** The whole stack trace of [error], causes included, redacted. */
    fun redact(error: Throwable): String = redact(error.stackTraceToString())
}
