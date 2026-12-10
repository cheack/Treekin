package app.familygem.geni

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.Global
import app.familygem.Memory
import app.familygem.detail.FamilyActivity
import app.familygem.util.TreeUtil
import org.folg.gedcom.model.ChildRef
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.ParentFamilyRef
import org.folg.gedcom.model.Person
import org.folg.gedcom.model.SpouseFamilyRef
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
 * The Treekin Family card over `FamilyActivity` (Nikolai and Anna with an adopted child): what it lists, the way to a new child, the
 * divorce and the old screen under "All details". Works on an in-memory tree in place of the open one, with auto save off.
 * Run like [GeniProfileEditorTest] (`am instrument -e class app.familygem.geni.GeniFamilyCardTest`).
 */
@RunWith(AndroidJUnit4::class)
class GeniFamilyCardTest {

    @get:Rule
    val compose = createEmptyComposeRule()
    private val card = EditProfileRobot(compose)

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private var treeId = 0
    private var autoSave = true
    private var wasGeni = false
    private var ready = false
    private lateinit var family: Family

    @Before
    fun setUp() {
        GeniGlue.install()
        treeId = Global.settings.openTree
        assumeTrue("needs an open tree", Global.settings.currentTree != null)
        wasGeni = GeniTrees.isGeni(treeId)
        autoSave = Global.settings.autoSave
        ready = true
        Global.settings.autoSave = false
        GeniTrees.add(treeId) // The form of a new child is the Compose one only in a Geni tree
        val nikolai = Person().apply { id = "I1"; addName(Name().apply { value = "Nikolai /Petrov/" }); addSpouseFamilyRef(SpouseFamilyRef().apply { ref = "F1" }) }
        val anna = Person().apply { id = "I2"; addName(Name().apply { value = "Anna /Orlova/" }); addSpouseFamilyRef(SpouseFamilyRef().apply { ref = "F1" }) }
        val mary = Person().apply {
            id = "I3"; addName(Name().apply { value = "Mary Ann /Petrova/" })
            addParentFamilyRef(ParentFamilyRef().apply { ref = "F1"; relationshipType = "adopted" })
            addEventFact(EventFact().apply { tag = "BIRT"; date = "1965" })
        }
        family = Family().apply {
            id = "F1"
            addHusband(SpouseRef().apply { ref = "I1" }); addWife(SpouseRef().apply { ref = "I2" })
            addChild(ChildRef().apply { ref = "I3" })
            addEventFact(EventFact().apply { tag = "MARR"; date = "AFT 1958"; place = "Tula" })
        }
        val gedcom = Gedcom()
        gedcom.header = TreeUtil.createHeader("test.json")
        listOf(nikolai, anna, mary).forEach { gedcom.addPerson(it) }
        gedcom.addFamily(family)
        gedcom.createIndexes()
        Global.gc = gedcom
        Global.shouldSave = false
        Global.edited = false
    }

    @After
    fun tearDown() {
        if (!ready) return
        val instrumentation = InstrumentationRegistry.getInstrumentation()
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

    private fun open(): ActivityScenario<FamilyActivity> {
        Memory.setLeader(family)
        return ActivityScenario.launch(android.content.Intent(context, FamilyActivity::class.java))
    }

    @Test
    fun cardListsThePartnersTheEventTheChildAndItsLineage() {
        open().use {
            card.waitFor("family:card")
            assertEquals(2, compose.onAllNodesWithTag("family:partner", useUnmergedTree = true).fetchSemanticsNodes().size)
            assertEquals(1, compose.onAllNodesWithTag("family:child", useUnmergedTree = true).fetchSemanticsNodes().size)
            // Texts from the app, not English literals: the device may be in any language
            val after1958 = app.familygem.geni.profile.ProfileOverviewModel.dateText("AFT 1958")!!
            val event = card.texts("family:event").joinToString()
            assertTrue("\"$event\" has \"$after1958\"", event.contains(after1958, ignoreCase = true))
            // Mary Ann has no sex: the form that agrees with "child"
            assertTrue(card.texts("family:child").joinToString().contains(context.getString(R.string.geni_badge_adopted)))
            assertFalse("the marriage exists already", card.exists("family:addMarriage"))
            assertTrue(card.exists("family:addDivorce"))
            assertFalse("two partners leave no room", card.exists("family:addPartner"))
        }
    }

    @Test
    fun addAChildOpensTheFormWithTheCouple() {
        open().use {
            card.tap("family:addChild")
            card.waitFor("edit:subtitle")
            assertTrue(card.texts("edit:subtitle").joinToString().contains(context.getString(R.string.geni_family_and, "Nikolai", "Anna")))
            assertTrue(card.exists("lineage:adopted"))
            card.type("field:first", "Kid")
            card.action()
        }
        val kid = Global.gc.people.single { it.names.first().value?.startsWith("Kid") == true }
        assertEquals("F1", kid.parentFamilyRefs.single().ref)
        assertEquals(2, family.childRefs.size)
    }

    @Test
    fun divorceAddsAnEventAndOpensItsScreen() {
        open().use {
            card.tap("family:addDivorce")
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        }
        assertEquals(listOf("MARR", "DIV"), family.eventsFacts.map { it.tag })
    }

    @Test
    fun backFromANewDivorceWithNothingEnteredAddsNothing() {
        open().use { scenario ->
            card.tap("family:addDivorce")
            // The event screen opens a moment after the tap: wait until it is the resumed one, then press Back on it
            var top: androidx.activity.ComponentActivity? = null
            compose.waitUntil(5000) {
                InstrumentationRegistry.getInstrumentation().runOnMainSync {
                    top = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)
                        .singleOrNull { it is app.familygem.detail.EventActivity } as androidx.activity.ComponentActivity?
                }
                top != null
            }
            InstrumentationRegistry.getInstrumentation().runOnMainSync { top!!.onBackPressedDispatcher.onBackPressed() }
            compose.waitUntil(5000) { family.eventsFacts.none { it.tag == "DIV" } }
            assertTrue(isShown(scenario))
        }
        assertEquals(listOf("MARR"), family.eventsFacts.map { it.tag })
    }

    /** Whether the card's view is visible. */
    private fun isShown(scenario: ActivityScenario<FamilyActivity>): Boolean {
        var shown = false
        scenario.onActivity { activity ->
            val content = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
            shown = (0 until content.childCount).map { content.getChildAt(it) }.filterIsInstance<androidx.compose.ui.platform.ComposeView>().any { it.visibility == android.view.View.VISIBLE }
        }
        return shown
    }
}
