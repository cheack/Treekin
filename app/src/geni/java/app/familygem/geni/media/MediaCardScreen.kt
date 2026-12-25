package app.familygem.geni.media

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import android.view.View
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.familygem.constant.Type
import app.familygem.geni.edit.mirrored
import app.familygem.geni.profile.ProfileIcons
import app.familygem.geni.ui.MainPhoto
import app.familygem.geni.ui.components.FactDivider
import app.familygem.geni.ui.components.FactRow
import app.familygem.geni.ui.components.PersonRow
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.util.FileUtil
import com.bumptech.glide.Glide
import kotlinx.coroutines.Job
import org.folg.gedcom.model.Note
import java.io.File
import app.familygem.R as AppR
import app.familygem.geni.R as GR

/** One action of the old screen's menu (choose file, make shared, delete...), run by the old code. */
internal class MediaCardAction(val title: String, val icon: ImageVector, val danger: Boolean, val run: () -> Unit)

/** What the card asks the activity to do. */
internal interface MediaCardActions {
    fun back()
    /** The preview: opens the file full screen, or the file chooser while there is no file, as the old image does. */
    fun openFile()
    fun openUser(user: MediaUser)
    fun openNote(note: Note)
}

private val Gutter = 16.dp

/** The Media card: the preview, the title, the facts, the notes, the records using it and the actions. [insets] are the system bars in px;
 * [large] is a larger copy of the photo than the media's own file, once there is one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MediaCardScreen(card: MediaCard, menu: List<MediaCardAction>, insets: IntArray, actions: MediaCardActions, large: File? = null) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    val density = LocalDensity.current
    fun dp(px: Int): Dp = with(density) { px.toDp() }
    var viewer by remember(card.media) { mutableStateOf<ViewerStart?>(null) }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxWidth().background(c.background).verticalScroll(rememberScrollState()).testTag("media:card")) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp + dp(insets[0]), end = Gutter + dp(insets[2]), top = 12.dp + dp(insets[1])),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = actions::back).testTag("media:back"),
                contentAlignment = Alignment.Center
            ) {
                Icon(ProfileIcons.back, stringResource(GR.string.geni_profile_back), Modifier.size(22.dp).mirrored(), tint = c.onBackground)
            }
            Text(
                stringResource(if (card.shared) AppR.string.shared_media else AppR.string.media), color = c.onBackground, style = t.title,
                modifier = Modifier.semantics { heading() }
            )
        }
        Column(
            Modifier.fillMaxWidth().padding(start = Gutter + dp(insets[0]), end = Gutter + dp(insets[2]), top = 12.dp, bottom = 24.dp + dp(insets[3])),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Preview(card, large, actions, hidden = viewer != null) { viewer = it }
            if (card.title != null || card.primary || card.fileType != null) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                card.title?.let { Text(it, color = c.onBackground, style = t.title, modifier = Modifier.testTag("media:title")) }
                if (card.primary || card.fileType != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (card.primary) Chip(stringResource(AppR.string.primary), c.primaryContainer, c.onPrimaryContainer)
                    card.fileType?.let { Chip(it, c.container, c.onSurfaceVariant, Modifier.testTag("media:fileType")) }
                }
            }
            if (card.facts.isNotEmpty()) Card {
                card.facts.forEachIndexed { index, fact ->
                    FactRow(fact.label, fact.value)
                    if (index < card.facts.lastIndex) FactDivider(Modifier.padding(horizontal = 16.dp))
                }
            }
            if (card.notes.isNotEmpty()) Card(Modifier.testTag("media:notes")) {
                CardTitle(stringResource(AppR.string.notes))
                card.notes.forEachIndexed { index, note ->
                    Text(
                        note.value.orEmpty(), color = c.onBackground, style = t.body, maxLines = 6,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { actions.openNote(note) }.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                    if (index < card.notes.lastIndex) FactDivider(Modifier.padding(horizontal = 16.dp))
                }
            }
            if (card.users.isNotEmpty()) Card(Modifier.testTag("media:users"), PaddingValues(start = 6.dp, end = 6.dp, bottom = 8.dp)) {
                CardTitle(stringResource(card.usersTitle), start = 10.dp)
                card.users.forEachIndexed { index, user ->
                    val person = user.person
                    val tag = user.record as? app.familygem.geni.api.GeniTagged
                    if (person != null) PersonRow(
                        name = user.name, seed = person.id, details = user.details, photo = { MainPhoto(person) },
                        modifier = Modifier.testTag("media:user"), onClick = { actions.openUser(user) }
                    ) else if (tag != null) PersonRow( // Tagged on Geni, not in the tree: its page on Geni, if Geni gave one
                        name = user.name, seed = tag.id, details = user.kind, modifier = Modifier.testTag("media:user"),
                        onClick = user.geniUrl?.let { { actions.openUser(user) } }
                    ) else Column(
                        Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).clip(TreekinTheme.shapes.row)
                            .clickable(role = Role.Button) { actions.openUser(user) }.padding(horizontal = 10.dp, vertical = 10.dp).testTag("media:user")
                    ) {
                        user.kind?.let { Text(it, color = c.onSurfaceVariant, style = t.caption) }
                        Text(user.name, color = c.onBackground, style = t.body)
                    }
                    if (index < card.users.lastIndex) FactDivider(Modifier.padding(horizontal = 10.dp))
                }
                card.tagsNote?.let { note ->
                    Text(stringResource(note), color = c.onSurfaceVariant, style = t.caption, modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 4.dp))
                }
            }
            if (menu.isNotEmpty()) Card(Modifier.testTag("media:actions"), PaddingValues(vertical = 4.dp)) {
                val rows = menu.filterNot { it.danger } + menu.filter { it.danger } // Delete comes last
                rows.forEachIndexed { index, row ->
                    val (title, icon, danger) = Triple(row.title, row.icon, row.danger)
                    val run = row.run
                    val color = if (danger) c.error else c.onBackground
                    Row(
                        Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp).clickable(role = Role.Button, onClick = run).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Icon(icon, null, Modifier.size(22.dp), tint = if (danger) c.error else c.onSurfaceVariant)
                        Text(title, color = color, style = t.body, modifier = Modifier.weight(1f))
                    }
                    if (index < rows.lastIndex) FactDivider(Modifier.padding(horizontal = 16.dp))
                }
            }
        }
    }
    viewer?.let { start -> PhotoViewer(card, large, start, insets) { viewer = null } }
    }
}

/**
 * The image as large as the width allows, up to 420 dp high; while there is no file, the placeholder says how to choose one.
 * A tap on a photo opens it full screen through [onView], growing out of the preview, which [hidden] leaves empty meanwhile;
 * other files (PDF, video, documents) and the chooser go to the old screen's handler.
 */
@Composable
private fun Preview(card: MediaCard, large: File?, actions: MediaCardActions, hidden: Boolean, onView: (ViewerStart) -> Unit) {
    val c = TreekinTheme.colors
    var missing by remember(card.media) { mutableStateOf(false) }
    var type by remember(card.media) { mutableStateOf(Type.NONE) }
    var image by remember { mutableStateOf<ImageView?>(null) }
    var bounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    Box(
        Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 420.dp).clip(TreekinTheme.shapes.card).background(c.container)
            .clickable(role = Role.Button, onClickLabel = stringResource(if (missing) AppR.string.choose_file else GR.string.geni_media_open)) {
                val drawable = image?.drawable
                if ((type == Type.CROPPABLE || type == Type.WEB_IMAGE) && drawable != null && bounds.width > 0f) onView(ViewerStart(bounds, drawable))
                else actions.openFile()
            }
            .testTag("media:preview"),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.FIT_CENTER; adjustViewBounds = true }.also { view -> image = view } },
            modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 420.dp)
                .onGloballyPositioned { bounds = it.boundsInRoot() }
                .graphicsLayer { alpha = if (hidden) 0f else 1f },
            update = { view ->
                (view.getTag(AppR.id.tag_job) as? Job)?.cancel()
                view.visibility = View.VISIBLE
                if (large != null) {
                    type = Type.CROPPABLE
                    missing = false
                    // The small picture stays until the large one is read
                    Glide.with(view.context).load(large).placeholder(view.drawable).dontAnimate().into(view)
                } else FileUtil.showImage(card.media, view, card.options, onMediaType = { _, kind ->
                    type = kind
                    missing = kind == Type.PLACEHOLDER
                    if (missing) view.visibility = View.INVISIBLE
                })
            }
        )
        if (missing) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(ProfileIcons.photo, null, Modifier.size(40.dp), tint = c.onSurfaceVariant)
            Text(stringResource(AppR.string.choose_file), color = c.primary, style = TreekinTheme.typography.bodyStrong)
        }
    }
}

@Composable
private fun Chip(text: String, background: androidx.compose.ui.graphics.Color, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    Box(modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(background).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, color = color, style = TreekinTheme.typography.label.copy(fontWeight = FontWeight(650)))
    }
}

@Composable
private fun Card(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(vertical = 4.dp), content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().clip(TreekinTheme.shapes.card).background(TreekinTheme.colors.surface).padding(padding)) { content() }
}

@Composable
private fun CardTitle(text: String, start: Dp = 16.dp) {
    Text(
        text, color = TreekinTheme.colors.primary, style = TreekinTheme.typography.bodyStrong.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold),
        modifier = Modifier.padding(start = start, end = 16.dp, top = 14.dp, bottom = 6.dp).semantics { heading() }
    )
}
