package app.familygem.geni

import android.content.Context
import android.content.SharedPreferences

/** Local settings of the Geni integration (plain preferences: nothing secret). */
object GeniSettings {

    private const val FILE = "geni_settings"
    private const val UPLOAD_PHOTOS = "upload_photos"
    private const val DAILY_REFRESH = "daily_refresh"
    private const val BIRTHDAY_REMINDERS = "birthday_reminders"
    private const val SYNC_ON_MOBILE = "sync_on_mobile"
    private const val APPEARANCE = "appearance"
    private const val WALLPAPER_COLORS = "wallpaper_colors"
    private const val LAST_EXIT_SEEN = "last_exit_seen"
    private const val LAST_EXIT_LOGGED = "last_exit_logged"
    private const val ERROR_REPORTS_SINCE = "error_reports_since"
    private const val ERROR_REPORTS_ASKED = "error_reports_asked"
    private const val REPORTS_TODAY = "error_reports_today"

    /** The appearance read once per process: the diagram asks for it while drawing every line. */
    @Volatile
    private var appearanceCache: AppearanceMode? = null

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Time of the newest crash or freeze already offered as a report (0: none yet, the app log has just been installed). */
    fun lastExitSeen(context: Context): Long = prefs(context).getLong(LAST_EXIT_SEEN, 0)

    fun setLastExitSeen(context: Context, value: Long) = prefs(context).edit().putLong(LAST_EXIT_SEEN, value).apply()

    /** Time of the newest exit of the app already written to the app log. */
    fun lastExitLogged(context: Context): Long = prefs(context).getLong(LAST_EXIT_LOGGED, 0)

    fun setLastExitLogged(context: Context, value: Long) = prefs(context).edit().putLong(LAST_EXIT_LOGGED, value).apply()

    /** When the user agreed to send errors automatically; 0 (the default) while they did not. Nothing from before that time is sent. */
    fun errorReportsSince(context: Context): Long = prefs(context).getLong(ERROR_REPORTS_SINCE, 0)

    /** True once the user answered the question about automatic error reports, or used the switch in Settings. */
    fun errorReportsAsked(context: Context): Boolean = prefs(context).getBoolean(ERROR_REPORTS_ASKED, false)

    /** Saves the answer: [since] is the time of a yes, 0 a no. */
    fun setErrorReports(context: Context, since: Long) =
        prefs(context).edit().putLong(ERROR_REPORTS_SINCE, since).putBoolean(ERROR_REPORTS_ASKED, true).apply()

    /** What was sent today by the automatic error reports ([app.familygem.geni.report.DailyLimit]). */
    fun reportsToday(context: Context): String = prefs(context).getString(REPORTS_TODAY, null).orEmpty()

    /** Written at once: after a crash the process ends. */
    @android.annotation.SuppressLint("ApplySharedPref")
    fun setReportsToday(context: Context, value: String) {
        prefs(context).edit().putString(REPORTS_TODAY, value).commit()
    }

    /** True (the default) to send new photos of Geni people to Geni. */
    fun uploadPhotos(context: Context): Boolean = prefs(context).getBoolean(UPLOAD_PHOTOS, true)

    fun setUploadPhotos(context: Context, value: Boolean) = prefs(context).edit().putBoolean(UPLOAD_PHOTOS, value).apply()

    /** True to let the background refresh use mobile data too; false (the default) keeps it to unmetered networks (Wi-Fi). */
    fun syncOnMobile(context: Context): Boolean = prefs(context).getBoolean(SYNC_ON_MOBILE, false)

    fun setSyncOnMobile(context: Context, value: Boolean) = prefs(context).edit().putBoolean(SYNC_ON_MOBILE, value).apply()

    /** True (the default) to get birthday notifications. */
    fun birthdayReminders(context: Context): Boolean = prefs(context).getBoolean(BIRTHDAY_REMINDERS, true)

    fun setBirthdayReminders(context: Context, value: Boolean) = prefs(context).edit().putBoolean(BIRTHDAY_REMINDERS, value).apply()

    /** True (the default) to reload people in the background once a day on an unmetered network. */
    fun dailyRefresh(context: Context): Boolean = prefs(context).getBoolean(DAILY_REFRESH, true)

    fun setDailyRefresh(context: Context, value: Boolean) = prefs(context).edit().putBoolean(DAILY_REFRESH, value).apply()

    /** The chosen appearance; [AppearanceMode.DEFAULT] (Geni Light) until the user picks another one. */
    fun appearance(context: Context): AppearanceMode =
        appearanceCache ?: AppearanceMode.fromStored(prefs(context).getString(APPEARANCE, null)).also { appearanceCache = it }

    /** The raw stored appearance (`geni_light`, `geni_dark`, the retired `original`) for the Compose theme, which reads `original` as System. */
    fun storedAppearance(context: Context): String? = prefs(context).getString(APPEARANCE, null)

    /** True to take the Compose colors from the wallpaper on Android 12 and above; the brand colors otherwise (default). */
    fun wallpaperColors(context: Context): Boolean = prefs(context).getBoolean(WALLPAPER_COLORS, false)

    fun setWallpaperColors(context: Context, value: Boolean) = prefs(context).edit().putBoolean(WALLPAPER_COLORS, value).apply()

    /**
     * Calls [listener] with the new value whenever the wallpaper colors option changes, on the main thread, until the returned function
     * is called. The returned function holds the preference listener: the preferences keep only a weak reference to it.
     */
    fun observeWallpaperColors(context: Context, listener: (Boolean) -> Unit): () -> Unit {
        val prefs = prefs(context)
        val watcher = SharedPreferences.OnSharedPreferenceChangeListener { changed, key ->
            if (key == WALLPAPER_COLORS) listener(changed.getBoolean(WALLPAPER_COLORS, false))
        }
        prefs.registerOnSharedPreferenceChangeListener(watcher)
        return { prefs.unregisterOnSharedPreferenceChangeListener(watcher) }
    }

    fun setAppearance(context: Context, mode: AppearanceMode) {
        appearanceCache = mode
        prefs(context).edit().putString(APPEARANCE, mode.stored).apply()
    }
}
