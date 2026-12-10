package app.familygem.geni.log

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Geni code logs through Timber, so its lines reach the app log; android.util.Log would only reach logcat. */
class NoPlainLogTest {

    @Test
    fun geniCodeUsesTimber() {
        // The working folder of the unit tests is the geni module
        val roots = listOf(File("src/main/java"), File("../app/src/geni/java"))
        roots.forEach { assertTrue("Missing ${it.absolutePath}", it.isDirectory) }
        val plain = Regex("android\\.util\\.Log\\b(?!\\.(VERBOSE|DEBUG|INFO|WARN|ERROR|ASSERT)\\b)")
        val offenders = roots.flatMap { root -> root.walk().filter { it.extension == "kt" && plain.containsMatchIn(it.readText()) && !it.isLogConstantsOnly() }.toList() }
            .map { it.path }
        assertTrue("Use Timber instead of android.util.Log in:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    /** The log package itself imports Log only for its priority constants. */
    private fun File.isLogConstantsOnly() = path.replace('\\', '/').contains("/geni/log/") && !Regex("\\bLog\\.[a-z]+\\(").containsMatchIn(readText())
}
