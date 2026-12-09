package app.familygem.geni.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.familygem.geni.profile.GeniMediaItem
import app.familygem.geni.profile.GeniMediaKind
import app.familygem.geni.profile.GeniMediaState
import app.familygem.geni.profile.MediaActions
import app.familygem.geni.profile.MediaItem
import app.familygem.geni.profile.MediaOverview
import app.familygem.geni.profile.MediaOverviewScreen
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.Person
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Photos and documents screen of a Geni person with nothing on the device yet: a photo, a document being downloaded,
 * a text document and a video still on Geni only. No thumbnails, as the test has no network. 390 x 1000 like the other screens.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w390dp-h1000dp-notnight-xhdpi")
class MediaGeniScreenshotTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val person = Person().apply { id = "I1"; addName(Name().apply { value = "Anna /Orlova/" }) }

    private val geni = GeniMediaState(
        items = listOf(
            GeniMediaItem("p1", GeniMediaKind.PHOTO, "Wedding, 1958", null, true, Any()),
            GeniMediaItem("d1", GeniMediaKind.DOCUMENT, "Birth certificate", null, true, Any()),
            GeniMediaItem("d2", GeniMediaKind.DOCUMENT, "Notes", null, false, Any()),
            GeniMediaItem("v1", GeniMediaKind.VIDEO, null, null, true, Any())
        ),
        busy = setOf("d1")
    )

    private val actions = object : MediaActions {
        override fun back() {}
        override fun open(item: MediaItem) {}
        override fun menu(item: MediaItem) {}
        override fun add() {}
        override fun download(item: GeniMediaItem) {}
    }

    private fun shoot(look: Look) {
        val overview = MediaOverview(person, "Anna Orlova", emptyList())
        rule.shoot("media-geni", look) { MediaOverviewScreen(overview, intArrayOf(0, 0, 0, 0), actions, geni) }
    }

    @Test fun light() = shoot(Look.LIGHT)
    @Test fun dark() = shoot(Look.DARK)
}
