package app.familygem.geni.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.familygem.geni.ui.theme.TreekinTheme

/**
 * A section title with an optional text action on the right. The action keeps a 48 dp target even though it looks like plain text.
 * Space above (24 dp) and below (8 dp) belongs to the header, so sections stack without extra spacers.
 */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    val c = TreekinTheme.colors
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = c.onBackground, style = TreekinTheme.typography.section, modifier = Modifier.weight(1f, fill = false).semantics { heading() })
        if (actionLabel != null && onAction != null) Text(
            actionLabel, color = c.primary, style = TreekinTheme.typography.supportingStrong,
            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).clickable(role = Role.Button, onClick = onAction)
                .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
        )
    }
}
