package app.familygem.geni.log

import android.util.Log
import timber.log.Timber

/** Hands to [onError] what the app logs as an error together with its exception: the places that catch the unexpected. */
class ErrorTree(private val onError: (tag: String?, message: String, error: Throwable) -> Unit) : Timber.Tree() {

    override fun isLoggable(tag: String?, priority: Int) = priority >= Log.ERROR

    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        if (t != null) onError(tag, message.lineSequence().first(), t) // Timber adds the stack trace below the message
    }
}
