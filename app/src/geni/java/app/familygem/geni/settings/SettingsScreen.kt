package app.familygem.geni.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.familygem.geni.AppearanceMode
import app.familygem.geni.ui.components.SettingsCard
import app.familygem.geni.ui.components.SettingsDivider
import app.familygem.geni.ui.components.SettingsRow
import app.familygem.geni.ui.components.SettingsSegments
import app.familygem.geni.ui.components.SettingsSwitchRow
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.geni.R as GR

/** What the Settings screen shows; read from the app by [SettingsHost] and read again when the screen resumes. */
class SettingsState {
    var autoSave by mutableStateOf(false)
    /** The birthday reminders preference. */
    var birthdayReminders by mutableStateOf(true)
    /** The birthday reminder time as the device shows it. */
    var reminderTime by mutableStateOf("")
    /** The exact alarm permission is missing: the row that opens its system page shows. */
    var alarmsNeeded by mutableStateOf(false)
    var appearance by mutableStateOf(AppearanceMode.GENI_LIGHT)
    /** Dynamic colors exist from Android 12; below it the row is not offered. */
    var wallpaperAvailable by mutableStateOf(false)
    var wallpaperColors by mutableStateOf(false)
    var language by mutableStateOf("")
    /** The build has an address for automatic error reports; without it the row is not offered. */
    var errorReportsAvailable by mutableStateOf(false)
    var errorReports by mutableStateOf(false)
}

/** What the Settings screen asks of its host. */
interface SettingsActions {
    fun back()
    fun setAutoSave(on: Boolean)
    fun setBirthdayReminders(on: Boolean)
    fun chooseReminderTime()
    fun allowAlarms()
    fun backup()
    fun setAppearance(mode: AppearanceMode)
    fun setWallpaperColors(on: Boolean)
    fun chooseLanguage()
    fun setErrorReports(on: Boolean)
    fun about()
}

/**
 * App settings, in the style of the Account page: a title, then cards of rows (16 dp gutters, 14 dp between cards, 28 dp corners).
 * On a wide screen the cards stay in a reading column in the middle. Everything here acts at once; Back only leaves.
 */
@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions) {
    val c = TreekinTheme.colors
    Column(Modifier.fillMaxSize().background(c.background).verticalScroll(rememberScrollState()).safeDrawingPadding().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ScreenTitle(app.familygem.R.string.settings, actions::back)
            SettingsCard {
                SettingsSwitchRow(stringResource(app.familygem.R.string.auto_save), stringResource(GR.string.geni_settings_auto_save_note), state.autoSave, actions::setAutoSave)
            }
            SettingsCard {
                SettingsSwitchRow(stringResource(GR.string.geni_account_reminders), null, state.birthdayReminders, actions::setBirthdayReminders)
                SettingsDivider()
                SettingsRow(stringResource(app.familygem.R.string.notification_time), trailing = { Value(state.reminderTime) }, onClick = actions::chooseReminderTime)
                if (state.alarmsNeeded) {
                    SettingsDivider()
                    SettingsRow(stringResource(GR.string.geni_settings_alarms), stringResource(GR.string.geni_settings_alarms_note), onClick = actions::allowAlarms)
                }
                SettingsDivider()
                SettingsRow(stringResource(app.familygem.R.string.local_backup), stringResource(GR.string.geni_settings_backup_note), onClick = actions::backup)
            }
            SettingsCard {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(GR.string.geni_appearance), color = c.onBackground, style = TreekinTheme.typography.bodyStrong)
                    SettingsSegments(
                        listOf(AppearanceMode.GENI_LIGHT to stringResource(GR.string.geni_appearance_light), AppearanceMode.GENI_DARK to stringResource(GR.string.geni_appearance_dark)),
                        state.appearance, actions::setAppearance)
                }
                if (state.wallpaperAvailable) {
                    SettingsDivider()
                    SettingsSwitchRow(stringResource(GR.string.geni_account_wallpaper), stringResource(GR.string.geni_account_wallpaper_note), state.wallpaperColors, actions::setWallpaperColors)
                }
                SettingsDivider()
                SettingsRow(stringResource(GR.string.geni_account_language), state.language, onClick = actions::chooseLanguage)
                if (state.errorReportsAvailable) {
                    SettingsDivider()
                    SettingsSwitchRow(stringResource(GR.string.geni_errors_switch), stringResource(GR.string.geni_errors_switch_note), state.errorReports, actions::setErrorReports)
                }
                SettingsDivider()
                SettingsRow(stringResource(app.familygem.R.string.about), onClick = actions::about)
            }
        }
    }
}

/** The title row of a standalone screen: the Back button, then the 34 sp title (a heading for TalkBack). */
@Composable
fun ScreenTitle(title: Int, onBack: () -> Unit) {
    val c = TreekinTheme.colors
    Column(Modifier.padding(top = 8.dp)) {
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(GR.string.geni_ui_back), tint = c.onBackground)
        }
        Text(stringResource(title), color = c.onBackground, style = TreekinTheme.typography.display, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
    }
}

@Composable
private fun Value(text: String) {
    Text(text, color = TreekinTheme.colors.primary, style = TreekinTheme.typography.bodyStrong, modifier = Modifier.defaultMinSize(minHeight = 24.dp))
}
