package app.familygem.geni.auth

import okhttp3.Headers
import java.net.URI

/**
 * Works around a Geni bug seen on 2026-12-10: the OAuth authorize page sends a Content Security Policy whose `script-src` has a nonce,
 * so its `'unsafe-inline'` is ignored and the page's own inline script behind the Authorize button is blocked: the button does nothing.
 * The in-app login loads that one page itself and hands it to the WebView without the policy. Nothing else is changed.
 */
object AuthorizePage {

    private val PATHS = setOf("/platform/oauth/authorize", "/oauth/authorize")

    /** Headers the WebView must not get from the fetched page: the policy, and what OkHttp already applied (cookies, encoding, length). */
    private val DROPPED = setOf(
        "content-security-policy", "set-cookie", "content-encoding", "content-length", "transfer-encoding", "connection", "keep-alive"
    )

    /** Request headers not passed on: OkHttp sets them itself (a copied Accept-Encoding would give a body it does not unzip). */
    val NOT_FORWARDED = setOf("accept-encoding", "cookie", "host", "connection", "content-length")

    private val CSP_META = Regex("""<meta\b[^>]*http-equiv\s*=\s*["']?content-security-policy["']?[^>]*>""", RegexOption.IGNORE_CASE)

    /** True for a GET of the authorize page on Geni ([host] is the configured one, sandbox or www). */
    fun matches(url: String, method: String, host: String): Boolean {
        if (!method.equals("GET", ignoreCase = true)) return false
        val uri = try {
            URI(url)
        } catch (e: Exception) {
            return false
        }
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val h = uri.host?.lowercase() ?: return false
        if (h != host.lowercase() && h != "geni.com" && !h.endsWith(".geni.com")) return false
        return uri.path?.trimEnd('/') in PATHS
    }

    /** The response headers for the WebView, one value per name (repeated ones joined), without the policy. */
    fun headers(headers: Headers): Map<String, String> =
        headers.names().filter { it.lowercase() !in DROPPED }.associateWith { headers.values(it).joinToString(", ") }

    /** The page without a policy set in a meta element. */
    fun withoutPolicy(html: String): String = CSP_META.replace(html, "")
}
