package app.familygem.geni.ui.theme

import android.content.Context
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.familygem.geni.TreekinFont

/**
 * The type scale measured from the artboards (sizes in sp, line heights 1.2 to 1.4). Weights are instances of the bundled variable font:
 * 400, 600, 650, 700 and 750. Text grows with the system font scale and wraps; nothing here fixes a height.
 */
@androidx.compose.runtime.Immutable
class TreekinTypography(private val family: FontFamily) {
    val display = TextStyle(fontFamily = family, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight(750), letterSpacing = (-0.5).sp)
    val title = TextStyle(fontFamily = family, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
    val section = TextStyle(fontFamily = family, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
    val body = TextStyle(fontFamily = family, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val bodyStrong = body.copy(fontWeight = FontWeight(650))
    val supporting = TextStyle(fontFamily = family, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val supportingStrong = supporting.copy(fontWeight = FontWeight.SemiBold)
    val caption = TextStyle(fontFamily = family, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val label = TextStyle(fontFamily = family, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)

    /** The Material styles for components that read their text style from the theme (bars, menus, dialogs). */
    fun material(): Typography {
        val d = Typography()
        return d.copy(
            displaySmall = display, headlineSmall = title, titleLarge = title, titleMedium = section, titleSmall = supportingStrong,
            bodyLarge = body, bodyMedium = supporting, bodySmall = caption, labelLarge = supportingStrong, labelMedium = label,
            labelSmall = label.copy(fontSize = 11.sp, lineHeight = 16.sp),
            displayLarge = d.displayLarge.copy(fontFamily = family), displayMedium = d.displayMedium.copy(fontFamily = family),
            headlineLarge = d.headlineLarge.copy(fontFamily = family), headlineMedium = d.headlineMedium.copy(fontFamily = family)
        )
    }

    companion object {
        fun of(context: Context) = TreekinTypography(TreekinFont.family(context))
    }
}
