package app.familygem.geni.families

import app.familygem.Global
import app.familygem.U
import app.familygem.geni.people.PeopleSearch
import app.familygem.util.getSpouses
import app.familygem.util.writeContent
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Person

/** The sort choices of the Families list, as in the upstream list (the ID is offered in expert mode only). */
enum class FamilySortKey { ID, SURNAME, MEMBERS }

/** A sort choice and its direction. */
data class FamilyOrder(val key: FamilySortKey, val descending: Boolean = false) {
    /** What picking [chosen] in the sort menu gives: the same key again turns the direction over. */
    fun choose(chosen: FamilySortKey) = if (chosen == key) copy(descending = !descending) else FamilyOrder(chosen)
}

/** The marriage or divorce a row tells about: the divorce when the family has one, else the marriage. */
class FamilyEvent(val divorce: Boolean, val date: String?, val place: String?)

/** A family of the list with the fields displaying, sorting and searching need. */
class FamilyEntry(
    val family: Family,
    val id: String,
    /** Partners that exist in the tree: the first husband, the first wife, then the others; at most two are drawn. */
    val partners: List<Person> = emptyList(),
    val partnerNames: List<String> = emptyList(),
    val children: List<Person> = emptyList(),
    val childNames: List<String> = emptyList(),
    /** Husband, wife and child links, also those that point to nobody. */
    val members: Int = 0,
    /** The surname shown under the Surname sort and compared in lowercase; null for a family without a named member. */
    val surname: String? = null,
    /** Lowercase names, facts and (in expert mode) the ID, for the search. */
    val text: String = "",
    val event: FamilyEvent? = null
) {
    val lowerSurname: String? = surname?.lowercase()
}

/** Builds the [FamilyEntry] of a family from the open tree. Does no UI work, so it can run off the main thread. */
object FamilyEntries {

    fun build(family: Family, expert: Boolean, unnamed: String): FamilyEntry {
        val gedcom = Global.gc
        val husbands = family.getHusbands(gedcom)
        val wives = family.getWives(gedcom)
        val children = family.getChildren(gedcom)
        val partners = family.getSpouses()
        fun names(people: List<Person>) = people.map { U.properName(it).ifBlank { unnamed } }
        val surname = (husbands.firstOrNull() ?: wives.firstOrNull() ?: children.firstOrNull())?.let { U.surname(it) }
        val text = StringBuilder()
        if (expert) text.append(family.id).append(' ')
        (husbands + wives + children).forEach { text.append(U.properName(it)).append(' ') }
        family.eventsFacts.filterNot { it.value == "Y" }.forEach { text.append(it.writeContent()).append(' ') } // Time-consuming
        val facts = family.eventsFacts.orEmpty()
        val shown = facts.firstOrNull { it.tag == "DIV" } ?: facts.firstOrNull { it.tag == "MARR" }
        return FamilyEntry(
            family = family, id = family.id,
            partners = partners, partnerNames = names(partners), children = children, childNames = names(children),
            members = family.husbandRefs.size + family.wifeRefs.size + family.childRefs.size,
            surname = surname, text = text.toString().lowercase(),
            event = shown?.let { FamilyEvent(it.tag == "DIV", it.date?.takeIf(String::isNotBlank), it.place?.takeIf(String::isNotBlank)) }
        )
    }
}

object FamilySearch {

    /** Families whose text has every word of the query, in the order of [entries]; a blank query keeps all. */
    fun filter(entries: List<FamilyEntry>, query: String): List<FamilyEntry> {
        val words = PeopleSearch.words(query)
        if (words.isEmpty()) return entries
        return entries.filter { entry -> words.all { entry.text.contains(it) } }
    }
}

object FamilySort {

    /** The families in the chosen order; those without a surname come last in both directions. The sort is stable. */
    fun sort(entries: List<FamilyEntry>, order: FamilyOrder?, idsNumeric: Boolean): List<FamilyEntry> {
        if (order == null) return entries
        val sign = if (order.descending) -1 else 1
        val comparator = when (order.key) {
            FamilySortKey.ID -> Comparator<FamilyEntry> { a, b ->
                sign * if (idsNumeric) extractNum(a.id).compareTo(extractNum(b.id)) else a.id.compareTo(b.id, true)
            }
            FamilySortKey.SURNAME -> Comparator<FamilyEntry> { a, b ->
                val x = a.lowerSurname
                val y = b.lowerSurname
                when {
                    x == null && y == null -> 0
                    x == null -> 1
                    y == null -> -1
                    else -> sign * x.compareTo(y)
                }
            }
            FamilySortKey.MEMBERS -> Comparator<FamilyEntry> { a, b -> sign * a.members.compareTo(b.members) }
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
