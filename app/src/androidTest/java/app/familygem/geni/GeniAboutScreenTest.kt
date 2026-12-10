package app.familygem.geni

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.AboutActivity
import app.familygem.BuildConfig
import org.junit.Rule
import org.junit.Test

/** About works without a login or a network: it shows the installed version, the disclaimer and both legal links. */
class GeniAboutScreenTest {

    @get:Rule val rule = createAndroidComposeRule<AboutActivity>()

    private fun text(id: Int, vararg args: Any) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)

    @Test
    fun showsTheInstalledVersionTheDisclaimerAndTheLegalLinks() {
        rule.onNodeWithText(text(app.familygem.R.string.version_name, BuildConfig.VERSION_NAME)).assertIsDisplayed()
        rule.onNodeWithText(text(app.familygem.geni.R.string.geni_about_disclaimer)).performScrollTo().assertIsDisplayed()
        rule.onNode(hasText(text(app.familygem.geni.R.string.geni_privacy_policy)) and hasClickAction()).performScrollTo().assertIsDisplayed()
        rule.onNode(hasText(text(app.familygem.geni.R.string.geni_terms)) and hasClickAction()).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun offersReportAndClearLog() {
        rule.onNode(hasText(text(app.familygem.geni.R.string.geni_about_report)) and hasClickAction()).performScrollTo().assertIsDisplayed()
        rule.onNode(hasText(text(app.familygem.geni.R.string.geni_about_clear_log)) and hasClickAction()).performScrollTo().assertIsDisplayed()
    }
}
