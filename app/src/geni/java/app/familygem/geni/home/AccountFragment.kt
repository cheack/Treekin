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
                override fun loggedOut() {
                    // Signed out, the Account tab is the Sign in screen: it opens, and this page leaves for Home
                    startActivity(Intent(main, GeniLoginActivity::class.java))
                    MainTabs.show(main, MainTab.HOME)
                }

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
        if (model.state.value == LoginState.Idle) model.openAccount()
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
                LoginState.Kind.AUTH_REQUIRED -> {
                    openSignIn()
                    MainTabs.show(requireActivity() as MainActivity, MainTab.HOME)
                }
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

    override fun onResume() {
        super.onResume()
        page?.resume()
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
