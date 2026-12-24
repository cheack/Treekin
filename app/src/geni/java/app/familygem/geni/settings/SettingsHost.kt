package app.familygem.geni.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.familygem.AboutActivity
import app.familygem.BuildConfig
import app.familygem.Global
import app.familygem.R
import app.familygem.geni.R as GR
import app.familygem.geni.AppearanceMode
import app.familygem.geni.GeniAppearance
import app.familygem.geni.GeniSettings
import app.familygem.geni.home.AccountActions
import app.familygem.geni.log.AppLog
import app.familygem.geni.report.ErrorReports
import app.familygem.geni.report.ReportOffer
import app.familygem.geni.ui.GeniPrivacyPolicy
import app.familygem.geni.ui.GeniTerms
import app.familygem.geni.ui.ScreenHost
import app.familygem.geni.ui.SystemBars

/**
 * Puts the Treekin Settings and About screens into the two upstream activities, which stay the routes to them (the drawer, the trees list
 * and the Account page start them). Both work in a local tree and signed out.
 */
object SettingsHost {

    private fun host(activity: AppCompatActivity, content: @Composable () -> Unit) {
        SystemBars.apply(activity)
        val view = ComposeView(activity)
        activity.setContentView(view)
        ScreenHost.setContent(view, content = content)
    }

    private fun AppCompatActivity.back() = onBackPressedDispatcher.onBackPressed()

    fun settings(activity: AppCompatActivity) {
        val state = SettingsState()
        val backup = LocalBackup(activity) // Registers the folder picker: the activity is being created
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
            state.errorReportsAvailable = ErrorReports.available
            state.errorReports = ErrorReports.isOn(activity)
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
            override fun backup() = backup.start()
            override fun setAppearance(mode: AppearanceMode) = GeniAppearance.choose(activity, mode)

            override fun setWallpaperColors(on: Boolean) {
                GeniSettings.setWallpaperColors(activity, on) // The Compose screens follow it at once
                state.wallpaperColors = on
            }

            override fun chooseLanguage() = AccountActions.chooseLanguage(activity)
            override fun setErrorReports(on: Boolean) {
                ErrorReports.set(activity, on)
                state.errorReports = on
            }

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
                override fun reportProblem() = ReportOffer.show(activity)
                override fun clearLog() {
                    AppLog.clear(activity)
                    Toast.makeText(activity, GR.string.geni_about_log_cleared, Toast.LENGTH_SHORT).show()
                }
            })
        }
    }

    /** Tree view settings: every change is saved as it is made, as the sliders upstream saved when the page paused. */
    fun treeSettings(activity: AppCompatActivity) {
        val state = TreeSettingsState().apply { read(Global.settings.diagram) }
        host(activity) {
            TreeSettingsScreen(state, object : TreeSettingsActions {
                override fun back() = activity.back()
                override fun changed() {
                    state.write(Global.settings.diagram)
                    Global.settings.save()
                    Global.edited = true // The diagram redraws when the Tree comes back
                }
                override fun reset() {
                    state.reset()
                    changed()
                }
            })
        }
    }

    private const val WEBSITE = "www.familygem.app"
}
