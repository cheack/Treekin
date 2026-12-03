package app.familygem.geni.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.geni.R as GR

/**
 * The button that opens the main screen's drawer, before the title of a page that has no toolbar (Home, People, Account).
 * A 48 dp target pulled 12 dp to the start, so its 24 dp icon lines up with the column under it.
 */
@Composable
fun DrawerButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(GR.string.geni_open_menu)
    val focus = remember { FocusRequester() }
    Box(contentAlignment = Alignment.Center, modifier = modifier.offset(x = (-12).dp).size(48.dp).clip(CircleShape).focusRequester(focus)
        .clickable(onClickLabel = label) { DrawerOpener.last = focus; onClick() }) {
        Icon(painterResource(GR.drawable.geni_menu), contentDescription = label, tint = TreekinTheme.colors.onBackground)
    }
}

/** The page's drawer button that opened the drawer, so the focus goes back to it when the drawer closes. */
object DrawerOpener {
    internal var last: FocusRequester? = null

    /** Moves the focus back to the button that opened the drawer, once. False if there is none or it left the screen. */
    fun restore(): Boolean {
        val button = last ?: return false
        last = null
        return runCatching { button.requestFocus() }.isSuccess
    }
}
