package app.familygem.geni.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.familygem.geni.ui.theme.SyncStatus
import app.familygem.geni.ui.theme.TreekinTheme

/**
 * A person in a list: portrait, name (up to two lines), secondary [details] and optional [sync] state and [trailing] note.
 * The whole row is the tap target (at least 48 dp, the design makes it 72 dp). With large text the marks move under the name
 * and the name and details take as many lines as they need; at normal size they take up to [lines] each (2 keeps a list even; a list
 * whose rows have nowhere else to show the whole text passes `Int.MAX_VALUE`).
 * [selected] fills the row with the primary container: the person shown beside the list.
 * [badge] is a mark of its own (a lineage chip) shown with them. [onClick] null makes the row read-only: no tap, no click semantics. Loading the portrait photo is the job of [photo].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PersonRow(
    name: String,
    seed: String,
    modifier: Modifier = Modifier,
    details: String? = null,
    sync: SyncStatus? = null,
    trailing: String? = null,
    photo: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
    lines: Int = 2,
    badge: (@Composable () -> Unit)? = null,
    selected: Boolean = false
) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    val stacked = LocalDensity.current.fontScale > 1.3f
    val marks = @Composable {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (trailing != null) Text(trailing, color = c.onSurfaceVariant, style = t.label)
            badge?.invoke()
            if (sync != null) SyncBadge(sync)
        }
    }
    val click = if (onClick != null && enabled) Modifier.combinedClickable(
        role = Role.Button, onLongClickLabel = longClickLabel, onLongClick = onLongClick, onClick = onClick
    ) else Modifier
    Row(
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 72.dp).clip(TreekinTheme.shapes.row)
            .then(if (selected) Modifier.background(c.primaryContainer).semantics { this.selected = true } else Modifier).then(click).padding(10.dp)
    ) {
        Portrait(name, seed, 48.dp, photo = photo)
        Column(modifier = Modifier.weight(1f)) {
            // Large text needs every line it takes, or most names end in "…"
            val shownLines = if (stacked) Int.MAX_VALUE else lines
            Text(name, color = if (selected) c.onPrimaryContainer else if (enabled) c.onBackground else c.onSurfaceVariant, style = t.bodyStrong, maxLines = shownLines, overflow = TextOverflow.Ellipsis)
            if (!details.isNullOrEmpty()) Text(details, color = if (selected) c.onPrimaryContainer else c.onSurfaceVariant, style = t.supporting, maxLines = shownLines, overflow = TextOverflow.Ellipsis)
            if (stacked && (trailing != null || sync != null || badge != null)) Column(modifier = Modifier.padding(top = 4.dp)) { marks() }
        }
        if (!stacked) marks()
    }
}

/** A list of [PersonRow]s on one rounded card, as the People screen shows them. */
@Composable
fun PersonRowsCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier = modifier.fillMaxWidth().clip(TreekinTheme.shapes.card).background(TreekinTheme.colors.surface).padding(8.dp)) { content() }
}
