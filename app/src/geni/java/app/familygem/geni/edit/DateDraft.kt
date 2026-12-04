package app.familygem.geni.edit

import app.familygem.geni.map.GeniParams

/**
 * How a date of a synced event is given: one point, an open end, a range, or a text the form cannot take apart.
 * [FROM], [TO] (open-ended periods), [PHRASE] and [INTERPRETED] (`INT 1900 (about then)`) are for a tree that is not a Geni tree only: Geni reads none of them.
 */
enum class DateMode { EXACT, BEFORE, AFTER, BETWEEN, FROM_TO, TEXT, FROM, TO, PHRASE, INTERPRETED }

/**
 * One end of a date as the user types it: day and year as text (so a half-typed value stays), month 1–12 or 0 for none,
 * and "about" (GEDCOM `ABT`). [qualifier] is `EST` or `CAL` (estimated, calculated): only a point of a local tree has one.
 */
data class DatePoint(val day: String = "", val month: Int = 0, val year: String = "", val circa: Boolean = false, val qualifier: String = "") {

    val isEmpty: Boolean get() = day.isBlank() && month == 0 && year.isBlank()

    /**
     * The fields make a date Geni can read: a year, and a day only with its month. Checked on the fields themselves, because their
     * GEDCOM text alone can mislead: a day typed without month and year writes "12", which reads as the year 12.
     */
    val isComplete: Boolean get() = year.isNotBlank() && (day.isBlank() || (month != 0 && day.trim().toIntOrNull() in 1..31))

    /** GEDCOM text of this point: "ABT 12 MAR 1960"; empty when no part is given. */
    fun gedcom(): String {
        if (isEmpty) return ""
        val parts = mutableListOf<String>()
        if (circa) parts += "ABT" else if (qualifier.isNotEmpty()) parts += qualifier
        day.trim().takeIf { it.isNotEmpty() }?.let { parts += it }
        if (month in 1..12) parts += MONTHS[month - 1]
        year.trim().takeIf { it.isNotEmpty() }?.let { parts += it }
        return parts.joinToString(" ")
    }

    companion object {
        val MONTHS = listOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")
        private val POINT = Regex("""^(?:(ABT|EST|CAL)\s+)?(?:(\d{1,2})\s+)?(?:([A-Z]{3})\s+)?(\d{1,4})$""")

        /**
         * The point of a GEDCOM date without range; null if the text is not one (an unknown month, other words).
         * [local]: `EST` and `CAL` are kept as the point's qualifier instead of making the date a text.
         */
        fun parse(text: String, local: Boolean = false): DatePoint? {
            val match = POINT.matchEntire(text) ?: return null
            val (prefix, day, monthName, year) = match.destructured
            val month = if (monthName.isEmpty()) 0 else MONTHS.indexOf(monthName).takeIf { it >= 0 }?.plus(1) ?: return null
            // "EST" and "CAL" are not "ABT": rebuilt as "ABT" they would change the text, so such a date stays a text
            if (prefix.isNotEmpty() && prefix != "ABT" && !local) return null
            return DatePoint(day, month, year, prefix == "ABT", if (prefix == "EST" || prefix == "CAL") prefix else "")
        }
    }
}

/**
 * The date of a synced event as the form edits it, built over the GEDCOM text. A date the form cannot take apart
 * (a phrase, "FROM 1870", "EST 1900") is [DateMode.TEXT] and keeps its text exactly while the user leaves it alone;
 * a date that was taken apart and not changed also writes nothing (see [EventDraft]), so an untouched legacy text stays as written.
 */
data class DateDraft(
    val mode: DateMode = DateMode.EXACT,
    val start: DatePoint = DatePoint(),
    val end: DatePoint = DatePoint(),
    /** The original text of a [DateMode.TEXT] date. */
    val text: String = ""
) {
    /** The GEDCOM text the form gives; empty for no date. */
    fun gedcom(): String = when (mode) {
        DateMode.TEXT -> text.trim()
        DateMode.EXACT -> start.gedcom()
        DateMode.BEFORE -> start.gedcom().let { if (it.isEmpty()) "" else "BEF $it" }
        DateMode.AFTER -> start.gedcom().let { if (it.isEmpty()) "" else "AFT $it" }
        DateMode.FROM -> start.gedcom().let { if (it.isEmpty()) "" else "FROM $it" }
        DateMode.TO -> start.gedcom().let { if (it.isEmpty()) "" else "TO $it" }
        DateMode.PHRASE -> text.trim().let { if (it.isEmpty()) "" else "($it)" }
        DateMode.INTERPRETED -> start.gedcom().let { point ->
            if (point.isEmpty()) "" else text.trim().let { if (it.isEmpty()) "INT $point" else "INT $point ($it)" }
        }
        DateMode.BETWEEN, DateMode.FROM_TO -> {
            val a = start.gedcom()
            val b = end.gedcom()
            when {
                a.isEmpty() && b.isEmpty() -> ""
                mode == DateMode.BETWEEN -> "BET $a AND $b"
                else -> "FROM $a TO $b"
            }
        }
    }

    val isEmpty: Boolean get() = gedcom().isEmpty()

    /**
     * The fields make a date as GEDCOM has it, whatever Geni reads: every end the mode uses has a year, and a day only with its month.
     * A text and a phrase have no fields to check.
     */
    val isWellFormed: Boolean get() {
        if (gedcom().isEmpty()) return true
        val ends = when (mode) {
            DateMode.TEXT, DateMode.PHRASE -> return true
            DateMode.BETWEEN, DateMode.FROM_TO -> listOf(start, end)
            else -> listOf(start)
        }
        return ends.all { it.isComplete }
    }

    /** True when the date can be written to Geni: empty, or a date [GeniParams.parseDate] reads. */
    val isSupported: Boolean get() {
        val text = gedcom()
        if (text.isEmpty()) return true
        if (mode == DateMode.TEXT) return GeniParams.parseDate(text) != null
        // Every end the mode uses must be complete (a range needs both)
        val ends = if (mode == DateMode.BETWEEN || mode == DateMode.FROM_TO) listOf(start, end) else listOf(start)
        return ends.all { it.isComplete } && GeniParams.parseDate(text) != null
    }

    /** The same date in another [mode]: the points stay (the end only for a range), a text date starts empty. */
    fun withMode(mode: DateMode): DateDraft =
        if (mode == this.mode) this // The mode already selected: tapping it again changes nothing
        else if (this.mode == DateMode.TEXT || this.mode == DateMode.PHRASE) DateDraft(mode) else copy(mode = mode, text = "")

    companion object {
        private val SPACES = Regex("\\s+")
        private val INTERPRETED = Regex("""^INT\s+([^()]+?)\s*(?:\((.*)\))?$""", RegexOption.IGNORE_CASE)

        /**
         * Takes a GEDCOM date apart; a blank one is an empty exact date. [local]: a tree that is not a Geni tree, where the open
         * periods ("FROM 1870", "TO 1900"), the estimated and calculated points and the phrases "(spring 1871)" are taken apart too.
         */
        fun parse(gedcom: String?, local: Boolean = false): DateDraft {
            val original = gedcom?.trim().orEmpty()
            if (original.isEmpty()) return DateDraft()
            val text = original.uppercase().replace(SPACES, " ")
            fun point(t: String) = DatePoint.parse(t.trim(), local)
            if (local) INTERPRETED.matchEntire(original)?.let { m ->
                DatePoint.parse(m.groupValues[1].trim().uppercase().replace(SPACES, " "), true)?.let {
                    return DateDraft(DateMode.INTERPRETED, it, text = m.groupValues[2].trim())
                }
            }
            if (local && original.startsWith("(") && original.endsWith(")")) return DateDraft(DateMode.PHRASE, text = original.substring(1, original.length - 1).trim())
            val parsed: DateDraft? = when {
                text.startsWith("BEF ") -> point(text.substring(4))?.let { DateDraft(DateMode.BEFORE, it) }
                text.startsWith("AFT ") -> point(text.substring(4))?.let { DateDraft(DateMode.AFTER, it) }
                text.startsWith("BET ") && text.contains(" AND ") -> {
                    val a = point(text.substring(4).substringBefore(" AND "))
                    val b = point(text.substringAfter(" AND "))
                    if (a != null && b != null) DateDraft(DateMode.BETWEEN, a, b) else null
                }
                local && text.startsWith("FROM ") && !text.contains(" TO ") -> point(text.substring(5))?.let { DateDraft(DateMode.FROM, it) }
                local && text.startsWith("TO ") -> point(text.substring(3))?.let { DateDraft(DateMode.TO, it) }
                text.startsWith("FROM ") && text.contains(" TO ") -> {
                    val a = point(text.substring(5).substringBefore(" TO "))
                    val b = point(text.substringAfter(" TO "))
                    if (a != null && b != null) DateDraft(DateMode.FROM_TO, a, b) else null
                }
                else -> point(text)?.let { DateDraft(DateMode.EXACT, it) }
            }
            return parsed ?: DateDraft(DateMode.TEXT, text = original)
        }
    }
}
