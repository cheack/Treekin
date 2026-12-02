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
import androidx.compose.ui.platform.ComposeView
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
import app.familygem.geni.ui.ScreenHost
import app.familygem.geni.ui.theme.TreekinThemeMode
import app.familygem.main.BaseFragment
import app.familygem.main.MainActivity
import kotlinx.coroutines.launch
import app.familygem.geni.R as GR

/**
 * The Account tab as a page of the main screen, under the same bottom bar as Home and People, so switching tabs moves no bar.
 * The page is [GeniAccountPage]; signing in, creating a Geni tree and a login Geni refuses go to the Sign in screen.
 */
class AccountFragment : BaseFragment(R.layout.geni_account_fragment) {

    private var page: GeniAccountPage? = null
    private lateinit var model: GeniLoginViewModel

    /** Follows the main screen's pages: this page runs its watches only while it is the one on top. */
    private val stackWatch = androidx.fragment.app.FragmentManager.OnBackStackChangedListener { if (active()) activate() else page?.pause() }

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
            })
        this.page = page
        view.findViewById<FrameLayout>(R.id.geni_account_page).addView(page.root)
        root.setBackgroundColor(page.background)
        val bar = view.findViewById<ComposeView>(R.id.geni_account_bar)
        ScreenHost.setContent(bar) {
            val c = app.familygem.geni.ui.theme.TreekinTheme.colors
            MainNavigationBar(MainTab.ACCOUNT, c.navigation, c.primaryContainer, c.onBackground, c.onSurfaceVariant) { MainTabs.show(main, it) }
        }
        // The toolbar took the top inset; the sides and the bottom pad the whole page, bar included
        interfacer = { insets -> root.updatePadding(left = insets.left, right = insets.right, bottom = insets.bottom) }

        model = ViewModelProvider(this, GeniLoginViewModelFactory(main.applicationContext))[GeniLoginViewModel::class.java]
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { model.state.collect(::render) }
        }
        main.manager.addOnBackStackChangedListener(stackWatch)
    }

    /** True while this page is the one on screen (MainActivity stacks its pages, the ones below stay resumed). */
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
        if (state == LoginState.Idle || (state is LoginState.Failed && state.kind != LoginState.Kind.AUTH_REQUIRED)) model.openAccount()
    }

    /**
     * Takes this page out of the main screen, Home in its place, so Back cannot come back to it; [signIn] opens the Sign in screen.
     * Also drops the model's state, so nothing it held is acted on again.
     */
    private fun leave(signIn: Boolean) {
        val main = activity as? MainActivity ?: return
        if (isRemoving || !isAdded) return
        model.reset()
        page?.pause()
        if (signIn) startActivity(Intent(main, GeniLoginActivity::class.java))
        MainTabs.show(main, MainTab.HOME)
        main.manager.beginTransaction().remove(this).commit()
    }

    /** The account as the Sign in screen's model loads it; what only that screen can do sends the user there. */
    private fun render(state: LoginState) {
        val page = page ?: return
        when (state) {
            LoginState.Idle, LoginState.LoadingProfile -> page.showName(null)
            is LoginState.Account -> {
                page.showName(state.name)
                page.showStatus(null)
                page.showAction(if (state.canCreate) getString(GR.string.geni_create_tree) else null) { openSignIn() }
            }
            is LoginState.Failed -> when (state.kind) {
                // Once, and only from the page on screen: a late answer must not pull the user away from another tab
                LoginState.Kind.AUTH_REQUIRED -> if (active()) leave(signIn = true)
                else -> {
                    page.showName(state.name)
                    page.showStatus(getString(when (state.kind) {
                        LoginState.Kind.OFFLINE -> GR.string.geni_offline
                        LoginState.Kind.ACCOUNT_MISMATCH -> GR.string.geni_account_mismatch
                        else -> GR.string.geni_login_failed
                    }))
                }
            }
            else -> Unit // Creating and opening a tree happen on the Sign in screen
        }
    }

    private fun openSignIn() = startActivity(Intent(requireContext(), GeniLoginActivity::class.java))

    override fun updateToolbar(bar: ActionBar, menu: Menu, inflater: MenuInflater) {
        bar.title = "" // The page has its own title
    }

    /** Also called by BaseFragment.onStart and by MainActivity when Back brings this page on top: [activate] is idempotent. */
    override fun onResume() {
        super.onResume()
        if (active()) activate() else page?.pause()
    }

    override fun onPause() {
        page?.pause()
        super.onPause()
    }

    override fun onDestroyView() {
        (activity as? MainActivity)?.manager?.removeOnBackStackChangedListener(stackWatch)
        page?.destroy()
        page = null
        interfacer = null
        super.onDestroyView()
    }
}
