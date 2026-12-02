package app.familygem.geni.ui.theme

import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.familygem.geni.TreekinFont

/**
 * The text defaults the first screens were built with: Roboto Flex, no letter spacing and a 1.2 line height for text that sets only its size.
 * [color] is the text color of texts that set none (Profile). A screen that still sizes its texts one by one wraps its content in this; the polish pass replaces it with [TreekinTheme.typography] styles.
 */
@Composable
fun LegacyTextDefaults(color: Color = Color.Unspecified, content: @Composable () -> Unit) {
    ProvideTextStyle(TextStyle(fontFamily = TreekinFont.family(LocalContext.current), letterSpacing = 0.sp, lineHeight = 1.2.em, color = color), content)
}
