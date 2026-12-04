package app.familygem.geni.home

import android.app.Activity
import android.content.Intent
import app.familygem.Global
import app.familygem.LauncherActivity
import app.familygem.Notifier
import app.familygem.geni.GeniGlue
import app.familygem.util.TreeUtil
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Treekin never shows the Trees list. [app.familygem.TreesActivity] stays only as the target of birthday notifications
 * posted before the update and of upstream exits: it forwards and finishes before inflating anything.
 */
object TreesRedirect {

    /** The intent that restarts the app on its normal launch route (Home, or the Geni login), clearing the old stack. */
    @JvmStatic
    fun restart(activity: Activity): Intent =
        Intent(activity, LauncherActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

    /** Forwards the launch intent of [activity]; always true. */
    @JvmStatic
    fun forward(activity: Activity): Boolean = forward(activity, activity.intent)

    /**
     * A tap on a birthday notification of an eligible tree opens the person in the Tree diagram on top of the current task
     * (an open editor stays below). The forwarding activity lives until the tree is loaded, then finishes.
     * A stale or invalid tap changes nothing when other screens are open, and takes the normal launch route when this is the whole task.
     */
    @OptIn(DelicateCoroutinesApi::class)
    @JvmStatic
    fun forward(activity: Activity, intent: Intent): Boolean {
        val treeId = intent.getIntExtra(Notifier.TREE_ID_KEY, 0)
        val personId = intent.getStringExtra(Notifier.PERSON_ID_KEY)
        GeniGlue.install()
        GlobalScope.launch(Dispatchers.Main) {
            val opened = treeId > 0 && withContext(Dispatchers.IO) {
                GeniGlue.isEligible(treeId) &&
                    ((Global.gc != null && Global.settings.openTree == treeId) || TreeUtil.openGedcom(treeId, true))
            }
            if (opened) {
                Global.indi = personId
                activity.startActivity(HomeFragment.treeIntent(activity))
                withContext(Dispatchers.IO) { Notifier(activity.applicationContext, Global.gc, treeId, Notifier.What.DEFAULT) } // Deletes the present notification
            } else if (activity.isTaskRoot) {
                activity.startActivity(Intent(activity, LauncherActivity::class.java))
            }
            activity.finish()
        }
        return true
    }
}
