package app.familygem.geni.edit

import app.familygem.geni.GeniLocations
import app.familygem.geni.map.EventFields
import app.familygem.geni.map.GeniMapper
import app.familygem.geni.map.LocationParts
import app.familygem.util.cleanUpFields
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Note

/** What keeps an event editor open. */
enum class EventError { DATE_NOT_SUPPORTED, DATE_INCOMPLETE, LATITUDE, LONGITUDE, COORDINATES_NEED_PLACE, VERSION_NOT_LOADED }

/**
 * A synced event of a person or a family as the editors change it: date, every part of the structured place, the value of an
 * occupation, the cause of a death and a new local note. The values the form started from are kept next to the edits, so only
 * what the user changed is written, over the fact as it is at save time (a sync that arrived meanwhile keeps its other parts).
 */
data class EventDraft(
    val tag: String,
    /** The fact existed when the form was filled. */
    val exists: Boolean = false,
    val initialDate: DateDraft = DateDraft(),
    val date: DateDraft = DateDraft(),
    /** Every location part by its Geni key ([LocationParts.KEYS]), as text. */
    val initialPlace: Map<String, String> = emptyMap(),
    val place: Map<String, String> = emptyMap(),
    val initialValue: String = "",
    val value: String = "",
    val initialCause: String = "",
    val cause: String = "",
    /** Text of a note to add to the event, on this device only; existing notes are never read into it. */
    val note: String = "",
    /** Counts of what stays on this device, for the editor to show. */
    val notes: Int = 0,
    val sources: Int = 0,
    val media: Int = 0,
    /** The street lines and coordinates are shown (they hold data, or the user asked for them). */
    val showAddress: Boolean = false,
    /** An event of a tree that is not a Geni tree: the place is the GEDCOM place text alone, kept in [LocationParts.PLACE_NAME]. */
    val local: Boolean = false
) {
    fun part(key: String): String = place[key].orEmpty()

    val dateChanged: Boolean get() = date != initialDate
    val changedParts: List<String> get() = LocationParts.KEYS.filter { place[it].orEmpty().trim() != initialPlace[it].orEmpty().trim() }
    val valueChanged: Boolean get() = value.trim() != initialValue.trim()
    val causeChanged: Boolean get() = cause.trim() != initialCause.trim()
    val changed: Boolean get() = dateChanged || changedParts.isNotEmpty() || valueChanged || causeChanged || note.isNotBlank()

    /**
     * This draft's pending edits over [fresh], the draft of the fact as it is now: untouched fields take the fact's values (changed in
     * the detail screen, or by a sync), changed ones keep the user's, and the starting values become the fact's.
     */
    fun rebasedOn(fresh: EventDraft): EventDraft = fresh.copy(
        date = if (dateChanged) date else fresh.date,
        place = fresh.place + changedParts.associateWith { part(it) },
        value = if (valueChanged) value else fresh.value,
        cause = if (causeChanged) cause else fresh.cause,
        note = note,
        showAddress = showAddress || fresh.showAddress
    )

    /** The location the form shows, normalized. */
    val location: LocationParts get() = LocationParts.of(place)

    /**
     * The errors of the edited values. [current] is the location the fact has now; [legacyUnavailable] is true when the record is
     * linked to Geni, its last version cannot be read and the fact has no structured location yet (its parts are unknown).
     */
    fun errors(current: LocationParts, legacyUnavailable: Boolean): Set<EventError> {
        val errors = mutableSetOf<EventError>()
        // A date the user changed must be one Geni can store; an untouched legacy text is accepted
        // A date the user changed must be a well-formed one; on a Geni tree also one Geni can store (an untouched legacy text is accepted)
        if (dateChanged) {
            if (local) { if (!date.isWellFormed) errors += EventError.DATE_INCOMPLETE }
            else if (!date.isSupported) errors += EventError.DATE_NOT_SUPPORTED
        }
        val changed = changedParts
        part(LocationParts.LATITUDE).trim().let { if (LocationParts.LATITUDE in changed && it.isNotEmpty() && !LocationParts.isCoordinate(it, 90)) errors += EventError.LATITUDE }
        part(LocationParts.LONGITUDE).trim().let { if (LocationParts.LONGITUDE in changed && it.isNotEmpty() && !LocationParts.isCoordinate(it, 180)) errors += EventError.LONGITUDE }
        if (changed.isEmpty()) return errors
        // Geni's parts are not known yet: only the place text can change, which the next load reads as the new place name
        if (legacyUnavailable && changed.any { it != LocationParts.PLACE_NAME }) errors += EventError.VERSION_NOT_LOADED
        val updated = merged(current)
        // Geni keeps coordinates only with a place or an address
        if (updated.storable != updated && changed.any { (it == LocationParts.LATITUDE || it == LocationParts.LONGITUDE) && part(it).isNotBlank() })
            errors += EventError.COORDINATES_NEED_PLACE
        return errors
    }

    /** [current] with the parts the user changed set over it. */
    private fun merged(current: LocationParts): LocationParts =
        changedParts.fold(current) { acc, key -> acc.with(key, part(key).trim().ifEmpty { null }) }

    /** Writes the changed values to [fact] in place: notes, sources, media and other fields stay. */
    fun applyTo(fact: EventFact, baseline: EventFields?, unavailable: Boolean) {
        if (dateChanged) fact.date = date.gedcom().ifEmpty { null }
        if (changedParts.isNotEmpty()) {
            if ((local || unavailable) && GeniMapper.getLocation(fact) == null) fact.place = part(LocationParts.PLACE_NAME).trim().ifEmpty { null }
            else GeniMapper.setLocation(fact, merged(GeniLocations.effective(fact, baseline)).storable)
        }
        if (valueChanged) fact.value = value.trim().ifEmpty { null }
        if (causeChanged) {
            fact.cause = cause.trim().ifEmpty { null }
            fact.cleanUpFields() // As upstream: "Y" only on a death fact with nothing else
        }
        addNote(fact)
    }

    /** A new fact with the values of the form; null when the form holds nothing to store. */
    fun newFact(): EventFact? {
        val date = date.gedcom()
        val location = location.storable
        if (date.isEmpty() && location.isEmpty && value.isBlank() && cause.isBlank() && note.isBlank()) return null
        return EventFact().also {
            it.tag = tag
            it.date = date.ifEmpty { null }
            if (local) it.place = part(LocationParts.PLACE_NAME).trim().ifEmpty { null } // Plain GEDCOM: no structured location tag
            else if (!location.isEmpty) GeniMapper.setLocation(it, location)
            it.value = value.trim().ifEmpty { null }
            it.cause = cause.trim().ifEmpty { null }
            addNote(it)
        }
    }

    private fun addNote(fact: EventFact) {
        if (note.isNotBlank()) fact.addNote(Note().apply { value = note.trim() })
    }

    companion object {
        /**
         * The draft of [fact] (null: an event the person does not have yet), its location resolved against Geni's [baseline].
         * [local]: a tree that is not a Geni tree (see [EventDraft.local]).
         */
        fun of(tag: String, fact: EventFact?, baseline: EventFields?, local: Boolean = false): EventDraft {
            val location = GeniLocations.effective(fact, baseline)
            val place = LocationParts.KEYS.associateWith { location[it].orEmpty() }
            val date = DateDraft.parse(fact?.date, local)
            val value = if (fact?.value == "Y") "" else fact?.value?.trim().orEmpty()
            val cause = fact?.cause?.trim().orEmpty()
            return EventDraft(
                tag = tag, exists = fact != null, initialDate = date, date = date, initialPlace = place, place = place,
                initialValue = value, value = value, initialCause = cause, cause = cause,
                notes = fact?.let { it.notes.orEmpty().size + it.noteRefs.orEmpty().size } ?: 0,
                sources = fact?.sourceCitations.orEmpty().size,
                media = fact?.let { it.media.orEmpty().size + it.mediaRefs.orEmpty().size } ?: 0,
                showAddress = !local && ADDRESS_KEYS.any { place[it].orEmpty().isNotEmpty() },
                local = local
            )
        }

        /** The parts behind "Street address and map point". */
        val ADDRESS_KEYS = listOf("street_address1", "street_address2", "street_address3", LocationParts.LATITUDE, LocationParts.LONGITUDE)
    }
}
