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

    @Before
    fun remember() {
        assumeTrue("needs the app settings", Global.settings != null)
        autoSave = Global.settings.autoSave
        expert = Global.settings.expert
    }

    @After
    fun restore() {
        Global.settings.autoSave = autoSave
        Global.settings.expert = expert
        Global.settings.save()
    }

    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test
    fun autoSaveAndExpertSurviveRecreation() {
        val auto = text(app.familygem.R.string.auto_save)
        val advanced = text(app.familygem.R.string.show_advanced_functions)
        Global.settings.autoSave = false
        Global.settings.expert = false
        settingsRule.activityRule.scenario.recreate()
        settingsRule.onNodeWithText(auto).assertIsOff()
        settingsRule.onNodeWithText(auto).performClick()
        settingsRule.onNodeWithText(advanced).performClick()
        assertTrue(Global.settings.autoSave)
        assertTrue(Global.settings.expert)
        settingsRule.activityRule.scenario.recreate()
        settingsRule.onNodeWithText(auto).assertIsOn()
        settingsRule.onNodeWithText(advanced).assertIsOn()
        settingsRule.onNodeWithText(auto).performClick()
        assertFalse(Global.settings.autoSave)
    }

    @Test
    fun theRowsOfTheLegacyPageAreThere() {
        for (id in listOf(app.familygem.R.string.notification_time, app.familygem.R.string.local_backup, app.familygem.R.string.about))
            settingsRule.onNodeWithText(text(id)).performScrollTo()
        settingsRule.onNodeWithText(text(app.familygem.geni.R.string.geni_appearance)).performScrollTo()
        settingsRule.onNodeWithText(text(app.familygem.geni.R.string.geni_account_language)).performScrollTo()
    }
}
