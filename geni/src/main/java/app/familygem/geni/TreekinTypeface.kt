package app.familygem.geni

import android.content.Context
import android.graphics.Typeface
import android.os.Build

/**
 * Roboto Flex for Views: the bundled variable font (`assets/fonts/roboto_flex.ttf`, SIL OFL, see docs/licenses) at a weight of its axis.
 * Before Android 8 the axes are not supported and the system font is used, regular or bold. The Compose side is `TreekinFont` in the app.
 */
object TreekinTypeface {

    const val PATH = "fonts/roboto_flex.ttf"
    private val typefaces = HashMap<Int, Typeface>()

    /** The font for a View's text at a weight from 100 to 1000. */
    fun typeface(context: Context, weight: Int): Typeface = synchronized(typefaces) {
        typefaces.getOrPut(weight) {
            val flex = if (Build.VERSION.SDK_INT >= 26) runCatching {
                Typeface.Builder(context.applicationContext.assets, PATH).setFontVariationSettings("'wght' $weight").build()
            }.getOrNull() else null
            flex ?: if (weight >= 600) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }

    /** Puts the font on every text of a view tree built from XML, keeping bold where the view was bold. Texts made later set their own. */
    fun applyTo(view: android.view.View) {
        if (view is android.widget.TextView) view.typeface = typeface(view.context, if (view.typeface?.isBold == true) 700 else 400)
        if (view is android.view.ViewGroup) for (i in 0 until view.childCount) applyTo(view.getChildAt(i))
    }
}
