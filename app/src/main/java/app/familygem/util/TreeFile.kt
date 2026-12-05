package app.familygem.util

import androidx.annotation.VisibleForTesting
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Replaces a tree file in one step: the complete new text is written and synced to a staging file next to it,
 * then renamed over the live file. A reader sees the whole old file or the whole new one, never a mix,
 * and a failed attempt leaves the old file untouched. Callers must serialize writes of the same file.
 */
object TreeFile {

    /** Steps of [write] that a test can make fail. */
    @VisibleForTesting
    interface Faults {
        /** Called after the staging file was written and synced, before the rename. */
        fun afterStaged(staging: File) {}
        /** Replaces the rename: returns false (or throws) to fail the replacement. */
        fun rename(staging: File, target: File): Boolean = staging.renameTo(target)
    }

    @VisibleForTesting
    @Volatile
    var faults: Faults? = null

    fun staging(target: File) = File(target.parentFile, target.name + ".tmp")

    /** @throws IOException if the file could not be replaced; the old [target] is then unchanged and no staging file is left. */
    @Throws(IOException::class)
    fun write(target: File, text: String, beforeCommit: () -> Unit = {}) {
        val staging = staging(target)
        var committed = false
        try {
            FileOutputStream(staging).use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
                out.fd.sync()
            }
            faults?.afterStaged(staging)
            beforeCommit() // Cancellation point: throws to stop before the live file changes
            val renamed = faults?.rename(staging, target) ?: staging.renameTo(target)
            if (!renamed) throw IOException("Could not replace ${target.name}")
            committed = true
        } finally {
            if (!committed) staging.delete()
        }
    }
}
