package app.familygem.geni.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Paint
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
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.familygem.geni.Geni
import app.familygem.geni.MainTarget
import app.familygem.geni.R
import app.familygem.geni.report.ReportOffer
import app.familygem.geni.auth.AuthResult
import app.familygem.geni.auth.EncryptedTokenStore
import app.familygem.geni.auth.OAuth
import app.familygem.geni.auth.TokenStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/** Logs in to Geni with the OAuth mobile flow and shows the logged-in user. Also receives the OAuth redirect. */
class GeniLoginActivity : AppCompatActivity(), WallpaperPainted {

    companion object {
        /** Boolean extra: the launch follows a crash, so no setup starts by itself. */
        const val EXTRA_RECOVERY = "geniRecovery"

        /** Boolean extra: the stored login ended (expired or refused by Geni), so the signed-out screen says why. */
        const val EXTRA_SESSION_ENDED = "geniSessionEnded"

        /** The launcher icon's background (app/src/geni/res/drawable/icon_background.xml). */
        private const val ICON_BACKGROUND = 0xFF04411F.toInt()
    }

    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private lateinit var loginButton: Button
    private lateinit var retryButton: Button
    private lateinit var pendingStatus: TextView
    private lateinit var failedButton: Button
    private lateinit var conflictsButton: Button
    private lateinit var reportButton: Button
    private lateinit var brand: LinearLayout
    private lateinit var stateArea: LinearLayout
    private lateinit var signedOutScroll: View
    private lateinit var root: LinearLayout
    private lateinit var account: GeniAccountPage
    private var signedInShown = false
    private var night = false
    private var lastInsets: androidx.core.graphics.Insets = androidx.core.graphics.Insets.NONE
    private val logoutButton get() = account.logout
    private lateinit var tokens: TokenStore
    private lateinit var model: GeniLoginViewModel
    private lateinit var c: Colors

    /** The Conflict screen: the queue status is read again when it returns, resolved or not. */
    private val conflictScreen = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { showQueue() }

    /** The colors of the Sign in design, light and dark (the same sets as Home and the sync backlog). */
    private class Colors(
        val background: Int, val text: Int, val variant: Int, val primary: Int, val onPrimary: Int, val container: Int
    )

    private fun colorsOf(p: TreekinPalette, dark: Boolean) = Colors(p.background, p.onBackground, p.onSurfaceVariant, p.primary, p.onPrimary, p.container)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBars.apply(this) // Same bars as App settings, in the first frame
        // The app's own palette (Geni Light or Geni Dark) decides, which is not always the system's night mode
        night = TypedValue().let { value ->
            if (theme.resolveAttribute(R.attr.geni_background, value, true) && value.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT)
                ColorUtils.calculateLuminance(value.data) < 0.5
            else resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }
        c = colorsOf(TreekinPalette.current(this, night), night) // The brand palette, or the wallpaper's when the user chose so
        setContentView(R.layout.geni_activity_login)
        app.familygem.geni.TreekinTypeface.applyTo(findViewById(android.R.id.content))
        root = findViewById(R.id.geni_login_root)
        signedOutScroll = findViewById(R.id.geni_login_scroll)
        stateArea = findViewById(R.id.geni_state_area)
        account = GeniAccountPage(this, lifecycleScope, night, bottomBar = true, recovery = false, accountEvents)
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
        retryButton = findViewById(R.id.geni_retry_button)
        pendingStatus = findViewById(R.id.geni_pending_status)
        failedButton = findViewById(R.id.geni_failed_button)
        failedButton.setOnClickListener { SyncRecovery.showFailed(this, lifecycleScope, ::showQueue) }
        conflictsButton = findViewById(R.id.geni_conflicts_button)
        conflictsButton.setOnClickListener { SyncRecovery.chooseConflict(this, lifecycleScope, conflictScreen::launch, ::showQueue) }
        reportButton = findViewById(R.id.geni_report_button)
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
            val verifier = OAuth.newVerifier()
            tokens.pendingState = state
            tokens.pendingVerifier = verifier
            // In the app's own page: Geni's authorize page in a browser has an Authorize button that does nothing (see AuthorizePage)
            startActivity(Intent(this, GeniWebLoginActivity::class.java)
                .putExtra(GeniWebLoginActivity.EXTRA_URL, OAuth.authorizeUrl(Geni.config, state, OAuth.challengeOf(verifier))))
        }
        retryButton.setOnClickListener { model.createTree() }
        // On recreation Android gives back the original launch intent, redirect included: it must not be handled again
        if (savedInstanceState == null) handleIntent(intent) else showSavedState()
    }

    /** The signed-in Account page's requests; its settings and actions live in [GeniAccountPage]. */
    private val accountEvents = object : GeniAccountPage.Events {
        override fun navigate(target: MainTarget) {
            if (Geni.host?.showMain(this@GeniLoginActivity, target) != true)
                Toast.makeText(this@GeniLoginActivity, R.string.geni_account_no_tree, Toast.LENGTH_SHORT).show()
        }

        override fun loggedOut() {
            intent.removeExtra(EXTRA_SESSION_ENDED) // The user's own logout: a later redraw must not say the session ended
            model.reset()
            showLoggedOut(null)
        }

        override fun repainted() {
            // The sign-in views take the new palette too, and the status views move into the new page
            c = colorsOf(TreekinPalette.current(this@GeniLoginActivity, night), night)
            applyColors(night)
            setAccountMode(signedInShown)
        }
    }

    /** The system bars and cutout: around the signed-out screen, and around the scroll area of the Account screen (its bar takes the bottom). */
    private fun applyInsets() {
        val i = lastInsets
        root.setPadding(i.left, i.top, i.right, if (signedInShown) 0 else i.bottom)
        account.applyBottomInset(i.bottom)
    }

    /** Started after a crash: the account shows, and an unfinished setup waits for Try again instead of retrying the import that may have crashed. */
    private val recovery get() = intent.getBooleanExtra(EXTRA_RECOVERY, false)

    private fun showSavedState() {
        if (tokens.get() == null) {
            // A login being checked, or refused, is not stored: the retained state is shown instead of the logged-out view
            if (!model.holdsState()) {
                model.reset()
                showLoggedOut(if (intent.getBooleanExtra(EXTRA_SESSION_ENDED, false)) getString(R.string.geni_session_ended) else null)
            }
        } else if (model.state.value == LoginState.Idle) model.openAccount(setup = !recovery) // Not after rotation: the retained state is shown instead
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
        // A rejected redirect leaves the pending state, the saved session and the shown screen alone
        // A login started with a verifier takes only a code; one started by an older version (no verifier) only a token
        val result = OAuth.parseRedirect(redirect, System.currentTimeMillis(), tokens.pendingState, Geni.config.redirectUri,
            expectCode = tokens.pendingVerifier != null)
        if (result == AuthResult.Invalid) {
            if (tokens.get() == null && !model.holdsState()) showLoggedOut(getString(R.string.geni_login_failed))
            else showSavedState()
            return
        }
        // The pending state and verifier are used only once, so a redirect replayed later (e.g. after process death) is rejected
        val verifier = tokens.pendingVerifier
        tokens.pendingState = null
        tokens.pendingVerifier = null
        when (result) {
            // The model finds the account with this login first and stores it only if the account may use the tree
            is AuthResult.Success -> model.completeLogin(result)
            // The code is exchanged for the login first, with the verifier only this app knows
            is AuthResult.Code -> if (verifier != null) model.completeLogin { Geni.tokenEndpoint().exchange(result.code, verifier) }
                else showLoggedOut(getString(R.string.geni_login_failed))
            is AuthResult.Denied -> {
                model.reset()
                showLoggedOut(getString(R.string.geni_login_refused, result.code))
            }
            AuthResult.Invalid -> Unit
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
                retryButton.visibility = View.GONE
                showStatus(null)
            }
            is LoginState.Account -> {
                showAccount(state.name, busy = false)
                if (recovery && state.canCreate) {
                    retryButton.visibility = View.VISIBLE
                    retryButton.isEnabled = true
                }
            }
            is LoginState.Creating -> showAccount(state.name, busy = true)
            is LoginState.ReadyToOpen -> showAccount(state.name, busy = true)
            is LoginState.Opening -> showAccount(state.name, busy = true)
            LoginState.Opened -> finish()
            is LoginState.Failed -> when (state.kind) {
                LoginState.Kind.AUTH_REQUIRED -> showLoggedOut(getString(if (state.sessionEnded) R.string.geni_session_ended else R.string.geni_login_failed))
                LoginState.Kind.OFFLINE -> showFailure(state, getString(if (tokens.get() != null) R.string.geni_offline else R.string.geni_offline_login))
                LoginState.Kind.OPEN_FAILED -> showFailure(state, getString(R.string.geni_open_failed))
                LoginState.Kind.ACCOUNT_MISMATCH -> showFailure(state, getString(R.string.geni_account_mismatch))
                LoginState.Kind.OTHER -> showFailure(state, state.message ?: getString(R.string.geni_login_failed))
            }
        }
    }

    /** The account; [busy] while its tree is imported (or its import finished) and opened: no button, the progress says it. */
    private fun showAccount(name: String, busy: Boolean) {
        setAccountMode(true)
        progress.visibility = if (busy) View.VISIBLE else View.GONE
        loginButton.visibility = View.GONE
        showStatus(null)
        showName(name)
        logoutButton.visibility = View.VISIBLE
        retryButton.visibility = View.GONE
    }

    /** A recoverable failure: a stored login is kept and, if the account's tree is not set up yet, Try again runs the setup again. */
    private fun showFailure(state: LoginState.Failed, text: String) {
        progress.visibility = View.GONE
        // A login that was not stored (offline check, other account) leaves the way to sign in again
        val loggedIn = tokens.get() != null
        setAccountMode(loggedIn)
        if (loggedIn) showName(state.name)
        loginButton.visibility = if (loggedIn) View.GONE else View.VISIBLE
        logoutButton.visibility = if (loggedIn) View.VISIBLE else View.GONE
        retryButton.visibility = if (state.canCreate) View.VISIBLE else View.GONE
        retryButton.isEnabled = true
        showStatus(text)
        // Failures that are not the network's or the user's own can be reported
        if (state.kind == LoginState.Kind.OPEN_FAILED || state.kind == LoginState.Kind.OTHER) {
            reportButton.setOnClickListener { ReportOffer.show(this, "Sign-in failed (${state.kind}): ${state.message.orEmpty()}") }
            reportButton.visibility = View.VISIBLE
        }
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
                Timber.tag("GeniSync").w(e, "Opening tree ${tree.treeId} failed")
                false
            }
            if (ok) {
                Timber.tag("GeniTree").i("Tree %d %s", tree.treeId, if (tree.created) "created and opened" else "opened")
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

    override fun onResume() {
        super.onResume()
        if (!Geni.isConfigured) return
        account.resume()
        queueWatch = lifecycleScope.launch {
            while (true) {
                showQueue()
                delay(3_000)
            }
        }
    }

    private fun showName(name: String?) = account.showName(name)

    override fun onDestroy() {
        account.destroy()
        super.onDestroy()
    }

    override fun onPause() {
        queueWatch?.cancel()
        queueWatch = null
        account.pause()
        super.onPause()
    }

    /** Number of changes waiting for upload, and the button to the failed ones. */
    private fun showQueue() {
        lifecycleScope.launch {
            val counts = SyncRecovery.counts(applicationContext)
            pendingStatus.text = getString(R.string.geni_pending_changes, counts.pending)
            pendingStatus.visibility = if (counts.pending > 0 && !signedInShown) View.VISIBLE else View.GONE // Signed in, the Sync row says it
            failedButton.text = getString(R.string.geni_failed_changes, counts.failed)
            failedButton.visibility = if (counts.failed > 0) View.VISIBLE else View.GONE
            conflictsButton.text = getString(R.string.geni_conflicts, counts.conflicts)
            conflictsButton.visibility = if (counts.conflicts > 0) View.VISIBLE else View.GONE
        }
    }

    private fun showLoggedOut(message: String?) {
        setAccountMode(false)
        retryButton.visibility = View.GONE
        progress.visibility = View.GONE
        showStatus(message)
        loginButton.visibility = View.VISIBLE
        logoutButton.visibility = View.GONE
    }

    private fun showStatus(text: String?) {
        status.text = text
        status.visibility = if (text.isNullOrEmpty()) View.GONE else View.VISIBLE
        reportButton.visibility = View.GONE // Shown again by a failure that can be reported
    }

    /** Signed out: the artboard (brand, benefits, Log in). Signed in: the Account screen with its bottom bar. */
    private fun setAccountMode(account: Boolean) {
        signedInShown = account
        signedOutScroll.visibility = if (account) View.GONE else View.VISIBLE
        this.account.root.visibility = if (account) View.VISIBLE else View.GONE
        root.setBackgroundColor(if (account) this.account.background else c.background) // The window behind the bars follows the screen shown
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
        // The app icon as it is on the launcher: its own green in every palette, the tree in its own colors
        findViewById<FrameLayout>(R.id.geni_login_tile).background = shape(ICON_BACKGROUND, 40)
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
        retryButton.filled()
        listOf(failedButton, conflictsButton, reportButton).forEach { it.tonal() }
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
