package app.familygem.geni.family

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.familygem.constant.Relation
import app.familygem.geni.edit.mirrored
import app.familygem.geni.profile.ProfileIcons
import app.familygem.geni.ui.MainPhoto
import app.familygem.geni.ui.components.FactDivider
import app.familygem.geni.ui.components.PersonRow
import app.familygem.geni.ui.components.Portrait
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.util.sex
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Person
import app.familygem.R as AppR
import app.familygem.geni.R as GR

/** What the card asks the activity to do. */
internal interface FamilyActions {
    fun back()
    fun openPerson(member: FamilyMember)
    /** The context menu of a member of the family (unlink, move, lineage): the one of the old screen. */
    fun memberMenu(member: FamilyMember)
    fun openEvent(event: EventFact)
    fun addMarriage()
    fun addDivorce()
    fun addPartner(relation: Relation)
    fun addChild()
    fun linkChild()
    fun openParents(parents: FamilyParents)
    fun showDetails()
}

private val Gutter = 16.dp
private val CardPadding = 16.dp

/** The Family card: the couple with its events, the children, and the families the partners come from. [insets] are the system bars in px (left, top, right, bottom). */
@Composable
internal fun FamilyOverviewScreen(overview: FamilyOverview, insets: IntArray, actions: FamilyActions) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    val density = LocalDensity.current
    fun dp(px: Int): Dp = with(density) { px.toDp() }
    Column(Modifier.fillMaxWidth().background(c.background).verticalScroll(rememberScrollState()).testTag("family:card")) {
        // Header: 44 dp back button at 12 dp, the title after it
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp + dp(insets[0]), end = Gutter + dp(insets[2]), top = 12.dp + dp(insets[1])),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = actions::back)
                    .testTag("family:back"), contentAlignment = Alignment.Center
            ) {
                Icon(ProfileIcons.back, stringResource(GR.string.geni_profile_back), Modifier.size(22.dp).mirrored(), tint = c.onBackground)
            }
            Text(stringResource(AppR.string.family), color = c.onBackground, style = t.title, modifier = Modifier.semantics { heading() })
        }
        Column(
            Modifier.fillMaxWidth().padding(start = Gutter + dp(insets[0]), end = Gutter + dp(insets[2]), top = 12.dp, bottom = 24.dp + dp(insets[3])),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Couple(overview, actions)
            Children(overview, actions)
            overview.parents.forEach { Parents(it, actions) }
            AllDetails(actions)
        }
    }
}

@Composable
private fun Card(modifier: Modifier = Modifier, background: Color = TreekinTheme.colors.surface, padding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(CardPadding), content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().clip(TreekinTheme.shapes.card).background(background).padding(padding)) { content() }
}

@Composable
private fun CardTitle(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(text, color = color, style = TreekinTheme.typography.bodyStrong.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold),
        modifier = modifier.semantics { heading() })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Couple(o: FamilyOverview, actions: FamilyActions) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    Card(Modifier.testTag("family:couple")) {
        if (o.partners.isEmpty()) Text(stringResource(GR.string.geni_family_partners_none), color = c.onSurfaceVariant, style = t.body)
        else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            o.partners.forEachIndexed { index, partner ->
                if (index == 1) Icon(Rings, null, Modifier.padding(top = 41.dp).size(28.dp), tint = c.primary)
                Partner(partner, Modifier.weight(1f), actions)
            }
        }
        val rows = o.events
        rows.forEach { row ->
            val value = row.summary.ifEmpty { row.title }
            Row(
                Modifier.padding(top = 14.dp).fillMaxWidth().defaultMinSize(minHeight = 64.dp).clip(TreekinTheme.shapes.row).background(c.container)
                    .clickable(role = Role.Button, onClickLabel = stringResource(GR.string.geni_family_edit_event, row.title)) { actions.openEvent(row.event) }
                    .padding(horizontal = 14.dp, vertical = 10.dp).testTag("family:event"),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    if (row.summary.isNotEmpty()) Text(row.title, color = c.onSurfaceVariant, style = t.label.copy(fontWeight = FontWeight.Normal))
                    Text(value, color = c.onBackground, style = t.bodyStrong.copy(fontWeight = FontWeight.SemiBold))
                }
                Icon(ProfileIcons.edit, null, Modifier.size(18.dp), tint = c.primary)
            }
        }
        FlowRow(Modifier.padding(top = 14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (o.canAddMarriage) TextAction(stringResource(GR.string.geni_family_add_marriage), "family:addMarriage", actions::addMarriage)
            if (o.canAddDivorce) TextAction(stringResource(GR.string.geni_family_add_divorce), "family:addDivorce", actions::addDivorce)
            o.addPartner?.let { relation ->
                val label = if (relation == Relation.PARENT) GR.string.geni_family_add_parent else GR.string.geni_family_add_partner
                TextAction(stringResource(label), "family:addPartner") { actions.addPartner(relation) }
            }
        }
    }
}

/** A plus and a label in the primary color, 40 dp high at least 48 dp wide to touch. */
@Composable
private fun TextAction(label: String, tag: String, onClick: () -> Unit) {
    val c = TreekinTheme.colors
    Row(
        Modifier.defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(ProfileIcons.plus, null, Modifier.size(16.dp), tint = c.primary)
        Text(label, color = c.primary, style = TreekinTheme.typography.supportingStrong.copy(fontWeight = FontWeight(650)))
    }
}

/** A partner: 64 dp rounded portrait, the name and the years, all centered; the whole column opens the profile. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Partner(member: FamilyMember, modifier: Modifier, actions: FamilyActions) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    Column(
        modifier.clip(TreekinTheme.shapes.row).combinedClickable(
            role = Role.Button, onClickLabel = stringResource(GR.string.geni_family_open, member.name),
            onLongClickLabel = stringResource(AppR.string.family), onLongClick = { actions.memberMenu(member) }
        ) { actions.openPerson(member) }
            .padding(horizontal = 4.dp).testTag("family:partner"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Portrait(member.name, member.person.id, 64.dp, shape = RoundedCornerShape(22.dp), photo = { MainPhoto(member.person) })
        Text(member.name, color = c.onBackground, style = t.bodyStrong.copy(fontSize = 15.sp, lineHeight = 20.sp), textAlign = TextAlign.Center)
        member.details?.let { Text(it, color = c.onSurfaceVariant, style = t.caption, textAlign = TextAlign.Center) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Children(o: FamilyOverview, actions: FamilyActions) {
    val c = TreekinTheme.colors
    // The rows bring 10 dp of their own: the card pads 6 dp so portraits and texts start where the couple card's content does
    Card(Modifier.testTag("family:children"), padding = androidx.compose.foundation.layout.PaddingValues(start = 6.dp, end = 6.dp, top = 18.dp, bottom = CardPadding)) {
        CardTitle(stringResource(GR.string.geni_family_children), c.primary, Modifier.padding(start = 10.dp, bottom = 8.dp))
        o.children.forEachIndexed { index, child ->
            PersonRow(
                name = child.name, seed = child.person.id, details = child.details, photo = { MainPhoto(child.person) },
                modifier = Modifier.testTag("family:child"), onClick = { actions.openPerson(child) }, onLongClick = { actions.memberMenu(child) },
                longClickLabel = stringResource(AppR.string.family), badge = child.lineage?.let { { LineageChip(it, child.person) } }
            )
            if (index < o.children.lastIndex) FactDivider(Modifier.padding(horizontal = 10.dp))
        }
        FlowRow(Modifier.padding(start = 10.dp, end = 10.dp, top = 18.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                Modifier.height(48.dp).clip(CircleShape).background(c.primary).clickable(role = Role.Button, onClick = actions::addChild).padding(horizontal = 16.dp).testTag("family:addChild"),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(ProfileIcons.plus, null, Modifier.size(18.dp), tint = c.onPrimary)
                Text(stringResource(GR.string.geni_family_add_child), color = c.onPrimary, style = TreekinTheme.typography.bodyStrong.copy(fontSize = 15.sp, lineHeight = 20.sp))
            }
            if (o.canLinkPerson) TextAction(stringResource(GR.string.geni_family_link_child), "family:linkChild", actions::linkChild)
        }
    }
}

/** "Adopted" and "Foster", in the form for the sex of [person]: a 28 dp pill in the warning container and in the first portrait color. */
@Composable
internal fun LineageChip(lineage: ChildLineage, person: Person) {
    val c = TreekinTheme.colors
    val text = stringResource(lineage.badge(person.sex))
    val (background, color) = when (lineage) {
        ChildLineage.ADOPTED -> c.warningContainer to c.onWarningContainer
        ChildLineage.FOSTER -> c.portraits[0] to c.portraitText
    }
    Box(Modifier.height(28.dp).clip(RoundedCornerShape(14.dp)).background(background).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
        Text(text, color = color, style = TreekinTheme.typography.label.copy(fontWeight = FontWeight(650)))
    }
}

@Composable
private fun Parents(parents: FamilyParents, actions: FamilyActions) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    Card(
        Modifier.clickable(role = Role.Button, onClick = { actions.openParents(parents) }).testTag("family:parents"), background = c.container
    ) {
        CardTitle(parents.title, c.onBackground)
        if (parents.text.isNotEmpty()) Text(parents.text, color = c.onSurfaceVariant, style = t.supporting, modifier = Modifier.padding(top = 6.dp))
    }
}

/** The way to the old screen: notes, sources, media, other events and the options of the family. */
@Composable
private fun AllDetails(actions: FamilyActions) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    Column(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).clip(TreekinTheme.shapes.row).clickable(role = Role.Button, onClick = actions::showDetails)
            .padding(horizontal = 12.dp, vertical = 8.dp).testTag("family:details")
    ) {
        Text(stringResource(GR.string.geni_family_all_details), color = c.primary, style = t.supportingStrong)
        Text(stringResource(GR.string.geni_family_all_details_hint), color = c.onSurfaceVariant, style = t.caption)
    }
}

/** Two interlocked rings (28 dp) between the partners, 2 px round strokes as the other line icons. */
private val Rings: ImageVector by lazy {
    ImageVector.Builder("rings", 28.dp, 28.dp, 28f, 28f).apply {
        for (d in listOf("M10 8a6 6 0 1 0 0 12 6 6 0 0 0 0-12z", "M18 8a6 6 0 1 0 0 12 6 6 0 0 0 0-12z")) addPath(
            PathParser().parsePathString(d).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = 2.4f
        )
    }.build()
}
