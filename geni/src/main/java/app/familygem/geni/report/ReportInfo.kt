package app.familygem.geni.report

import android.content.Context
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import app.familygem.geni.BuildConfig
import app.familygem.geni.Geni
import app.familygem.geni.auth.EncryptedTokenStore
import app.familygem.geni.sync.JobState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** What a problem report tells about the app and the device: no account, no names. Written as `info.txt`. */
data class ReportInfo(
    val appVersion: String,
    val versionCode: Long,
    val buildType: String,
    val gitCommit: String,
    val android: String,
    val api: Int,
    val device: String,
    val language: String,
    val screen: String,
    val geniHost: String,
    val signedIn: Boolean,
    val trees: Int,
    val queued: Int,
    val exitReasons: Boolean
) {
    fun toText(): String = buildString {
        line("appVersion", appVersion)
        line("versionCode", versionCode)
        line("buildType", buildType)
        line("gitCommit", gitCommit)
        line("android", android)
        line("api", api)
        line("device", device)
        line("language", language)
        line("screen", screen)
        line("geniHost", geniHost)
        line("signedIn", signedIn)
        line("trees", trees)
        line("queued", queued)
        line("exitReasons", exitReasons)
    }

    private fun StringBuilder.line(key: String, value: Any) = append(key).append(": ").append(value).append('\n')

    companion object {
        suspend fun collect(context: Context): ReportInfo = withContext(Dispatchers.IO) {
            val app = context.applicationContext
            val pkg = try {
                app.packageManager.getPackageInfo(app.packageName, 0)
            } catch (_: Exception) {
                null
            }
            val store = if (Geni.isConfigured) runCatching { Geni.store(app) }.getOrNull() else null
            val jobs = runCatching { store?.allJobs() }.getOrNull().orEmpty()
            val configuration = app.resources.configuration
            ReportInfo(
                appVersion = pkg?.versionName.orEmpty(),
                versionCode = pkg?.let { PackageInfoCompat.getLongVersionCode(it) } ?: 0,
                buildType = BuildConfig.BUILD_TYPE,
                gitCommit = BuildConfig.GIT_COMMIT,
                android = Build.VERSION.RELEASE.orEmpty(),
                api = Build.VERSION.SDK_INT,
                device = "${Build.MANUFACTURER} ${Build.MODEL}",
                language = Locale.getDefault().toLanguageTag(),
                screen = "${configuration.screenWidthDp}x${configuration.screenHeightDp} dp",
                geniHost = Geni.config.host,
                signedIn = runCatching { EncryptedTokenStore(app).get() != null }.getOrDefault(false),
                trees = runCatching { store?.trees()?.size }.getOrNull() ?: 0,
                queued = jobs.count { it.state == JobState.PENDING || it.state == JobState.SENDING || it.state == JobState.FAILED },
                exitReasons = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
            )
        }
    }
}
