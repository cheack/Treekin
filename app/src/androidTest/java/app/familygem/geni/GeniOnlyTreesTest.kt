package app.familygem.geni

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.Global
import app.familygem.Settings
import app.familygem.geni.home.StartupTree
import app.familygem.geni.sync.GeniTreeInfo
import app.familygem.util.TreeUtil
import kotlinx.coroutines.runBlocking
import org.folg.gedcom.model.Gedcom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Treekin opens only trees registered as Geni trees; a standalone tree of an older version stays on the device, untouched.
 * It REPLACES the trees of the installed app, so it runs only with `-e geniOnlyTest 1`:
 * `adb shell am instrument -w -e class app.familygem.geni.GeniOnlyTreesTest -e geniOnlyTest 1
 *  net.cheack.treekin.test/androidx.test.runner.AndroidJUnitRunner`
 */
@RunWith(AndroidJUnit4::class)
class GeniOnlyTreesTest {

    private fun standalone(id: Int): File {
        val file = File(Global.context.filesDir, "$id.json")
        file.writeText("{}")
        Global.settings.addTree(Settings.Tree(id, "Old $id", 0, 0, null, null, null, 0))
        Global.settings.save()
        return file
    }

    private fun anActivity(): android.app.Activity {
        lateinit var activity: android.app.Activity
        InstrumentationRegistry.getInstrumentation().runOnMainSync { activity = android.app.Activity() }
        return activity
    }

    private fun reset() = runBlocking {
        GeniGlue.install()
        Global.settings.trees.toList().forEach { TreeUtil.deleteTree(it.id) }
        val store = Geni.store(Global.context)
        while (store.trees().isNotEmpty() || (1..9).any { Geni.isCleaning(it) }) Thread.sleep(50)
    }

    @Test
    fun standaloneTreeIsPreservedAndSkipped() = runBlocking {
        assumeTrue("destructive: needs -e geniOnlyTest 1", InstrumentationRegistry.getArguments().getString("geniOnlyTest") == "1")
        reset()
        val file = standalone(1)
        assertTrue(GeniGlue.registrationRead())
        assertFalse(GeniGlue.isEligible(1))
        assertTrue(GeniGlue.eligibleTrees().isEmpty())
        assertFalse(AppTreeHost.openTree(anActivity(), 1)) // Refused whatever asks

        // The setup of the Geni tree takes a fresh ID and leaves the old files alone
        val geni = AppTreeHost.createTree("Geni", Gedcom()) { id ->
            Geni.store(Global.context).saveTree(GeniTreeInfo(id, "profile-A", ownerGeniId = "profile-A"))
            GeniTrees.add(id)
        }
        assertNotEquals(1, geni)
        assertEquals("{}", file.readText())
        assertTrue(Global.settings.getTree(1) != null)
        assertEquals(listOf(geni), GeniGlue.eligibleTrees().map { it.id })

        // A second Geni tree is refused; the standalone tree did not count
        try {
            AppTreeHost.createTree("Second", Gedcom()) { }
            throw AssertionError("a second Geni tree was made")
        } catch (e: TreeLimitException) {
        }

        // Last opened is the standalone tree: the startup picks the Geni tree
        Global.settings.openTree = 1
        assertEquals(geni, StartupTree.pick(Global.settings.openTree, GeniGlue.eligibleTrees().map { it.id }))
        assertFalse(AppTreeHost.openTree(anActivity(), 1))
        TreeUtil.deleteTree(geni)
        file.delete()
        Global.settings.deleteTree(1)
        Global.settings.save()
    }
}
