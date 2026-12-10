package app.familygem.geni

import android.content.Context
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.familygem.Global
import app.familygem.R
import app.familygem.U
import app.familygem.geni.people.Message
import app.familygem.geni.people.PeopleEntries
import app.familygem.geni.people.PeopleSearch
import app.familygem.geni.people.SearchField
import app.familygem.geni.ui.MainPhoto
import app.familygem.geni.ui.components.PersonRow
import app.familygem.geni.ui.theme.TreekinPreferredTheme
import app.familygem.geni.ui.theme.TreekinTheme
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Person
import app.familygem.geni.R as GR

/**
 * Find a person in the tree: every person of the open GEDCOM, also those beyond the generations the diagram shows.
 * A full-screen Treekin page over the screen: back button and search field at the top, the matching people below in the rows of the People screen.
 * The Tree opens it with [show]; other screens choose a person with it through [choose] (tagging a person in a photo, document or video).
 */
object TreeSearchDialog {

    private const val LIMIT = 50

    /** [named] false: the person has no name or an empty one, and [name] is its placeholder. */
    class Hit(val person: Person, val name: String, val named: Boolean = true) {
        val id: String get() = person.id
    }

    /** People whose names contain every word of [query] and whom [include] accepts, by name with the unnamed last, at most [LIMIT]. */
    fun find(gedcom: Gedcom?, query: String, include: (Person) -> Boolean = { true }): List<Hit> {
        val words = PeopleSearch.words(query)
        // The placeholders U.properName writes for a person without a name or with an empty one
        val placeholders = listOf(R.string.no_name, R.string.empty_name).map { "[" + Global.context.getString(it) + "]" }
        return (gedcom?.people ?: emptyList()).filter(include).mapNotNull { person ->
            val names = person.names.joinToString(" ") { U.firstAndLastName(it, " ") }.lowercase()
            if (words.all { names.contains(it) }) {
                val name = U.properName(person, false).replace('\n', ' ').trim().ifEmpty { person.id }
                Hit(person, name, name !in placeholders)
            } else null
        }.sortedWith(compareBy({ !it.named }, { it.name.lowercase() })).take(LIMIT)
    }

    /** The Tree's search: the chosen person becomes the selected one. */
    fun show(context: Context, host: TreeChrome.Host) = choose(context, R.string.geni_tree_search) { host.select(it.id) }

    /**
     * Lets the user choose one of the people [include] accepts, searching by name; [hint] is the field's hint and says what the choice is for.
     * The page closes before [onPick] runs, so that a dialog [onPick] opens (the parent family on the Tree) gets the focus.
     */
    fun choose(context: Context, hint: Int, include: (Person) -> Boolean = { true }, onPick: (Person) -> Unit) {
        val dialog = ComponentDialog(context, android.R.style.Theme_DeviceDefault_NoActionBar)
        val view = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                TreekinPreferredTheme {
                    // The person may have been deleted while the page was open: then it stays and shows the new results
                    TreeSearchScreen(hint, include, onBack = { dialog.dismiss() }, onPick = {
                        if (Global.gc?.getPerson(it.id) != null) { dialog.dismiss(); onPick(it.person) }
                    })
                }
            }
        }
        dialog.setContentView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        dialog.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(GeniDiagram.palette(context).background))
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        }
        dialog.show()
    }
}

@Composable
private fun TreeSearchScreen(hint: Int, include: (Person) -> Boolean, onBack: () -> Unit, onPick: (TreeSearchDialog.Hit) -> Unit) {
    val c = TreekinTheme.colors
    val resources = LocalResources.current
    var query by remember { mutableStateOf("") }
    var revision by remember { mutableIntStateOf(0) }
    val hits = remember(query, revision) { TreeSearchDialog.find(Global.gc, query, include) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.fillMaxSize().background(c.background).windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, bottom = 12.dp)) {
            Box(Modifier.padding(top = 14.dp).size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(GR.string.geni_ui_back), tint = c.onBackground)
            }
            Box(Modifier.weight(1f)) { SearchField(c, query, focus, { query = it }, hint = stringResource(hint)) }
        }
        if (hits.isEmpty()) Message(c, stringResource(R.string.geni_tree_search_none), null)
        else LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            itemsIndexed(hits, key = { _, hit -> hit.id }) { index, hit ->
                val first = index == 0
                val last = index == hits.lastIndex
                val shape = RoundedCornerShape(topStart = if (first) 28.dp else 0.dp, topEnd = if (first) 28.dp else 0.dp,
                    bottomStart = if (last) 28.dp else 0.dp, bottomEnd = if (last) 28.dp else 0.dp)
                val details = remember(hit.person) {
                    PeopleEntries.details(PeopleEntries.lifeLine(hit.person), { resources.getString(GR.string.geni_people_born_year, it) },
                        { resources.getString(GR.string.geni_people_died_year, it) })
                }
                Box(Modifier.fillMaxWidth().background(c.surface, shape)
                    .padding(start = 8.dp, end = 8.dp, top = if (first) 10.dp else 2.dp, bottom = if (last) 10.dp else 2.dp)) {
                    PersonRow(hit.name, hit.id, details = details, photo = { MainPhoto(hit.person) },
                        onClick = { onPick(hit); revision++ })
                }
            }
            item { Box(Modifier.padding(bottom = 16.dp)) }
        }
    }
}
