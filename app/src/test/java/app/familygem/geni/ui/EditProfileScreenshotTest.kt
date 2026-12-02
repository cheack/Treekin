package app.familygem.geni.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.SavedStateHandle
import app.familygem.geni.GeniLocations
import app.familygem.geni.edit.EditProfileActions
import app.familygem.geni.edit.EditProfileScreen
import app.familygem.geni.edit.EditProfileViewModel
import app.familygem.geni.edit.EditState
import app.familygem.geni.edit.ProfileDraft
import app.familygem.geni.map.GeniMapper
import app.familygem.geni.map.GivenNameParts
import app.familygem.geni.map.LocaleName
import app.familygem.geni.map.LocaleNames
import app.familygem.geni.map.LocationParts
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.Note
import org.folg.gedcom.model.Person
import org.folg.gedcom.model.SourceCitation
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The production Edit profile screen (`EditProfileScreen` with its view model) on Anna Petrovna Orlova of the "Edit profile" artboards:
 * the whole form at the artboard's 390 x 1820, the Birth editor and the Russian name editor. Compare these with the artboard renders
 * (see docs/superpowers/plans/edit-profile-parity/README.md) before recording a change.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w390dp-h1820dp-notnight-xhdpi")
class EditProfileScreenshotTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun fact(tag: String, date: String? = null, place: String? = null) = EventFact().apply {
        this.tag = tag
        this.date = date
        this.place = place
    }

    private fun anna() = Person().apply {
        id = "I1"
        addName(Name().apply { value = "Anna Petrovna /Orlova/"; nickname = "Anya, Aunt Anya" })
        LocaleNames.set(this, "ru", LocaleName.of(mapOf(LocaleName.FIRST to "Анна", LocaleName.MIDDLE to "Петровна", LocaleName.LAST to "Орлова",
            LocaleName.MAIDEN to "Петрова")))
        addName(Name().apply { value = "Anna /Petrova/"; type = "birth" })
        GeniMapper.setGivenNameParts(this, GivenNameParts("Anna", "Petrovna"))
        GeniMapper.setTag(this, GeniMapper.NAME_TITLE_TAG, "Dr.")
        addEventFact(fact("SEX").apply { value = "F" })
        addEventFact(fact("BIRT", "BET 1937 AND 1938").also {
            GeniMapper.setLocation(it, LocationParts.of(mapOf("city" to "Kazan", "state" to "Tatarstan", "country" to "Russia")))
            it.addNote(Note().apply { value = "Born at home" })
            it.addSourceCitation(SourceCitation().apply { value = "Letter" })
            it.addSourceCitation(SourceCitation().apply { value = "Census" })
        })
        addEventFact(fact("BAPM", "1939", "Tula"))
        addEventFact(fact("DEAT", "BEF MAR 1990", "Tula").apply { cause = "Old age" })
        addEventFact(fact("BURI", "1990", "Vvedenskoye Cemetery, Tula"))
        addEventFact(fact("OCCU").apply { value = "Teacher" })
        GeniMapper.setTag(this, GeniMapper.ABOUT_TAG, "Taught literature in Tula for thirty years. Known in the family as Aunt Anya.")
        GeniMapper.setBoolean(this, GeniMapper.PUBLIC_TAG, false)
    }

    private val actions = object : EditProfileActions {
        override fun close() {}
        override fun save() {}
        override fun applyEvent() = true
    }

    private fun model(child: (EditState) -> EditState = { it }) = EditProfileViewModel(SavedStateHandle()).apply {
        val draft = ProfileDraft.of(anna(), ProfileDraft.Companion.Start(GeniLocations.Lookup(false, null)))
        state = child(EditState(draft))
    }

    private fun shoot(name: String, look: Look, child: (EditState) -> EditState = { it }) {
        val model = model(child)
        rule.shoot(name, look) { EditProfileScreen(model, "Edit Anna Petrovna Orlova", actions) }
    }

    @Test fun light() = shoot("edit_profile", Look.LIGHT)
    @Test fun dark() = shoot("edit_profile", Look.DARK)
    @Test fun largeText() = shoot("edit_profile", Look.LARGE_TEXT)
    @Test fun rtl() = shoot("edit_profile", Look.RTL)

    @Test fun birth() = shoot("edit_profile_birth", Look.LIGHT) { it.copy(event = it.draft.event("BIRT")) }

    @Test fun russianName() = shoot("edit_profile_locale", Look.LIGHT) { s ->
        s.copy(locale = s.draft.locales.single(), localeOriginal = "ru")
    }

    @Config(qualifiers = "en-w1280dp-h800dp-notnight-mdpi")
    @Test fun tablet() = shoot("edit_profile_tablet", Look.LIGHT) { it.copy(event = it.draft.event("BIRT")) }
}
