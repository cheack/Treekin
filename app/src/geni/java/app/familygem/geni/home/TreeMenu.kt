package app.familygem.geni.home

import android.content.Intent
import android.view.Menu
import app.familygem.Global
import app.familygem.InfoActivity
import app.familygem.R
import app.familygem.constant.Choice
import app.familygem.constant.Extra
import app.familygem.main.BaseFragment
import app.familygem.main.MainActivity
import app.familygem.main.TreeSettingsFragment
import app.familygem.util.TreeUtil
import app.familygem.util.Util
import app.familygem.geni.R as GR

/**
 * Treekin has no trees list: Back from a tree closes the app, and what the list offered lives in the tree itself.
 * The drawer ([MainDrawer]) gets the sync backlog and the app settings; the Tree settings toolbar gets the tree's own
 * actions (info, delete).  With no tree to show the Geni login opens instead.
 */
object TreeMenu {

    /** Back from the last screen of a tree closes the app; a picker returns to its caller. True if handled. */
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
                // No tree again: the Geni login is the root of a new task, as on a fresh install
                activity.startActivity(Intent(activity, app.familygem.geni.ui.GeniLoginActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            }
            true
        }
    }
}
