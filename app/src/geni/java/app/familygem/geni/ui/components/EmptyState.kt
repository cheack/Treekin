package app.familygem.geni.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.familygem.geni.R
import app.familygem.geni.ui.theme.TreekinTheme

/**
 * Why there is nothing to show, centered in the space it gets. The [action] is offered only when the caller passes one (only when the
 * user can do something about it). While [loading] a progress indicator replaces the icon and announces itself to screen readers.
 */
@Composable
fun EmptyState(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    hint: String? = null,
    loading: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val c = TreekinTheme.colors
    val loadingText = stringResource(R.string.geni_ui_loading)
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
    ) {
        if (loading) CircularProgressIndicator(color = c.primary, modifier = Modifier.size(48.dp).semantics { contentDescription = loadingText })
        else if (icon != null) Icon(icon, null, tint = c.onSurfaceVariant, modifier = Modifier.size(48.dp))
        Text(title, color = c.onBackground, style = TreekinTheme.typography.bodyStrong, textAlign = TextAlign.Center)
        if (hint != null) Text(hint, color = c.onSurfaceVariant, style = TreekinTheme.typography.supporting, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) TextButton(onClick = onAction, modifier = Modifier.padding(top = 4.dp)) {
            Text(actionLabel, style = TreekinTheme.typography.supportingStrong)
        }
    }
}
