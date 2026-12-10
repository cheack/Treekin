package app.familygem.geni.report

import app.familygem.geni.log.LogTime
import app.familygem.geni.log.PendingReport
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Packs a problem report: `info.txt`, the app log files, the logcat of the process, the freeze trace and what went wrong.
 * Everything put in has already been redacted. Old reports in [dir] are removed first.
 */
class ReportBuilder(private val dir: File, private val now: () -> Long = System::currentTimeMillis) {

    fun build(info: ReportInfo, logs: List<File>, logcat: String?, pending: PendingReport?, cause: String?): File {
        dir.mkdirs()
        val time = now()
        dir.listFiles { file -> file.name.startsWith(PREFIX) && file.name.endsWith(".zip") && time - file.lastModified() > MAX_AGE_MILLIS }
            ?.forEach { it.delete() }
        val zip = File(dir, PREFIX + NAME_TIME.format(Instant.ofEpochMilli(time)) + ".zip")
        ZipOutputStream(zip.outputStream().buffered()).use { out ->
            fun put(name: String, text: String) {
                out.putNextEntry(ZipEntry(name))
                out.write(text.toByteArray(Charsets.UTF_8))
                out.closeEntry()
            }
            put("info.txt", info.toText())
            logs.filter { it.isFile }.forEach { log ->
                out.putNextEntry(ZipEntry(log.name))
                log.inputStream().use { it.copyTo(out) }
                out.closeEntry()
            }
            logcat?.let { put("logcat.txt", it) }
            pending?.anrTrace?.let { put("anr-trace.txt", it) }
            if (pending != null || cause != null) put("crash.txt", buildString {
                pending?.let {
                    append("kind: ").append(it.kind).append('\n')
                    append("time: ").append(LogTime.format(it.timestamp)).append('\n')
                    it.summary?.let { summary -> append("summary: ").append(summary).append('\n') }
                }
                cause?.let { append("cause: ").append(it).append('\n') }
            })
        }
        return zip
    }

    companion object {
        const val PREFIX = "treekin-report-"
        private const val MAX_AGE_MILLIS = 86_400_000L
        private val NAME_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC)
    }
}
