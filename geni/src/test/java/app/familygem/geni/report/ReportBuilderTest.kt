package app.familygem.geni.report

import app.familygem.geni.log.ExitEntry
import app.familygem.geni.log.PendingReport
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.util.zip.ZipFile

class ReportBuilderTest {

    private val root: File = Files.createTempDirectory("report").toFile()
    private val logs = File(root, "logs").apply { mkdirs() }
    private val out = File(root, "reports")
    private val clock = Instant.parse("2026-12-10T12:03:04.123Z").toEpochMilli()
    private val builder = ReportBuilder(out) { clock }
    private val info = ReportInfo("0.1.0", 30, "debug", "a0aab62", "16", 36, "Google Pixel 8", "ru", "411x914 dp", "sandbox.geni.com",
        signedIn = true, trees = 2, queued = 3, exitReasons = true)

    @After
    fun cleanUp() {
        root.deleteRecursively()
    }

    private fun logFiles() = listOf(File(logs, "app.1.log").apply { writeText("old\n") }, File(logs, "app.log").apply { writeText("new\n") })

    private fun entries(zip: File) = ZipFile(zip).use { file -> file.entries().toList().map { it.name } }

    private fun text(zip: File, name: String) = ZipFile(zip).use { file -> file.getInputStream(file.getEntry(name)).reader().readText() }

    @Test
    fun zipHoldsExpectedEntries() {
        val pending = PendingReport(clock - 60_000, ExitEntry.Kind.ANR, "Input dispatching timed out", "\"main\" prio=5")
        val zip = builder.build(info, logFiles(), "x", pending, null)
        assertEquals("treekin-report-20261210-120304.zip", zip.name)
        assertEquals(listOf("info.txt", "app.1.log", "app.log", "logcat.txt", "anr-trace.txt", "crash.txt"), entries(zip))
        assertEquals("new\n", text(zip, "app.log"))
        val crash = text(zip, "crash.txt")
        assertTrue(crash, crash.contains("ANR"))
        assertTrue(crash, crash.contains("2026-12-10T12:02:04.123Z"))
        assertTrue(crash, crash.contains("Input dispatching timed out"))
    }

    @Test
    fun noOptionalEntriesWhenAbsent() {
        val zip = builder.build(info, logFiles(), null, null, null)
        assertEquals(listOf("info.txt", "app.1.log", "app.log"), entries(zip))
    }

    @Test
    fun causeGoesToCrashText() {
        val zip = builder.build(info, emptyList(), null, null, "IllegalStateException: sync failed")
        assertEquals(listOf("info.txt", "crash.txt"), entries(zip))
        assertTrue(text(zip, "crash.txt").contains("IllegalStateException: sync failed"))
    }

    @Test
    fun infoTextKeys() {
        val keys = info.toText().lines().filter { it.isNotEmpty() }.map { it.substringBefore(":") }
        assertEquals(listOf("appVersion", "versionCode", "buildType", "gitCommit", "android", "api", "device", "language", "screen", "geniHost",
            "signedIn", "trees", "queued", "exitReasons"), keys)
        assertTrue(info.toText().contains("device: Google Pixel 8\n"))
    }

    @Test
    fun deletesOldReports() {
        out.mkdirs()
        val old = File(out, "treekin-report-old.zip").apply { writeText("x"); setLastModified(clock - 2 * 86_400_000L) }
        val recent = File(out, "treekin-report-recent.zip").apply { writeText("x"); setLastModified(clock - 3_600_000L) }
        val other = File(out, "keep.txt").apply { writeText("x"); setLastModified(clock - 5 * 86_400_000L) }
        builder.build(info, emptyList(), null, null, null)
        assertFalse(old.exists())
        assertTrue(recent.exists())
        assertTrue(other.exists())
    }
}
