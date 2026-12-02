package app.familygem.geni

import android.content.Context
import android.os.Build
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

/**
 * Roboto Flex, the font of the Treekin design, from one bundled variable font (`assets/fonts/roboto_flex.ttf`, SIL OFL, see docs/licenses).
 * Each weight the design uses is an instance of the weight axis. Before Android 8 the axes are not supported: the system font is used
 * (Compose: its own weights, Views: regular or bold).
 */
object TreekinFont {

    private const val PATH = TreekinTypeface.PATH
    private val weights = listOf(400, 500, 600, 650, 700, 750, 800)

    @Volatile private var composeFamily: FontFamily? = null

    /** The font for Compose text. */
    fun family(context: Context): FontFamily = composeFamily ?: synchronized(this) {
        // Before Android 8 the weight axis does nothing: the system font keeps the weight hierarchy
        composeFamily ?: if (Build.VERSION.SDK_INT < 26) FontFamily.Default.also { composeFamily = it } else FontFamily(weights.map { weight ->
            Font(PATH, context.applicationContext.assets, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
        }).also { composeFamily = it }
    }
}
