package app.familygem.geni.profile

import android.content.Context
import app.familygem.DateConverter
import app.familygem.Global
import app.familygem.U
import app.familygem.constant.Kind
import app.familygem.constant.Relation
import app.familygem.geni.people.BirthYears
import app.familygem.geni.Geni
import app.familygem.geni.GeniFacts
import app.familygem.geni.GeniLocations
import app.familygem.geni.GeniProfileDetails
import app.familygem.geni.map.GeniMapper
import app.familygem.geni.map.ProfileDetails
import app.familygem.geni.map.ProfileFields
import app.familygem.geni.sync.GeniLink
import app.familygem.geni.ui.initialsOf
import app.familygem.geni.people.PersonSync
import app.familygem.util.PersonUtil
import app.familygem.util.getSpouses
import app.familygem.visitor.MediaContainerList
import com.google.gson.JsonParser
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Person
import app.familygem.R as AppR
import app.familygem.geni.R as GR

/** What the sync says about the profile: [NONE] for a person that is not on Geni (nothing to show). */
enum class SyncBadge { NONE, SYNCED, WAITING, FAILED, CONFLICT;

    companion object {
        fun of(linked: Boolean, state: PersonSync?): SyncBadge = when {
            !linked -> NONE
            state == PersonSync.CONFLICT -> CONFLICT
            state == PersonSync.FAILED -> FAILED
            state == PersonSync.WAITING -> WAITING
            else -> SYNCED
        }
    }
}

/** A label and its value, with an optional second line (a place, a cause). */
data class OverviewRow(val label: String, val value: String, val detail: String? = null)

/** A relative of the family preview: [role] is the title under the name ("Son – Adopted"). */
data class OverviewRelative(val person: Person, val name: String, val role: String) {
    /** The given names, without the surname: what the preview card calls the person. */
    val given: String get() = person.names.orEmpty().firstOrNull()?.let { it.given ?: it.value?.substringBefore('/') }?.trim()?.takeIf { it.isNotEmpty() } ?: name
}

/** Everything the Profile card shows, read from the person; [relativeCount] and [mediaCount] count what the previews leave out. */
class ProfileOverview(
    val person: Person,
    val title: String?,
    val name: String,
    val alternateName: String?,
    val lifespan: String?,
    /** Null when the name gives no initial: the portrait shows a silhouette. */
    val initials: String?,
    val sync: SyncBadge,
    /** True for private, false for public, null when Geni did not say. */
    val private: Boolean?,
    val managedByYou: Boolean,
    /**
     * False for a private Geni profile that the account does not manage: Geni refuses its edits, so the card offers none.
     * A public profile, a person not on Geni and a profile whose managers cannot be told here stay editable.
     */
    val editable: Boolean,
    val life: List<OverviewRow>,
    val about: String?,
    val relatives: List<OverviewRelative>,
    val relativeCount: Int,
    val media: List<MediaContainerList.MediaWrapper>,
    val mediaCount: Int,
    val onGeni: List<OverviewRow>,
    val geniUrl: String?
)

/** Builds the [ProfileOverview] of a person. Reads the tree and, for a linked person, the stored Geni snapshot (no request). */
object ProfileOverviewModel {

    /** Relatives shown in the family preview, and photos in the media row (the last tile may be a "+N" counter). */
    const val FAMILY_SLOTS = 3
    const val MEDIA_SLOTS = 4

    fun build(context: Context, gedcom: Gedcom, person: Person, state: PersonSync?): ProfileOverview {
        val geniTree = GeniFacts.isGeniTree()
        val link = if (geniTree) GeniProfileDetails.linkOf(context, person) else null
        val snapshot = link?.snapshot
        val fields = ProfileFields.of(person)
        val name = U.properName(person)
        val alternate = alternateName(person, name)
        val details = ProfileDetails.ofSnapshot(snapshot)
        val relatives = relatives(person, gedcom)
        val media = MediaContainerList(gedcom, true).also { person.accept(it) }.list
        val showMedia = if (media.size > MEDIA_SLOTS) media.take(MEDIA_SLOTS - 1) else media
        val managed = link?.let { managedByYou(context, it) }
        val private = fields.isPublic?.not()
        return ProfileOverview(
            person = person,
            title = fields.title?.takeIf { it.isNotEmpty() },
            name = name,
            alternateName = alternate,
            lifespan = lifespan(context, person),
            initials = initials(name),
            sync = SyncBadge.of(link != null, state),
            private = private,
            managedByYou = managed == true,
            editable = canEdit(private, managed),
            life = life(context, person, link),
            about = fields.about,
            relatives = relatives.take(FAMILY_SLOTS),
            relativeCount = relatives.size,
            media = showMedia,
            mediaCount = media.size,
            onGeni = details?.let { onGeni(context, it) } ?: emptyList(),
            geniUrl = details?.browserUrl(Geni.config.host)
        )
    }

    /** The "On Geni" rows of the snapshot, as [GeniProfileDetails.rows] reads them, with the profile's other events under one label. */
    fun onGeni(context: Context, d: ProfileDetails): List<OverviewRow> = buildList {
        fun yesNo(value: Boolean) = context.getString(if (value) AppR.string.yes else AppR.string.no)
        d.relationship?.let { add(OverviewRow(context.getString(GR.string.geni_detail_relationship), it)) }
        d.email?.let { add(OverviewRow(context.getString(GR.string.geni_detail_email), it)) }
        if (d.phones.isNotEmpty()) add(OverviewRow(context.getString(GR.string.geni_detail_phones), d.phones[0], d.phones.drop(1).joinToString("\n").takeIf { it.isNotEmpty() }))
        d.residence?.let { add(OverviewRow(context.getString(GR.string.geni_profile_lives_in), it)) }
        val events = d.events.map { listOfNotNull(it.name, it.date, it.place).joinToString(" · ") }
        if (events.isNotEmpty()) add(OverviewRow(context.getString(GR.string.geni_profile_other_events), events[0], events.drop(1).joinToString("\n").takeIf { it.isNotEmpty() }))
        d.managers?.takeIf { it > 0 }?.let { add(OverviewRow(context.getString(GR.string.geni_detail_managers), context.resources.getQuantityString(GR.plurals.geni_detail_managers_count, it, it))) }
        d.claimed?.let { add(OverviewRow(context.getString(GR.string.geni_detail_claimed), yesNo(it))) }
        d.curator?.let { add(OverviewRow(context.getString(GR.string.geni_detail_curator), yesNo(it))) }
        d.bigTree?.let { add(OverviewRow(context.getString(GR.string.geni_detail_big_tree), yesNo(it))) }
        d.mergePending?.let { add(OverviewRow(context.getString(GR.string.geni_detail_merge_pending), yesNo(it))) }
    }

    /** The first name of another language if there is one (in the Geni tree: a name with a locale), else null. */
    private fun alternateName(person: Person, main: String): String? =
        person.names.orEmpty().drop(1).map { U.firstAndLastName(it, " ") }.firstOrNull { !it.isNullOrBlank() && it != main }

    fun initials(name: String): String? = initialsOf(name)

    /** The dates written out in the language of the app, with a lowercase qualifier ("between 1937 and 1938", "before March 1990"). */
    fun dateText(gedcomDate: String): String? {
        val converter = DateConverter(gedcomDate)
        val text = converter.writeDateLong().takeIf { it.isNotBlank() } ?: return null
        val qualified = converter.kind !in listOf(Kind.EXACT, Kind.INTERPRETED, Kind.PHRASE) // Their text starts with a capitalized qualifier word
        return if (qualified) text.replaceFirstChar { it.lowercase() } else text
    }

    /** One end of the lifespan: the year, "about" for an inexact date, "before" and "after" for open ends. */
    private fun yearText(context: Context, gedcomDate: String): String? {
        val converter = DateConverter(gedcomDate)
        if (converter.kind == Kind.PHRASE) return converter.writeDate(true).takeIf { it.isNotBlank() }
        val span = BirthYears.of(gedcomDate) ?: return null
        return when (converter.kind) {
            Kind.EXACT, Kind.INTERPRETED -> "${span.from}"
            Kind.BEFORE, Kind.TO -> context.getString(AppR.string.before).lowercase() + " ${span.to}"
            Kind.AFTER, Kind.FROM -> context.getString(AppR.string.after).lowercase() + " ${span.from}"
            else -> context.getString(GR.string.geni_profile_about_year, "${span.to}")
        }
    }

    /** "about 1938 – 1990": birth (or baptism) and death (or burial) years; a living person gets the start only. */
    fun lifespan(context: Context, person: Person): String? {
        val facts = person.eventsFacts.orEmpty()
        fun year(vararg tags: String) = tags.firstNotNullOfOrNull { tag -> facts.firstOrNull { it.tag == tag && !it.date.isNullOrBlank() }?.date }
            ?.let { yearText(context, it) }
        val start = year("BIRT", "CHR", "BAPM")
        val end = year("DEAT", "BURI")
        return when {
            start != null && end != null -> "$start – $end"
            start != null -> if (U.isDead(person)) "$start –" else start
            end != null -> "– $end"
            else -> null
        }
    }

    private val LIFE = listOf(
        listOf("BIRT") to GR.string.geni_profile_born,
        listOf("BAPM", "CHR") to GR.string.geni_profile_baptized,
        listOf("DEAT") to GR.string.geni_profile_died,
        listOf("BURI") to GR.string.geni_profile_buried
    )

    /** Birth, baptism, death, burial, then residence and every occupation. Notes, sources and other events stay in the Events page. */
    fun life(context: Context, person: Person, link: GeniLink?): List<OverviewRow> {
        val facts = person.eventsFacts.orEmpty()
        val rows = mutableListOf<OverviewRow>()
        for ((tags, label) in LIFE) {
            val fact = facts.firstOrNull { it.tag in tags } ?: continue
            row(context, context.getString(label), fact, link)?.let { rows += it }
        }
        facts.firstOrNull { it.tag == "RESI" }?.let { row(context, context.getString(AppR.string.residence), it, link)?.let(rows::add) }
        facts.filter { it.tag == "OCCU" && !it.value.isNullOrBlank() }.forEach { rows += OverviewRow(context.getString(AppR.string.occupation), it.value) }
        return rows
    }

    private fun row(context: Context, label: String, fact: EventFact, link: GeniLink?): OverviewRow? {
        val date = fact.date?.takeIf { it.isNotBlank() }?.let { dateText(it) }
        val place = placeOf(context, fact, link)
        val cause = fact.cause?.takeIf { it.isNotBlank() }
        val rest = listOfNotNull(place, cause).joinToString(" · ").takeIf { it.isNotEmpty() }
        return when {
            date != null -> OverviewRow(label, date, rest)
            rest != null -> OverviewRow(label, listOfNotNull(place).firstOrNull() ?: rest, cause.takeIf { place != null })
            fact.tag == "DEAT" && (fact.value == "Y" || fact.value.isNullOrBlank()) -> OverviewRow(label, context.getString(AppR.string.yes))
            else -> null
        }
    }

    /** The structured place of a fact of a linked person (parts joined), or the plain place text. */
    private fun placeOf(context: Context, fact: EventFact, link: GeniLink?): String? {
        val parts = if (link != null) GeniLocations.effective(fact, GeniLocations.baseline(link.snapshot, fact.tag, false)) else null
        return (parts?.joined ?: fact.place)?.takeIf { it.isNotBlank() }
    }

    /**
     * Partners, then children, parents and siblings: the first [FAMILY_SLOTS] are previewed. The title under a name is the role
     * of the family, with the lineage ("– Adopted") for a child or parent of an adopted or foster link.
     */
    fun relatives(person: Person, gedcom: Gedcom): List<OverviewRelative> {
        val partners = mutableListOf<OverviewRelative>()
        val children = mutableListOf<OverviewRelative>()
        val parents = mutableListOf<OverviewRelative>()
        val siblings = mutableListOf<OverviewRelative>()
        val seen = mutableSetOf<String>()
        fun add(list: MutableList<OverviewRelative>, relative: Person, family: Family, relation: Relation) {
            if (relative.id == person.id || !seen.add(relative.id)) return
            list += OverviewRelative(relative, U.properName(relative), PersonUtil.writeRole(relative, family, relation, false) + PersonUtil.writeLineage(relative, family))
        }
        person.getSpouseFamilies(gedcom).forEach { family ->
            family.getSpouses().forEach { add(partners, it, family, Relation.PARTNER) }
            family.getChildren(gedcom).forEach { add(children, it, family, Relation.CHILD) }
        }
        person.getParentFamilies(gedcom).forEach { family ->
            family.getSpouses().forEach { add(parents, it, family, Relation.PARENT) }
            family.getChildren(gedcom).forEach { add(siblings, it, family, Relation.SIBLING) }
        }
        return partners + children + parents + siblings
    }

    /** Whether [person] may be edited here, by [canEdit]: the Profile card, the Tree's and the People list's menus ask the same. */
    fun canEditPerson(context: Context, person: Person): Boolean {
        val link = (if (GeniFacts.isGeniTree()) GeniProfileDetails.linkOf(context, person) else null) ?: return true
        return canEdit(ProfileFields.of(person).isPublic?.not(), managedByYou(context, link))
    }

    /** Whether the card offers Edit: not for a [private] profile the account does not manage ([managed] false); null means unknown. */
    fun canEdit(private: Boolean?, managed: Boolean?): Boolean = !(private == true && managed == false)

    /**
     * True for the account's own profile and for a profile whose snapshot lists the account among its managers, false for another
     * profile with a list of managers, null when it cannot be told (no account of the tree, no snapshot or no managers in it). Needs no request.
     */
    private fun managedByYou(context: Context, link: GeniLink): Boolean? {
        val owner = try {
            kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) { Geni.store(context).tree(Global.settings.openTree)?.ownerGeniId }
        } catch (e: Exception) {
            null
        } ?: return null
        if (link.geniId == owner) return true
        val managers = runCatching { JsonParser.parseString(link.snapshot ?: return null).asJsonObject.getAsJsonArray("managers") }.getOrNull() ?: return null
        val number = owner.substringAfterLast('-')
        return managers.any { element ->
            val text = when {
                element.isJsonPrimitive -> element.asString
                element.isJsonObject -> element.asJsonObject.get("id")?.takeIf { it.isJsonPrimitive }?.asString ?: element.asJsonObject.get("url")?.takeIf { it.isJsonPrimitive }?.asString
                else -> null
            }
            text != null && (text == owner || text.substringAfterLast('/') == owner || text.endsWith("-$number"))
        }
    }
}
