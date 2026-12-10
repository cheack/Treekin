package app.familygem.geni.profile

import android.view.View
import android.widget.ImageView
import androidx.compose.ui.platform.testTag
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.familygem.geni.edit.mirrored
import app.familygem.constant.Type
import app.familygem.util.FileUtil
import app.familygem.visitor.MediaContainerList
import org.folg.gedcom.model.Person
import app.familygem.R as AppR
import app.familygem.geni.R as GR
import app.familygem.geni.ui.components.FactDivider
import app.familygem.geni.ui.components.FactRow
import app.familygem.geni.ui.components.PersonCardRow
import app.familygem.geni.ui.components.SectionHeader
import app.familygem.geni.ui.theme.TreekinColors
import app.familygem.geni.ui.ReadableWidth
import app.familygem.geni.ui.theme.TreekinTheme

/**
 * The colors the Profile card reads: the shared roles come from [TreekinColors] (so a change of the theme reaches the card), the hero, the
 * edit button, the sheet and the photo tiles keep their own values from the Profile design.
 */
internal class ProfileColors(
    val background: Color, val onBackground: Color, val variant: Color, val primary: Color, val container: Color, val card: Color,
    val divider: Color, val hero: Color, val heroText: Color, val heroSub: Color, val heroButton: Color, val heroButtonIcon: Color,
    val edit: Color, val onEdit: Color, val syncedContainer: Color, val onSynced: Color, val amber: Color, val onAmber: Color,
    val danger: Color, val scrim: Color, val handle: Color, val tiles: List<Pair<Color, Color>>,
    /** The tile behind the person's own portrait (hero and More sheet) and its initials. */
    val portrait: Color = Color(0xFFB7F0C0), val onPortrait: Color = Color(0xFF002110)
) {
    companion object {
        /** The artboard's own values with the brand colors; with the wallpaper colors, the same parts taken from its roles. */
        fun of(t: TreekinColors) = if (!t.isBrand) wallpaper(t) else if (!t.isDark) ProfileColors(t.background, t.onBackground, t.onSurfaceVariant, t.primary, t.container, t.surface,
            Color(0xFFE8EEE4), Color(0xFF2E6A3F), Color.White, Color(0xFFDCEFE0), Color(0x29FFFFFF), Color.White,
            t.primary, t.onPrimary, t.primaryContainer, t.onPrimaryContainer, t.warningContainer, t.onWarningContainer,
            t.error, Color(0xFF6B7268), t.outline,
            listOf(Color(0xFFDCE5F5) to Color(0xFF191D19), Color(0xFFC9D8C4) to Color(0xFF191D19), Color(0xFFFFDDB0) to Color(0xFF2A1800), Color(0xFFB7F0C0) to Color(0xFF002110)))
        else ProfileColors(t.background, t.onBackground, t.onSurfaceVariant, t.primary, t.container, t.surface,
            Color(0xFF2E332D), Color(0xFF12512A), Color.White, Color(0xFFB7F0C0), Color(0x1FFFFFFF), Color(0xFFE1E3DE),
            t.primary, t.onPrimary, t.primaryContainer, t.onPrimaryContainer, t.warningContainer, t.onWarningContainer,
            t.error, Color(0xFF000000), t.outline,
            listOf(Color(0xFF26364D) to Color(0xFFD6E3FF), Color(0xFF12512A) to Color(0xFFB7F0C0), Color(0xFF5C4100) to Color(0xFFFFDDB0), Color(0xFF12512A) to Color(0xFFB7F0C0)))

        /** The hero is the primary color (its container in dark), the portrait tile the reverse pair; tiles are the portrait colors. */
        private fun wallpaper(t: TreekinColors): ProfileColors {
            val hero = if (t.isDark) t.primaryContainer else t.primary
            val onHero = if (t.isDark) t.onPrimaryContainer else t.onPrimary
            return ProfileColors(t.background, t.onBackground, t.onSurfaceVariant, t.primary, t.container, t.surface,
                t.outline, hero, onHero, onHero.copy(alpha = 0.85f), onHero.copy(alpha = 0.16f), onHero,
                t.primary, t.onPrimary, t.primaryContainer, t.onPrimaryContainer, t.warningContainer, t.onWarningContainer,
                t.error, if (t.isDark) Color.Black else t.onSurfaceVariant, t.outline,
                t.portraits.map { it to t.portraitText },
                portrait = if (t.isDark) t.onPrimaryContainer else t.primaryContainer, onPortrait = if (t.isDark) t.primaryContainer else t.onPrimaryContainer)
        }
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
    Column(Modifier.fillMaxWidth().background(c.background).verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
        Hero(overview, c, dp(insets[1]), dp(insets[0]), dp(insets[2]), actions)
        // The sections start with a SectionHeader, which brings its own space above: only the actions and the chips are spaced here
        // A readable column on a tablet: the hero spans the pane, the sections stay within 720 dp
        Column(Modifier.widthIn(max = ReadableWidth.MAX_DP.dp + Gutter * 2 + dp(insets[0]) + dp(insets[2])).fillMaxWidth()
            .padding(start = Gutter + dp(insets[0]), end = Gutter + dp(insets[2]), top = Section, bottom = 24.dp + dp(insets[3]))) {
            Actions(c, actions, overview.editable)
            if (!overview.editable) Text(stringResource(GR.string.geni_profile_not_editable), color = c.variant, style = TreekinTheme.typography.caption,
                modifier = Modifier.padding(top = 8.dp).testTag("profile:notEditable"))
            Chips(overview, c, Modifier.padding(top = Section))
            Life(overview, c) // Always: without facts it says so
            overview.about?.let { About(it, c) }
            Family(overview, c, actions)
            Media(overview, c, actions)
            if (overview.onGeni.isNotEmpty() || overview.geniUrl != null) OnGeni(overview, c, actions)
        }
    }
}

@Composable
private fun CircleButton(icon: ImageVector, description: String, c: ProfileColors, mirror: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(c.heroButton).clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
        .semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp).let { if (mirror) it.mirrored() else it }, tint = c.heroButtonIcon)
    }
}

@Composable
private fun Hero(o: ProfileOverview, c: ProfileColors, top: Dp, left: Dp, right: Dp, actions: ProfileActions) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 248.dp + top).clip(RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp)).background(c.hero)
            .padding(start = 16.dp + left, end = 16.dp + right, top = 16.dp + top, bottom = 16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            CircleButton(ProfileIcons.back, stringResource(GR.string.geni_profile_back), c, mirror = true, onClick = actions::back)
            CircleButton(ProfileIcons.more, stringResource(GR.string.geni_profile_more), c, onClick = actions::more)
        }
        Spacer(Modifier.weight(1f).heightIn(min = 12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Bottom) {
            Portrait(o.person, o.initials, 96.dp, RoundedCornerShape(32.dp), 34.sp, w(800), c.portrait, c.onPortrait, actions::openPortrait)
            Column(Modifier.weight(1f).padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val t = TreekinTheme.typography
                o.title?.let { Text(it, color = c.heroSub, style = t.supporting) }
                Text(o.name, color = c.heroText, style = t.display, modifier = Modifier.semantics { heading() })
                o.alternateName?.let { Text(it, color = c.heroSub, style = t.body) }
                o.lifespan?.let { Text(it, color = c.heroSub, style = t.body) }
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
private fun Actions(c: ProfileColors, actions: ProfileActions, editable: Boolean) {
    var menu by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        // Not editable: the container's fill and muted text, no tap; TalkBack reads it as a disabled button
        val ink = if (editable) c.onEdit else c.variant
        Row(Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(if (editable) c.edit else c.container)
            .clickable(enabled = editable, role = Role.Button, onClick = actions::edit).padding(horizontal = 22.dp).testTag("profile:edit"),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(ProfileIcons.edit, null, Modifier.size(18.dp), tint = ink)
            Text(stringResource(GR.string.geni_profile_edit), color = ink, style = TreekinTheme.typography.supportingStrong)
        }
        Box {
            Row(Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(c.container).clickable(role = Role.Button) { menu = true }.padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(ProfileIcons.plus, null, Modifier.size(18.dp), tint = c.onBackground)
                Text(stringResource(GR.string.geni_profile_relative), color = c.onBackground, style = TreekinTheme.typography.supportingStrong)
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
private fun Chips(o: ProfileOverview, c: ProfileColors, modifier: Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
        Text(text, color = color, style = TreekinTheme.typography.label)
    }
}

/** The facts of a section on one card: [FactRow]s with hairlines between them; [strong] values for the Life facts. */
@Composable
private fun RowsCard(rows: List<OverviewRow>, background: Color, strong: Boolean) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(background).padding(vertical = 4.dp)) {
        rows.forEachIndexed { index, row ->
            FactRow(row.label, row.value, detail = row.detail, strong = strong)
            if (index < rows.lastIndex) FactDivider(Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable
private fun Life(o: ProfileOverview, c: ProfileColors) {
    Column {
        SectionHeader(stringResource(GR.string.geni_profile_life))
        if (o.life.isNotEmpty()) RowsCard(o.life, c.card, true)
        else EmptySection(stringResource(GR.string.geni_profile_life_empty), c)
    }
}

@Composable
private fun About(text: String, c: ProfileColors) {
    Column {
        SectionHeader(stringResource(GR.string.geni_profile_about))
        Text(text, style = TreekinTheme.typography.body, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.card).padding(16.dp))
    }
}

@Composable
private fun Family(o: ProfileOverview, c: ProfileColors, actions: ProfileActions) {
    Column {
        SectionHeader(stringResource(GR.string.geni_profile_family), actionLabel = stringResource(GR.string.geni_profile_see_all), onAction = actions::showFamily)
        if (o.relatives.isNotEmpty()) {
            val roles = o.relatives.map { it.role.replaceFirstChar { first -> first.uppercase() } }
            val nameStyle = TreekinTheme.typography.supportingStrong
            val roleStyle = TreekinTheme.typography.caption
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
        } else EmptySection(stringResource(GR.string.geni_profile_family_empty), c)
    }
}

@Composable
private fun Media(o: ProfileOverview, c: ProfileColors, actions: ProfileActions) {
    Column {
        SectionHeader(stringResource(GR.string.geni_profile_media), actionLabel = stringResource(GR.string.geni_profile_see_all), onAction = actions::showMedia)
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
                Text("+$more", color = c.variant, style = TreekinTheme.typography.bodyStrong)
            }
            repeat(ProfileOverviewModel.MEDIA_SLOTS - tiles) { Spacer(Modifier.weight(1f)) }
        } else EmptySection(stringResource(GR.string.geni_profile_media_empty), c)
    }
}

/** What a section with nothing in it says, in the card of the Life section's own empty text. */
@Composable
private fun EmptySection(text: String, c: ProfileColors) {
    Text(text, color = c.variant, style = TreekinTheme.typography.body,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.card).padding(16.dp))
}

@Composable
private fun OnGeni(o: ProfileOverview, c: ProfileColors, actions: ProfileActions) {
    Column {
        SectionHeader(stringResource(GR.string.geni_on_geni), note = stringResource(GR.string.geni_profile_edit_on_geni))
        if (o.onGeni.isNotEmpty()) RowsCard(o.onGeni, c.container, false)
        o.geniUrl?.let { url ->
            Row(Modifier.height(44.dp).clickable(role = Role.Button) { actions.openGeni(url) }.padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(GR.string.geni_profile_open_on_geni), color = c.primary, style = TreekinTheme.typography.supportingStrong)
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
                Portrait(overview.person, overview.initials, 44.dp, RoundedCornerShape(16.dp), 16.sp, w(700), c.portrait, c.onPortrait)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(overview.name, style = TreekinTheme.typography.bodyStrong)
                    overview.lifespan?.let { Text(it, color = c.variant, style = TreekinTheme.typography.caption) }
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
                    Text(item.title, color = color, style = if (item.hint != null) TreekinTheme.typography.bodyStrong else TreekinTheme.typography.body)
                    item.hint?.let { Text(it, color = c.variant, style = TreekinTheme.typography.caption) }
                }
            }
            if (index < items.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        }
    }
}
