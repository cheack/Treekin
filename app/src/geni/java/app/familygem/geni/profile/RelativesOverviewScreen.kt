package app.familygem.geni.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import app.familygem.geni.edit.mirrored
import app.familygem.geni.family.LineageChip
import app.familygem.geni.ui.MainPhoto
import app.familygem.geni.ui.components.FactDivider
import app.familygem.geni.ui.components.PersonRow
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.R as AppR
import app.familygem.geni.R as GR

/** What the Relatives screen asks the Profile activity to do. */
internal interface RelativesActions {
    val canLink: Boolean
    fun back()
    fun openRelative(member: RelativeMember)
    /** The context menu of a relative (diagram, family, edit, lineage, unlink, delete): the one of the old Relatives page. */
    fun memberMenu(group: RelativesGroup, member: RelativeMember)
    /** The context menu of a family (lineage, move, delete): the one of the old Relatives page. */
    fun groupMenu(group: RelativesGroup)
    fun openFamily(group: RelativesGroup)
    fun newRelative()
    fun linkRelative()
}

private val Gutter = 16.dp

/** The Relatives screen: one card per family (parents and siblings, half-siblings, partners and children). [insets] are the system bars in px. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RelativesOverviewScreen(overview: RelativesOverview, insets: IntArray, actions: RelativesActions) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    val density = LocalDensity.current
    fun dp(px: Int): Dp = with(density) { px.toDp() }
    Column(Modifier.fillMaxWidth().background(c.background).verticalScroll(rememberScrollState()).testTag("relatives:screen")) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp + dp(insets[0]), end = Gutter + dp(insets[2]), top = 12.dp + dp(insets[1])),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = actions::back).testTag("relatives:back"),
                contentAlignment = Alignment.Center
            ) {
                Icon(ProfileIcons.back, stringResource(GR.string.geni_profile_back), Modifier.size(22.dp).mirrored(), tint = c.onBackground)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(AppR.string.relatives), color = c.onBackground, style = t.title, modifier = Modifier.semantics { heading() })
                if (overview.name.isNotBlank()) Text(overview.name, color = c.onSurfaceVariant, style = t.supporting)
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(start = Gutter + dp(insets[0]), end = Gutter + dp(insets[2]), top = 12.dp, bottom = 24.dp + dp(insets[3])),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (overview.groups.isEmpty()) Text(
                stringResource(GR.string.geni_relatives_none), color = c.onSurfaceVariant, style = t.body,
                modifier = Modifier.fillMaxWidth().clip(TreekinTheme.shapes.card).background(c.surface).padding(16.dp).testTag("relatives:none")
            )
            overview.groups.forEach { Group(it, actions) }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    Modifier.height(48.dp).clip(CircleShape).background(c.primary).clickable(role = Role.Button, onClick = actions::newRelative)
                        .padding(horizontal = 16.dp).testTag("relatives:add"),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(ProfileIcons.plus, null, Modifier.size(18.dp), tint = c.onPrimary)
                    Text(stringResource(GR.string.geni_relatives_add), color = c.onPrimary, style = t.bodyStrong.copy(fontSize = 15.sp, lineHeight = 20.sp))
                }
                if (actions.canLink) Row(
                    Modifier.defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = actions::linkRelative)
                        .padding(horizontal = 12.dp).testTag("relatives:link"),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(ProfileIcons.plus, null, Modifier.size(16.dp), tint = c.primary)
                    Text(stringResource(GR.string.geni_relatives_link), color = c.primary, style = t.supportingStrong.copy(fontWeight = FontWeight(650)))
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Group(group: RelativesGroup, actions: RelativesActions) {
    val c = TreekinTheme.colors
    // The rows bring 10 dp of their own: the card pads 6 dp so portraits and texts start 16 dp in
    Column(
        Modifier.fillMaxWidth().clip(TreekinTheme.shapes.card).background(c.surface)
            .padding(PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 8.dp)).testTag("relatives:group")
    ) {
        Column(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).clip(TreekinTheme.shapes.row).combinedClickable(
                role = Role.Button, onClickLabel = stringResource(AppR.string.family), onLongClickLabel = stringResource(AppR.string.family),
                onLongClick = { actions.groupMenu(group) }
            ) { actions.openFamily(group) }.padding(horizontal = 10.dp, vertical = 14.dp).semantics { heading() }.testTag("relatives:groupTitle")
        ) {
            Text(
                group.title, color = c.primary,
                style = TreekinTheme.typography.bodyStrong.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
            )
            group.subtitle?.let { Text(it, color = c.onSurfaceVariant, style = TreekinTheme.typography.supporting) }
        }
        group.members.forEachIndexed { index, member ->
            PersonRow(
                name = member.name, seed = member.person.id, details = member.details, photo = { MainPhoto(member.person) },
                modifier = Modifier.testTag("relatives:member"), onClick = { actions.openRelative(member) },
                onLongClick = { actions.memberMenu(group, member) }, longClickLabel = stringResource(AppR.string.family),
                badge = member.lineage?.let { { LineageChip(it, member.person) } }
            )
            if (index < group.members.lastIndex) FactDivider(Modifier.padding(horizontal = 10.dp))
        }
    }
}
