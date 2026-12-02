package app.familygem.geni.people

import android.widget.ImageView
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.familygem.R
import app.familygem.U
import app.familygem.geni.home.MainNavigationBar
import app.familygem.geni.home.MainTab
import app.familygem.util.FileUtil
import com.bumptech.glide.Glide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
    fun select(tab: MainTab)
}

/** Colors of the People design, light and dark (the dark ones follow Home's). */
internal class PeopleColors(
    val background: Color, val onBackground: Color, val variant: Color, val primary: Color, val container: Color, val card: Color,
    val amber: Color, val onAmber: Color, val accent: Color, val onAccent: Color, val outline: Color, val chip: Color,
    val navigation: Color, val tiles: List<Color>
) {
    companion object {
        val light = PeopleColors(Color(0xFFF6F8F3), Color(0xFF191D19), Color(0xFF414941), Color(0xFF2E6A3F), Color(0xFFE8EEE4), Color.White,
            Color(0xFFFFDDB0), Color(0xFF2A1800), Color(0xFFB7F0C0), Color(0xFF002110), Color(0xFFC9D2C6), Color.White, Color(0xFFE8EEE4),
            listOf(Color(0xFFDCE5F5), Color(0xFFC9D8BE), Color(0xFFFFDDB0), Color(0xFFB7F0C0)))
        val dark = PeopleColors(Color(0xFF101410), Color(0xFFE1E4DD), Color(0xFFC1C9BE), Color(0xFF9CDDAA), Color(0xFF232B25), Color(0xFF1A211C),
            Color(0xFF5A3A00), Color(0xFFFFDDB0), Color(0xFF14522C), Color(0xFFB7F0C0), Color(0xFF3B443C), Color(0xFF1A211C), Color(0xFF1D211D),
            listOf(Color(0xFF26364D), Color(0xFF2F3B31), Color(0xFF5A3A00), Color(0xFF14522C)))
    }
}

private val FilterSaver = listSaver<PeopleFilter, Any?>(
    save = { listOf(it.query, it.bornFrom, it.bornTo, it.place) },
    restore = { PeopleFilter(it[0] as String, it[1] as Int?, it[2] as Int?, it[3] as String) }
)
private val OrderSaver = listSaver<PeopleOrder?, Any?>(
    save = { listOf(it?.key?.name, it?.descending) },
    restore = { saved -> (saved[0] as String?)?.let { PeopleOrder(SortKey.valueOf(it), saved[1] as Boolean) } }
)

@Composable
internal fun PeopleTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val c = if (dark) PeopleColors.dark else PeopleColors.light
    val scheme = if (dark) darkColorScheme(primary = c.primary, secondaryContainer = c.accent, surface = c.background, onSurface = c.onBackground,
        surfaceContainerHigh = c.card)
    else lightColorScheme(primary = c.primary, secondaryContainer = c.accent, surface = c.background, onSurface = c.onBackground, surfaceContainerHigh = c.card)
    // The design uses plain letter spacing and a 1.2 line height, not the Material body defaults
    MaterialTheme(colorScheme = scheme, typography = app.familygem.geni.TreekinFont.typography(androidx.compose.ui.platform.LocalContext.current)) { ProvideTextStyle(TextStyle(fontFamily = app.familygem.geni.TreekinFont.family(androidx.compose.ui.platform.LocalContext.current), letterSpacing = 0.sp, lineHeight = 1.2.em)) { content() } }
}

/**
 * The People screen. Query, filters and sort survive a rotation; the list state follows the screen.
 * @param entries Everyone in the tree, null while they are being prepared
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PeopleScreen(
    entries: List<PersonEntry>?, syncStates: Map<String, PersonSync>, idsNumeric: Boolean, expert: Boolean,
    focusSearch: Boolean, onFocusSearchDone: () -> Unit, keyboardOpen: Boolean, actions: PeopleActions
) {
    val c = if (isSystemInDarkTheme()) PeopleColors.dark else PeopleColors.light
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
                contentPadding = PaddingValues(start = 16.dp, top = 24.dp, end = 16.dp, bottom = 96.dp)) {
                item {
                    Text(stringResource(GR.string.geni_home_nav_people), color = c.onBackground, fontSize = 34.sp, lineHeight = 1.2.em,
                        letterSpacing = (-0.5).sp, fontWeight = FontWeight(750), modifier = Modifier.semantics { heading() })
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
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }, containerColor = c.card) {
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
                        PersonRow(c, entry, order, syncStates[entry.person.id], actions, expert,
                            shape = RoundedCornerShape(topStart = if (index == 0) 28.dp else 0.dp, topEnd = if (index == 0) 28.dp else 0.dp,
                                bottomStart = if (index == shown.lastIndex) 28.dp else 0.dp, bottomEnd = if (index == shown.lastIndex) 28.dp else 0.dp),
                            first = index == 0, last = index == shown.lastIndex)
                    }
                }
            }
            FloatingActionButton(onClick = actions::add, containerColor = c.accent, contentColor = c.onAccent,
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
                Icon(Icons.Default.Add, contentDescription = stringResource(GR.string.geni_people_add))
            }
        }
        if (!keyboardOpen) MainNavigationBar(MainTab.PEOPLE, c.navigation, c.accent, c.onBackground, c.variant, actions::select)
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
private fun SearchField(c: PeopleColors, query: String, focusRequester: FocusRequester, onChange: (String) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val hint = stringResource(GR.string.geni_home_search)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(c.container)
            .padding(horizontal = 18.dp)) {
        Icon(Icons.Default.Search, null, tint = c.variant)
        BasicTextField(value = query, onValueChange = onChange, singleLine = true,
            textStyle = TextStyle(fontSize = 17.sp, color = c.onBackground), cursorBrush = SolidColor(c.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); keyboard?.hide() }),
            modifier = Modifier.weight(1f).heightIn(min = 44.dp).focusRequester(focusRequester).semantics { contentDescription = hint },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(hint, color = c.variant, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
            })
        if (query.isNotEmpty()) Box(contentAlignment = Alignment.Center,
            modifier = Modifier.size(40.dp).clip(CircleShape).clickable { onChange("") }) {
            Icon(Icons.Default.Close, stringResource(GR.string.geni_people_clear_search), tint = c.variant)
        }
    }
}

/** A chip of the design: 36 dp tall, with the accent fill when [selected]; [onClear] adds a cross that clears the value alone. */
@Composable
private fun Chip(c: PeopleColors, text: String, selected: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
                 onClick: (() -> Unit)? = null, onClear: (() -> Unit)? = null, clearLabel: String = text) {
    val shape = RoundedCornerShape(18.dp)
    var modifier = Modifier.defaultMinSize(minHeight = 36.dp).clip(shape)
        .background(if (selected) c.accent else c.chip, shape)
    if (!selected) modifier = modifier.border(1.dp, c.outline, shape)
    if (onClick != null) modifier = modifier.clickable(onClick = onClick)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.padding(start = 14.dp, end = if (onClear != null) 4.dp else 14.dp)) {
        if (icon != null) Icon(icon, null, tint = if (selected) c.onAccent else c.onBackground, modifier = Modifier.size(18.dp))
        Text(text, fontSize = 14.sp, fontWeight = if (selected) FontWeight(650) else FontWeight.Normal,
            color = if (selected) c.onAccent else c.onBackground, modifier = Modifier.padding(vertical = 8.dp))
        if (onClear != null) Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onClear)) {
            Icon(Icons.Default.Close, stringResource(GR.string.geni_people_clear_filter, clearLabel), tint = c.onAccent, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun Message(c: PeopleColors, title: String, hint: String?, loading: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp)) {
        if (loading) CircularProgressIndicator(color = c.primary, modifier = Modifier.size(32.dp))
        Text(title, color = c.onBackground, fontSize = 16.sp, fontWeight = FontWeight(650))
        if (hint != null) Text(hint, color = c.variant, fontSize = 14.sp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PersonRow(c: PeopleColors, entry: PersonEntry, order: PeopleOrder?, sync: PersonSync?, actions: PeopleActions, expert: Boolean,
                      shape: Shape, first: Boolean, last: Boolean) {
    val person = entry.person
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val name = U.properName(person)
    val life = remember(entry) { PeopleEntries.lifeLine(person) }
    val dates = when {
        life.birth != null && life.death != null -> life.birth + " – " + life.death
        life.birth != null -> stringResource(GR.string.geni_people_born_year, life.birth)
        life.death != null -> stringResource(GR.string.geni_people_died_year, life.death)
        else -> null
    }
    val details = listOfNotNull(dates, life.place).joinToString(" · ")
    // What the chosen sort adds to a row
    val sortValue = when (order?.key) {
        SortKey.ID -> person.id
        SortKey.RELATIVES -> entry.relatives.toString()
        SortKey.BIRTHDAY -> if (entry.birthday == Int.MIN_VALUE) null
        else if (entry.birthday == 0) stringResource(GR.string.geni_home_today) else pluralStringResource(GR.plurals.geni_people_birthday_days, -entry.birthday, -entry.birthday)
        else -> null
    }
    Box(modifier = Modifier.fillMaxWidth().background(c.card, shape).padding(start = 8.dp, end = 8.dp, top = if (first) 10.dp else 2.dp, bottom = if (last) 10.dp else 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(20.dp))
                .combinedClickable(onLongClickLabel = stringResource(R.string.modify), onLongClick = { menu = true }, onClick = { actions.open(person) })
                .padding(10.dp)) {
            Avatar(c, person, 48.dp)
            // Large text leaves the name no room beside the marks: they go under the name
            val stacked = LocalDensity.current.fontScale > 1.3f
            val marks = @Composable {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (sortValue != null) Text(sortValue, color = c.variant, fontSize = 12.sp)
                    when (sync) {
                        PersonSync.WAITING -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.Refresh, null, tint = c.variant, modifier = Modifier.size(14.dp))
                            Text(stringResource(GR.string.geni_backlog_waiting), color = c.variant, fontSize = 12.sp)
                        }
                        PersonSync.CONFLICT -> Badge(c, stringResource(GR.string.geni_people_conflict))
                        PersonSync.FAILED -> Badge(c, stringResource(GR.string.geni_backlog_failed))
                        null -> {}
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(name, color = c.onBackground, fontSize = 16.sp, fontWeight = FontWeight(650), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (details.isNotEmpty()) Text(details, color = c.variant, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (stacked && (sortValue != null || sync != null)) Box(modifier = Modifier.padding(top = 4.dp)) { marks() }
            }
            if (!stacked) marks()
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = c.card) {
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
private fun Badge(c: PeopleColors, text: String) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.heightIn(min = 24.dp).clip(RoundedCornerShape(12.dp)).background(c.amber).padding(horizontal = 8.dp)) {
        Text(text, color = c.onAmber, fontSize = 12.sp, fontWeight = FontWeight(650))
    }
}

/** The person's main photo over a tile with their initials, which shows when there is no photo. */
@Composable
private fun Avatar(c: PeopleColors, person: Person, size: Dp) {
    val name = U.properName(person)
    Box(modifier = Modifier.size(size).clip(CircleShape).background(c.tiles[person.id.hashCode().mod(c.tiles.size)]), contentAlignment = Alignment.Center) {
        Text(initials(name), color = if (isSystemInDarkTheme()) c.onBackground else Color(0xFF191D19), fontSize = (size.value * 0.34f).sp,
            fontWeight = FontWeight.Bold, maxLines = 1)
        val shown = remember { arrayOf<String?>(null) } // What the image shows: sync changes recompose rows, a photo must not flicker for that
        AndroidView(modifier = Modifier.fillMaxSize(), factory = { context ->
            ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        }, update = { image ->
            val key = person.id + "|" + FileUtil.selectMainMedia(person)?.media?.file
            if (key != shown[0]) {
                shown[0] = key
                // A recycled view may still be loading another person's photo, or running the fallback of a failed load
                (image.getTag(R.id.tag_job) as? Job)?.cancel()
                image.setTag(R.id.tag_job, null)
                Glide.with(image).clear(image)
                image.setImageDrawable(null)
                FileUtil.showMainMedia(person, image)
            }
        })
    }
}

private fun initials(name: String): String =
    name.split(' ').filter { it.isNotEmpty() && it[0].isLetterOrDigit() && '[' !in it && ']' !in it }.let { words ->
        when {
            words.isEmpty() -> "?"
            words.size == 1 -> words[0].take(1)
            else -> "" + words.first()[0] + words.last()[0]
        }
    }.uppercase()

@Composable
private fun BornDialog(c: PeopleColors, filter: PeopleFilter, onDismiss: () -> Unit, onApply: (Int?, Int?) -> Unit) {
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
