package app.familygem.geni.ui

import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.onRoot
import app.familygem.Global
import app.familygem.geni.AppearanceMode
import app.familygem.geni.GeniSettings
import app.familygem.geni.home.MainNavigationBar
import app.familygem.geni.home.MainTab
import app.familygem.geni.people.PeopleActions
import app.familygem.geni.people.PeopleEntries
import app.familygem.geni.people.PeopleScreen
import app.familygem.geni.people.PersonSync
import com.github.takahirom.roborazzi.captureRoboImage
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.Person
import org.joda.time.LocalDate
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The real People screen (`PeopleScreen`) inside `ScreenHost` and its inset handling, with fixture people, so a change to the
 * production screen or the host shows up here and not only in the component fixture. A bottom inset of 48 px stands for the navigation bar.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w390dp-h844dp-notnight-xhdpi")
class PeopleProductionScreenshotTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @After fun closeTree() { Global.gc = null }

    private fun person(id: String, name: String, birth: String?, death: String?, place: String?) = Person().apply {
        this.id = id
        addName(Name().apply { value = name })
        birth?.let { addEventFact(EventFact().apply { tag = "BIRT"; date = it; if (place != null) this.place = place }) }
        death?.let { addEventFact(EventFact().apply { tag = "DEAT"; date = it; if (place != null) this.place = place }) }
    }

    private fun shoot(look: Look) {
        RuntimeEnvironment.setFontScale(look.fontScale)
        val now = LocalDate(2026, 12, 2)
        val people = listOf(
            person("I1", "Fyodor /Petrov/", "1905", "ABT 1972", "Tula"),
            person("I2", "Ivan /Petrov/", "12 MAR 1960", "2020", "Moscow"),
            person("I3", "Mary Ann /Petrova/", "1965", null, null),
            person("I4", "Nikolai /Petrov/", "1935", "2001", "Tula"),
            person("I5", "Yosef יוסף /Al-Qasim القاسم/", "1975", null, "حيفا"),
            person("I6", "Maria Alexandra Konstantinovna /von Hohenzollern-Sigmaringen-Wolkonskaya/", "1890", "1962", "Saint Petersburg"),
            Person().apply { id = "I7" }
        )
        Global.gc = Gedcom().apply { people.forEach { addPerson(it) } } // The portraits ask the open tree for the person's main media
        val entries = people.map { PeopleEntries.build(it, false, now, 120, 0) }
        val actions = object : PeopleActions {
            override fun open(person: Person) {}
            override fun add() {}
            override fun showDiagram(person: Person) {}
            override fun showParents(person: Person) {}
            override fun showSpouses(person: Person) {}
            override fun edit(person: Person) {}
            override fun editId(person: Person) {}
            override fun delete(person: Person) {}
            override fun familyLabels(person: Person): Array<String?> = arrayOfNulls(2)
            override fun saveSort(people: List<Person>) {}
        }
        rule.mainClock.autoAdvance = false
        rule.activityRule.scenario.onActivity { activity ->
            val view = ComposeView(activity)
            activity.setContentView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            GeniSettings.setAppearance(activity, if (look.dark) AppearanceMode.GENI_DARK else AppearanceMode.GENI_LIGHT) // The host reads the stored appearance
            app.familygem.geni.ui.ScreenHost.setContent(view) {
                // The page above the shared bar, which MainShell pads for the 48 px of system bar below it (the same 48 px the screen was padded with before the bar moved out of it)
                val c = app.familygem.geni.ui.theme.TreekinTheme.colors
                Column {
                    Box(Modifier.weight(1f)) {
                        PeopleScreen(entries, mapOf("I3" to PersonSync.WAITING, "I4" to PersonSync.CONFLICT), true, false, false, {}, actions)
                    }
                    Column(Modifier.background(c.navigation)) {
                        MainNavigationBar(MainTab.PEOPLE, c.navigation, c.primaryContainer, c.onBackground, c.onSurfaceVariant) {}
                        Spacer(Modifier.height(with(androidx.compose.ui.platform.LocalDensity.current) { 48.toDp() }))
                    }
                }
            }
        }
        // The list is filtered and sorted off the main thread after a 100 ms debounce: step the paused clock until the first person is shown
        var shown = false
        repeat(150) {
            if (!shown) {
                rule.mainClock.advanceTimeBy(50)
                Thread.sleep(10)
                shown = rule.onAllNodesWithText("Fyodor Petrov", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
        }
        check(shown) { "The people did not appear" }
        // At 200% only the first rows fit: the list scrolls to the mixed-script row so it, the Arabic place and the long name are in the image
        // (a direct action: performScrollToNode waits for an idle that never comes on the paused clock). Items: title, search, chips, then I1..I7
        if (look == Look.LARGE_TEXT) rule.onNode(hasScrollToIndexAction()).performSemanticsAction(SemanticsActions.ScrollToIndex) { it(3 + 4) }
        repeat(5) { rule.mainClock.advanceTimeByFrame() }
        rule.onRoot().captureRoboImage("$SCREENSHOT_DIR/people_screen_${look.name.lowercase()}.png")
    }

    @Test fun light() = shoot(Look.LIGHT)
    @Test @Config(qualifiers = "+night") fun dark() = shoot(Look.DARK)
    @Test fun largeText() = shoot(Look.LARGE_TEXT)
    @Test @Config(qualifiers = "+ar-ldrtl") fun rtl() = shoot(Look.RTL)
}
