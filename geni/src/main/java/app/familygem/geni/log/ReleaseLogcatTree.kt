package app.familygem.geni.log

import android.util.Log
import timber.log.Timber

/** Logcat of release builds: warnings and errors only, redacted like the app log (any computer on adb can read logcat). */
class ReleaseLogcatTree : Timber.DebugTree() {

    override fun isLoggable(tag: String?, priority: Int) = priority >= Log.WARN

    // Timber has already appended the stack trace of t to the message
    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) = super.log(priority, tag, Redactor.redact(message), t)
}
