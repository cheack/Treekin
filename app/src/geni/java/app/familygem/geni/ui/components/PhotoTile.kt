package app.familygem.geni.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.familygem.geni.ui.theme.TreekinTheme

/**
 * A square photo tile, at least 96 dp, with a 12 dp radius. [photo] draws the image (null or a failed load shows the placeholder),
 * [description] is what a screen reader says. [onClick] null makes the tile read-only. The whole tile is the 48+ dp tap target.
 */
@Composable
fun PhotoTile(
    description: String,
    modifier: Modifier = Modifier,
    photo: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val c = TreekinTheme.colors
    val click = if (onClick != null && enabled) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
    Box(
        modifier = modifier.defaultMinSize(minWidth = 96.dp, minHeight = 96.dp).aspectRatio(1f).clip(TreekinTheme.shapes.tile).background(c.container)
            .then(click).semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        if (photo == null) Icon(Icons.Default.Warning, null, tint = c.onSurfaceVariant, modifier = Modifier.size(32.dp))
        else photo()
    }
}
