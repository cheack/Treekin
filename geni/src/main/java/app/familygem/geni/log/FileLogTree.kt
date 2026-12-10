package app.familygem.geni.log

import android.util.Log
import timber.log.Timber
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * Timber tree that writes redacted lines to the app [LogFile] on its own thread, so logging never waits for the disk.
 * A line: `2026-12-10T12:03:04.123Z E GeniSync: message`, then the stack trace lines when there is one.
 */
class FileLogTree(
    private val file: LogFile,
    private val minPriority: Int,
    private val executor: Executor = Executors.newSingleThreadExecutor { Thread(it, "AppLog").apply { isDaemon = true } },
    private val now: () -> Long = System::currentTimeMillis
) : Timber.Tree() {

    override fun isLoggable(tag: String?, priority: Int) = priority >= minPriority

    // Timber has already appended the stack trace of t to the message. The time is taken now; redaction runs on the log thread
    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        val time = now()
        executor.execute { file.append(format(time, priority, tag, message, null)) }
    }

    /** Writes on the calling thread: for a crash, when the process may end before the executor runs. */
    fun writeNow(priority: Int, tag: String?, message: String, t: Throwable?) = file.append(format(priority, tag, message, t))

    fun format(priority: Int, tag: String?, message: String, t: Throwable?): String = format(now(), priority, tag, message, t)

    private fun format(time: Long, priority: Int, tag: String?, message: String, t: Throwable?): String {
        val text = if (t == null) message else message + "\n" + t.stackTraceToString()
        return "${LogTime.format(time)} ${letter(priority)} ${tag ?: "-"}: ${Redactor.redact(text).trimEnd()}"
    }

    private fun letter(priority: Int) = when (priority) {
        Log.VERBOSE -> 'V'
        Log.DEBUG -> 'D'
        Log.INFO -> 'I'
        Log.WARN -> 'W'
        Log.ERROR -> 'E'
        else -> 'A'
    }
}
