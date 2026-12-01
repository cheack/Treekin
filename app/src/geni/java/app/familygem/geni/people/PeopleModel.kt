package app.familygem.geni.people

import app.familygem.DateConverter
import app.familygem.constant.Kind
import org.folg.gedcom.model.Person

/** The sort choices of the People list, as in the upstream list (the ID is offered in expert mode only). */
enum class SortKey { ID, SURNAME, DATE, AGE, BIRTHDAY, RELATIVES }

data class PeopleOrder(val key: SortKey, val descending: Boolean = false) {
    /** What picking [chosen] in the sort menu gives: the same key again turns the direction over. */
    fun choose(chosen: SortKey) = if (chosen == key) copy(descending = !descending) else PeopleOrder(chosen)
}

/** Years a date allows, both ends inclusive; [OPEN_START] / [OPEN_END] stand for no known limit. */
data class YearSpan(val from: Int, val to: Int) {
    fun overlaps(start: Int, end: Int) = from <= end && to >= start

    companion object {
        const val OPEN_START = Int.MIN_VALUE
        const val OPEN_END = Int.MAX_VALUE
    }
}

/** The years a GEDCOM birth date can mean. */
object BirthYears {
    /**
     * @return The years the date allows: one year for an exact, approximate, calculated, estimated or interpreted date,
     * both ends for a range, an open end for "before" and "after"; null for no date, a date without a year or a phrase.
     */
    fun of(gedcomDate: String?): YearSpan? {
        if (gedcomDate.isNullOrBlank()) return null
        val converter = DateConverter(gedcomDate)
        fun year(date: DateConverter.SingleDate?): Int? {
            val day = date?.date ?: return null
            return if (date.hasYear) day.plusYears(if (date.dual) 1 else 0).year else null
        }
        val first = year(converter.firstDate)
        val second = year(converter.secondDate)
        return when (converter.kind) {
            Kind.EXACT, Kind.APPROXIMATE, Kind.CALCULATED, Kind.ESTIMATED, Kind.INTERPRETED -> first?.let { YearSpan(it, it) }
            Kind.AFTER, Kind.FROM -> first?.let { YearSpan(it, YearSpan.OPEN_END) }
            Kind.BEFORE, Kind.TO -> first?.let { YearSpan(YearSpan.OPEN_START, it) }
            Kind.BETWEEN_AND, Kind.FROM_TO -> when {
                first != null && second != null -> YearSpan(minOf(first, second), maxOf(first, second))
                else -> (first ?: second)?.let { YearSpan(it, it) }
            }
            else -> null
        }
    }
}

/** Query, filters and the order of the list. The text parts are matched like the upstream search. */
data class PeopleFilter(
    val query: String = "",
    val bornFrom: Int? = null,
    val bornTo: Int? = null,
    val place: String = ""
) {
    val hasBorn get() = bornFrom != null || bornTo != null
    val hasPlace get() = place.isNotBlank()
    val isFiltering get() = query.isNotBlank() || hasBorn || hasPlace
}

/** A person of the list with what searching, filtering and sorting need. */
class PersonEntry(
    val person: Person,
    /** Lowercase names and personal facts (and the ID in expert mode) for the search. */
    val text: String?,
    /** Surname and given name together, lowercase; null without a name. */
    val name: String? = null,
    /** First date of the person's life as YYYYMMDD, [Int.MAX_VALUE] if none. */
    val date: Int = Int.MAX_VALUE,
    /** Age in days, [Int.MAX_VALUE] if unknown. */
    val age: Int = Int.MAX_VALUE,
    /** Days to the next birthday as a number <= 0, [Int.MIN_VALUE] if none. */
    val birthday: Int = Int.MIN_VALUE,
    val relatives: Int = 0,
    /** Years of the birth record, null if the person has no usable birth date. */
    val birth: YearSpan? = null,
    /** Lowercase places of all the person's events, one per line. */
    val places: String = ""
)

object PeopleSearch {

    fun words(text: String) = text.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }

    /** People matching every word of the query and both filters, in the order of [entries]. */
    fun filter(entries: List<PersonEntry>, filter: PeopleFilter): List<PersonEntry> {
        val queryWords = words(filter.query)
        val placeWords = words(filter.place)
        val from = filter.bornFrom ?: YearSpan.OPEN_START
        val to = filter.bornTo ?: YearSpan.OPEN_END
        return entries.filter { entry ->
            (queryWords.isEmpty() || entry.text != null && queryWords.all { entry.text.contains(it) }) &&
                (!filter.hasBorn || entry.birth?.overlaps(from, to) == true) &&
                (placeWords.isEmpty() || placeWords.all { entry.places.contains(it) })
        }
    }

    /** True unless some ID has no digit: then IDs sort as text. */
    fun idsAreNumeric(ids: List<String>) = ids.all { id -> id.any { it.isDigit() } }
}

object PeopleSort {

    /** The people in the chosen order; those without the sorted value always come last. The sort is stable. */
    fun sort(entries: List<PersonEntry>, order: PeopleOrder?, idsNumeric: Boolean): List<PersonEntry> {
        if (order == null) return entries
        val sign = if (order.descending) -1 else 1
        fun <T : Comparable<T>> by(missing: (PersonEntry) -> Boolean, value: (PersonEntry) -> T) =
            Comparator<PersonEntry> { a, b ->
                when {
                    missing(a) && missing(b) -> 0
                    missing(a) -> 1
                    missing(b) -> -1
                    else -> sign * value(a).compareTo(value(b))
                }
            }
        val comparator = when (order.key) {
            SortKey.ID -> Comparator<PersonEntry> { a, b ->
                sign * if (idsNumeric) extractNum(a.person.id).compareTo(extractNum(b.person.id))
                else a.person.id.compareTo(b.person.id, true)
            }
            SortKey.SURNAME -> by({ it.name == null }) { it.name!! }
            SortKey.DATE -> by({ it.date == Int.MAX_VALUE }) { it.date }
            SortKey.AGE -> by({ it.age == Int.MAX_VALUE }) { it.age }
            // The birthday coming soonest is the greatest value (closest to 0)
            SortKey.BIRTHDAY -> by({ it.birthday == Int.MIN_VALUE }) { -it.birthday }
            SortKey.RELATIVES -> Comparator<PersonEntry> { a, b -> sign * a.relatives.compareTo(b.relatives) }
        }
        return entries.sortedWith(comparator)
    }

    /** All the digits of an ID as a number, like upstream's `U.extractNum`. */
    private fun extractNum(id: String): Long {
        var num = 0L
        var factor = 1L
        for (c in id.reversed()) if (c in '0'..'9') {
            num += (c - '0') * factor
            if (factor < 1_000_000_000_000_000L) factor *= 10
        }
        return num
    }
}
