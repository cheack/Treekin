package app.familygem.geni

import android.content.Intent
import android.view.View
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.familygem.geni.home.DrawerDestination
import app.familygem.geni.home.MainDrawerTags
import org.junit.Rule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.Global
import app.familygem.Memory
import app.familygem.constant.Choice
import app.familygem.geni.home.HomeFragment
import app.familygem.geni.home.MainTab
import app.familygem.geni.home.MainTabs
import app.familygem.geni.people.PeopleFragment
import app.familygem.main.BaseFragment
import app.familygem.main.DiagramFragment
import app.familygem.main.MainActivity
import app.familygem.main.TreeSettingsFragment
import app.familygem.util.TreeUtil
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.Person
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The main screen shows one page at a time: the page on screen is the only one resumed, visible and focusable, whatever mix of native
 * (Tree) and Compose (Home, People) pages was stacked, and the stack comes back in order after Back and after the activity is recreated.
 * Runs on the tree open on the device, replaced by an in-memory one with auto save off, and puts everything back afterwards.
 */
@RunWith(AndroidJUnit4::class)
class MainShellTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private var autoSave = false
    private var prepared = false

    @Before
    fun setUp() {
        GeniGlue.install()
        assumeTrue("needs an open tree", Global.settings.currentTree != null)
        prepared = true
        autoSave = Global.settings.autoSave
        Global.settings.autoSave = false
        val gedcom = Gedcom()
        gedcom.header = TreeUtil.createHeader("test.json")
        gedcom.addPerson(Person().apply { id = "I1"; addName(Name().apply { value = "Fyodor /Petrov/" }) })
        gedcom.addPerson(Person().apply { id = "I2"; addName(Name().apply { value = "Ivan /Petrov/" }) })
        gedcom.createIndexes()
        Global.gc = gedcom
        Global.shouldSave = false
        Global.edited = false
    }

    @After
    fun tearDown() {
        if (!prepared) return // Skipped: nothing was changed, so nothing is put back
        Global.settings.autoSave = autoSave
        Global.settings.save()
        Global.gc = null
        Memory.clear()
    }

    private fun ActivityScenario<MainActivity>.sync(settle: Long = 300, action: (MainActivity) -> Unit = {}) {
        onActivity(action)
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        Thread.sleep(settle) // Fragment transactions and the Compose pages settle
    }

    /** [front] is the only page that is resumed, shown (so reachable by Tab, D-pad and TalkBack) and not hidden. */
    private fun assertOnlyFront(main: MainActivity, front: Class<out BaseFragment>) {
        assertTrue("front is ${main.frontFragment}", front.isInstance(main.frontFragment))
        val pages = main.manager.fragments.filterIsInstance<BaseFragment>()
        assertTrue(pages.contains(main.frontFragment))
        for (page in pages) {
            if (page === main.frontFragment) {
                assertFalse("$page hidden", page.isHidden)
                assertTrue("$page not resumed", page.isResumed)
                assertTrue("$page view not shown", page.view!!.isShown)
            } else {
                assertTrue("$page not hidden", page.isHidden)
                assertFalse("$page resumed under the front page", page.isResumed)
                val view = page.view
                if (view != null) {
                    assertFalse("$page view still shown", view.isShown)
                    assertTrue("$page still shows ${view.visibility}", view.visibility == View.GONE || !view.isShown)
                }
            }
        }
        // Nothing the user could Tab to belongs to a covered page
        val focus = main.currentFocus
        if (focus != null) for (page in pages) if (page !== main.frontFragment) assertFalse(isInside(focus, page.view))
    }

    private fun isInside(view: View, root: View?): Boolean {
        var parent: Any? = view
        while (parent is View) {
            if (parent === root) return true
            parent = parent.parent
        }
        return false
    }

    private fun context(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun drawerLayout(main: MainActivity) = main.findViewById<androidx.drawerlayout.widget.DrawerLayout>(app.familygem.R.id.main_layout)

    private fun openDrawer(main: MainActivity) = drawerLayout(main).openDrawer(androidx.core.view.GravityCompat.START, false)

    private fun closeDrawer(main: MainActivity) = drawerLayout(main).closeDrawer(androidx.core.view.GravityCompat.START, false)

    private fun isDrawerOpen(main: MainActivity) = drawerLayout(main).isDrawerOpen(androidx.core.view.GravityCompat.START)

    /** Taps the drawer control tagged [tag] and lets the page change settle. */
    private fun ActivityScenario<MainActivity>.tapDrawer(tag: String) {
        compose.onNodeWithTag(tag).performScrollTo().performClick()
        sync(settle = 600)
    }

    @Test
    fun peopleOpenedBySearchComesBackFromItsTab() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            // Home's Search opens People with the search focused; Home, then the People tab again must show that page, not an empty one
            scenario.sync { it.showFragment(PeopleFragment.withSearchFocus()) }
            scenario.sync { MainTabs.show(it, MainTab.HOME) }
            scenario.sync { assertOnlyFront(it, HomeFragment::class.java) }
            scenario.sync { MainTabs.show(it, MainTab.PEOPLE) }
            scenario.sync {
                assertOnlyFront(it, PeopleFragment::class.java)
                assertEquals(2, it.pageCount)
            }
        }
    }

    @Test
    fun onlyTheFrontPageIsActive() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.sync { assertTrue(it.frontFragment is HomeFragment) }
            scenario.sync { MainTabs.show(it, MainTab.PEOPLE) }
            scenario.sync { assertOnlyFront(it, PeopleFragment::class.java) }
            scenario.sync { MainTabs.show(it, MainTab.TREE) }
            scenario.sync { assertOnlyFront(it, DiagramFragment::class.java); assertEquals(3, it.pageCount) }
            // Home again: it comes forward, no second Home entry
            scenario.sync { MainTabs.show(it, MainTab.HOME) }
            scenario.sync { assertOnlyFront(it, HomeFragment::class.java); assertEquals(3, it.pageCount) }
            // Back from a tab leaves the app, whatever the history holds
            scenario.sync { it.onBackPressedDispatcher.onBackPressed() }
            scenario.sync { assertTrue(it.isFinishing) }
        }
    }

    @Test
    fun theBarFollowsTheFrontPage() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun navigation(main: MainActivity): Int {
                val bar = main.findViewById<View>(app.familygem.R.id.main_bar_box)
                val rail = main.findViewById<View>(app.familygem.R.id.main_rail)
                val wide = main.resources.configuration.screenWidthDp >= 600
                // One of them, by width, and never both
                assertTrue(bar.visibility == View.GONE || rail.visibility == View.GONE)
                return if (wide) rail.visibility else bar.visibility
            }
            for (tab in listOf(MainTab.HOME, MainTab.TREE, MainTab.PEOPLE)) {
                scenario.sync { MainTabs.show(it, tab) }
                scenario.sync { assertEquals("$tab", View.VISIBLE, navigation(it)) }
            }
            // A drawer page has none, and the page keeps the whole height
            scenario.sync { it.showFragment(TreeSettingsFragment()) }
            scenario.sync { assertEquals(View.GONE, navigation(it)) }
            // The bar lies over the bottom of the page, which runs under it and keeps the bar's height free at the bottom
            scenario.sync { MainTabs.show(it, MainTab.TREE) }
            scenario.sync {
                val bar = it.findViewById<View>(app.familygem.R.id.main_bar_box)
                val page = it.findViewById<View>(app.familygem.R.id.main_fragment)
                if (bar.visibility == View.VISIBLE) {
                    val barBottom = IntArray(2).also { xy -> bar.getLocationOnScreen(xy) }[1] + bar.height
                    val pageBottom = IntArray(2).also { xy -> page.getLocationOnScreen(xy) }[1] + page.height
                    assertEquals("page bottom", barBottom, pageBottom)
                    assertEquals("Tree padding", bar.height, it.findViewById<View>(app.familygem.R.id.diagram_frame).paddingBottom)
                }
            }
        }
    }

    /** The Tree's Full screen hides the menu, the bar and the system bars; Back, or another tab, brings them back. */
    @Test
    fun treeFullScreenEndsWithBackOrAnotherTab() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun button(main: MainActivity, description: Int): View? = ArrayList<View>().also {
                main.window.decorView.findViewsWithText(it, context(description), View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
            }.firstOrNull { it.isShown }
            fun bar(main: MainActivity) = main.findViewById<View>(app.familygem.R.id.main_bar_box).visibility
            fun menu(main: MainActivity) = main.findViewById<View>(app.familygem.R.id.diagram_hamburger).visibility
            fun systemBars(main: MainActivity) = androidx.core.view.ViewCompat.getRootWindowInsets(main.window.decorView)!!
                .isVisible(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            val wide = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration.screenWidthDp >= 600
            scenario.sync { MainTabs.show(it, MainTab.TREE) }
            scenario.sync(settle = 1500) { button(it, app.familygem.R.string.geni_tree_fullscreen)!!.performClick() }
            scenario.sync(settle = 800) {
                if (!wide) assertEquals(View.GONE, bar(it))
                assertEquals(View.GONE, menu(it))
                assertFalse(systemBars(it))
                assertTrue(button(it, app.familygem.R.string.geni_tree_fullscreen_exit) != null)
            }
            // Back leaves full screen, not the Tree
            scenario.sync { it.onBackPressedDispatcher.onBackPressed() }
            scenario.sync(settle = 800) {
                assertFalse(it.isFinishing)
                assertOnlyFront(it, DiagramFragment::class.java)
                if (!wide) assertEquals(View.VISIBLE, bar(it))
                assertEquals(View.VISIBLE, menu(it))
                assertTrue(systemBars(it))
            }
            // Another tab ends it too, and the Tree shows its buttons when it comes back
            scenario.sync { button(it, app.familygem.R.string.geni_tree_fullscreen)!!.performClick() }
            scenario.sync { MainTabs.show(it, MainTab.HOME) }
            scenario.sync(settle = 800) {
                if (!wide) assertEquals(View.VISIBLE, bar(it))
                assertTrue(systemBars(it))
            }
            scenario.sync { MainTabs.show(it, MainTab.TREE) }
            scenario.sync {
                assertEquals(View.VISIBLE, menu(it))
                assertTrue(button(it, app.familygem.R.string.geni_tree_fullscreen) != null)
            }
        }
    }

    /** Home, People and Account have no toolbar: they pad the status bar themselves and open the drawer from their own button. */
    @Test
    fun ownTitlesReplaceTheToolbar() {
        fun toolbar(main: MainActivity) = main.findViewById<View>(app.familygem.R.id.main_toolbar).visibility
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun checkOwnTop(main: MainActivity) {
                assertEquals("toolbar over ${main.frontFragment}", View.GONE, toolbar(main))
                // The page starts at the top of the window and pads the status bar: no blank toolbar space, the title clears the status bar
                val top = androidx.core.view.ViewCompat.getRootWindowInsets(main.window.decorView)!!
                    .getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout()).top
                val page = main.frontFragment.requireView()
                val content = if (page is android.view.ViewGroup && page !is androidx.compose.ui.platform.ComposeView)
                    page.findViewById(app.familygem.R.id.geni_account_root) ?: page.getChildAt(0) else page
                assertEquals("${main.frontFragment} starts", 0, IntArray(2).also { content.getLocationInWindow(it) }[1])
                // A Compose page leaves the space inside its list, which scrolls under the blurred strip over the status bar
                if (content is androidx.compose.ui.platform.ComposeView) assertEquals("${main.frontFragment} view padding", 0, content.paddingTop)
                else assertEquals("${main.frontFragment} pads", top, content.paddingTop)
                val strip = main.findViewById<View>(app.familygem.R.id.main_status_blur)
                assertEquals("status strip", View.VISIBLE, strip.visibility)
                assertEquals("status strip height", top, strip.height)
            }
            fun drawer(main: MainActivity) = main.findViewById<androidx.drawerlayout.widget.DrawerLayout>(app.familygem.R.id.main_layout)
            // Not Account: on this in-memory tree it finds no Geni tree and hands over to the Sign in screen (checked on the device)
            for (tab in listOf(MainTab.HOME, MainTab.PEOPLE)) {
                scenario.sync { MainTabs.show(it, tab) }
                scenario.sync(settle = 600) { checkOwnTop(it) }
                // Its drawer button opens the drawer
                scenario.sync(settle = 600) { app.familygem.geni.home.MainShell.drawerAction(it, it.frontFragment)!!.invoke() }
                scenario.sync {
                    assertTrue("$tab drawer", drawer(it).isDrawerOpen(androidx.core.view.GravityCompat.START))
                    drawer(it).closeDrawer(androidx.core.view.GravityCompat.START, false)
                }
            }
            // After a recreation and after Back too
            scenario.recreate()
            scenario.sync(settle = 600) { checkOwnTop(it) }
            scenario.sync { MainTabs.show(it, MainTab.TREE) }
            scenario.sync { assertEquals(View.GONE, toolbar(it)) }
            scenario.sync { MainTabs.show(it, MainTab.HOME) }
            scenario.sync(settle = 600) { checkOwnTop(it) }
            // The drawer has no Notes, Sources, Repositories or Submitters, also for an upgraded install with advanced tools on
            scenario.sync { openDrawer(it) }
            for (gone in listOf(app.familygem.R.string.notes, app.familygem.R.string.sources, app.familygem.R.string.repositories, app.familygem.R.string.submitters))
                compose.onAllNodes(hasText(context(gone)) and hasAnyAncestor(hasTestTag(MainDrawerTags.PANEL))).assertCountEquals(0)
            scenario.sync { closeDrawer(it) }
            // A drawer page keeps the toolbar and its drawer button
            scenario.sync { it.showFragment(TreeSettingsFragment()) }
            scenario.sync { assertEquals(View.VISIBLE, toolbar(it)) }
        }
        // A picker keeps the toolbar on every page
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java).putExtra(Choice.PERSON, true)).use { scenario ->
            scenario.sync { MainTabs.show(it, MainTab.HOME) }
            scenario.sync {
                assertEquals(View.VISIBLE, toolbar(it))
                assertEquals(null, app.familygem.geni.home.MainShell.drawerAction(it, it.frontFragment))
            }
        }
    }

    @Test
    fun recreationKeepsTheStackAndTheFront() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.sync { MainTabs.show(it, MainTab.PEOPLE) }
            scenario.sync { MainTabs.show(it, MainTab.TREE) }
            scenario.recreate()
            scenario.sync { assertOnlyFront(it, DiagramFragment::class.java); assertEquals(3, it.pageCount) }
            scenario.recreate()
            scenario.sync { assertOnlyFront(it, DiagramFragment::class.java); assertEquals(3, it.pageCount) }
            scenario.sync { it.onBackPressedDispatcher.onBackPressed() }
            scenario.sync { assertTrue(it.isFinishing) }
        }
    }

    @Test
    fun rapidTabTapsLeaveOnePagePerClass() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            // All in one step, before any transaction has run
            scenario.sync {
                repeat(3) { _ ->
                    MainTabs.show(it, MainTab.PEOPLE)
                    MainTabs.show(it, MainTab.TREE)
                    MainTabs.show(it, MainTab.HOME)
                }
                MainTabs.show(it, MainTab.PEOPLE)
            }
            scenario.sync {
                assertOnlyFront(it, PeopleFragment::class.java)
                assertEquals(3, it.pageCount)
                assertEquals(3, it.manager.fragments.filterIsInstance<BaseFragment>().size)
            }
        }
    }

    @Test
    fun treeSettingsIsSkippedByBack() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.sync { MainTabs.show(it, MainTab.TREE) }
            scenario.sync { it.showFragment(TreeSettingsFragment()) }
            scenario.sync { assertOnlyFront(it, TreeSettingsFragment::class.java) }
            scenario.sync { it.openMenuItem(app.familygem.R.id.menu_families) } // A page that still follows history
            scenario.sync { assertOnlyFront(it, app.familygem.geni.families.FamilyListFragment::class.java) }
            scenario.sync { it.onBackPressedDispatcher.onBackPressed() }
            // Settings sits below Families and is not returned to
            scenario.sync { assertOnlyFront(it, DiagramFragment::class.java); assertEquals(2, it.pageCount) }
        }
    }

    @Test
    fun aFreshDiagramReplacesTheOldOne() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            var first: BaseFragment? = null
            scenario.sync { MainTabs.show(it, MainTab.TREE); first = it.frontFragment }
            scenario.sync { MainTabs.show(it, MainTab.HOME) }
            scenario.sync { it.showFragment(DiagramFragment(), replace = true) }
            scenario.sync {
                assertOnlyFront(it, DiagramFragment::class.java)
                assertFalse(first === it.frontFragment)
                assertEquals(2, it.pageCount)
            }
        }
    }

    @Test
    fun aPickerKeepsItsListAndTheTabsStillSwitch() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java).putExtra(Choice.PERSON, true)).use { scenario ->
            scenario.sync { assertNotNull(it.frontFragment) }
            scenario.sync { MainTabs.show(it, MainTab.PEOPLE) }
            scenario.sync { assertOnlyFront(it, PeopleFragment::class.java) }
            scenario.sync { MainTabs.show(it, MainTab.TREE) }
            scenario.sync { assertOnlyFront(it, DiagramFragment::class.java) }
        }
    }

    @Test
    fun aPickerKeepsItsModeWhenCoveredAndUncovered() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        for (choice in listOf(Choice.PERSON, Choice.MEDIA, Choice.SOURCE)) {
            ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java).putExtra(choice, true)).use { scenario ->
                scenario.sync { MainTabs.show(it, MainTab.TREE) }
                scenario.sync { it.onBackPressedDispatcher.onBackPressed() }
                scenario.sync { assertTrue("$choice lost", it.intent.getBooleanExtra(choice, false)) }
            }
        }
    }

    /** Media is Treekin's grid with its own header: from the menu it opens the drawer, as a media picker it has a back arrow. */
    @Test
    fun mediaIsTheTreekinGridInTheMenuAndThePicker() {
        fun toolbar(main: MainActivity) = main.findViewById<View>(app.familygem.R.id.main_toolbar).visibility
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.sync { MainTabs.show(it, MainTab.HOME) }
            scenario.sync { openDrawer(it) }
            scenario.tapDrawer(MainDrawerTags.of(DrawerDestination.MEDIA))
            scenario.sync {
                assertOnlyFront(it, app.familygem.geni.media.MediaListFragment::class.java)
                assertEquals(View.GONE, toolbar(it))
                assertEquals(DrawerDestination.MEDIA, it.drawer.shown.selected)
            }
            compose.onNodeWithTag("medialist:screen").assertExists()
            compose.onNodeWithTag("medialist:back").assertDoesNotExist()
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java).putExtra(Choice.MEDIA, true)).use { scenario ->
            scenario.sync {
                assertOnlyFront(it, app.familygem.geni.media.MediaListFragment::class.java)
                assertEquals(View.GONE, toolbar(it))
            }
            compose.onNodeWithTag("medialist:back").assertExists()
        }
    }

    @Test
    fun accountCoveredBeforeItAnswersLeavesTheVisiblePageAlone() {
        assumeTrue("needs a Geni login", Geni.isConfigured && app.familygem.geni.auth.EncryptedTokenStore(
            InstrumentationRegistry.getInstrumentation().targetContext).get() != null)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            // Account is opened and left in one step: its check runs (or is skipped) while the user is already on People,
            // and whatever it answers, a revoked login too, must not pull the user away
            scenario.sync(settle = 0) {
                MainTabs.show(it, MainTab.ACCOUNT)
                MainTabs.show(it, MainTab.PEOPLE)
            }
            Thread.sleep(3000)
            scenario.sync { assertOnlyFront(it, PeopleFragment::class.java) }
        }
    }

    /** On a tab the drawer holds the tree and the app, not the tabs; a row opens its page and closes the drawer. */
    @Test
    fun theDrawerOnATabLeadsToTheTreePages() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.sync { MainTabs.show(it, MainTab.HOME) }
            scenario.sync { openDrawer(it) }
            scenario.sync {
                val state = it.drawer.shown
                assertFalse("tabs listed beside the bar", state.destinations)
                assertEquals(DrawerDestination.HOME, state.selected)
                assertEquals(Global.settings.currentTree.title, state.treeName)
                assertFalse("Go to tree root off the Tree", state.rootAction)
            }
            compose.onNodeWithTag(MainDrawerTags.of(DrawerDestination.HOME)).assertDoesNotExist()
            for (tag in listOf(MainDrawerTags.CLOSE, MainDrawerTags.of(DrawerDestination.FAMILIES),
                MainDrawerTags.of(DrawerDestination.MEDIA), MainDrawerTags.SYNC, MainDrawerTags.SETTINGS))
                compose.onNodeWithTag(tag).assertExists()
            compose.onNodeWithTag(MainDrawerTags.of(DrawerDestination.TREE_SETTINGS)).assertDoesNotExist() // Not in the menu
            compose.onNodeWithTag(MainDrawerTags.SAVE).assertDoesNotExist() // Nothing to save
            compose.onNodeWithText(context(app.familygem.R.string.rename)).assertDoesNotExist() // No Rename in the menu
            scenario.tapDrawer(MainDrawerTags.of(DrawerDestination.FAMILIES))
            scenario.sync {
                assertFalse("drawer still open", isDrawerOpen(it))
                assertOnlyFront(it, app.familygem.geni.families.FamilyListFragment::class.java)
            }
        }
    }

    /** A page without the bar (Families) lists the tabs in the drawer, so the user can go straight back to one. */
    @Test
    fun theDrawerOfAPageWithoutTheBarListsTheTabs() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.sync { it.openMenuItem(app.familygem.R.id.menu_families) }
            scenario.sync { openDrawer(it) }
            scenario.sync {
                assertTrue(it.drawer.shown.destinations)
                assertEquals(DrawerDestination.FAMILIES, it.drawer.shown.selected)
            }
            compose.onNodeWithTag(MainDrawerTags.of(DrawerDestination.FAMILIES)).assertIsSelected()
            scenario.tapDrawer(MainDrawerTags.of(DrawerDestination.PEOPLE))
            scenario.sync {
                assertFalse(isDrawerOpen(it))
                assertOnlyFront(it, PeopleFragment::class.java)
                assertFalse(it.drawer.shown.destinations)
            }
        }
    }

    /** Back from each main tab leaves the app, with several pages in history. */
    @Test
    fun backFromEachMainTabLeaves() {
        for (tab in listOf(MainTab.HOME, MainTab.TREE, MainTab.PEOPLE)) {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.sync { MainTabs.show(it, MainTab.PEOPLE); MainTabs.show(it, MainTab.TREE); MainTabs.show(it, MainTab.HOME) }
                scenario.sync { MainTabs.show(it, tab) }
                scenario.sync { assertTrue("$tab has history", it.pageCount > 1) }
                scenario.sync { it.onBackPressedDispatcher.onBackPressed() }
                scenario.sync { assertTrue("$tab", it.isFinishing) }
            }
        }
    }

    /** Back closes the open drawer and leaves the page and the history as they were. */
    @Test
    fun backClosesTheDrawerOnly() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.sync { MainTabs.show(it, MainTab.PEOPLE) }
            var pages = 0
            scenario.sync { pages = it.pageCount; openDrawer(it) }
            scenario.sync { assertTrue(isDrawerOpen(it)) }
            scenario.sync(settle = 600) { it.onBackPressedDispatcher.onBackPressed() }
            scenario.sync {
                assertFalse(isDrawerOpen(it))
                assertOnlyFront(it, PeopleFragment::class.java)
                assertEquals(pages, it.pageCount)
            }
        }
    }

    /** With unsaved edits the header offers Save; saving hides it again. */
    @Test
    fun saveShowsOnlyWithUnsavedEdits() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.sync { Global.shouldSave = true; it.furnishMenu(); openDrawer(it) }
            compose.onNodeWithTag(MainDrawerTags.SAVE).assertExists()
            compose.onNodeWithTag(MainDrawerTags.MORE).assertExists()
            scenario.sync { Global.shouldSave = false; it.furnishMenu() }
            compose.onNodeWithTag(MainDrawerTags.SAVE).assertDoesNotExist()
            compose.onNodeWithTag(MainDrawerTags.MORE).assertDoesNotExist()
        }
    }

    /** On the Tree, Go to tree root brings the tree's root person back to the center. */
    @Test
    fun goToTreeRootRestoresTheRoot() {
        val tree = Global.settings.currentTree
        val root = tree.root
        try {
            tree.root = "I1"
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.sync { MainTabs.show(it, MainTab.TREE) }
                scenario.sync { Global.indi = "I2"; openDrawer(it) }
                scenario.sync { assertTrue(it.drawer.shown.rootAction) }
                scenario.tapDrawer(MainDrawerTags.ROOT)
                scenario.sync {
                    assertFalse(isDrawerOpen(it))
                    assertEquals("I1", Global.indi)
                    assertTrue(it.frontFragment is DiagramFragment)
                }
            }
        } finally {
            tree.root = root
        }
    }

    /** A picker has no bar: its drawer lists the tabs, keeps its People list, and the list still returns the chosen person. */
    @Test
    fun aPickerDrawerKeepsItsRoutesAndReturnsTheRecord() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ActivityScenario.launchActivityForResult<MainActivity>(Intent(context, MainActivity::class.java).putExtra(Choice.PERSON, true)).use { scenario ->
            scenario.sync { openDrawer(it) }
            scenario.sync {
                assertTrue(it.drawer.shown.destinations)
                assertEquals(DrawerDestination.PEOPLE, it.drawer.shown.selected)
            }
            scenario.tapDrawer(MainDrawerTags.of(DrawerDestination.FAMILIES))
            scenario.sync { assertOnlyFront(it, app.familygem.geni.families.FamilyListFragment::class.java); openDrawer(it) }
            scenario.tapDrawer(MainDrawerTags.of(DrawerDestination.PEOPLE))
            scenario.sync {
                assertOnlyFront(it, PeopleFragment::class.java)
            }
            compose.waitUntil(5000) { compose.onAllNodes(hasTestTag("people:row")).fetchSemanticsNodes().isNotEmpty() }
            compose.onAllNodes(hasTestTag("people:row"))[0].performClick()
            assertEquals(android.app.Activity.RESULT_OK, scenario.result.resultCode)
            assertNotNull(scenario.result.resultData.getStringExtra(app.familygem.constant.Extra.RELATIVE_ID))
        }
    }

    /** Persons I1 -> I2 -> I3, each the child of the previous one, so every profile has a relative to open. */
    private fun chain() {
        Memory.clear()
        val gedcom = Global.gc
        gedcom.addPerson(Person().apply { id = "I3"; addName(Name().apply { value = "Olga /Petrova/" }) })
        for ((parent, child) in listOf("I1" to "I2", "I2" to "I3")) {
            val family = org.folg.gedcom.model.Family().apply { id = "F$parent" }
            gedcom.addFamily(family)
            app.familygem.util.FamilyUtil.linkPerson(gedcom.getPerson(parent), family, app.familygem.constant.Relation.PARTNER)
            app.familygem.util.FamilyUtil.linkPerson(gedcom.getPerson(child), family, app.familygem.constant.Relation.CHILD)
        }
        gedcom.createIndexes()
    }

    private fun resumed(): android.app.Activity? {
        var found: android.app.Activity? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            found = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).firstOrNull()
        }
        return found
    }

    /** Waits for the resumed screen to be a profile of [id], other than [over] (the one it opened from), and returns it. */
    private fun profileOf(id: String, over: android.app.Activity? = null): app.familygem.profile.ProfileActivity {
        val end = System.currentTimeMillis() + 8000
        while (System.currentTimeMillis() < end) {
            val activity = resumed()
            if (activity is app.familygem.profile.ProfileActivity && !activity.isFinishing && activity !== over && (Memory.getLeaderObject() as? Person)?.id == id) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                Thread.sleep(400)
                return activity
            }
            Thread.sleep(100)
        }
        throw AssertionError("no profile of $id: ${resumed()}, leader ${(Memory.getLeaderObject() as? Person)?.id}")
    }

    private fun assertVisiblePerson(id: String) {
        assertEquals(id, (Memory.getLeaderObject() as Person).id)
        assertEquals(id, Global.indi)
    }

    private fun onMain(action: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(action)

    private fun cardShown(activity: android.app.Activity): Boolean {
        val content = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
        val card = (0 until content.childCount).map { content.getChildAt(it) }.filterIsInstance<androidx.compose.ui.platform.ComposeView>().firstOrNull() // None when a page was asked for
        return card?.visibility == View.VISIBLE
    }

    /** Back from a relative's profile returns to the profile just left, one at a time, whichever way it was opened. */
    @Test
    fun backReturnsToThePreviousProfile() {
        chain()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.sync { MainTabs.show(it, MainTab.PEOPLE) }
            scenario.sync(settle = 600) { (it.frontFragment as PeopleFragment).open(Global.gc.getPerson("I1")) }
            var a = profileOf("I1")
            assertVisiblePerson("I1")
            onMain { app.familygem.geni.profile.ProfileOverviewHost.actionsOf(a)!!.openRelative(Global.gc.getPerson("I2")) }
            val b = profileOf("I2", a)
            assertVisiblePerson("I2")
            onMain { app.familygem.geni.profile.ProfileOverviewHost.actionsOf(b)!!.openRelative(Global.gc.getPerson("I3")) }
            val c = profileOf("I3", b)
            assertVisiblePerson("I3")
            // The arrow of the card, then the system Back
            onMain { app.familygem.geni.profile.ProfileOverviewHost.actionsOf(c)!!.back() }
            profileOf("I2", c)
            assertVisiblePerson("I2")
            onMain { b.onBackPressedDispatcher.onBackPressed() }
            a = profileOf("I1", b)
            assertVisiblePerson("I1")
            onMain { a.onBackPressedDispatcher.onBackPressed() }
            val end = System.currentTimeMillis() + 5000
            while (resumed() !is MainActivity && System.currentTimeMillis() < end) Thread.sleep(100)
            scenario.sync { assertOnlyFront(it, PeopleFragment::class.java) }
        }
    }

    /** "See all" of Family opens the Relatives screen over the card; a relative opens its own card; Back unwinds screen, then card. */
    @Test
    fun backFromTheRelativesScreenReturnsToItsCard() {
        chain()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.sync { MainTabs.show(it, MainTab.PEOPLE) }
            scenario.sync(settle = 600) { (it.frontFragment as PeopleFragment).open(Global.gc.getPerson("I1")) }
            val a = profileOf("I1")
            assertTrue(cardShown(a))
            assertFalse(app.familygem.geni.profile.ProfileOverviewHost.relativesShown(a))
            onMain { app.familygem.geni.profile.ProfileOverviewHost.actionsOf(a)!!.showFamily() } // See all
            Thread.sleep(500)
            assertTrue(app.familygem.geni.profile.ProfileOverviewHost.relativesShown(a))
            onMain {
                val actions = app.familygem.geni.profile.ProfileOverviewHost.relativesActionsOf(a)!!
                val overview = app.familygem.geni.profile.RelativesOverviewModel.build(a, Global.gc, Global.gc.getPerson("I1"))
                actions.openRelative(overview.groups.first().members.first())
            }
            val b = profileOf("I2", a)
            assertVisiblePerson("I2")
            assertTrue(cardShown(b)) // The relative opens on its card
            onMain { b.onBackPressedDispatcher.onBackPressed() }
            profileOf("I1", b)
            assertVisiblePerson("I1")
            assertTrue("A's Relatives screen is still there", app.familygem.geni.profile.ProfileOverviewHost.relativesShown(a))
            onMain { a.onBackPressedDispatcher.onBackPressed() }
            Thread.sleep(500)
            assertFalse(app.familygem.geni.profile.ProfileOverviewHost.relativesShown(a))
            assertTrue("A's card", cardShown(a))
            onMain { a.onBackPressedDispatcher.onBackPressed() }
            val end = System.currentTimeMillis() + 5000
            while (resumed() !is MainActivity && System.currentTimeMillis() < end) Thread.sleep(100)
            scenario.sync { assertOnlyFront(it, PeopleFragment::class.java) }
        }
    }
}
