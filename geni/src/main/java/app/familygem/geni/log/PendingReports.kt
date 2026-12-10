package app.familygem.geni.log

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import app.familygem.geni.GeniSettings
import timber.log.Timber
import java.io.File
import kotlin.math.abs

/** How the app ended in an earlier run, from Android's exit reasons. */
data class ExitEntry(val timestamp: Long, val kind: Kind, val description: String?) {
    enum class Kind { CRASH, NATIVE_CRASH, ANR, LOW_MEMORY }
}

/** A crash or freeze of an earlier run not offered as a report yet. */
data class PendingReport(val timestamp: Long, val kind: ExitEntry.Kind, val summary: String?, val anrTrace: String?)

/**
 * Finds the crash or freeze to offer as a report at start: the crash marker left by [CrashRecorder] and, from Android 11,
 * the exit reasons Android keeps (they also tell freezes and native crashes). One offer per event: [settle] marks it seen.
 */
object PendingReports {

    /** A marker and a crash exit this close are the same crash. */
    private const val SAME_CRASH_MILLIS = 10_000L

    private const val MAX_TRACE_BYTES = 256 * 1024

    fun select(entries: List<ExitEntry>, marker: Pair<Long, String>?, lastSeen: Long): PendingReport? {
        val newest = entries.filter { it.timestamp > lastSeen && it.kind != ExitEntry.Kind.LOW_MEMORY }.maxByOrNull { it.timestamp }
        val crash = marker?.takeIf { it.first > lastSeen }
        if (crash == null) return newest?.let { PendingReport(it.timestamp, it.kind, it.description, null) }
        // The exit that matches the marker; any crash exit up to it is the same event or older, so it is settled with it
        val same = entries.filter { it.kind == ExitEntry.Kind.CRASH && abs(it.timestamp - crash.first) <= SAME_CRASH_MILLIS }.maxByOrNull { it.timestamp }
        val crashTime = maxOf(crash.first, same?.timestamp ?: 0)
        return if (newest != null && newest.timestamp > crashTime) PendingReport(newest.timestamp, newest.kind, newest.description, null)
        else PendingReport(crashTime, ExitEntry.Kind.CRASH, crash.second, null)
    }

    /** The report to offer now, or null. Reads files and system services: call it off the main thread. */
    fun read(context: Context): PendingReport? {
        val marker = CrashRecorder.readMarker(markerFile(context))
        val exits = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) exits(context) else emptyList()
        val entries = exits.mapNotNull { info -> kindOf(info.reason)?.let { ExitEntry(info.timestamp, it, info.description?.let(Redactor::redact)) } }
        logExits(context, entries)
        var lastSeen = GeniSettings.lastExitSeen(context)
        if (lastSeen == 0L) {
            // First start with the app log: crashes from before it are not offered
            lastSeen = entries.maxOfOrNull { it.timestamp } ?: 1
            GeniSettings.setLastExitSeen(context, lastSeen)
        }
        val report = select(entries, marker, lastSeen) ?: return null
        if (report.kind != ExitEntry.Kind.ANR || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return report
        val trace = exits.firstOrNull { it.timestamp == report.timestamp && it.reason == ApplicationExitInfo.REASON_ANR }?.let(::traceOf)
        return report.copy(anrTrace = trace)
    }

    /** Marks [report] and everything before it as offered. */
    fun settle(context: Context, report: PendingReport) {
        GeniSettings.setLastExitSeen(context, maxOf(GeniSettings.lastExitSeen(context), report.timestamp))
        markerFile(context).delete()
    }

    private fun markerFile(context: Context) = File(AppLog.dir(context), AppLog.CRASH_MARKER)

    /** Writes each exit not logged yet, so the log shows how earlier runs ended (also low memory, which gives no report). */
    private fun logExits(context: Context, entries: List<ExitEntry>) {
        val logged = GeniSettings.lastExitLogged(context)
        val fresh = entries.filter { it.timestamp > logged }.sortedBy { it.timestamp }
        if (fresh.isEmpty()) return
        if (logged > 0) fresh.forEach { Timber.tag("Exit").w("%s at %s: %s", it.kind, LogTime.format(it.timestamp), it.description.orEmpty()) }
        GeniSettings.setLastExitLogged(context, fresh.last().timestamp)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun exits(context: Context): List<ApplicationExitInfo> = try {
        context.getSystemService(ActivityManager::class.java)?.getHistoricalProcessExitReasons(context.packageName, 0, 5).orEmpty()
    } catch (e: Exception) {
        Timber.tag("Exit").w(e, "Exit reasons not read")
        emptyList()
    }

    private fun kindOf(reason: Int): ExitEntry.Kind? = when (reason) {
        ApplicationExitInfo.REASON_CRASH -> ExitEntry.Kind.CRASH
        ApplicationExitInfo.REASON_CRASH_NATIVE -> ExitEntry.Kind.NATIVE_CRASH
        ApplicationExitInfo.REASON_ANR -> ExitEntry.Kind.ANR
        ApplicationExitInfo.REASON_LOW_MEMORY -> ExitEntry.Kind.LOW_MEMORY
        else -> null
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun traceOf(info: ApplicationExitInfo): String? = try {
        info.traceInputStream?.use { stream ->
            val bytes = stream.readNBytesCompat(MAX_TRACE_BYTES)
            Redactor.redact(String(bytes, Charsets.UTF_8))
        }
    } catch (e: Exception) {
        Timber.tag("Exit").w(e, "Freeze trace not read")
        null
    }

    private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (out.size() < max) {
            val read = read(buffer, 0, minOf(buffer.size, max - out.size()))
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}
