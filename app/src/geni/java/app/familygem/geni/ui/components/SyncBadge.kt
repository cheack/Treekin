package app.familygem.geni.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.familygem.geni.R
import app.familygem.geni.ui.theme.SyncStatus
import app.familygem.geni.ui.theme.TreekinTheme

/**
 * The sync state of an item as an icon and a word, never a color alone. Sizes are minimums: the badge grows around large text.
 * It is not interactive: where the badge must open something, wrap it in a 48 dp control.
 */
@Composable
fun SyncBadge(status: SyncStatus, modifier: Modifier = Modifier) {
    val c = TreekinTheme.colors
    val (icon, label) = when (status) {
        SyncStatus.SYNCED -> Icons.Default.Check to stringResource(R.string.geni_ui_synced)
        SyncStatus.WAITING -> Icons.Default.Refresh to stringResource(R.string.geni_backlog_waiting)
        SyncStatus.FAILED -> Icons.Default.Close to stringResource(R.string.geni_backlog_failed)
        SyncStatus.CONFLICT -> Icons.Default.Warning to stringResource(R.string.geni_people_conflict)
    }
    val (background, content) = when (status) {
        SyncStatus.SYNCED -> c.primaryContainer to c.onPrimaryContainer
        SyncStatus.WAITING -> Color.Transparent to c.onSurfaceVariant
        SyncStatus.FAILED -> c.errorContainer to c.onErrorContainer
        SyncStatus.CONFLICT -> c.warningContainer to c.onWarningContainer
    }
    Row(
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.heightIn(min = 24.dp).clip(TreekinTheme.shapes.chip).background(background)
            .padding(horizontal = if (status == SyncStatus.WAITING) 0.dp else 8.dp, vertical = 4.dp).semantics(mergeDescendants = true) {}
    ) {
        Icon(icon, null, tint = content, modifier = Modifier.size(14.dp))
        // "Waiting" is the quiet state of the design: plain weight, no pill
        Text(label, color = content, style = if (status == SyncStatus.WAITING) TreekinTheme.typography.label.copy(fontWeight = FontWeight.Normal) else TreekinTheme.typography.label)
    }
}
