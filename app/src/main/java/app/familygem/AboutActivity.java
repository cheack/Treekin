package app.familygem;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;

/** About (GENI-HOOK: the Treekin screen replaces the legacy layout and the Premium advertisement; see SettingsHost). */
public class AboutActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        app.familygem.geni.settings.SettingsHost.INSTANCE.about(this);
    }
}
