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

    @Test
    fun aDeathThatSyncAddedDuringTheDraftStays() {
        val person = Person().apply { id = "I5"; addName(Name().apply { value = "Ivan /Test/" }) }
        val draft = ProfileDraft.of(person, noVersion).with(ProfileKey.OCCUPATION, "Miner")
        val death = fact("DEAT", date = "1990").apply { addNote(org.folg.gedcom.model.Note().apply { value = "Obituary" }) }
        person.addEventFact(death) // Geni's sync, while the form is open
        draft.applyTo(person, null)
        assertSame(death, person.eventsFacts.single { it.tag == "DEAT" })
        assertEquals("1990", death.date)
    }

    @Test
    fun aDeathThatSyncRemovedDuringTheDraftIsNotRecreated() {
        val person = anna()
        val draft = ProfileDraft.of(person, noVersion).with(ProfileKey.OCCUPATION, "Teacher")
        person.eventsFacts.removeAll { it.tag == "DEAT" } // Geni's sync, while the form is open
        draft.applyTo(person, null)
        assertTrue(person.eventsFacts.none { it.tag == "DEAT" })
    }

    @Test
    fun theUnreadableVersionAtSaveTimeKeepsTheLegacyPlace() {
        val person = Person().apply {
            id = "I6"
            addName(Name().apply { value = "Ivan /Test/" })
            addEventFact(fact("BAPM", date = "1939", place = "Tula"))
        }
        // Readable when the form opened, unreadable when it saves: only the place text may change
        val draft = ProfileDraft.of(person, noVersion).let { d ->
            d.withEvent(d.event("BAPM").let { it.copy(place = it.place + (LocationParts.PLACE_NAME to "Tula, Russia")) })
        }
        draft.applyTo(person, null, unavailable = true)
        val baptism = person.eventsFacts.single { it.tag == "BAPM" }
        assertEquals("Tula, Russia", baptism.place)
        assertNull(GeniMapper.getLocation(baptism))
    }

    private val noPlace = { _: String -> LocationParts.EMPTY to false }

    @Test
    fun aNewPersonNeedsAFirstName() {
        val draft = ProfileDraft.of(Person(), noVersion) // No ID: a person being added
        assertEquals(listOf(ProfileError.FirstName), draft.errors(noPlace))
        assertEquals(listOf(ProfileError.FirstName), draft.with(ProfileKey.FIRST, "  ").with(ProfileKey.LAST, "Petrov").errors(noPlace))
        assertEquals(emptyList<ProfileError>(), draft.with(ProfileKey.FIRST, "Ivan").errors(noPlace))
    }

    @Test
    fun anExistingPersonIsNotAskedForAFirstName() =
        assertEquals(emptyList<ProfileError>(), ProfileDraft.of(anna(), noVersion).with(ProfileKey.FIRST, "").errors(noPlace))

    @Test
    fun theErrorsOfASaveAreNotNeededToRestoreTheDraft() {
        val draft = ProfileDraft.of(anna(), noVersion).with(ProfileKey.FIRST, "Anne")
        val state = EditState(draft, errors = listOf(ProfileError.Email, ProfileError.Date("BIRT")))
        val json = Gson().toJson(state.copy(errors = emptyList())) // What the view model keeps
        assertEquals(draft, Gson().fromJson(json, EditState::class.java).draft)
    }

    @Test
    fun pendingEventEditsSurviveARefreshFromTheFact() {
        val fact = fact("BAPM", date = "1939", place = "Tula")
        val pending = EventDraft.of("BAPM", fact, null).let { it.copy(place = it.place + ("country" to "Russia"), note = "From the register") }
        fact.date = "1940" // Changed in the detail screen meanwhile
        val rebased = pending.rebasedOn(EventDraft.of("BAPM", fact, null))
        assertEquals("1940", rebased.date.gedcom())
        assertEquals("Russia", rebased.part("country"))
        assertEquals("From the register", rebased.note)
        assertEquals(listOf("country"), rebased.changedParts)
        assertFalse(rebased.dateChanged)
    }

    private val local = noVersion.copy(local = true)

    /** A person of an ordinary GEDCOM tree, with a dated, cited birth. */
    private fun localPerson() = Person().apply {
        id = "I7"
        addName(Name().apply { value = "Mary Ann /Smith/" })
        addEventFact(fact("SEX", value = "F"))
        addEventFact(fact("BIRT", date = "ABT 1850", place = "Leeds, Yorkshire, England").also {
            it.addSourceCitation(SourceCitation().apply { value = "Parish register" })
        })
    }

    @Test
    fun aLocalDraftOffersNothingOfGeni() {
        val draft = ProfileDraft.of(localPerson(), local)
        assertTrue(draft.local)
        assertFalse(draft.privacyUsable)
        assertFalse(draft.localesShown)
        assertEquals("Leeds, Yorkshire, England", draft.event("BIRT").part(LocationParts.PLACE_NAME))
        assertTrue(draft.event("BIRT").local)
    }

    @Test
    fun aLocalSaveWritesPlainGedcomAndKeepsTheRest() {
        val person = localPerson()
        val untouched = Gson().toJson(person)
        ProfileDraft.of(person, local).applyTo(person, null)
        assertEquals(untouched, Gson().toJson(person)) // Saving untouched changes nothing

        val draft = ProfileDraft.of(person, local)
        val birth = draft.event("BIRT")
        draft.with(ProfileKey.MIDDLE, "Jane").with(ProfileKey.OCCUPATION, "Weaver").copy(dead = true)
            .withEvent(birth.copy(place = birth.place + (LocationParts.PLACE_NAME to "Bradford, England")))
            .withPublic(true)
            .applyTo(person, null)
        assertEquals("Mary Jane /Smith/", person.names[0].value)
        val fact = person.eventsFacts.first { it.tag == "BIRT" }
        assertEquals("ABT 1850", fact.date) // The untouched date stays as written
        assertEquals("Bradford, England", fact.place)
        assertEquals("Parish register", fact.sourceCitations.single().value) // Attachments stay
        assertEquals("Weaver", person.eventsFacts.first { it.tag == "OCCU" }.value)
        assertTrue(person.eventsFacts.any { it.tag == "DEAT" })
        // No tag of Geni's anywhere: no name parts, privacy or structured place
        val json = Gson().toJson(person)
        assertFalse(json, json.contains("_GENI"))
    }

    @Test
    fun aNewLocalEventIsPlainText() {
        val person = localPerson()
        val draft = ProfileDraft.of(person, local)
        val baptism = draft.event("BAPM")
        draft.withEvent(baptism.copy(place = baptism.place + (LocationParts.PLACE_NAME to "St Peter, Leeds"))).applyTo(person, null)
        val fact = person.eventsFacts.first { it.tag == "BAPM" }
        assertEquals("St Peter, Leeds", fact.place)
        assertNull(GeniMapper.getLocation(fact))
    }

    @Test
    fun theBirthNameFollowsTheGivenNameUnlessItHasItsOwn() {
        fun withBirth(value: String) = anna().apply { addName(Name().apply { this.value = value; type = "birth" }) }
        val same = withBirth("Anna Petrovna /Ivanova/")
        val sent = params(same) { it.with(ProfileKey.FIRST, "Maria") }
        assertEquals("Maria Petrovna /Ivanova/", LocaleNames.birth(same)!!.value)
        assertTrue(sent.none { it.first == "maiden_name" })
        val own = withBirth("Anya /Ivanova/")
        params(own) { it.with(ProfileKey.FIRST, "Maria") }
        assertEquals("Anya /Ivanova/", LocaleNames.birth(own)!!.value)
    }

    @Test
    fun aNewBirthSurnameIsAnExportableBirthName() {
        val person = anna()
        params(person) { it.with(ProfileKey.BIRTH_SURNAME, "Ivanova") }
        val birth = LocaleNames.birth(person)!!
        assertEquals("Anna Petrovna /Ivanova/", birth.value)
        assertEquals("birth", birth.type)
        assertEquals("TYPE", birth.typeTag)
    }
}
