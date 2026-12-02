package app.familygem.geni.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.familygem.geni.AppearanceMode
import app.familygem.geni.Geni
import app.familygem.geni.MainTarget
import app.familygem.geni.TreeExport
import app.familygem.geni.GeniSettings
import app.familygem.geni.R
import app.familygem.geni.auth.AuthResult
import app.familygem.geni.auth.EncryptedTokenStore
import app.familygem.geni.auth.OAuth
import app.familygem.geni.auth.TokenStore
import app.familygem.geni.sync.JobKind
import app.familygem.geni.sync.JobState
import app.familygem.geni.sync.SyncQueue
import app.familygem.geni.sync.UploadJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Logs in to Geni with the OAuth mobile flow and shows the logged-in user. Also receives the OAuth redirect. */
class GeniLoginActivity : AppCompatActivity(), WallpaperPainted {

    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private lateinit var loginButton: Button
    private lateinit var createTreeButton: Button
    private lateinit var pendingStatus: TextView
    private lateinit var failedButton: Button
    private lateinit var conflictsButton: Button
    private lateinit var brand: LinearLayout
    private lateinit var stateArea: LinearLayout
    private lateinit var signedOutScroll: View
    private lateinit var root: LinearLayout
    private lateinit var account: GeniAccountView
    private var signedInShown = false
    private var accountName: String? = null
    private var profileCount = 0
    private var lastInsets: androidx.core.graphics.Insets = androidx.core.graphics.Insets.NONE
    private var reminderDialog: android.app.Dialog? = null
    private val logoutButton get() = account.logout
    private lateinit var tokens: TokenStore
    private lateinit var model: GeniLoginViewModel
    private lateinit var c: Colors

    /** The Conflict screen: the queue status is read again when it returns, resolved or not. */
    private val conflictScreen = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { showQueue() }

    /** The colors of the Sign in design, light and dark (the same sets as Home and the sync backlog). */
    private class Colors(
        val background: Int, val text: Int, val variant: Int, val primary: Int, val onPrimary: Int, val container: Int,
        val tile: Int, val tileGlyph: Int
    )

    private fun colorsOf(p: TreekinPalette, dark: Boolean) = Colors(p.background, p.onBackground, p.onSurfaceVariant, p.primary, p.onPrimary, p.container,
        if (dark) p.primaryContainer else p.primary, if (dark) p.onPrimaryContainer else p.primaryContainer)

    /** The Account screen's colors, which also paint the window behind it while signed in. */
    private lateinit var accountColors: AccountColors

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app's own palette (Geni Light or Geni Dark) decides, which is not always the system's night mode
        val night = TypedValue().let { value ->
            if (theme.resolveAttribute(R.attr.geni_background, value, true) && value.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT)
                ColorUtils.calculateLuminance(value.data) < 0.5
            else resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }
        val palette = TreekinPalette.current(this, night) // The brand palette, or the wallpaper's when the user chose so
        c = colorsOf(palette, night)
        accountColors = AccountColors.of(palette)
        setContentView(R.layout.geni_activity_login)
        app.familygem.geni.TreekinTypeface.applyTo(findViewById(android.R.id.content))
        root = findViewById(R.id.geni_login_root)
        signedOutScroll = findViewById(R.id.geni_login_scroll)
        stateArea = findViewById(R.id.geni_state_area)
        account = GeniAccountView(this, accountColors, accountCallbacks)
        account.root.visibility = View.GONE
        root.addView(account.root, 0, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            lastInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            applyInsets()
            insets
        }
        brand = findViewById(R.id.geni_login_brand)
        status = findViewById(R.id.geni_login_status)
        progress = findViewById(R.id.geni_login_progress)
        loginButton = findViewById(R.id.geni_login_button)
        createTreeButton = findViewById(R.id.geni_create_tree_button)
        pendingStatus = findViewById(R.id.geni_pending_status)
        failedButton = findViewById(R.id.geni_failed_button)
        failedButton.setOnClickListener { showFailed() }
        conflictsButton = findViewById(R.id.geni_conflicts_button)
        conflictsButton.setOnClickListener { chooseConflict() }
        findViewById<View>(R.id.geni_privacy_policy_link).setOnClickListener { GeniPrivacyPolicy.open(this) }
        findViewById<View>(R.id.geni_terms_link).setOnClickListener { GeniTerms.open(this) }
        applyColors(night)
        if (!Geni.isConfigured) {
            // Legal links stay usable; the login action is shown but cannot be used
            showStatus(getString(R.string.geni_not_configured))
            loginButton.visibility = View.VISIBLE
            loginButton.isEnabled = false
            loginButton.alpha = 0.38f
            return
        }
        tokens = EncryptedTokenStore(applicationContext)
        setAccountMode(tokens.get() != null) // No flash of the sign-in view in a signed-in visit
        model = ViewModelProvider(this, GeniLoginViewModelFactory(applicationContext))[GeniLoginViewModel::class.java]
        // The operation lives in the ViewModel: a recreated screen shows its state and opens the tree it made
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { model.state.collect(::render) } }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                model.state.filterIsInstance<LoginState.ReadyToOpen>().collect { if (model.claim(it.treeId)) openAndClose(it) }
            }
        }
        loginButton.setOnClickListener {
            val state = OAuth.newState()
            tokens.pendingState = state
            startActivity(Intent(Intent.ACTION_VIEW, OAuth.authorizeUrl(Geni.config, state).toUri()))
        }
        createTreeButton.setOnClickListener { model.createTree() }
        // On recreation Android gives back the original launch intent, redirect included: it must not be handled again
        if (savedInstanceState == null) handleIntent(intent) else showSavedState()
    }

    /** The Account screen's actions; the settings of the app itself go through the tree host. */
    private val accountCallbacks = object : AccountCallbacks {
        override fun onSync() = startActivity(Intent(this@GeniLoginActivity, GeniSyncBacklogActivity::class.java))

        override fun onPhotos(on: Boolean) {
            GeniSettings.setUploadPhotos(applicationContext, on)
            // Planned again either way: photos added meanwhile are queued, and waiting ones are dropped when it goes off
            if (Geni.isConfigured && Geni.host != null) lifecycleScope.launch {
                val queue = Geni.queue(applicationContext)
                Geni.store(applicationContext).trees().forEach { queue.replan(it.treeId) }
                if (on) Geni.resumeUploads?.invoke()
            }
        }

        override fun onAppearance(mode: AppearanceMode) {
            Geni.host?.chooseAppearance(this@GeniLoginActivity, mode)
        }

        override fun onWallpaperColors(on: Boolean) {
            GeniSettings.setWallpaperColors(applicationContext, on) // The Compose screens follow it at once
            recreate() // This View screen repaints by being rebuilt; its scroll position is kept
        }

        override fun onRemindersOn(on: Boolean) {
            Geni.host?.setBirthdayReminders(this@GeniLoginActivity, on)
            bindSettings()
        }

        override fun onReminders() {
            val host = Geni.host ?: return
            val needsPermission = host.reminder(this@GeniLoginActivity)?.needsPermission == true
            reminderDialog = host.chooseReminderTime(this@GeniLoginActivity) {
                bindSettings()
                if (needsPermission) AlertDialog.Builder(this@GeniLoginActivity)
                    .setTitle(R.string.geni_account_reminders_permission_title)
                    .setMessage(R.string.geni_account_reminders_permission_message)
                    .setPositiveButton(R.string.geni_account_reminders_permission_open) { _, _ -> host.allowReminders(this@GeniLoginActivity) }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }

        override fun onExport() {
            val host = Geni.host ?: return
            val exports = host.availableExports()
            if (exports.isEmpty()) return Toast.makeText(this@GeniLoginActivity, R.string.geni_account_export_none, Toast.LENGTH_SHORT).show()
            val labels = exports.map {
                getString(when (it) {
                    TreeExport.GEDCOM -> R.string.geni_account_export_gedcom
                    TreeExport.BACKUP -> R.string.geni_account_export_backup
                    TreeExport.PDF -> R.string.geni_account_export_pdf
                })
            }
            AlertDialog.Builder(this@GeniLoginActivity)
                .setTitle(R.string.geni_account_export)
                .setItems(labels.toTypedArray()) { _, which -> host.export(this@GeniLoginActivity, exports[which]) }
                .show()
        }

        override fun onDailyRefresh(on: Boolean) = GeniSettings.setDailyRefresh(applicationContext, on)

        override fun onNetwork() {
            val choices = arrayOf(getString(R.string.geni_account_network_wifi), getString(R.string.geni_account_network_any))
            AlertDialog.Builder(this@GeniLoginActivity)
                .setTitle(R.string.geni_account_network)
                .setSingleChoiceItems(choices, if (GeniSettings.syncOnMobile(applicationContext)) 1 else 0) { dialog, which ->
                    GeniSettings.setSyncOnMobile(applicationContext, which == 1)
                    dialog.dismiss()
                    bindSettings()
                }.show()
        }

        override fun onLanguage() {
            Geni.host?.chooseLanguage(this@GeniLoginActivity)
        }

        override fun onPrivacy() = GeniPrivacyPolicy.open(this@GeniLoginActivity)
        override fun onTerms() = GeniTerms.open(this@GeniLoginActivity)
        override fun onAbout() {
            Geni.host?.openAbout(this@GeniLoginActivity)
        }

        override fun onLogout() {
            AlertDialog.Builder(this@GeniLoginActivity)
                .setMessage(R.string.geni_logout_confirm)
                .setPositiveButton(R.string.geni_logout) { _, _ ->
                    tokens.clear()
                    model.reset()
                    showLoggedOut(null)
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }

        override fun onNavigate(target: MainTarget) {
            if (Geni.host?.showMain(this@GeniLoginActivity, target) != true)
                Toast.makeText(this@GeniLoginActivity, R.string.geni_account_no_tree, Toast.LENGTH_SHORT).show()
        }
    }

    /** The system bars and cutout: around the signed-out screen, and around the scroll area of the Account screen (its bar takes the bottom). */
    private fun applyInsets() {
        val i = lastInsets
        root.setPadding(i.left, i.top, i.right, if (signedInShown) 0 else i.bottom)
        account.applyBottomInset(i.bottom)
    }

    private fun showSavedState() {
        if (tokens.get() == null) {
            // A login being checked, or refused, is not stored: the retained state is shown instead of the logged-out view
            if (!model.holdsState()) {
                model.reset()
                showLoggedOut(null)
            }
        } else if (model.state.value == LoginState.Idle) model.openAccount() // Not after rotation: the retained state is shown instead
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (Geni.isConfigured) handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {
        val redirect = intent.data?.takeIf { intent.action == Intent.ACTION_VIEW }?.toString()
        if (redirect == null) {
            showSavedState()
            return
        }
        // The pending state is used only once, so a redirect replayed later (e.g. after process death) is rejected
        val expectedState = tokens.pendingState
        tokens.pendingState = null
        when (val result = OAuth.parseRedirect(redirect, System.currentTimeMillis(), expectedState)) {
            // The model finds the account with this login first and stores it only if the account may use the tree
            is AuthResult.Success -> model.completeLogin(result)
            is AuthResult.Denied -> {
                model.reset()
                showLoggedOut(result.message)
            }
            AuthResult.Invalid -> {
                model.reset()
                showLoggedOut(getString(R.string.geni_login_failed))
            }
        }
    }

    /** Draws the state kept by the ViewModel. */
    private fun render(state: LoginState) {
        when (state) {
            LoginState.Idle -> Unit
            LoginState.LoadingProfile -> {
                setAccountMode(tokens.get() != null)
                showName(null)
                progress.visibility = View.VISIBLE
                loginButton.visibility = View.GONE
                logoutButton.visibility = View.GONE
                createTreeButton.visibility = View.GONE
                showStatus(null)
            }
            is LoginState.Account -> showAccount(state.name, busy = false, canCreate = state.canCreate)
            is LoginState.Creating -> showAccount(state.name, busy = true, canCreate = true)
            is LoginState.ReadyToOpen -> showAccount(state.name, busy = true, canCreate = false)
            is LoginState.Opening -> showAccount(state.name, busy = true, canCreate = false)
            LoginState.Opened -> finish()
            is LoginState.Failed -> when (state.kind) {
                LoginState.Kind.AUTH_REQUIRED -> showLoggedOut(null)
                LoginState.Kind.OFFLINE -> showFailure(state, getString(if (tokens.get() != null) R.string.geni_offline else R.string.geni_offline_login))
                LoginState.Kind.OPEN_FAILED -> showFailure(state, getString(R.string.geni_open_failed))
                LoginState.Kind.ACCOUNT_MISMATCH -> showFailure(state, getString(R.string.geni_account_mismatch))
                LoginState.Kind.OTHER -> showFailure(state, state.message ?: getString(R.string.geni_login_failed))
            }
        }
    }

    private fun showAccount(name: String, busy: Boolean, canCreate: Boolean) {
        setAccountMode(true)
        progress.visibility = if (busy) View.VISIBLE else View.GONE
        loginButton.visibility = View.GONE
        showStatus(null)
        showName(name)
        logoutButton.visibility = View.VISIBLE
        createTreeButton.visibility = if (canCreate) View.VISIBLE else View.GONE
        createTreeButton.isEnabled = !busy
    }

    /** A recoverable failure: a stored login is kept and, if the account has no tree yet, the button tries again. */
    private fun showFailure(state: LoginState.Failed, text: String) {
        progress.visibility = View.GONE
        // A login that was not stored (offline check, other account) leaves the way to sign in again
        val loggedIn = tokens.get() != null
        setAccountMode(loggedIn)
        if (loggedIn) showName(state.name)
        loginButton.visibility = if (loggedIn) View.GONE else View.VISIBLE
        logoutButton.visibility = if (loggedIn) View.VISIBLE else View.GONE
        createTreeButton.visibility = if (state.canCreate) View.VISIBLE else View.GONE
        createTreeButton.isEnabled = true
        showStatus(text)
    }

    /**
     * Shows the diagram of the tree. Once started it is finished even if this screen is recreated meanwhile,
     * so the replacement screen cannot open a second diagram. It then leaves, so Back goes to the trees list.
     */
    private suspend fun openAndClose(tree: LoginState.ReadyToOpen) {
        // All of it is not cancellable: a result lost to a rotation or pause would let the next screen open a second diagram
        val opened = withContext(NonCancellable) {
            val ok = try {
                Geni.host?.openTree(this@GeniLoginActivity, tree.treeId) == true
            } catch (e: Exception) {
                android.util.Log.w("GeniSync", "Opening tree ${tree.treeId} failed", e)
                false
            }
            if (ok) {
                val settled = model.opened(tree.treeId) // False after a logout or a newer login: this screen stays
                if (settled && tree.created) Toast.makeText(applicationContext, R.string.geni_tree_created, Toast.LENGTH_LONG).show()
                settled
            } else {
                model.openFailed(tree.treeId)
                false
            }
        }
        if (opened) finish()
    }

    /** Uploads go on in background: while the screen is visible the counts are read again every few seconds. */
    private var queueWatch: Job? = null

    private var backlogWatch: Job? = null

    override fun onResume() {
        super.onResume()
        if (!Geni.isConfigured) return
        bindSettings()
        backlogWatch = lifecycleScope.launch {
            AccountBacklog.summary(applicationContext).collect { account.bindSync(it) }
        }
        lifecycleScope.launch {
            val store = Geni.store(applicationContext)
            profileCount = try { store.trees().sumOf { store.links(it.treeId).size } } catch (e: Exception) { 0 }
            if (signedInShown) account.bindProfile(accountName, profileCount)
        }
        queueWatch = lifecycleScope.launch {
            while (true) {
                showQueue()
                delay(3_000)
            }
        }
    }

    /** What the settings card reads from the app, read again when the screen returns from the system or the settings. */
    private fun bindSettings() {
        val host = Geni.host
        account.bindDailyRefresh(GeniSettings.dailyRefresh(applicationContext), GeniSettings.syncOnMobile(applicationContext))
        account.bindLanguage(host?.languageName(this))
        account.bindPhotos(GeniSettings.uploadPhotos(applicationContext))
        account.bindAppearance(GeniSettings.appearance(applicationContext))
        account.bindWallpaperColors(GeniSettings.wallpaperColors(applicationContext))
        account.bindReminder(host?.reminder(this), GeniSettings.birthdayReminders(applicationContext))
        account.bindExport(host?.availableExports()?.size ?: 0)
    }

    private fun showName(name: String?) {
        accountName = name
        account.bindProfile(name, profileCount)
    }

    override fun onDestroy() {
        reminderDialog?.dismiss()
        super.onDestroy()
    }

    override fun onPause() {
        queueWatch?.cancel()
        queueWatch = null
        backlogWatch?.cancel()
        backlogWatch = null
        super.onPause()
    }

    /** Number of changes waiting for upload, and the button to the failed ones. */
    private fun showQueue() {
        lifecycleScope.launch {
            val jobs = Geni.store(applicationContext).allJobs()
            val pending = jobs.count { it.state == JobState.PENDING || it.state == JobState.SENDING }
            val failed = jobs.count { it.state == JobState.FAILED }
            pendingStatus.text = getString(R.string.geni_pending_changes, pending)
            pendingStatus.visibility = if (pending > 0 && !signedInShown) View.VISIBLE else View.GONE // Signed in, the Sync row says it
            failedButton.text = getString(R.string.geni_failed_changes, failed)
            failedButton.visibility = if (failed > 0) View.VISIBLE else View.GONE
            val conflicts = jobs.count { it.state == JobState.CONFLICT }
            conflictsButton.text = getString(R.string.geni_conflicts, conflicts)
            conflictsButton.visibility = if (conflicts > 0) View.VISIBLE else View.GONE
        }
    }

    /** Lists the failed changes with Geni's reason; they can be retried or dismissed together. */
    private fun showFailed() {
        lifecycleScope.launch {
            val failed = Geni.store(applicationContext).allJobs().filter { it.state == JobState.FAILED }
            if (failed.isEmpty()) return@launch showQueue()
            val text = failed.joinToString("\n\n") { "${it.label}\n${it.error.orEmpty()}" }
            AlertDialog.Builder(this@GeniLoginActivity)
                .setTitle(R.string.geni_failed_title)
                .setMessage(text)
                .setPositiveButton(R.string.geni_retry_all) { _, _ ->
                    val ids = failed.map { it.id }.toSet() // Only the jobs shown here, also after confirmation
                    if (failed.any { it.kind == JobKind.ADD_CHILD || it.kind == JobKind.ADD_PARTNER || it.kind == JobKind.ADD_PHOTO || it.kind == JobKind.ADD_DOCUMENT || it.kind == JobKind.ADD_VIDEO }) confirmRetryAdds(ids) else retryAll(ids)
                }
                .setNegativeButton(R.string.geni_dismiss_all) { _, _ -> queueAction { dismissFailed(failed.map { it.id }.toSet()) } }
                .setNeutralButton(R.string.geni_close, null)
                .show()
        }
    }

    /** Lets the user pick one of the jobs stopped by a conflict, then opens the Conflict screen for it. */
    private fun chooseConflict() {
        lifecycleScope.launch {
            val conflicts = Geni.store(applicationContext).allJobs().filter { it.state == JobState.CONFLICT }
            when (conflicts.size) {
                0 -> showQueue()
                1 -> showConflict(conflicts[0])
                else -> AlertDialog.Builder(this@GeniLoginActivity)
                    .setItems(conflicts.map { it.label }.toTypedArray()) { _, which -> showConflict(conflicts[which]) }
                    .show()
            }
        }
    }

    private fun showConflict(job: UploadJob) {
        conflictScreen.launch(GeniConflictActivity.intent(this, job.treeId, job.id, job.label))
    }

    private fun confirmRetryAdds(ids: Set<Long>) {
        AlertDialog.Builder(this)
            .setMessage(R.string.geni_retry_adds_warning)
            .setPositiveButton(R.string.geni_retry_anyway) { _, _ -> retryAll(ids) }
            .setNegativeButton(R.string.geni_close, null)
            .show()
    }

    private fun retryAll(ids: Set<Long>) = queueAction {
        retryFailed(ids)
        Geni.resumeUploads?.invoke()
    }

    private fun queueAction(action: suspend SyncQueue.() -> Unit) {
        lifecycleScope.launch {
            Geni.queue(applicationContext).action()
            showQueue()
        }
    }

    private fun showLoggedOut(message: String?) {
        setAccountMode(false)
        createTreeButton.visibility = View.GONE
        progress.visibility = View.GONE
        showStatus(message)
        loginButton.visibility = View.VISIBLE
        logoutButton.visibility = View.GONE
    }

    private fun showStatus(text: String?) {
        status.text = text
        status.visibility = if (text.isNullOrEmpty()) View.GONE else View.VISIBLE
    }

    /** Signed out: the artboard (brand, benefits, Log in). Signed in: the Account screen with its bottom bar. */
    private fun setAccountMode(account: Boolean) {
        signedInShown = account
        signedOutScroll.visibility = if (account) View.GONE else View.VISIBLE
        this.account.root.visibility = if (account) View.VISIBLE else View.GONE
        root.setBackgroundColor(if (account) accountColors.background else c.background) // The window behind the bars follows the screen shown
        // One set of status views serves both screens: it sits under the account card signed in, in the brand block signed out
        val slot = if (account) this.account.stateSlot else brand
        if (stateArea.parent !== slot) {
            (stateArea.parent as? ViewGroup)?.removeView(stateArea)
            // In the brand block it follows the benefits, before the sign-in extras of that block
            if (account) slot.addView(stateArea) else slot.addView(stateArea, brand.indexOfChild(findViewById(R.id.geni_login_benefits)) + 1)
        }
        if (account) pendingStatus.visibility = View.GONE
        applyInsets()
    }

    private fun px(dp: Int) = (dp * resources.displayMetrics.density).toInt()

    private fun shape(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius * resources.displayMetrics.density
    }

    private fun ripple(color: Int, base: android.graphics.drawable.Drawable?, radius: Int) =
        RippleDrawable(ColorStateList.valueOf((c.text and 0xFFFFFF) or 0x1F000000), base, shape(Color.BLACK, radius))

    private fun TextView.weight(weight: Int) {
        typeface = app.familygem.geni.TreekinTypeface.typeface(context, weight)
    }

    private fun Button.filled() {
        background = ripple(c.onPrimary, shape(c.primary, 28), 28)
        setTextColor(c.onPrimary)
        weight(700)
    }

    private fun Button.tonal() {
        background = ripple(c.text, shape(c.container, 24), 24)
        setTextColor(c.text)
        weight(500)
    }

    /** Design colors, weights and shapes on the layout. */
    private fun applyColors(night: Boolean) {
        root.setBackgroundColor(c.background)
        findViewById<ImageView>(R.id.geni_login_geni_logo).apply {
            setImageResource(if (night) R.drawable.geni_logo_dark else R.drawable.geni_logo_light)
            setOnClickListener {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, "https://www.geni.com".toUri()))
                } catch (e: android.content.ActivityNotFoundException) {
                    Toast.makeText(this@GeniLoginActivity, R.string.geni_privacy_policy_no_browser, Toast.LENGTH_LONG).show()
                }
            }
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
        findViewById<FrameLayout>(R.id.geni_login_tile).background = shape(c.tile, 40)
        findViewById<ImageView>(R.id.geni_login_logo).imageTintList = ColorStateList.valueOf(c.tileGlyph)
        findViewById<TextView>(R.id.geni_login_title).apply {
            setTextColor(c.text)
            weight(800)
            if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
        }
        findViewById<TextView>(R.id.geni_login_subtitle).setTextColor(c.variant)
        val benefits = findViewById<LinearLayout>(R.id.geni_login_benefits)
        for (i in 0 until benefits.childCount) {
            val row = benefits.getChildAt(i) as LinearLayout
            (row.getChildAt(0) as ImageView).imageTintList = ColorStateList.valueOf(c.primary)
            (row.getChildAt(1) as TextView).setTextColor(c.text)
        }
        status.setTextColor(c.text)
        pendingStatus.setTextColor(c.text)
        progress.indeterminateTintList = ColorStateList.valueOf(c.primary)
        loginButton.filled()
        createTreeButton.filled()
        listOf(failedButton, conflictsButton).forEach { it.tonal() }
        findViewById<TextView>(R.id.geni_login_disclaimer).setTextColor(c.variant)
        listOf(R.id.geni_privacy_policy_link, R.id.geni_terms_link).forEach {
            findViewById<TextView>(it).apply {
                setTextColor(c.primary)
                paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG // Links are underlined in the artboard
                background = ripple(c.text, null, 8)
            }
        }
    }
}
