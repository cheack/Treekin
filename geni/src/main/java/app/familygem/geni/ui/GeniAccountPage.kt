package app.familygem.geni.ui

import android.app.Dialog
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import app.familygem.geni.AppearanceMode
import app.familygem.geni.Geni
import app.familygem.geni.GeniSettings
import app.familygem.geni.MainTarget
import app.familygem.geni.R
import app.familygem.geni.TreeExport
import app.familygem.geni.auth.EncryptedTokenStore
import app.familygem.geni.backlog.BacklogSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The signed-in Account page (the Account artboard): its settings, the sync summary and the profile count, kept up to date while the
 * host is resumed. Hosted by the sign-in screen (`GeniLoginActivity`) and by the Account tab of the main screen.
 * The page lives in [root]; when the wallpaper colors option changes it repaints in place, keeping its scroll position and the focused row.
 * @param dark The app's palette is dark (Geni Dark, or System at night)
 * @param bottomBar False leaves the bottom bar to the host
 * @param recovery True adds a status line and the Failed changes and Conflicts buttons under the account card
 */
class GeniAccountPage(
    private val activity: AppCompatActivity,
    private val scope: CoroutineScope,
    private val dark: Boolean,
    private val bottomBar: Boolean,
    private val recovery: Boolean,
    private val events: Events
) {
    /** What the page asks of its host. */
    interface Events {
        /** A tab of the bottom bar (only with the page's own bar). */
        fun navigate(target: MainTarget) {}

        /** The user logged out; the stored login is already gone. */
        fun loggedOut()

        /** Opens the Conflict screen ([intent]); the host's result launcher calls [refreshQueue] when it returns. */
        fun openConflict(intent: Intent) {}

        /** The page was rebuilt in new colors: a host that put views into [stateSlot] moves them into the new one. */
        fun repainted() {}

        /** True puts a menu button before the title, which calls [openMenu] (a host without a toolbar of its own). */
        val menu: Boolean get() = false

        /** The menu button was tapped. */
        fun openMenu() {}
    }

    /** What the host adds to its layout. */
    val root = FrameLayout(activity)

    private lateinit var view: GeniAccountView
    private var name: String? = null
    private var profiles = 0
    private var summary: BacklogSummary? = null
    private var bottomInset = 0
    private var watches = emptyList<Job>()
    private var reminderDialog: Dialog? = null
    private var status: TextView? = null
    private var failed: TextView? = null
    private var conflicts: TextView? = null
    private var action: TextView? = null
    private var actionText: String? = null
    private var actionClick: () -> Unit = {}

    /** The background of the page, which a host also paints behind its bars. */
    var background: Int = 0
        private set

    /** Where a host puts its own views under the account card (the sign-in screen's status and buttons). */
    val stateSlot: LinearLayout get() = view.stateSlot

    /** The Log out button, which a host hides while it checks a login. */
    val logout: View get() = view.logout

    private fun colors() = AccountColors.of(TreekinPalette.current(activity, dark))

    private fun build(): GeniAccountView {
        val colors = colors()
        background = colors.background
        return GeniAccountView(activity, colors, callbacks, if (events.menu) events::openMenu else null).also { if (!bottomBar) it.hideBar() }
    }

    private fun attach() {
        root.addView(view.root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        if (recovery) {
            status = view.statusText().apply { visibility = View.GONE }
            failed = view.actionButton { SyncRecovery.showFailed(activity, scope, ::refreshQueue) }.apply { visibility = View.GONE }
            conflicts = view.actionButton { SyncRecovery.chooseConflict(activity, scope, events::openConflict, ::refreshQueue) }.apply { visibility = View.GONE }
            action = view.actionButton { actionClick() }.apply { text = actionText; visibility = if (actionText == null) View.GONE else View.VISIBLE }
            for (v in listOf(status, failed, conflicts, action)) view.stateSlot.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = (8 * activity.resources.displayMetrics.density).toInt() })
        }
    }

    /** The account's name (null while it loads). */
    fun showName(name: String?) {
        this.name = name
        view.bindProfile(name, profiles)
    }

    /** A status line under the account card (offline, a failed check), or none. Only with [recovery]. */
    fun showStatus(text: String?) {
        status?.apply {
            this.text = text
            visibility = if (text.isNullOrEmpty()) View.GONE else View.VISIBLE
        }
    }

    /** One extra action under the account card ([text] null hides it), such as Create Geni tree. Only with [recovery]. */
    fun showAction(text: String?, onClick: () -> Unit) {
        actionText = text
        actionClick = onClick
        action?.apply {
            this.text = text
            visibility = if (text == null) View.GONE else View.VISIBLE
        }
    }

    /** The bottom system bar: the page's own bar pads for it. */
    fun applyBottomInset(bottom: Int) {
        bottomInset = bottom
        view.applyBottomInset(bottom)
    }

    /**
     * Starts the watches of the sync summary, the profile count and (with [recovery]) the queue; the host calls it when the page becomes
     * visible. Calling it again while they run only refreshes the settings.
     */
    fun resume() {
        bindSettings()
        if (watches.isNotEmpty()) return
        watches = listOf(
            scope.launch { AccountBacklog.summary(activity.applicationContext).collect { summary = it; view.bindSync(it) } },
            scope.launch {
                val store = Geni.store(activity.applicationContext)
                profiles = try { store.trees().sumOf { store.links(it.treeId).size } } catch (e: Exception) { 0 }
                view.bindProfile(name, profiles)
            },
            scope.launch {
                if (!recovery) return@launch
                while (true) {
                    refreshQueue()
                    delay(3_000) // Uploads go on in background: while the page is visible the counts are read again every few seconds
                }
            }
        )
    }

    /** Stops the watches; the host calls it when it pauses. */
    fun pause() {
        watches.forEach { it.cancel() }
        watches = emptyList()
    }

    /** Closes a dialog the page opened; the host calls it when it is destroyed. */
    fun destroy() {
        reminderDialog?.dismiss()
    }

    /** Reads the Failed changes and Conflicts counts again. */
    fun refreshQueue() {
        if (!recovery) return
        scope.launch {
            val counts = SyncRecovery.counts(activity)
            failed?.apply {
                text = activity.getString(R.string.geni_failed_changes, counts.failed)
                visibility = if (counts.failed > 0) View.VISIBLE else View.GONE
            }
            conflicts?.apply {
                text = activity.getString(R.string.geni_conflicts, counts.conflicts)
                visibility = if (counts.conflicts > 0) View.VISIBLE else View.GONE
            }
        }
    }

    /** What the settings card reads from the app, read again when the page returns from the system or the settings. */
    fun bindSettings() {
        val host = Geni.host
        val context = activity.applicationContext
        view.bindDailyRefresh(GeniSettings.dailyRefresh(context), GeniSettings.syncOnMobile(context))
        view.bindLanguage(host?.languageName(activity))
        view.bindPhotos(GeniSettings.uploadPhotos(context))
        view.bindAppearance(GeniSettings.appearance(context))
        view.bindWallpaperColors(GeniSettings.wallpaperColors(context))
        view.bindReminder(host?.reminder(activity), GeniSettings.birthdayReminders(context))
        view.bindExport(host?.availableExports()?.size ?: 0)
    }

    /**
     * Rebuilds the page in the current palette (the wallpaper colors option changed) without rebuilding the host: the scroll position,
     * the focused wallpaper row, the shown values and the host's views under the account card carry over.
     */
    private fun repaint() {
        val old = view
        val scrollY = old.scroll.scrollY
        val focused = old.wallpaperRow?.hasFocus() == true
        val logoutShown = old.logout.visibility
        val statusText = status?.text?.toString()
        root.removeAllViews()
        view = build()
        attach()
        view.logout.visibility = logoutShown
        view.bindProfile(name, profiles)
        view.bindSync(summary)
        view.applyBottomInset(bottomInset)
        bindSettings()
        showStatus(statusText)
        refreshQueue()
        events.repainted()
        view.scroll.post { view.scroll.scrollTo(0, scrollY) }
        if (focused) view.wallpaperRow?.post { view.wallpaperRow?.requestFocus() }
    }

    private val callbacks = object : AccountCallbacks {
        override fun onSync() = activity.startActivity(Intent(activity, GeniSyncBacklogActivity::class.java))

        override fun onPhotos(on: Boolean) {
            GeniSettings.setUploadPhotos(activity.applicationContext, on)
            // Planned again either way: photos added meanwhile are queued, and waiting ones are dropped when it goes off
            if (Geni.isConfigured && Geni.host != null) scope.launch {
                val queue = Geni.queue(activity.applicationContext)
                Geni.store(activity.applicationContext).trees().forEach { queue.replan(it.treeId) }
                if (on) Geni.resumeUploads?.invoke()
            }
        }

        override fun onAppearance(mode: AppearanceMode) {
            Geni.host?.chooseAppearance(activity, mode)
        }

        override fun onWallpaperColors(on: Boolean) {
            GeniSettings.setWallpaperColors(activity.applicationContext, on) // The Compose screens follow it at once
            repaint()
        }

        override fun onRemindersOn(on: Boolean) {
            Geni.host?.setBirthdayReminders(activity, on)
            bindSettings()
        }

        override fun onReminders() {
            val host = Geni.host ?: return
            val needsPermission = host.reminder(activity)?.needsPermission == true
            reminderDialog = host.chooseReminderTime(activity) {
                bindSettings()
                if (needsPermission) AlertDialog.Builder(activity)
                    .setTitle(R.string.geni_account_reminders_permission_title)
                    .setMessage(R.string.geni_account_reminders_permission_message)
                    .setPositiveButton(R.string.geni_account_reminders_permission_open) { _, _ -> host.allowReminders(activity) }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }

        override fun onExport() {
            val host = Geni.host ?: return
            val exports = host.availableExports()
            if (exports.isEmpty()) return Toast.makeText(activity, R.string.geni_account_export_none, Toast.LENGTH_SHORT).show()
            val labels = exports.map {
                activity.getString(when (it) {
                    TreeExport.GEDCOM -> R.string.geni_account_export_gedcom
                    TreeExport.BACKUP -> R.string.geni_account_export_backup
                    TreeExport.PDF -> R.string.geni_account_export_pdf
                })
            }
            AlertDialog.Builder(activity)
                .setTitle(R.string.geni_account_export)
                .setItems(labels.toTypedArray()) { _, which -> host.export(activity, exports[which]) }
                .show()
        }

        override fun onDailyRefresh(on: Boolean) = GeniSettings.setDailyRefresh(activity.applicationContext, on)

        override fun onNetwork() {
            val choices = arrayOf(activity.getString(R.string.geni_account_network_wifi), activity.getString(R.string.geni_account_network_any))
            AlertDialog.Builder(activity)
                .setTitle(R.string.geni_account_network)
                .setSingleChoiceItems(choices, if (GeniSettings.syncOnMobile(activity.applicationContext)) 1 else 0) { dialog, which ->
                    GeniSettings.setSyncOnMobile(activity.applicationContext, which == 1)
                    dialog.dismiss()
                    bindSettings()
                }.show()
        }

        override fun onLanguage() {
            Geni.host?.chooseLanguage(activity)
        }

        override fun onPrivacy() = GeniPrivacyPolicy.open(activity)
        override fun onTerms() = GeniTerms.open(activity)
        override fun onAbout() {
            Geni.host?.openAbout(activity)
        }

        override fun onAppSettings() {
            Geni.host?.openSettings(activity)
        }

        override fun onLogout() {
            AlertDialog.Builder(activity)
                .setMessage(R.string.geni_logout_confirm)
                .setPositiveButton(R.string.geni_logout) { _, _ ->
                    EncryptedTokenStore(activity.applicationContext).clear()
                    events.loggedOut()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }

        override fun onNavigate(target: MainTarget) = events.navigate(target)
    }

    init { // Last: the view needs the callbacks above
        view = build()
        attach()
    }
}
