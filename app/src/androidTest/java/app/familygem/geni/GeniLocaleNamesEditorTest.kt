package app.familygem.geni

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.Global
import app.familygem.Memory
import app.familygem.PersonEditorActivity
import app.familygem.R
import app.familygem.constant.Extra
import app.familygem.constant.Relation
import app.familygem.geni.map.GeniLocales
import app.familygem.geni.map.GeniMapper
import app.familygem.geni.map.GeniParams
import app.familygem.geni.map.LocaleName
import app.familygem.geni.map.LocaleNames
import app.familygem.geni.map.ProfileFields
import app.familygem.profile.ProfileActivity
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.Person
import org.folg.gedcom.model.SpouseRef
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The names in other languages of the Edit profile form of a Geni tree: listed, edited in their own editor, added and removed, and only
 * a changed one is written. Driven through the semantics of the production screen ([EditProfileRobot]); works on an in-memory tree with
 * auto save off, like [GeniProfileEditorTest]: `gradle :app:installDebug :app:installDebugAndroidTest`, then
 * `adb shell am instrument -w -e class app.familygem.geni.GeniLocaleNamesEditorTest
 *  net.cheack.treekin.test/androidx.test.runner.AndroidJUnitRunner`
 */
@RunWith(AndroidJUnit4::class)
class GeniLocaleNamesEditorTest {

    @get:Rule
    val compose = createEmptyComposeRule()
    private val form = EditProfileRobot(compose)

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private var treeId = 0
    private var wasGeni = false
    private var autoSave = true
    private var ready = false

    @Before
    fun setUp() {
        GeniGlue.install()
        treeId = Global.settings.openTree
        assumeTrue("needs an open tree", Global.settings.currentTree != null)
        wasGeni = GeniTrees.isGeni(treeId)
        autoSave = Global.settings.autoSave
        ready = true
        Global.settings.autoSave = false
        GeniTrees.add(treeId)
    }

    @After
    fun tearDown() {
        if (!ready) return
        instrumentation.runOnMainSync {
            val monitor = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
            androidx.test.runner.lifecycle.Stage.values().forEach { stage -> monitor.getActivitiesInStage(stage).forEach { it.finish() } }
        }
        instrumentation.waitForIdleSync()
        Global.settings.autoSave = autoSave
        Global.settings.save()
        if (wasGeni) GeniTrees.add(treeId) else GeniTrees.remove(treeId)
        Global.gc = null
        Memory.clear()
    }

    private val de = LocaleName.of(mapOf("first_name" to "Marie", "last_name" to "Schmidt", "maiden_name" to "Meier"))
    private val ru = LocaleName.of(mapOf("first_name" to "Мария", "last_name" to "Пэ"))

    /** A person of a Geni tree with a German and a Russian name, alone in a fresh tree that replaces the open one. */
    private fun person(): Person {
        val person = Person().apply {
            id = "I1"
            addName(Name().apply { value = "Mary /Test/" })
            addEventFact(EventFact().also { it.tag = "SEX"; it.value = "F" })
        }
        LocaleNames.set(person, "de", de)
        LocaleNames.set(person, "ru", ru)
        val gedcom = Gedcom()
        gedcom.header = app.familygem.util.TreeUtil.createHeader("test.json")
        gedcom.addPerson(person)
        gedcom.createIndexes()
        Global.gc = gedcom
        Global.shouldSave = false
        Global.edited = false
        return person
    }

    private fun openEditor(person: Person?): ActivityScenario<PersonEditorActivity> = ActivityScenario.launch(
        android.content.Intent(context, PersonEditorActivity::class.java).also { if (person != null) it.putExtra(Extra.PERSON_ID, person.id) }
    )

    /** The language codes of the list, in order. */
    private fun listed(): List<String> {
        form.waitFor("field:first")
        return GeniLocales.CHOICES.filter { form.exists("locale:$it") }.sortedBy { code ->
            form.node("locale:$code").fetchSemanticsNode().positionInRoot.y
        }
    }

    /** Opens a language, sets its fields and applies it with Done. */
    private fun editLocale(code: String, vararg fields: Pair<String, String>) {
        form.tap("locale:$code")
        fields.forEach { (key, value) -> form.type("localeField:$key", value) }
        form.action()
        form.waitFor("locale:add")
    }

    /** Adds a language from the list and sets its fields. */
    private fun addLocale(code: String, vararg fields: Pair<String, String>) {
        form.tap("locale:add")
        form.tap("locale:choice:$code")
        fields.forEach { (key, value) -> form.type("localeField:$key", value) }
        form.action()
        form.waitFor("locale:add")
    }

    private fun ProfileFields.paramsTo(person: Person) = GeniParams.profile(this, ProfileFields.of(person))

    @Test
    fun theLanguagesOfThePersonAreListed() {
        val person = person()
        openEditor(person).use {
            assertEquals(listOf("de", "ru"), listed())
            assertTrue(form.texts("locale:de").containsAll(listOf("Marie Schmidt", "German")))
            form.tap("locale:de")
            form.assertText("localeField:first_name", "Marie")
            form.assertText("localeField:last_name", "Schmidt")
            form.assertText("localeField:maiden_name", "Meier")
            // All eight fields of a Geni name
            LocaleName.KEYS.forEach { form.waitFor("localeField:$it") }
        }
    }

    @Test
    fun editingOneLanguageWritesItAndASecondSaveQueuesNothing() {
        val person = person()
        val before = ProfileFields.of(person)
        openEditor(person).use {
            editLocale("ru", LocaleName.LAST to "Пэ-Эс")
            form.action()
        }
        assertEquals(listOf("names[ru][last_name]" to "Пэ-Эс"), before.paramsTo(person))
        assertEquals(de, ProfileFields.of(person).locales.getValue("de"))
        assertEquals("Mary /Test/", LocaleNames.main(person)!!.value)
        val saved = ProfileFields.of(person)
        openEditor(person).use { form.action() }
        assertEquals(emptyList<Pair<String, String>>(), saved.paramsTo(person))
        assertEquals(saved, ProfileFields.of(person))
    }

    @Test
    fun addingALanguageWritesItsFields() {
        val person = person()
        val before = ProfileFields.of(person)
        openEditor(person).use {
            addLocale("fr", LocaleName.FIRST to "Marie", LocaleName.LAST to "Schmitt")
            assertEquals(listOf("de", "ru", "fr"), listed())
            form.action()
        }
        assertEquals(listOf("names[fr][first_name]" to "Marie", "names[fr][last_name]" to "Schmitt"), before.paramsTo(person))
        assertEquals("Marie /Schmitt/", LocaleNames.find(person, "fr")!!.value)
        // The new language is last: the main name stays the first
        assertEquals(LocaleNames.main(person), person.names[0])
    }

    @Test
    fun theLanguageAlreadyListedIsNotOffered() {
        val person = person()
        openEditor(person).use {
            form.tap("locale:add")
            form.waitFor("locale:list")
            assertTrue(form.exists("locale:choice:fr"))
            assertFalse(form.exists("locale:choice:de"))
            assertFalse(form.exists("locale:choice:${GeniLocales.DEFAULT}"))
        }
    }

    @Test
    fun removingALanguageClearsItsFields() {
        val person = person()
        val before = ProfileFields.of(person)
        openEditor(person).use {
            form.tap("locale:de")
            form.tap("locale:remove")
            assertEquals(listOf("ru"), listed())
            form.action()
        }
        assertEquals(
            listOf("names[de][first_name]" to "", "names[de][last_name]" to "", "names[de][maiden_name]" to ""),
            before.paramsTo(person)
        )
        assertEquals(setOf("ru"), ProfileFields.of(person).locales.keys)
        assertEquals(2, person.names.size)
    }

    @Test
    fun aLanguageEmptiedFieldByFieldIsRemoved() {
        val person = person()
        openEditor(person).use {
            editLocale("ru", LocaleName.FIRST to "", LocaleName.LAST to "")
            form.action()
        }
        assertEquals(setOf("de"), ProfileFields.of(person).locales.keys)
    }

    @Test
    fun backInTheLanguageEditorDropsOnlyItsChanges() {
        val person = person()
        val before = ProfileFields.of(person)
        openEditor(person).use {
            editLocale("de", LocaleName.LAST to "Kept")
            form.tap("locale:ru")
            form.type("localeField:last_name", "Dropped")
            form.back()
            form.waitFor("locale:add")
            form.action()
        }
        assertEquals(listOf("names[de][last_name]" to "Kept"), before.paramsTo(person))
    }

    @Test
    fun anUnsavedDraftSurvivesARotationAndCancelStoresNothing() {
        val person = person()
        val stored = ProfileFields.of(person)
        openEditor(person).use { scenario ->
            editLocale("de", LocaleName.LAST to "Draft")
            addLocale("fr", LocaleName.FIRST to "Brouillon")
            form.tap("locale:ru")
            form.tap("locale:remove")
            form.tap("locale:fr") // A child editor open during the rotation
            scenario.recreate()
            form.assertText("localeField:first_name", "Brouillon")
            form.back()
            assertEquals(listOf("de", "fr"), listed())
            form.tap("locale:de")
            form.assertText("localeField:last_name", "Draft")
            form.assertText("localeField:maiden_name", "Meier")
            form.back()
            form.back() // Close: nothing is stored
        }
        assertEquals(stored, ProfileFields.of(person))
        openEditor(person).use { assertEquals(listOf("de", "ru"), listed()) }
    }

    @Test
    fun aLanguageThatSyncChangesDuringTheDraftKeepsTheSyncedFields() {
        val person = person()
        openEditor(person).use {
            editLocale("de", LocaleName.FIRST to "Maria")
            // Geni's sync changes the German last name and adds Italian while the form is open
            instrumentation.runOnMainSync {
                LocaleNames.set(person, "de", de.with(LocaleName.LAST, "Schmid"))
                LocaleNames.set(person, "it", LocaleName.of(mapOf(LocaleName.FIRST to "Maria")))
            }
            form.action()
        }
        val names = LocaleNames.read(person)
        assertEquals("Maria", names.getValue("de")[LocaleName.FIRST]) // The user's change
        assertEquals("Schmid", names.getValue("de")[LocaleName.LAST]) // The sync's, untouched by the user
        assertEquals(setOf("de", "ru", "it"), names.keys) // Not in the draft, but not removed by the user either
    }

    @Test
    fun editingTheMainNameLeavesTheLanguagesAlone() {
        val person = person()
        val before = ProfileFields.of(person)
        openEditor(person).use {
            form.type("field:last", "Changed")
            form.action()
        }
        assertEquals(listOf("last_name" to "Changed"), before.paramsTo(person))
        assertEquals(before.locales, ProfileFields.of(person).locales)
        assertEquals("Mary /Changed/", LocaleNames.main(person)!!.value)
    }

    @Test
    fun anOrdinaryTreeHasNoLanguageControls() {
        val person = person()
        GeniTrees.remove(treeId)
        openEditor(person).use {
            onView(withId(R.id.editor_name)).check(matches(isDisplayed())) // Upstream's form
            assertFalse(form.exists("locale:add"))
            assertFalse(GeniFacts.isLocaleName(person.names[1]))
        }
    }

    @Test
    fun aNewPersonHasNoLanguageList() {
        person()
        openEditor(null).use {
            form.waitFor("field:first")
            assertFalse(form.exists("locale:add"))
        }
    }

    private fun openNewChild(fromFamily: Boolean): Pair<Gedcom, ActivityScenario<PersonEditorActivity>> {
        val anchor = person()
        val gedcom = Global.gc
        val intent = android.content.Intent(context, PersonEditorActivity::class.java).putExtra(Extra.RELATION, Relation.CHILD)
        if (fromFamily) {
            val family = Family().apply {
                id = "F1"
                addWife(SpouseRef().apply { ref = anchor.id })
            }
            gedcom.addFamily(family)
            gedcom.createIndexes()
            intent.putExtra(Extra.FAMILY_ID, family.id).putExtra(Extra.FROM_FAMILY, true)
        } else intent.putExtra(Extra.PERSON_ID, anchor.id)
        return gedcom to ActivityScenario.launch(intent)
    }

    private fun draftNewChild() {
        form.type("field:first", "Mary")
        form.type("field:last", "Test")
        form.tap("name:more") // The languages of a new relative follow "More name fields"
    }

    @Test
    fun aNewRelativeFromProfileKeepsTwoLanguagesAfterRotation() = saveNewChildWithLanguages(false)

    @Test
    fun aNewRelativeFromFamilyKeepsTwoLanguagesAfterRotation() = saveNewChildWithLanguages(true)

    private fun saveNewChildWithLanguages(fromFamily: Boolean) {
        val (gedcom, editor) = openNewChild(fromFamily)
        editor.use { scenario ->
            draftNewChild()
            addLocale("de", LocaleName.FIRST to "Marie")
            addLocale("ru", LocaleName.FIRST to "Мария")
            addLocale("fr") // Left blank
            addLocale("it", LocaleName.FIRST to "Maria")
            form.tap("locale:it")
            form.tap("locale:remove")
            scenario.recreate()
            form.action()
        }
        val child = gedcom.people.single { it.id != "I1" }
        assertEquals("Mary /Test/", child.names.first().value)
        assertFalse(GeniMapper.getTag(child, GeniMapper.ADD_IDENTITY_TAG).isNullOrEmpty())
        assertEquals(mapOf("de" to "Marie", "ru" to "Мария"), LocaleNames.read(child).mapValues { it.value["first_name"] })
        assertEquals(3, child.names.size)
    }

    @Test
    fun cancellingANewRelativeDiscardsTheLanguageDraft() {
        val (gedcom, editor) = openNewChild(false)
        editor.use { scenario ->
            draftNewChild()
            addLocale("de", LocaleName.FIRST to "Marie")
            scenario.recreate()
            form.back()
        }
        assertEquals(listOf("I1"), gedcom.people.map { it.id })
        assertTrue(gedcom.families.isEmpty())
    }

    @Test
    fun aNewRelativeInAnOrdinaryTreeHasNoLanguageControls() {
        GeniTrees.remove(treeId)
        val (_, editor) = openNewChild(true)
        editor.use {
            onView(withId(R.id.editor_name)).check(matches(isDisplayed()))
            assertFalse(form.exists("locale:add"))
        }
    }

    @Test
    fun aNameInAnotherLanguageOpensTheFormAndNeverMovesOrDeletes() {
        val person = person()
        val de = person.names[1]
        assertTrue(GeniFacts.isLocaleName(de))
        assertFalse(GeniFacts.isLocaleName(person.names[0]))
        // Nothing moves past a language: the main name stays the first
        assertFalse(GeniFacts.canMoveName(person, person.names[0], 1))
        assertFalse(GeniFacts.canMoveName(person, de, -1))
        assertFalse(GeniFacts.canMoveName(person, de, 1))
        assertFalse(GeniFacts.canMoveName(person, person.names[2], -1))
        assertEquals(context.getString(app.familygem.geni.R.string.geni_locale_name_title, GeniLocales.label("de")), GeniFacts.nameTitle(context, de))
        assertEquals(null, GeniFacts.nameTitle(context, person.names[0]))
        // Ordinary names move among themselves as upstream lets them, but not past a language
        val ordinary = Name().apply { value = "Other /Name/" }
        val another = Name().apply { value = "Another /Name/" }
        person.addName(ordinary)
        person.addName(another)
        assertFalse(GeniFacts.canMoveName(person, ordinary, -1))
        assertTrue(GeniFacts.canMoveName(person, another, -1))
        Memory.setLeader(person)
        ActivityScenario.launch<ProfileActivity>(android.content.Intent(context, ProfileActivity::class.java).putExtra(Extra.PAGE, 1)).use {
            onView(androidx.test.espresso.matcher.ViewMatchers.withText(context.getString(app.familygem.geni.R.string.geni_locale_name_title, GeniLocales.label("de"))))
                .perform(click())
            form.waitFor("locale:add")
        }
    }

    @Test
    fun theLanguagesStayWhenTheFirstNameChanges() {
        val person = person()
        GeniMapper.setGivenNameParts(person, app.familygem.geni.map.GivenNameParts("Mary", null))
        val before = ProfileFields.of(person)
        openEditor(person).use { form.action() }
        assertEquals(before.locales, ProfileFields.of(person).locales)
    }
}
