package app.familygem.geni

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.Global
import app.familygem.SettingsActivity
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** The Settings screen: the switches reach the stored settings and survive recreation, and every row of the legacy page is still there. */
class GeniSettingsScreenTest {

    @get:Rule val settingsRule = createAndroidComposeRule<SettingsActivity>()

    private var autoSave = false
    private var expert = false
    private var reminders = true

    @Before
    fun remember() {
        assumeTrue("needs the app settings", Global.settings != null)
        autoSave = Global.settings.autoSave
        expert = Global.settings.expert
        reminders = GeniSettings.birthdayReminders(context())
    }

    @After
    fun restore() {
        Global.settings.autoSave = autoSave
        Global.settings.expert = expert
        Global.settings.save()
        // Back as it was, alarms included
        settingsRule.activityRule.scenario.onActivity { app.familygem.geni.home.AccountActions.setBirthdayReminders(it, reminders) }
    }

    private fun context() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test
    fun autoSaveSurvivesRecreation() {
        val auto = text(app.familygem.R.string.auto_save)
        Global.settings.autoSave = false
        settingsRule.activityRule.scenario.recreate()
        settingsRule.onNodeWithText(auto).assertIsOff()
        settingsRule.onNodeWithText(auto).performClick()
        assertTrue(Global.settings.autoSave)
        settingsRule.activityRule.scenario.recreate()
        settingsRule.onNodeWithText(auto).assertIsOn()
        settingsRule.onNodeWithText(auto).performClick()
        assertFalse(Global.settings.autoSave)
    }

    /**
     * Birthday reminders: the switch above the time writes the stored preference, and shows what was set elsewhere
     * (the reminder scheduling helper) when the screen is built again. Settings works signed out too: nothing here needs a login.
     */
    @Test
    fun birthdayRemindersFollowThePreference() {
        val title = text(app.familygem.geni.R.string.geni_account_reminders)
        settingsRule.activityRule.scenario.onActivity { app.familygem.geni.home.AccountActions.setBirthdayReminders(it, true) }
        settingsRule.activityRule.scenario.recreate()
        settingsRule.onNodeWithText(title).assertIsOn()
        settingsRule.onNodeWithText(title).performClick()
        assertFalse(GeniSettings.birthdayReminders(context()))
        settingsRule.onNodeWithText(text(app.familygem.R.string.notification_time)).assertExists() // The time stays reachable when off
        settingsRule.activityRule.scenario.recreate()
        settingsRule.onNodeWithText(title).assertIsOff()
        // Switched on elsewhere (the stored preference): shown on return
        GeniSettings.setBirthdayReminders(context(), true)
        settingsRule.activityRule.scenario.recreate()
        settingsRule.onNodeWithText(title).assertIsOn()
    }

    /** No Advanced tools switch, also for an upgraded install that had it on: the stored preference stays as it was. */
    @Test
    fun noAdvancedToolsSwitch() {
        Global.settings.expert = true
        settingsRule.activityRule.scenario.recreate()
        settingsRule.onNodeWithText(text(app.familygem.R.string.auto_save)).assertExists()
        settingsRule.onNodeWithText(text(app.familygem.R.string.show_advanced_functions)).assertDoesNotExist()
        assertTrue(Global.settings.expert)
    }

    @Test
    fun theRowsOfTheLegacyPageAreThere() {
        for (id in listOf(app.familygem.R.string.notification_time, app.familygem.R.string.local_backup, app.familygem.R.string.about))
            settingsRule.onNodeWithText(text(id)).performScrollTo()
        settingsRule.onNodeWithText(text(app.familygem.geni.R.string.geni_appearance)).performScrollTo()
        settingsRule.onNodeWithText(text(app.familygem.geni.R.string.geni_account_language)).performScrollTo()
    }
}
