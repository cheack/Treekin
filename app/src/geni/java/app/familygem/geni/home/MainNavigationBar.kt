package app.familygem.geni.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.familygem.geni.R as GR

/** The bottom tabs of Treekin's main screens. */
enum class MainTab { HOME, TREE, PEOPLE, ACCOUNT }

private val tabs = listOf(
    Triple(MainTab.HOME, GR.drawable.geni_nav_home, GR.string.geni_home),
    Triple(MainTab.TREE, GR.drawable.geni_nav_tree, GR.string.geni_home_nav_tree),
    Triple(MainTab.PEOPLE, GR.drawable.geni_nav_people, GR.string.geni_home_nav_people),
    Triple(MainTab.ACCOUNT, GR.drawable.geni_nav_account, GR.string.geni_home_nav_account)
)

/** Room a tab keeps on each side of its label, as Material's bar does. */
private val TAB_PADDING = 8.dp

/**
 * The bottom bar of the design, shared by Home, Tree, People and Account (placed by [MainShell]): [selected] is bold with a pill behind its icon.
 * When a label does not fit a quarter of the width (large text), the tabs share the width in proportion to their labels,
 * the bar grows to fit, and a label that still has no room wraps instead of being cut.
 */
@Composable
fun MainNavigationBar(selected: MainTab, container: Color, indicator: Color, onBackground: Color, variant: Color, onSelect: (MainTab) -> Unit) {
    val labels = tabs.map { stringResource(it.third) }
    val style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Bold)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // What each tab needs: its label in bold (the selected weight) and its padding, never less than the 64 dp pill
    val needs = labels.map { label ->
        with(density) { maxOf(measurer.measure(label, style, maxLines = 1).size.width.toDp(), 64.dp) } + TAB_PADDING * 2
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (needs.all { it <= maxWidth / tabs.size }) CompactBar(selected, labels, container, indicator, onBackground, variant, onSelect)
        else WideBar(selected, labels, needs.map { it.value }, container, indicator, onBackground, variant, onSelect)
    }
}

/** Material's bar: four equal tabs, 80 dp tall. */
@Composable
private fun CompactBar(selected: MainTab, labels: List<String>, container: Color, indicator: Color, onBackground: Color, variant: Color,
                       onSelect: (MainTab) -> Unit) {
    // No insets of its own: the screen pads for the system bars, and after a dialog Compose can see insets again that the activity consumed
    NavigationBar(containerColor = container, windowInsets = WindowInsets(0, 0, 0, 0)) {
        val colors = NavigationBarItemDefaults.colors(indicatorColor = indicator, selectedIconColor = onBackground,
            selectedTextColor = onBackground, unselectedIconColor = variant, unselectedTextColor = variant)
        tabs.forEachIndexed { index, (tab, icon, _) ->
            NavigationBarItem(selected = tab == selected, onClick = { onSelect(tab) },
                icon = { Icon(painterResource(icon), null) }, colors = colors,
                label = { Text(labels[index], fontSize = 12.sp, letterSpacing = 0.sp, fontWeight = if (tab == selected) FontWeight.Bold else FontWeight.Medium) })
        }
    }
}

/**
 * The same tabs for large text: each takes a share of the width in proportion to [weights] (what its label needs), so when the labels fit
 * together every one fits whole; the bar is at least 80 dp and grows with a wrapped label. Each whole tab stays the touch target.
 */
@Composable
private fun WideBar(selected: MainTab, labels: List<String>, weights: List<Float>, container: Color, indicator: Color, onBackground: Color,
                    variant: Color, onSelect: (MainTab) -> Unit) {
    Row(Modifier.fillMaxWidth().background(container).defaultMinSize(minHeight = 80.dp).selectableGroup()) {
        tabs.forEachIndexed { index, (tab, icon, _) ->
            val chosen = tab == selected
            val tint = if (chosen) onBackground else variant
            Column(
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                modifier = Modifier.weight(weights[index]).defaultMinSize(minHeight = 80.dp)
                    .selectable(selected = chosen, role = Role.Tab, onClick = { onSelect(tab) })
                    .padding(horizontal = TAB_PADDING, vertical = 12.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(64.dp, 32.dp)
                    .then(if (chosen) Modifier.background(indicator, CircleShape) else Modifier)) {
                    Icon(painterResource(icon), null, tint = tint)
                }
                Text(labels[index], color = tint, fontSize = 12.sp, letterSpacing = 0.sp, textAlign = TextAlign.Center,
                    fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium, style = MaterialTheme.typography.labelMedium.copy(hyphens = Hyphens.Auto)) // A wrapped label breaks at a syllable, with a hyphen
            }
        }
    }
}

/** Width of the rail on wide screens, as in the tablet artboard. */
val RAIL_WIDTH = 96.dp

/**
 * The start rail of the design for windows 600 dp wide and more: a 56 dp brand mark, then the four destinations 68 dp apart, each a 56 × 32 pill
 * over its label. The destinations scroll when the height is short (large text, a keyboard), so none is ever out of reach.
 */
@Composable
fun MainNavigationRail(selected: MainTab, container: Color, indicator: Color, onBackground: Color, variant: Color, brand: Color, onBrand: Color,
                       onSelect: (MainTab) -> Unit) {
    val labels = tabs.map { stringResource(it.third) }
    // 96 dp at normal text; large text widens it so no label breaks inside a word
    val style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Bold)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val width = maxOf(RAIL_WIDTH, with(density) { labels.maxOf { measurer.measure(it, style, maxLines = 1).size.width.toDp() } } + TAB_PADDING * 2)
    Column(Modifier.width(width).fillMaxHeight().background(container).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(top = 24.dp).size(56.dp).background(brand, RoundedCornerShape(20.dp))) {
            Icon(painterResource(GR.drawable.geni_nav_tree), null, tint = onBrand)
        }
        Column(Modifier.padding(top = 28.dp, bottom = 24.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            tabs.forEachIndexed { index, (tab, icon, _) ->
                val chosen = tab == selected
                val tint = if (chosen) onBackground else variant
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.width(width).defaultMinSize(minHeight = 56.dp)
                        .selectable(selected = chosen, role = Role.Tab, onClick = { onSelect(tab) }).padding(horizontal = 4.dp)) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(56.dp, 32.dp)
                        .then(if (chosen) Modifier.background(indicator, CircleShape) else Modifier)) {
                        Icon(painterResource(icon), null, tint = tint)
                    }
                    Text(labels[index], color = tint, fontSize = 12.sp, letterSpacing = 0.sp, textAlign = TextAlign.Center,
                        fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
