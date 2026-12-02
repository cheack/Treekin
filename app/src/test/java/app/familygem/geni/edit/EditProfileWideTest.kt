package app.familygem.geni.edit

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import app.familygem.geni.GeniLocations
import app.familygem.geni.map.LocaleName
import app.familygem.geni.map.LocaleNames
import app.familygem.geni.map.LocationParts
import app.familygem.geni.ui.theme.TreekinTheme
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.Person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The two-pane layout of a wide window: the event beside the form and the form's own controls share one pending event. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w1280dp-h800dp-notnight-mdpi")
class EditProfileWideTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun person() = Person().apply {
        id = "I1"
        addName(Name().apply { value = "Anna /Orlova/" })
        LocaleNames.set(this, "ru", LocaleName.of(mapOf(LocaleName.FIRST to "Анна")))
        addEventFact(EventFact().apply { tag = "BIRT"; date = "1937" })
        addEventFact(EventFact().apply { tag = "DEAT"; date = "1990"; cause = "Old age" })
    }

    /** The screen with the event [tag] open beside the form; Done of the host only checks the date, as the real host does. */
    private fun open(tag: String): EditProfileViewModel {
        val model = EditProfileViewModel(SavedStateHandle())
        model.state = EditState(ProfileDraft.of(person(), ProfileDraft.Companion.Start(GeniLocations.Lookup(false, null))))
        model.openEvent(tag)
        val actions = object : EditProfileActions {
            override fun close() {}
            override fun save() {}
            override fun applyEvent(): Boolean = model.applyEvent(model.state?.event?.errors(LocationParts.EMPTY, false).orEmpty())
        }
        rule.setContent { TreekinTheme(dark = false) { EditProfileScreen(model, "Edit", actions) } }
        return model
    }

    private fun node(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true)

    @Test
    fun theCauseTypedInTheFormIsNotOverwrittenByThePane() {
        val model = open("DEAT")
        node("field:cause").performScrollTo().performTextReplacement("Fever")
        rule.waitForIdle()
        model.applyEvent(emptySet())
        assertEquals("Fever", model.state!!.draft.event("DEAT").cause)
    }

    @Test
    fun openingALanguageAppliesTheEventBesideTheForm() {
        val model = open("BIRT")
        node("date:start:year").performScrollTo().performTextReplacement("1936")
        node("locale:ru").performScrollTo().performClick()
        rule.waitForIdle()
        val state = model.state!!
        assertEquals("ru", state.locale?.code)
        assertNull(state.event)
        assertEquals("1936", state.draft.event("BIRT").date.gedcom())
    }

    @Test
    fun anEventWithErrorsStaysOpenInsteadOfTheLanguage() {
        val model = open("BIRT")
        node("date:start:day").performScrollTo().performTextReplacement("12") // A day without its month
        node("locale:ru").performScrollTo().performClick()
        rule.waitForIdle()
        val state = model.state!!
        assertNull(state.locale)
        assertEquals(setOf(EventError.DATE_NOT_SUPPORTED), state.eventErrors)
    }
}
