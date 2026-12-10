package app.familygem.geni.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.familygem.geni.R
import app.familygem.geni.map.GeniLocales
import app.familygem.geni.map.LocaleName
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.R as AppR

/** What the screen asks the host to do. */
internal interface EditProfileActions {
    fun close()
    fun save()
    /** Done in the event editor: true when it closed (no errors). */
    fun applyEvent(): Boolean
}

/** Where the form puts the focus after a refused Save: the tag of the first wrong field. */
internal fun focusTag(error: ProfileError): String = when (error) {
    is ProfileError.Date -> "row:${error.tag}"
    is ProfileError.Event -> "row:${error.tag}"
    ProfileError.Email -> "field:email"
    ProfileError.FirstName -> "field:${ProfileKey.FIRST}"
}

/** "Russian" and "Русский" for a Geni locale code, from Geni's catalog ("Russian - Русский (ru)"). */
internal fun localeNames(code: String): Pair<String, String?> {
    val label = GeniLocales.label(code).removeSuffix(" ($code)")
    return label.substringBefore(" - ") to label.substringAfter(" - ", "").ifEmpty { null }
}

/** "RU", "ZH-TW": the badge of a locale code. */
internal fun localeBadge(code: String) = code.uppercase()

/**
 * The Edit profile screen of a Geni tree: the profile form, and over it the language or event editor. On a wide window (840 dp and
 * more) the event editor sits beside the form, as in the tablet artboard, with the same state, so the selected event and its unsaved
 * values stay when the window changes between the layouts.
 */
@Composable
internal fun EditProfileScreen(model: EditProfileViewModel, title: String, actions: EditProfileActions, subtitle: String? = null) {
    val state = model.state ?: return
    val c = TreekinTheme.colors
    // Another row while an event is open beside the form: the open one is applied first, and stays open with its errors if it cannot be
    val openEvent = { tag: String -> if (model.state?.event == null || actions.applyEvent()) model.openEvent(tag) }
    // The same for a language: the event open beside the form goes into the draft before the language editor replaces it
    val openLocale = { code: String? -> if (model.state?.event == null || actions.applyEvent()) model.openLocale(code) }
    BoxWithConstraints(Modifier.fillMaxSize().background(c.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
        val wide = maxWidth >= 840.dp
        val locale = state.locale
        val event = state.event
        when {
            locale != null -> LocaleEditor(model, state, locale)
            event != null && !wide -> Column(Modifier.fillMaxSize()) {
                EditHeader(eventLabel(event.tag), EditIcons.back, stringResource(R.string.geni_edit_back), model::closeChild,
                    stringResource(AppR.string.done), { actions.applyEvent() })
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = EditDimens.gutter)
                    .padding(top = 8.dp, bottom = 24.dp)) {
                    EventEditorCards(event, state.eventErrors, { d -> model.update { it.copy(event = d) } })
                }
            }
            wide -> Column(Modifier.fillMaxSize()) {
                EditHeader(title, EditIcons.close, stringResource(R.string.geni_edit_close), actions::close,
                    stringResource(if (state.draft.isNew) AppR.string.add else AppR.string.save), actions::save, height = 80.dp,
                    modifier = Modifier.padding(horizontal = 12.dp), subtitle = subtitle)
                Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Box(Modifier.weight(1f).fillMaxHeight()) { ProfileForm(model, state, openEvent, openLocale, selected = event?.tag, gutter = 0.dp) }
                    if (event != null) Column(
                        Modifier.width(476.dp).fillMaxHeight().verticalScroll(rememberScrollState())
                            .padding(bottom = 24.dp)
                    ) {
                        EventEditorCards(event, state.eventErrors, { d -> model.update { it.copy(event = d) } })
                    }
                }
            }
            else -> Column(Modifier.fillMaxSize()) {
                EditHeader(if (state.draft.isNew) title else stringResource(R.string.geni_edit_title), EditIcons.close, stringResource(R.string.geni_edit_close), actions::close,
                    stringResource(if (state.draft.isNew) AppR.string.add else AppR.string.save), actions::save, subtitle = subtitle)
                ProfileForm(model, state, openEvent, openLocale, selected = null)
            }
        }
        if (state.pickingLocale) LocalePicker(state.draft, state.locale?.code, model::chooseLocale) { model.update { it.copy(pickingLocale = false) } }
    }
}

@Composable
private fun ProfileForm(model: EditProfileViewModel, state: EditState, openEvent: (String) -> Unit, openLocale: (String?) -> Unit, selected: String?, gutter: androidx.compose.ui.unit.Dp = EditDimens.gutter) {
    val draft = state.draft
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    val scroll = rememberScrollState()
    val emailFocus = remember { FocusRequester() }
    val firstFocus = remember { FocusRequester() }
    fun set(key: String) = { value: String -> model.updateDraft { it.with(key, value) } }
    val errors = state.errors
    LaunchedEffect(errors) {
        when (errors.firstOrNull()) {
            ProfileError.Email -> runCatching { emailFocus.requestFocus() }
            ProfileError.FirstName -> runCatching { firstFocus.requestFocus() }
            else -> Unit
        }
    }
    @Composable
    fun field(key: String, label: Int, modifier: Modifier = Modifier, placeholder: String? = null, noSlash: Boolean = true) =
        if (key == ProfileKey.FIRST) EditField(stringResource(label), draft[key], set(key), modifier, tag = "field:$key", placeholder = placeholder, noSlash = noSlash,
            focus = firstFocus, error = if (ProfileError.FirstName in errors) stringResource(R.string.geni_first_name_required) else null)
        else EditField(stringResource(label), draft[key], set(key), modifier, tag = "field:$key", placeholder = placeholder, noSlash = noSlash)

    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = gutter).padding(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(EditDimens.cardGap)
    ) {
        if (errors.isNotEmpty()) Text(stringResource(R.string.geni_edit_errors), style = t.supportingStrong, color = c.error,
            modifier = Modifier.padding(horizontal = 4.dp).testTag("edit:errors"))
        val adding = draft.newRelative
        if (adding && draft.lineageOffered) EditCard(stringResource(R.string.geni_edit_relationship)) {
            SegmentedChoice(
                listOf(Triple<String?, Int, String>(null, R.string.geni_lineage_biological, "lineage:birth"), Triple("adopted", R.string.geni_lineage_adopted, "lineage:adopted"),
                    Triple("foster", R.string.geni_lineage_foster, "lineage:foster")), draft.lineage
            ) { value -> model.updateDraft { it.copy(lineage = value) } }
            Text(stringResource(R.string.geni_lineage_note), style = t.caption, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
        }
        // A new relative starts with the three names; the rest of the name fields and the languages follow "More name fields"
        val extraNames = listOf(ProfileKey.BIRTH_SURNAME, ProfileKey.TITLE, ProfileKey.SUFFIX, ProfileKey.NICKNAMES, ProfileKey.DISPLAY).any { draft[it].isNotBlank() } || draft.locales.isNotEmpty()
        var moreNames by rememberSaveable { mutableStateOf(false) }
        val allNames = !adding || moreNames || extraNames
        EditCard(stringResource(R.string.geni_edit_name)) {
            Column(verticalArrangement = Arrangement.spacedBy(EditDimens.fieldGap)) {
                if (!adding) {
                    FieldPair({ field(ProfileKey.FIRST, R.string.geni_first_name, it) }, { field(ProfileKey.MIDDLE, R.string.geni_middle_name, it) })
                    FieldPair({ field(ProfileKey.LAST, R.string.geni_last_name, it) }, { field(ProfileKey.BIRTH_SURNAME, R.string.geni_birth_surname, it) })
                    // The name title is a Geni field: a local tree has the suffix alone
                    if (draft.local) field(ProfileKey.SUFFIX, AppR.string.suffix, placeholder = stringResource(R.string.geni_edit_suffix_hint), noSlash = false)
                    else FieldPair({ field(ProfileKey.TITLE, R.string.geni_name_title, it, noSlash = false) },
                        { field(ProfileKey.SUFFIX, AppR.string.suffix, it, stringResource(R.string.geni_edit_suffix_hint), noSlash = false) })
                } else {
                    FieldPair({ field(ProfileKey.FIRST, R.string.geni_first_name, it) }, { field(ProfileKey.MIDDLE, R.string.geni_middle_name, it) })
                    field(ProfileKey.LAST, R.string.geni_last_name)
                    if (allNames) {
                        FieldPair({ field(ProfileKey.BIRTH_SURNAME, R.string.geni_birth_surname, it) }, { field(ProfileKey.TITLE, R.string.geni_name_title, it, noSlash = false) })
                        field(ProfileKey.SUFFIX, AppR.string.suffix, placeholder = stringResource(R.string.geni_edit_suffix_hint), noSlash = false)
                    }
                }
                if (allNames) {
                    field(ProfileKey.NICKNAMES, R.string.geni_also_known_as, noSlash = false)
                    val shown = listOf(draft[ProfileKey.FIRST], draft[ProfileKey.MIDDLE], draft[ProfileKey.LAST]).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
                    if (!draft.local) field(ProfileKey.DISPLAY, R.string.geni_display_name, placeholder = shown.ifEmpty { null }?.let { stringResource(R.string.geni_edit_display_hint, it) }, noSlash = false)
                }
            }
            if (!allNames) EditTextAction(stringResource(R.string.geni_edit_more_names), EditIcons.plus, { moreNames = true }, Modifier.testTag("name:more"))
        }
        if (draft.localesShown && allNames) EditCard(stringResource(R.string.geni_edit_locales)) {
            draft.locales.forEachIndexed { i, locale ->
                if (i > 0) Divider()
                val (name, _) = localeNames(locale.code)
                val parts = locale.name()
                val full = listOf(LocaleName.FIRST, LocaleName.MIDDLE, LocaleName.LAST).mapNotNull { parts[it] }.joinToString(" ")
                    .ifEmpty { parts[LocaleName.DISPLAY] ?: stringResource(R.string.geni_edit_locale_empty) }
                EditRow(full, name, { openLocale(locale.code) }, leading = { CodeBadge(localeBadge(locale.code)) }, tag = "locale:${locale.code}")
            }
            if (draft.locales.isNotEmpty()) Divider()
            Spacer(Modifier.height(4.dp))
            EditTextAction(stringResource(R.string.geni_locales_add), EditIcons.plus, { openLocale(null) }, Modifier.testTag("locale:add"))
        }
        EditCard(stringResource(R.string.geni_edit_sex)) {
            SegmentedChoice(listOf(Triple("M", AppR.string.male, "sex:M"), Triple("F", AppR.string.female, "sex:F"), Triple("U", AppR.string.unknown, "sex:U")), draft.sex) { sex ->
                model.updateDraft { it.copy(sex = sex) }
            }
        }
        LifeEvents(model, draft, errors, selected, openEvent)
        if (!adding) EditCard(stringResource(R.string.geni_edit_about)) {
            Column(verticalArrangement = Arrangement.spacedBy(EditDimens.fieldGap)) {
                EditField(stringResource(AppR.string.occupation), draft[ProfileKey.OCCUPATION], set(ProfileKey.OCCUPATION), tag = "field:${ProfileKey.OCCUPATION}",
                    capitalization = KeyboardCapitalization.Sentences)
                if (!draft.local) EditField(stringResource(R.string.geni_about_me), draft[ProfileKey.ABOUT], set(ProfileKey.ABOUT), tag = "field:${ProfileKey.ABOUT}",
                    lines = 4, capitalization = KeyboardCapitalization.Sentences)
            }
        }
        if (adding) EditCard(stringResource(R.string.geni_edit_invite_privacy), vertical = 16.dp) {
            EditField(stringResource(R.string.geni_new_email), draft[ProfileKey.EMAIL], set(ProfileKey.EMAIL), tag = "field:${ProfileKey.EMAIL}",
                keyboard = KeyboardType.Email, focus = emailFocus,
                error = if (ProfileError.Email in errors) stringResource(R.string.geni_email_invalid) else null)
            Text(stringResource(R.string.geni_new_email_note), style = t.caption, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
            PrivacyRow(draft) { checked -> model.updateDraft { it.withPublic(checked) } }
        } else if (!draft.local) { // Privacy is Geni's: a local tree has none
            PrivacyCard(draft) { checked -> model.updateDraft { it.withPublic(checked) } }
        }
    }
}

@Composable
private fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(TreekinTheme.colors.outline))

/**
 * Options as one segmented control: 48 dp track, 40 dp segments, the chosen one in the primary color. Each option is a value, a label and a
 * test tag. Used for the sex (no segment for "none": it is not a state Geni has) and the relationship of a new child.
 */
@Composable
private fun <T> SegmentedChoice(options: List<Triple<T, Int, String>>, selected: T?, onChoose: (T) -> Unit) {
    val c = TreekinTheme.colors
    // At very large text the labels no longer fit side by side: the segments stack
    val stacked = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.5f
    val segments = @Composable { segment: Modifier ->
        options.forEach { (value, label, tag) ->
            val on = selected == value
            Box(
                segment.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(if (on) c.primary else Color.Transparent)
                    .selectable(on, role = Role.RadioButton) { onChoose(value) }.padding(horizontal = 6.dp).testTag(tag),
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(label), style = TreekinTheme.typography.body.copy(fontSize = EditText.action.fontSize, fontWeight = if (on) FontWeight(650) else FontWeight.Normal),
                    color = if (on) c.onPrimary else c.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
    val track = Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(c.container).padding(4.dp).selectableGroup()
    if (stacked) Column(track) { segments(Modifier.fillMaxWidth()) } else Row(track) { segments(Modifier.weight(1f)) }
}

@Composable
private fun LifeEvents(model: EditProfileViewModel, draft: ProfileDraft, errors: List<ProfileError>, selected: String?, openEvent: (String) -> Unit) {
    val c = TreekinTheme.colors
    val stacked = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.5f
    val deceased: @Composable () -> Unit = {
        Row(
            Modifier.defaultMinSize(minHeight = 48.dp).toggleable(draft.dead, role = Role.Switch) { dead -> model.updateDraft { it.copy(dead = dead) } }
                .testTag("field:dead"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.geni_edit_deceased), style = EditText.action.copy(fontWeight = FontWeight.SemiBold), color = c.onBackground,
                modifier = Modifier.padding(end = 12.dp))
            Switch(draft.dead, null, colors = switchColors())
        }
    }
    EditCard(stringResource(R.string.geni_edit_life_events), vertical = 8.dp, trailing = if (stacked) null else { { deceased() } }) {
        if (stacked) deceased()
        val wrong = stringResource(R.string.geni_edit_event_errors)
        val notSupported = stringResource(R.string.geni_date_not_supported)
        for (tag in ProfileDraft.EVENT_TAGS) {
            if (tag == ProfileDraft.DEATH && !draft.dead) continue
            // A new relative starts with the birth; the burial follows a death, the baptism is added on the profile
            if (draft.newRelative && (tag == "BAPM" || (tag == "BURI" && !draft.dead))) continue
            Divider()
            val event = draft.event(tag)
            val error = errors.firstOrNull { (it is ProfileError.Date && it.tag == tag) || (it is ProfileError.Event && it.tag == tag) }
            EditRow(eventLabel(tag), eventSummary(event) ?: stringResource(R.string.geni_edit_no_details), { openEvent(tag) },
                selected = selected == tag, selectedLabel = stringResource(R.string.geni_edit_editing), tag = "row:$tag",
                error = when (error) { is ProfileError.Date -> notSupported; null -> null; else -> wrong })
            if (tag == ProfileDraft.DEATH) {
                Divider()
                EditField(stringResource(R.string.geni_cause_of_death), (model.shownEvent(tag) ?: event).cause, { cause -> model.editEvent(tag) { it.copy(cause = cause) } },
                    Modifier.padding(vertical = 10.dp), tag = "field:cause", capitalization = KeyboardCapitalization.Sentences)
            }
        }
    }
}

@Composable
private fun switchColors() = TreekinTheme.colors.let { c ->
    SwitchDefaults.colors(
        checkedThumbColor = c.onPrimary, checkedTrackColor = c.primary, uncheckedThumbColor = c.outlineStrong,
        uncheckedTrackColor = c.surface, uncheckedBorderColor = c.outlineStrong
    )
}

@Composable
private fun PrivacyCard(draft: ProfileDraft, onChange: (Boolean) -> Unit) {
    EditCard(stringResource(R.string.geni_edit_privacy), vertical = 8.dp + 10.dp) { PrivacyRow(draft, onChange) }
}

/** The Public profile switch with what it means for this person now. */
@Composable
private fun PrivacyRow(draft: ProfileDraft, onChange: (Boolean) -> Unit) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    val note = stringResource(
        when {
            !draft.privacyUsable -> R.string.geni_privacy_unavailable
            !draft.dead -> R.string.geni_privacy_living
            draft.publicShown -> R.string.geni_privacy_public
            else -> R.string.geni_privacy_private
        }
    )
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp)
            .toggleable(draft.publicShown, enabled = draft.publicEnabled, role = Role.Switch, onValueChange = onChange)
            .semantics { stateDescription = note }.testTag("field:public"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.geni_public_profile), style = t.bodyStrong, color = if (draft.publicEnabled) c.onBackground else c.onSurfaceVariant)
            Text(note, style = t.supporting, color = c.onSurfaceVariant, modifier = Modifier.testTag("field:publicNote"))
        }
        Switch(draft.publicShown, null, enabled = draft.publicEnabled, colors = switchColors())
    }
}

/** The editor of one name in another language: the language row, the eight Geni fields, and Remove. */
@Composable
private fun LocaleEditor(model: EditProfileViewModel, state: EditState, locale: LocaleDraft) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    val (name, native) = localeNames(locale.code)
    fun set(key: String) = { value: String -> model.update { it.copy(locale = locale.with(key, value)) } }
    Column(Modifier.fillMaxSize()) {
        EditHeader(stringResource(R.string.geni_edit_locale_title, name), EditIcons.back, stringResource(R.string.geni_edit_back), model::closeChild,
            stringResource(AppR.string.done), model::applyLocale)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = EditDimens.gutter)
                .padding(top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(EditDimens.cardGap)
        ) {
            Row(
                Modifier.fillMaxWidth().clip(TreekinTheme.shapes.card).background(c.surface)
                    .clickable(role = Role.DropdownList) { model.update { it.copy(pickingLocale = true) } }
                    .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp).testTag("locale:language"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CodeBadge(localeBadge(locale.code))
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(stringResource(R.string.geni_edit_language), style = EditText.fieldLabel, color = c.onSurfaceVariant)
                    Text(listOfNotNull(name, native).joinToString(" · "), style = t.bodyStrong, color = c.onBackground)
                }
                Icon(EditIcons.down, null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
            EditCard(null) {
                Column(verticalArrangement = Arrangement.spacedBy(EditDimens.fieldGap)) {
                    listOf(
                        LocaleName.FIRST to R.string.geni_first_name, LocaleName.MIDDLE to R.string.geni_middle_name,
                        LocaleName.LAST to R.string.geni_last_name, LocaleName.MAIDEN to R.string.geni_birth_surname,
                        LocaleName.SUFFIX to AppR.string.suffix, LocaleName.NICKNAMES to R.string.geni_also_known_as,
                        LocaleName.TITLE to R.string.geni_name_title, LocaleName.DISPLAY to R.string.geni_display_name
                    ).forEach { (key, label) ->
                        val names = key in setOf(LocaleName.FIRST, LocaleName.MIDDLE, LocaleName.LAST, LocaleName.MAIDEN)
                        EditField(stringResource(label), locale[key], set(key), tag = "localeField:$key", noSlash = true,
                            placeholder = if (key == LocaleName.DISPLAY) listOf(LocaleName.FIRST, LocaleName.MIDDLE, LocaleName.LAST)
                                .map { locale[it].trim() }.filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { null } else null,
                            capitalization = if (names) KeyboardCapitalization.Words else KeyboardCapitalization.Sentences)
                    }
                }
            }
            Text(stringResource(R.string.geni_edit_locale_note, name), style = t.supporting, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp))
            if (state.localeOriginal != null) {
                Spacer(Modifier.height(24.dp))
                EditTextAction(stringResource(R.string.geni_edit_locale_remove, name), EditIcons.trash, model::removeLocale,
                    Modifier.testTag("locale:remove"), color = c.error)
            }
        }
    }
}

/** The list of Geni's languages, less the ones the person has. */
@Composable
private fun LocalePicker(draft: ProfileDraft, current: String?, onChoose: (String) -> Unit, onDismiss: () -> Unit) {
    val codes = remember(draft.locales, current) { draft.localeChoices(GeniLocales.CHOICES).let { if (current != null) listOf(current) + it else it } }
    val c = TreekinTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onDismiss) { Text(stringResource(AppR.string.cancel)) } },
        title = { Text(stringResource(R.string.geni_edit_locale_choose)) },
        text = {
            // A plain scrolling column: about 140 short rows, every one reachable by its semantics
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()).testTag("locale:list")) {
                codes.forEach { code ->
                    val (name, native) = localeNames(code)
                    Row(
                        Modifier.fillMaxWidth().clickable { onChoose(code) }.defaultMinSize(minHeight = 48.dp).padding(vertical = 6.dp)
                            .testTag("locale:choice:$code"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CodeBadge(localeBadge(code))
                        Text(listOfNotNull(name, native).joinToString(" · "), style = TreekinTheme.typography.body, color = c.onBackground,
                            modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
    )
}
