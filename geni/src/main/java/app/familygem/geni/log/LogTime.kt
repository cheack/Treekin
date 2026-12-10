package app.familygem.geni.log

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** The UTC timestamp that starts each line of the app log, always with milliseconds: `2026-12-10T12:03:04.123Z`. */
object LogTime {

    private val FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

    /** A line that starts with a timestamp; lines without one (stack traces) continue the line above. */
    private val PREFIX = Regex("^\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d\\.\\d{3}Z")

    fun format(millis: Long): String = FORMAT.format(Instant.ofEpochMilli(millis))

    fun parse(text: String): Long? = try {
        Instant.parse(text).toEpochMilli()
    } catch (_: DateTimeParseException) {
        null
    }

    /** The time at the start of [line], or null when it is a continuation line. */
    fun of(line: String): Long? = PREFIX.find(line)?.let { parse(it.value) }
}
