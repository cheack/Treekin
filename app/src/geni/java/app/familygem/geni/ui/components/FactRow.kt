package app.familygem.geni.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.familygem.geni.R
import app.familygem.geni.ui.theme.TreekinTheme

/**
 * A label and its value. Long values wrap and are never cut. [readOnly] facts (the ones that come from Geni and cannot be edited here)
 * announce "Read only" and take no tap; an editable fact with an [onClick] is a button. Large text puts the value under the label.
 * [strong] sets the value in the strong body style (the Life facts of a profile).
 */
@Composable
fun FactRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    readOnly: Boolean = false,
    enabled: Boolean = true,
    strong: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    val scale = LocalDensity.current.fontScale
    val readOnlyText = stringResource(R.string.geni_ui_read_only)
    val interactive = onClick != null && enabled && !readOnly
    val semantic = Modifier.semantics(mergeDescendants = true) { if (readOnly) stateDescription = readOnlyText }
    val body = @Composable {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(value, color = if (enabled) c.onBackground else c.onSurfaceVariant, style = if (strong) t.bodyStrong else t.body)
            if (detail != null) Text(detail, color = c.onSurfaceVariant, style = t.supporting)
        }
    }
    val row = modifier.fillMaxWidth().then(semantic).then(if (interactive) Modifier.clickable(role = Role.Button, onClick = onClick!!) else Modifier)
        .defaultMinSize(minHeight = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp)
    if (scale >= 1.5f) Column(row, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = c.onSurfaceVariant, style = t.supporting)
        body()
    } else Row(row, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, color = c.onSurfaceVariant, style = t.supporting, modifier = Modifier.width(92.dp * scale.coerceAtLeast(1f)))
        Box(Modifier.weight(1f)) { body() }
    }
}

/** A hairline between rows of a card. */
@Composable
fun FactDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(TreekinTheme.colors.outline))
}
