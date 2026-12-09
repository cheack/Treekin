package app.familygem.geni.profile

import android.view.View
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import kotlinx.coroutines.Job
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.familygem.constant.Type
import app.familygem.geni.edit.mirrored
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.util.FileUtil
import app.familygem.R as AppR
import app.familygem.geni.R as GR

/** What the Photos and documents screen asks the Profile activity to do. */
internal interface MediaActions {
    fun back()
    fun open(item: MediaItem)
    /** The context menu of a media (primary, move, make shared, unlink, delete): the one of the old Media page. */
    fun menu(item: MediaItem)
    /** The add menu (new, new shared, link shared media) of the old Media page. */
    fun add()
}

private val Gutter = 16.dp
private const val COLUMNS = 2

/** The Photos and documents screen: a grid of tiles, made as they scroll into view. [insets] are the system bars in px. */
@Composable
internal fun MediaOverviewScreen(overview: MediaOverview, insets: IntArray, actions: MediaActions) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    val density = LocalDensity.current
    fun dp(px: Int): Dp = with(density) { px.toDp() }
    val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
    LazyVerticalGrid(
        GridCells.Fixed(COLUMNS), Modifier.fillMaxSize().background(c.background).testTag("media:screen"),
        contentPadding = PaddingValues(start = Gutter + dp(insets[0]), end = Gutter + dp(insets[2]), top = 12.dp + dp(insets[1]), bottom = 24.dp + dp(insets[3])),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "header", span = full) {
            Row(
                // As on Relatives: the back button sits 4 dp out of the gutter and the title 8 dp after it
                Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    Modifier.offset(x = (-4).dp).size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = actions::back).testTag("media:back"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(ProfileIcons.back, stringResource(GR.string.geni_profile_back), Modifier.size(22.dp).mirrored(), tint = c.onBackground)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(GR.string.geni_profile_media), color = c.onBackground, style = t.title, modifier = Modifier.semantics { heading() })
                    if (overview.name.isNotBlank()) Text(overview.name, color = c.onSurfaceVariant, style = t.supporting)
                }
            }
        }
        if (overview.items.isEmpty()) item(key = "none", span = full) {
            Text(
                stringResource(GR.string.geni_media_none), color = c.onSurfaceVariant, style = t.body,
                modifier = Modifier.fillMaxWidth().clip(TreekinTheme.shapes.card).background(c.surface).padding(16.dp).testTag("media:none")
            )
        }
        items(overview.items) { Tile(it, actions, Modifier) }
        item(key = "add", span = full) {
            Box(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Row(
                    Modifier.height(48.dp).clip(CircleShape).background(c.primary).clickable(role = Role.Button, onClick = actions::add)
                        .padding(horizontal = 16.dp).testTag("media:add"),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(ProfileIcons.plus, null, Modifier.size(18.dp), tint = c.onPrimary)
                    Text(stringResource(GR.string.geni_media_add), color = c.onPrimary, style = t.bodyStrong.copy(fontSize = 15.sp, lineHeight = 20.sp))
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Tile(item: MediaItem, actions: MediaActions, modifier: Modifier) {
    val c = TreekinTheme.colors
    val options = item.wrapper.options
    Box(
        modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(c.container)
            .combinedClickable(role = Role.Button, onLongClickLabel = stringResource(AppR.string.media), onLongClick = { actions.menu(item) }) { actions.open(item) }
            .testTag("media:tile")
    ) {
        AndroidView(
            factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.CENTER_CROP } }, modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            update = { view ->
                // A reused view may still be hidden by a missing file, or wait for the icon of the media it showed before
                (view.getTag(AppR.id.tag_job) as? Job)?.cancel()
                view.visibility = View.VISIBLE
                FileUtil.showImage(item.wrapper.media, view, options, onMediaType = { _, type -> if (type == Type.PLACEHOLDER) view.visibility = View.INVISIBLE })
            }
        )
        // Over a photo the texts take light on dark whatever the theme
        item.caption?.let {
            Text(
                it, color = Color.White, style = TreekinTheme.typography.supporting, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        item.references?.let {
            Text(
                it.toString(), color = Color.White, style = TreekinTheme.typography.caption,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}
