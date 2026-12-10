package app.familygem.geni.family

import android.content.Context
import app.familygem.constant.Relation
import app.familygem.geni.profile.ProfileOverviewModel
import app.familygem.util.getSpouseRefs
import app.familygem.util.getSpouses
import app.familygem.U
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Person
import org.folg.gedcom.model.SpouseRef
import app.familygem.R as AppR
import app.familygem.geni.R as GR

/** How a child belongs to the family; a birth child shows no mark. */
enum class ChildLineage {
    ADOPTED, FOSTER;

    /** The badge text for a child of [sex]: in Russian "Усыновлён" or "Удочерена", "Приёмный" or "Приёмная". */
    fun badge(sex: app.familygem.util.SexUtil): Int = when (this) {
        ADOPTED -> if (sex.isFemale()) app.familygem.geni.R.string.geni_badge_adopted_female else app.familygem.geni.R.string.geni_badge_adopted
        FOSTER -> if (sex.isFemale()) app.familygem.geni.R.string.geni_badge_foster_female else app.familygem.geni.R.string.geni_badge_foster
    }
}

/** A partner or a child of the family. [details] is the life line under the name ("1935 – 2001", "born 1965"). */
class FamilyMember(val person: Person, val ref: SpouseRef, val name: String, val details: String?, val lineage: ChildLineage? = null)

/** An event of the family: the marriage, the divorce, any other. [summary] reads "after 1958 · Tula". */
class FamilyEventRow(val event: EventFact, val title: String, val summary: String)

/** The family a partner comes from: "Pyotr Orlov and Maria Orlova · married 1934". [partner] is the one whose parents these are. */
class FamilyParents(val partner: Person, val title: String, val text: String)

/** Everything the Family card shows. */
class FamilyOverview(
    val family: Family,
    val partners: List<FamilyMember>,
    val children: List<FamilyMember>,
    val events: List<FamilyEventRow>,
    val canAddMarriage: Boolean,
    val canAddDivorce: Boolean,
    /** What the partner button says: a parent when there are children already. Null when the family has no room for a person. */
    val addPartner: Relation?,
    val canLinkPerson: Boolean,
    val parents: List<FamilyParents>
)

/** Builds the [FamilyOverview] of a family from the tree. */
object FamilyOverviewModel {

    /** True for an event with nothing entered: a Marriage or Divorce added from the card and left without Done, which is dropped. */
    fun isBlank(event: EventFact): Boolean = // "Y" is what upstream writes in a Marriage or Divorce saved without date ("it happened")
        (event.value.isNullOrBlank() || event.value == "Y") &&
            listOf(event.type, event.date, event.place, event.cause).all { it.isNullOrBlank() } && event.address == null &&
            event.husband == null && event.wife == null && event.notes.isEmpty() && event.noteRefs.isEmpty() &&
            event.media.isEmpty() && event.mediaRefs.isEmpty() && event.sourceCitations.isEmpty() && event.extensions.isNullOrEmpty()

    fun build(context: Context, gedcom: Gedcom, family: Family, eventTitle: (EventFact) -> String): FamilyOverview {
        val partners = family.getSpouseRefs().mapNotNull { member(context, gedcom, family, it, null) }
        val children = family.childRefs.mapNotNull { member(context, gedcom, family, it, lineage(gedcom, family, it), born = true) }
        val events = family.eventsFacts.orEmpty().filter { !it.tag.isNullOrEmpty() }.map { FamilyEventRow(it, eventTitle(it), summary(it)) }
        val tags = events.map { it.event.tag }
        val room = family.husbandRefs.size + family.wifeRefs.size < 2
        val members = family.getHusbands(gedcom) + family.getWives(gedcom) + family.getChildren(gedcom)
        return FamilyOverview(
            family = family,
            partners = partners,
            children = children,
            events = events,
            canAddMarriage = "MARR" !in tags,
            canAddDivorce = "DIV" !in tags,
            addPartner = if (room) (if (family.childRefs.isEmpty()) Relation.PARTNER else Relation.PARENT) else null,
            canLinkPerson = app.familygem.Global.settings.expert || !members.containsAll(gedcom.people),
            parents = partners.mapNotNull { parentsOf(context, gedcom, it.person) }
        )
    }

    private fun member(context: Context, gedcom: Gedcom, family: Family, ref: SpouseRef, lineage: ChildLineage?, born: Boolean = false): FamilyMember? {
        val person = ref.getPerson(gedcom) ?: return null
        return FamilyMember(person, ref, U.properName(person), details(context, person, born), lineage)
    }

    /**
     * The dates under a name, as the Profile hero writes them ("about 1938 – before 1990"); a child alive with only a birth year reads
     * "born 1965". The years are left-to-right isolates, so a right-to-left row keeps their order.
     */
    fun details(context: Context, person: Person, born: Boolean = false): String? {
        val span = ProfileOverviewModel.lifespan(context, person) ?: return null
        val text = if (born && !span.contains('–')) context.getString(GR.string.geni_people_born_year, ltr(span)) else ltr(span)
        return text.takeIf { it.isNotEmpty() }
    }

    private fun ltr(text: String) = "\u2066$text\u2069"

    private fun lineage(gedcom: Gedcom, family: Family, ref: SpouseRef): ChildLineage? {
        val child = ref.getPerson(gedcom) ?: return null
        return lineageIn(child, family.id)
    }

    /** How [child] belongs to the family with ID [familyId]: only that family's link counts, never the child's link to another family. */
    fun lineageIn(child: Person, familyId: String?): ChildLineage? {
        if (familyId == null) return null
        return when (child.parentFamilyRefs.firstOrNull { it.ref == familyId }?.relationshipType) {
            "adopted" -> ChildLineage.ADOPTED
            "foster" -> ChildLineage.FOSTER
            else -> null
        }
    }

    /** The date and the place of an event, "after 1958 · Tula"; empty when it has neither. */
    fun summary(event: EventFact): String = listOfNotNull(
        event.date?.takeIf { it.isNotBlank() }?.let { ProfileOverviewModel.dateText(it) }, event.place?.takeIf { it.isNotBlank() }
    ).joinToString(" · ")

    /** The first family the partner is a child of, with the names of its parents and the year of their marriage; null for none. */
    private fun parentsOf(context: Context, gedcom: Gedcom, partner: Person): FamilyParents? {
        val family = partner.getParentFamilies(gedcom).firstOrNull() ?: return null
        val names = family.getSpouses(gedcom).map { U.properName(it) }.filter { it.isNotBlank() }
        val given = partner.names.orEmpty().firstOrNull()?.let { it.given ?: it.value?.substringBefore('/') }?.trim()?.takeIf { it.isNotEmpty() } ?: U.properName(partner)
        val who = when (names.size) {
            0 -> context.getString(AppR.string.family)
            1 -> names[0]
            else -> context.getString(GR.string.geni_family_and, names[0], names[1])
        }
        val married = family.eventsFacts.orEmpty().firstOrNull { it.tag == "MARR" }?.date?.takeIf { it.isNotBlank() }
            ?.let { ProfileOverviewModel.dateText(it) }?.let { context.getString(GR.string.geni_family_married, it) }
        return FamilyParents(partner, context.getString(GR.string.geni_family_parents_of, given), listOfNotNull(who, married).joinToString(" · "))
    }
}
