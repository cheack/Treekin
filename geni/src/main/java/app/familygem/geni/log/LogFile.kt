package app.familygem.geni.log

import java.io.File
import java.io.FileOutputStream

/**
 * The app log on disk: `app.log`, and `app.1.log` with the lines before the last rotation, so at most about 2 × [maxBytes].
 * At rotation the lines older than [keepMillis] are dropped. Writing never throws: a log that cannot be written is skipped,
 * and its own failure is not logged (that could loop).
 */
class LogFile(
    private val dir: File,
    private val maxBytes: Long = 1_000_000,
    private val keepMillis: Long = 14 * 86_400_000L,
    private val now: () -> Long = System::currentTimeMillis
) {
    private val current = File(dir, CURRENT)
    private val previous = File(dir, PREVIOUS)

    /** Writes [text] and a line break, rotating first when the file would pass [maxBytes]. */
    @Synchronized
    fun append(text: String) {
        try {
            if (!dir.isDirectory && !dir.mkdirs()) return
            val bytes = (text + "\n").toByteArray(Charsets.UTF_8)
            if (current.length() > 0 && current.length() + bytes.size > maxBytes) rotate()
            FileOutputStream(current, true).use { it.write(bytes) }
        } catch (_: Exception) {
            // No space, folder removed meanwhile, ...: this line is lost
        }
    }

    /** The log files that exist, older first. */
    @Synchronized
    fun files(): List<File> = listOf(previous, current).filter { it.isFile }

    @Synchronized
    fun clear() {
        previous.delete()
        current.delete()
    }

    /** Moves the recent lines of `app.log` to `app.1.log`, replacing it. */
    private fun rotate() {
        val oldest = now() - keepMillis
        var keep = true // Lines before the first timestamp are kept
        val kept = current.readLines(Charsets.UTF_8).filter { line ->
            LogTime.of(line)?.let { keep = it >= oldest }
            keep
        }
        previous.writeText(if (kept.isEmpty()) "" else kept.joinToString("\n", postfix = "\n"), Charsets.UTF_8)
        current.delete()
    }

    companion object {
        const val CURRENT = "app.log"
        const val PREVIOUS = "app.1.log"
    }
}
