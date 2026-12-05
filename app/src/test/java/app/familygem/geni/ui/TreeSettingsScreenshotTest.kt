package app.familygem.geni.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.familygem.geni.settings.TreeSettingsActions
import app.familygem.geni.settings.TreeSettingsScreen
import app.familygem.geni.settings.TreeSettingsState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The production Tree view settings screen with the artboard's sample values (4, 2, 3, 1, 1; partners and duplicate lines on), in the four looks. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w390dp-h1180dp-notnight-xhdpi")
class TreeSettingsScreenshotTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val state = TreeSettingsState().apply {
        ancestors = 4; uncles = 2; descendants = 3; siblings = 1; cousins = 1
        partners = true; numbers = false; duplicates = true
    }

    private val actions = object : TreeSettingsActions {
        override fun back() {}
        override fun changed() {}
        override fun reset() {}
    }

    private fun shoot(look: Look) = rule.shoot("tree_settings_screen", look) { TreeSettingsScreen(state, actions) }

    @Test fun light() = shoot(Look.LIGHT)
    @Test @Config(qualifiers = "+night") fun dark() = shoot(Look.DARK)
    @Test fun largeText() = shoot(Look.LARGE_TEXT)
    @Test @Config(qualifiers = "+ar-ldrtl") fun rtl() = shoot(Look.RTL)
}
