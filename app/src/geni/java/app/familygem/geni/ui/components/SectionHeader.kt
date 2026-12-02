package app.familygem.geni.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.familygem.geni.ui.theme.TreekinTheme

/**
 * A section title with an optional action on the right: [actionLabel] (and [actionIcon] before it) when [onAction] is set, else an
 * optional [note] in quiet text. The action keeps a 48 dp target even though it looks like plain text. When the title and the action
 * do not fit side by side at their natural width (a long status, large text), the action moves under the title instead of squeezing it.
 * Space above (24 dp) and below (8 dp) belongs to the header, so sections stack without extra spacers.
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    actionIcon: Painter? = null,
    note: String? = null,
    onAction: (() -> Unit)? = null
) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    Layout(modifier = modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp), content = {
        Text(title, color = c.onBackground, style = t.section, modifier = Modifier.semantics { heading() })
        if (actionLabel != null && onAction != null) Row(
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).clickable(role = Role.Button, onClick = onAction)
                .padding(start = Gap, top = 12.dp, bottom = 12.dp)
        ) {
            if (actionIcon != null) Icon(actionIcon, null, tint = c.primary, modifier = Modifier.size(16.dp))
            Text(actionLabel, color = c.primary, style = t.supportingStrong)
        }
        else if (note != null) Text(note, color = c.onSurfaceVariant, style = t.caption, modifier = Modifier.padding(start = Gap))
    }) { measurables, constraints ->
        val width = constraints.maxWidth
        val title = measurables[0]
        val trailing = measurables.getOrNull(1)
        val gap = Gap.roundToPx() // The trailing part's own start padding: the space between it and the title
        val free = Constraints(maxWidth = width)
        // Side by side while both fit at their natural width, the trailing part at the end; otherwise the trailing part goes under the title
        if (trailing == null || title.maxIntrinsicWidth(Constraints.Infinity) + trailing.maxIntrinsicWidth(Constraints.Infinity) <= width) {
            val end = trailing?.measure(free)
            val start = title.measure(Constraints(maxWidth = (width - (end?.width ?: 0)).coerceAtLeast(0)))
            val height = maxOf(start.height, end?.height ?: 0)
            layout(width, height) {
                start.placeRelative(0, (height - start.height) / 2)
                end?.placeRelative(width - end.width, (height - end.height) / 2)
            }
        } else {
            val top = title.measure(free)
            val below = trailing.measure(Constraints(maxWidth = width + gap))
            layout(width, top.height + below.height) {
                top.placeRelative(0, 0)
                below.placeRelative(-gap, top.height) // Its text starts under the title's; the start padding reaches into the screen margin

            }
        }
    }
}

/** Space between the title and the action or note. */
private val Gap = 12.dp
