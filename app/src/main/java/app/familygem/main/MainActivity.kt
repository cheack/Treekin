package app.familygem.main

import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.GravityCompat
import androidx.core.view.MenuProvider
import androidx.core.view.ViewCompat
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import app.familygem.Global
import app.familygem.R
import app.familygem.U
import app.familygem.constant.Choice
import app.familygem.databinding.MainActivityBinding
import app.familygem.util.InsetsUtil
import app.familygem.util.TreeUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Layout containing the main menu and displaying fragments.
 */
class MainActivity : AppCompatActivity() { // GENI-HOOK the drawer is MainDrawer, no NavigationView

    private lateinit var binding: MainActivityBinding
    lateinit var manager: FragmentManager
    internal lateinit var shell: app.familygem.geni.home.MainShell // GENI-HOOK (internal: the Tree's full screen)
    lateinit var drawer: app.familygem.geni.home.MainDrawerHost // GENI-HOOK
    /** The pages of the main view, bottom to top (GENI-HOOK: our own stack instead of the FragmentManager one). The last is on screen and resumed, the others are hidden and only started. */
    private val pages = ArrayList<BaseFragment>()
    val pageCount get() = pages.size
    /** The fragment visible on the main view. */
    val frontFragment: BaseFragment
        get() = pages.lastOrNull() ?: manager.fragments.lastOrNull { it is BaseFragment } as BaseFragment
    private val menuIds: List<Int> = listOf(
        R.id.menu_home, // GENI-HOOK
        R.id.menu_diagram, R.id.menu_persons, R.id.menu_families, R.id.menu_media, // GENI-HOOK no Notes, Sources, Repositories, Submitters entries
        R.id.menu_settings
    )
    private val fragments = listOf<Class<*>>(
        app.familygem.geni.home.HomeFragment::class.java, // GENI-HOOK
        DiagramFragment::class.java, app.familygem.geni.people.PeopleFragment::class.java, app.familygem.geni.families.FamilyListFragment::class.java, // GENI-HOOK People is PeopleFragment, also as a person picker; Families is FamilyListFragment
        app.familygem.geni.media.MediaListFragment::class.java, TreeSettingsFragment::class.java // GENI-HOOK Media is MediaListFragment, also as a media picker
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app.familygem.geni.ui.SystemBars.apply(this, status = app.familygem.geni.ui.SystemBars.Behind.DARK) // GENI-HOOK toolbar is dark, bars as App settings
        binding = MainActivityBinding.inflate(layoutInflater)
        manager = supportFragmentManager
        setContentView(binding.root)
        savedInstanceState?.getStringArrayList(STATE_PAGES)?.forEach { tag -> // GENI-HOOK the pages come back in their order
            (manager.findFragmentByTag(tag) as BaseFragment?)?.let { pages.add(it) }
        }
        shell = app.familygem.geni.home.MainShell(this, binding.mainBar, binding.mainRail, binding.mainToolbar) // GENI-HOOK
        drawer = app.familygem.geni.home.MainDrawerHost(this, shell, binding.mainLayout, binding.mainMenu, binding.mainToolbar) // GENI-HOOK
        lateinit var insetsUtil: InsetsUtil
        insetsUtil = InsetsUtil(binding.root) { full ->
            val it = shell.adjust(full, insetsUtil.last) // GENI-HOOK what the bar or rail leaves for the page
            drawer.pad(insetsUtil.last) // GENI-HOOK
            binding.mainToolbar.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                leftMargin = it.left; topMargin = it.top; rightMargin = it.right
            }
            frontFragment.interfacer?.invoke(it)
        }
        if (pages.isNotEmpty()) shell.show(pages.last()) // GENI-HOOK after a restore
        binding.mainShell.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> // GENI-HOOK the window was resized: bar or rail
            if (shell.resized(v.width)) ViewCompat.requestApplyInsets(binding.root)
        }
        setSupportActionBar(binding.mainToolbar)
        val toggle = ActionBarDrawerToggle(this, binding.mainLayout, binding.mainToolbar, R.string.drawer_open, R.string.drawer_close)
        binding.mainLayout.addDrawerListener(toggle)
        toggle.syncState()
        if (savedInstanceState == null) { // Loads only the first time, not rotating the screen
            val fragment: BaseFragment = if (intent.getBooleanExtra(Choice.PERSON, false)) app.familygem.geni.people.PeopleFragment() // GENI-HOOK a person picker is the People screen
            else if (intent.getBooleanExtra(Choice.MEDIA, false)) app.familygem.geni.media.MediaListFragment() // GENI-HOOK
            else if (intent.getBooleanExtra(Choice.NOTE, false)) NotesFragment()
            else if (intent.getBooleanExtra(Choice.SOURCE, false)) SourcesFragment()
            else if (intent.getBooleanExtra(Choice.REPOSITORY, false)) RepositoriesFragment()
            else if (intent.getBooleanExtra(app.familygem.geni.home.HomeFragment.OPEN_TREE, false)) DiagramFragment() // GENI-HOOK
            else app.familygem.geni.home.HomeFragment() // GENI-HOOK regular opening
            showFragment(fragment)
        }

        addMenuProvider(object : MenuProvider {
            override fun onCreateMenu(menu: Menu, inflater: MenuInflater) {
                binding.mainToolbar.apply {
                    visibility = if (shell.toolbarShown(frontFragment)) View.VISIBLE else View.GONE // GENI-HOOK Home, People and Account have their own titles
                    post { // Because sometimes onCreateMenu() is called before the fragment creation
                        if (isDestroyed) return@post // GENI-HOOK a screen rebuilt meanwhile (appearance, wallpaper colors) has no fragment any more
                        menu.clear()
                        if (Global.gc != null) frontFragment.updateToolbar(supportActionBar!!, menu, inflater)
                        if (Global.gc != null) app.familygem.geni.home.TreeMenu.addToolbarItems(this@MainActivity, frontFragment, menu) // GENI-HOOK
                    }
                }
            }

            override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
                frontFragment.selectItem(menuItem.itemId)
                return true
            }
        })

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (binding.mainLayout.isDrawerOpen(GravityCompat.START)) {
                    binding.mainLayout.closeDrawer(GravityCompat.START)
                } else {
                    // GENI-HOOK Home, Tree and People always leave; Account returns to a page it came from, or leaves if none
                    val tab = app.familygem.geni.home.MainShell.tabOf(this@MainActivity, frontFragment)
                    val leave = pages.size <= 1 || tab == app.familygem.geni.home.MainTab.HOME || tab == app.familygem.geni.home.MainTab.TREE ||
                            tab == app.familygem.geni.home.MainTab.PEOPLE ||
                            (tab == app.familygem.geni.home.MainTab.ACCOUNT && pages.dropLast(1).none { canReturnTo(it) })
                    if (leave) {
                        if (!app.familygem.geni.home.TreeMenu.leaveTree(this@MainActivity)) finish() // Goes back to TreesActivity GENI-HOOK closes the app instead
                    } else goBack()
                }
            }
        })
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(STATE_PAGES, ArrayList(pages.map { it.tag }))
    }

    /** Opens the page of a main menu entry (GENI-HOOK called by MainDrawer, was onNavigationItemSelected). */
    fun openMenuItem(itemId: Int) {
        // If we click Diagram and diagram is already displayed, shows the root person, possibly asking about multiple parents
        if (itemId == R.id.menu_diagram && frontFragment is DiagramFragment) {
            Global.indi = Global.settings.currentTree.root
            val openDiagram = Runnable { U.whichParentsToShow(this, Global.gc.getPerson(Global.indi), 1) }
            if (TreeUtil.isGlobalGedcomOk(openDiagram)) openDiagram.run()
        } else {
            var fragmentClass = fragments[menuIds.indexOf(itemId)]
            showFragment(pageOf(fragmentClass) ?: fragmentClass.getDeclaredConstructor().newInstance() as BaseFragment)
        }
        binding.mainLayout.closeDrawer(GravityCompat.START)
    }

    /** The page of this class already in the stack, if any. */
    fun pageOf(type: Class<*>): BaseFragment? = pages.firstOrNull { it.javaClass == type }

    /**
     * Displays a fragment in the main view. A page of the same class already in the stack comes to the front instead (no second history entry);
     * with [replace], or a fragment carrying arguments, the new one takes its place. Only the front page is visible, focusable and resumed.
     */
    fun showFragment(fragment: BaseFragment, replace: Boolean = false) {
        val tag = fragment.javaClass.simpleName
        val old = pages.firstOrNull { it.javaClass == fragment.javaClass }
        val front = pages.lastOrNull()
        val target: BaseFragment
        val transaction = manager.beginTransaction().setReorderingAllowed(true)
        // The page itself comes forward: a fresh page with arguments replaces the old one, but the old one handed back again
        // (a tab bringing the People page that a search opened) must not be removed and added in one go, which leaves nothing on screen
        if (old != null && !replace && (fragment === old || fragment.arguments == null)) {
            if (old === front) { // Selecting the page on screen again only refreshes it
                old.redisplay()
                return
            }
            transaction.hide(front!!).setMaxLifecycle(front, Lifecycle.State.STARTED).show(old).setMaxLifecycle(old, Lifecycle.State.RESUMED)
            pages.remove(old)
            target = old
        } else {
            if (old != null) {
                transaction.remove(old)
                pages.remove(old)
            }
            if (front != null && front !== old) transaction.hide(front).setMaxLifecycle(front, Lifecycle.State.STARTED)
            transaction.add(R.id.main_fragment, fragment, tag)
            target = fragment
        }
        pages.add(target)
        transaction.commit()
        pageChanged()
    }

    /** Removes the front page and brings the one below it back; pages that cannot be returned to (Tree settings, a signed-out Account) are removed too. */
    private fun goBack() {
        val transaction = manager.beginTransaction().setReorderingAllowed(true)
        transaction.remove(pages.removeAt(pages.lastIndex))
        while (pages.size > 1 && !canReturnTo(pages.last())) transaction.remove(pages.removeAt(pages.lastIndex))
        val front = pages.last()
        transaction.show(front).setMaxLifecycle(front, Lifecycle.State.RESUMED).commit()
        pageChanged()
    }

    private fun canReturnTo(page: BaseFragment) = page !is TreeSettingsFragment && page.canReturn()

    /** Takes a page out of the stack without a trace in the history; if it was on screen, the one below comes forward. */
    fun dropPage(page: BaseFragment) {
        val index = pages.indexOf(page)
        if (index < 0) return
        val transaction = manager.beginTransaction().setReorderingAllowed(true).remove(page)
        pages.removeAt(index)
        if (index == pages.size && pages.isNotEmpty()) transaction.show(pages.last()).setMaxLifecycle(pages.last(), Lifecycle.State.RESUMED)
        transaction.commit()
        pageChanged()
    }

    /** Drops every page and displays [fragment] alone. */
    private fun resetPages(fragment: BaseFragment) {
        val transaction = manager.beginTransaction().setReorderingAllowed(true)
        pages.forEach { transaction.remove(it) }
        pages.clear()
        pages.add(fragment)
        transaction.add(R.id.main_fragment, fragment, fragment.javaClass.simpleName).commit()
        pageChanged()
    }

    private fun pageChanged() {
        shell.show(frontFragment) // GENI-HOOK
        refreshToolbar()
        selectMenuItem()
        binding.root.post { ViewCompat.requestApplyInsets(binding.root) } // The page that comes forward may have missed the insets (FAB in PersonsFragment)
    }

    /** Highlights one item of the main menu. */
    private fun selectMenuItem() {
        drawer.refresh() // GENI-HOOK MainDrawer finds the page on screen itself
    }

    private fun refreshToolbar() {
        invalidateMenu()
    }

    /** Updates both toolbar and main menu. */
    fun refreshInterface() {
        if (!frontFragment.isSearching()) refreshToolbar()
        furnishMenu()
    }

    /** Updates title, 'Save' button and menu items count (GENI-HOOK of MainDrawer: no random image, no tree number). */
    fun furnishMenu() {
        drawer.refresh()
    }

    /** Saves the open tree now (Auto save off). GENI-HOOK was the Save button of the menu header. */
    fun saveTree() {
        val gedcom = Global.gc ?: return
        val treeId = Global.settings.openTree
        GlobalScope.launch(Dispatchers.IO) {
            // The unsaved flag goes off only if this revision committed and no newer edit came meanwhile; a failure is toasted
            val saved = TreeUtil.saveOpenTree(gedcom, treeId)
            withContext(Dispatchers.Main) {
                drawer.refresh()
                if (saved) Toast.makeText(this@MainActivity, R.string.saved, Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Drops the unsaved edits: reloads the tree from its file and shows the Tree. GENI-HOOK was the long press on the Save button. */
    fun revertTree() {
        lifecycleScope.launch(Dispatchers.IO) {
            TreeUtil.openGedcom(Global.settings.openTree, false)
            Global.edited = false
            withContext(Dispatchers.Main) {
                resetPages(DiagramFragment())
                binding.mainLayout.closeDrawer(GravityCompat.START)
                furnishMenu()
            }
        }
    }

    private companion object {
        const val STATE_PAGES = "geni_pages"
    }
}
