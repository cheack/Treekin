package app.familygem.geni.profile

import android.content.Context
import app.familygem.U
import app.familygem.constant.Relation
import app.familygem.geni.family.ChildLineage
import app.familygem.geni.family.FamilyOverviewModel
import app.familygem.util.PersonUtil
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Person
import app.familygem.R as AppR

/** Which kind of family a group of relatives is, as the old Relatives page tells them apart. */
enum class RelativesGroupKind { ORIGIN, HALF, OWN }

/** A relative in a group. [details] is "Father · 1935 – 2001". [lineage] marks an adopted or foster child of this group's family. */
class RelativeMember(val person: Person, val name: String, val details: String?, val lineage: ChildLineage?)

/** The relatives of one family: [family] is the family they are listed under, [title] says which ("Origin family", "Own family"). */
class RelativesGroup(val family: Family, val kind: RelativesGroupKind, val title: String, val members: List<RelativeMember>, val subtitle: String? = null)

/** Everything the Relatives screen shows for [person]. */
class RelativesOverview(val person: Person, val name: String, val groups: List<RelativesGroup>)

/**
 * Groups the relatives of a person the way the old Relatives page does: the families the person comes from (parents and siblings),
 * the other families of each parent (half-siblings), then the person's own families (partners and children). A family with
 * nobody to list is left out; a family is listed once.
 */
object RelativesOverviewModel {

    fun build(context: Context, gedcom: Gedcom, person: Person): RelativesOverview {
        val groups = mutableListOf<RelativesGroup>()
        val seen = mutableSetOf<String>()
        val parentFamilies = person.getParentFamilies(gedcom)

        fun add(family: Family, kind: RelativesGroupKind, title: String, members: List<RelativeMember>, subtitle: String? = null) {
            if (members.isEmpty() || !seen.add(family.id.orEmpty())) return
            groups += RelativesGroup(family, kind, title, members, subtitle)
        }

        parentFamilies.forEach { family ->
            val title = when (person.parentFamilyRefs.firstOrNull { it.ref == family.id }?.relationshipType) {
                PersonUtil.lineageTypes[2] -> AppR.string.adoptive_family
                PersonUtil.lineageTypes[3] -> AppR.string.foster_family
                else -> AppR.string.origin_family
            }
            val members = family.getHusbands(gedcom).plus(family.getWives(gedcom)).map { member(context, family, it, Relation.PARENT) } +
                family.getChildren(gedcom).filterNot { it == person }.map { member(context, family, it, Relation.SIBLING) }
            add(family, RelativesGroupKind.ORIGIN, context.getString(title), members)
        }
        // The other families of each parent: the half-siblings
        parentFamilies.forEach { origin ->
            val branches = origin.getHusbands(gedcom).map { it to AppR.string.paternal_family } + origin.getWives(gedcom).map { it to AppR.string.maternal_family }
            branches.forEach { (parent, title) ->
                parent.getSpouseFamilies(gedcom).filter { it !in parentFamilies }.forEach { family ->
                    add(family, RelativesGroupKind.HALF, context.getString(title), family.getChildren(gedcom).map { member(context, family, it, Relation.HALF_SIBLING) },
                        parentsText(context, gedcom, family))
                }
            }
        }
        person.getSpouseFamilies(gedcom).forEach { family ->
            val members = family.getHusbands(gedcom).plus(family.getWives(gedcom)).filterNot { it == person }.map { member(context, family, it, Relation.PARTNER) } +
                family.getChildren(gedcom).map { member(context, family, it, Relation.CHILD) }
            add(family, RelativesGroupKind.OWN, context.getString(AppR.string.own_family), members)
        }
        return RelativesOverview(person, U.properName(person), groups)
    }

    /** The parents of a half-sibling family, "Ivan P and Olga K": tells apart the several families of one parent. */
    private fun parentsText(context: Context, gedcom: Gedcom, family: Family): String? {
        val names = family.getHusbands(gedcom).plus(family.getWives(gedcom)).map { U.properName(it) }.filter { it.isNotBlank() }
        return when (names.size) {
            0 -> null
            1 -> names[0]
            else -> context.getString(app.familygem.geni.R.string.geni_family_and, names[0], names[1])
        }
    }

    private fun member(context: Context, family: Family, relative: Person, relation: Relation): RelativeMember {
        val role = PersonUtil.writeRole(relative, family, relation, false).replaceFirstChar { it.uppercase() }
        val years = FamilyOverviewModel.details(context, relative)
        val lineage = if (relation == Relation.PARENT || relation == Relation.PARTNER) null else FamilyOverviewModel.lineageIn(relative, family.id)
        return RelativeMember(relative, U.properName(relative), listOfNotNull(role.takeIf { it.isNotEmpty() }, years).joinToString(" · ").ifEmpty { null }, lineage)
    }
}
