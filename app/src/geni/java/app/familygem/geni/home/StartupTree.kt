package app.familygem.geni.home

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import app.familygem.Global
import app.familygem.Notifier
import app.familygem.geni.GeniGlue
import app.familygem.util.TreeUtil
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The ordinary app launch opens a saved tree on Home. Replaces upstream's "Load last opened tree" switch:
 * after a crash the next launch shows the Geni sign-in/Account screen once instead, as upstream's crash handler turned that switch off.
 * The Trees list is never shown: every launch ends on Home or on [app.familygem.geni.ui.GeniLoginActivity], the root of the task.
 */
object StartupTree {

    private const val PREFS = "treekin_startup"
    private const val SKIP_NEXT = "skipNextLoad"

    /** The startup load in progress (main thread only); it outlives a launcher recreated meanwhile. */
    private var pending: Deferred<Target>? = null

    /** Where a launch goes. */
    private enum class Target { HOME, LOGIN, RECOVERY, UNREADABLE }

    /** Alarms of preserved standalone trees are cancelled once per process, after the registration is read. */
    private var alarmsChecked = false

    /** The tree to open among the saved Geni trees [savedIds]: the last opened one if it is among them, else the sole one; 0 for none. */
    fun pick(lastOpened: Int, savedIds: List<Int>): Int = when {
        lastOpened > 0 && lastOpened in savedIds -> lastOpened
        savedIds.size == 1 -> savedIds[0]
        else -> 0
    }

    /** Called by the crash handler: the process dies right after, so the flag is written synchronously. */
    @JvmStatic
    fun skipNextLoad(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(SKIP_NEXT, true).commit()
    }

    /** True once after a crash: this launch stays on the Geni screen. Cleared synchronously, so a quick second crash cannot keep it. */
    private fun consumeSkip(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(SKIP_NEXT, false)) return false
        prefs.edit().remove(SKIP_NEXT).commit()
        return true
    }

    /**
     * Called by [app.familygem.LauncherActivity]: opens the saved tree straight on Home (Back from Home closes the app, see [TreeMenu.leaveTree]).
     * Without a tree to open (none saved, setup unfinished, skipped after a crash) the Geni screen starts: it signs in, resumes the setup,
     * or shows the account (after a crash without starting any setup by itself). An unreadable tree does the same with the open-failed message; its files and registration stay.
     * The launcher is noHistory, so Back from that screen leaves the app.
     * A launcher recreated while the tree is loading waits for the same load.
     */
    fun launch(activity: AppCompatActivity) {
        val load = pending ?: start(activity.applicationContext).also { pending = it }
        activity.lifecycleScope.launch {
            val result = load.await()
            val target = when (result) {
                Target.HOME -> HomeFragment.intent(activity)
                else -> Intent(activity, app.familygem.geni.ui.GeniLoginActivity::class.java)
                    .putExtra(app.familygem.geni.ui.GeniLoginActivity.EXTRA_RECOVERY, result == Target.RECOVERY)
            }
            GeniGlue.install() // The Geni host must be set before Login or Home starts
            if (result == Target.UNREADABLE) Toast.makeText(activity.applicationContext, app.familygem.geni.R.string.geni_open_failed, Toast.LENGTH_LONG).show()
            // A fade, not the sliding of a screen opened from another: the app appears as it opens
            val fade = ActivityOptions.makeCustomAnimation(activity, android.R.anim.fade_in, android.R.anim.fade_out)
            activity.startActivity(target, fade.toBundle())
        }
    }

    @OptIn(DelicateCoroutinesApi::class)
    private fun start(context: Context): Deferred<Target> = GlobalScope.async(Dispatchers.Main) {
        launch(Dispatchers.IO) { app.familygem.geni.auth.EncryptedTokenStore.warm(context) } // Alongside: Home and the tabs check the login
        try {
            if (withContext(Dispatchers.IO) { consumeSkip(context) }) return@async Target.RECOVERY // The previous run crashed
            // The registration is read before a tree is picked: a tree that is not a Geni tree is never opened
            val geniIds = withContext(Dispatchers.IO) { GeniGlue.eligibleTrees().map { it.id } }
            if (!alarmsChecked && withContext(Dispatchers.IO) { GeniGlue.registrationRead() }) {
                alarmsChecked = true
                // Birthday alarms planned before the upgrade for other trees: cancelled, those of the Geni tree stay
                withContext(Dispatchers.IO) { Notifier(context, null, 0, Notifier.What.REBOOT) }
            }
            val treeId = pick(Global.settings.openTree, geniIds)
            when {
                treeId == 0 -> Target.LOGIN
                // A tree whose first download did not finish: the sign-in screen resumes the setup
                !withContext(Dispatchers.IO) { GeniGlue.isSetupComplete(treeId) } -> Target.LOGIN
                Global.gc != null && treeId == Global.settings.openTree -> Target.HOME
                withContext(Dispatchers.IO) { TreeUtil.openGedcom(treeId, true) } -> Target.HOME
                else -> Target.UNREADABLE
            }
        } finally {
            pending = null
        }
    }
}
