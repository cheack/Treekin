package app.familygem.geni.report

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.text.method.ScrollingMovementMethod
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.VisibleForTesting
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import app.familygem.geni.R
import app.familygem.geni.log.AppLog
import app.familygem.geni.log.ExitEntry
import app.familygem.geni.log.PendingReport
import app.familygem.geni.log.PendingReports
import app.familygem.geni.log.Redactor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The "Send a problem report" dialog: by email (builds with an address) or as a GitHub issue, with a look at what is sent.
 * After a crash or freeze it is offered once, on the first screen of the next start.
 */
object ReportOffer {

    private const val PREVIEW_LOG_LINES = 200

    /** How long a screen must stay in front before the offer goes on it. */
    private const val SETTLE_MILLIS = 600L

    private val checked = AtomicBoolean(false)
    private val scope = MainScope()

    /** The screen in front (resumed), if any; main thread only. */
    private var front: WeakReference<AppCompatActivity>? = null

    /** A crash or freeze read at start and not shown yet; main thread only. */
    private var waiting: PendingReport? = null

    /** The user still has to say whether errors may be sent automatically; main thread only. */
    private var asking = false
    private var question: AlertDialog? = null

    /** Shows the dialog. [cause]: what went wrong, when the user came from an error; [pending]: the crash or freeze offered. */
    fun show(activity: AppCompatActivity, cause: String? = null, pending: PendingReport? = null) {
        val causeText = cause?.let(Redactor::redact)
        val title = when (pending?.kind) {
            null -> R.string.geni_report_title
            ExitEntry.Kind.ANR -> R.string.geni_report_anr_title
            else -> R.string.geni_report_crash_title
        }
        val see = TextView(activity).apply {
            setText(R.string.geni_report_see)
            setTextColor(themeColor(activity, androidx.appcompat.R.attr.colorAccent)) // As the dialog buttons
            val pad = (activity.resources.displayMetrics.density * 24).toInt()
            setPadding(pad, pad / 2, pad, pad / 2)
            minHeight = (activity.resources.displayMetrics.density * 48).toInt()
            gravity = android.view.Gravity.CENTER_VERTICAL
            setOnClickListener { preview(activity, causeText, pending) }
        }
        val builder = AlertDialog.Builder(activity)
            .setTitle(title)
            .setMessage(R.string.geni_report_text)
            .setView(see)
            .setNegativeButton(R.string.geni_report_not_now, null)
        if (ReportSender.canEmail()) {
            builder.setPositiveButton(R.string.geni_report_email) { _, _ -> send(activity, causeText, pending, github = false) }
            builder.setNeutralButton(R.string.geni_report_github) { _, _ -> send(activity, causeText, pending, github = true) }
        } else builder.setPositiveButton(R.string.geni_report_github) { _, _ -> send(activity, causeText, pending, github = true) }
        // Any answer, Back included, settles the crash: it is offered once
        if (pending != null) builder.setOnDismissListener { PendingReports.settle(activity.applicationContext, pending) }
        builder.show()
        Timber.tag("Report").i("Report offered (%s)", pending?.kind ?: if (causeText != null) "error" else "by the user")
    }

    fun show(activity: AppCompatActivity, cause: Throwable) = show(activity, Redactor.redact(cause).lineSequence().take(3).joinToString("\n"))

    /** Offers a pending crash or freeze on the screen in front after a start; screens that only pass the user on are skipped. */
    fun afterCrash(): Application.ActivityLifecycleCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityResumed(activity: Activity) {
            if (activity !is AppCompatActivity) return
            front = WeakReference(activity)
            if (waiting != null) offerOn(activity) else if (asking) askOn(activity)
            if (!checked.compareAndSet(false, true)) return
            scope.launch {
                val pending = try {
                    withContext(Dispatchers.IO) { PendingReports.read(activity.applicationContext) }
                } catch (e: Exception) {
                    Timber.tag("Report").w(e, "Pending report not read")
                    null
                }
                if (pending != null && pending.kind != ExitEntry.Kind.NATIVE_CRASH && ErrorReports.covers(activity, pending.timestamp)) {
                    PendingReports.settle(activity.applicationContext, pending) // Sent already: nothing to ask
                    return@launch
                }
                asking = pending == null && ErrorReports.mustAsk(activity) // One question at a start
                if (pending == null && !asking) return@launch
                delay(SETTLE_MILLIS) // The launcher passes on to the real first screen at once
                waiting = pending
                front?.get()?.let { if (asking) askOn(it) else offerOn(it) } // Else the next resumed screen takes it
            }
        }

        override fun onActivityPaused(activity: Activity) {
            if (front?.get() === activity) front = null
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) {
            if (question?.ownerActivity === activity) question = question?.run { dismiss(); null } // Rotated: asked again on the new screen
        }
    }

    private fun offerOn(activity: AppCompatActivity) {
        if (activity.isFinishing || !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val pending = waiting ?: return
        waiting = null
        show(activity, pending = pending)
    }

    /** Asks once whether errors may be sent automatically. Only the buttons and Back answer it. */
    private fun askOn(activity: AppCompatActivity) {
        if (activity.isFinishing || question != null || !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        fun answer(on: Boolean) {
            asking = false
            question = null
            ErrorReports.set(activity, on)
        }
        question = AlertDialog.Builder(activity)
            .setTitle(R.string.geni_errors_ask_title)
            .setMessage(R.string.geni_errors_ask_text)
            .setPositiveButton(R.string.geni_errors_ask_yes) { _, _ -> answer(true) }
            .setNegativeButton(R.string.geni_errors_ask_no) { _, _ -> answer(false) }
            .setOnCancelListener { answer(false) }
            .create().apply {
                setOwnerActivity(activity)
                setCanceledOnTouchOutside(false)
                show()
            }
    }

    /** Lets the next resumed screen look for a pending report again (tests). */
    @VisibleForTesting
    fun offerAgainInThisProcess() {
        waiting = null
        checked.set(false)
    }

    private fun send(activity: AppCompatActivity, cause: String?, pending: PendingReport?, github: Boolean) {
        val app = activity.applicationContext
        activity.lifecycleScope.launch {
            try {
                val info = ReportInfo.collect(app)
                val zip = withContext(Dispatchers.IO) { build(activity, info, cause, pending) }
                if (zip == null) return@launch Toast.makeText(app, R.string.geni_report_failed, Toast.LENGTH_LONG).show()
                if (!github) {
                    ReportSender.email(activity, zip, info)
                    return@launch
                }
                val place = withContext(Dispatchers.IO) { ReportSender.saveToDownloads(app, zip) }
                if (place == null) return@launch Toast.makeText(app, R.string.geni_report_failed, Toast.LENGTH_LONG).show()
                if (activity.isFinishing) return@launch
                AlertDialog.Builder(activity)
                    .setMessage(activity.getString(R.string.geni_report_github_hint, place))
                    .setPositiveButton(R.string.geni_report_continue) { _, _ -> ReportSender.openGithub(activity, info, cause ?: pending?.summary) }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag("Report").e(e, "Report not built")
                Toast.makeText(app, R.string.geni_report_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun build(activity: Activity, info: ReportInfo, cause: String?, pending: PendingReport?): File? {
        val dir = activity.getExternalFilesDir("reports") ?: return null
        return ReportBuilder(dir).build(info, AppLog.files(activity), Logcat.snapshot(), pending, cause)
    }

    /** The text of what would be sent: info, the cause and the last lines of the log. */
    private fun preview(activity: AppCompatActivity, cause: String?, pending: PendingReport?) {
        activity.lifecycleScope.launch {
            val text = withContext(Dispatchers.IO) {
                val info = ReportInfo.collect(activity.applicationContext)
                val log = AppLog.files(activity).flatMap { runCatching { it.readLines() }.getOrDefault(emptyList()) }.takeLast(PREVIEW_LOG_LINES)
                buildString {
                    append(info.toText())
                    pending?.let { append("\n").append(it.kind).append(": ").append(it.summary.orEmpty()).append('\n') }
                    cause?.let { append("\n").append(it).append('\n') }
                    append("\n").append(activity.getString(R.string.geni_report_see_log, PREVIEW_LOG_LINES)).append("\n\n")
                    log.forEach { append(it).append('\n') }
                }
            }
            if (activity.isFinishing) return@launch
            val pad = (activity.resources.displayMetrics.density * 20).toInt()
            val body = TextView(activity).apply {
                this.text = text
                setTextIsSelectable(true)
                typeface = android.graphics.Typeface.MONOSPACE
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(pad, pad / 2, pad, pad / 2)
                movementMethod = ScrollingMovementMethod()
            }
            val scroll = ScrollView(activity).apply {
                addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            AlertDialog.Builder(activity).setTitle(R.string.geni_report_see).setView(scroll).setPositiveButton(R.string.geni_close, null).show()
        }
    }

    private fun themeColor(activity: Activity, attr: Int): Int {
        val value = TypedValue()
        activity.theme.resolveAttribute(attr, value, true)
        return value.data
    }
}
