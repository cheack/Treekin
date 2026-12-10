package app.familygem.geni.home

import androidx.activity.ComponentActivity
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import app.familygem.geni.ui.theme.TreekinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Escape closes the main menu, as it closes the Sort menu: a keyboard user is not left in the panel. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainDrawerKeyTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var closed = 0
    private val actions = object : MainDrawerActions {
        override fun close() { closed++ }
        override fun save() {}
        override fun revert() {}
        override fun open(destination: DrawerDestination) {}
        override fun goToRoot() {}
        override fun syncBacklog() {}
        override fun settings() {}
    }

    @Test
    fun escapeClosesTheMenu() {
        val closeFocus = FocusRequester()
        rule.setContent { TreekinTheme { MainDrawer(MainDrawerState().apply { treeName = "Petrov test tree" }, actions, closeFocus) } }
        rule.runOnIdle { closeFocus.requestFocus() }
        rule.onNodeWithTag(MainDrawerTags.CLOSE).performKeyInput { pressKey(Key.Escape) }
        rule.runOnIdle { assertEquals(1, closed) }
    }
}
