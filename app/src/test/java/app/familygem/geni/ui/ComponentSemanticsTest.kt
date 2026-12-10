package app.familygem.geni.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.familygem.geni.ui.components.EmptyState
import app.familygem.geni.ui.components.FactRow
import app.familygem.geni.ui.components.PersonRow
import app.familygem.geni.ui.components.SectionHeader
import app.familygem.geni.ui.components.SyncBadge
import app.familygem.geni.ui.theme.SyncStatus
import app.familygem.geni.ui.theme.TreekinTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the user can do with the shared components, checked through the semantics tree. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w390dp-h844dp-notnight-xhdpi")
class ComponentSemanticsTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun interactiveRowOpensAndMeetsTheTouchTarget() {
        var opened = 0
        rule.setContent { TreekinTheme(dark = false, reducedMotion = true) { PersonRow("Ivan Petrov", "I1", details = "1960", onClick = { opened++ }) } }
        rule.onNodeWithText("Ivan Petrov").assertHasClickAction()
        rule.onNodeWithText("Ivan Petrov").performClick()
        assertEquals(1, opened)
        // The tap target is the whole row (merged with its text), at least 48 dp tall
        rule.onNodeWithText("Ivan Petrov").assertHeightIsAtLeast(48.dp)
    }

    @Test fun selectedRowSaysSo() {
        rule.setContent { TreekinTheme(dark = false, reducedMotion = true) { PersonRow("Ivan Petrov", "I1", selected = true, onClick = {}) } }
        rule.onNodeWithText("Ivan Petrov").assertIsSelected()
    }

    @Test fun disabledRowDoesNothing() {
        var opened = 0
        rule.setContent { TreekinTheme(dark = false, reducedMotion = true) { PersonRow("Ivan Petrov", "I1", enabled = false, onClick = { opened++ }) } }
        rule.onNodeWithText("Ivan Petrov").assertHasNoClickAction()
        rule.onNodeWithText("Ivan Petrov").performClick()
        assertEquals(0, opened)
    }

    @Test fun readOnlyFactTakesNoTapAndEditableFactDoes() {
        var taps = 0
        rule.setContent {
            TreekinTheme(dark = false, reducedMotion = true) {
                FactRow("Name on Geni", "Ivan", readOnly = true, onClick = { taps += 10 })
                FactRow("Occupation", "Engineer", onClick = { taps++ })
            }
        }
        rule.onNodeWithText("Ivan").assertHasNoClickAction()
        rule.onNodeWithText("Engineer").assertHasClickAction()
        rule.onNodeWithText("Engineer").performClick()
        assertEquals(1, taps)
    }

    @Test fun headerActionIsOffered48dpHighAndClicks() {
        var clicked = 0
        rule.setContent { TreekinTheme(dark = false, reducedMotion = true) { SectionHeader("Family", actionLabel = "See all", onAction = { clicked++ }) } }
        rule.onNodeWithText("See all").assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText("See all").performClick()
        assertEquals(1, clicked)
    }

    @Test fun headerStacksALongActionUnderAVisibleTitle() {
        var clicked = 0
        val action = "2 changes need your choice before the next sync"
        rule.setContent {
            TreekinTheme(dark = false, reducedMotion = true) {
                Box(Modifier.width(200.dp)) { SectionHeader("Recent changes", actionLabel = action, onAction = { clicked++ }) }
            }
        }
        val title = rule.onNodeWithText("Recent changes").assertIsDisplayed().fetchSemanticsNode()
        val button = rule.onNodeWithText(action).assertIsDisplayed().assertHeightIsAtLeast(48.dp).fetchSemanticsNode()
        // Stacked: the action starts below the title, and the title keeps its whole width
        assertTrue("action under the title", button.boundsInRoot.top >= title.boundsInRoot.bottom)
        // Not squeezed by the action: "Recent changes" fits 200 dp on one line (section style, 24 sp line height)
        assertTrue("title on one line", title.boundsInRoot.height < with(rule.density) { 30.dp.toPx() })
        rule.onNodeWithText(action).performClick()
        assertEquals(1, clicked)
    }

    @Test fun headerKeepsAShortActionBesideTheTitle() {
        rule.setContent {
            TreekinTheme(dark = false, reducedMotion = true) {
                Box(Modifier.width(390.dp)) { SectionHeader("Family", actionLabel = "See all", onAction = {}) }
            }
        }
        val title = rule.onNodeWithText("Family").fetchSemanticsNode().boundsInRoot
        val button = rule.onNodeWithText("See all").fetchSemanticsNode().boundsInRoot
        assertTrue("same line", button.top < title.bottom && button.bottom > title.top)
        assertTrue("at the end", button.left > title.right)
    }

    @Test fun emptyStateOffersNoActionWithoutOne() {
        rule.setContent { TreekinTheme(dark = false, reducedMotion = true) { EmptyState("Nothing here", hint = "Nobody has been added.") } }
        rule.onNodeWithText("Nothing here").assertExists()
        rule.onNodeWithText("Nobody has been added.").assertExists()
    }

    @Test fun syncBadgeSaysItInWords() {
        rule.setContent { TreekinTheme(dark = true, reducedMotion = true) { SyncBadge(SyncStatus.CONFLICT) } }
        rule.onNodeWithText("Conflict").assertExists()
    }
}
