package app.familygem.geni.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.familygem.geni.ui.theme.TreekinTheme

/** A card of settings rows: 28 dp corners, rows run edge to edge so a pressed row is highlighted across the whole card. */
@Composable
fun SettingsCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(TreekinTheme.colors.surface).padding(vertical = 4.dp), content = content)
}

/** The thin line between two rows of a card, inset 16 dp on both sides. */
@Composable
fun SettingsDivider() {
    Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(TreekinTheme.colors.container))
}

/** The Treekin switch: 52 × 32 dp. The row around it is the control (see [SettingsSwitchRow]), so it takes no tap of its own. */
@Composable
fun TreekinSwitch(checked: Boolean) {
    val c = TreekinTheme.colors
    Switch(checked = checked, onCheckedChange = null, colors = SwitchDefaults.colors(
        checkedThumbColor = c.onPrimary, checkedTrackColor = c.primary, checkedBorderColor = c.primary,
        uncheckedThumbColor = c.outlineStrong, uncheckedTrackColor = c.surface, uncheckedBorderColor = c.outlineStrong))
}

/** A title and, under it, a note; [trailing] sits at the end. Text wraps at large sizes: the row grows. [onClick] null makes it plain. */
@Composable
fun SettingsRow(title: String, note: String? = null, trailing: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null) {
    SettingsRowLayout(Modifier.then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier), title, note, trailing)
}

/** A row that is one switch: the whole row toggles it and announces it as a switch. */
@Composable
fun SettingsSwitchRow(title: String, note: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    SettingsRowLayout(Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange), title, note) { TreekinSwitch(checked) }
}

@Composable
private fun SettingsRowLayout(modifier: Modifier, title: String, note: String?, trailing: (@Composable () -> Unit)?) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    Row(modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = c.onBackground, style = t.bodyStrong)
            if (note != null) Text(note, color = c.onSurfaceVariant, style = t.supporting)
        }
        trailing?.invoke()
    }
}

/** Two or more choices in one pill, one selected: the Appearance control. */
@Composable
fun <T> SettingsSegments(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.container).padding(4.dp).selectableGroup()) {
        options.forEach { (value, label) ->
            val chosen = value == selected
            Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp))
                .background(if (chosen) c.primary else c.container)
                .selectable(selected = chosen, role = Role.RadioButton, onClick = { onSelect(value) }).padding(horizontal = 8.dp)) {
                Text(label, color = if (chosen) c.onPrimary else c.onSurfaceVariant, style = if (chosen) t.bodyStrong else t.body)
            }
        }
    }
}
