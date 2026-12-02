package app.familygem.geni.people

import app.familygem.DateConverter
import app.familygem.U
import app.familygem.constant.Format
import app.familygem.util.writeContent
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.Person
import org.joda.time.Days
import org.joda.time.LocalDate
import org.joda.time.Period
import org.joda.time.Years
import java.util.Locale

/** How a person's life reads in a row: "1905 – 1972 · Tula". */
class LifeLine(val birth: String?, val death: String?, val place: String?)

/** Builds what the list needs from a person: the search text and the sort values of the upstream list, and the birth years. */
object PeopleEntries {

    /**
     * @param now Today, or the date fixed in the tree's settings; @param lifeSpan Years after which a person without a death is no longer alive;
     * @param relatives The person's relative count, read on the main thread because it walks the global tree
     */
    fun build(person: Person, expert: Boolean, now: LocalDate, lifeSpan: Int, relatives: Int): PersonEntry {
        // One string with all names and personal events
        val builder = StringBuilder()
        if (expert) builder.append(person.id).append(' ')
        for (name in person.names) builder.append(U.firstAndLastName(name, " ")).append(' ')
        for (event in person.eventsFacts) {
            if (!("SEX" == event.tag || "Y" == event.value)) builder.append(event.writeContent()).append(' ')
        }

        var date = Int.MAX_VALUE // The first date of the person's life
        val converter = DateConverter("")
        for (event in person.eventsFacts) {
            if (event.date != null) {
                converter.analyze(event.date)
                date = converter.getDateNumber()
                break
            }
        }

        // Age in days and days to the next birthday
        var age = Int.MAX_VALUE
        var birthday = Int.MIN_VALUE
        val start = person.eventsFacts.firstOrNull { it.tag == "BIRT" && it.date != null }?.let { DateConverter(it.date) }
        var end = person.eventsFacts.firstOrNull { it.tag == "DEAT" && it.date != null }?.let { DateConverter(it.date) }
        val startDate = start?.firstDate?.date
        if (start != null && startDate != null && start.isSingleKind) {
            val living = !U.isDead(person) && Years.yearsBetween(startDate, now).years <= lifeSpan
            if (start.firstDate.hasYear) {
                if (living && end == null && (startDate.isBefore(now) || startDate.isEqual(now))) end = DateConverter(now)
                val endDate = end?.firstDate?.date
                if (endDate != null && end!!.isSingleKind && end.firstDate.hasYear && (startDate.isBefore(endDate) || startDate.isEqual(endDate))) {
                    age = Days.daysBetween(startDate, endDate).days
                }
            }
            if (living && (start.firstDate.format == Format.D_M_Y || start.firstDate.format == Format.D_M)) {
                val ageYears = Period(startDate, now).years
                var nextBirthday = startDate.plusYears(ageYears)
                if (nextBirthday.isBefore(now)) nextBirthday = startDate.plusYears(ageYears + 1)
                birthday = Days.daysBetween(nextBirthday, now).days
            }
        }

        val birth = person.eventsFacts.filter { it.tag == "BIRT" }.firstNotNullOfOrNull { BirthYears.of(it.date) }
        val places = person.eventsFacts.mapNotNull { it.place?.trim()?.lowercase()?.takeIf { place -> place.isNotEmpty() } }
        return PersonEntry(person, builder.toString().lowercase(), surnameGivenName(person), date, age, birthday,
            relatives, birth, places.joinToString("\n"))
    }

    /** The birth, the death and the place of the person's life; a date keeps its GEDCOM qualifier ("1972?", "←1960", "1850~1860"). */
    /**
     * The secondary line of a row: dates, then place ("1905 – 1972? · Tula", "born 1965"). Each part is a bidi isolate, so in a right-to-left
     * row the years keep their order and "?" stays on its year: the range and the years are left-to-right isolates, the "born"/"died" labels
     * ([born], [died] take the isolated year) and the place take the direction of their own first letter.
     */
    fun details(life: LifeLine, born: (String) -> String, died: (String) -> String): String {
        fun ltr(text: String) = "$LRI$text$PDI"
        fun own(text: String) = "$FSI$text$PDI"
        val dates = when {
            life.birth != null && life.death != null -> ltr(life.birth + " – " + life.death)
            life.birth != null -> own(born(ltr(life.birth)))
            life.death != null -> own(died(ltr(life.death)))
            else -> null
        }
        return listOfNotNull(dates, life.place?.let(::own)).joinToString(" · ")
    }

    /** Unicode bidi controls: left-to-right isolate, first-strong isolate, pop directional isolate. */
    private const val LRI = '⁦'
    private const val FSI = '⁨'
    private const val PDI = '⁩'

    fun lifeLine(person: Person): LifeLine {
        fun year(date: String?): String? {
            if (date.isNullOrBlank()) return null
            val converter = DateConverter(date)
            return converter.writeDate(true).ifEmpty { converter.writeDate(false) }.ifEmpty { null }
        }
        val events = person.eventsFacts
        val birth = events.firstOrNull { it.tag == "BIRT" && year(it.date) != null }
        val death = events.firstOrNull { it.tag == "DEAT" && year(it.date) != null }
        fun place(tag: String) = events.firstOrNull { it.tag == tag && !it.place.isNullOrBlank() }?.place?.trim()
        val place = place("BIRT") ?: place("DEAT") ?: events.firstOrNull { !it.place.isNullOrBlank() }?.place?.trim()
        return LifeLine(birth?.let { year(it.date) }, death?.let { year(it.date) }, place)
    }

    /**
     * Writes a string with surname and given name concatenated: "salvadormichele ", "vallefrancesco maria " or " donatella ".
     * The same rules as the upstream list (it sorts by this).
     */
    private fun surnameGivenName(person: Person): String? {
        val name: Name = person.names.firstOrNull() ?: return null
        val value = name.value
        if (value == null && name.given == null && name.surname == null) return null
        var given = ""
        var surname = " " // There must be a space to sort names without surname
        if (value != null) {
            if (value.replace('/', ' ').trim { it <= ' ' }.isEmpty()) return null // Empty value
            if (value.indexOf('/') > 0) given = value.substring(0, value.indexOf('/')) // Given name before '/'
            else if (value.indexOf('/') < 0) given = value // Name only without any '/'
            else if (value.lastIndexOf('/') >= 0 && value.lastIndexOf('/') < value.length - 1) given =
                value.substring(value.lastIndexOf('/') + 1).trim { it <= ' ' } // Something after last '/'
            if (value.lastIndexOf('/') - value.indexOf('/') > 1) // If there is a surname between two '/'
                surname = value.substring(value.indexOf('/') + 1, value.lastIndexOf('/'))
            else if (name.surname != null) surname = name.surname
            val prefix = name.prefix
            if (prefix != null && given.startsWith(prefix)) given = given.substring(prefix.length).trim { it <= ' ' }
        } else {
            if (name.given != null) given = name.given
            if (name.surname != null) surname = name.surname
        }
        val surPrefix = name.surnamePrefix
        if (surPrefix != null && surname.startsWith(surPrefix)) surname = surname.substring(surPrefix.length).trim { it <= ' ' }
        return (surname + given).lowercase(Locale.getDefault())
    }
}
