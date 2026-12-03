package app.familygem.geni.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.familygem.geni.home.DrawerDestination
import app.familygem.geni.home.MainDrawer
import app.familygem.geni.home.MainDrawerActions
import app.familygem.geni.home.MainDrawerState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The main menu panel with fixed state, in the four looks: on Families (no bar, so the tabs are listed too) with unsaved edits and a long
 * tree name, and on the Tree tab (Go to tree root, no tabs). The canvas is the panel's 360 dp at most.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w360dp-h900dp-notnight-xhdpi")
class DrawerScreenshotTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val actions = object : MainDrawerActions {
        override fun close() {}
        override fun rename() {}
        override fun save() {}
        override fun revert() {}
        override fun open(destination: DrawerDestination) {}
        override fun goToRoot() {}
        override fun syncBacklog() {}
        override fun settings() {}
    }

    private fun secondary() = MainDrawerState().apply {
        treeName = "Petrov and Ivanova families of Tver province, 1780–1950"
        families = 12
        media = 48
        unsaved = true
        destinations = true
        selected = DrawerDestination.FAMILIES
    }

    private fun tree() = MainDrawerState().apply {
        treeName = "Petrov test tree"
        families = 3
        media = 0
        selected = DrawerDestination.TREE
        rootAction = true
    }

    private fun shoot(name: String, look: Look, state: MainDrawerState) = rule.shoot(name, look) { MainDrawer(state, actions) }

    @Test fun secondaryLight() = shoot("drawer_secondary", Look.LIGHT, secondary())
    @Test @Config(qualifiers = "+night") fun secondaryDark() = shoot("drawer_secondary", Look.DARK, secondary())
    @Test fun secondaryLargeText() = shoot("drawer_secondary", Look.LARGE_TEXT, secondary())
    @Test @Config(qualifiers = "+ar-ldrtl") fun secondaryRtl() = shoot("drawer_secondary", Look.RTL, secondary())

    @Test fun treeLight() = shoot("drawer_tree", Look.LIGHT, tree())
    @Test @Config(qualifiers = "+night") fun treeDark() = shoot("drawer_tree", Look.DARK, tree())
}
