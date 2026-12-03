package app.familygem.main

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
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
import app.familygem.constant.Extra
import app.familygem.constant.Image
import app.familygem.constant.Type
import app.familygem.databinding.MainActivityBinding
import app.familygem.detail.MediaActivity
import app.familygem.util.FileUtil
import app.familygem.util.InsetsUtil
import app.familygem.util.TreeUtil
import app.familygem.visitor.FindStack
import app.familygem.visitor.MediaList
import app.familygem.visitor.NoteList
import app.familygem.visitor.NoteSourcesList
import com.google.android.material.navigation.NavigationView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Layout containing the main menu and displaying fragments.
 */
class MainActivity : AppCompatActivity(), NavigationView.OnNavigationItemSelectedListener {

    private lateinit var binding: MainActivityBinding
    lateinit var manager: FragmentManager
    private lateinit var shell: app.familygem.geni.home.MainShell // GENI-HOOK
    private var shownExpert: Boolean? = null // GENI-HOOK
    /** The pages of the main view, bottom to top (GENI-HOOK: our own stack instead of the FragmentManager one). The last is on screen and resumed, the others are hidden and only started. */
    private val pages = ArrayList<BaseFragment>()
    val pageCount get() = pages.size
    /** The fragment visible on the main view. */
    val frontFragment: BaseFragment
        get() = pages.lastOrNull() ?: manager.fragments.lastOrNull { it is BaseFragment } as BaseFragment
    private val menuIds: List<Int> = listOf(
        R.id.menu_home, // GENI-HOOK
        R.id.menu_diagram, R.id.menu_persons, R.id.menu_families, R.id.menu_media, R.id.menu_notes,
        R.id.menu_sources, R.id.menu_repositories, R.id.menu_submitters, R.id.menu_settings
    )
    private val fragments = listOf<Class<*>>(
        app.familygem.geni.home.HomeFragment::class.java, // GENI-HOOK
        DiagramFragment::class.java, app.familygem.geni.people.PeopleFragment::class.java, FamiliesFragment::class.java, // GENI-HOOK People is PeopleFragment, a picker keeps PersonsFragment
        GalleryFragment::class.java, NotesFragment::class.java, SourcesFragment::class.java, RepositoriesFragment::class.java,
        SubmittersFragment::class.java, TreeSettingsFragment::class.java
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT))
        binding = MainActivityBinding.inflate(layoutInflater)
        manager = supportFragmentManager
        setContentView(binding.root)
        savedInstanceState?.getStringArrayList(STATE_PAGES)?.forEach { tag -> // GENI-HOOK the pages come back in their order
            (manager.findFragmentByTag(tag) as BaseFragment?)?.let { pages.add(it) }
        }
        shell = app.familygem.geni.home.MainShell(this, binding.mainBar, binding.mainRail) // GENI-HOOK
        lateinit var insetsUtil: InsetsUtil
        insetsUtil = InsetsUtil(binding.root) { full ->
            val it = shell.adjust(full, insetsUtil.last) // GENI-HOOK what the bar or rail leaves for the page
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
        binding.mainMenu.setNavigationItemSelectedListener(this)
        if (savedInstanceState == null) { // Loads only the first time, not rotating the screen
            val fragment: BaseFragment = if (intent.getBooleanExtra(Choice.PERSON, false)) PersonsFragment()
            else if (intent.getBooleanExtra(Choice.MEDIA, false)) GalleryFragment()
            else if (intent.getBooleanExtra(Choice.NOTE, false)) NotesFragment()
            else if (intent.getBooleanExtra(Choice.SOURCE, false)) SourcesFragment()
            else if (intent.getBooleanExtra(Choice.REPOSITORY, false)) RepositoriesFragment()
            else if (intent.getBooleanExtra(app.familygem.geni.home.HomeFragment.OPEN_TREE, false)) DiagramFragment() // GENI-HOOK
            else app.familygem.geni.home.HomeFragment() // GENI-HOOK regular opening
            showFragment(fragment)
        }

        showExpertItems()
        app.familygem.geni.home.TreeMenu.addDrawerItems(this, binding.mainLayout, binding.mainMenu.menu) // GENI-HOOK what the hidden trees list offered

        addMenuProvider(object : MenuProvider {
            override fun onCreateMenu(menu: Menu, inflater: MenuInflater) {
                binding.mainToolbar.apply {
                    visibility = if (frontFragment is DiagramFragment) View.GONE else View.VISIBLE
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
                    if (pages.size <= 1) {
                        if (!app.familygem.geni.home.TreeMenu.leaveTree(this@MainActivity)) finish() // Goes back to TreesActivity GENI-HOOK closes the app instead
                    } else goBack()
                }
            }
        })
    }

    /** Hides some menu items for non-expert users. */
    private fun showExpertItems() {
        val menu = binding.mainMenu.menu
        val expert = Global.settings.expert
        if (expert != shownExpert) { // The page's toolbar offers expert actions too (Tree settings exports)
            if (shownExpert != null) refreshToolbar()
            shownExpert = expert
        }
        menu.findItem(R.id.menu_sources).isVisible = expert
        menu.findItem(R.id.menu_repositories).isVisible = expert
        menu.findItem(R.id.menu_submitters).isVisible = expert
    }

    override fun onResume() {
        super.onResume()
        showExpertItems() // GENI-HOOK expert mode may have been switched in the Settings screen
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(STATE_PAGES, ArrayList(pages.map { it.tag }))
    }

    override fun onNavigationItemSelected(item: MenuItem): Boolean {
        // If we click Diagram and diagram is already displayed, shows the root person, possibly asking about multiple parents
        if (item.itemId == R.id.menu_diagram && frontFragment is DiagramFragment) {
            Global.indi = Global.settings.currentTree.root
            val openDiagram = Runnable { U.whichParentsToShow(this, Global.gc.getPerson(Global.indi), 1) }
            if (TreeUtil.isGlobalGedcomOk(openDiagram)) openDiagram.run()
        } else {
            var fragmentClass = fragments[menuIds.indexOf(item.itemId)]
            if (item.itemId == R.id.menu_persons && intent.getBooleanExtra(Choice.PERSON, false)) fragmentClass = PersonsFragment::class.java // GENI-HOOK a picker stays on the upstream list
            showFragment(pageOf(fragmentClass) ?: fragmentClass.getDeclaredConstructor().newInstance() as BaseFragment)
        }
        binding.mainLayout.closeDrawer(GravityCompat.START)
        return true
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
        if (old != null && !replace && fragment.arguments == null) {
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
        val fragmentPosition = fragments.indexOf(frontFragment.javaClass).let { if (it < 0 && frontFragment is PersonsFragment) menuIds.indexOf(R.id.menu_persons) else it } // GENI-HOOK
        if (fragmentPosition >= 0) binding.mainMenu.setCheckedItem(menuIds[fragmentPosition]) // GENI-HOOK a page without a drawer entry (Account)
    }

    private fun refreshToolbar() {
        invalidateMenu()
    }

    /** Updates both toolbar and main menu. */
    fun refreshInterface() {
        if (!frontFragment.isSearching()) refreshToolbar()
        furnishMenu()
    }

    /** Updates title, random image, 'Save' button in menu header, and menu items count. */
    fun furnishMenu() {
        val menuHeader = binding.mainMenu.getHeaderView(0)
        val mainTitle = menuHeader.findViewById<TextView>(R.id.menuHeader_title)
        mainTitle.text = ""
        if (Global.gc != null) {
            val mediaList = MediaList(Global.gc)
            Global.gc.accept(mediaList)
            mediaList.getRandomPreviewMedia()?.let { media ->
                val imageView = menuHeader.findViewById<ImageView>(R.id.menuHeader_image)
                FileUtil.showImage(media, imageView, Image.DARK) { _, type ->
                    imageView.visibility = if (type == Type.NONE || type == Type.PLACEHOLDER || type == Type.DOCUMENT) ImageView.INVISIBLE
                    else {
                        imageView.setOnClickListener {
                            FindStack(Global.gc, media, true)
                            val intent = Intent(this, MediaActivity::class.java)
                            if (media.id == null) intent.putExtra(Extra.ALONE, true) // Simple Media always display cabinet
                            startActivity(intent)
                        }
                        ImageView.VISIBLE
                    }
                }
            }
            mainTitle.text = Global.settings.currentTree.title
            mainTitle.setOnClickListener {
                TreeUtil.renameTree(this, Global.settings.openTree) { refreshInterface() }
            }
            if (Global.settings.expert) {
                val treeNumView = menuHeader.findViewById<TextView>(R.id.menuHeader_number)
                treeNumView.text = "${Global.settings.openTree}"
                treeNumView.visibility = ImageView.VISIBLE
            }
            // Puts count of existing records in menu items
            for (i in 1..7) {
                var count = 0
                when (i) {
                    1 -> count = Global.gc.people.size
                    2 -> count = Global.gc.families.size
                    3 -> {
                        val mediaList1 = MediaList(Global.gc)
                        Global.gc.accept(mediaList1)
                        count = mediaList1.list.size
                    }
                    4 -> {
                        val noteList = NoteList()
                        Global.gc.accept(noteList)
                        count = noteList.noteList.size + Global.gc.notes.size
                    }
                    5 -> {
                        val noteSources = NoteSourcesList()
                        Global.gc.accept(noteSources)
                        count = Global.gc.sources.size + noteSources.list.size
                    }
                    6 -> count = Global.gc.repositories.size
                    7 -> count = Global.gc.submitters.size
                }
                val countView = binding.mainMenu.menu.getItem(i + 1).actionView!!.findViewById<TextView>(R.id.menu_item_text) // GENI-HOOK Home is item 0
                countView.text = if (count > 0) count.toString() else ""
            }
        }
        // Save button
        val saveButton = menuHeader.findViewById<Button>(R.id.menuHeader_save)
        saveButton.setOnClickListener { button ->
            button.isEnabled = false
            binding.mainLayout.closeDrawer(GravityCompat.START)
            GlobalScope.launch(Dispatchers.IO) {
                TreeUtil.saveJson(Global.gc, Global.settings.openTree)
                Global.shouldSave = false
                withContext(Dispatchers.Main) {
                    button.visibility = View.GONE
                    Toast.makeText(this@MainActivity, R.string.saved, Toast.LENGTH_SHORT).show()
                }
            }
        }
        saveButton.setOnLongClickListener { button ->
            val popup = PopupMenu(this, button)
            popup.menu.add(0, 0, 0, R.string.revert)
            popup.show()
            popup.setOnMenuItemClickListener { item: MenuItem ->
                if (item.itemId == 0) {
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
                true
            }
            true
        }
        saveButton.visibility = if (Global.shouldSave) {
            saveButton.isEnabled = true
            View.VISIBLE
        } else View.GONE
    }

    private companion object {
        const val STATE_PAGES = "geni_pages"
    }
}
