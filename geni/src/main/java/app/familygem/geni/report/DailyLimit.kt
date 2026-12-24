package app.familygem.geni.report

import io.sentry.SentryEvent

/**
 * How much one device may send to Sentry in a day, also across restarts: an app that crashes at every start must not use up the free plan
 * for everybody. Each error goes once a day per [version] of the app (an update may bring it back), not more than [EVENTS] different ones,
 * and [RECORDINGS] of them with a recording: the free plan has far fewer recordings than errors.
 * The state is one text, read and written at once ([load], [save]): after a crash there is no later.
 */
internal class DailyLimit(private val version: Long, private val today: () -> Long, private val load: () -> String, private val save: (String) -> Unit) {

    companion object {
        const val EVENTS = 20
        const val RECORDINGS = 3
        private const val FRAMES = 5

        /** What makes two events the same error: the place in the code, or the text of one without a stack trace. */
        internal fun key(event: SentryEvent): String {
            event.fingerprints?.takeIf { it.isNotEmpty() }?.let { return it.joinToString("|") }
            val places = event.exceptions.orEmpty().map { exception ->
                exception.type + exception.stacktrace?.frames.orEmpty().takeLast(FRAMES).joinToString("") { "|${it.module}.${it.function}:${it.lineno}" }
            }
            return places.ifEmpty { listOf(event.message?.formatted ?: event.message?.message ?: "") }.joinToString("\n")
        }
    }

    private class State(val day: Long, val recordings: Int, val sent: List<String>) {
        override fun toString() = (listOf(day, recordings) + sent).joinToString(" ")
    }

    private fun state(): State {
        val parts = load().split(' ')
        val day = today()
        if (parts[0].toLongOrNull() != day) return State(day, 0, emptyList())
        return State(day, parts.getOrNull(1)?.toIntOrNull() ?: 0, parts.drop(2))
    }

    /** True if [event] may be sent today; it then counts as sent. */
    @Synchronized
    fun event(event: SentryEvent): Boolean {
        val state = state()
        val id = Integer.toHexString("$version ${key(event)}".hashCode())
        if (state.sent.size >= EVENTS || id in state.sent) return false
        save(State(state.day, state.recordings, state.sent + id).toString())
        return true
    }

    /** True if one more recording may be sent today; it then counts as sent. */
    @Synchronized
    fun recording(): Boolean {
        val state = state()
        if (state.recordings >= RECORDINGS) return false
        save(State(state.day, state.recordings + 1, state.sent).toString())
        return true
    }
}
