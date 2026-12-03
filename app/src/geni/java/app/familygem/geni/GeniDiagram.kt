package app.familygem.geni

import android.content.Context
import android.content.res.Configuration
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.TextView
import app.familygem.geni.ui.TreekinPalette
import app.familygem.geni.ui.theme.TreekinThemeMode
import app.familygem.util.SexUtil

/**
 * What the family tree diagram looks like in each appearance.
 * Original keeps upstream's vertical cards, borders and curved connectors; the Geni themes use compact Treekin cards
 * (white surface, 18 dp corners, selected person in the primary container with a 3 dp primary border) and straight connectors.
 * All colors come from the Treekin palette. Resource names with the geni_ prefix belong to the Geni cards only.
 */
object GeniDiagram {

    private val geni get() = GeniSettings.appearance(app.familygem.Global.context).isGeni

    /** Layout of the card of a person. */
    fun cardLayout(): Int = if (geni) app.familygem.R.layout.geni_diagram_card else app.familygem.R.layout.diagram_card

    /** Border of a card or minicard by sex. */
    fun border(sex: SexUtil): Int = when {
        sex.isMale() -> if (geni) app.familygem.R.drawable.geni_person_border_male else app.familygem.R.drawable.person_border_male
        sex.isFemale() -> if (geni) app.familygem.R.drawable.geni_person_border_female else app.familygem.R.drawable.person_border_female
        else -> if (geni) app.familygem.R.drawable.geni_person_border_undefined else app.familygem.R.drawable.person_border_undefined
    }

    /** In the Geni themes puts a silhouette in [view], the photo of a person without one; false in Original. */
    fun showPlaceholder(view: android.widget.ImageView, sex: SexUtil): Boolean {
        if (!geni) return false
        view.setImageResource(
            if (sex.isFemale()) app.familygem.R.drawable.geni_silhouette_female else app.familygem.R.drawable.geni_silhouette
        )
        return true
    }

    /** Background of the selected person. */
    fun selectedBackground(): Int =
        if (geni) app.familygem.R.drawable.geni_person_background_selected else app.familygem.R.drawable.person_background_selected

    private var cachedKey: Pair<Boolean, Boolean>? = null
    private var cachedPalette: TreekinPalette? = null

    /** The palette the Tree paints with: the current appearance and wallpaper colors option. */
    private fun palette(context: Context): TreekinPalette {
        val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val dark = TreekinThemeMode.fromStored(GeniSettings.storedAppearance(context)).isDark(night)
        val key = Pair(dark, GeniSettings.wallpaperColors(context))
        if (key != cachedKey) { cachedPalette = TreekinPalette.current(context, dark); cachedKey = key }
        return cachedPalette!!
    }

    /** Color of the connectors. */
    fun lineColor(context: Context, printing: Boolean): Int =
        if (printing) context.getColor(app.familygem.R.color.diagram_lines_print)
        else palette(context).outlineStrong

    /** Halo around the selected card: the palette's primary. */
    fun glowColor(context: Context): Int = palette(context).primary

    /** Canvas of the Tree: the screen background. */
    fun styleCanvas(canvas: View) = canvas.setBackgroundColor(palette(canvas.context).background)

    private fun rounded(context: Context, fill: Int, radiusDp: Float, strokeDp: Float, stroke: Int) = GradientDrawable().apply {
        val density = context.resources.displayMetrics.density
        setColor(fill)
        cornerRadius = radiusDp * density
        if (strokeDp > 0) setStroke((strokeDp * density).toInt().coerceAtLeast(1), stroke)
    }

    /**
     * Gives a person card (Treekin card layout) its Treekin look: surface fill and outline, or the primary container with a 3 dp primary
     * border for the selected person. [printing] paints with the light brand palette whatever the screen shows, so exports stay legible.
     */
    fun styleCard(card: View, selected: Boolean, acquired: Boolean, printing: Boolean = false) {
        val context = card.context
        val p = if (printing) TreekinPalette.LIGHT else palette(context)
        val fill = if (selected) p.primaryContainer else if (acquired) p.container else p.surface
        val stroke = if (selected) p.primary else p.outline
        val frame = rounded(context, fill, if (selected) 22f else 18f, if (selected) 3f else 1f, stroke)
        card.findViewById<View>(app.familygem.R.id.card_background).background = frame
        card.findViewById<View>(app.familygem.R.id.card_border).background = null
        val main = if (selected) p.onPrimaryContainer else p.onBackground
        val faint = if (selected) p.onPrimaryContainer else p.onSurfaceVariant
        card.findViewById<TextView>(app.familygem.R.id.card_name).apply {
            setTextColor(main); typeface = TreekinTypeface.typeface(context, if (selected) 750 else 700)
        }
        card.findViewById<TextView>(app.familygem.R.id.card_title).apply { setTextColor(faint); typeface = TreekinTypeface.typeface(context, 400) }
        card.findViewById<TextView>(app.familygem.R.id.card_data).apply { setTextColor(faint); typeface = TreekinTypeface.typeface(context, 400) }
        card.findViewById<View>(app.familygem.R.id.card_picture).apply {
            background = null
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) = outline.setOval(0, 0, view.width, view.height)
            }
            clipToOutline = true
        }
    }

    /** Same for the little ancestry or progeny card: [text] is the number inside the [layout]. */
    fun styleMiniCard(layout: View, text: TextView, selected: Boolean, acquired: Boolean, printing: Boolean = false) {
        val context = layout.context
        val p = if (printing) TreekinPalette.LIGHT else palette(context)
        val fill = if (selected) p.primaryContainer else if (acquired) p.container else p.surface
        layout.background = null
        text.background = rounded(context, fill, 12f, if (selected) 3f else 1f, if (selected) p.primary else p.outline)
        text.setTextColor(if (selected) p.onPrimaryContainer else p.onBackground)
        text.typeface = TreekinTypeface.typeface(context, 700)
    }

    /** Colors the icons floating over the canvas to read on it. */
    fun styleButtons(vararg buttons: android.widget.ImageButton) {
        for (button in buttons) {
            val color = palette(button.context).onBackground
            androidx.core.widget.ImageViewCompat.setImageTintList(button, android.content.res.ColorStateList.valueOf(color))
        }
    }

    /** Adds to [path], which is at (x1, y1), the connector to (x2, y2). */
    fun connect(path: Path, x1: Float, y1: Float, x2: Float, y2: Float, barOffset: Float) {
        if (geni) GeniGlue.connect(path, x1, y1, x2, y2, barOffset) else path.cubicTo(x1, y2, x2, y1, x2, y2)
    }
}
