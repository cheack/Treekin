package app.familygem.geni.home

import android.content.Intent
import app.familygem.constant.Choice
import app.familygem.main.BaseFragment
import app.familygem.main.DiagramFragment
import app.familygem.main.MainActivity
import app.familygem.main.PersonsFragment
import app.familygem.geni.Geni
import app.familygem.geni.auth.EncryptedTokenStore
import app.familygem.geni.people.PeopleFragment
import app.familygem.geni.ui.GeniLoginActivity

/** The bottom bar's tabs on the main screen: Home, Tree, People and Account are pages of [MainActivity], one bar for all of them. */
object MainTabs {

    /** Shows [tab]. Account is a page while signed in; signed out (or without Geni settings) the Sign in screen opens instead. */
    fun show(main: MainActivity, tab: MainTab) {
        when (tab) {
            MainTab.HOME -> bringOrShow(main, HomeFragment::class.java) { HomeFragment() }
            MainTab.TREE -> bringOrShow(main, DiagramFragment::class.java) { DiagramFragment() }
            // A person picker keeps the upstream list
            MainTab.PEOPLE ->
                if (main.intent.getBooleanExtra(Choice.PERSON, false)) bringOrShow(main, PersonsFragment::class.java) { PersonsFragment() }
                else bringOrShow(main, PeopleFragment::class.java) { PeopleFragment() }
            MainTab.ACCOUNT ->
                if (signedIn(main)) bringOrShow(main, AccountFragment::class.java) { AccountFragment() }
                else main.startActivity(Intent(main, GeniLoginActivity::class.java))
        }
    }

    /** True with a stored Geni login. */
    fun signedIn(main: MainActivity) = Geni.isConfigured && EncryptedTokenStore(main.applicationContext).get() != null

    /** The page on screen stays; one already in the stack comes to the front (no second history entry); else [create] makes a new one. */
    private fun bringOrShow(main: MainActivity, type: Class<out BaseFragment>, create: () -> BaseFragment) {
        if (type.isInstance(main.frontFragment)) return
        main.showFragment(main.pageOf(type) ?: create())
    }
}
