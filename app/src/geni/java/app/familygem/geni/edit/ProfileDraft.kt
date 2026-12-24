package app.familygem.geni.edit

import app.familygem.geni.GeniFacts
import app.familygem.geni.GeniLocations
import app.familygem.geni.map.GeniMapper
import app.familygem.geni.map.GivenNameParts
import app.familygem.geni.map.LocaleName
import app.familygem.geni.map.LocaleNames
import app.familygem.geni.map.NameTags
import app.familygem.geni.map.ProfileFields
import app.familygem.util.FamilyUtil
import app.familygem.util.cleanUpFields
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.Person

/** A name in another language as the form edits it: every [LocaleName.KEYS] field as text. */
data class LocaleDraft(val code: String, val values: Map<String, String> = emptyMap()) {
    operator fun get(key: String): String = values[key].orEmpty()
    fun with(key: String, value: String) = copy(values = values + (key to value))
    fun name(): LocaleName = LocaleName.of(values)

    companion object {
        fun of(code: String, name: LocaleName) = LocaleDraft(code, LocaleName.KEYS.associateWith { name[it].orEmpty() })
    }
}

/** The fields of the profile form that are plain text, by key. */
object ProfileKey {
    const val FIRST = "first"
    const val MIDDLE = "middle"
    const val LAST = "last"
    const val BIRTH_SURNAME = "birthSurname"
    const val TITLE = "title"
    const val SUFFIX = "suffix"
    const val NICKNAMES = "nicknames"
    const val DISPLAY = "display"
    const val OCCUPATION = "occupation"
    const val ABOUT = "about"
    const val EMAIL = "email"
}

/** What keeps the profile form from saving, by the field to focus. */
sealed class ProfileError {
    data class Date(val tag: String) : ProfileError()
    data class Event(val tag: String, val errors: Set<EventError>) : ProfileError()
    object Email : ProfileError()
    /** A new person needs at least a first name: without one it has no name anywhere in the tree. */
    object FirstName : ProfileError()
}

/**
 * The whole Edit profile form of a person of a Geni tree, apart from the views: what the person had when the form was filled
 * ([initial], the `initial*` values of the events and languages) and what the user changed. Nothing reaches the person before
 * [applyTo]; only the fields the user changed are written, over the person as it is then. Kept across recreation as JSON.
 *
 * The rules are the ones the View form had (the former `GeniProfileEditor`): names stored in pieces or surname first
 * come back that way, a birth name listed first is not the main name, an untouched legacy date or place stays as written, an empty
 * display name or title is an explicit clear, privacy is written when touched or changed, and languages merge field by field.
 */
data class ProfileDraft(
    val isNew: Boolean = false,
    /** A new person that a Geni add creates: offered an email and the languages. */
    val newRelative: Boolean = false,
    /** A new child or sibling: Birth, Adopted or Foster. */
    val lineageOffered: Boolean = false,
    val localesShown: Boolean = false,
    /** Linked to Geni, but its last version cannot be read. */
    val unavailable: Boolean = false,
    /** Privacy can be chosen: known, or the person has no Geni version yet. */
    val privacyUsable: Boolean = true,
    /** Privacy when the form was filled: the stored tag, else Geni's last version; null when neither is known. */
    val initialPublic: Boolean? = null,
    /** Keys of the primary name in Geni's last version: not offered as languages. */
    val primaryLocales: List<String> = emptyList(),
    /** How the main name was stored, so it goes back the same way (upstream rules). */
    val nameFromPieces: Boolean = false,
    val surnameBefore: Boolean = false,
    val nameSuffix: String = "",
    val initial: Map<String, String> = emptyMap(),
    val fields: Map<String, String> = emptyMap(),
    val initialSex: String? = null,
    val sex: String? = null,
    val initialDead: Boolean = false,
    val dead: Boolean = false,
    /** The privacy the user wants; with Deceased off the profile shows private, and Deceased back on restores this. */
    val publicChoice: Boolean = false,
    /** The user touched Privacy: an explicit choice, also when it ends where it started. */
    val publicTouched: Boolean = false,
    val events: Map<String, EventDraft> = emptyMap(),
    /** The languages when the form was filled; null when the list is not shown. */
    val initialLocales: Map<String, LocaleDraft>? = null,
    val locales: List<LocaleDraft> = emptyList(),
    /** "adopted", "foster" or null for Birth. */
    val lineage: String? = null,
    /**
     * A person of a tree that is not a Geni tree (opened from the Tree): no privacy, no languages, no Geni-only fields (display name,
     * title, about) and no Geni tags written; places are plain GEDCOM text.
     */
    val local: Boolean = false
) {
    operator fun get(key: String): String = fields[key].orEmpty()
    fun with(key: String, value: String) = copy(fields = fields + (key to value))
    fun changed(key: String): Boolean = this[key].trim() != initial[key].orEmpty().trim()
    fun event(tag: String): EventDraft = events[tag] ?: EventDraft(tag)
    fun withEvent(draft: EventDraft) = copy(events = events + (draft.tag to draft))

    /** Whether the Privacy switch is on, and whether it can be used. */
    val publicShown: Boolean get() = publicChoice && dead
    val publicEnabled: Boolean get() = privacyUsable && dead

    fun withPublic(checked: Boolean) = copy(publicChoice = checked, publicTouched = true)

    /** Languages that can be added: the catalog less the listed ones and the primary name's. */
    fun localeChoices(all: List<String>): List<String> = all.filter { code -> locales.none { it.code == code } && code !in primaryLocales }

    /** Everything the form would write differs from what it started with. */
    val isDirty: Boolean get() = fields.any { (k, v) -> v.trim() != initial[k].orEmpty().trim() } || sex != initialSex || dead != initialDead ||
            publicTouched || events.values.any { it.changed } || lineage != null ||
            (initialLocales != null && locales.map { it.code to it.name() }.filter { !it.second.isEmpty } != initialLocales.map { it.key to it.value.name() })

    /**
     * The errors that keep the form open, in the order of the form. [current] gives the location an event's fact has now and whether
     * its parts are unknown (see [EventDraft.errors]).
     */
    fun errors(current: (String) -> Pair<app.familygem.geni.map.LocationParts, Boolean>): List<ProfileError> {
        val errors = mutableListOf<ProfileError>()
        if (isNew && this[ProfileKey.FIRST].trim().isEmpty()) errors += ProfileError.FirstName // First: the focus goes to the first error
        for (tag in EVENT_TAGS) {
            if (tag == DEATH && !dead) continue
            val draft = events[tag] ?: continue
            if (!draft.changed) continue
            val (location, legacy) = current(tag)
            val found = draft.errors(location, legacy)
            if (EventError.DATE_NOT_SUPPORTED in found) errors += ProfileError.Date(tag)
            (found - EventError.DATE_NOT_SUPPORTED).takeIf { it.isNotEmpty() }?.let { errors += ProfileError.Event(tag, it) }
        }
        val email = this[ProfileKey.EMAIL].trim()
        if (newRelative && email.isNotEmpty() && !EMAIL.matches(email)) errors += ProfileError.Email
        return errors
    }

    /** The email typed for a new relative; null when not offered or blank. */
    val email: String? get() = if (newRelative) this[ProfileKey.EMAIL].trim().ifEmpty { null } else null

    /**
     * Writes the changed fields to [person] (a new person too). [baseline] is Geni's last version of the person and [unavailable] whether
     * it is linked but that version cannot be read, both as they are at save time.
     * The new person's identity for the Geni add, its ID, family links and lineage are the caller's.
     */
    fun applyTo(person: Person, baseline: ProfileFields?, unavailable: Boolean = this.unavailable) {
        if (newRelative && GeniMapper.getTag(person, GeniMapper.ADD_IDENTITY_TAG) == null)
            GeniMapper.setTag(person, GeniMapper.ADD_IDENTITY_TAG, java.util.UUID.randomUUID().toString())
        val first = clean(ProfileKey.FIRST)
        val middle = clean(ProfileKey.MIDDLE)
        val givenBefore = given(LocaleNames.main(person)?.value)
        val nameChanged = isNew || changed(ProfileKey.FIRST) || changed(ProfileKey.MIDDLE) || changed(ProfileKey.LAST)
        if (nameChanged) writeMainName(person, join(first, middle), clean(ProfileKey.LAST))
        if (sex != null && sex != initialSex) {
            val fact = person.eventsFacts.orEmpty().firstOrNull { it.tag == "SEX" }
            if (fact != null) person.eventsFacts.filter { it.tag == "SEX" }.forEach { it.value = sex }
            else person.addEventFact(EventFact().apply { tag = "SEX"; value = sex })
            FamilyUtil.updateSpouseRoles(person)
        }
        applyEvents(person, baseline, unavailable)
        // Parts are stored for a new person and when edited: an untouched record from before keeps inheriting Geni's
        if (!local && (isNew || changed(ProfileKey.FIRST) || changed(ProfileKey.MIDDLE))) GeniMapper.setGivenNameParts(person, GivenNameParts(first, middle))
        // An empty override is kept as an empty tag: it tells Geni to remove the display name
        if (!local && changed(ProfileKey.DISPLAY)) GeniMapper.setTag(person, GeniMapper.DISPLAY_NAME_TAG, this[ProfileKey.DISPLAY].trim())
        if (!local && changed(ProfileKey.TITLE)) GeniMapper.setTag(person, GeniMapper.NAME_TITLE_TAG, this[ProfileKey.TITLE].trim())
        applyLocales(person)
        if (changed(ProfileKey.BIRTH_SURNAME)) setBirthSurname(person, clean(ProfileKey.BIRTH_SURNAME))
        else if (!local && nameChanged) followGivenName(person, givenBefore)
        if (changed(ProfileKey.SUFFIX) || changed(ProfileKey.NICKNAMES)) {
            val main = LocaleNames.main(person) ?: Name().also { person.addName(it) }
            if (changed(ProfileKey.SUFFIX)) main.suffix = this[ProfileKey.SUFFIX].trim().ifEmpty { null }
            if (changed(ProfileKey.NICKNAMES)) main.nickname = this[ProfileKey.NICKNAMES].trim().ifEmpty { null }
        }
        applyPrivacy(person)
        if (changed(ProfileKey.OCCUPATION)) setOccupation(person, this[ProfileKey.OCCUPATION].trim())
        if (!local && changed(ProfileKey.ABOUT)) GeniMapper.setTag(person, GeniMapper.ABOUT_TAG, this[ProfileKey.ABOUT].trim().ifEmpty { null })
    }

    /** Marks the new person's link to its family adopted or foster; the person is new, so its only parent link is the one just made. */
    fun applyLineage(person: Person) {
        if (!lineageOffered) return
        person.parentFamilyRefs.forEach { it.relationshipType = lineage }
    }

    private fun clean(key: String) = this[key].replace("/", "").trim()

    private fun join(a: String, b: String) = listOf(a.trim(), b.trim()).filter { it.isNotEmpty() }.joinToString(" ")

    /** The main name written back as upstream's form did: in pieces, surname first, or "given /surname/ suffix". */
    private fun writeMainName(person: Person, given: String, surname: String) {
        val name = if (person.names.isNullOrEmpty()) {
            if (given.isEmpty() && surname.isEmpty()) return
            Name().also { person.names = mutableListOf(it) }
        } else GeniFacts.editedName(person)
        if (nameFromPieces) {
            name.given = given
            name.surname = surname
        } else {
            var value = if (surname.isNotEmpty()) "/$surname/" else ""
            if (surnameBefore) value += " $given"
            else {
                value = "$given $value"
                if (nameSuffix.isNotEmpty()) value += " $nameSuffix"
            }
            name.value = value.trim()
        }
    }

    /** [unavailable] is the state at save time: a version that became unreadable since the form opened must not be written over. */
    private fun applyEvents(person: Person, baseline: ProfileFields?, unavailable: Boolean) {
        for (tag in EVENT_TAGS) {
            val draft = events[tag] ?: continue
            val fact = first(person, tag)
            if (tag == DEATH) {
                // Only what the user changed: a death that Geni's sync added or removed while the form was open stays as sync left it
                val switched = dead != initialDead
                if (!dead) {
                    if (switched && fact != null) person.eventsFacts.remove(fact)
                    continue
                }
                if (fact == null) {
                    if (switched || draft.changed) person.addEventFact((draft.newFact() ?: EventFact().apply { this.tag = DEATH }).also { it.cleanUpFields() })
                } else if (draft.changed) {
                    draft.applyTo(fact, baseline?.event(tag), unavailable)
                    fact.cleanUpFields() // As upstream: "Y" only on a death fact with nothing else
                }
                continue
            }
            if (!draft.changed) continue
            if (fact == null) {
                draft.newFact()?.let { person.addEventFact(it) }
                continue
            }
            draft.applyTo(fact, baseline?.event(tag), unavailable)
            if (tag == "BIRT") fact.cleanUpFields() // As upstream
            else if (fact.date == null && fact.place == null && fact.value.isNullOrBlank() && !GeniMapper.hasLocalData(fact) && GeniMapper.getLocation(fact)?.isEmpty != false)
                person.eventsFacts.remove(fact)
        }
    }

    /**
     * Writes the languages: the fields of a language the user changed are set over the person's name, one that is gone or has no field
     * left is removed, and an untouched one is not written, so saving again changes nothing.
     */
    private fun applyLocales(person: Person) {
        val initial = initialLocales?.mapValues { it.value.name() } ?: return
        val current = locales.associate { it.code to it.name() }.filterValues { !it.isEmpty }
        val now = LocaleNames.read(person)
        for ((code, parts) in current) {
            val base = initial[code]
            if (parts == base) continue // Untouched: a language that sync removed meanwhile stays removed
            val merged = LocaleName.KEYS.fold(now[code] ?: LocaleName.EMPTY) { acc, key -> if (parts[key] != base?.get(key)) acc.with(key, parts[key]) else acc }
            if (merged != now[code]) LocaleNames.set(person, code, merged)
        }
        for (code in initial.keys - current.keys) LocaleNames.remove(person, code)
    }

    private fun applyPrivacy(person: Person) {
        if (local || !privacyUsable) return
        val value = dead && publicChoice
        if (publicTouched || value != (initialPublic ?: false)) GeniMapper.setBoolean(person, GeniMapper.PUBLIC_TAG, value)
    }

    private fun setBirthSurname(person: Person, surname: String) {
        val birth = LocaleNames.birth(person)
        val given = given(LocaleNames.main(person)?.value)
        when {
            surname.isNotEmpty() -> {
                val value = "$given /$surname/".trim()
                if (birth != null) birth.value = value else person.addName(Name().apply { this.value = value; type = "birth"; typeTag = NameTags.TYPE })
            }
            birth == null -> Unit
            hasLocalData(birth) -> birth.value = given // Kept for its notes, sources or media, without a surname
            else -> person.names = person.names.orEmpty().filter { it !== birth }.toMutableList()
        }
    }

    /** Geni has one given name for both names: a birth name that repeats the old one follows it; one of its own stays. */
    private fun followGivenName(person: Person, before: String) {
        val birth = LocaleNames.birth(person) ?: return
        val surname = surname(birth.value)?.takeIf { it.isNotEmpty() } ?: return
        if (birth.value == "$before /$surname/".trim()) birth.value = "${given(LocaleNames.main(person)?.value)} /$surname/".trim()
    }

    private fun setOccupation(person: Person, text: String) {
        val fact = first(person, "OCCU")
        when {
            text.isNotEmpty() -> if (fact != null) fact.value = text else person.addEventFact(EventFact().also { it.tag = "OCCU"; it.value = text })
            fact == null -> Unit
            // A local date or place of the occupation stays
            fact.date != null || fact.place != null || GeniMapper.hasLocalData(fact) -> fact.value = null
            else -> person.eventsFacts.remove(fact)
        }
    }

    companion object {
        const val DEATH = "DEAT"

        /** The life events of the form, in its order. */
        val EVENT_TAGS = listOf("BIRT", "BAPM", DEATH, "BURI")

        private val EMAIL = Regex("""[A-Za-z0-9._%+'-]+@[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)*\.[A-Za-z]{2,}""")

        /** What the form needs to know besides the person. */
        data class Start(
            val lookup: GeniLocations.Lookup,
            /** Surname proposed for a new relative (upstream's rules: the pivot's or the father's). */
            val surname: String? = null,
            val newRelative: Boolean = false,
            val lineageOffered: Boolean = false,
            val dead: Boolean = false,
            /** Not a Geni tree: see [ProfileDraft.local]. */
            val local: Boolean = false
        )

        /** Fills the form from [person] (new or existing). */
        fun of(person: Person, start: Start): ProfileDraft {
            val isNew = person.id == null
            val snapshot = start.lookup.snapshot
            val baseline = snapshot?.let { ProfileFields.ofSnapshot(it) }
            val fields = mutableMapOf<String, String>()
            var fromPieces = false
            var surnameBefore = false
            var suffix = ""
            if (!person.names.isNullOrEmpty()) {
                // Upstream's reading of the edited name: "given /surname/ suffix", "/surname/ given" or the given and surname pieces
                val name = GeniFacts.editedName(person)
                var given = ""
                var surname = ""
                val value = name.value?.trim()
                if (value != null) {
                    if (value.indexOf('/') < value.lastIndexOf('/')) {
                        if (value.indexOf('/') > 0) given = value.substring(0, value.indexOf('/')).trim()
                        surname = value.substring(value.indexOf('/') + 1, value.lastIndexOf('/')).trim()
                        suffix = value.substring(value.lastIndexOf('/') + 1).trim()
                        if (given.isEmpty() && suffix.isNotEmpty()) {
                            given = suffix
                            suffix = ""
                            surnameBefore = true
                        }
                    } else given = value
                } else {
                    name.given?.let { given = it; fromPieces = true }
                    name.surname?.let { surname = it; fromPieces = true }
                }
                // First and middle: the stored parts, or for a record from before them Geni's last version, or the first-space split
                val parts = GeniMapper.givenNamePartsFor(person, snapshot)
                fields[ProfileKey.FIRST] = parts?.first ?: given
                fields[ProfileKey.MIDDLE] = parts?.middle.orEmpty()
                fields[ProfileKey.LAST] = surname
            } else fields[ProfileKey.LAST] = start.surname.orEmpty()
            fields[ProfileKey.DISPLAY] = GeniMapper.getTag(person, GeniMapper.DISPLAY_NAME_TAG).orEmpty()
            fields[ProfileKey.TITLE] = GeniMapper.getTag(person, GeniMapper.NAME_TITLE_TAG).orEmpty()
            val main = LocaleNames.main(person)
            fields[ProfileKey.BIRTH_SURNAME] = surname(LocaleNames.birth(person)?.value).orEmpty()
            fields[ProfileKey.SUFFIX] = main?.suffix.orEmpty()
            fields[ProfileKey.NICKNAMES] = main?.nickname.orEmpty()
            fields[ProfileKey.OCCUPATION] = first(person, "OCCU")?.value.orEmpty()
            fields[ProfileKey.ABOUT] = GeniMapper.getTag(person, GeniMapper.ABOUT_TAG).orEmpty()
            fields[ProfileKey.EMAIL] = ""
            val trimmed = fields.mapValues { it.value.trim() }

            // An unknown sex is written as "U"; any other value counts as none
            val sex = person.eventsFacts.orEmpty().firstOrNull { it.tag == "SEX" }?.value?.trim()?.uppercase()?.takeIf { it in setOf("M", "F", "U") }
            val hadDeath = first(person, DEATH) != null
            val local = start.local
            val events = EVENT_TAGS.associateWith { EventDraft.of(it, first(person, it), baseline?.event(it), local) }

            val initialPublic = GeniMapper.getBoolean(person, GeniMapper.PUBLIC_TAG) ?: baseline?.isPublic
            val localesShown = !local && (!isNew || start.newRelative)
            val locales = if (localesShown) LocaleNames.read(person).map { (code, name) -> LocaleDraft.of(code, name) } else emptyList()
            val primary = snapshot?.let { json ->
                runCatching { LocaleNames.primaryKeys(com.google.gson.Gson().fromJson(json, app.familygem.geni.api.GeniProfile::class.java)) }.getOrNull()
            }.orEmpty()
            return ProfileDraft(
                isNew = isNew, newRelative = start.newRelative, lineageOffered = start.lineageOffered, localesShown = localesShown,
                unavailable = start.lookup.unavailable,
                // A linked person whose version has no privacy yet (stored before it was read) waits for the next load
                privacyUsable = !local && (initialPublic != null || (!start.lookup.unavailable && snapshot == null)),
                initialPublic = initialPublic, primaryLocales = primary.toList(),
                nameFromPieces = fromPieces, surnameBefore = surnameBefore, nameSuffix = suffix,
                initial = trimmed, fields = trimmed, initialSex = sex, sex = sex,
                initialDead = hadDeath, dead = hadDeath || start.dead, publicChoice = initialPublic == true,
                events = events, initialLocales = if (localesShown) locales.associateBy { it.code } else null, locales = locales,
                local = local
            )
        }

        private fun first(person: Person, tag: String): EventFact? = person.eventsFacts.orEmpty().firstOrNull { it.tag == tag }

        /** Data of a name besides its value: attachments and name pieces. */
        private fun hasLocalData(name: Name) = name.notes.orEmpty().isNotEmpty() || name.noteRefs.orEmpty().isNotEmpty() ||
                name.sourceCitations.orEmpty().isNotEmpty() || name.media.orEmpty().isNotEmpty() || name.mediaRefs.orEmpty().isNotEmpty() ||
                listOf(name.prefix, name.given, name.surnamePrefix, name.surname, name.suffix, name.nickname).any { !it.isNullOrBlank() }

        /** Surname of a GEDCOM name value like "Ivan /Petrov/". */
        internal fun surname(value: String?): String? {
            value ?: return null
            val start = value.indexOf('/')
            if (start < 0) return null
            val end = value.indexOf('/', start + 1).let { if (it < 0) value.length else it }
            return value.substring(start + 1, end).trim()
        }

        /** Given part of a GEDCOM name value: the text outside the surname slashes. */
        internal fun given(value: String?): String {
            value ?: return ""
            val start = value.indexOf('/')
            if (start < 0) return value.trim()
            val end = value.indexOf('/', start + 1)
            val after = if (end < 0) "" else value.substring(end + 1)
            return (value.substring(0, start) + " " + after).trim().replace(Regex("\\s+"), " ")
        }
    }
}
