package app.familygem.geni.people

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import app.familygem.geni.edit.mirrored
import app.familygem.geni.profile.ProfileIcons
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.familygem.R
import app.familygem.U
import app.familygem.geni.ui.MainPhoto
import app.familygem.geni.ui.components.PersonRow as SharedPersonRow
import app.familygem.geni.ui.components.DrawerButton
import app.familygem.geni.ui.theme.SyncStatus
import app.familygem.geni.ui.theme.TreekinColors
import app.familygem.geni.ui.theme.TreekinTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.folg.gedcom.model.Person
import app.familygem.geni.R as GR

/** What the screen asks the fragment to do: everything that touches the tree, activities and the other screens. */
interface PeopleActions {
    fun open(person: Person)
    fun add()
    fun showDiagram(person: Person)
    fun showParents(person: Person)
    fun showSpouses(person: Person)
    fun edit(person: Person)
    fun editId(person: Person)
    fun delete(person: Person)
    /** The labels of the person's families as a child and as a partner (null if none), for the row menu. */
    fun familyLabels(person: Person): Array<String?>
    /** The people in the new order of an unfiltered list: the tree takes this order, as in the upstream list. */
    fun saveSort(people: List<Person>)
}

private val FilterSaver = listSaver<PeopleFilter, Any?>(
    save = { listOf(it.query, it.bornFrom, it.bornTo, it.place) },
    restore = { PeopleFilter(it[0] as String, it[1] as Int?, it[2] as Int?, it[3] as String) }
)
private val OrderSaver = listSaver<PeopleOrder?, Any?>(
    save = { listOf(it?.key?.name, it?.descending) },
    restore = { saved -> (saved[0] as String?)?.let { PeopleOrder(SortKey.valueOf(it), saved[1] as Boolean) } }
)

/**
 * The People screen. Query, filters and sort survive a rotation; the list state follows the screen.
 * @param entries Everyone in the tree, null while they are being prepared
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PeopleScreen(
    entries: List<PersonEntry>?, syncStates: Map<String, PersonSync>, idsNumeric: Boolean, expert: Boolean,
    focusSearch: Boolean, onFocusSearchDone: () -> Unit, actions: PeopleActions, openMenu: (() -> Unit)? = null,
    picking: Boolean = false, unavailable: Map<String, Unavailable> = emptyMap(), onBack: (() -> Unit)? = null
) {
    val c = TreekinTheme.colors
    var filter by rememberSaveable(stateSaver = FilterSaver) { mutableStateOf(PeopleFilter()) }
    var order by rememberSaveable(stateSaver = OrderSaver) { mutableStateOf<PeopleOrder?>(null) }
    var bornDialog by rememberSaveable { mutableStateOf(false) }
    var placeDialog by rememberSaveable { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }

    // Filtering and sorting run off the main thread. A new query, filter, order or list cancels the older run: it cannot publish
    var results by remember { mutableStateOf<List<PersonEntry>?>(null) }
    LaunchedEffect(entries, filter, order, idsNumeric) {
        val everyone = entries ?: return@LaunchedEffect
        delay(100) // Typing fast starts a run per letter: only the last one stays
        val found = withContext(Dispatchers.Default) {
            val filtered = PeopleSearch.filter(everyone, filter)
            ensureActive()
            PeopleSort.sort(filtered, order, idsNumeric)
        }
        ensureActive()
        results = found
    }

    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        if (focusSearch) {
            delay(250) // The fragment is still being added: its window takes the input focus a moment later
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
            onFocusSearchDone()
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(c.background)) {
        Box(modifier = Modifier.weight(1f)) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 24.dp + app.familygem.geni.ui.LocalStatusBar.current, end = 16.dp,
                    bottom = 96.dp + app.familygem.geni.ui.LocalBottomBar.current)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (openMenu != null) DrawerButton(openMenu)
                        if (onBack != null) Box(contentAlignment = Alignment.Center, modifier = Modifier.offset(x = (-12).dp).size(48.dp).clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onBack).testTag("people:back")) {
                            Icon(ProfileIcons.back, stringResource(GR.string.geni_profile_back), Modifier.size(22.dp).mirrored(), tint = c.onBackground)
                        }
                        Text(stringResource(if (picking) GR.string.geni_people_choose else GR.string.geni_home_nav_people), color = c.onBackground, style = TreekinTheme.typography.display,
                            modifier = Modifier.semantics { heading() }.offset(x = if (openMenu != null || onBack != null) (-8).dp else 0.dp))
                    }
                }
                item {
                    SearchField(c, filter.query, focusRequester, { filter = filter.copy(query = it) })
                }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 14.dp)) {
                        Chip(c, stringResource(GR.string.geni_people_on_device), selected = true, icon = Icons.Default.Check)
                        val born = when {
                            filter.bornFrom != null && filter.bornTo != null -> stringResource(GR.string.geni_people_born_range, filter.bornFrom!!, filter.bornTo!!)
                            filter.bornFrom != null -> stringResource(GR.string.geni_people_born_from, filter.bornFrom!!)
                            filter.bornTo != null -> stringResource(GR.string.geni_people_born_until, filter.bornTo!!)
                            else -> stringResource(GR.string.geni_people_born)
                        }
                        Chip(c, born, selected = filter.hasBorn, onClick = { bornDialog = true },
                            onClear = if (filter.hasBorn) ({ filter = filter.copy(bornFrom = null, bornTo = null) }) else null, clearLabel = born)
                        val place = if (filter.hasPlace) stringResource(GR.string.geni_people_place_value, filter.place.trim()) else stringResource(R.string.place)
                        Chip(c, place, selected = filter.hasPlace, onClick = { placeDialog = true },
                            onClear = if (filter.hasPlace) ({ filter = filter.copy(place = "") }) else null, clearLabel = place)
                        Box {
                            val current = order
                            Chip(c, if (current == null) stringResource(GR.string.geni_people_sort)
                            else stringResource(GR.string.geni_people_sort_by, sortLabel(current.key) + if (current.descending) " ↓" else " ↑"),
                                selected = current != null, onClick = { sortMenu = true })
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }, containerColor = c.surface) {
                                for (key in SortKey.entries) {
                                    if (key == SortKey.ID && !expert) continue
                                    DropdownMenuItem(text = {
                                        Text(sortLabel(key) + when {
                                            current?.key != key -> ""
                                            current.descending -> " ↓"
                                            else -> " ↑"
                                        }, fontWeight = if (current?.key == key) FontWeight.Bold else null)
                                    }, onClick = {
                                        sortMenu = false
                                        val next = current?.choose(key) ?: PeopleOrder(key)
                                        order = next
                                        // Only the whole tree, in the new order, is kept: a search or a filter is a view
                                        if (!filter.isFiltering && entries != null) actions.saveSort(PeopleSort.sort(entries, next, idsNumeric).map { it.person })
                                    })
                                }
                            }
                        }
                    }
                }
                val shown = results
                when {
                    entries == null || (entries.isNotEmpty() && shown == null) ->
                        item { Message(c, stringResource(GR.string.geni_people_loading), null, loading = true) }
                    entries.isEmpty() -> item { Message(c, stringResource(GR.string.geni_people_empty), null) }
                    shown!!.isEmpty() -> item { Message(c, stringResource(GR.string.geni_people_no_matches), stringResource(GR.string.geni_people_no_matches_hint)) }
                    else -> itemsIndexed(shown, key = { _, entry -> entry.person.id }) { index, entry ->
                        PersonRow(c, entry, order, syncStates[entry.person.id], actions, expert, picking, unavailable[entry.person.id],
                            shape = RoundedCornerShape(topStart = if (index == 0) 28.dp else 0.dp, topEnd = if (index == 0) 28.dp else 0.dp,
                                bottomStart = if (index == shown.lastIndex) 28.dp else 0.dp, bottomEnd = if (index == shown.lastIndex) 28.dp else 0.dp),
                            first = index == 0, last = index == shown.lastIndex)
                    }
                }
            }
            if (!picking) FloatingActionButton(onClick = actions::add, containerColor = c.primaryContainer, contentColor = c.onPrimaryContainer,
                modifier = Modifier.align(Alignment.BottomEnd).padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + app.familygem.geni.ui.LocalBottomBar.current)) {
                Icon(Icons.Default.Add, contentDescription = stringResource(GR.string.geni_people_add))
            }
        }
    }

    if (bornDialog) BornDialog(c, filter, onDismiss = { bornDialog = false }, onApply = { from, to ->
        filter = filter.copy(bornFrom = from, bornTo = to)
        bornDialog = false
    })
    if (placeDialog) PlaceDialog(filter.place, onDismiss = { placeDialog = false }, onApply = {
        filter = filter.copy(place = it)
        placeDialog = false
    })
}

@Composable
private fun sortLabel(key: SortKey) = stringResource(when (key) {
    SortKey.ID -> R.string.id
    SortKey.SURNAME -> R.string.surname
    SortKey.DATE -> R.string.date
    SortKey.AGE -> R.string.age
    SortKey.BIRTHDAY -> R.string.birthday
    SortKey.RELATIVES -> R.string.number_relatives
})

@Composable
internal fun SearchField(c: TreekinColors, query: String, focusRequester: FocusRequester, onChange: (String) -> Unit,
                         hint: String = stringResource(GR.string.geni_home_search)) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(c.container)
            .padding(horizontal = 18.dp)) {
        Icon(Icons.Default.Search, null, tint = c.onSurfaceVariant)
        BasicTextField(value = query, onValueChange = onChange, singleLine = true,
            textStyle = TreekinTheme.typography.body.copy(color = c.onBackground), cursorBrush = SolidColor(c.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); keyboard?.hide() }),
            modifier = Modifier.weight(1f).heightIn(min = 44.dp).focusRequester(focusRequester).semantics { contentDescription = hint },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(hint, color = c.onSurfaceVariant, style = TreekinTheme.typography.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
            })
        if (query.isNotEmpty()) Box(contentAlignment = Alignment.Center,
            modifier = Modifier.size(40.dp).clip(CircleShape).clickable { onChange("") }) {
            Icon(Icons.Default.Close, stringResource(GR.string.geni_people_clear_search), tint = c.onSurfaceVariant)
        }
    }
}

/** A chip of the design: 36 dp tall, with the accent fill when [selected]; [onClear] adds a cross that clears the value alone. */
@Composable
internal fun Chip(c: TreekinColors, text: String, selected: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
                 onClick: (() -> Unit)? = null, onClear: (() -> Unit)? = null, clearLabel: String = text) {
    val shape = RoundedCornerShape(18.dp)
    var modifier = Modifier.defaultMinSize(minHeight = 36.dp).clip(shape)
        .background(if (selected) c.primaryContainer else c.surface, shape)
    if (!selected) modifier = modifier.border(1.dp, c.outline, shape)
    if (onClick != null) modifier = modifier.clickable(onClick = onClick)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.padding(start = 14.dp, end = if (onClear != null) 4.dp else 14.dp)) {
        if (icon != null) Icon(icon, null, tint = if (selected) c.onPrimaryContainer else c.onBackground, modifier = Modifier.size(18.dp))
        Text(text, style = if (selected) TreekinTheme.typography.supportingStrong else TreekinTheme.typography.supporting,
            color = if (selected) c.onPrimaryContainer else c.onBackground, modifier = Modifier.padding(vertical = 8.dp))
        if (onClear != null) Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onClear)) {
            Icon(Icons.Default.Close, stringResource(GR.string.geni_people_clear_filter, clearLabel), tint = c.onPrimaryContainer, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun Message(c: TreekinColors, title: String, hint: String?, loading: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp)) {
        if (loading) CircularProgressIndicator(color = c.primary, modifier = Modifier.size(32.dp))
        Text(title, color = c.onBackground, style = TreekinTheme.typography.bodyStrong)
        if (hint != null) Text(hint, color = c.onSurfaceVariant, style = TreekinTheme.typography.supporting)
    }
}

/** A person of the list: the shared [app.familygem.geni.ui.components.PersonRow] on its slice of the list card, with the long-press menu. */
@Composable
private fun PersonRow(c: TreekinColors, entry: PersonEntry, order: PeopleOrder?, sync: PersonSync?, actions: PeopleActions, expert: Boolean, picking: Boolean, unavailable: Unavailable?,
                      shape: Shape, first: Boolean, last: Boolean) {
    val person = entry.person
    val resources = LocalResources.current
    var menu by remember { mutableStateOf(false) }
    val life = remember(entry) { PeopleEntries.lifeLine(person) }
    val details = PeopleEntries.details(life, { resources.getString(GR.string.geni_people_born_year, it) }, { resources.getString(GR.string.geni_people_died_year, it) })
    // What the chosen sort adds to a row
    val sortValue = when (order?.key) {
        SortKey.ID -> person.id
        SortKey.RELATIVES -> entry.relatives.toString()
        SortKey.BIRTHDAY -> if (entry.birthday == Int.MIN_VALUE) null
        else if (entry.birthday == 0) stringResource(GR.string.geni_home_today) else pluralStringResource(GR.plurals.geni_people_birthday_days, -entry.birthday, -entry.birthday)
        else -> null
    }
    Box(modifier = Modifier.testTag("people:row").fillMaxWidth().background(c.surface, shape).padding(start = 8.dp, end = 8.dp, top = if (first) 10.dp else 2.dp, bottom = if (last) 10.dp else 2.dp)) {
        val reason = unavailable?.let { stringResource(when (it) {
            Unavailable.SELF -> GR.string.geni_people_unavailable_self
            Unavailable.RELATIVE -> GR.string.geni_people_unavailable_relative
            Unavailable.ANCESTOR -> GR.string.geni_people_unavailable_ancestor
            Unavailable.DESCENDANT -> GR.string.geni_people_unavailable_descendant
            Unavailable.IN_FAMILY -> GR.string.geni_people_unavailable_in_family
        }) }
        SharedPersonRow(U.properName(person), person.id, details = details, trailing = reason ?: sortValue, enabled = unavailable == null, photo = { MainPhoto(person) },
            sync = when (sync) {
                PersonSync.WAITING -> SyncStatus.WAITING
                PersonSync.CONFLICT -> SyncStatus.CONFLICT
                PersonSync.FAILED -> SyncStatus.FAILED
                null -> null
            },
            onClick = { actions.open(person) }, onLongClick = if (picking || unavailable != null) null else ({ menu = true }), longClickLabel = if (picking) null else stringResource(R.string.modify))
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = c.surface) {
            val families = remember(menu) { if (menu) actions.familyLabels(person) else arrayOfNulls(2) }
            @Composable
            fun entryItem(text: String, action: () -> Unit) = DropdownMenuItem(text = { Text(text) }, onClick = { menu = false; action() })
            entryItem(stringResource(R.string.diagram)) { actions.showDiagram(person) }
            families[0]?.let { entryItem(it) { actions.showParents(person) } }
            families[1]?.let { entryItem(it) { actions.showSpouses(person) } }
            entryItem(stringResource(R.string.modify)) { actions.edit(person) }
            if (expert) entryItem(stringResource(R.string.edit_id)) { actions.editId(person) }
            entryItem(stringResource(R.string.delete)) { actions.delete(person) }
        }
    }
}

@Composable
private fun BornDialog(c: TreekinColors, filter: PeopleFilter, onDismiss: () -> Unit, onApply: (Int?, Int?) -> Unit) {
    var from by rememberSaveable { mutableStateOf(filter.bornFrom?.toString() ?: "") }
    var to by rememberSaveable { mutableStateOf(filter.bornTo?.toString() ?: "") }
    val fromYear = from.toIntOrNull()
    val toYear = to.toIntOrNull()
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(GR.string.geni_people_born_title)) }, text = {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(from, { from = it.filter(Char::isDigit).take(4) }, label = { Text(stringResource(GR.string.geni_people_year_from)) },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            OutlinedTextField(to, { to = it.filter(Char::isDigit).take(4) }, label = { Text(stringResource(GR.string.geni_people_year_to)) },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
        }
    }, confirmButton = {
        TextButton(onClick = {
            // A range typed the wrong way round still means the years between
            if (fromYear != null && toYear != null && fromYear > toYear) onApply(toYear, fromYear) else onApply(fromYear, toYear)
        }) { Text(stringResource(GR.string.geni_people_apply)) }
    }, dismissButton = {
        Row {
            TextButton(onClick = { onApply(null, null) }) { Text(stringResource(GR.string.geni_people_clear)) }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    })
}

@Composable
private fun PlaceDialog(place: String, onDismiss: () -> Unit, onApply: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(place) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(GR.string.geni_people_place_title)) }, text = {
        OutlinedTextField(text, { text = it }, singleLine = true, label = { Text(stringResource(R.string.place)) }, modifier = Modifier.fillMaxWidth())
    }, confirmButton = {
        TextButton(onClick = { onApply(text.trim()) }) { Text(stringResource(GR.string.geni_people_apply)) }
    }, dismissButton = {
        Row {
            TextButton(onClick = { onApply("") }) { Text(stringResource(GR.string.geni_people_clear)) }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    })
}
