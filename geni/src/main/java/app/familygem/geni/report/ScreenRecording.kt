package app.familygem.geni.report

import android.app.ActivityManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import io.sentry.ScreenshotStrategyType
import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.SentryOptions
import io.sentry.SentryReplayOptions
import io.sentry.protocol.SentryId
import io.sentry.util.TracingUtils

/**
 * The short recording of the screens before an error (Sentry Session Replay) that goes with an error report; Android 10 and later:
 * on Android 9 the system cannot copy the redrawn screen (PixelCopy fails, also with a real graphics card), so nothing would ever be recorded.
 * The last 30 seconds are kept on the device and leave it only with an error: sessions without errors are never sent.
 * Texts and pictures are not in it: the canvas strategy redraws the screen without them, only blocks in their place. The other strategy
 * looks for views to cover, and one it does not know would be sent as it is, so do not change it: the screens show living people.
 */
internal object ScreenRecording {

    /** How long the recording goes on after an error that did not end the app; Sentry alone would send up to an hour. */
    private const val AFTER_ERROR = 10_000L

    private val main by lazy { Handler(Looper.getMainLooper()) }

    /** True once an error that did not end the app was sent with a recording: one per run, to stay within the free plan. */
    private var sent = false

    /** How many recordings may still go today; none before [configure]. */
    private var limit: DailyLimit? = null

    /** The secret screens open now. */
    private var secrets = 0

    fun configure(all: SentryOptions, limit: DailyLimit, android: Int = Build.VERSION.SDK_INT) {
        this.limit = limit
        val options = all.sessionReplay
        options.onErrorSampleRate = if (android >= Build.VERSION_CODES.Q) 1.0 else null
        options.sessionSampleRate = null
        options.screenshotStrategy = ScreenshotStrategyType.CANVAS
        options.quality = SentryReplayOptions.SentryReplayQuality.LOW
        options.setBeforeErrorSampling { event, _ -> wanted(event).also { if (it) link(all.replayController.replayId) } }
    }

    /** True if [event] goes with a recording: every crash, and the first other error of a run, while [limit] allows it. */
    @Synchronized
    internal fun wanted(event: SentryEvent): Boolean {
        if (!event.isCrashed && sent) return false
        if (limit?.recording() != true) return false
        if (event.isCrashed) return true
        sent = true
        main.postDelayed(::restart, AFTER_ERROR)
        return true
    }

    /** Ties the error being sent to [recording]; without this only the first error of a run gets its own. */
    private fun link(recording: SentryId) = Sentry.configureScope { it.propagationContext.baggage.forceSetReplayId(recording) }

    /** Ends the recording being sent and goes back to keeping only the last seconds, for a crash that may still come. */
    private fun restart() {
        if (!Sentry.isEnabled()) return
        Sentry.replay().stop()
        TracingUtils.startNewTrace(Sentry.getCurrentScopes()) // The old one would tie errors without a recording to the one just ended
        val process = ActivityManager.RunningAppProcessInfo().also(ActivityManager::getMyMemoryState)
        if (process.importance > ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE) return // Sentry starts it when the app is back
        Sentry.replay().startBuffering()
        if (secrets > 0) Sentry.replay().pause() // Starting forgets the pause
    }

    /** A screen with a password opens: nothing of it is recorded, touches included. Call on the main thread, before it is drawn. */
    fun secretOpened() {
        secrets++
        Sentry.replay().pause()
    }

    fun secretClosed() {
        if (--secrets == 0) Sentry.replay().resume()
    }
}
