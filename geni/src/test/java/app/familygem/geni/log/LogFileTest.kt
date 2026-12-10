package app.familygem.geni.log

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.concurrent.thread

class LogFileTest {

    private val root: File = Files.createTempDirectory("logfile").toFile()
    private val dir = File(root, "logs")

    @After
    fun cleanUp() {
        root.deleteRecursively()
    }

    @Test
    fun rotatesAtMax() {
        val file = LogFile(dir, maxBytes = 100)
        repeat(30) { file.append("line-%04d".format(it) + "x") } // 10 characters
        assertEquals(listOf("app.1.log", "app.log"), file.files().map { it.name })
        assertTrue(File(dir, "app.log").length() <= 100)
        assertEquals(2, dir.listFiles()!!.size)
        // Nothing lost between the two files at the last rotation
        val lines = file.files().flatMap { it.readLines() }
        assertEquals("line-0029x", lines.last())
    }

    @Test
    fun dropsOldLinesAtRotation() {
        val day = 86_400_000L
        var clock = LogTime.parse("2026-12-20T00:00:00.000Z")!!
        val file = LogFile(dir, maxBytes = 200, keepMillis = 14 * day, now = { clock })
        file.append("2026-12-01T10:00:00.000Z E Old: gone")
        file.append("\tat old.Trace(Old.kt:1)")
        file.append("2026-12-10T10:00:00.000Z I New: kept")
        file.append("\tat new.Trace(New.kt:1)")
        clock += 1
        file.append("2026-12-20T00:00:00.001Z I Last: " + "y".repeat(150)) // Passes 200 bytes: rotates first
        val previous = File(dir, "app.1.log").readLines()
        assertEquals(listOf("2026-12-10T10:00:00.000Z I New: kept", "\tat new.Trace(New.kt:1)"), previous)
        assertTrue(File(dir, "app.log").readText().startsWith("2026-12-20T00:00:00.001Z I Last"))
    }

    @Test
    fun concurrentAppendsKeepWholeLines() {
        val file = LogFile(dir, maxBytes = 40_000)
        (0 until 8).map { t -> thread { repeat(500) { n -> file.append("t$t-$n-xxxxxxxx") } } }.forEach { it.join() }
        val lines = file.files().flatMap { it.readLines() }
        assertTrue(lines.isNotEmpty())
        lines.forEach { assertTrue(it, Regex("^t\\d-\\d+-x{8}$").matches(it)) }
    }

    @Test
    fun unwritableDirIsIgnored() {
        dir.writeText("not a folder")
        val file = LogFile(dir)
        file.append("2026-12-10T10:00:00.000Z I X: y")
        assertTrue(file.files().isEmpty())
        file.clear()
    }

    @Test
    fun clearRemovesBoth() {
        val file = LogFile(dir, maxBytes = 30)
        repeat(5) { file.append("0123456789") }
        file.clear()
        assertTrue(file.files().isEmpty())
        assertFalse(File(dir, "app.log").exists())
    }
}
