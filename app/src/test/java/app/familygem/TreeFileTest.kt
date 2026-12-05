package app.familygem

import app.familygem.util.TreeFile
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class TreeFileTest {

    @get:Rule
    val folder = TemporaryFolder()

    @After
    fun reset() {
        TreeFile.faults = null
    }

    private fun target() = File(folder.root, "1.json").apply { writeText("old", Charsets.UTF_8) }

    @Test
    fun writeReplacesTheFileWithUtf8() {
        val file = target()
        TreeFile.write(file, "новый ✓")
        assertArrayEquals("новый ✓".toByteArray(Charsets.UTF_8), file.readBytes())
        assertFalse(TreeFile.staging(file).exists())
    }

    @Test
    fun failureAfterStagingKeepsTheOldBytes() {
        val file = target()
        TreeFile.faults = object : TreeFile.Faults {
            override fun afterStaged(staging: File) = throw IOException("disk full")
        }
        try { TreeFile.write(file, "new"); fail() } catch (e: IOException) { assertEquals("disk full", e.message) }
        assertEquals("old", file.readText())
        assertFalse(TreeFile.staging(file).exists())
    }

    @Test
    fun failedRenameKeepsTheOldBytes() {
        val file = target()
        TreeFile.faults = object : TreeFile.Faults {
            override fun rename(staging: File, target: File) = false
        }
        try { TreeFile.write(file, "new"); fail() } catch (e: IOException) { }
        assertEquals("old", file.readText())
        assertFalse(TreeFile.staging(file).exists())
    }

    @Test
    fun cancellationBeforeCommitKeepsTheOldBytes() {
        val file = target()
        try { TreeFile.write(file, "new") { throw kotlinx.coroutines.CancellationException("cancelled") }; fail() }
        catch (e: kotlinx.coroutines.CancellationException) { }
        assertEquals("old", file.readText())
        assertFalse(TreeFile.staging(file).exists())
    }
}
