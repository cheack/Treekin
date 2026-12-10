package app.familygem.geni.log

import android.util.Log
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.time.Instant
import java.util.concurrent.Executor

class FileLogTreeTest {

    private val root: File = Files.createTempDirectory("logtree").toFile()
    private val clock = Instant.parse("2026-12-10T12:03:04.123Z").toEpochMilli()
    private val file = LogFile(root)
    private val tree = FileLogTree(file, Log.INFO, Executor { it.run() }) { clock }

    @After
    fun cleanUp() {
        root.deleteRecursively()
    }

    private fun written() = File(root, "app.log").takeIf { it.exists() }?.readText().orEmpty()

    @Test
    fun formatsLine() {
        assertEquals("2026-12-10T12:03:04.123Z E GeniSync: Job 42 failed", tree.format(Log.ERROR, "GeniSync", "Job 42 failed", null))
        assertEquals("2026-12-10T12:03:04.123Z I -: no tag", tree.format(Log.INFO, null, "no tag", null))
        val zeroMillis = FileLogTree(file, Log.INFO) { Instant.parse("2026-12-10T12:03:04Z").toEpochMilli() }
        assertTrue(zeroMillis.format(Log.WARN, "T", "m", null).startsWith("2026-12-10T12:03:04.000Z W T: "))
    }

    @Test
    fun redactsMessageAndTrace() {
        Timber.plant(tree)
        try {
            Timber.tag("GeniApi").e(IOException("mail to ann@example.org failed"), "GET user?access_token=x1 failed")
        } finally {
            Timber.uproot(tree)
        }
        val text = written()
        assertTrue(text, text.startsWith("2026-12-10T12:03:04.123Z E GeniApi: GET user?access_token=[removed] failed"))
        assertTrue(text, text.contains("IOException"))
        assertFalse(text, text.contains("x1 "))
        assertFalse(text, text.contains("ann@example.org"))
        assertEquals("The trace is written once", 1, Regex("IOException").findAll(text).count())
    }

    @Test
    fun skipsBelowMinPriority() {
        tree.d("debug line")
        tree.i("info line")
        val text = written()
        assertFalse(text, text.contains("debug line"))
        assertTrue(text, text.contains("I -: info line"))
    }

    @Test
    fun writeNowAppendsTrace() {
        tree.writeNow(Log.ASSERT, "Crash", "Uncaught in main", IllegalStateException("boom"))
        val text = written()
        assertTrue(text, text.startsWith("2026-12-10T12:03:04.123Z A Crash: Uncaught in main\n"))
        assertTrue(text, text.contains("IllegalStateException: boom"))
    }
}
