package app.familygem.geni.people

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import android.view.Menu
import android.view.MenuInflater
import android.view.View
import androidx.appcompat.app.ActionBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import app.familygem.Global
import app.familygem.Memory
import app.familygem.PersonEditorActivity
import app.familygem.R
import app.familygem.U
import app.familygem.constant.Extra
import app.familygem.geni.Geni
import app.familygem.geni.GeniGlue
import app.familygem.geni.home.HomeFragment
import app.familygem.geni.home.MainTab
import app.familygem.geni.sync.JobKind
import app.familygem.geni.sync.QueueStatus
import app.familygem.geni.ui.GeniLoginActivity
import app.familygem.main.BaseFragment
import app.familygem.main.DiagramFragment
import app.familygem.main.MainActivity
import app.familygem.profile.ProfileActivity
import app.familygem.util.TreeUtil
import app.familygem.util.Util
import app.familygem.util.countRelatives
import app.familygem.util.delete
import app.familygem.util.getFamilyLabels
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.folg.gedcom.model.Person
import org.joda.time.LocalDate

/**
 * Treekin's People screen: the people of the open tree with search, filters and sort, all local so it works offline.
 * A tap opens the person's profile. Picking a relative for another screen (`Choice.PERSON`) is still the job of the
 * upstream `PersonsFragment`.
 */
class PeopleFragment : BaseFragment(R.layout.geni_people_fragment), PeopleActions {

    companion object {
        private const val FOCUS_SEARCH = "focusSearch"

        /** People with the search field focused and the keyboard open: Home's search button. */
        @JvmStatic
        fun withSearchFocus() = PeopleFragment().apply { arguments = bundleOf(FOCUS_SEARCH to true) }
    }

    private var entries by mutableStateOf<List<PersonEntry>?>(null)
    private var idsNumeric by mutableStateOf(true)
    private var syncStates by mutableStateOf<Map<String, PersonSync>>(emptyMap())
    private var keyboardOpen by mutableStateOf(false)
    private var focusSearch by mutableStateOf(false)
    private var building: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only the first showing focuses the search: not a rotation, not a return
        focusSearch = savedInstanceState == null && arguments?.getBoolean(FOCUS_SEARCH) == true
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val composeView = view.findViewById<ComposeView>(R.id.geni_people_content)
        composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        composeView.setBackgroundColor((if (night) PeopleColors.dark else PeopleColors.light).background.toArgb()) // Behind the inset padding too
        composeView.setContent {
            PeopleTheme {
                PeopleScreen(entries, syncStates, idsNumeric, Global.settings.expert, focusSearch, { focusSearch = false }, keyboardOpen, this)
            }
        }
        // Side margins live in the list, so the bottom bar spans the full width; the keyboard hides the bar
        interfacer = { insets ->
            // The keyboard of a dialog can hide without a last insets pass that drops its height: it counts only while it is shown
            val root = ViewCompat.getRootWindowInsets(view)
            keyboardOpen = root?.isVisible(WindowInsetsCompat.Type.ime()) == true
            val bottom = if (keyboardOpen || root == null) insets.bottom
            else root.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()).bottom
            composeView.updatePadding(insets.left, 0, insets.right, bottom)
        }
        ViewCompat.requestApplyInsets(view)
        observeSync()
    }

    /** Waiting, failed and conflicting people of this tree, from the stored upload jobs. */
    private fun observeSync() = viewLifecycleOwner.lifecycleScope.launch {
        try {
            val context = requireContext().applicationContext
            val store = Geni.store(context)
            val queue = Geni.queueOrNull(context)
            combine(store.observeJobs(), queue?.status ?: MutableStateFlow(QueueStatus()), Geni.uploadWaits.waits) { jobs, status, waits ->
                Triple(jobs, status, waits)
            }.collect { (jobs, status, waits) ->
                // A failed emission clears the marks but does not end the collection
                try {
                    val treeId = Global.settings.openTree
                    // A profile update names the person by Geni ID: only then the links are read
                    val links = if (jobs.any { it.treeId == treeId && it.kind == JobKind.UPDATE_PROFILE })
                        withContext(Dispatchers.IO) { store.links(treeId) }.associate { it.geniId to it.gedcomId } else emptyMap()
                    syncStates = PeopleSync.states(treeId, jobs, status, waits, { queue?.waitReason(it) }, links::get)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("GeniPeople", "Sync state not read", e)
                    syncStates = emptyMap() // No sync marks rather than wrong ones
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("GeniPeople", "Sync state not read", e)
            syncStates = emptyMap()
        }
    }

    override fun onDestroyView() {
        // Nothing may keep the destroyed views: the insets callback captures the list.
        interfacer = null
        building?.cancel()
        super.onDestroyView()
    }

    /** The screen has its own header, so the toolbar keeps only the drawer button. */
    override fun updateToolbar(bar: ActionBar, menu: Menu, inflater: MenuInflater) {
        bar.title = ""
    }

    /** Rebuilt at every return: edits, deletions and newly loaded relatives show up at once. */
    override fun onResume() {
        mayShow = true
        super.onResume()
    }

    /** Prepares everyone's search text and sort values off the main thread; an older preparation is dropped. */
    override fun showContent() {
        val gedcom = Global.gc ?: return
        val people = gedcom.people.toList()
        val relatives = people.map { it.countRelatives() } // Walks Global.gc: main thread only
        val expert = Global.settings.expert
        val settings = Global.settings.currentTree.settings
        val now = if (settings.customDate) LocalDate(settings.fixedDate) else LocalDate.now()
        val lifeSpan = settings.lifeSpan
        building?.cancel()
        building = viewLifecycleOwner.lifecycleScope.launch {
            val built = withContext(Dispatchers.Default) {
                people.mapIndexed { index, person ->
                    ensureActive()
                    PeopleEntries.build(person, expert, now, lifeSpan, relatives[index])
                }
            }
            idsNumeric = PeopleSearch.idsAreNumeric(people.map { it.id })
            entries = built
        }
    }

    // PeopleActions

    override fun open(person: Person) {
        Memory.setLeader(person)
        startActivity(Intent(context, ProfileActivity::class.java))
    }

    override fun add() {
        startActivity(Intent(context, PersonEditorActivity::class.java))
    }

    override fun showDiagram(person: Person) = U.whichParentsToShow(context, person, 1)
    override fun showParents(person: Person) = U.whichParentsToShow(context, person, 2)
    override fun showSpouses(person: Person) = U.whichSpousesToShow(context, person)

    override fun edit(person: Person) {
        startActivity(Intent(context, PersonEditorActivity::class.java).putExtra(Extra.PERSON_ID, person.id))
    }

    override fun editId(person: Person) = U.editId(context, person) { showContent() }

    override fun delete(person: Person) {
        val main = requireActivity() as MainActivity
        if (GeniGlue.handleDelete(requireContext(), person) { if (isAdded) main.refreshInterface() }) return
        Util.confirmDelete(requireContext()) {
            val families = person.delete()
            showContent()
            main.refreshInterface()
            U.deleteEmptyFamilies(context, null, false, *families)
        }
    }

    override fun familyLabels(person: Person) = person.getFamilyLabels(requireContext(), null)

    override fun saveSort(people: List<Person>) {
        if (people.size != Global.gc.people.size) return // The list is out of date: it is rebuilt first
        Global.gc.people = people
        TreeUtil.save(false) // Immediately saves persons sorting
        if (!Global.settings.autoSave) (requireActivity() as MainActivity).furnishMenu() // Displays the Save button
    }

    override fun select(tab: MainTab) {
        val main = requireActivity() as MainActivity
        when (tab) {
            MainTab.PEOPLE -> {}
            MainTab.TREE -> main.showFragment(DiagramFragment())
            MainTab.ACCOUNT -> startActivity(Intent(requireContext(), GeniLoginActivity::class.java))
            MainTab.HOME -> {
                // As the drawer does: an existing Home in the back stack comes to the front
                val existing = main.manager.findFragmentByTag(HomeFragment::class.java.simpleName) as BaseFragment?
                if (existing != null) {
                    main.manager.beginTransaction().remove(existing).commit()
                    main.showFragment(existing)
                } else main.showFragment(HomeFragment())
            }
        }
    }
}
