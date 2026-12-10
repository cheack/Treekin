package app.familygem.geni.report

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import app.familygem.geni.BuildConfig
import app.familygem.geni.R
import timber.log.Timber
import java.io.File

/** The two ways a report leaves the phone, both started by the user: an email with the zip, or a GitHub issue. */
object ReportSender {

    /** The email route exists only in builds that carry the developer's address (credential.properties `reportEmail`). */
    fun canEmail(): Boolean = BuildConfig.REPORT_EMAIL.isNotBlank()

    /** The email with [zip] attached; the attachment is readable by the app that takes it. */
    fun emailIntent(context: Context, zip: File, info: ReportInfo): Intent {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".provider", zip)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_EMAIL, arrayOf(BuildConfig.REPORT_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, ReportLinks.emailSubject(info))
            putExtra(Intent.EXTRA_TEXT, context.getString(R.string.geni_report_email_body))
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(zip.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /**
     * Opens the share sheet for an email with [zip] attached. False when it cannot be opened (a message is shown);
     * with no email app Android's own sheet says so.
     */
    fun email(context: Context, zip: File, info: ReportInfo): Boolean = try {
        val chooser = Intent.createChooser(emailIntent(context, zip, info), null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
        Timber.tag("Report").i("Report %s handed to email", zip.name)
        true
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.geni_report_no_email_app, Toast.LENGTH_LONG).show()
        false
    }

    /**
     * Copies [zip] where the user can pick it to attach to the issue: Downloads from Android 10, else it stays in the app's folder
     * on the shared storage. Returns the place to name to the user, or null when the copy failed. Call it off the main thread.
     */
    fun saveToDownloads(context: Context, zip: File): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return zip.absolutePath
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, zip.name)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val resolver = context.contentResolver
            val target = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
            try {
                resolver.openOutputStream(target)?.use { out -> zip.inputStream().use { it.copyTo(out) } } ?: throw java.io.IOException("No stream")
            } catch (e: Exception) {
                resolver.delete(target, null, null) // No empty file left in Downloads
                throw e
            }
            Timber.tag("Report").i("Report %s saved to Downloads", zip.name)
            "${Environment.DIRECTORY_DOWNLOADS}/${zip.name}"
        } catch (e: Exception) {
            Timber.tag("Report").w(e, "Report not saved to Downloads")
            null
        }
    }

    /** Opens the issue form with the facts filled in. False when no browser can open it (a message is shown). */
    fun openGithub(activity: Activity, info: ReportInfo, error: String?): Boolean = try {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ReportLinks.githubIssue(info, error))))
        Timber.tag("Report").i("GitHub issue form opened")
        true
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(activity, R.string.geni_report_no_browser, Toast.LENGTH_LONG).show()
        false
    }
}
