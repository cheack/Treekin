package app.familygem.geni.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.rules.ActivityScenarioRule
import app.familygem.geni.ui.theme.TreekinTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.robolectric.RuntimeEnvironment

/** One way of looking at a screen: the four the foundation pins. */
enum class Look(val dark: Boolean, val fontScale: Float, val rtl: Boolean) {
    LIGHT(false, 1f, false), DARK(true, 1f, false), LARGE_TEXT(false, 2f, false), RTL(false, 1f, true)
}

/** Where the reviewed reference images live (relative to the `app` module directory, which is the working directory of unit tests). */
const val SCREENSHOT_DIR = "src/test/screenshots"

/**
 * Renders [content] in the Treekin theme in [look] with brand colors (never the wallpaper), the fixed 390 dp x 320 dpi canvas of the test class,
 * and stores or compares `SCREENSHOT_DIR/<name>_<look>.png` depending on the Gradle task (`recordRoborazziDebug`, `verifyRoborazziDebug`).
 */
fun AndroidComposeTestRule<ActivityScenarioRule<androidx.activity.ComponentActivity>, androidx.activity.ComponentActivity>.shoot(
    name: String, look: Look, content: @Composable () -> Unit
) {
    RuntimeEnvironment.setFontScale(look.fontScale)
    // The test clock is paused: an endless animation (a progress ring) shows its first frame and is the same in every run
    mainClock.autoAdvance = false
    setContent {
        CompositionLocalProvider(LocalLayoutDirection provides if (look.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            // Reduced motion fixed on: no animation may be caught half way
            TreekinTheme(dark = look.dark, wallpaperColors = false, reducedMotion = true, content = content)
        }
    }
    repeat(3) { mainClock.advanceTimeByFrame() }
    onRoot().captureRoboImage("$SCREENSHOT_DIR/${name}_${look.name.lowercase()}.png")
}
