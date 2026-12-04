package app.familygem.geni

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.Global
import app.familygem.Memory
import app.familygem.geni.map.LocationParts
import app.familygem.profile.ProfileActivity
import kotlinx.coroutines.runBlocking
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.SourceCitation
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Edit profile from the Person screen on a throwaway local tree that is saved to its file like any tree (auto save on): the edit reaches
 * the file, a Close leaves the file alone, and the save plans no upload for Geni.
 * Run without uninstalling the app: see [GeniProfileEditorTest].
 */
@RunWith(AndroidJUnit4::class)
class LocalProfileEditTest {

    @get:Rule
    val compose = createEmptyComposeRule()
    private val form = EditProfileRobot(compose)

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var treeId = 0
    private var autoSave = true

    @Before
    fun setUp() {
        GeniGlue.install()
        autoSave = Global.settings.autoSave
        Global.settings.autoSave = true
        treeId = TreeFixture.open(TreeFixture.build(mode = "one"), "I3")
        GeniTrees.remove(treeId)
        // Anna's birth gets a place and a source citation beside its date; the death and the residence are other facts to keep
        Global.gc.getPerson("I3").apply {
            eventsFacts.first { it.tag == "BIRT" }.apply { place = "Kiev"; addSourceCitation(SourceCitation().apply { ref = "S1" }) }
            addEventFact(EventFact().apply { tag = "DEAT"; date = "2001" })
            addEventFact(EventFact().apply { tag = "RESI"; place = "Moscow" })
        }
    }

    @After
    fun tearDown() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val monitor = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
            androidx.test.runner.lifecycle.Stage.values().forEach { stage -> monitor.getActivitiesInStage(stage).forEach { it.finish() } }
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        Global.settings.autoSave = autoSave
        Global.settings.save()
        TreeFixture.close(context, treeId)
    }

    private fun file() = File(context.filesDir, "$treeId.json").readText()

    private fun waitFor(timeoutMs: Long = 10000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (condition()) return
            Thread.sleep(100)
        }
        throw AssertionError("Timed out")
    }

    private fun openProfileAndEdit(): ActivityScenario<ProfileActivity> {
        Memory.setLeader(Global.gc.getPerson("I3"))
        val scenario = ActivityScenario.launch(ProfileActivity::class.java)
        val label = context.getString(app.familygem.geni.R.string.geni_profile_edit)
        compose.waitUntil(10000) { compose.onAllNodesWithText(label, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText(label, useUnmergedTree = true)[0].performClick()
        compose.waitForIdle()
        form.waitFor("field:first")
        return scenario
    }

    private fun jobs() = runBlocking { Geni.store(context).jobs(treeId) }

    @Test
    fun saveWritesTheEditToTheFileAndPlansNoUpload() {
        val person = Global.gc.getPerson("I3")
        assertFalse(file().contains("Petra"))
        openProfileAndEdit().use {
            form.type("field:first", "Petra")
            form.tap("row:BIRT")
            form.waitFor("event:note")
            form.year("start", "1951")
            form.type("place:${LocationParts.PLACE_NAME}", "Tula")
            form.action() // Done
            form.waitFor("row:BIRT")
            form.action() // Save
        }
        waitFor { file().contains("Petra") } // The tree was saved to its file
        Thread.sleep(1500) // Time for an upload plan, were there one
        assertTrue(jobs().isEmpty())
        assertEquals(person, Global.gc.getPerson("I3"))
        assertEquals("Petra /Orlova/", person.names[0].value)
        val birth = person.eventsFacts.single { it.tag == "BIRT" }
        assertEquals("ABT 1951", birth.date) // The fixture birth is "ABT 1950": the year changes, the about stays
        assertEquals("Tula", birth.place)
        assertEquals("S1", birth.sourceCitations.single().ref)
        assertEquals("2001", person.eventsFacts.single { it.tag == "DEAT" }.date)
        assertEquals("Moscow", person.eventsFacts.single { it.tag == "RESI" }.place)
        assertTrue(file().contains("Tula"))
        assertFalse(file().contains("_GENI"))
    }

    @Test
    fun closeLeavesTheRecordAndTheFileAlone() {
        val person = Global.gc.getPerson("I3")
        val before = file()
        openProfileAndEdit().use {
            form.type("field:first", "Petra")
            form.tap("row:BIRT")
            form.waitFor("event:note")
            form.year("start", "1951")
            form.action() // Done: only into the draft
            form.waitFor("row:BIRT")
            form.back() // Close
        }
        Thread.sleep(1500)
        assertEquals("Anna /Orlova/", person.names[0].value)
        assertEquals("ABT 1950", person.eventsFacts.single { it.tag == "BIRT" }.date)
        assertEquals(before, file())
        assertTrue(jobs().isEmpty())
    }
}
