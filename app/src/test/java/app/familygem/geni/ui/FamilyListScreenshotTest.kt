package app.familygem.geni.ui

import androidx.activity.ComponentActivity
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import app.familygem.Global
import app.familygem.geni.AppearanceMode
import app.familygem.geni.GeniSettings
import com.github.takahirom.roborazzi.captureRoboImage
import org.folg.gedcom.model.Gedcom
import org.robolectric.RuntimeEnvironment
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.familygem.geni.families.FamilyEntry
import app.familygem.geni.families.FamilyEvent
import app.familygem.geni.families.FamilyListActions
import app.familygem.geni.families.FamilyListScreen
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Person
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The real Families screen (`FamilyListScreen`) with the sample families of the artboard: a couple with a marriage, one with a divorce,
 * a single parent, a family without people.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w390dp-h844dp-notnight-xhdpi")
class FamilyListScreenshotTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun person(id: String) = Person().apply { this.id = id }

    private fun family(id: String, partners: List<Pair<String, String>>, children: List<String>, event: FamilyEvent? = null, surname: String? = null) =
        FamilyEntry(
            Family().apply { this.id = id }, id,
            partners = partners.map { person(it.first) }, partnerNames = partners.map { it.second },
            children = children.map { person(it) }, childNames = children,
            members = partners.size + children.size, surname = surname, text = "", event = event
        )

    private val entries = listOf(
        family("F1", listOf("I1" to "Nikolai Petrov", "I2" to "Anna Orlova"), listOf("I3", "I4", "I5"), FamilyEvent(false, "AFT 1958", "Tula"), "Petrov"),
        family("F2", listOf("I6" to "Pyotr Orlov", "I7" to "Maria Orlova"), listOf("I2"), FamilyEvent(false, "1934", null), "Orlov"),
        family("F3", listOf("I8" to "Ivan Petrov", "I9" to "Elena Smirnova"), listOf("I10", "I11"), FamilyEvent(false, "1984", "Moscow"), "Petrov"),
        family("F4", listOf("I12" to "Fyodor Petrov", "I13" to "Olga Petrova"), listOf("I14", "I15"), FamilyEvent(true, "1948", "Tula"), "Petrov"),
        family("F5", listOf("I16" to "Pavel Petrov"), listOf("I17")),
        family("F6", emptyList(), emptyList())
    )

    private val actions = object : FamilyListActions {
        override fun open(family: Family) {}
        override fun editId(family: Family) {}
        override fun delete(family: Family) {}
        override fun saveSort(families: List<Family>) {}
    }

    private fun shoot(look: Look) {
        RuntimeEnvironment.setFontScale(look.fontScale)
        // The portraits ask the open tree for the person's main media
        Global.gc = Gedcom().apply { entries.forEach { e -> (e.partners + e.children).forEach { addPerson(it) } } }
        rule.mainClock.autoAdvance = false
        rule.activityRule.scenario.onActivity { activity ->
            val view = ComposeView(activity)
            activity.setContentView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            GeniSettings.setAppearance(activity, if (look.dark) AppearanceMode.GENI_DARK else AppearanceMode.GENI_LIGHT) // The host reads the stored appearance
            ScreenHost.setContent(view) { FamilyListScreen(entries, idsNumeric = true, expert = false, actions = actions, openMenu = {}) }
        }
        // The list is filtered and sorted off the main thread after a 100 ms debounce: step the paused clock until the first family is shown
        var shown = false
        repeat(150) {
            if (!shown) {
                rule.mainClock.advanceTimeBy(50)
                Thread.sleep(10)
                shown = rule.onAllNodesWithText("Nikolai Petrov and Anna Orlova", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
        }
        check(shown) { "The families did not appear" }
        repeat(5) { rule.mainClock.advanceTimeByFrame() }
        rule.onRoot().captureRoboImage("$SCREENSHOT_DIR/families_screen_${look.name.lowercase()}.png")
    }

    @Test fun light() = shoot(Look.LIGHT)
    @Test @Config(qualifiers = "+night") fun dark() = shoot(Look.DARK)
    @Test fun largeText() = shoot(Look.LARGE_TEXT)
    @Test @Config(qualifiers = "+ar-ldrtl") fun rtl() = shoot(Look.RTL)
}
