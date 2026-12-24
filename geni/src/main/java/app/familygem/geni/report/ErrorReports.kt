package app.familygem.geni.report

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat
import app.familygem.geni.BuildConfig
import app.familygem.geni.GeniSettings
import app.familygem.geni.api.GeniAccountMismatchException
import app.familygem.geni.api.GeniApiException
import app.familygem.geni.api.GeniAuthRequiredException
import app.familygem.geni.api.GeniSessionChangedException
import app.familygem.geni.log.ErrorTree
import app.familygem.geni.sync.AccountMismatchException
import app.familygem.geni.sync.JobKind
import app.familygem.geni.sync.Outcome
import io.sentry.Breadcrumb
import io.sentry.Sentry
import io.sentry.SentryBaseEvent
import io.sentry.SentryEvent
import io.sentry.SentryLevel
import io.sentry.android.core.SentryAndroid
import io.sentry.android.core.SentryAndroidOptions
import io.sentry.protocol.Message
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import java.io.EOFException
import java.io.File
import java.io.InterruptedIOException
import java.net.ProtocolException
import java.net.SocketException
import java.net.UnknownHostException
import java.util.UUID
import javax.net.ssl.SSLException

/**
 * Error reports sent by themselves to the developer's Sentry project (sentry.io): crashes, freezes, unexpected errors and uploads Geni refused.
 * Off until the user agrees, and never there in a build without `sentryDsn` in geni.properties. Everything sent goes through [clean].
 * The project itself has to be set in Sentry not to keep the IP address nor the place worked out from it (docs/ERROR-REPORTS.md).
 * No tracing, sessions, screenshots, logs or native code: only errors, with a recording of the screens before them that has no texts and
 * pictures ([ScreenRecording]). The libraries are `sentry-android-core` and `sentry-android-replay` (MIT).
 */
object ErrorReports {

    /** The Sentry cache: reports not sent yet. */
    private const val CACHE = "sentry"

    /** What the library may note about the way to an error: screens opened and the app going to the background. */
    private val BREADCRUMBS = setOf("ui.lifecycle", "app.lifecycle", "navigation")

    /** An error that comes back in a loop: each one is made into a report once per run, and not more than this many. [DailyLimit] goes on across restarts. */
    private const val MAX_PER_RUN = 20

    private val sent = HashSet<String>()

    @Volatile
    private var tree: ErrorTree? = null

    /** False in a build without the project address: no switch, no question, nothing sent. */
    val available: Boolean get() = BuildConfig.SENTRY_DSN.isNotEmpty()

    fun isOn(context: Context): Boolean = available && GeniSettings.errorReportsSince(context) > 0

    /** True if a crash or freeze at [time] is sent without asking, so the report dialog need not be offered for it. */
    fun covers(context: Context, time: Long): Boolean = isOn(context) && time >= GeniSettings.errorReportsSince(context)

    /** True until the user answered whether errors may be sent. Debug builds do not ask (Settings has the switch): it would stand in the way of the device tests. */
    fun mustAsk(context: Context): Boolean = available && !BuildConfig.DEBUG && !GeniSettings.errorReportsAsked(context)

    /** The user's answer or the switch in Settings; acts at once. */
    fun set(context: Context, on: Boolean) {
        val app = context.applicationContext
        GeniSettings.setErrorReports(app, if (on) System.currentTimeMillis() else 0)
        Timber.tag("Report").i("Automatic error reports %s", if (on) "on" else "off")
        if (on) start(app) else Thread { stop(app) }.start() // Closing may wait for a report being sent
    }

    /** Starts the reports if the user agreed to them; called by the app log at start. */
    @Synchronized
    fun start(context: Context) {
        if (!isOn(context) || Sentry.isEnabled()) return
        val since = GeniSettings.errorReportsSince(context)
        try {
            SentryAndroid.init(context.applicationContext) { configure(it, context, BuildConfig.SENTRY_DSN, since) }
            if (tree == null) tree = ErrorTree(::caught).also { Timber.plant(it) }
        } catch (e: Exception) {
            Timber.tag("Report").w(e, "Error reports not started")
        }
    }

    /** Stops the reports and drops those not sent yet. */
    @Synchronized
    private fun stop(context: Context) {
        if (isOn(context)) return // Switched on again meanwhile
        tree?.let(Timber::uproot)
        tree = null
        Sentry.close()
        File(context.cacheDir, CACHE).deleteRecursively()
    }

    internal fun configure(options: SentryAndroidOptions, context: Context, dsn: String, since: Long) {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        options.dsn = dsn
        options.cacheDirPath = File(context.cacheDir, CACHE).path
        options.release = "${context.packageName}@${info.versionName}+${PackageInfoCompat.getLongVersionCode(info)}"
        options.dist = PackageInfoCompat.getLongVersionCode(info).toString()
        options.environment = if (BuildConfig.DEBUG) "debug" else "release"
        options.setTag("commit", BuildConfig.GIT_COMMIT)
        if (!BuildConfig.DEBUG) options.proguardUuid = mappingId(info.versionName.orEmpty(), BuildConfig.GIT_COMMIT)
        options.addInAppInclude("app.familygem")
        // Nothing about the person or the network
        options.isSendDefaultPii = false
        options.dataCollection.setUserInfo(false)
        options.isAttachServerName = false
        options.isSendModules = false
        options.isSendClientReports = false
        options.isEnableAutoSessionTracking = false
        options.isAttachScreenshot = false
        options.isAttachViewHierarchy = false
        options.isAttachAnrThreadDump = false
        options.isEnableRootCheck = false
        // Only errors: no measuring of the app
        options.tracesSampleRate = null
        options.isEnableAutoActivityLifecycleTracing = false
        options.isEnablePerformanceV2 = false
        options.isEnableFramesTracking = false
        options.isEnableNdk = false
        // Freezes: a watchdog below Android 11, the exit reasons from it on
        options.isAnrEnabled = true
        options.isReportHistoricalAnrs = false
        // The way to the error: screens only
        options.maxBreadcrumbs = 30
        options.isEnableActivityLifecycleBreadcrumbs = true
        options.isEnableAppLifecycleBreadcrumbs = true
        options.isEnableSystemEventBreadcrumbs = false
        options.isEnableAppComponentBreadcrumbs = false
        options.isEnableNetworkEventBreadcrumbs = false
        options.isEnableUserInteractionBreadcrumbs = false
        options.setBeforeBreadcrumb { crumb, _ -> clean(crumb) }
        val limit = DailyLimit(PackageInfoCompat.getLongVersionCode(info), { System.currentTimeMillis() / 86_400_000 },
            { GeniSettings.reportsToday(context) }, { GeniSettings.setReportsToday(context, it) })
        options.setBeforeSend { event, _ -> clean(event, since)?.takeIf(limit::event) }
        ScreenRecording.configure(options, limit)
        options.setBeforeSendReplay { event, _ -> event.also(::cleanCommon) }
    }

    /** The ID that joins a release build with its R8 mapping; `uploadReleaseMapping` in app/geni.gradle makes the same one. */
    internal fun mappingId(version: String, commit: String): String = UUID.nameUUIDFromBytes("treekin-$version-$commit".toByteArray()).toString()

    /** [event] with nothing in it that tells about a person; null (not sent) if it is from before the user agreed. */
    internal fun clean(event: SentryEvent, since: Long): SentryEvent? {
        if (event.timestamp?.let { it.time < since } == true) return null
        val answers = ErrorText.geniAnswers(event.throwable)
        event.exceptions?.forEach { exception ->
            exception.value = exception.value?.let { text ->
                val code = answers.entries.firstOrNull { it.key in text }?.value
                if (code != null) "HTTP $code" else ErrorText.clean(text)
            }
        }
        event.message?.let { message ->
            val text = ErrorText.clean(message.formatted ?: message.message ?: "")
            event.message = Message().apply { formatted = text }
        }
        cleanCommon(event)
        return event
    }

    /** What errors and recordings have in common: the device and the way to the error. */
    internal fun cleanCommon(event: SentryBaseEvent) {
        event.contexts.device?.apply {
            name = null // Often the owner's name
            timezone = null
            bootTime = null
        }
        event.serverName = null
        event.request = null
        event.breadcrumbs = event.breadcrumbs?.mapNotNull(::clean)
    }

    /** Only the known notes about screens, and of their details only the screen and its state. */
    internal fun clean(crumb: Breadcrumb): Breadcrumb? {
        if (crumb.category !in BREADCRUMBS) return null
        crumb.message = null
        crumb.data.keys.filter { it != "screen" && it != "state" }.forEach(crumb::removeData)
        return crumb
    }

    /** An upload that failed for good: what kind of change and why, without the person or the text of Geni's answer. */
    fun uploadFailed(kind: JobKind, outcome: Outcome.Failed) {
        if (!Sentry.isEnabled()) return
        val why = outcome.geniCode?.let { "HTTP $it" } ?: ErrorText.failure(outcome.message)
        val text = "Upload failed: $kind, $why"
        if (!firstTime(text)) return
        Sentry.captureEvent(SentryEvent().apply {
            level = SentryLevel.ERROR
            logger = "GeniSync"
            message = Message().apply { formatted = text }
            fingerprints = listOf("upload", kind.name, why)
        })
    }

    /** True if [error] is a fault to know about: not the network, not a login that ended, not work that was cancelled. */
    internal fun isFault(error: Throwable): Boolean = generateSequence(error) { it.cause }.take(10).none {
        when (it) {
            is CancellationException, is GeniAuthRequiredException, is GeniSessionChangedException, is GeniAccountMismatchException, is AccountMismatchException -> true
            is UnknownHostException, is SocketException, is InterruptedIOException, is SSLException, is ProtocolException, is EOFException -> true
            is GeniApiException -> it.code >= 500 || it.code == 429 || it.code == 408
            else -> false
        }
    }

    private fun firstTime(key: String): Boolean = synchronized(sent) { sent.size < MAX_PER_RUN && sent.add(key) }

    /** Sends an error the app caught and logged, with what it was doing. */
    private fun caught(tag: String?, message: String, error: Throwable) {
        if (!isFault(error)) return
        val doing = ErrorText.clean(message)
        if (!firstTime("$tag $doing ${error.javaClass.name}")) return
        Sentry.captureEvent(SentryEvent(error).apply {
            level = SentryLevel.ERROR
            logger = tag
            this.message = Message().apply { formatted = doing }
        })
    }
}
