package app.familygem.geni.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.familygem.DateConverter
import app.familygem.geni.R
import app.familygem.geni.map.LocationParts
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.R as AppR

/** What the event editor offers besides date and place. */
internal class EventEditorOptions(
    /** The occupation: a value, no date or place unless the fact has them. */
    val value: Boolean = false,
    /** The cause of a death, on the event itself (direct entry; the profile form has it in its Life events card). */
    val cause: Boolean = false,
    /** Opens the event's notes, sources and media (direct entry: the full detail screen underneath). */
    val onLocal: (() -> Unit)? = null
)

/** The label of an event tag. */
@Composable
internal fun eventLabel(tag: String): String = stringResource(
    when (tag) {
        "BIRT" -> AppR.string.birth
        "BAPM" -> R.string.geni_baptism
        "DEAT" -> AppR.string.death
        "BURI" -> AppR.string.burial
        "OCCU" -> AppR.string.occupation
        "MARR" -> AppR.string.marriage
        "DIV" -> AppR.string.divorce
        else -> AppR.string.event
    }
)

/** The date as the app writes it ("between 1937 and 1938"); null for none. A text it cannot read is shown as it is. */
internal fun dateText(gedcom: String): String? {
    if (gedcom.isBlank()) return null
    return runCatching { DateConverter(gedcom).writeDateLong() }.getOrNull()?.ifBlank { null } ?: gedcom
}

/** "between 1937 and 1938 · Kazan": the summary of an event row. */
internal fun eventSummary(draft: EventDraft): String? = listOfNotNull(
    dateText(draft.date.gedcom()), draft.location.joined, draft.value.trim().ifEmpty { null }
).joinToString(" · ").ifEmpty { null }

/** The cards of an event: Date, Place, Description (a new local note) and what stays on this device. */
@Composable
internal fun EventEditorCards(
    draft: EventDraft, errors: Set<EventError>, onChange: (EventDraft) -> Unit, options: EventEditorOptions = EventEditorOptions(),
    compact: Boolean = false
) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    val gap = EditDimens.cardGap
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        if (options.value) EditCard(stringResource(R.string.geni_edit_value)) {
            EditField(eventLabel(draft.tag), draft.value, { onChange(draft.copy(value = it)) }, tag = "event:value",
                capitalization = KeyboardCapitalization.Sentences)
        }
        // Geni stores only the value of an occupation: a local date or place of it stays in "All details"
        val showDatePlace = !options.value
        if (showDatePlace) DateCard(draft, errors, onChange, compact)
        if (showDatePlace) PlaceCard(draft, errors, onChange, compact)
        if (options.cause) EditCard(stringResource(R.string.geni_cause_of_death)) {
            EditField(stringResource(R.string.geni_cause_of_death), draft.cause, { onChange(draft.copy(cause = it)) }, tag = "event:cause",
                capitalization = KeyboardCapitalization.Sentences)
        }
        EditCard(stringResource(R.string.geni_edit_note)) {
            EditField(stringResource(R.string.geni_edit_note_storage), draft.note, { onChange(draft.copy(note = it)) }, tag = "event:note",
                lines = 3, capitalization = KeyboardCapitalization.Sentences)
        }
        if (draft.notes + draft.sources + draft.media > 0 || options.onLocal != null) {
            EditCard(stringResource(R.string.geni_edit_local_title), container = c.container, titleColor = c.onBackground) {
                Text(stringResource(R.string.geni_edit_local_text), style = t.supporting, color = c.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                LocalChips(draft, options.onLocal)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocalChips(draft: EventDraft, onLocal: (() -> Unit)?) {
    val labels = buildList {
        if (draft.notes > 0) add(stringResource(R.string.geni_edit_local_notes, draft.notes))
        if (draft.sources > 0) add(stringResource(R.string.geni_edit_local_sources, draft.sources))
        if (draft.media > 0) add(stringResource(R.string.geni_edit_local_media, draft.media))
        if (onLocal != null) add(stringResource(R.string.geni_edit_all_details))
    }
    val c = TreekinTheme.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (label in labels) Box(
            Modifier.defaultMinSize(minHeight = 48.dp).padding(vertical = 4.dp).clip(TreekinTheme.shapes.chip).background(c.surface)
                .then(if (onLocal != null) Modifier.clickable(role = Role.Button, onClick = onLocal) else Modifier)
                .heightIn(min = 40.dp).padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) { Text(label, style = TreekinTheme.typography.supportingStrong, color = c.onBackground) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DateCard(draft: EventDraft, errors: Set<EventError>, onChange: (EventDraft) -> Unit, compact: Boolean) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    val date = draft.date
    fun set(d: DateDraft) = onChange(draft.copy(date = d))
    val dateError = when {
        EventError.DATE_NOT_SUPPORTED in errors -> stringResource(R.string.geni_date_not_supported)
        EventError.DATE_INCOMPLETE in errors -> stringResource(R.string.geni_date_incomplete)
        else -> null
    }
    EditCard(stringResource(R.string.geni_edit_date)) {
        val local = draft.local
        val modes = listOf(
            DateMode.EXACT to stringResource(R.string.geni_edit_exact), DateMode.BEFORE to stringResource(AppR.string.before),
            DateMode.AFTER to stringResource(AppR.string.after), DateMode.BETWEEN to stringResource(AppR.string.between),
            DateMode.FROM_TO to stringResource(R.string.geni_edit_from_to)
        ) + if (local) listOf( // Geni reads no open period and no phrase: only a local tree offers them
            DateMode.FROM to stringResource(AppR.string.from), DateMode.TO to stringResource(AppR.string.to),
            DateMode.INTERPRETED to stringResource(AppR.string.interpreted), DateMode.PHRASE to stringResource(AppR.string.date_phrase)
        ) else emptyList()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((mode, label) in modes) ModeChip(label, date.mode == mode, "date:mode:${mode.name}") { set(date.withMode(mode)) }
        }
        Spacer(Modifier.height(14.dp))
        if (date.mode == DateMode.PHRASE) {
            EditField(stringResource(AppR.string.date_phrase), date.text, { set(date.copy(text = it)) }, tag = "date:phrase")
        } else if (date.mode == DateMode.TEXT) {
            Text(stringResource(R.string.geni_edit_kept_as, date.text), style = t.supporting, color = c.onSurfaceVariant,
                modifier = Modifier.testTag("event:dateText"))
        } else {
            val range = date.mode == DateMode.BETWEEN || date.mode == DateMode.FROM_TO
            if (range) Text(stringResource(AppR.string.from), style = t.caption.copy(fontWeight = FontWeight.SemiBold), color = c.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp))
            PointFields(date.start, "start", { set(date.copy(start = it)) }, local)
            // An interpreted date is a date with the phrase it was read from: "INT 1900 (about then)"
            if (date.mode == DateMode.INTERPRETED) EditField(stringResource(AppR.string.date_phrase), date.text, { set(date.copy(text = it)) },
                Modifier.padding(top = 10.dp), tag = "date:phrase")
            if (range) {
                Spacer(Modifier.height(14.dp))
                Text(stringResource(AppR.string.to), style = t.caption.copy(fontWeight = FontWeight.SemiBold), color = c.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp))
                PointFields(date.end, "end", { set(date.copy(end = it)) }, local)
            }
        }
        val shown = dateText(date.gedcom())
        if (shown != null) {
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().clip(TreekinTheme.shapes.field).background(c.container).padding(horizontal = 14.dp, vertical = 12.dp)) {
                Text(buildAnnotatedString {
                    append(stringResource(R.string.geni_edit_shown_as))
                    append(" ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = c.onBackground)) { append(shown) }
                }, style = t.supporting, color = c.onSurfaceVariant, modifier = Modifier.testTag("event:shownAs"))
            }
        }
        if (dateError != null) Text(dateError, style = t.caption, color = c.error, modifier = Modifier.padding(top = 6.dp).testTag("event:dateError"))
    }
}

@Composable
private fun ModeChip(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    val c = TreekinTheme.colors
    Row(
        Modifier.defaultMinSize(minHeight = 48.dp).padding(vertical = 4.dp).clip(TreekinTheme.shapes.chip)
            .background(if (selected) c.primaryContainer else c.surface)
            .then(if (selected) Modifier else Modifier.border(1.dp, c.outline, TreekinTheme.shapes.chip))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick).testTag(tag)
            .heightIn(min = 40.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (selected) Icon(EditIcons.check, null, tint = c.onPrimaryContainer, modifier = Modifier.size(16.dp))
        Text(label, style = if (selected) TreekinTheme.typography.supportingStrong else TreekinTheme.typography.supporting,
            color = if (selected) c.onPrimaryContainer else c.onBackground)
    }
}

/** Day, month and year of one end, and its "about" box. */
@Composable
private fun PointFields(point: DatePoint, tag: String, onChange: (DatePoint) -> Unit, local: Boolean = false) {
    val c = TreekinTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EditField(stringResource(R.string.geni_edit_day), point.day, { onChange(point.copy(day = it.filter(Char::isDigit).take(2))) },
            Modifier.weight(1f), tag = "date:$tag:day", placeholder = "—", keyboard = KeyboardType.Number)
        MonthField(point.month, { onChange(point.copy(month = it)) }, Modifier.weight(1f), "date:$tag:month")
        EditField(stringResource(R.string.geni_edit_year), point.year, { onChange(point.copy(year = it.filter(Char::isDigit).take(4))) },
            Modifier.weight(1f), tag = "date:$tag:year", placeholder = "—", keyboard = KeyboardType.Number)
    }
    // One qualifier at most: about, and for a local tree estimated or calculated (GEDCOM ABT, EST, CAL)
    @Composable
    fun qualifier(checked: Boolean, label: String, testTag: String, set: (Boolean) -> DatePoint) = Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onChange(set(it)) })
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked, null, colors = CheckboxDefaults.colors(checkedColor = c.primary, uncheckedColor = c.outlineStrong, checkmarkColor = c.onPrimary))
        Text(label, style = TreekinTheme.typography.body.copy(fontSize = TreekinTheme.typography.body.fontSize * 0.9375f),
            color = c.onBackground, modifier = Modifier.padding(start = 8.dp))
    }
    qualifier(point.circa, stringResource(R.string.geni_edit_approximate), "date:$tag:circa") { point.copy(circa = it, qualifier = "") }
    if (local) {
        qualifier(point.qualifier == "EST", stringResource(AppR.string.estimated), "date:$tag:est") { point.copy(circa = false, qualifier = if (it) "EST" else "") }
        qualifier(point.qualifier == "CAL", stringResource(AppR.string.calculated), "date:$tag:cal") { point.copy(circa = false, qualifier = if (it) "CAL" else "") }
    }
}

/** The month as a field that opens the list of months. */
@Composable
private fun MonthField(month: Int, onChange: (Int) -> Unit, modifier: Modifier, tag: String) {
    val c = TreekinTheme.colors
    val names = remember { java.text.DateFormatSymbols.getInstance().months.filter { it.isNotEmpty() } }
    var open by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(R.string.geni_edit_month)
    Column(modifier) {
        Text(label, style = EditText.fieldLabel, color = c.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
        Box {
            Box(
                Modifier.fillMaxWidth().heightIn(min = EditDimens.fieldHeight).clip(TreekinTheme.shapes.field).background(c.container)
                    .clickable(role = Role.DropdownList) { open = true }.padding(horizontal = 14.dp, vertical = 8.dp)
                    .semantics { contentDescription = label; stateDescription = names.getOrNull(month - 1) ?: "—" }.testTag(tag),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(names.getOrNull(month - 1)?.take(3) ?: "—", style = TreekinTheme.typography.body,
                    color = if (month == 0) c.onSurfaceVariant else c.onBackground, maxLines = 1)
            }
            DropdownMenu(open, { open = false }) {
                DropdownMenuItem({ Text("—") }, { onChange(0); open = false })
                names.forEachIndexed { i, name -> DropdownMenuItem({ Text(name) }, { onChange(i + 1); open = false }, Modifier.testTag("$tag:${i + 1}")) }
            }
        }
    }
}

@Composable
private fun PlaceCard(draft: EventDraft, errors: Set<EventError>, onChange: (EventDraft) -> Unit, compact: Boolean) {
    val c = TreekinTheme.colors
    fun set(key: String, value: String) = onChange(draft.copy(place = draft.place + (key to value)))
    @Composable
    fun field(key: String, label: Int, modifier: Modifier = Modifier, placeholder: String? = null, error: String? = null, number: Boolean = false) =
        EditField(stringResource(label), draft.part(key), { set(key, it) }, modifier, tag = "place:$key", placeholder = placeholder,
            // Text, not Decimal: Compose has no signed number keyboard, and a decimal one may have no minus for southern or western coordinates
            error = error, keyboard = if (number) KeyboardType.Ascii else KeyboardType.Text)
    val placeError = when {
        EventError.VERSION_NOT_LOADED in errors -> stringResource(R.string.geni_version_not_loaded)
        EventError.COORDINATES_NEED_PLACE in errors -> stringResource(R.string.geni_coordinates_need_place)
        else -> null
    }
    EditCard(stringResource(R.string.geni_edit_place)) {
        Column(verticalArrangement = Arrangement.spacedBy(EditDimens.fieldGap)) {
            field(LocationParts.PLACE_NAME, R.string.geni_place_name, placeholder = stringResource(R.string.geni_edit_place_hint))
            // A local tree keeps the GEDCOM place as one text: no parts, no address or map point
            if (!draft.local) {
                FieldPair({ field("city", R.string.geni_city, it) }, { field("county", R.string.geni_county, it) })
                FieldPair({ field("state", R.string.geni_state, it) }, { field("country", R.string.geni_country, it) })
                if (draft.showAddress) {
                    field("street_address1", R.string.geni_street_address1)
                    field("street_address2", R.string.geni_street_address2)
                    field("street_address3", R.string.geni_street_address3)
                    val coordinate = stringResource(R.string.geni_coordinate_not_valid)
                    FieldPair(
                        { field(LocationParts.LATITUDE, R.string.geni_latitude, it, error = coordinate.takeIf { EventError.LATITUDE in errors }, number = true) },
                        { field(LocationParts.LONGITUDE, R.string.geni_longitude, it, error = coordinate.takeIf { EventError.LONGITUDE in errors }, number = true) }
                    )
                } else EditTextAction(stringResource(R.string.geni_edit_address), EditIcons.plus, { onChange(draft.copy(showAddress = true)) },
                    Modifier.testTag("place:address"))
            }
            if (placeError != null) Text(placeError, style = TreekinTheme.typography.caption, color = c.error,
                modifier = Modifier.semantics { this.error(placeError) }.testTag("place:error"))
        }
    }
}
