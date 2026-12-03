package app.familygem.geni.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.familygem.R
import app.familygem.geni.ui.components.SectionHeader
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.geni.R as GR

/** The places the drawer leads to; the first four are the bar's tabs, listed only where the bar or rail is absent. */
enum class DrawerDestination { HOME, TREE, PEOPLE, ACCOUNT, FAMILIES, MEDIA, TREE_SETTINGS }

/** What the drawer shows; [MainDrawerHost] fills it from the page on screen and the open tree. */
class MainDrawerState {
    /** The open tree's title; null without a tree in memory (no tree header or tree actions then). */
    var treeName by mutableStateOf<String?>(null)
    var families by mutableIntStateOf(0)
    var media by mutableIntStateOf(0)
    /** Edits not saved yet (Auto save off): the header offers Save, and Revert behind its overflow. */
    var unsaved by mutableStateOf(false)
    /** Home, Tree, People and Account are listed too: the page on screen has no bar or rail. */
    var destinations by mutableStateOf(false)
    var selected by mutableStateOf<DrawerDestination?>(null)
    /** On the Tree with a root that is a person: Go to tree root is offered. */
    var rootAction by mutableStateOf(false)
}

/** What the drawer's rows and buttons do; [MainActivity][app.familygem.main.MainActivity] carries them out. */
interface MainDrawerActions {
    fun close()
    fun rename()
    fun save()
    fun revert()
    fun open(destination: DrawerDestination)
    fun goToRoot()
    fun syncBacklog()
    fun settings()
}

/** Tags of the drawer's controls for the tests. */
object MainDrawerTags {
    const val PANEL = "drawer"
    const val CLOSE = "drawer:close"
    const val RENAME = "drawer:rename"
    const val SAVE = "drawer:save"
    const val MORE = "drawer:more"
    const val ROOT = "drawer:root"
    const val SYNC = "drawer:sync"
    const val SETTINGS = "drawer:settings"
    fun of(destination: DrawerDestination) = "drawer:${destination.name.lowercase()}"
}

/**
 * Treekin's main menu, the panel of the main screen's drawer: the open tree with Rename (and Save when edits wait), the tree's own pages,
 * then the app's. Where no bar or rail shows (a picker, a page like Media) it also lists Home, Tree, People and Account.
 * The panel scrolls, every control is at least 48 dp, and [closeFocus] lets the host put the keyboard focus on Close when it opens.
 */
@Composable
fun MainDrawer(state: MainDrawerState, actions: MainDrawerActions, closeFocus: FocusRequester = remember { FocusRequester() }) {
    val c = TreekinTheme.colors
    Column(
        Modifier.widthIn(max = 360.dp).fillMaxWidth().fillMaxHeight().background(c.navigation)
            .testTag(MainDrawerTags.PANEL).verticalScroll(rememberScrollState()).padding(bottom = 12.dp)
    ) {
        Header(state, actions, closeFocus)
        if (state.destinations) {
            Group(stringResource(GR.string.geni_drawer_go_to))
            PageRow(GR.drawable.geni_nav_home, GR.string.geni_home, DrawerDestination.HOME, state, actions)
            PageRow(GR.drawable.geni_nav_tree, GR.string.geni_home_nav_tree, DrawerDestination.TREE, state, actions)
            PageRow(GR.drawable.geni_nav_people, GR.string.geni_home_nav_people, DrawerDestination.PEOPLE, state, actions)
            PageRow(GR.drawable.geni_nav_account, GR.string.geni_home_nav_account, DrawerDestination.ACCOUNT, state, actions)
        }
        if (state.treeName != null) {
            Group(stringResource(GR.string.geni_drawer_this_tree))
            if (state.rootAction) DrawerRow(painterResource(R.drawable.menu_diagramma), stringResource(GR.string.geni_drawer_go_to_root),
                selected = false, tag = MainDrawerTags.ROOT, onClick = actions::goToRoot)
            PageRow(R.drawable.menu_famiglia, R.string.families, DrawerDestination.FAMILIES, state, actions, state.families)
            PageRow(R.drawable.menu_ritratto, R.string.media, DrawerDestination.MEDIA, state, actions, state.media)
            PageRow(R.drawable.gear, R.string.tree_settings, DrawerDestination.TREE_SETTINGS, state, actions)
        }
        Group(stringResource(GR.string.geni_drawer_app))
        DrawerRow(painterResource(GR.drawable.geni_menu_sync), stringResource(GR.string.geni_menu_sync_backlog), selected = false,
            tag = MainDrawerTags.SYNC, onClick = actions::syncBacklog)
        DrawerRow(painterResource(R.drawable.gear), stringResource(R.string.settings), selected = false,
            tag = MainDrawerTags.SETTINGS, onClick = actions::settings)
    }
}

@Composable
private fun Header(state: MainDrawerState, actions: MainDrawerActions, closeFocus: FocusRequester) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 8.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(top = 12.dp, end = 8.dp)) {
                if (state.treeName != null) {
                    // A long name wraps to three lines; the whole name is in Tree settings and in Rename
                    Text(state.treeName!!, color = c.onBackground, style = t.title, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() })
                } else Text(stringResource(R.string.app_name), color = c.onBackground, style = t.title,
                    modifier = Modifier.semantics { heading() })
            }
            IconButton(onClick = actions::close, modifier = Modifier.focusRequester(closeFocus).testTag(MainDrawerTags.CLOSE)) {
                Icon(Icons.Filled.Close, stringResource(GR.string.geni_drawer_close), tint = c.onBackground)
            }
        }
        if (state.treeName != null) FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp, end = 16.dp)
        ) {
            OutlinedButton(onClick = actions::rename, modifier = Modifier.heightIn(min = 48.dp).testTag(MainDrawerTags.RENAME),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = c.primary)) {
                Icon(Icons.Filled.Edit, null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.rename), style = t.supportingStrong, modifier = Modifier.padding(start = 8.dp))
            }
            if (state.unsaved) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = actions::save, modifier = Modifier.heightIn(min = 48.dp).testTag(MainDrawerTags.SAVE),
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary)) {
                        Text(stringResource(R.string.save), style = t.supportingStrong)
                    }
                    Box {
                        var open by remember { mutableStateOf(false) }
                        IconButton(onClick = { open = true }, modifier = Modifier.testTag(MainDrawerTags.MORE)) {
                            Icon(Icons.Filled.MoreVert, stringResource(GR.string.geni_drawer_more), tint = c.onSurfaceVariant)
                        }
                        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = c.surface) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.revert), color = c.onBackground, style = t.body) },
                                onClick = { open = false; actions.revert() })
                        }
                    }
                }
            }
        }
        if (state.treeName != null && state.unsaved)
            Text(stringResource(GR.string.geni_drawer_unsaved), color = c.onSurfaceVariant, style = t.caption, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Group(title: String) = SectionHeader(title, Modifier.padding(horizontal = 24.dp))

@Composable
private fun PageRow(icon: Int, label: Int, destination: DrawerDestination, state: MainDrawerState, actions: MainDrawerActions, count: Int = 0) =
    DrawerRow(painterResource(icon), stringResource(label), state.selected == destination, MainDrawerTags.of(destination),
        if (count > 0) count.toString() else null) { actions.open(destination) }

/** One row of the drawer: a 56 dp pill, filled when it is the page on screen. */
@Composable
private fun DrawerRow(icon: Painter, label: String, selected: Boolean, tag: String, count: String? = null, onClick: () -> Unit) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    val content = if (selected) c.onPrimaryContainer else c.onBackground
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 12.dp).fillMaxWidth().heightIn(min = 56.dp).clip(CircleShape)
            .then(if (selected) Modifier.background(c.primaryContainer) else Modifier)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick).testTag(tag)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Icon(icon, null, tint = if (selected) c.onPrimaryContainer else c.onSurfaceVariant, modifier = Modifier.size(24.dp))
        Text(label, color = content, style = if (selected) t.bodyStrong else t.body, modifier = Modifier.weight(1f).padding(start = 12.dp))
        if (count != null) Text(count, color = if (selected) c.onPrimaryContainer else c.onSurfaceVariant, style = t.supporting,
            modifier = Modifier.padding(start = 12.dp))
    }
}
