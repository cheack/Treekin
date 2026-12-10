package app.familygem.geni.report

import android.os.Process
import app.familygem.geni.log.Redactor
import timber.log.Timber

/** The logcat lines of this process (an app may read its own without a permission): upstream code and Android log there. */
object Logcat {

    private const val MAX_LINES = 2_000

    /** The last lines, redacted; null when logcat cannot be run. Blocks: call it off the main thread. */
    fun snapshot(): String? = try {
        val process = ProcessBuilder("logcat", "-d", "-v", "threadtime", "--pid=${Process.myPid()}").redirectErrorStream(true).start()
        val lines = ArrayDeque<String>(MAX_LINES)
        process.inputStream.bufferedReader().useLines { all ->
            all.forEach { line ->
                if (lines.size == MAX_LINES) lines.removeFirst()
                lines.addLast(line)
            }
        }
        process.waitFor()
        Redactor.redact(lines.joinToString("\n", postfix = "\n"))
    } catch (e: Exception) {
        Timber.tag("Report").w(e, "Logcat not read")
        null
    }
}
