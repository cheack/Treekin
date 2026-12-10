package app.familygem.geni

import android.view.View
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.Global
import app.familygem.Memory
import app.familygem.PersonEditorActivity
import app.familygem.R
import app.familygem.constant.Extra
import app.familygem.geni.map.GeniMapper
import app.familygem.geni.map.GeniParams
import app.familygem.geni.map.LocationParts
import app.familygem.geni.map.ProfileFields
import app.familygem.geni.sync.GeniLink
import app.familygem.geni.sync.GeniTreeInfo
import app.familygem.profile.ProfileActivity
import kotlinx.coroutines.runBlocking
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.Person
import org.folg.gedcom.model.SourceCitation
import org.hamcrest.Matcher
import org.hamcrest.Matchers.allOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Edit profile form of a Geni tree offers what Geni's profile sync writes, writes only what the user changed, and leaves local records
 * alone. Driven through the semantics of the production Compose screens ([EditProfileRobot]). Works on an in-memory tree in place of the
 * open tree, with auto save off: the tree file on the device is never written.
 * Run without uninstalling the app: `gradle :app:installDebug :app:installDebugAndroidTest`, then
 * `adb shell am instrument -w -e class app.familygem.geni.GeniProfileEditorTest
 *  net.cheack.treekin.test/androidx.test.runner.AndroidJUnitRunner`
 */
@RunWith(AndroidJUnit4::class)
class GeniProfileEditorTest {

    @get:Rule
    val compose = createEmptyComposeRule()
    private val form = EditProfileRobot(compose)

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private var treeId = 0
    private var wasGeni = false
    private var autoSave = true
    private var expert = false
    private var ready = false

    @Before
    fun setUp() {
        GeniGlue.install()
        treeId = Global.settings.openTree
        assumeTrue("needs an open tree", Global.settings.currentTree != null)
        wasGeni = GeniTrees.isGeni(treeId)
        autoSave = Global.settings.autoSave
        expert = Global.settings.expert
        ready = true
        Global.settings.autoSave = false
        Global.settings.expert = false
    }

    /** Finishes the activities a test opened from another one (an EventActivity, a PersonEditorActivity). */
    private fun finishActivities() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val monitor = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
            androidx.test.runner.lifecycle.Stage.values().forEach { stage -> monitor.getActivitiesInStage(stage).forEach { it.finish() } }
        }
        instrumentation.waitForIdleSync()
    }

    @After
    fun tearDown() {
        if (!ready) return
        finishActivities()
        if (linked) runBlocking { Geni.store(context).deleteTree(treeId) }
        Global.settings.autoSave = autoSave
        Global.settings.expert = expert
        Global.settings.save()
        if (wasGeni) GeniTrees.add(treeId) else GeniTrees.remove(treeId)
        Global.gc = null // The real tree is read again from its file
        Memory.clear()
    }

    private fun fact(tag: String, date: String? = null, place: String? = null, value: String? = null) = EventFact().also {
        it.tag = tag
        it.date = date
        it.place = place
        it.value = value
    }

    /** A person with a legacy christening and residence, alone in a fresh tree that replaces the open one. */
    private fun legacyPerson(): Person {
        val person = Person().apply {
            id = "I1"
            addName(Name().apply { value = "Ivan /Test/" })
            addEventFact(fact("SEX", value = "M"))
            addEventFact(fact("CHR", date = "1903"))
            addEventFact(fact("RESI", place = "Moscow"))
        }
        return useTree(person)
    }

    private fun useTree(person: Person): Person {
        val gedcom = Gedcom()
        gedcom.header = app.familygem.util.TreeUtil.createHeader("test.json")
        gedcom.addPerson(person)
        gedcom.createIndexes()
        Global.gc = gedcom
        Global.shouldSave = false
        Global.edited = false
        return person
    }

    /** A dead person of a Geni tree with every field the form binds; the burial has a source citation. */
    private fun geniPerson(): Person = useTree(Person().apply {
        id = "I1"
        addName(Name().apply { value = "Ivan /Test/"; suffix = "Jr."; nickname = "Vanya" })
        addName(Name().apply { value = "Ivan /Maiden/"; type = "birth" })
        addEventFact(fact("SEX", value = "M"))
        addEventFact(fact("BIRT", date = "BET 1840 AND 1845", place = "Kiev"))
        addEventFact(fact("BAPM", date = "1846", place = "Kiev"))
        addEventFact(fact("DEAT", date = "1900").apply { cause = "Fever" })
        addEventFact(fact("BURI", date = "1901", place = "Kazan").apply { addSourceCitation(SourceCitation().apply { ref = "S1" }) })
        addEventFact(fact("OCCU", value = "Miner"))
        GeniMapper.setTag(this, GeniMapper.ABOUT_TAG, "Line one\nLine two")
    })

    private var linked = false

    /** Links the person to Geni with an unreadable last version (as after a failed load): its unknown place parts must stay. */
    private fun linkWithoutVersion(person: Person) {
        val store = Geni.store(context)
        assumeTrue("the open tree already has Geni data", runBlocking { store.tree(treeId) == null && store.links(treeId).isEmpty() })
        linked = true
        runBlocking {
            store.saveTree(GeniTreeInfo(treeId, "profile-1"))
            store.saveLinks(listOf(GeniLink(treeId, "profile-1", person.id, true, null, null, System.currentTimeMillis())))
        }
    }

    private fun openEditor(person: Person, dead: Boolean = false): ActivityScenario<PersonEditorActivity> = ActivityScenario.launch(
        android.content.Intent(context, PersonEditorActivity::class.java).putExtra(Extra.PERSON_ID, person.id)
            .apply { if (dead) putExtra(app.familygem.geni.edit.EditProfileHost.EXTRA_DEAD, true) }
    )

    /** Saves the form and returns the Geni parameters that the change makes. */
    private fun saveAndParams(person: Person, before: ProfileFields): List<Pair<String, String>> {
        form.action()
        return GeniParams.profile(before, ProfileFields.of(person))
    }

    /** Opens a life event of the form, runs [edit] in its editor, then Done. */
    private fun event(tag: String, edit: () -> Unit) {
        form.tap("row:$tag")
        form.waitFor("event:note")
        edit()
        form.action()
        form.waitFor("row:$tag")
    }

    private fun openProfile(person: Person): ActivityScenario<ProfileActivity> {
        Memory.setLeader(person)
        // A launch that names a page shows the pages without the Profile card
        return ActivityScenario.launch(android.content.Intent(context, ProfileActivity::class.java).putExtra(Extra.PAGE, 1))
    }

    private fun popupItem(text: String) = onView(withText(text)).inRoot(isPlatformPopup())

    private fun openEventMenu() {
        onView(withId(R.id.fab)).perform(click())
        popupItem(context.getString(R.string.event)).perform(click())
    }

    /** A popup item that is there, also while the popup is still animating in (its on-screen rectangle may be empty). */
    private val shown = androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility(androidx.test.espresso.matcher.ViewMatchers.Visibility.VISIBLE)

    private fun displayed(matcher: Matcher<View>) = onView(allOf(matcher, isDisplayed()))

    private fun string(id: Int) = context.getString(id)

    private val none = emptyList<Pair<String, String>>()

    // Edit from the Person screen: the Compose form on a local tree and on a Geni tree

    /** The profile of [person] with its card (a launch that names no page). */
    private fun openProfileCard(person: Person): ActivityScenario<ProfileActivity> {
        Memory.setLeader(person)
        return ActivityScenario.launch(android.content.Intent(context, ProfileActivity::class.java))
    }

    private fun tapProfileEdit() {
        val label = context.getString(app.familygem.geni.R.string.geni_profile_edit)
        compose.waitUntil(10000) { compose.onAllNodesWithText(label, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText(label, useUnmergedTree = true)[0].performClick()
        compose.waitForIdle()
    }

    @Test
    fun profileEditButtonOpensTheFormOnLocalAndGeniTrees() {
        for (geni in listOf(false, true)) {
            if (geni) GeniTrees.add(treeId) else GeniTrees.remove(treeId)
            val person = legacyPerson()
            openProfileCard(person).use {
                tapProfileEdit()
                form.waitFor("field:first")
                form.assertText("field:first", "Ivan")
                form.back()
            }
            finishActivities()
        }
    }

    @Test
    fun modifyMenuOpensTheFormOnALocalProfile() {
        GeniTrees.remove(treeId)
        val person = legacyPerson()
        openProfile(person).use { // The pages, with the toolbar and its Modify item
            androidx.test.espresso.Espresso.openActionBarOverflowOrOptionsMenu(context)
            popupItem(context.getString(R.string.modify)).perform(click())
            form.waitFor("field:first")
            form.assertText("field:first", "Ivan")
            form.back()
        }
    }

    /** A person of an in-memory tree with a birth that has a date, a place and a source citation, a death and a residence. */
    private fun localPerson(birth: String? = "1950"): Person = useTree(Person().apply {
        id = "I1"
        addName(Name().apply { value = "Ivan /Test/" })
        addEventFact(fact("SEX", value = "M"))
        addEventFact(fact("BIRT", date = birth, place = "Kiev").apply { addSourceCitation(SourceCitation().apply { ref = "S1" }) })
        addEventFact(fact("DEAT", date = "2001"))
        addEventFact(fact("RESI", place = "Moscow"))
    })

    /** Opens the birth of a local person born on [birth], runs [edit] in its editor, saves, and returns the birth date as stored. */
    private fun localBirth(birth: String?, edit: () -> Unit): String? {
        GeniTrees.remove(treeId)
        val person = localPerson(birth)
        openEditorAnyTree(person).use {
            form.waitFor("field:first")
            event("BIRT", edit)
            form.action()
        }
        return person.eventsFacts.single { it.tag == "BIRT" }.date
    }

    private fun openEditorAnyTree(person: Person): ActivityScenario<PersonEditorActivity> = ActivityScenario.launch(
        android.content.Intent(context, PersonEditorActivity::class.java).putExtra(Extra.PERSON_ID, person.id)
            .putExtra(app.familygem.geni.edit.EditProfileHost.EXTRA_ANY_TREE, true)
    )

    @Test
    fun localDatesKeepTheirFormsWhenUntouched() {
        listOf("EST 1900", "CAL 3 MAY 1900", "FROM 1870", "TO 1900", "(spring 1871)", "INT 1900 (about then)", "from 1850 to 1855")
            .forEach { assertEquals(it, localBirth(it) {}) }
    }

    @Test
    fun localDateCanBeEstimatedOpenEndedOrAPhrase() {
        assertEquals("EST 1900", localBirth("1950") { form.tap("date:start:est"); form.year("start", "1900") })
        assertEquals("CAL 1900", localBirth("EST 1900") { form.tap("date:start:cal") })
        assertEquals("FROM 1870", localBirth("1950") { form.tap("date:mode:FROM"); form.year("start", "1870") })
        assertEquals("TO 1900", localBirth("1950") { form.tap("date:mode:TO"); form.year("start", "1900") })
        assertEquals("(spring 1871)", localBirth("1950") { form.tap("date:mode:PHRASE"); form.type("date:phrase", "spring 1871") })
        assertEquals("(summer 1872)", localBirth("(spring 1871)") { form.type("date:phrase", "summer 1872") })
        assertEquals("INT 1900 (later)", localBirth("INT 1900 (about then)") { form.type("date:phrase", "later") })
        assertEquals("INT 1900 (x)", localBirth("1950") { form.tap("date:mode:INTERPRETED"); form.year("start", "1900"); form.type("date:phrase", "x") })
        // Tapping the selected mode again keeps what was typed
        assertEquals("(a)", localBirth("1950") { form.tap("date:mode:PHRASE"); form.type("date:phrase", "a"); form.tap("date:mode:PHRASE") })
    }

    @Test
    fun localDateNeedsAYearAndACompleteRange() {
        GeniTrees.remove(treeId)
        val person = localPerson()
        openEditorAnyTree(person).use {
            form.waitFor("field:first")
            form.tap("row:BIRT")
            form.waitFor("event:note")
            form.year("start", "")
            form.type("date:start:day", "12") // "12" alone would be read as the year 12
            form.action()
            form.waitFor("event:dateError") // Done refuses, the editor stays
            form.year("start", "1960")
            form.type("date:start:day", "")
            form.tap("date:mode:BETWEEN") // Half a range
            form.action()
            form.waitFor("event:dateError")
            form.year("end", "1961")
            form.action()
            form.waitFor("row:BIRT")
            form.action()
        }
        assertEquals("BET 1960 AND 1961", person.eventsFacts.single { it.tag == "BIRT" }.date)
    }

    // Facts menu and routes

    @Test
    fun factsMenuUsesGeniTagsAndKeepsLegacyRecords() {
        GeniTrees.add(treeId)
        val person = legacyPerson()
        openProfile(person).use {
            openEventMenu()
            listOf(R.string.birth, app.familygem.geni.R.string.geni_baptism, R.string.occupation, R.string.death, R.string.burial)
                .forEach { popupItem(context.getString(it)).check(matches(shown)) }
            listOf(R.string.christening, R.string.residence, R.string.other)
                .forEach { popupItem(context.getString(it)).check(doesNotExist()) }
            popupItem(context.getString(app.familygem.geni.R.string.geni_baptism)).perform(click())
            form.year("start", "1904")
            form.action()
        }
        val facts = person.eventsFacts
        assertEquals("1904", facts.single { it.tag == "BAPM" }.date)
        assertEquals("1903", facts.single { it.tag == "CHR" }.date)
        assertEquals("Moscow", facts.single { it.tag == "RESI" }.place)
    }

    @Test
    fun ordinaryTreeKeepsUpstreamEventMenu() {
        GeniTrees.remove(treeId)
        openProfile(legacyPerson()).use {
            openEventMenu()
            listOf(R.string.birth, R.string.christening, R.string.residence, R.string.other)
                .forEach { popupItem(context.getString(it)).check(matches(shown)) }
        }
    }

    @Test
    fun formShowsMappedFieldsOnlyOnGeniTrees() {
        GeniTrees.add(treeId)
        val person = geniPerson()
        openEditor(person).use {
            mapOf(
                "field:birthSurname" to "Maiden", "field:suffix" to "Jr.", "field:nicknames" to "Vanya", "field:cause" to "Fever",
                "field:occupation" to "Miner", "field:about" to "Line one\nLine two"
            ).forEach { (tag, text) -> form.assertText(tag, text) }
            assertTrue(form.texts("row:BAPM").joinToString().contains("1846 · Kiev"))
            assertTrue(form.texts("row:BURI").joinToString().contains("1901 · Kazan"))
            form.assertEnabled("sex:U", true) // Unknown is writable: Geni clears the sex
            form.assertEnabled("field:public", true) // A deceased person can be made public
            form.assertOn("field:public", false)
        }
        GeniTrees.remove(treeId)
        openEditor(person).use {
            onView(withId(R.id.editor_name)).check(matches(isDisplayed())) // Upstream's form
            assertFalse(form.exists("field:first"))
        }
    }

    // Privacy

    @Test
    fun deceasedPersonCanBeMadePublicAndSecondSaveQueuesNothing() {
        GeniTrees.add(treeId)
        val person = geniPerson()
        val before = ProfileFields.of(person)
        val params = openEditor(person).use {
            form.tap("field:public")
            assertEquals(listOf(string(app.familygem.geni.R.string.geni_privacy_public)), form.texts("field:publicNote"))
            saveAndParams(person, before)
        }
        assertEquals(true, GeniMapper.getBoolean(person, GeniMapper.PUBLIC_TAG))
        assertEquals(listOf("public" to "true"), params)
        // Reload and save again without a change: the stored value shows and nothing is queued
        val saved = ProfileFields.of(person)
        val again = openEditor(person).use {
            form.assertOn("field:public", true)
            saveAndParams(person, saved)
        }
        assertEquals(none, again)
    }

    @Test
    fun untouchedPrivacyWritesNothing() {
        GeniTrees.add(treeId)
        val person = geniPerson()
        val before = ProfileFields.of(person)
        val params = openEditor(person).use { saveAndParams(person, before) }
        assertNull(GeniMapper.getBoolean(person, GeniMapper.PUBLIC_TAG))
        assertTrue(params.none { it.first == "public" })
    }

    @Test
    fun explicitPrivateChoiceIsKept() {
        GeniTrees.add(treeId)
        val person = geniPerson()
        val before = ProfileFields.of(person)
        val params = openEditor(person).use {
            // On and off again: a deliberate Private, sent as public=false for a profile without a stored value
            form.tap("field:public")
            form.tap("field:public")
            saveAndParams(person, before)
        }
        assertEquals(false, GeniMapper.getBoolean(person, GeniMapper.PUBLIC_TAG))
        assertEquals(listOf("public" to "false"), params)
    }

    @Test
    fun touchedPrivacySurvivesARotation() {
        GeniTrees.add(treeId)
        val person = geniPerson()
        val before = ProfileFields.of(person)
        val params = openEditor(person).use { scenario ->
            form.tap("field:public")
            form.tap("field:public")
            scenario.recreate()
            form.assertOn("field:public", false)
            saveAndParams(person, before)
        }
        assertEquals(listOf("public" to "false"), params) // Still an explicit choice after the rotation
    }

    @Test
    fun livingPersonIsPrivateAndTheSwitchIsOff() {
        GeniTrees.add(treeId)
        val person = legacyPerson()
        openEditor(person).use {
            form.assertEnabled("field:public", false)
            form.assertOn("field:public", false)
            assertEquals(listOf(string(app.familygem.geni.R.string.geni_privacy_living)), form.texts("field:publicNote"))
            // Marking the person dead lets the switch work
            form.tap("field:dead")
            form.assertEnabled("field:public", true)
        }
    }

    @Test
    fun publicChoiceSurvivesDeadSwitchedOffAndOn() {
        GeniTrees.add(treeId)
        val person = geniPerson().apply {
            eventsFacts.removeAll { it.tag == "DEAT" }
            addEventFact(fact("DEAT", value = "Y"))
        }
        GeniMapper.setBoolean(person, GeniMapper.PUBLIC_TAG, true)
        val before = ProfileFields.of(person)
        val params = openEditor(person).use {
            form.tap("field:dead")
            form.assertOn("field:public", false)
            form.tap("field:dead")
            form.assertOn("field:public", true)
            saveAndParams(person, before)
        }
        assertEquals(true, GeniMapper.getBoolean(person, GeniMapper.PUBLIC_TAG))
        assertEquals(none, params)
    }

    // Sex

    @Test
    fun unknownSexIsSavedAsUAndClearsGeniSex() {
        GeniTrees.add(treeId)
        val person = geniPerson()
        val before = ProfileFields.of(person)
        val params = openEditor(person).use {
            form.tap("sex:U")
            saveAndParams(person, before)
        }
        assertEquals("U", person.eventsFacts.single { it.tag == "SEX" }.value)
        assertEquals("U", ProfileFields.of(person).sex)
        // Against a snapshot that has a sex, Unknown clears it; against none it writes nothing
        assertEquals(listOf("gender" to "unknown"), params)
        assertEquals(none, GeniParams.profile(ProfileFields.of(person), ProfileFields.of(person)))
    }

    @Test
    fun legacyUnknownSexOfAPlaceholderDoesNotWriteOnAnUnrelatedSave() {
        GeniTrees.add(treeId)
        val person = geniPerson().apply { eventsFacts.single { it.tag == "SEX" }.value = "U" }
        val before = ProfileFields.of(person)
        val params = openEditor(person).use {
            form.type("field:occupation", "Driver")
            saveAndParams(person, before)
        }
        assertEquals(listOf("occupation" to "Driver"), params)
    }

    // Life events

    @Test
    fun editKeepsBurialCitationAndUnchangedDateRange() {
        GeniTrees.add(treeId)
        val person = geniPerson()
        val burial = person.eventsFacts.single { it.tag == "BURI" }
        val before = ProfileFields.of(person)
        val params = openEditor(person).use {
            event("BURI") { form.year("start", "1902") }
            saveAndParams(person, before)
        }
        assertSame(burial, person.eventsFacts.single { it.tag == "BURI" })
        assertEquals("1902", burial.date)
        assertEquals("S1", burial.sourceCitations.single().ref)
        assertEquals("BET 1840 AND 1845", person.eventsFacts.single { it.tag == "BIRT" }.date)
        assertEquals("1902", params.toMap()["burial[date][year]"])
        assertTrue(params.none { it.first.startsWith("birth") })
    }

    @Test
    fun clearingMappedFieldsQueuesClears() {
        GeniTrees.add(treeId)
        val person = geniPerson()
        val before = ProfileFields.of(person)
        val params = openEditor(person).use {
            listOf("field:occupation", "field:cause", "field:about").forEach { form.type(it, "") }
            event("BURI") {
                form.year("start", "")
                form.type("place:place_name", "")
            }
            saveAndParams(person, before)
        }.toMap()
        listOf("occupation", "cause_of_death", "about_me", "burial[date][year]", "burial[location][place_name]")
            .forEach { assertEquals(it, "", params[it]) }
        assertTrue(params.keys.none { it.startsWith("birth") || it.startsWith("baptism") || it.startsWith("death[") || it.endsWith("_name") || it == "gender" || it == "nicknames" || it == "suffix" })
        assertEquals("S1", person.eventsFacts.single { it.tag == "BURI" }.sourceCitations.single().ref) // Emptied, not removed
        assertNull(GeniMapper.getTag(person, GeniMapper.ABOUT_TAG))
    }

    @Test
    fun supportedRangeSavesFromTheForm() {
        GeniTrees.add(treeId)
        val person = geniPerson()
        val before = ProfileFields.of(person)
        val params = openEditor(person).use {
            event("BAPM") {
                form.tapText(string(R.string.between))
                form.tap("date:start:circa")
                form.year("end", "1847")
            }
            event("BURI") {
                form.tapText(string(R.string.before))
                form.year("start", "1902")
            }
            saveAndParams(person, before)
        }.toMap()
        assertEquals("BET ABT 1846 AND 1847", person.eventsFacts.single { it.tag == "BAPM" }.date)
        assertEquals("between", params["baptism[date][range]"])
        assertEquals("true", params["baptism[date][circa]"])
        assertEquals("1847", params["baptism[date][end_year]"])
        assertEquals("before", params["burial[date][range]"])
        assertEquals("S1", person.eventsFacts.single { it.tag == "BURI" }.sourceCitations.single().ref)
        // A second save of the same form makes no new write
        assertEquals(none, GeniParams.profile(ProfileFields.of(person), ProfileFields.of(person)))
    }

    @Test
    fun eventScreenRefusesOnlyNewDatesGeniCannotStore() {
        GeniTrees.add(treeId)
        val person = geniPerson()
        val birth = person.eventsFacts.single { it.tag == "BIRT" }
        val family = org.folg.gedcom.model.Family().apply { id = "F1" }
        val marriage = fact("MARR", date = "FROM 1870")
        family.addEventFact(marriage)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            Memory.setLeader(person)
            val reject = { f: EventFact, text: String -> GeniFacts.rejectDate(context, f, text) }
            assertFalse(reject(birth, "BET 1850 AND 1855"))
            assertFalse(reject(birth, ""))
            assertFalse(reject(birth, "BET 1840 AND 1845")) // Untouched
            assertTrue(reject(birth, "FROM 1850"))
            Memory.setLeader(family)
            assertFalse(reject(marriage, "FROM 1870")) // Untouched legacy text
            assertFalse(reject(marriage, "BEF 1871"))
            assertTrue(reject(marriage, "spring 1871"))
        }
    }

    @Test
    fun unsupportedNewDateKeepsTheEventEditorOpen() {
        GeniTrees.add(treeId)
        val person = geniPerson()
        openEditor(person).use { scenario ->
            form.tap("row:BAPM")
            form.tapText(string(R.string.between)) // A range without its end: Geni cannot store it
            form.action()
            form.waitFor("event:dateError")
            assertTrue(form.exists("event:note")) // Still in the event editor, with its draft
            assertEquals("1846", form.text("date:start:year"))
            assertEquals(androidx.lifecycle.Lifecycle.State.RESUMED, scenario.state)
        }
        assertEquals("1846", person.eventsFacts.single { it.tag == "BAPM" }.date)
        assertFalse(Global.shouldSave)
    }

    @Test
    fun nestedDoneAppliesAndBackDiscardsOnlyTheChild() {
        GeniTrees.add(treeId)
        val person = geniPerson()
        val before = ProfileFields.of(person)
        val params = openEditor(person).use {
            event("BAPM") { form.year("start", "1850") } // Done: into the draft
            form.tap("row:BURI")
            form.year("start", "1999")
            form.back() // Back: the burial change goes
            form.waitFor("row:BURI")
            assertTrue(form.texts("row:BAPM").joinToString().contains("1850"))
            assertTrue(form.texts("row:BURI").joinToString().contains("1901"))
            saveAndParams(person, before)
        }.toMap()
        assertEquals("1850", params["baptism[date][year]"])
        assertTrue(params.keys.none { it.startsWith("burial") })
    }

    @Test
    fun cancelAfterChildEditorsAndRotationWritesNothing() {
        GeniTrees.add(treeId)
        val person = geniPerson()
        val json = com.google.gson.Gson().toJson(person)
        openEditor(person).use { scenario ->
            form.type("field:first", "Johann")
            event("BIRT") { form.type("place:city", "Kyiv") }
            scenario.recreate()
            assertEquals("Johann", form.text("field:first"))
            assertTrue(form.texts("row:BIRT").joinToString().contains("Kyiv"))
            form.back()
        }
        assertEquals(json, com.google.gson.Gson().toJson(person))
        assertFalse(Global.shouldSave)
        assertFalse(Global.edited)
    }

    @Test
    fun deathFromFactsOnLivingProfileOpensTheFormAndCancelWritesNothing() {
        GeniTrees.add(treeId)
        val person = legacyPerson()
        openProfile(person).use {
            openEventMenu()
            popupItem(context.getString(R.string.death)).perform(click())
            form.assertOn("field:dead", true)
            form.back()
        }
        assertTrue(person.eventsFacts.none { it.tag == "DEAT" })
        assertFalse(Global.shouldSave)
        assertFalse(Global.edited)
    }

    @Test
    fun causeOfDeathFollowsUpstreamCleanUp() {
        GeniTrees.add(treeId)
        val person = namedPerson("Ivan /Test/", "Ivan" to "", "")
        openEditor(person).use {
            form.tap("field:dead")
            form.type("field:cause", "Fever")
            form.action()
        }
        val death = person.eventsFacts.single { it.tag == "DEAT" }
        assertEquals("Fever", death.cause)
        assertNull(death.value) // "Y" only marks a death fact with nothing else
    }

    // Names

    private fun namedPerson(value: String, parts: Pair<String, String>? = null, displayName: String? = null) = useTree(Person().apply {
        id = "I1"
        addName(Name().apply { this.value = value })
        addEventFact(fact("SEX", value = "F"))
        parts?.let { GeniMapper.setGivenNameParts(this, app.familygem.geni.map.GivenNameParts(it.first, it.second)) }
        displayName?.let { GeniMapper.setTag(this, GeniMapper.DISPLAY_NAME_TAG, it) }
    })

    @Test
    fun editsMiddleNameAndClearsDisplayName() {
        GeniTrees.add(treeId)
        val person = namedPerson("Mary Ann Louise /Test/", "Mary Ann" to "Louise", "M. A. Example")
        val before = ProfileFields.of(person)
        val params = openEditor(person).use {
            form.assertText("field:first", "Mary Ann")
            form.assertText("field:middle", "Louise")
            form.assertText("field:display", "M. A. Example")
            form.type("field:middle", "Rose")
            form.type("field:display", "")
            saveAndParams(person, before)
        }
        assertEquals("Mary Ann Rose /Test/", person.names.single().value)
        assertEquals(app.familygem.geni.map.GivenNameParts("Mary Ann", "Rose"), GeniMapper.getGivenNameParts(person))
        assertEquals("", GeniMapper.getTag(person, GeniMapper.DISPLAY_NAME_TAG))
        assertEquals(listOf("middle_name" to "Rose", "display_name" to ""), params)
    }

    @Test
    fun legacyNameIsSplitForEditingAndSavedUnchanged() {
        GeniTrees.add(treeId)
        val person = namedPerson("Mary Ann Louise /Test/")
        val before = ProfileFields.of(person)
        val params = openEditor(person).use {
            form.assertText("field:first", "Mary")
            form.assertText("field:middle", "Ann Louise")
            saveAndParams(person, before)
        }
        assertEquals("Mary Ann Louise /Test/", person.names.single().value)
        assertNull(GeniMapper.getGivenNameParts(person)) // Not edited: no parts stored
        assertEquals(none, params)
    }

    @Test
    fun slashesAreFilteredFromNames() {
        GeniTrees.add(treeId)
        val person = namedPerson("Mary /Test/")
        openEditor(person).use {
            form.type("field:last", "Te/st")
            form.assertText("field:last", "Test")
        }
    }

    @Test
    fun primaryNameRowOpensTheFormAndInternalTagsAreHidden() {
        GeniTrees.add(treeId)
        val person = namedPerson("Mary Ann Louise /Test/", "Mary Ann" to "Louise", "")
        openProfile(person).use {
            onView(withText(GeniMapper.FIRST_NAME_TAG)).check(doesNotExist())
            onView(withText(GeniMapper.DISPLAY_NAME_TAG)).check(doesNotExist())
            onView(withText("Mary Ann Louise Test")).perform(click())
            form.assertText("field:middle", "Louise")
        }
    }

    @Test
    fun nameTitleIsEditedApartFromGedcomTitle() {
        GeniTrees.add(treeId)
        val person = namedPerson("Ivan /Test/", "Ivan" to "", "").apply {
            addEventFact(fact("TITL", value = "Professor"))
            GeniMapper.setTag(this, GeniMapper.NAME_TITLE_TAG, "Dr.")
        }
        val before = ProfileFields.of(person)
        val params = openEditor(person).use {
            form.assertText("field:title", "Dr.")
            form.type("field:title", "Prof.")
            saveAndParams(person, before)
        }
        assertEquals("Prof.", GeniMapper.getTag(person, GeniMapper.NAME_TITLE_TAG))
        assertEquals("Professor", person.eventsFacts.single { it.tag == "TITL" }.value)
        assertEquals(listOf("title" to "Prof."), params)
    }

    @Test
    fun birthNameListedFirstIsLeftAlone() {
        GeniTrees.add(treeId)
        val person = useTree(Person().apply {
            id = "I1"
            addName(Name().apply { value = "Mary /Orlova/"; type = "birth" })
            addName(Name().apply { value = "Mary Ann /Test/" })
            addEventFact(fact("SEX", value = "F"))
            GeniMapper.setGivenNameParts(this, app.familygem.geni.map.GivenNameParts("Mary", "Ann"))
        })
        openEditor(person).use {
            form.assertText("field:first", "Mary")
            form.assertText("field:last", "Test")
            form.type("field:middle", "Jane")
            form.action()
        }
        assertEquals("Mary /Orlova/", person.names[0].value)
        assertEquals("Mary Jane /Test/", person.names[1].value)
    }

    @Test
    fun clearingKeepsFactsAndNamesWithOtherDetails() {
        GeniTrees.add(treeId)
        val person = geniPerson().apply {
            eventsFacts.single { it.tag == "BAPM" }.type = "Catholic"
            names.single { it.type == "birth" }.nickname = "Manya"
        }
        openEditor(person).use {
            event("BAPM") {
                form.year("start", "")
                form.type("place:place_name", "")
            }
            form.type("field:birthSurname", "")
            form.action()
        }
        assertEquals("Catholic", person.eventsFacts.single { it.tag == "BAPM" }.type)
        assertEquals("Manya", person.names.single { it.type == "birth" }.nickname)
    }

    // Structured places

    private val kazan = LocationParts.of(mapOf("place_name" to "Hospital", "city" to "Kazan", "country" to "Russia", "street_address1" to "Main 1"))

    /** A person whose birth and burial keep a structured location, as the mapper stores a Geni one. */
    private fun placedPerson(): Person = useTree(Person().apply {
        id = "I1"
        addName(Name().apply { value = "Ivan /Test/" })
        addEventFact(fact("SEX", value = "M"))
        addEventFact(fact("BIRT", date = "1960").also { GeniMapper.setLocation(it, kazan) })
        addEventFact(fact("BURI", date = "BET 1999 AND ABT 2001").apply {
            addSourceCitation(SourceCitation().apply { ref = "S1" })
            GeniMapper.setLocation(this, kazan)
        })
    })

    private fun Person.birth() = eventsFacts.single { it.tag == "BIRT" }

    @Test
    fun theEventEditorShowsEveryPartAndEditsThePlaceNameOnly() {
        GeniTrees.add(treeId)
        val person = placedPerson()
        val before = ProfileFields.of(person)
        val params = openEditor(person).use {
            event("BIRT") {
                form.assertText("place:place_name", "Hospital")
                form.assertText("place:city", "Kazan")
                form.assertText("place:street_address1", "Main 1") // Shown: it holds data
                form.type("place:place_name", "Clinic")
            }
            saveAndParams(person, before)
        }
        assertEquals(listOf("birth[location][place_name]" to "Clinic"), params)
        assertEquals(kazan.with("place_name", "Clinic"), GeniMapper.getLocation(person.birth()))
        assertEquals("Clinic, Kazan, Russia", person.birth().place)
        // A second unchanged save makes no job
        assertEquals(none, GeniParams.profile(ProfileFields.of(person), ProfileFields.of(person)))
    }

    @Test
    fun clearingThePlaceNameKeepsCityAndCountry() {
        GeniTrees.add(treeId)
        val person = placedPerson()
        val before = ProfileFields.of(person)
        val params = openEditor(person).use {
            event("BIRT") { form.type("place:place_name", "") }
            event("BURI") { form.type("place:place_name", "") }
            saveAndParams(person, before)
        }
        assertEquals(listOf("birth[location][place_name]" to "", "burial[location][place_name]" to ""), params)
        assertEquals(kazan.with("place_name", null), GeniMapper.getLocation(person.birth()))
        assertEquals("Kazan, Russia", person.birth().place)
    }

    @Test
    fun burialPlaceEditKeepsCitationAndApproximateRange() {
        GeniTrees.add(treeId)
        val person = placedPerson()
        val before = ProfileFields.of(person)
        val params = openEditor(person).use {
            event("BURI") { form.type("place:place_name", "Cemetery") }
            saveAndParams(person, before)
        }
        val burial = person.eventsFacts.single { it.tag == "BURI" }
        assertEquals(listOf("burial[location][place_name]" to "Cemetery"), params)
        assertEquals("S1", burial.sourceCitations.single().ref)
        assertEquals("BET 1999 AND ABT 2001", burial.date)
        assertEquals("Kazan", GeniMapper.getLocation(burial)!!["city"])
    }

    @Test
    fun invalidCoordinateIsRefusedThenCorrected() {
        GeniTrees.add(treeId)
        val person = placedPerson()
        val before = ProfileFields.of(person)
        val params = openEditor(person).use {
            form.tap("row:BIRT")
            form.type("place:latitude", "95")
            form.action()
            form.waitFor("place:latitude")
            assertTrue(form.exists("event:note")) // Still open
            form.type("place:latitude", "55.8")
            form.action()
            form.waitFor("row:BIRT")
            saveAndParams(person, before)
        }
        assertEquals(listOf("birth[location][latitude]" to "55.8"), params)
        assertEquals(kazan.with("latitude", "55.8"), GeniMapper.getLocation(person.birth()))
    }

    @Test
    fun unrelatedSaveOfALegacyTreeSendsNoLocationAndStoresNoParts() {
        GeniTrees.add(treeId)
        val person = useTree(Person().apply {
            id = "I1"
            addName(Name().apply { value = "Ivan /Test/" })
            addEventFact(fact("SEX", value = "M"))
            addEventFact(fact("BIRT", date = "1960", place = "Hospital, Kazan, Russia"))
        })
        val before = ProfileFields.of(person)
        val params = openEditor(person).use {
            form.type("field:nicknames", "Vanya")
            saveAndParams(person, before)
        }
        assertEquals(listOf("nicknames" to "Vanya"), params)
        assertEquals("Hospital, Kazan, Russia", person.birth().place)
        assertNull(GeniMapper.getLocation(person.birth()))
    }

    @Test
    fun unknownPartsOfAnUnreadableVersionAreNotWritten() {
        GeniTrees.add(treeId)
        val person = useTree(Person().apply {
            id = "I1"
            addName(Name().apply { value = "Ivan /Test/" })
            addEventFact(fact("BIRT", date = "1960", place = "Kazan"))
        })
        linkWithoutVersion(person)
        openEditor(person).use {
            form.tap("row:BIRT")
            form.type("place:city", "Kazan")
            form.action()
            form.waitFor("place:error") // Geni's parts are not known yet
            form.type("place:city", "")
            form.type("place:place_name", "Kazan, Tatarstan")
            form.action()
            form.waitFor("row:BIRT")
            form.assertEnabled("field:public", false) // Privacy is not known either
            form.action()
        }
        assertEquals("Kazan, Tatarstan", person.birth().place) // Only the text: the next load reads it as the place name
        assertNull(GeniMapper.getLocation(person.birth()))
    }

    // The event editor opened from Facts

    private fun openEvent(leader: Any, fact: EventFact): ActivityScenario<app.familygem.detail.EventActivity> {
        Memory.setLeader(leader)
        Memory.add(fact)
        return ActivityScenario.launch(app.familygem.detail.EventActivity::class.java)
    }

    @Test
    fun eventScreenEditsOneLocationPartAndClearsAnother() {
        GeniTrees.add(treeId)
        val person = placedPerson()
        val birth = person.birth()
        openEvent(person, birth).use {
            listOf("place_name", "city", "county", "state", "country", "street_address1", "street_address2", "street_address3", "latitude", "longitude")
                .forEach { form.waitFor("place:$it") }
            form.type("place:city", "Omsk")
            form.type("place:street_address1", "")
            form.type("place:latitude", "0")
            form.action()
        }
        assertEquals(kazan.with("city", "Omsk").with("street_address1", null).with("latitude", "0"), GeniMapper.getLocation(birth))
        assertEquals("Hospital, Omsk, Russia", birth.place)
        assertEquals("1960", birth.date)
        val params = GeniParams.profile(ProfileFields.of(person).let { it.copy(birth = it.birth!!.copy(location = kazan, place = kazan.joined)) }, ProfileFields.of(person))
        assertEquals(listOf("birth[location][city]" to "Omsk", "birth[location][street_address1]" to "", "birth[location][latitude]" to "0"), params)
    }

    @Test
    fun eventScreenBackWritesNothingAndAllDetailsKeepsTheOldRows() {
        GeniTrees.add(treeId)
        val person = placedPerson()
        val birth = person.birth()
        openEvent(person, birth).use {
            form.type("place:city", "Omsk")
            form.tapText(string(app.familygem.geni.R.string.geni_edit_all_details))
            // The detail screen underneath: its context menu still clears one part
            displayed(allOf(withId(R.id.event_title), withText(string(app.familygem.geni.R.string.geni_street_address1))))
                .perform(androidx.test.espresso.action.ViewActions.longClick())
            onView(withText(R.string.delete)).perform(click())
            onView(withText(R.string.yes)).perform(click())
        }
        assertEquals(kazan.with("street_address1", null), GeniMapper.getLocation(birth)) // The city typed in the editor was not applied
    }

    @Test
    fun eventScreenKeepsTheKeyboardOnTheEditor() {
        GeniTrees.add(treeId)
        val person = placedPerson()
        // The detail screen under the editor is out of the keyboard's reach while covered, back in reach under "All details"
        fun content(activity: app.familygem.detail.EventActivity) = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
        fun covered(activity: app.familygem.detail.EventActivity) =
            (content(activity).getChildAt(0) as android.view.ViewGroup).descendantFocusability == android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
        fun frame(activity: app.familygem.detail.EventActivity) = content(activity).let { c -> (0 until c.childCount).map { c.getChildAt(it) } }
            .first { it is androidx.compose.ui.platform.ComposeView && it.elevation == 100f }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        openEvent(person, person.birth()).use { scenario ->
            form.waitFor("place:city")
            scenario.onActivity {
                assertTrue("the details are reachable under the editor", covered(it))
                assertFalse("the editor frame takes the focus", frame(it).isFocusable)
            }
            form.tapText(context.getString(app.familygem.geni.R.string.geni_edit_all_details))
            instrumentation.waitForIdleSync()
            scenario.onActivity { assertFalse("the details stay out of reach when shown", covered(it)) }
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            instrumentation.waitForIdleSync()
            scenario.onActivity { assertTrue("the details are reachable again under the editor", covered(it)) }
        }
    }

    @Test
    fun eventScreenRefusesAnInvalidCoordinate() {
        GeniTrees.add(treeId)
        val person = placedPerson()
        val birth = person.birth()
        openEvent(person, birth).use {
            form.type("place:latitude", "95")
            form.action()
            form.waitFor("place:latitude")
            assertTrue(form.exists("event:note")) // Still in the editor
        }
        assertEquals(kazan, GeniMapper.getLocation(birth))
    }

    @Test
    fun marriageOfAFamilyIsEditedAlone() {
        GeniTrees.add(treeId)
        val person = placedPerson()
        val family = org.folg.gedcom.model.Family().apply { id = "F1" }
        val marriage = fact("MARR", date = "2000").apply { type = "Civil" }
        family.addEventFact(marriage)
        openEvent(family, marriage).use {
            assertFalse(form.exists("event:cause"))
            form.type("place:city", "Tula")
            form.tapText(string(R.string.after))
            form.action()
        }
        assertEquals(LocationParts.of(mapOf("city" to "Tula")), GeniMapper.getLocation(marriage))
        assertEquals("Tula", marriage.place)
        assertEquals("AFT 2000", marriage.date)
        assertEquals("Civil", marriage.type) // A family field the editor does not show
        assertSame(person, Global.gc.getPerson("I1"))
    }

    @Test
    fun aNoteGoesToTheEventAndExistingNotesStay() {
        GeniTrees.add(treeId)
        val person = placedPerson()
        val birth = person.birth().apply { addNote(org.folg.gedcom.model.Note().apply { value = "Old note" }) }
        openEvent(person, birth).use {
            form.assertText("event:note", "") // An existing note is never shown as the description
            form.type("event:note", "Born at home")
            form.action()
        }
        assertEquals(listOf("Old note", "Born at home"), birth.notes.map { it.value })
        assertEquals(kazan, GeniMapper.getLocation(birth))
    }

    @Test
    fun localTreeAndOccupationKeepTheirFields() {
        val person = placedPerson()
        val birth = person.birth()
        GeniTrees.remove(treeId)
        openEvent(person, birth).use {
            displayed(allOf(withId(R.id.event_title), withText(string(R.string.place))))
            onView(withText(string(app.familygem.geni.R.string.geni_city))).check(doesNotExist())
            assertFalse(form.exists("event:note"))
        }
        finishActivities()
        GeniTrees.add(treeId)
        val occupation = fact("OCCU", value = "Miner", place = "Pit 5")
        person.addEventFact(occupation)
        openEvent(person, occupation).use {
            form.assertText("event:value", "Miner")
            assertFalse(form.exists("place:city")) // Geni stores only the value
            form.type("event:value", "Engineer")
            form.action()
        }
        assertEquals("Engineer", occupation.value)
        assertEquals("Pit 5", occupation.place)
    }

    @Test
    fun doneWorksAfterAllDetailsAndBackAndKeepsThePendingEdit() {
        GeniTrees.add(treeId)
        val person = placedPerson()
        val birth = person.birth()
        openEvent(person, birth).use {
            form.type("place:city", "Omsk")
            form.tapText(string(app.familygem.geni.R.string.geni_edit_all_details))
            displayed(allOf(withId(R.id.event_title), withText(string(app.familygem.geni.R.string.geni_city))))
            androidx.test.espresso.Espresso.pressBack() // Back to the editor, not out of the event
            form.assertText("place:city", "Omsk")
            form.action()
        }
        assertEquals(kazan.with("city", "Omsk"), GeniMapper.getLocation(birth))
    }

    @Test
    fun aPersonGoneWhileEditingIsNotSavedAsSomeoneNew() {
        GeniTrees.add(treeId)
        val person = geniPerson()
        openEditor(person).use {
            form.type("field:occupation", "Driver")
            InstrumentationRegistry.getInstrumentation().runOnMainSync { Global.gc.people.remove(person); Global.gc.createIndexes() } // Deleted meanwhile
            form.action()
        }
        assertTrue(Global.gc.people.isEmpty())
        assertEquals("Miner", person.eventsFacts.single { it.tag == "OCCU" }.value)
    }
}
