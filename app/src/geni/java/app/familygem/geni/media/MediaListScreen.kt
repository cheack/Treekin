package app.familygem.geni.media

import android.view.View
import android.widget.ImageView
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.familygem.R
import app.familygem.constant.Type
import app.familygem.geni.edit.mirrored
import app.familygem.geni.people.Message
import app.familygem.geni.profile.ProfileIcons
import app.familygem.geni.ui.LocalBottomBar
import app.familygem.geni.ui.LocalStatusBar
import app.familygem.geni.ui.components.DrawerButton
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.util.FileUtil
import kotlinx.coroutines.Job
import app.familygem.geni.R as GR

/** What the Media screen asks the fragment to do. */
interface MediaListActions {
    /** Opens the media card, or returns the media to the asker of a picker. */
    fun open(entry: MediaEntry)
    fun delete(entry: MediaEntry)
}

/**
 * The Media screen: every photo and document of the tree in a grid, each with whom it belongs to. A tap opens it, a long press offers Delete.
 * In a media picker ([onBack] set) it lists the shared media to choose from and has a back arrow instead of the menu button.
 * @param entries Null while they are being prepared
 */
@Composable
internal fun MediaListScreen(entries: List<MediaEntry>?, actions: MediaListActions, openMenu: (() -> Unit)? = null, onBack: (() -> Unit)? = null) {
    val c = TreekinTheme.colors
    val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
    LazyVerticalGrid(
        GridCells.Adaptive(150.dp), Modifier.fillMaxSize().background(c.background).testTag("medialist:screen"),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp + LocalStatusBar.current, end = 16.dp, bottom = 24.dp + LocalBottomBar.current),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "header", span = full) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (openMenu != null) DrawerButton(openMenu)
                if (onBack != null) Box(contentAlignment = Alignment.Center, modifier = Modifier.offset(x = (-12).dp).size(48.dp).clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onBack).testTag("medialist:back")) {
                    Icon(ProfileIcons.back, stringResource(GR.string.geni_profile_back), Modifier.size(22.dp).mirrored(), tint = c.onBackground)
                }
                Text(stringResource(if (onBack != null) GR.string.geni_media_list_choose else R.string.media), color = c.onBackground,
                    style = TreekinTheme.typography.display,
                    modifier = Modifier.weight(1f).semantics { heading() }.offset(x = if (openMenu != null || onBack != null) (-8).dp else 0.dp))
            }
        }
        when {
            entries == null -> item(key = "loading", span = full) { Message(c, stringResource(GR.string.geni_media_list_loading), null, loading = true) }
            entries.isEmpty() -> item(key = "empty", span = full) {
                Message(c, stringResource(if (onBack != null) GR.string.geni_media_list_no_shared else GR.string.geni_media_list_empty),
                    stringResource(GR.string.geni_media_list_empty_hint))
            }
            else -> items(entries, key = { System.identityHashCode(it.media) }) { Tile(it, actions) }
        }
    }
}

/** A media: its picture with the title over it, then whom it belongs to; the long-press menu has Delete. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(entry: MediaEntry, actions: MediaListActions) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    var menu by remember { mutableStateOf(false) }
    val owner = ownerText(entry.owner)
    Box {
        Column(
            // The ripple follows the picture's corners at the top; a round bottom corner would cut the owner's first letter
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 8.dp, bottomEnd = 8.dp))
                .combinedClickable(role = Role.Button, onLongClickLabel = stringResource(GR.string.geni_media_list_actions), onLongClick = { menu = true }) {
                    actions.open(entry)
                }
                .testTag("medialist:tile"),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(c.container)) {
                AndroidView(
                    factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.CENTER_CROP } }, modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                    update = { view ->
                        // A reused view may still be hidden by a missing file, or wait for the picture of the media it showed before
                        (view.getTag(R.id.tag_job) as? Job)?.cancel()
                        view.visibility = View.VISIBLE
                        val wrapper = entry.wrapper
                        val shown = FileUtil.showImage(wrapper.media, view, wrapper.getOptions(), oldFileUri = wrapper.fileUri,
                            onMediaType = { _, type -> if (type == Type.PLACEHOLDER) view.visibility = View.INVISIBLE })
                        if (wrapper.fileUri == null) wrapper.fileUri = shown
                    }
                )
                // Over a photo the title takes light on dark whatever the theme
                entry.caption?.let {
                    Text(
                        it, color = Color.White, style = t.supporting, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            if (owner != null) Text(owner, color = c.onSurfaceVariant, style = t.supporting, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = c.surface) {
            DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = { menu = false; actions.delete(entry) })
        }
    }
}

/** "Anna Orlova", "Nikolai Petrov and Anna Orlova", "Source · Parish book", "Shared · used 3 times"; null for other records. */
@Composable
private fun ownerText(owner: MediaOwner): String? = when (owner) {
    is MediaOwner.OfPerson -> owner.name
    is MediaOwner.OfFamily -> when (owner.names.size) {
        0 -> stringResource(R.string.family)
        2 -> stringResource(GR.string.geni_family_and, owner.names[0], owner.names[1])
        else -> owner.names.joinToString(", ")
    }
    is MediaOwner.OfSource -> owner.title?.let { stringResource(GR.string.geni_media_list_source, it) } ?: stringResource(R.string.source)
    is MediaOwner.Shared -> if (owner.uses == 0) stringResource(GR.string.geni_media_list_shared_unused)
    else pluralStringResource(GR.plurals.geni_media_list_shared, owner.uses, owner.uses)
    MediaOwner.Other -> null
}
