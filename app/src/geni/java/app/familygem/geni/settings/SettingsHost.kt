package app.familygem.geni.settings

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.familygem.AboutActivity
import app.familygem.BackupActivity
import app.familygem.BuildConfig
import app.familygem.Global
import app.familygem.R
import app.familygem.geni.AppearanceMode
import app.familygem.geni.GeniAppearance
import app.familygem.geni.GeniSettings
import app.familygem.geni.home.AccountActions
import app.familygem.geni.ui.GeniPrivacyPolicy
import app.familygem.geni.ui.GeniTerms
import app.familygem.geni.ui.ScreenHost
import app.familygem.geni.ui.theme.TreekinThemeMode

/**
 * Puts the Treekin Settings and About screens into the two upstream activities, which stay the routes to them (the drawer, the trees list
 * and the Account page start them). Both work in a local tree and signed out.
 */
object SettingsHost {

    private fun host(activity: AppCompatActivity, content: @Composable () -> Unit) {
        activity.enableEdgeToEdge()
        // The default slide shows a black strip behind the three-button navigation bar for the whole open animation: fade instead
        activity.window.setWindowAnimations(app.familygem.geni.R.style.Geni_SlideWindow)
        val view = ComposeView(activity)
        activity.setContentView(view)
        ScreenHost.setContent(view, content = content)
        // System bar icons follow the app's own Light or Dark, not only the system's night mode
        val night = (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val dark = TreekinThemeMode.fromStored(GeniSettings.storedAppearance(activity)).isDark(night)
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }

    private fun AppCompatActivity.back() = onBackPressedDispatcher.onBackPressed()

    fun settings(activity: AppCompatActivity) {
        val state = SettingsState()
        fun read() {
            val settings = Global.settings
            state.autoSave = settings.autoSave
            state.birthdayReminders = app.familygem.geni.GeniSettings.birthdayReminders(activity)
            val reminder = AccountActions.reminder(activity)
            state.reminderTime = reminder.time
            state.alarmsNeeded = reminder.needsPermission
            state.appearance = GeniSettings.appearance(activity)
            state.wallpaperAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            state.wallpaperColors = GeniSettings.wallpaperColors(activity)
            state.language = AccountActions.languageName(activity)
        }
        read()
        // The exact alarm page and the system language are left and come back: read again
        activity.lifecycle.addObserver(LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) read() })
        val actions = object : SettingsActions {
            override fun back() = activity.back()

            override fun setAutoSave(on: Boolean) {
                Global.settings.autoSave = on
                Global.settings.save()
                state.autoSave = on
            }

            /** The preference, with alarms scheduled or cancelled for every tree. */
            override fun setBirthdayReminders(on: Boolean) {
                AccountActions.setBirthdayReminders(activity, on)
                state.birthdayReminders = on
            }

            override fun chooseReminderTime() {
                AccountActions.chooseReminderTime(activity) { read() }
            }

            override fun allowAlarms() = AccountActions.allowReminders(activity)
            override fun backup() = activity.startActivity(Intent(activity, BackupActivity::class.java))
            override fun setAppearance(mode: AppearanceMode) = GeniAppearance.choose(activity, mode)

            override fun setWallpaperColors(on: Boolean) {
                GeniSettings.setWallpaperColors(activity, on) // The Compose screens follow it at once
                state.wallpaperColors = on
            }

            override fun chooseLanguage() = AccountActions.chooseLanguage(activity)
            override fun about() = activity.startActivity(Intent(activity, AboutActivity::class.java))
        }
        host(activity) { SettingsScreen(state, actions) }
    }

    fun about(activity: AppCompatActivity) {
        val state = AboutState(activity.getString(R.string.version_name, BuildConfig.VERSION_NAME),
            if (Global.settings.premium) WEBSITE else null)
        host(activity) {
            AboutScreen(state, object : AboutActions {
                override fun back() = activity.back()
                override fun privacy() = GeniPrivacyPolicy.open(activity)
                override fun terms() = GeniTerms.open(activity)
                override fun website() = activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://$WEBSITE")))
            })
        }
    }

    private const val WEBSITE = "www.familygem.app"
}
