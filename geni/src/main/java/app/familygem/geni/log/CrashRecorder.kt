package app.familygem.geni.log

import android.util.Log
import java.io.File

/**
 * Writes an uncaught exception to the app log, on the crashing thread, and leaves a marker so the next start can offer a report;
 * then hands the exception to [next] (upstream's handler, then Android's). Each step may fail without stopping the next one.
 * Marker: the crash time in milliseconds on the first line, the redacted first line of the trace on the second.
 */
class CrashRecorder(
    private val tree: FileLogTree,
    private val markerFile: File,
    private val now: () -> Long,
    private val next: Thread.UncaughtExceptionHandler?
) : Thread.UncaughtExceptionHandler {

    override fun uncaughtException(thread: Thread, error: Throwable) {
        try {
            tree.writeNow(Log.ASSERT, "Crash", "Uncaught in ${thread.name}", error)
        } catch (_: Throwable) {
        }
        try {
            val summary = Redactor.redact(error).lineSequence().first()
            markerFile.parentFile?.mkdirs()
            markerFile.writeText("${now()}\n$summary\n")
        } catch (_: Throwable) {
        }
        next?.uncaughtException(thread, error)
    }

    companion object {
        /** Time and summary of the crash in [marker], or null when there is none or it cannot be read. */
        fun readMarker(marker: File): Pair<Long, String>? = try {
            if (!marker.isFile) null
            else marker.readLines().let { lines -> lines.firstOrNull()?.trim()?.toLongOrNull()?.let { it to lines.getOrElse(1) { "" } } }
        } catch (_: Exception) {
            null
        }
    }
}
