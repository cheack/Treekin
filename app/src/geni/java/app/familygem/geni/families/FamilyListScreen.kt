package app.familygem.geni.families

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.familygem.R
import app.familygem.geni.people.Chip
import app.familygem.geni.people.Message
import app.familygem.geni.people.SearchField
import app.familygem.geni.profile.ProfileOverviewModel
import app.familygem.geni.ui.MainPhoto
import app.familygem.geni.ui.components.DrawerButton
import app.familygem.geni.ui.components.Portrait
import app.familygem.geni.ui.theme.TreekinColors
import app.familygem.geni.ui.theme.TreekinTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.folg.gedcom.model.Family
import app.familygem.geni.R as GR

/** What the screen asks the fragment to do: everything that touches the tree and the other screens. */
interface FamilyListActions {
    fun open(family: Family)
    fun editId(family: Family)
    fun delete(family: Family)
    /** The families in the new order of a list that holds every family: the tree takes this order, as in the upstream list. */
    fun saveSort(families: List<Family>)
}

private val OrderSaver = listSaver<FamilyOrder?, Any?>(
    save = { listOf(it?.key?.name, it?.descending) },
    restore = { saved -> (saved[0] as String?)?.let { FamilyOrder(FamilySortKey.valueOf(it), saved[1] as Boolean) } }
)

/**
 * The Families screen. Query and sort survive a rotation.
 * @param entries Every family of the tree, null while they are being prepared
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FamilyListScreen(
    entries: List<FamilyEntry>?, idsNumeric: Boolean, expert: Boolean, actions: FamilyListActions, openMenu: (() -> Unit)? = null
) {
    val c = TreekinTheme.colors
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var order by rememberSaveable(stateSaver = OrderSaver) { mutableStateOf<FamilyOrder?>(null) }
    var sortMenu by remember { mutableStateOf(false) }
    var focusSearch by remember { mutableStateOf(false) } // Only the tap that opens the search focuses it, not a field the list scrolled back in
    val total = entries?.size ?: 0

    // Filtering and sorting run off the main thread. A new query, order or list cancels the older run: it cannot publish
    var results by remember { mutableStateOf<List<FamilyEntry>?>(null) }
    LaunchedEffect(entries, query, order, idsNumeric) {
        val everyone = entries ?: return@LaunchedEffect
        delay(100) // Typing fast starts a run per letter: only the last one stays
        val found = withContext(Dispatchers.Default) {
            val filtered = FamilySearch.filter(everyone, query)
            ensureActive()
            FamilySort.sort(filtered, order, idsNumeric)
        }
        ensureActive()
        results = found
    }

    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val canSearch = total > 1 // As upstream: a list of one family has nothing to search or sort
    // Deleting down to one family hides the search: a query left behind would filter the list with no way to clear it
    LaunchedEffect(canSearch, entries == null) {
        if (!canSearch && entries != null) {
            query = ""
            searchOpen = false
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(c.background)) {
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, top = 16.dp + app.familygem.geni.ui.LocalStatusBar.current, end = 16.dp,
            bottom = 96.dp + app.familygem.geni.ui.LocalBottomBar.current)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (openMenu != null) DrawerButton(openMenu)
                    Text(stringResource(R.string.families), color = c.onBackground, style = TreekinTheme.typography.display,
                        modifier = Modifier.weight(1f).semantics { heading() }.offset(x = if (openMenu != null) (-8).dp else 0.dp))
                    if (canSearch) {
                        val label = stringResource(if (searchOpen) GR.string.geni_families_close_search else GR.string.geni_families_search)
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = label) {
                            if (searchOpen) {
                                query = ""
                                searchOpen = false
                                keyboard?.hide()
                            } else {
                                searchOpen = true
                                focusSearch = true
                            }
                        }) {
                            Icon(if (searchOpen) Icons.Default.Close else Icons.Default.Search, label, tint = c.onBackground)
                        }
                    }
                }
            }
            if (canSearch && searchOpen) item {
                LaunchedEffect(focusSearch) {
                    if (focusSearch) {
                        focusSearch = false
                        runCatching { focusRequester.requestFocus() }
                        keyboard?.show()
                    }
                }
                SearchField(c, query, focusRequester, { query = it }, hint = stringResource(GR.string.geni_families_search))
            }
            if (entries != null && total > 0) item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 14.dp)) {
                    Chip(c, stringResource(GR.string.geni_families_all, total), selected = true, icon = Icons.Default.Check)
                    if (canSearch) Box {
                        val current = order
                        Chip(c, if (current == null) stringResource(GR.string.geni_people_sort)
                        else stringResource(GR.string.geni_people_sort_by, sortLabel(current.key) + if (current.descending) " ↓" else " ↑"),
                            selected = current != null, onClick = { sortMenu = true })
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }, containerColor = c.surface) {
                            for (key in FamilySortKey.entries) {
                                if (key == FamilySortKey.ID && !expert) continue
                                DropdownMenuItem(text = {
                                    Text(sortLabel(key) + when {
                                        current?.key != key -> ""
                                        current.descending -> " ↓"
                                        else -> " ↑"
                                    }, fontWeight = if (current?.key == key) FontWeight.Bold else null)
                                }, onClick = {
                                    sortMenu = false
                                    val next = current?.choose(key) ?: FamilyOrder(key)
                                    order = next
                                    // Only a list with every family, in the new order, is kept: a search is a view
                                    val sorted = FamilySort.sort(FamilySearch.filter(entries, query), next, idsNumeric)
                                    if (sorted.size == entries.size) actions.saveSort(sorted.map { it.family })
                                })
                            }
                        }
                    }
                }
            } else item { Box(modifier = Modifier.padding(top = 14.dp)) }
            val shown = results
            when {
                entries == null || (entries.isNotEmpty() && shown == null) ->
                    item { Message(c, stringResource(GR.string.geni_families_loading), null, loading = true) }
                entries.isEmpty() -> item { Message(c, stringResource(GR.string.geni_families_empty), null) }
                shown!!.isEmpty() -> item { Message(c, stringResource(GR.string.geni_families_no_matches), stringResource(GR.string.geni_families_no_matches_hint)) }
                else -> itemsIndexed(shown, key = { _, entry -> entry.family.id ?: entry.hashCode() }) { index, entry ->
                    val first = index == 0
                    val last = index == shown.lastIndex
                    FamilyRow(c, entry, order, actions, expert,
                        shape = RoundedCornerShape(topStart = if (first) 28.dp else 0.dp, topEnd = if (first) 28.dp else 0.dp,
                            bottomStart = if (last) 28.dp else 0.dp, bottomEnd = if (last) 28.dp else 0.dp),
                        first = first, last = last)
                }
            }
        }
    }
}

@Composable
private fun sortLabel(key: FamilySortKey) = stringResource(when (key) {
    FamilySortKey.ID -> R.string.id
    FamilySortKey.SURNAME -> R.string.surname
    FamilySortKey.MEMBERS -> R.string.number_members
})

/** A family of the list on its slice of the list card, with the long-press menu. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FamilyRow(c: TreekinColors, entry: FamilyEntry, order: FamilyOrder?, actions: FamilyListActions, expert: Boolean,
                      shape: Shape, first: Boolean, last: Boolean) {
    val t = TreekinTheme.typography
    var menu by remember { mutableStateOf(false) }
    val stacked = LocalDensity.current.fontScale > 1.3f
    val title = familyTitle(entry, stringResource(GR.string.geni_families_empty_family))
    val subtitle = familySubtitle(entry)
    // What the chosen sort adds to a row
    val sortValue = when (order?.key) {
        FamilySortKey.ID -> entry.id
        FamilySortKey.SURNAME -> entry.surname
        FamilySortKey.MEMBERS -> entry.members.toString()
        null -> null
    }
    val childrenLabel = stringResource(GR.string.geni_family_children)
    val description = listOfNotNull(title, subtitle, entry.childNames.takeIf { it.isNotEmpty() }?.joinToString(", ", "$childrenLabel: ")).joinToString(". ")
    val lines = if (stacked) Int.MAX_VALUE else 2
    Box(modifier = Modifier.fillMaxWidth().background(c.surface, shape).padding(start = 8.dp, end = 8.dp, top = if (first) 10.dp else 2.dp, bottom = if (last) 10.dp else 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 72.dp).clip(TreekinTheme.shapes.row)
                .combinedClickable(role = Role.Button, onLongClickLabel = stringResource(GR.string.geni_families_actions), onLongClick = { menu = true },
                    onClick = { actions.open(entry.family) })
                .semantics { contentDescription = description }
                .testTag("family:" + entry.id)
                .padding(horizontal = 10.dp, vertical = 8.dp)) {
            Couple(c, entry)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = c.onBackground, style = t.bodyStrong, maxLines = lines, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, color = c.onSurfaceVariant, style = t.supporting, maxLines = lines, overflow = TextOverflow.Ellipsis)
                if (stacked && sortValue != null) Text(sortValue, color = c.onSurfaceVariant, style = t.label)
            }
            if (!stacked && sortValue != null) Text(sortValue, color = c.onSurfaceVariant, style = t.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 96.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = c.surface) {
            if (expert) DropdownMenuItem(text = { Text(stringResource(R.string.edit_id)) }, onClick = { menu = false; actions.editId(entry.family) })
            DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = { menu = false; actions.delete(entry.family) })
        }
    }
}

/** The two portraits of the couple, overlapping by 14 dp; a missing partner is a dashed circle, with a plus when the other one is there. */
@Composable
private fun Couple(c: TreekinColors, entry: FamilyEntry) {
    val missing = stringResource(GR.string.geni_families_partner_slot)
    // With large text the initials grow: the portraits then sit side by side instead of overlapping
    val stacked = LocalDensity.current.fontScale > 1.3f
    Box(modifier = Modifier.width(if (stacked) 88.dp else 74.dp)) {
        val first = entry.partners.getOrNull(0)
        val second = entry.partners.getOrNull(1)
        Box(modifier = Modifier.align(Alignment.CenterStart)) {
            if (first != null) Face(c, entry.partnerNames[0], first) else Dashed(c, plus = false)
        }
        Box(modifier = Modifier.align(Alignment.CenterEnd)) {
            when {
                second != null -> Face(c, entry.partnerNames[1], second)
                else -> Dashed(c, plus = first != null, description = if (first != null) missing else null)
            }
        }
    }
}

@Composable
private fun Face(c: TreekinColors, name: String, person: org.folg.gedcom.model.Person) {
    Box(modifier = Modifier.size(44.dp).border(2.dp, c.surface, CircleShape)) {
        Portrait(name, person.id ?: name, 44.dp, photo = { MainPhoto(person) })
    }
}

@Composable
private fun Dashed(c: TreekinColors, plus: Boolean, description: String? = null) {
    val stroke = c.outlineStrong
    val density = LocalDensity.current
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(44.dp).clip(CircleShape).background(c.surface).drawBehind {
        val width = with(density) { 2.dp.toPx() }
        drawCircle(stroke, radius = size.minDimension / 2 - width / 2, center = Offset(size.width / 2, size.height / 2),
            style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(width * 2.5f, width * 2f))))
    }) {
        if (plus) Icon(Icons.Default.Add, description, tint = c.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

/** "Nikolai Petrov and Anna Orlova"; one partner alone; the children's names when there is no partner; [empty] for nobody. */
@Composable
private fun familyTitle(entry: FamilyEntry, empty: String): String {
    val names = entry.partnerNames
    return when {
        names.size == 2 -> stringResource(GR.string.geni_family_and, names[0], names[1])
        names.isNotEmpty() -> names.joinToString(", ")
        entry.childNames.isNotEmpty() -> entry.childNames.joinToString(", ")
        else -> empty
    }
}

/** "Married after 1958 · Tula · 3 children": the marriage or divorce, then what is missing, then the children; null if there is nothing to say. */
@Composable
private fun familySubtitle(entry: FamilyEntry): String? {
    val event = entry.event
    val date = remember(event) { event?.date?.let { ProfileOverviewModel.dateText(it) } }
    val eventText = when {
        event == null -> null
        event.divorce -> if (date != null) stringResource(GR.string.geni_families_divorced, date) else stringResource(GR.string.geni_families_divorced_plain)
        else -> if (date != null) stringResource(GR.string.geni_families_married, date) else stringResource(GR.string.geni_families_married_plain)
    }
    val nobody = entry.partners.isEmpty() && entry.children.isEmpty()
    val missing = when {
        nobody -> return stringResource(GR.string.geni_families_no_people)
        entry.partners.isEmpty() -> stringResource(GR.string.geni_families_parents_missing)
        entry.partners.size == 1 -> stringResource(GR.string.geni_families_partner_missing)
        else -> null
    }
    val kids = entry.children.size.takeIf { it > 0 }?.let { pluralStringResource(GR.plurals.geni_families_children, it, it) }
    return listOfNotNull(eventText, event?.place, missing, kids).joinToString(" · ").takeIf { it.isNotEmpty() }
}
