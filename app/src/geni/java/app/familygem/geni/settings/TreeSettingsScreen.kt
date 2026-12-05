package app.familygem.geni.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.familygem.geni.ui.components.SettingsCard
import app.familygem.geni.ui.components.SettingsDivider
import app.familygem.geni.ui.components.SettingsSwitchRow
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.R as AR
import app.familygem.geni.R as GR

/** What the Tree view settings screen asks of its host. A change is saved by the host as it is made. */
interface TreeSettingsActions {
    fun back()
    /** Called after every change of [TreeSettingsState]. */
    fun changed()
    fun reset()
}

/**
 * Tree view settings (artboard "Tree view settings"): a title, a hint and a note on the linked sliders, a card of five generation sliders
 * with their value chips, a card of three switches, then Reset and Show tree. Everything acts at once; Back only leaves.
 */
@Composable
fun TreeSettingsScreen(state: TreeSettingsState, actions: TreeSettingsActions) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    Column(Modifier.fillMaxSize().background(c.background).verticalScroll(rememberScrollState()).safeDrawingPadding().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ScreenTitle(GR.string.geni_tree_settings_title, actions::back)
            Text(stringResource(GR.string.geni_tree_settings_hint), color = c.onSurfaceVariant, style = t.supporting, modifier = Modifier.padding(horizontal = 4.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.container).padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(stringResource(GR.string.geni_tree_settings_links), color = c.onSurfaceVariant, style = t.caption)
            }
            SettingsCard {
                val change = { block: () -> Unit -> block(); actions.changed() }
                GenerationSlider(AR.string.ancestors, GR.string.geni_tree_settings_ancestors_note, state.ancestors,
                    { change { state.moveAncestors(it) } }, {})
                SettingsDivider()
                GenerationSlider(AR.string.uncles_great_uncles, GR.string.geni_tree_settings_uncles_note, state.uncles,
                    { change { state.moveUncles(it) } }, { change { state.finishUncles() } })
                SettingsDivider()
                GenerationSlider(AR.string.descendants, GR.string.geni_tree_settings_descendants_note, state.descendants,
                    { change { state.descendants = it } }, {})
                SettingsDivider()
                GenerationSlider(AR.string.siblings_nephews, GR.string.geni_tree_settings_selected_note, state.siblings,
                    { change { state.moveSiblings(it) } }, {})
                SettingsDivider()
                GenerationSlider(AR.string.uncles_cousins, GR.string.geni_tree_settings_selected_note, state.cousins,
                    { change { state.moveCousins(it) } }, { change { state.finishCousins() } })
            }
            SettingsCard {
                SettingsSwitchRow(stringResource(AR.string.partners), stringResource(GR.string.geni_tree_settings_partners_note), state.partners) { state.partners = it; actions.changed() }
                SettingsDivider()
                SettingsSwitchRow(stringResource(AR.string.numbers), stringResource(GR.string.geni_tree_settings_numbers_note), state.numbers) { state.numbers = it; actions.changed() }
                SettingsDivider()
                SettingsSwitchRow(stringResource(AR.string.duplicates_lines), stringResource(GR.string.geni_tree_settings_duplicates_note), state.duplicates) { state.duplicates = it; actions.changed() }
            }
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton(stringResource(GR.string.geni_tree_settings_reset), c.container, c.onBackground, Modifier.weight(1f)) { actions.reset() }
                ActionButton(stringResource(GR.string.geni_tree_settings_show), c.primary, c.onPrimary, Modifier.weight(1f)) { actions.back() }
            }
        }
    }
}

@Composable
private fun ActionButton(label: String, fill: androidx.compose.ui.graphics.Color, text: androidx.compose.ui.graphics.Color, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(fill).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = text, style = TreekinTheme.typography.bodyStrong, textAlign = TextAlign.Center)
    }
}

/** A label with its value chip, a note and the nine-step slider; [onFinish] runs when the thumb is released. */
@Composable
private fun GenerationSlider(label: Int, note: Int, value: Int, onChange: (Int) -> Unit, onFinish: () -> Unit) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    val shown = if (value == TreeSettingsState.ALL) stringResource(GR.string.geni_tree_settings_all) else TreeSettingsState.convert(value).toString()
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(label), color = c.onBackground, style = t.bodyStrong, modifier = Modifier.weight(1f))
            Box(Modifier.defaultMinSize(minWidth = 40.dp, minHeight = 28.dp).clip(RoundedCornerShape(14.dp)).background(c.primaryContainer).padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center) {
                Text(shown, color = c.onPrimaryContainer, style = t.supportingStrong)
            }
        }
        Text(stringResource(note), color = c.onSurfaceVariant, style = t.supporting)
        Slider(value = value.toFloat(), onValueChange = { onChange(it.toInt()) }, onValueChangeFinished = onFinish, valueRange = 0f..9f, steps = 8,
            colors = SliderDefaults.colors(thumbColor = c.primary, activeTrackColor = c.primary, inactiveTrackColor = c.container,
                activeTickColor = c.onPrimary, inactiveTickColor = c.outlineStrong))
    }
}
