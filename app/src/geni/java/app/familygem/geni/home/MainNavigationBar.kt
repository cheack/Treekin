package app.familygem.geni.home

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.familygem.geni.R as GR

/** The bottom tabs of Treekin's main screens. */
enum class MainTab { HOME, TREE, PEOPLE, ACCOUNT }

/** The bottom bar of the design, shared by Home and People: [selected] is bold with a pill behind its icon. */
@Composable
fun MainNavigationBar(selected: MainTab, container: Color, indicator: Color, onBackground: Color, variant: Color, onSelect: (MainTab) -> Unit) {
    // No insets of its own: the screen pads for the system bars, and after a dialog Compose can see insets again that the activity consumed
    NavigationBar(containerColor = container, windowInsets = WindowInsets(0, 0, 0, 0)) {
        val colors = NavigationBarItemDefaults.colors(indicatorColor = indicator, selectedIconColor = onBackground,
            selectedTextColor = onBackground, unselectedIconColor = variant, unselectedTextColor = variant)
        @Composable
        fun tab(tab: MainTab, icon: Int, label: Int) = NavigationBarItem(selected = tab == selected, onClick = { onSelect(tab) },
            icon = { Icon(painterResource(icon), null) }, colors = colors,
            label = { Text(stringResource(label), fontSize = 12.sp, letterSpacing = 0.sp, fontWeight = if (tab == selected) FontWeight.Bold else FontWeight.Medium) })
        tab(MainTab.HOME, GR.drawable.geni_nav_home, GR.string.geni_home)
        tab(MainTab.TREE, GR.drawable.geni_nav_tree, GR.string.geni_home_nav_tree)
        tab(MainTab.PEOPLE, GR.drawable.geni_nav_people, GR.string.geni_home_nav_people)
        tab(MainTab.ACCOUNT, GR.drawable.geni_nav_account, GR.string.geni_home_nav_account)
    }
}
