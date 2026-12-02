package app.familygem.geni.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import app.familygem.geni.home.MainNavigationBar
import app.familygem.geni.home.MainTab
import app.familygem.geni.ui.components.PersonRow
import app.familygem.geni.ui.components.PersonRowsCard
import app.familygem.geni.ui.theme.SyncStatus
import app.familygem.geni.ui.theme.TreekinTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * One People screen built from the shared components with local fixture data: a long mixed-script name, a person without a portrait
 * and a conflict badge. The canvas is a 390 x 844 dp phone, as the People artboard.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w390dp-h844dp-notnight-xhdpi")
class PeopleScreenshotTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun light() = rule.shoot("people", Look.LIGHT) { PeopleFixture() }
    @Test fun dark() = rule.shoot("people", Look.DARK) { PeopleFixture() }
    @Test fun largeText() = rule.shoot("people", Look.LARGE_TEXT) { PeopleFixture() }
    @Test fun rtl() = rule.shoot("people", Look.RTL) { PeopleFixture() }
}

@Composable
internal fun PeopleFixture() {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    Column(Modifier.fillMaxSize().background(c.background)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, top = 24.dp, end = 16.dp, bottom = 24.dp)) {
            Text("People", color = c.onBackground, style = t.display)
            Row(
                Modifier.padding(top = 16.dp).fillMaxWidth().defaultMinSize(minHeight = 56.dp).background(c.container, TreekinTheme.shapes.chip).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.Search, null, tint = c.onSurfaceVariant)
                Text("Search people", color = c.onSurfaceVariant, style = t.body)
            }
            Row(Modifier.padding(top = 12.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.defaultMinSize(minHeight = 36.dp).background(c.primaryContainer, TreekinTheme.shapes.chip).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Check, null, tint = c.onPrimaryContainer, modifier = Modifier.size(18.dp))
                    Text("On this device", color = c.onPrimaryContainer, style = t.supportingStrong)
                }
                listOf("Born", "Place").forEach {
                    Box(Modifier.defaultMinSize(minHeight = 36.dp).background(c.background, TreekinTheme.shapes.chip).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                        Text(it, color = c.onBackground, style = t.supporting)
                    }
                }
            }
            PersonRowsCard {
                PersonRow("Fyodor Petrov", "I1", details = "1905 – 1972? · Tula", onClick = {})
                PersonRow("Ivan Petrov", "I2", details = "1960 – 2020 · Moscow", onClick = {})
                PersonRow("Mary Ann Petrova", "I3", details = "born 1965", sync = SyncStatus.WAITING, onClick = {})
                PersonRow("Nikolai Petrov", "I4", details = "1935 – 2001 · Tula", sync = SyncStatus.CONFLICT, onClick = {})
                PersonRow("Yosef יוסף Al-Qasim القاسم", "I6", details = "born 1975 · Haifa", onClick = {})
                PersonRow("Maria Alexandra Konstantinovna von Hohenzollern-Sigmaringen-Wolkonskaya", "I7", details = "1890 – 1962 · Saint Petersburg", onClick = {})
                PersonRow("", "I8", details = "no name, no portrait", onClick = {})
            }
        }
        MainNavigationBar(MainTab.PEOPLE, c.navigation, c.primaryContainer, c.onBackground, c.onSurfaceVariant) {}
    }
}
