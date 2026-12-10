package app.familygem.geni.log

import android.util.Log
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.Executor

class CrashRecorderTest {

    private val root: File = Files.createTempDirectory("crash").toFile()
    private val dir = File(root, "logs")
    private val marker = File(dir, "crash.pending")
    private val tree = FileLogTree(LogFile(dir), Log.INFO, Executor { it.run() }) { 1_000L }

    @After
    fun cleanUp() {
        root.deleteRecursively()
    }

    @Test
    fun writesBeforeChaining() {
        var chained = false
        val next = Thread.UncaughtExceptionHandler { _, _ ->
            assertTrue(File(dir, "app.log").readText().contains("A Crash: Uncaught in main"))
            assertTrue(marker.exists())
            chained = true
        }
        CrashRecorder(tree, marker, { 5_000L }, next).uncaughtException(Thread.currentThread().apply { name = "main" }, IllegalStateException("boom"))
        assertTrue(chained)
    }

    @Test
    fun chainsEvenIfWritingFails() {
        root.deleteRecursively()
        root.writeText("not a folder") // Neither the log nor the marker can be written
        val error = IllegalStateException("boom")
        var got: Throwable? = null
        CrashRecorder(tree, marker, { 5_000L }) { _, e -> got = e }.uncaughtException(Thread.currentThread(), error)
        assertSame(error, got)
        root.delete()
    }

    @Test
    fun markerHoldsTimeAndRedactedSummary() {
        CrashRecorder(tree, marker, { 5_000L }) { _, _ -> }.uncaughtException(Thread.currentThread(), IllegalStateException("token access_token=s3 bad"))
        val lines = marker.readLines()
        assertEquals("5000", lines[0])
        assertEquals("java.lang.IllegalStateException: token access_token=[removed] bad", lines[1])
        assertFalse(marker.readText().contains("s3"))
        assertEquals(5_000L to "java.lang.IllegalStateException: token access_token=[removed] bad", CrashRecorder.readMarker(marker))
    }

    @Test
    fun noNextIsFine() {
        CrashRecorder(tree, marker, { 5_000L }, null).uncaughtException(Thread.currentThread(), RuntimeException("x"))
        assertTrue(marker.exists())
    }
}
