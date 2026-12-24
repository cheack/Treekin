package app.familygem.geni.log

import android.app.Application
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import app.familygem.geni.BuildConfig
import app.familygem.geni.report.ErrorReports
import app.familygem.geni.report.ReportOffer
import timber.log.Timber
import java.io.File

/**
 * The app log: installed once from the Application (GENI-HOOK in Global.onCreate). Plants the file tree and logcat (only warnings and errors in release builds),
 * records crashes and logs the screens. The log stays on the device; it leaves only in a report the user sends.
 * Errors alone go to the developer by themselves if the user agreed ([ErrorReports]).
 */
object AppLog {

    const val CRASH_MARKER = "crash.pending"

    @Volatile
    private var file: LogFile? = null

    fun dir(context: Context) = File(context.filesDir, "logs")

    @Synchronized
    fun install(app: Application) {
        if (file != null) return
        val logFile = LogFile(dir(app)).also { file = it }
        Timber.plant(if (BuildConfig.DEBUG) Timber.DebugTree() else ReleaseLogcatTree())
        val tree = FileLogTree(logFile, if (BuildConfig.DEBUG) Log.DEBUG else Log.INFO)
        Timber.plant(tree)
        ErrorReports.start(app) // Before the recorder: a crash is written to the log first, then sent
        // Wraps the handler set before (upstream's, which skips loading the tree at the next start)
        Thread.setDefaultUncaughtExceptionHandler(
            CrashRecorder(tree, File(dir(app), CRASH_MARKER), System::currentTimeMillis, Thread.getDefaultUncaughtExceptionHandler()))
        app.registerActivityLifecycleCallbacks(Breadcrumbs())
        app.registerActivityLifecycleCallbacks(ReportOffer.afterCrash())
        Timber.tag("AppLog").i("Start %s API %d", version(app), Build.VERSION.SDK_INT)
    }

    /** The log files, older first. */
    fun files(context: Context): List<File> = logFile(context).files()

    fun clear(context: Context) {
        logFile(context).clear()
        Timber.tag("AppLog").i("Log cleared")
    }

    private fun logFile(context: Context) = file ?: LogFile(dir(context))

    /** `0.1.0 (30)`; empty when the package cannot be read. */
    fun version(context: Context): String = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        "${info.versionName} (${PackageInfoCompat.getLongVersionCode(info)})"
    } catch (_: Exception) {
        ""
    }
}
