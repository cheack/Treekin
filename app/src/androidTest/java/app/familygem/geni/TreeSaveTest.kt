package app.familygem.geni

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.Global
import app.familygem.geni.map.GeniMapper
import app.familygem.geni.sync.GeniLink
import app.familygem.geni.sync.GeniTreeInfo
import app.familygem.util.TreeFile
import app.familygem.util.TreeUtil
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * A tree save leaves a complete file: a failed one keeps the old bytes, runs no save effect and keeps the edit retryable;
 * overlapping saves commit one after the other and a finished save never clears a newer edit's unsaved flag.
 * Run without uninstalling the app: see [GeniProfileEditorTest].
 */
@RunWith(AndroidJUnit4::class)
class TreeSaveTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var treeId = 0
    private var autoSave = true
    private var registered = false
    private val commits = mutableListOf<Pair<Int, String>>()

    @Before
    fun setUp() {
        GeniGlue.install()
        autoSave = Global.settings.autoSave
        Global.settings.autoSave = false // No save of its own: every save here is explicit
        treeId = TreeFixture.open(TreeFixture.build(mode = "one"), "I3")
        GeniTrees.remove(treeId)
        TreeUtil.commitListener = { id, json -> synchronized(commits) { commits += id to json } }
    }

    @After
    fun tearDown() {
        if (registered) runBlocking { Geni.store(context).deleteTree(treeId) }
        TreeUtil.commitListener = null
        TreeFile.faults = null
        Global.settings.autoSave = autoSave
        Global.settings.save()
        TreeFixture.close(context, treeId)
    }

    private fun file() = File(context.filesDir, "$treeId.json")

    private fun rename(name: String) {
        Global.gc.getPerson("I3").names[0].value = name
        TreeUtil.markEdited()
        Global.shouldSave = true
    }

    private fun save() = runBlocking { TreeUtil.saveOpenTree(Global.gc, treeId, false) }

    private fun assertNoStaging() = assertFalse(TreeFile.staging(file()).exists())

    private fun failsAt(afterStaged: Boolean) {
        val before = file().readBytes()
        val lead = commits.size
        rename("Petra /Orlova/")
        TreeFile.faults = if (afterStaged) object : TreeFile.Faults {
            override fun afterStaged(staging: File) = throw IOException("disk full")
        } else object : TreeFile.Faults {
            override fun rename(staging: File, target: File) = false
        }
        assertFalse(save())
        assertArrayEquals(before, file().readBytes()) // The old file, byte for byte
        assertNoStaging()
        assertEquals(lead, commits.size) // No reminder, backup or sync plan followed
        assertTrue(Global.shouldSave) // The edit can be saved again
        assertTrue(Global.gc.getPerson("I3").names[0].value.startsWith("Petra"))

        TreeFile.faults = null // Retry
        assertTrue(save())
        assertTrue(file().readText().contains("Petra"))
        assertFalse(Global.shouldSave)
        assertEquals(lead + 1, commits.size)
        assertEquals(file().readText(), commits.last().second) // The sync plan starts from what the file holds
    }

    @Test
    fun failureAfterStagingKeepsTheOldFileAndRetrySucceeds() = failsAt(afterStaged = true)

    @Test
    fun failedReplacementKeepsTheOldFileAndRetrySucceeds() = failsAt(afterStaged = false)

    @Test
    fun overlappingSaveLeavesTheNewerEditUnsaved() {
        val staged = CountDownLatch(1)
        val proceed = CountDownLatch(1)
        TreeFile.faults = object : TreeFile.Faults {
            override fun afterStaged(staging: File) {
                staged.countDown()
                assertTrue(proceed.await(10, TimeUnit.SECONDS))
            }
        }
        rename("Petra /Orlova/")
        var first = false
        val worker = thread { first = save() }
        assertTrue(staged.await(10, TimeUnit.SECONDS))
        assertTrue(file().readText().contains("Anna")) // Readers still see the complete old version
        rename("Olga /Orlova/") // A newer edit while the first save is half way
        TreeFile.faults = null
        proceed.countDown()
        worker.join(10000)
        assertTrue(first)
        assertTrue(file().readText().contains("Petra"))
        assertTrue(Global.shouldSave) // The newer edit still offers Save

        assertTrue(save())
        assertFalse(Global.shouldSave)
        assertTrue(file().readText().contains("Olga"))
        assertEquals(2, commits.size)
        assertEquals(file().readText(), commits.last().second) // The last commit is the readable file; the older plan came first
        assertTrue(commits.first().second.contains("Petra"))
    }

    @Test
    fun finishedSaveLeavesAnotherTreeAlone() {
        rename("Petra /Orlova/")
        val gedcom = Global.gc
        val saving = thread { runBlocking { TreeUtil.saveOpenTree(gedcom, treeId, false) } }
        saving.join(10000)
        Global.shouldSave = true // As if another tree were open with unsaved edits
        val other = TreeFixture.build(mode = "one")
        Global.gc = other
        assertTrue(runBlocking { TreeUtil.saveOpenTree(gedcom, treeId, false) })
        assertTrue(Global.shouldSave) // The saved tree is no longer the open one
    }

    private fun jobs() = runBlocking { Geni.store(context).jobs(treeId) }

    private fun waitFor(timeoutMs: Long = 10000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (condition()) return
            Thread.sleep(100)
        }
        throw AssertionError("Timed out")
    }

    /** The planned uploads of a test tree would really run on a signed-in device that is online. */
    private fun assumeNothingIsSent() {
        assumeTrue("needs a build with a Geni app ID", Geni.isConfigured)
        val online = context.getSystemService(android.net.ConnectivityManager::class.java).activeNetwork != null
        assumeTrue("signed in and online: turn on airplane mode", !online || app.familygem.geni.auth.EncryptedTokenStore(context).get() == null)
    }

    /** Anna (I3) linked to Geni in a registered Geni tree: a save of her edit plans an upload. Needs a configured build. */
    private fun registerAsGeniTree() {
        assumeNothingIsSent()
        val store = Geni.store(context)
        assumeTrue("the fixture tree already has Geni data", runBlocking { store.tree(treeId) == null && store.links(treeId).isEmpty() })
        GeniMapper.setGeniId(Global.gc.getPerson("I3"), "profile-1")
        registered = true
        runBlocking {
            store.saveTree(GeniTreeInfo(treeId, "profile-1"))
            store.saveLinks(listOf(GeniLink(treeId, "profile-1", "I3", true, null, """{"id":"profile-1","first_name":"Anna","last_name":"Orlova"}""", System.currentTimeMillis())))
        }
        GeniTrees.add(treeId)
        TreeUtil.commitListener = null // Not needed here: the queue is the evidence
    }

    @Test
    fun failedGeniTreeSaveLeavesTheQueueAndRetryQueuesTheCommittedEdit() {
        registerAsGeniTree()
        val before = file().readBytes()
        val queued = jobs()
        rename("Petra /Orlova/")
        TreeFile.faults = object : TreeFile.Faults {
            override fun afterStaged(staging: File) = throw IOException("disk full")
        }
        assertFalse(save())
        Thread.sleep(1500) // Time for a plan, were there one
        assertArrayEquals(before, file().readBytes())
        assertEquals(queued, jobs()) // The failed save gave Geni nothing

        TreeFile.faults = null
        assertTrue(save())
        waitFor { jobs().any { it.geniId == "profile-1" } } // The committed edit is queued
        assertTrue(file().readText().contains("Petra"))
        assertTrue(jobs().any { job -> job.geniId == "profile-1" && job.params.any { "Petra" in it.toString() } })
    }

    @Test
    fun deleteDuringAnOverlappingSaveLeavesNoFile() {
        val staged = CountDownLatch(1)
        val proceed = CountDownLatch(1)
        TreeFile.faults = object : TreeFile.Faults {
            override fun afterStaged(staging: File) {
                staged.countDown()
                proceed.await(10, TimeUnit.SECONDS)
            }
        }
        rename("Petra /Orlova/")
        val worker = thread { save() }
        assertTrue(staged.await(10, TimeUnit.SECONDS))
        val queuedSave = thread { save() } // Waits for the commit lock, began before the deletion
        val deleter = thread { TreeUtil.deleteTree(treeId) } // Waits for the lock too
        Thread.sleep(300)
        proceed.countDown()
        worker.join(10000); queuedSave.join(10000); deleter.join(10000)
        assertFalse(file().exists()) // No save wrote the tree back
        assertNoStaging()
    }

    @Test
    fun aRemovalLeftUnfinishedIsFinishedAfterTheSaveNotInsideIt() = runBlocking {
        assumeNothingIsSent()
        val store = Geni.store(context)
        registered = true
        Global.gc.addPerson(org.folg.gedcom.model.Person().apply { id = "I5"; GeniMapper.setGeniId(this, "profile-5") })
        Global.gc.createIndexes()
        store.saveTree(GeniTreeInfo(treeId, "profile-3"))
        store.saveLinks(listOf(GeniLink(treeId, "profile-5", "I5", true, null, null, 0)))
        // Removed from this device with Auto Save off, then discarded: the person is still in the tree when edits are saved again
        store.dropProfile(treeId, "profile-5", app.familygem.geni.sync.FeedRecordKind.REMOVED_FROM_DEVICE)
        Global.settings.autoSave = true
        val saved = kotlinx.coroutines.withTimeoutOrNull(10_000) { TreeUtil.saveOpenTree(Global.gc, treeId, false) }
        assertEquals("the save ended", true, saved)
        kotlinx.coroutines.withTimeout(10_000) { while (store.link(treeId, "profile-5") != null) kotlinx.coroutines.delay(50) }
        assertFalse(Global.gc.people.any { it.id == "I5" })
        assertFalse(file().readText().contains("profile-5"))
        assertEquals("a later save ends too", true, kotlinx.coroutines.withTimeoutOrNull(10_000) { TreeUtil.saveOpenTree(Global.gc, treeId, false) })
    }
}
