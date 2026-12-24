package app.familygem.geni.report

import app.familygem.geni.api.GeniApiException
import app.familygem.geni.log.Redactor

/**
 * Cuts from the text of an error everything that may tell about a person, before the error leaves the device by itself ([ErrorReports]).
 * Stricter than [Redactor], which cannot recognize names: here nobody looks at the text before it is sent, so anything that may be data
 * goes (quoted values, files, addresses, words that are not in Latin letters, Geni IDs) and only the technical part stays.
 */
object ErrorText {

    const val CUT = "[…]"

    private const val MAX_LENGTH = 300

    private val QUOTED = Regex("\"[^\"]*\"|“[^”]*”|«[^»]*»|(?<!\\w)'[^']*'")
    private val BRACES = Regex("\\{.*\\}", RegexOption.DOT_MATCHES_ALL)
    private val LINK = Regex("\\w+://\\S+")

    /** A path may have spaces in it: it ends where Java's file errors go on, `: open failed`. */
    private val PATH = Regex("(?<!\\w)/[^:\\n]*")

    /** A file name may have spaces too: everything before the extension, back to the last colon, goes with it. */
    private val FILE = Regex("(?i)[^:\\n]*\\.(jpe?g|png|gif|tiff?|webp|heic|pdf|mp4|mov|ged|json|zip)\\b")

    private val NOT_LATIN = Regex("[\\p{L}&&[^A-Za-z]][\\p{L}\\p{M}'’-]*|[A-Za-z]+[\\p{L}&&[^A-Za-z]][\\p{L}\\p{M}'’-]*")
    private val GENI_ID = Regex("\\b(profile|union|photo|document|video|user|project|album)-\\w+")
    /** The address of an object in its text, `Foo@1a2b3c`: different in every report of the same error. */
    private val ADDRESS = Regex("(?<=[\\w$])@[0-9a-f]{4,8}\\b")
    private val LONG_NUMBER = Regex("\\b\\d{9,}\\b")
    private val CUTS = Regex("\\[…\\](\\s*\\[…\\])+")

    /** The technical part of [text], on one line. */
    fun clean(text: String): String = Redactor.redact(text)
        .replace(BRACES, CUT)
        .replace(QUOTED, CUT)
        .replace(LINK, CUT)
        .replace(FILE) { " $CUT" }
        .replace(PATH, CUT)
        .replace(NOT_LATIN, CUT)
        .replace(GENI_ID) { "${it.groupValues[1]}-N" }
        .replace(ADDRESS, "")
        .replace(LONG_NUMBER, "N")
        .replace(Regex("\\s+"), " ")
        .replace(CUTS, CUT)
        .trim()
        .take(MAX_LENGTH)

    /** The bodies of Geni's refusals among [error], its causes and suppressed errors: Geni may name the person in them. */
    fun geniAnswers(error: Throwable?): Map<String, Int> {
        val found = LinkedHashMap<String, Int>()
        val seen = HashSet<Throwable>()
        fun visit(e: Throwable?) {
            if (e == null || !seen.add(e)) return
            if (e is GeniApiException) e.message?.takeIf { it.isNotBlank() }?.let { found[it] = e.code }
            visit(e.cause)
            e.suppressed.forEach(::visit)
        }
        visit(error)
        return found
    }

    /** Why an upload failed, from the text the Sync backlog shows: its own fixed part, without file names and error texts put into it. */
    fun failure(message: String): String = clean(message.substringBefore(':').substringBefore('(').substringBefore(';'))
}
