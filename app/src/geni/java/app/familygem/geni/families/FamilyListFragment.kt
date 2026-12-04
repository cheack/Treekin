package app.familygem.geni.families

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.View
import androidx.appcompat.app.ActionBar
import androidx.appcompat.app.AlertDialog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.ViewCompat
import androidx.lifecycle.lifecycleScope
import app.familygem.Global
import app.familygem.Memory
import app.familygem.R
import app.familygem.U
import app.familygem.detail.FamilyActivity
import app.familygem.geni.home.MainShell
import app.familygem.geni.people.PeopleSearch
import app.familygem.geni.ui.ScreenHost
import app.familygem.main.BaseFragment
import app.familygem.main.MainActivity
import app.familygem.util.TreeUtil
import app.familygem.util.Util
import app.familygem.util.delete
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.folg.gedcom.model.Family

/**
 * Treekin's Families screen: the families of the open tree with search and sort, all local. A tap opens the family in `FamilyActivity`;
 * a long press offers Edit ID (expert mode) and Delete. Families are not created here. It takes the place of upstream's `FamiliesFragment` on the same drawer entry.
 */
class FamilyListFragment : BaseFragment(R.layout.geni_families_fragment), FamilyListActions {

    private var entries by mutableStateOf<List<FamilyEntry>?>(null)
    private var idsNumeric by mutableStateOf(true)
    private var building: Job? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val composeView = view.findViewById<ComposeView>(R.id.geni_families_content)
        val main = requireActivity() as MainActivity
        ScreenHost.setContent(composeView) {
            FamilyListScreen(entries, idsNumeric, Global.settings.expert, this, MainShell.drawerAction(main, this))
        }
        // No toolbar above: the page pads the status bar itself. The side margins live in the list
        interfacer = ScreenHost.insets(composeView, top = { MainShell.ownsTop(main, this) }) {}
        ViewCompat.requestApplyInsets(view)
    }

    override fun onDestroyView() {
        // Nothing may keep the destroyed views: the insets callback captures the list
        interfacer = null
        building?.cancel()
        super.onDestroyView()
    }

    /** The screen has its own header. */
    override fun updateToolbar(bar: ActionBar, menu: Menu, inflater: MenuInflater) {
        bar.title = ""
    }

    /** Rebuilt at every return: edits and deletions show up at once. */
    override fun onResume() {
        mayShow = true
        super.onResume()
    }

    /** Prepares every family's names and search text off the main thread; an older preparation is dropped. */
    override fun showContent() {
        val gedcom = Global.gc ?: return
        val families = gedcom.families.toList()
        val expert = Global.settings.expert
        val unnamed = getString(R.string.no_name)
        building?.cancel()
        building = viewLifecycleOwner.lifecycleScope.launch {
            val built = withContext(Dispatchers.Default) {
                families.map {
                    ensureActive()
                    FamilyEntries.build(it, expert, unnamed)
                }
            }
            idsNumeric = PeopleSearch.idsAreNumeric(families.map { it.id })
            entries = built
        }
    }

    // FamilyListActions

    override fun open(family: Family) {
        Memory.setLeader(family)
        startActivity(Intent(context, FamilyActivity::class.java))
    }

    override fun editId(family: Family) {
        U.editId(context, family) { showContent() }
    }

    override fun delete(family: Family) {
        val deleteFamily = {
            family.delete()
            showContent()
            (requireActivity() as MainActivity).refreshInterface()
        }
        if (family.husbandRefs.size + family.wifeRefs.size + family.childRefs.size > 0) {
            AlertDialog.Builder(requireContext()).setMessage(R.string.really_delete_family)
                .setPositiveButton(android.R.string.ok) { _, _ -> deleteFamily() }
                .setNeutralButton(android.R.string.cancel, null).show()
        } else {
            Util.confirmDelete(requireContext()) { deleteFamily() }
        }
    }

    override fun saveSort(families: List<Family>) {
        // The list is out of date (sync added or removed a family while it was open): saving it would bring back or drop families, so it is rebuilt first
        val live = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Family, Boolean>()).apply { addAll(Global.gc.families) }
        if (families.size != live.size || !live.containsAll(families)) {
            showContent()
            return
        }
        Global.gc.families = families
        // The next sort starts from this order, so equal values keep it
        entries = entries?.let { list ->
            val byFamily = list.associateBy { it.family }
            families.mapNotNull { byFamily[it] }.takeIf { it.size == list.size } ?: list
        }
        TreeUtil.save(false) // Immediately saves families sorting
        if (!Global.settings.autoSave) (requireActivity() as MainActivity).furnishMenu() // Displays the Save button
    }
}
