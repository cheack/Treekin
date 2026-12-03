package app.familygem

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/**
 * App settings (GENI-HOOK: the Treekin screen replaces the legacy layout; see `SettingsHost`). Still the route to them from the drawer,
 * the trees list and the Account page.
 */
class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app.familygem.geni.settings.SettingsHost.settings(this)
    }
}
