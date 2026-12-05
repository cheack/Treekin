package app.familygem

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/** Tree view settings (GENI-HOOK: the Treekin screen replaces the legacy layout; see SettingsHost). */
class DiagramSettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app.familygem.geni.settings.SettingsHost.treeSettings(this)
    }
}
