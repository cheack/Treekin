package app.familygem.geni.settings

import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.familygem.geni.ui.components.SettingsCard
import app.familygem.geni.ui.components.SettingsDivider
import app.familygem.geni.ui.components.SettingsRow
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.geni.R as GR

/** What the About screen shows. [website] is null unless the app offers one. */
class AboutState(val version: String, val website: String? = null)

/** What the About screen asks of its host. */
interface AboutActions {
    fun back()
    fun privacy()
    fun terms()
    fun website()
    fun reportProblem()
    fun clearLog()
}

/**
 * About: the app's icon, name, tagline and version, then the legal card of the Account page (the disclaimer on a container, 28 dp corners,
 * 16 dp padding, 13 sp text) with the privacy policy and terms links. Between them: Report a problem and Clear app log. Works offline and signed out: nothing here needs the network until a link is opened.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutScreen(state: AboutState, actions: AboutActions) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    Column(Modifier.fillMaxSize().background(c.background).verticalScroll(rememberScrollState()).safeDrawingPadding().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ScreenTitle(app.familygem.R.string.about, actions::back)
            Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AndroidView(factory = { context -> ImageView(context).apply { setImageResource(app.familygem.R.mipmap.icon); importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO } },
                    modifier = Modifier.size(88.dp).clip(RoundedCornerShape(20.dp)))
                Text(stringResource(app.familygem.R.string.app_name), color = c.onBackground, style = t.title, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
                Text(stringResource(GR.string.geni_about_tagline), color = c.onSurfaceVariant, style = t.supporting, textAlign = TextAlign.Center)
                Text(state.version, color = c.onSurfaceVariant, style = t.supporting, textAlign = TextAlign.Center)
                if (state.website != null) Text(state.website, color = c.primary, style = t.supporting.copy(textDecoration = TextDecoration.Underline),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).clickable(role = Role.Button, onClick = actions::website).padding(horizontal = 8.dp, vertical = 12.dp))
            }
            SettingsCard {
                SettingsRow(stringResource(GR.string.geni_about_report), stringResource(GR.string.geni_about_report_note), onClick = actions::reportProblem)
                SettingsDivider()
                SettingsRow(stringResource(GR.string.geni_about_clear_log), onClick = actions::clearLog)
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.container).padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(stringResource(GR.string.geni_about_disclaimer), color = c.onSurfaceVariant, style = t.caption)
                FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LegalLink(stringResource(GR.string.geni_privacy_policy), actions::privacy)
                    LegalLink(stringResource(GR.string.geni_terms), actions::terms)
                }
            }
        }
    }
}

@Composable
private fun LegalLink(label: String, onClick: () -> Unit) {
    Text(label, color = TreekinTheme.colors.primary, style = TreekinTheme.typography.supporting.copy(textDecoration = TextDecoration.Underline),
        modifier = Modifier.defaultMinSize(minHeight = 48.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 14.dp))
}
