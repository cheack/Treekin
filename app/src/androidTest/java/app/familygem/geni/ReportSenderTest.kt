package app.familygem.geni

import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.geni.report.ReportBuilder
import app.familygem.geni.report.ReportInfo
import app.familygem.geni.report.ReportSender
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipInputStream

class ReportSenderTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir = File(context.getExternalFilesDir("reports"), "test")

    @After
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun zip(): Pair<File, ReportInfo> {
        val info = runBlocking { ReportInfo.collect(context) }
        return ReportBuilder(dir).build(info, emptyList(), "logcat line", null, "IllegalStateException: test") to info
    }

    @Test
    fun emailIntentHasReadableZip() {
        val (zip, info) = zip()
        val intent = ReportSender.emailIntent(context, zip, info)
        assertEquals(Intent.ACTION_SEND, intent.action)
        @Suppress("DEPRECATION") val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)!!
        assertEquals("content", uri.scheme)
        assertEquals(context.packageName + ".provider", uri.authority)
        val names = ZipInputStream(context.contentResolver.openInputStream(uri)).use { stream ->
            generateSequence { stream.nextEntry?.name }.toList()
        }
        assertEquals(listOf("info.txt", "logcat.txt", "crash.txt"), names)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun noEmailAppShowsMessage() {
        val (zip, info) = zip()
        val refusing = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent?) = throw ActivityNotFoundException("none")
        }
        var sent = true
        InstrumentationRegistry.getInstrumentation().runOnMainSync { // The toast needs a looper
            assertTrue(Looper.myLooper() != null)
            sent = ReportSender.email(refusing, zip, info)
        }
        assertFalse(sent)
    }
}
