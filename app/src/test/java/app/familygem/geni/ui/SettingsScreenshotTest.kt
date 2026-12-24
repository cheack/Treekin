package app.familygem.geni.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.familygem.geni.AppearanceMode
import app.familygem.geni.settings.AboutActions
import app.familygem.geni.settings.AboutScreen
import app.familygem.geni.settings.AboutState
import app.familygem.geni.settings.SettingsActions
import app.familygem.geni.settings.SettingsScreen
import app.familygem.geni.settings.SettingsState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The production Settings and About screens with fixed state, in the four looks. There is no artboard for either: the layout is the Account
 * page's (16 dp gutters, 14 dp between cards, 28 dp corners, 13 sp legal copy), see docs/superpowers/plans/settings-parity/README.md.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w390dp-h900dp-notnight-xhdpi")
class SettingsScreenshotTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val settings = SettingsState().apply {
        autoSave = true
        reminderTime = "12:00 PM"
        alarmsNeeded = true
        appearance = AppearanceMode.GENI_LIGHT
        wallpaperAvailable = true
        language = "System language"
        errorReportsAvailable = true
        errorReports = true
    }

    private val noSettingsActions = object : SettingsActions {
        override fun back() {}
        override fun setAutoSave(on: Boolean) {}
        override fun setBirthdayReminders(on: Boolean) {}
        override fun chooseReminderTime() {}
        override fun allowAlarms() {}
        override fun backup() {}
        override fun setAppearance(mode: AppearanceMode) {}
        override fun setWallpaperColors(on: Boolean) {}
        override fun chooseLanguage() {}
        override fun setErrorReports(on: Boolean) {}
        override fun about() {}
    }

    private val noAboutActions = object : AboutActions {
        override fun back() {}
        override fun privacy() {}
        override fun terms() {}
        override fun website() {}
        override fun reportProblem() {}
        override fun clearLog() {}
    }

    private fun settings(look: Look) = rule.shoot("settings_screen", look) {
        settings.appearance = if (look.dark) AppearanceMode.GENI_DARK else AppearanceMode.GENI_LIGHT
        SettingsScreen(settings, noSettingsActions)
    }

    private fun about(look: Look) = rule.shoot("about_screen", look) { AboutScreen(AboutState("Version 0.1.0"), noAboutActions) }

    @Test fun settingsLight() = settings(Look.LIGHT)
    @Test @Config(qualifiers = "+night") fun settingsDark() = settings(Look.DARK)
    @Test fun settingsLargeText() = settings(Look.LARGE_TEXT)
    @Test @Config(qualifiers = "+ar-ldrtl") fun settingsRtl() = settings(Look.RTL)

    @Test fun aboutLight() = about(Look.LIGHT)
    @Test @Config(qualifiers = "+night") fun aboutDark() = about(Look.DARK)
    @Test fun aboutLargeText() = about(Look.LARGE_TEXT)
    @Test @Config(qualifiers = "+ar-ldrtl") fun aboutRtl() = about(Look.RTL)
}
