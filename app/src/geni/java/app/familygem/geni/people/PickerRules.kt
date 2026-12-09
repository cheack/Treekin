package app.familygem.geni.people

import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Person

/** Why a person cannot be chosen as a new relative in the picker. */
enum class Unavailable { SELF, RELATIVE, ANCESTOR, DESCENDANT, IN_FAMILY }

/**
 * Who the picker must not offer when linking an existing person as a relative: the person itself, anyone who is already a close relative
 * (a person linked twice, or as a child and a parent at the same time), and anyone who is an ancestor or a descendant (that would close a loop).
 * Close relatives are the parents, siblings, half-siblings, partners and children, as the Relatives screen lists them.
 */
object PickerRules {

    /** For a new relative of [pivot]. The map holds the reason by person ID. */
    fun forPerson(gedcom: Gedcom, pivot: Person): Map<String, Unavailable> {
        val result = linkedMapOf<String, Unavailable>()
        result[pivot.id] = Unavailable.SELF
        ancestors(gedcom, pivot).forEach { result.putIfAbsent(it, Unavailable.ANCESTOR) }
        descendants(gedcom, pivot).forEach { result.putIfAbsent(it, Unavailable.DESCENDANT) }
        close(gedcom, pivot).forEach { result[it] = Unavailable.RELATIVE } // Before the generations: a parent is "Already a relative", not "Ancestor"
        result[pivot.id] = Unavailable.SELF
        return result
    }

    /** For a new member of [family]: its partners and children are already in it. */
    fun forFamily(gedcom: Gedcom, family: Family): Map<String, Unavailable> {
        val result = linkedMapOf<String, Unavailable>()
        (family.getHusbands(gedcom) + family.getWives(gedcom) + family.getChildren(gedcom)).forEach { result[it.id] = Unavailable.IN_FAMILY }
        return result
    }

    private fun close(gedcom: Gedcom, person: Person): Set<String> {
        val ids = linkedSetOf<String>()
        val parentFamilies = person.getParentFamilies(gedcom)
        parentFamilies.forEach { family ->
            val parents = family.getHusbands(gedcom) + family.getWives(gedcom)
            parents.forEach { parent ->
                ids += parent.id
                parent.getSpouseFamilies(gedcom).forEach { half -> half.getChildren(gedcom).forEach { ids += it.id } } // Siblings and half-siblings
            }
            family.getChildren(gedcom).forEach { ids += it.id }
        }
        person.getSpouseFamilies(gedcom).forEach { family ->
            (family.getHusbands(gedcom) + family.getWives(gedcom) + family.getChildren(gedcom)).forEach { ids += it.id }
        }
        ids.remove(person.id)
        return ids
    }

    private fun ancestors(gedcom: Gedcom, person: Person): Set<String> {
        val seen = linkedSetOf<String>()
        val queue = ArrayDeque(listOf(person))
        while (queue.isNotEmpty()) {
            val next = queue.removeFirst()
            next.getParentFamilies(gedcom).flatMap { it.getHusbands(gedcom) + it.getWives(gedcom) }.forEach { if (seen.add(it.id)) queue.add(it) }
        }
        seen.remove(person.id)
        return seen
    }

    private fun descendants(gedcom: Gedcom, person: Person): Set<String> {
        val seen = linkedSetOf<String>()
        val queue = ArrayDeque(listOf(person))
        while (queue.isNotEmpty()) {
            val next = queue.removeFirst()
            next.getSpouseFamilies(gedcom).flatMap { it.getChildren(gedcom) }.forEach { if (seen.add(it.id)) queue.add(it) }
        }
        seen.remove(person.id)
        return seen
    }
}
