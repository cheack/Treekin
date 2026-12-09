package app.familygem.geni.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.familygem.geni.media.MediaEntry
import app.familygem.geni.media.MediaListActions
import app.familygem.geni.media.MediaListScreen
import app.familygem.geni.media.MediaOwner
import app.familygem.visitor.MediaLeaders
import org.folg.gedcom.model.Media
import org.folg.gedcom.model.Person
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Media screen of the main menu with one media per kind of owner: a person, a couple, a source, a shared media and a note.
 * No pictures (the files are not on the test device), so the tiles show their background.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w390dp-h844dp-notnight-xhdpi")
class MediaListScreenshotTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun entry(title: String?, owner: MediaOwner): MediaEntry {
        val media = Media().apply { this.title = title }
        return MediaEntry(MediaLeaders.MediaWrapper(media, Person(), null, false), title, owner)
    }

    private val entries = listOf(
        entry("Wedding, 1958", MediaOwner.OfFamily(listOf("Nikolai Petrov", "Anna Orlova"))),
        entry("Portrait", MediaOwner.OfPerson("Anna Orlova")),
        entry("Letter from the front", MediaOwner.Shared(3)),
        entry(null, MediaOwner.OfSource("Parish book of Tula")),
        entry("Scan", MediaOwner.Other),
        entry(null, MediaOwner.OfPerson("Pavel Petrov"))
    )

    private val actions = object : MediaListActions {
        override fun open(entry: MediaEntry) {}
        override fun delete(entry: MediaEntry) {}
    }

    private fun shoot(look: Look) = rule.shoot("media_list_screen", look) { MediaListScreen(entries, actions, openMenu = {}) }

    @Test fun light() = shoot(Look.LIGHT)
    @Test @Config(qualifiers = "+night") fun dark() = shoot(Look.DARK)
    @Test fun largeText() = shoot(Look.LARGE_TEXT)
    @Test @Config(qualifiers = "+ar-ldrtl") fun rtl() = shoot(Look.RTL)
}
