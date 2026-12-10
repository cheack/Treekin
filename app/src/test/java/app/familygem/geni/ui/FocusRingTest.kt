package app.familygem.geni.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.requestFocus
import app.familygem.geni.ui.components.PersonRow
import app.familygem.geni.ui.theme.TreekinColors
import app.familygem.geni.ui.theme.TreekinTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A row that has the keyboard focus wears a ring in the primary color, clear of Material's faint focus layer. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w390dp-h844dp-notnight-xhdpi")
class FocusRingTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var inputMode: InputModeManager

    /** The color at the middle of the row's start edge, where the ring runs (3 dp wide: 6 px at xhdpi). */
    private fun edgeColor(): Color {
        val pixels = rule.onNodeWithText("Ivan Petrov").captureToImage().toPixelMap()
        return pixels[3, pixels.height / 2]
    }

    private fun showRow() = rule.setContent {
        inputMode = LocalInputModeManager.current
        TreekinTheme(dark = false, reducedMotion = true) { PersonRow("Ivan Petrov", "I1", details = "1960", onClick = {}) }
    }

    @Test fun focusedRowWearsThePrimaryRing() {
        showRow()
        rule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        rule.onNodeWithText("Ivan Petrov").requestFocus()
        rule.waitForIdle()
        assertEquals(TreekinColors.light.primary, edgeColor())
    }

    @Test fun rowWithoutFocusHasNoRing() {
        showRow()
        assertNotEquals(TreekinColors.light.primary, edgeColor())
    }
}
