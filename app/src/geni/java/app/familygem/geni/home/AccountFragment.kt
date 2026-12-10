package app.familygem.geni.home

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.View
import android.widget.FrameLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.ActionBar
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.familygem.R
import app.familygem.geni.GeniSettings
import app.familygem.geni.ui.GeniAccountPage
import app.familygem.geni.ui.GeniLoginActivity
import app.familygem.geni.ui.GeniLoginViewModel
import app.familygem.geni.ui.GeniLoginViewModelFactory
import app.familygem.geni.ui.LoginState
import app.familygem.geni.ui.theme.TreekinThemeMode
import app.familygem.main.BaseFragment
import app.familygem.main.MainActivity
import kotlinx.coroutines.launch
import app.familygem.geni.R as GR

/**
 * The Account tab as a page of the main screen, under the same bar or rail as Home, Tree and People, so switching tabs moves no bar.
 * The page is [GeniAccountPage]; signing in, setting up the Geni tree (missing, or its import interrupted) and a login Geni refuses go
 * to the Sign in screen, which imports the tree and opens it.
 */
class AccountFragment : BaseFragment(R.layout.geni_account_fragment) {

    private var page: GeniAccountPage? = null
    private lateinit var model: GeniLoginViewModel

    /** The Conflict screen: the counts are read again when it returns, resolved or not. */
    private val conflictScreen = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { page?.refreshQueue() }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val main = requireActivity() as MainActivity
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val dark = TreekinThemeMode.fromStored(GeniSettings.storedAppearance(main)).isDark(night)
        val root = view.findViewById<View>(R.id.geni_account_root)
        val page = GeniAccountPage(main as AppCompatActivity, viewLifecycleOwner.lifecycleScope, dark, bottomBar = false, recovery = true,
            object : GeniAccountPage.Events {
                override fun loggedOut() = leave(signIn = true) // Signed out, the Account tab is the Sign in screen

                override fun openConflict(intent: Intent) = conflictScreen.launch(intent)

                override fun repainted() = root.setBackgroundColor(this@AccountFragment.page?.background ?: 0)

                override val menu = MainShell.ownsTop(main, this@AccountFragment)

                override fun openMenu() = MainShell.openDrawer(main)
            })
        this.page = page
        view.findViewById<FrameLayout>(R.id.geni_account_page).addView(page.root)
        root.setBackgroundColor(page.background)
        // No toolbar above: the page pads the cutout and the sides; the status bar and the bar or rail float over it, blurred,
        // so the settings scroll under them and rest clear of them
        interfacer = { insets ->
            val top = if (MainShell.ownsTop(main, this)) insets.top else 0
            root.updatePadding(left = insets.left, top = 0, right = insets.right, bottom = 0)
            page.applyScrollInsets(top, insets.bottom)
        }

        model = ViewModelProvider(this, GeniLoginViewModelFactory(main.applicationContext))[GeniLoginViewModel::class.java]
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { model.state.collect(::render) }
        }
    }

    /** Back skips this page once the login is gone. */
    override fun canReturn() = MainTabs.signedIn(requireActivity() as MainActivity)

    /** True while this page is the one on screen: only the front page of the main screen is resumed. */
    private fun active(): Boolean = isResumed && (activity as? MainActivity)?.frontFragment === this

    /**
     * The page comes on screen (opened, or back on top): without a login it leaves; otherwise the watches run and an account that is not
     * shown yet (first visit, offline, a failed check) is loaded again. Called more than once in a row, it does nothing new.
     */
    private fun activate() {
        val main = activity as? MainActivity ?: return
        if (!MainTabs.signedIn(main)) return leave(signIn = false) // Logged out on the Sign in screen meanwhile
        page?.resume()
        val state = model.state.value
        if (state is LoginState.Failed && state.kind == LoginState.Kind.AUTH_REQUIRED) return leave(signIn = true, state.sessionEnded) // The answer came while this page was covered
        if (state is LoginState.Account && state.canCreate) return leave(signIn = true) // The tree still needs its setup (the answer came while covered)
        if (state == LoginState.Idle || (state is LoginState.Failed && state.kind != LoginState.Kind.AUTH_REQUIRED)) model.openAccount()
    }

    /**
     * Takes this page out of the main screen, Home in its place, so Back cannot come back to it; [signIn] opens the Sign in screen.
     * Also drops the model's state, so nothing it held is acted on again.
     */
    private fun leave(signIn: Boolean, sessionEnded: Boolean = false) {
        val main = activity as? MainActivity ?: return
        if (isRemoving || !isAdded) return
        model.reset()
        page?.pause()
        if (signIn) startActivity(Intent(main, GeniLoginActivity::class.java).putExtra(GeniLoginActivity.EXTRA_SESSION_ENDED, sessionEnded))
        MainTabs.show(main, MainTab.HOME)
        main.dropPage(this)
    }

    /** The account as the Sign in screen's model loads it; what only that screen can do sends the user there. */
    private fun render(state: LoginState) {
        val page = page ?: return
        when (state) {
            LoginState.Idle, LoginState.LoadingProfile -> page.showName(null)
            is LoginState.Account -> {
                page.showName(state.name)
                page.showStatus(null)
                page.showAction(null) {}
                // The tree is missing or its import unfinished: the Sign in screen sets it up and opens it.
                // Only from the page on screen: a late answer must not pull the user away from another tab ([activate] does it on return)
                if (state.canCreate && active()) leave(signIn = true)
            }
            is LoginState.Failed -> when (state.kind) {
                // Once, and only from the page on screen: a late answer must not pull the user away from another tab
                LoginState.Kind.AUTH_REQUIRED -> if (active()) leave(signIn = true, state.sessionEnded)
                else -> {
                    page.showName(state.name)
                    page.showStatus(getString(when (state.kind) {
                        LoginState.Kind.OFFLINE -> GR.string.geni_offline
                        LoginState.Kind.ACCOUNT_MISMATCH -> GR.string.geni_account_mismatch
                        else -> GR.string.geni_login_failed
                    }))
                    // Offline or another failure: Try again loads the account again (and so finds a tree that still needs its setup)
                    page.showAction(if (state.kind == LoginState.Kind.ACCOUNT_MISMATCH) null else getString(GR.string.geni_setup_retry)) { model.openAccount() }
                }
            }
            else -> Unit // Creating and opening a tree happen on the Sign in screen
        }
    }

    override fun updateToolbar(bar: ActionBar, menu: Menu, inflater: MenuInflater) {
        bar.title = "" // The page has its own title
    }

    /** The page comes to the front (opened, Back, another page left): [activate] is idempotent. */
    override fun onResume() {
        super.onResume()
        if (active()) activate() else page?.pause()
    }

    override fun onPause() {
        page?.pause()
        super.onPause()
    }

    override fun onDestroyView() {
        page?.destroy()
        page = null
        interfacer = null
        super.onDestroyView()
    }
}
