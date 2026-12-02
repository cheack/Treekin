package app.familygem.geni.edit

import app.familygem.geni.GeniLocations
import app.familygem.geni.map.GeniMapper
import app.familygem.geni.map.GeniParams
import app.familygem.geni.map.LocaleName
import app.familygem.geni.map.LocaleNames
import app.familygem.geni.map.LocationParts
import app.familygem.geni.map.ProfileFields
import com.google.gson.Gson
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.Person
import org.folg.gedcom.model.SourceCitation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The draft of the Edit profile form against GEDCOM records, without views (the rules of the former View form). */
class ProfileDraftTest {

    private val noVersion = ProfileDraft.Companion.Start(GeniLocations.Lookup(false, null))

    private fun fact(tag: String, date: String? = null, place: String? = null, value: String? = null) = EventFact().also {
        it.tag = tag
        it.date = date
        it.place = place
        it.value = value
    }

    private fun anna() = Person().apply {
        id = "I1"
        addName(Name().apply { value = "Anna Petrovna /Orlova/" })
        addEventFact(fact("SEX", value = "F"))
        addEventFact(fact("BIRT", date = "BET 1937 AND 1938").also {
            GeniMapper.setLocation(it, LocationParts.of(mapOf("city" to "Kazan", "state" to "Tatarstan", "country" to "Russia")))
            it.addSourceCitation(SourceCitation().apply { value = "Letter" })
        })
        addEventFact(fact("DEAT", date = "BEF MAR 1990", place = "Tula").apply { cause = "Old age" })
        LocaleNames.set(this, "ru", LocaleName.of(mapOf(LocaleName.FIRST to "Анна", LocaleName.LAST to "Орлова")))
    }

    private fun params(person: Person, change: (ProfileDraft) -> ProfileDraft): List<Pair<String, String>> {
        val before = ProfileFields.of(person)
        change(ProfileDraft.of(person, noVersion)).applyTo(person, null)
        return GeniParams.profile(before, ProfileFields.of(person))
    }

    @Test
    fun anUntouchedDraftWritesNothing() {
        val person = anna()
        val json = Gson().toJson(person)
        assertEquals(emptyList<Pair<String, String>>(), params(person) { it })
        assertEquals(json, Gson().toJson(person))
    }

    @Test
    fun mainNameRussianNameAndBirthChangeOnlyWhatWasEdited() {
        val person = anna()
        val birth = person.eventsFacts.single { it.tag == "BIRT" }
        val params = params(person) { draft ->
            val event = draft.event("BIRT")
            draft.with(ProfileKey.FIRST, "Anne")
                .copy(locales = draft.locales.map { it.with(LocaleName.FIRST, "Аня") })
                .withEvent(event.copy(date = event.date.copy(start = event.date.start.copy(year = "1936"))))
        }.toMap()
        assertEquals("Anne", params["first_name"])
        assertEquals("1936", params["birth[date][year]"])
        assertTrue(params.keys.none { it.startsWith("birth[location]") })
        assertEquals("Anne Petrovna /Orlova/", person.names.first().value)
        assertEquals("Аня", LocaleNames.read(person).getValue("ru")[LocaleName.FIRST])
        assertSame(birth, person.eventsFacts.single { it.tag == "BIRT" })
        assertEquals("Letter", birth.sourceCitations.single().value)
        assertEquals(LocationParts.of(mapOf("city" to "Kazan", "state" to "Tatarstan", "country" to "Russia")), GeniMapper.getLocation(birth))
        // Saving the same values again writes nothing
        assertEquals(emptyList<Pair<String, String>>(), params(person) { it })
    }

    @Test
    fun editingOnePlacePartKeepsItsSiblingsAndASyncThatArrivedMeanwhile() {
        val person = anna()
        val draft = ProfileDraft.of(person, noVersion)
        // Geni's sync sets a county while the form is open
        val birth = person.eventsFacts.single { it.tag == "BIRT" }
        GeniMapper.setLocation(birth, GeniMapper.getLocation(birth)!!.with("county", "Kazansky"))
        val event = draft.event("BIRT")
        draft.withEvent(event.copy(place = event.place + ("city" to ""))).applyTo(person, null)
        assertEquals(LocationParts.of(mapOf("county" to "Kazansky", "state" to "Tatarstan", "country" to "Russia")), GeniMapper.getLocation(birth))
    }

    @Test
    fun anUntouchedLegacyDateStaysAsWritten() {
        val person = anna().apply { eventsFacts.single { it.tag == "BIRT" }.date = "bet 1937 and 1938" }
        params(person) { it.with(ProfileKey.OCCUPATION, "Teacher") }
        assertEquals("bet 1937 and 1938", person.eventsFacts.single { it.tag == "BIRT" }.date)
    }

    @Test
    fun aNewUnsupportedDateIsAnErrorOfItsRow() {
        val person = anna()
        val draft = ProfileDraft.of(person, noVersion).let { d ->
            d.withEvent(d.event("BIRT").copy(date = DateDraft(DateMode.BETWEEN, DatePoint(year = "1937"))))
        }
        assertEquals(listOf(ProfileError.Date("BIRT")), draft.errors { LocationParts.EMPTY to false })
    }

    @Test
    fun invalidCoordinateAndCoordinatesWithoutPlaceAreRefused() {
        val event = EventDraft.of("BAPM", null, null)
        val wrong = event.copy(place = event.place + (LocationParts.LATITUDE to "100"))
        assertEquals(setOf(EventError.LATITUDE, EventError.COORDINATES_NEED_PLACE), wrong.errors(LocationParts.EMPTY, false))
        val withPlace = wrong.copy(place = wrong.place + (LocationParts.LATITUDE to "54.2") + ("city" to "Tula"))
        assertEquals(emptySet<EventError>(), withPlace.errors(LocationParts.EMPTY, false))
    }

    @Test
    fun unknownPartsOfAnUnloadedVersionCannotBeEdited() {
        val event = EventDraft.of("BAPM", fact("BAPM", place = "Tula"), null)
        val city = event.copy(place = event.place + ("city" to "Tula"))
        assertEquals(setOf(EventError.VERSION_NOT_LOADED), city.errors(LocationParts.ofPlace("Tula"), true))
        val name = event.copy(place = event.place + (LocationParts.PLACE_NAME to "Tula, Russia"))
        assertEquals(emptySet<EventError>(), name.errors(LocationParts.ofPlace("Tula"), true))
        val fact = fact("BAPM", place = "Tula")
        name.applyTo(fact, null, unavailable = true)
        assertEquals("Tula, Russia", fact.place)
        assertNull(GeniMapper.getLocation(fact))
    }

    @Test
    fun theNoteIsANewNoteAndExistingNotesAreNeverRead() {
        val fact = fact("BAPM", date = "1939").apply { addNote(org.folg.gedcom.model.Note().apply { value = "Old" }) }
        val draft = EventDraft.of("BAPM", fact, null)
        assertEquals("", draft.note)
        assertEquals(1, draft.notes)
        draft.copy(note = "Born at home").applyTo(fact, null, false)
        assertEquals(listOf("Old", "Born at home"), fact.notes.map { it.value })
    }

    @Test
    fun deceasedOffRemovesDeathAndPrivacyChoiceComesBack() {
        val person = anna()
        val draft = ProfileDraft.of(person, noVersion).withPublic(true)
        assertTrue(draft.publicShown)
        val living = draft.copy(dead = false)
        assertFalse(living.publicShown)
        assertFalse(living.publicEnabled)
        assertTrue(living.copy(dead = true).publicShown) // The choice comes back with Deceased
        living.applyTo(person, null)
        assertTrue(person.eventsFacts.none { it.tag == "DEAT" })
        assertEquals(false, GeniMapper.getBoolean(person, GeniMapper.PUBLIC_TAG)) // Touched: explicit private while living
    }

    @Test
    fun aDeathChosenForALivingPersonIsOnlyInTheForm() {
        val person = Person().apply {
            id = "I2"
            addName(Name().apply { value = "Ivan /Test/" })
        }
        val draft = ProfileDraft.of(person, noVersion.copy(dead = true))
        assertTrue(draft.dead)
        assertTrue(person.eventsFacts.none { it.tag == "DEAT" }) // Nothing until Save
        draft.applyTo(person, null)
        assertEquals("Y", person.eventsFacts.single { it.tag == "DEAT" }.value)
    }

    @Test
    fun theDraftSurvivesJson() {
        val draft = ProfileDraft.of(anna(), noVersion).let { it.withEvent(it.event("BIRT").copy(note = "x")) }
        val state = EditState(draft, event = draft.event("DEAT"))
        assertEquals(state, Gson().fromJson(Gson().toJson(state), EditState::class.java))
    }

    @Test
    fun aLanguageEmptiedFieldByFieldIsRemoved() {
        val person = anna()
        val draft = ProfileDraft.of(person, noVersion)
        draft.copy(locales = draft.locales.map { LocaleDraft(it.code) }).applyTo(person, null)
        assertTrue(LocaleNames.read(person).isEmpty())
    }

    @Test
    fun surnameFirstAndPiecesComeBackTheSameWay() {
        val first = Person().apply { id = "I3"; addName(Name().apply { value = "/Simpson/ Homer" }) }
        ProfileDraft.of(first, noVersion).let { it.with(ProfileKey.LAST, "Simpsons") }.applyTo(first, null)
        assertEquals("/Simpsons/ Homer", first.names.single().value)
        val pieces = Person().apply { id = "I4"; addName(Name().apply { given = "Marge"; surname = "Bouvier" }) }
        ProfileDraft.of(pieces, noVersion).let { it.with(ProfileKey.LAST, "Simpson") }.applyTo(pieces, null)
        assertEquals("Marge", pieces.names.single().given)
        assertEquals("Simpson", pieces.names.single().surname)
        assertNull(pieces.names.single().value)
    }
}
