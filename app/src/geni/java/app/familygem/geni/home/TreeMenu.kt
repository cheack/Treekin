package app.familygem.geni.home

import android.content.Intent
import android.view.Menu
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import app.familygem.Global
import app.familygem.InfoActivity
import app.familygem.R
import app.familygem.SettingsActivity
import app.familygem.TreesActivity
import app.familygem.constant.Choice
import app.familygem.constant.Extra
import app.familygem.main.BaseFragment
import app.familygem.main.MainActivity
import app.familygem.main.TreeSettingsFragment
import app.familygem.util.TreeUtil
import app.familygem.util.Util
import app.familygem.geni.ui.GeniSyncBacklogActivity
import app.familygem.geni.R as GR

/**
 * Treekin hides the trees list: Back from a tree closes the app, and what the list offered lives in the tree itself.
 * The drawer gets the Geni account, the sync backlog and the app settings; the Tree settings toolbar gets the tree's own
 * actions (info, delete). The list still opens when there is no tree to show.
 */
object TreeMenu {

    private const val DRAWER_GROUP = 0x7e1

    /** Adds the Geni account, sync backlog and app settings below the drawer's tree items. */
    fun addDrawerItems(activity: MainActivity, drawer: DrawerLayout, menu: Menu) {
        fun add(order: Int, title: Int, icon: Int, open: () -> Unit) =
            menu.add(DRAWER_GROUP, Menu.NONE, 1000 + order, title).setIcon(icon).setOnMenuItemClickListener {
                drawer.closeDrawer(GravityCompat.START)
                open()
                true
            }
        add(0, GR.string.geni_menu_account, GR.drawable.geni_menu_account) { MainTabs.show(activity, MainTab.ACCOUNT) }
        add(1, GR.string.geni_menu_sync_backlog, GR.drawable.geni_menu_sync) {
            activity.startActivity(Intent(activity, GeniSyncBacklogActivity::class.java))
        }
        add(2, R.string.settings, R.drawable.gear) { activity.startActivity(Intent(activity, SettingsActivity::class.java)) }
    }

    /** Back from the last screen of a tree closes the app, trees list included; a picker returns to its caller. True if handled. */
    fun leaveTree(activity: MainActivity): Boolean {
        val intent = activity.intent
        if (listOf(Choice.PERSON, Choice.MEDIA, Choice.NOTE, Choice.SOURCE, Choice.REPOSITORY).any { intent.getBooleanExtra(it, false) })
            return false
        activity.finishAffinity()
        return true
    }

    /** Adds the tree's own actions to the Tree settings toolbar menu. */
    fun addToolbarItems(activity: MainActivity, fragment: BaseFragment, menu: Menu) {
        if (fragment !is TreeSettingsFragment) return
        val treeId = Global.settings.openTree
        menu.add(R.string.info).setOnMenuItemClickListener {
            activity.startActivity(Intent(activity, InfoActivity::class.java).putExtra(Extra.TREE_ID, treeId))
            true
        }
        menu.add(GR.string.geni_delete_tree).setOnMenuItemClickListener {
            Util.confirmDelete(activity) {
                TreeUtil.deleteTree(treeId)
                // The trees list is empty again: it shows the Geni login, as on a fresh install
                activity.startActivity(Intent(activity, TreesActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            }
            true
        }
    }
}
