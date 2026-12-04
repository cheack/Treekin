package app.familygem.geni

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.Global
import app.familygem.Memory
import app.familygem.R
import app.familygem.detail.FamilyActivity
import app.familygem.geni.families.FamilyListFragment
import app.familygem.geni.people.PeopleFragment
import app.familygem.main.MainActivity
import app.familygem.util.TreeUtil
import org.folg.gedcom.model.ChildRef
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.Person
import org.folg.gedcom.model.SpouseRef
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Families list on a fixed in-memory tree (auto save off, English): search, both sort directions, what is stored after a sort,
 * the row tap and Back, Add, Edit ID and Delete. Runs on the tree open on the device and puts the settings back afterwards.
 */
@RunWith(AndroidJUnit4::class)
class FamilyListTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private var autoSave = false
    private var expert = false
    private var prepared = false

    private fun person(id: String, name: String) = Person().apply { this.id = id; addName(Name().apply { value = name }) }

    private fun family(id: String, husband: String?, wife: String?, vararg children: String) = Family().apply {
        this.id = id
        husband?.let { addHusband(SpouseRef().apply { ref = it }) }
        wife?.let { addWife(SpouseRef().apply { ref = it }) }
        children.forEach { addChild(ChildRef().apply { ref = it }) }
    }

    @Before
    fun setUp() {
        GeniGlue.install()
        assumeTrue("needs an open tree", Global.settings.currentTree != null)
        prepared = true
        autoSave = Global.settings.autoSave
        expert = Global.settings.expert
        Global.settings.autoSave = false
        Global.settings.expert = false
        val gedcom = Gedcom()
        gedcom.header = TreeUtil.createHeader("test.json")
        listOf("I1" to "Nikolai /Petrov/", "I2" to "Anna /Orlova/", "I3" to "Boris /Petrov/", "I4" to "Vera /Petrova/", "I5" to "Gleb /Petrov/",
            "I6" to "Pyotr /Orlov/", "I7" to "Maria /Orlova/", "I8" to "Pavel /Abramov/").forEach { gedcom.addPerson(person(it.first, it.second)) }
        // Members: F1 5, F2 3, F10 1, F11 0. Surnames: Petrov, Orlov, Abramov, none
        gedcom.addFamily(family("F1", "I1", "I2", "I3", "I4", "I5"))
        gedcom.addFamily(family("F2", "I6", "I7", "I2"))
        gedcom.addFamily(family("F10", "I8", null))
        gedcom.addFamily(family("F11", null, null))
        gedcom.createIndexes()
        Global.gc = gedcom
        Global.shouldSave = false
        Global.edited = false
    }

    @After
    fun tearDown() {
        if (!prepared) return
        Global.settings.autoSave = autoSave
        Global.settings.expert = expert
        Global.settings.save()
        Global.gc = null
        Memory.clear()
    }

    private fun ActivityScenario<MainActivity>.sync(settle: Long = 400, action: (MainActivity) -> Unit = {}) {
        onActivity(action)
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        Thread.sleep(settle)
    }

    private fun ActivityScenario<MainActivity>.openFamilies() = sync { it.openMenuItem(R.id.menu_families) }.also { Thread.sleep(600) }

    /** The IDs of the rows on screen, in order. */
    private fun shown(): List<String> {
        compose.waitForIdle()
        return compose.onAllNodes(SemanticsMatcher("a family row") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("family:") == true })
            .fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag].removePrefix("family:") }
    }

    /** Waits for the list to be filtered again after a change of the query or the order (it has a short debounce); returns what is shown at the end. */
    private fun shownAfter(expected: List<String>): List<String> {
        runCatching { compose.waitUntil(10_000) { shown() == expected } }
        return shown()
    }

    private fun stored() = Global.gc.families.map { it.id }

    private fun sortBy(label: String) {
        compose.onNode(hasText("Sort", substring = true)).performClick()
        menuItem(label).performClick()
    }

    /** An item of the sort menu: its text starts with [label] (the chip says "Sort: label", so a plain substring would match both). */
    private fun menuItem(label: String) = compose.onNode(SemanticsMatcher("sort item $label") { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith(label) } == true
    })

    private fun search(text: String) {
        compose.onNode(hasSetTextAction()).performTextInput(text)
    }

    @Test
    fun listsEveryFamilyWithItsCountAndRowTexts() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.openFamilies()
            assertEquals(listOf("F1", "F2", "F10", "F11"), shownAfter(listOf("F1", "F2", "F10", "F11")))
            compose.onNodeWithText("All 4").assertExists()
            compose.onNode(hasText("Families") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertExists()
            compose.onNodeWithTag("family:F1").assertExists()
            compose.onNodeWithContentDescription("Nikolai Petrov and Anna Orlova", substring = true).assertExists()
            compose.onNodeWithContentDescription("Empty family", substring = true).assertExists()
            compose.onNodeWithContentDescription("Pavel Abramov. Partner not added", substring = true).assertExists()
        }
    }

    @Test
    fun searchMatchesEveryWordAndClears() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.openFamilies()
            shownAfter(listOf("F1", "F2", "F10", "F11"))
            compose.onNodeWithContentDescription("Search families").performClick()
            search("orlova")
            assertEquals(listOf("F1", "F2"), shownAfter(listOf("F1", "F2")))
            search(" anna petrov") // "orlova anna petrov": every word, in any member
            assertEquals(listOf("F1"), shownAfter(listOf("F1")))
            compose.onNode(hasSetTextAction()).performTextInput("zzz")
            compose.waitUntil(5000) { compose.onAllNodes(hasText("No family matches")).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Close search").performClick() // Clears the query and closes the field
            assertEquals(listOf("F1", "F2", "F10", "F11"), shownAfter(listOf("F1", "F2", "F10", "F11")))
        }
    }

    @Test
    fun sortsBothWaysAndStoresOnlyAFullList() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.openFamilies()
            shownAfter(listOf("F1", "F2", "F10", "F11"))
            sortBy("Surname")
            assertEquals(listOf("F10", "F2", "F1", "F11"), shownAfter(listOf("F10", "F2", "F1", "F11")))
            assertEquals("a full list is stored", listOf("F10", "F2", "F1", "F11"), stored())
            sortBy("Surname") // Again: the other direction, the family without a surname stays last
            assertEquals(listOf("F1", "F2", "F10", "F11"), shownAfter(listOf("F1", "F2", "F10", "F11")))
            assertEquals(listOf("F1", "F2", "F10", "F11"), stored())
            sortBy("Number of members")
            assertEquals(listOf("F11", "F10", "F2", "F1"), shownAfter(listOf("F11", "F10", "F2", "F1")))
            assertEquals(listOf("F11", "F10", "F2", "F1"), stored())
            sortBy("Number of members")
            assertEquals(listOf("F1", "F2", "F10", "F11"), shownAfter(listOf("F1", "F2", "F10", "F11")))
            assertEquals(listOf("F1", "F2", "F10", "F11"), stored())
            // The ID sort is for expert mode only
            compose.onNode(hasText("Sort", substring = true)).performClick()
            compose.onNodeWithText("ID").assertDoesNotExist()
            menuItem("Surname").performClick() // Closes the menu: surname ascending again: F10, F2, F1, F11
            shownAfter(listOf("F10", "F2", "F1", "F11"))

            // A sort of a partial result is a view: the stored order stays
            compose.onNodeWithContentDescription("Search families").performClick()
            search("orlova")
            shownAfter(listOf("F2", "F1"))
            val before = stored()
            sortBy("Number of members") // Members ascending: F2 (3) before F1 (5)... the earlier choice was surname, so this is a new key
            assertEquals(listOf("F2", "F1"), shownAfter(listOf("F2", "F1")))
            sortBy("Number of members") // Descending: F1 before F2
            assertEquals(listOf("F1", "F2"), shownAfter(listOf("F1", "F2")))
            assertEquals(before, stored())
        }
    }

    @Test
    fun expertModeOffersTheIdSort() {
        Global.settings.expert = true
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.openFamilies()
            shownAfter(listOf("F1", "F2", "F10", "F11"))
            sortBy("ID")
            assertEquals(listOf("F1", "F2", "F10", "F11"), shownAfter(listOf("F1", "F2", "F10", "F11"))) // Numeric: F10 after F2
            sortBy("ID")
            assertEquals(listOf("F11", "F10", "F2", "F1"), shownAfter(listOf("F11", "F10", "F2", "F1")))
            assertEquals(listOf("F11", "F10", "F2", "F1"), stored())
            // The ID is searchable in expert mode
            compose.onNodeWithContentDescription("Search families").performClick()
            search("f11")
            assertEquals(listOf("F11"), shownAfter(listOf("F11")))
        }
    }

    @Test
    fun rowTapOpensTheFamilyAndBackFollowsHistory() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.sync { it.openMenuItem(R.id.menu_persons) }
            scenario.openFamilies()
            shownAfter(listOf("F1", "F2", "F10", "F11"))
            compose.onNodeWithTag("family:F2").performClick()
            Thread.sleep(800)
            assertEquals(Global.gc.getFamily("F2"), Memory.getLeaderObject())
            pressBack() // FamilyActivity closes: the list is back
            Thread.sleep(600)
            scenario.sync { assertTrue(it.frontFragment is FamilyListFragment) }
            shownAfter(listOf("F1", "F2", "F10", "F11"))
            pressBack() // The history: People
            Thread.sleep(600)
            scenario.sync { assertTrue("front is ${it.frontFragment}", it.frontFragment is PeopleFragment) }
        }
    }

    @Test
    fun thereIsNoWayToAddAFamilyHere() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.openFamilies()
            shownAfter(listOf("F1", "F2", "F10", "F11"))
            compose.onNodeWithText("New family").assertDoesNotExist()
            assertEquals(4, Global.gc.families.size)
        }
    }

    @Test
    fun deleteAsksFirstAndCancelKeepsTheFamily() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.openFamilies()
            shownAfter(listOf("F1", "F2", "F10", "F11"))
            // A family with people: its own question
            compose.onNodeWithTag("family:F10").performTouchInput { longClick() }
            compose.onNodeWithText("Delete").performClick()
            onView(withText(R.string.really_delete_family)).inRoot(isDialog()).check { view, _ -> assertTrue(view != null) }
            onView(withText(android.R.string.cancel)).inRoot(isDialog()).perform(click())
            assertEquals(4, Global.gc.families.size)
            // An empty family: the plain confirmation
            compose.onNodeWithTag("family:F11").performTouchInput { longClick() }
            compose.onNodeWithText("Delete").performClick()
            onView(withText(R.string.sure_delete)).inRoot(isDialog()).check { view, _ -> assertTrue(view != null) }
            onView(withText(android.R.string.cancel)).inRoot(isDialog()).perform(click())
            assertEquals(4, Global.gc.families.size)
        }
    }

    @Test
    fun confirmedDeleteRemovesEmptyAndPopulatedFamilies() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.openFamilies()
            shownAfter(listOf("F1", "F2", "F10", "F11"))
            compose.onNodeWithTag("family:F11").performTouchInput { longClick() }
            compose.onNodeWithText("Delete").performClick()
            onView(withText(R.string.yes)).inRoot(isDialog()).perform(click())
            assertEquals(listOf("F1", "F2", "F10", "F11").dropLast(1), shownAfter(listOf("F1", "F2", "F10")))
            compose.onNodeWithText("All 3").assertExists()
            compose.onNodeWithTag("family:F10").performTouchInput { longClick() }
            compose.onNodeWithText("Delete").performClick()
            onView(withText(android.R.string.ok)).inRoot(isDialog()).perform(click())
            assertEquals(listOf("F1", "F2"), shownAfter(listOf("F1", "F2")))
            assertEquals(listOf("F1", "F2"), stored())
            // The member of the deleted family stays in the tree
            assertTrue(Global.gc.getPerson("I8") != null)
        }
    }

    @Test
    fun expertModeEditsTheFamilyId() {
        Global.settings.expert = true
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.openFamilies()
            shownAfter(listOf("F1", "F2", "F10", "F11"))
            compose.onNodeWithTag("family:F10").performTouchInput { longClick() }
            compose.onNodeWithText("Edit ID").performClick()
            onView(withId(R.id.edit_id_input_field)).inRoot(isDialog()).perform(replaceText("F77"))
            onView(withText(R.string.save)).inRoot(isDialog()).perform(click())
            assertEquals(listOf("F1", "F2", "F77", "F11"), shownAfter(listOf("F1", "F2", "F77", "F11")))
        }
    }

    @Test
    fun normalModeHasNoEditId() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.openFamilies()
            shownAfter(listOf("F1", "F2", "F10", "F11"))
            compose.onNodeWithTag("family:F10").performTouchInput { longClick() }
            compose.onNodeWithText("Delete").assertExists()
            compose.onNodeWithText("Edit ID").assertDoesNotExist()
        }
    }
}
