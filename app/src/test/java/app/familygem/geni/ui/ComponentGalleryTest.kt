package app.familygem.geni.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import app.familygem.geni.ui.components.EmptyState
import app.familygem.geni.ui.components.FactDivider
import app.familygem.geni.ui.components.FactRow
import app.familygem.geni.ui.components.PersonCard
import app.familygem.geni.ui.components.PersonCardRow
import app.familygem.geni.ui.components.PersonRow
import app.familygem.geni.ui.components.PersonRowsCard
import app.familygem.geni.ui.components.PhotoTile
import app.familygem.geni.ui.components.SectionHeader
import app.familygem.geni.ui.components.SyncBadge
import app.familygem.geni.ui.theme.SyncStatus
import app.familygem.geni.ui.theme.TreekinTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The shared components in every state, in the four looks. The canvas is 390 dp wide at 320 dpi, as the artboards (2x). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w390dp-h2600dp-notnight-xhdpi")
class ComponentGalleryTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun lightGallery() = rule.shoot("gallery", Look.LIGHT) { Gallery() }
    @Test fun darkGallery() = rule.shoot("gallery", Look.DARK) { Gallery() }
    @Test fun rtlGallery() = rule.shoot("gallery", Look.RTL) { Gallery() }
    // At 200% the content is about twice as tall: the canvas grows so the empty and loading states at the end are in the image
    @Test @Config(qualifiers = "+h5600dp") fun largeTextGallery() = rule.shoot("gallery", Look.LARGE_TEXT) { Gallery() }
}

internal const val LONG_NAME = "Maria Alexandra Konstantinovna von Hohenzollern-Sigmaringen-Wolkonskaya"
internal const val MIXED_NAME = "Yosef יוסף Al-Qasim القاسم"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Gallery() {
    Column(Modifier.fillMaxWidth().background(TreekinTheme.colors.background).padding(horizontal = 16.dp)) {
        SectionHeader("People", actionLabel = "See all", onAction = {})
        PersonRowsCard {
            PersonRow("Ivan Petrov", "I1", details = "1960 – 2020 · Moscow", onClick = {})
            PersonRow("Mary Ann Petrova", "I2", details = "born 1965", sync = SyncStatus.WAITING, onClick = {})
            PersonRow("Nikolai Petrov", "I3", details = "1935 – 2001 · Tula", sync = SyncStatus.CONFLICT, onClick = {})
            PersonRow("Anna Orlova", "I4", details = "born 1950? · Tula", sync = SyncStatus.FAILED, onClick = {})
            PersonRow(LONG_NAME, "I5", details = "1890 – 1962 · Saint Petersburg, Russian Empire", trailing = "#I5", onClick = {})
            PersonRow(MIXED_NAME, "I6", details = "born 1975 · Haifa", sync = SyncStatus.SYNCED)
            PersonRow("", "I7", details = "No name, no photo", onClick = {})
            PersonRow("Disabled Person", "I8", details = "Not available", enabled = false, onClick = {})
        }
        SectionHeader("Family")
        PersonCardRow(listOf("Ivan Petrov", LONG_NAME)) { index, modifier ->
            if (index == 0) PersonCard("Ivan Petrov", "I1", details = "Father", modifier = modifier)
            else PersonCard(LONG_NAME, "I5", details = "Mother", sync = SyncStatus.CONFLICT, modifier = modifier)
        }
        SectionHeader("Life")
        Column(Modifier.fillMaxWidth().background(TreekinTheme.colors.container, TreekinTheme.shapes.card).padding(vertical = 4.dp)) {
            FactRow("Born", "12 March 1960", detail = "Moscow")
            FactDivider(Modifier.padding(horizontal = 16.dp))
            FactRow("Name on Geni", "Ivan Petrov", readOnly = true)
            FactDivider(Modifier.padding(horizontal = 16.dp))
            FactRow("Occupation", "Engineer at the long-named institute of applied mathematics and cybernetics research", onClick = {})
            FactDivider(Modifier.padding(horizontal = 16.dp))
            FactRow("Died", "Not recorded", enabled = false, onClick = {})
        }
        SectionHeader("Photos")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PhotoTile("Portrait of Ivan", modifier = Modifier.weight(1f), onClick = {})
            PhotoTile("Wedding photo", modifier = Modifier.weight(1f), photo = {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(96.dp).background(TreekinTheme.colors.portraits[1]))
            })
            PhotoTile("Not loaded", modifier = Modifier.weight(1f))
        }
        SectionHeader("Sync")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SyncBadge(SyncStatus.SYNCED); SyncBadge(SyncStatus.WAITING); SyncBadge(SyncStatus.FAILED); SyncBadge(SyncStatus.CONFLICT)
        }
        Column(Modifier.fillMaxWidth().height(220.dp)) {
            EmptyState("No relatives yet", icon = Icons.Default.Person, hint = "Add a parent, partner, child or sibling.", actionLabel = "Add relative", onAction = {})
        }
        Column(Modifier.fillMaxWidth().height(160.dp)) { EmptyState("Loading people", loading = true) }
    }
}
