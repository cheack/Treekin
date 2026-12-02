package app.familygem.geni.profile

import android.view.View
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.familygem.U
import app.familygem.constant.Type
import app.familygem.util.FileUtil
import app.familygem.visitor.MediaContainerList
import org.folg.gedcom.model.Person
import app.familygem.R as AppR
import app.familygem.geni.R as GR
import app.familygem.geni.ui.components.PersonCardRow
import app.familygem.geni.ui.theme.TreekinColors
import app.familygem.geni.ui.theme.TreekinTheme

/**
 * The colors the Profile card reads: the shared roles come from [TreekinColors] (so a change of the theme reaches the card), the hero, the
 * edit button, the sheet and the photo tiles keep their own values from the Profile design.
 */
internal class ProfileColors(
    val background: Color, val onBackground: Color, val variant: Color, val primary: Color, val container: Color, val card: Color,
    val divider: Color, val geniDivider: Color, val hero: Color, val heroText: Color, val heroSub: Color, val heroButton: Color, val heroButtonIcon: Color,
    val edit: Color, val onEdit: Color, val syncedContainer: Color, val onSynced: Color, val amber: Color, val onAmber: Color,
    val danger: Color, val scrim: Color, val handle: Color, val tiles: List<Pair<Color, Color>>
) {
    companion object {
        fun of(t: TreekinColors) = if (!t.isDark) ProfileColors(t.background, t.onBackground, t.onSurfaceVariant, t.primary, t.container, t.surface,
            Color(0xFFE8EEE4), Color(0xFFD5DDD1), Color(0xFF2E6A3F), Color.White, Color(0xFFDCEFE0), Color(0x29FFFFFF), Color.White,
            t.primary, t.onPrimary, t.primaryContainer, t.onPrimaryContainer, t.warningContainer, t.onWarningContainer,
            t.error, Color(0xFF6B7268), t.outline,
            listOf(Color(0xFFDCE5F5) to Color(0xFF191D19), Color(0xFFC9D8C4) to Color(0xFF191D19), Color(0xFFFFDDB0) to Color(0xFF2A1800), Color(0xFFB7F0C0) to Color(0xFF002110)))
        else ProfileColors(t.background, t.onBackground, t.onSurfaceVariant, t.primary, t.container, t.surface,
            Color(0xFF2E332D), Color(0xFF353A34), Color(0xFF12512A), Color.White, Color(0xFFB7F0C0), Color(0x1FFFFFFF), Color(0xFFE1E3DE),
            t.primary, t.onPrimary, t.primaryContainer, t.onPrimaryContainer, t.warningContainer, t.onWarningContainer,
            t.error, Color(0xFF000000), t.outline,
            listOf(Color(0xFF26364D) to Color(0xFFD6E3FF), Color(0xFF12512A) to Color(0xFFB7F0C0), Color(0xFF5C4100) to Color(0xFFFFDDB0), Color(0xFF12512A) to Color(0xFFB7F0C0)))
    }
}

/** What the card asks the activity to do. */
internal interface ProfileActions {
    val canLink: Boolean
    fun back()
    fun more()
    fun edit()
    fun newRelative()
    fun linkRelative()
    fun showLife()
    fun showFamily()
    fun showMedia()
    fun openRelative(person: Person)
    fun openMedia(media: MediaContainerList.MediaWrapper)
    fun openPortrait()
    fun openGeni(url: String)
}

/** A row of the More actions sheet. [hint] is the second line, [danger] paints the row red. */
internal class SheetItem(val icon: ImageVector, val title: String, val hint: String? = null, val danger: Boolean = false, val action: () -> Unit)

private val Section = 18.dp
private val Gutter = 16.dp
private fun w(weight: Int) = FontWeight(weight)

/**
 * The Profile card: hero with the portrait and name, actions, status chips, then Life, About, Family, Photos and documents and On Geni.
 * [insets] are the system bars in dp (left, top, right, bottom). The hero grows under the status bar and with long names.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfileOverviewScreen(overview: ProfileOverview, insets: IntArray, actions: ProfileActions) {
    val c = ProfileColors.of(TreekinTheme.colors)
    val scroll = rememberScrollState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    fun dp(px: Int): Dp = with(density) { px.toDp() }
    Column(Modifier.fillMaxWidth().background(c.background).verticalScroll(scroll)) {
        Hero(overview, c, dp(insets[1]), dp(insets[0]), dp(insets[2]), actions)
        Column(
            Modifier.fillMaxWidth().padding(start = Gutter + dp(insets[0]), end = Gutter + dp(insets[2]), top = Section, bottom = 24.dp + dp(insets[3])),
            verticalArrangement = Arrangement.spacedBy(Section)
        ) {
            Actions(c, actions)
            Chips(overview, c)
            Life(overview, c, actions) // Always: its "See all" is the way to the Events page, also to add the first event, note or source
            overview.about?.let { About(it, c) }
            Family(overview, c, actions)
            Media(overview, c, actions)
            if (overview.onGeni.isNotEmpty() || overview.geniUrl != null) OnGeni(overview, c, actions)
        }
    }
}

@Composable
private fun CircleButton(icon: ImageVector, description: String, c: ProfileColors, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(c.heroButton).clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
        .semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp), tint = c.heroButtonIcon)
    }
}

@Composable
private fun Hero(o: ProfileOverview, c: ProfileColors, top: Dp, left: Dp, right: Dp, actions: ProfileActions) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 248.dp + top).clip(RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp)).background(c.hero)
            .padding(start = 16.dp + left, end = 16.dp + right, top = 16.dp + top, bottom = 16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            CircleButton(ProfileIcons.back, stringResource(GR.string.geni_profile_back), c, actions::back)
            CircleButton(ProfileIcons.more, stringResource(GR.string.geni_profile_more), c, actions::more)
        }
        Spacer(Modifier.weight(1f).heightIn(min = 12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Bottom) {
            Portrait(o.person, o.initials, 96.dp, RoundedCornerShape(32.dp), 34.sp, w(800), Color(0xFFB7F0C0), Color(0xFF002110), actions::openPortrait)
            Column(Modifier.weight(1f).padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                o.title?.let { Text(it, color = c.heroSub, fontSize = 14.sp) }
                Text(o.name, color = c.heroText, fontSize = 26.sp, fontWeight = w(750), lineHeight = 1.15.em, modifier = Modifier.semantics { heading() })
                o.alternateName?.let { Text(it, color = c.heroSub, fontSize = 15.sp) }
                o.lifespan?.let { Text(it, color = c.heroSub, fontSize = 15.sp) }
            }
        }
    }
}

/** The portrait of a person (main media, cropped) over the initials, or a silhouette when the name gives none; they show while there is no media. */
@Composable
internal fun Portrait(person: Person, initials: String?, size: Dp, shape: Shape, textSize: TextUnit, weight: FontWeight,
                      background: Color, onBackground: Color, onClick: (() -> Unit)? = null) {
    Box(Modifier.size(size).clip(shape).background(background).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier), contentAlignment = Alignment.Center) {
        if (initials != null) Text(initials, color = onBackground, fontSize = textSize, fontWeight = weight)
        else Icon(Icons.Default.Person, null, tint = onBackground, modifier = Modifier.size(size * 0.6f))
        AndroidView(factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.CENTER_CROP; visibility = View.GONE } },
            modifier = Modifier.size(size), update = { view ->
                // A media that did not give a picture (missing file) leaves the initials
                FileUtil.showMainMedia(person, view, onMediaType = { _, type -> if (type == Type.PLACEHOLDER) view.visibility = View.GONE })
            })
    }
}

@Composable
private fun Actions(c: ProfileColors, actions: ProfileActions) {
    var menu by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(c.edit).clickable(role = Role.Button, onClick = actions::edit).padding(horizontal = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(ProfileIcons.edit, null, Modifier.size(18.dp), tint = c.onEdit)
            Text(stringResource(GR.string.geni_profile_edit), color = c.onEdit, fontSize = 15.sp, fontWeight = w(650))
        }
        Box {
            Row(Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(c.container).clickable(role = Role.Button) { menu = true }.padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(ProfileIcons.plus, null, Modifier.size(18.dp), tint = c.onBackground)
                Text(stringResource(GR.string.geni_profile_relative), color = c.onBackground, fontSize = 15.sp, fontWeight = w(600))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(AppR.string.new_relative)) }, onClick = { menu = false; actions.newRelative() })
                if (actions.canLink) DropdownMenuItem(text = { Text(stringResource(AppR.string.link_person)) }, onClick = { menu = false; actions.linkRelative() })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(o: ProfileOverview, c: ProfileColors) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (o.sync) {
            SyncBadge.NONE -> Unit
            SyncBadge.SYNCED -> Chip(stringResource(GR.string.geni_profile_synced), c.syncedContainer, c.onSynced, ProfileIcons.check)
            SyncBadge.WAITING -> Chip(stringResource(GR.string.geni_profile_waiting), c.amber, c.onAmber)
            SyncBadge.FAILED -> Chip(stringResource(GR.string.geni_profile_failed), c.danger.copy(alpha = 0.16f), c.danger)
            SyncBadge.CONFLICT -> Chip(stringResource(GR.string.geni_profile_conflict), c.danger.copy(alpha = 0.16f), c.danger)
        }
        o.private?.let { Chip(stringResource(if (it) GR.string.geni_profile_private else GR.string.geni_profile_public), c.container, c.onBackground, if (it) ProfileIcons.lock else null) }
        if (o.managedByYou) Chip(stringResource(GR.string.geni_profile_managed), c.amber, c.onAmber)
    }
}

@Composable
private fun Chip(text: String, background: Color, color: Color, icon: ImageVector? = null) {
    Row(Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(background).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        icon?.let { Icon(it, null, Modifier.size(15.dp), tint = color) }
        Text(text, color = color, fontSize = 13.sp, fontWeight = w(600))
    }
}

@Composable
private fun Heading(title: String, c: ProfileColors, seeAll: (() -> Unit)? = null, note: String? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
        Text(title, fontSize = 18.sp, fontWeight = w(700), modifier = Modifier.weight(1f, fill = false).semantics { heading() })
        if (seeAll != null) Text(stringResource(GR.string.geni_profile_see_all), color = c.primary, fontSize = 14.sp, fontWeight = w(600),
            modifier = Modifier.defaultMinSize(minHeight = 24.dp).clickable(role = Role.Button, onClick = seeAll).padding(start = 12.dp))
        else if (note != null) Text(note, color = c.variant, fontSize = 13.sp, textAlign = TextAlign.End, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun RowsCard(rows: List<OverviewRow>, background: Color, divider: Color, c: ProfileColors, bold: Boolean) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(background).padding(horizontal = 16.dp, vertical = 4.dp)) {
        rows.forEachIndexed { index, row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(row.label, color = c.variant, fontSize = 14.sp, modifier = Modifier.width(92.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(row.value, fontSize = 15.sp, fontWeight = if (bold) w(600) else FontWeight.Normal)
                    row.detail?.let { Text(it, color = c.variant, fontSize = 14.sp) }
                }
            }
            if (index < rows.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(divider))
        }
    }
}

@Composable
private fun Life(o: ProfileOverview, c: ProfileColors, actions: ProfileActions) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading(stringResource(GR.string.geni_profile_life), c, actions::showLife)
        if (o.life.isNotEmpty()) RowsCard(o.life, c.card, c.divider, c, true)
    }
}

@Composable
private fun About(text: String, c: ProfileColors) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading(stringResource(GR.string.geni_profile_about), c)
        Text(text, fontSize = 15.sp, lineHeight = 1.5.em, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.card).padding(16.dp))
    }
}

@Composable
private fun Family(o: ProfileOverview, c: ProfileColors, actions: ProfileActions) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading(stringResource(GR.string.geni_profile_family), c, actions::showFamily)
        if (o.relatives.isNotEmpty()) {
            val roles = o.relatives.map { it.role.replaceFirstChar { first -> first.uppercase() } }
            val base = LocalTextStyle.current
            val nameStyle = base.merge(TextStyle(fontSize = 14.sp, fontWeight = w(650)))
            val roleStyle = base.merge(TextStyle(fontSize = 12.sp))
            // Large text: the cards stack when a word would break inside a third of the width
            PersonCardRow(o.relatives.map { it.given }, details = roles, slots = ProfileOverviewModel.FAMILY_SLOTS, inset = 6.dp,
                nameStyle = nameStyle, detailStyle = roleStyle) { index, modifier ->
                val relative = o.relatives[index]
                val (tile, onTile) = c.tiles[index % c.tiles.size]
                Column(modifier.clip(RoundedCornerShape(24.dp)).background(if (TreekinTheme.colors.isDark) c.card else c.container)
                    .clickable(role = Role.Button) { actions.openRelative(relative.person) }.padding(horizontal = 6.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Portrait(relative.person, ProfileOverviewModel.initials(relative.name), 52.dp, CircleShape, 16.sp, w(700), tile, onTile)
                    Text(relative.given, style = nameStyle, textAlign = TextAlign.Center)
                    Text(roles[index], color = c.variant, style = roleStyle, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun Media(o: ProfileOverview, c: ProfileColors, actions: ProfileActions) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading(stringResource(GR.string.geni_profile_media), c, actions::showMedia)
        val more = o.mediaCount - o.media.size
        val tiles = o.media.size + if (more > 0) 1 else 0
        if (o.media.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            o.media.forEachIndexed { index, wrapper ->
                val (tile, _) = c.tiles[index % c.tiles.size]
                Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(tile).clickable(role = Role.Button) { actions.openMedia(wrapper) }) {
                    AndroidView(factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.CENTER_CROP } }, modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                        update = { view -> FileUtil.showImage(wrapper.media, view, wrapper.options, onMediaType = { _, type -> if (type == Type.PLACEHOLDER) view.visibility = View.INVISIBLE }) })
                }
            }
            if (more > 0) Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(if (TreekinTheme.colors.isDark) c.card else c.container)
                .clickable(role = Role.Button, onClick = actions::showMedia).semantics { contentDescription = "+$more" }, contentAlignment = Alignment.Center) {
                Text("+$more", color = c.variant, fontSize = 15.sp, fontWeight = w(700))
            }
            repeat(ProfileOverviewModel.MEDIA_SLOTS - tiles) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun OnGeni(o: ProfileOverview, c: ProfileColors, actions: ProfileActions) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading(stringResource(GR.string.geni_on_geni), c, note = stringResource(GR.string.geni_profile_edit_on_geni))
        if (o.onGeni.isNotEmpty()) RowsCard(o.onGeni, c.container, c.geniDivider, c, false)
        o.geniUrl?.let { url ->
            Row(Modifier.height(44.dp).clickable(role = Role.Button) { actions.openGeni(url) }.padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(GR.string.geni_profile_open_on_geni), color = c.primary, fontSize = 15.sp, fontWeight = w(600))
                Icon(ProfileIcons.external, null, Modifier.size(16.dp), tint = c.primary)
            }
        }
    }
}

/** The More actions sheet: the first group are the actions of the card, the second the way out (Geni site, delete). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileMoreSheet(overview: ProfileOverview, main: List<SheetItem>, last: List<SheetItem>, onDismiss: () -> Unit) {
    val c = ProfileColors.of(TreekinTheme.colors)
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = c.background, shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        scrimColor = c.scrim.copy(alpha = 0.6f), dragHandle = {
            Box(Modifier.padding(top = 12.dp, bottom = 14.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(c.handle))
        }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            Row(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Portrait(overview.person, overview.initials, 44.dp, RoundedCornerShape(16.dp), 16.sp, w(700), Color(0xFFB7F0C0), Color(0xFF002110))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(overview.name, fontSize = 16.sp, fontWeight = w(700))
                    overview.lifespan?.let { Text(it, color = c.variant, fontSize = 13.sp) }
                }
            }
            SheetGroup(main, c)
            if (last.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                SheetGroup(last, c)
            }
        }
    }
}

@Composable
private fun SheetGroup(items: List<SheetItem>, c: ProfileColors) {
    if (items.isEmpty()) return
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.card).padding(horizontal = 16.dp, vertical = 4.dp)) {
        items.forEachIndexed { index, item ->
            val color = if (item.danger) c.danger else c.onBackground
            Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = if (item.hint != null) 64.dp else 56.dp).clickable(role = Role.Button, onClick = item.action),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(item.icon, null, Modifier.size(22.dp), tint = color)
                Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(item.title, color = color, fontSize = 16.sp, fontWeight = if (item.hint != null) w(600) else FontWeight.Normal)
                    item.hint?.let { Text(it, color = c.variant, fontSize = 13.sp) }
                }
            }
            if (index < items.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        }
    }
}
