package app.familygem.geni

import android.content.Context
import android.content.res.Configuration
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.view.View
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
    fun palette(context: Context): TreekinPalette {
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
        val radius = if (selected) 22f else 18f
        val frame = rounded(context, fill, radius, if (selected) 3f else 1f, stroke)
        card.findViewById<View>(app.familygem.R.id.card_background).background = frame
        card.findViewById<View>(app.familygem.R.id.card_border).background = null
        card.findViewById<android.widget.ImageView>(app.familygem.R.id.card_mourn)
            ?.setImageDrawable(MournBand(p.onBackground, radius * context.resources.displayMetrics.density)) // Black band, light on dark
        val main = if (selected) p.onPrimaryContainer else p.onBackground
        val faint = if (selected) p.onPrimaryContainer else p.onSurfaceVariant
        card.findViewById<TextView>(app.familygem.R.id.card_name).apply {
            setTextColor(main); typeface = TreekinTypeface.typeface(context, if (selected) 750 else 700)
        }
        card.findViewById<TextView>(app.familygem.R.id.card_title).apply { setTextColor(faint); typeface = TreekinTypeface.typeface(context, 400) }
        card.findViewById<TextView>(app.familygem.R.id.card_data).apply { setTextColor(faint); typeface = TreekinTypeface.typeface(context, 400) }
        card.findViewById<View>(app.familygem.R.id.card_picture).background = null
        card.findViewById<TextView>(app.familygem.R.id.card_badge)?.let { badge ->
            (badge.tag as? app.familygem.geni.family.ChildLineage)?.let { paintBadge(badge, it, p) }
        }
    }

    /**
     * Shows "Adopted" or "Foster" on the card of [node] when the child link to the family the card hangs from (its displayed origin) says so.
     * A link to another family never counts here.
     */
    fun showLineage(card: View, node: graph.gedcom.PersonNode) {
        val badge = card.findViewById<TextView>(app.familygem.R.id.card_badge) ?: return
        val familyId = node.origin?.spouseFamily?.id
        val lineage = app.familygem.geni.family.FamilyOverviewModel.lineageIn(node.person, familyId)
        if (lineage == null) { badge.visibility = View.GONE; return }
        badge.tag = lineage
        badge.setText(if (lineage == app.familygem.geni.family.ChildLineage.ADOPTED) app.familygem.R.string.adopted else app.familygem.R.string.foster)
        paintBadge(badge, lineage, palette(card.context))
        badge.visibility = View.VISIBLE
    }

    private fun paintBadge(badge: TextView, lineage: app.familygem.geni.family.ChildLineage, p: TreekinPalette) {
        val context = badge.context
        val (fill, ink) = when (lineage) {
            app.familygem.geni.family.ChildLineage.ADOPTED -> p.warningContainer to p.onWarningContainer
            app.familygem.geni.family.ChildLineage.FOSTER -> p.portraits[0] to p.portraitText
        }
        badge.setTextColor(ink)
        badge.typeface = TreekinTypeface.typeface(context, 650)
        badge.background = rounded(context, fill, 10f, 0f, 0)
    }

    /** The "add the first person" button of an empty tree: primary fill, onPrimary plus. */
    fun styleAddButton(button: View) {
        val p = palette(button.context)
        androidx.core.view.ViewCompat.setBackgroundTintList(button, android.content.res.ColorStateList.valueOf(p.primary))
        (button as? android.widget.ImageView)?.let {
            androidx.core.widget.ImageViewCompat.setImageTintList(it, android.content.res.ColorStateList.valueOf(p.onPrimary))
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

/**
 * Mourning band of a deceased person: a diagonal band across the top start corner of the card, its outer edge 12/30 and its
 * inner edge the whole of the 30 x 30 bounds, cut to the card's rounded corner of [radius] px so that it meets both card edges.
 * Drawn as a path, not clipped by the view outline, so that PNG and PDF exports show the same shape.
 */
private class MournBand(color: Int, private val radius: Float) : android.graphics.drawable.Drawable() {
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private val path = Path()

    init { isAutoMirrored = true }

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        val w = bounds.width().toFloat()
        val inner = w * 12f / 30f
        val band = Path().apply {
            moveTo(0f, inner); lineTo(inner, 0f); lineTo(w, 0f); lineTo(0f, w); close()
        }
        // The card's corner, as large as the band needs: rounded only at the top start
        val corner = Path().apply {
            addRoundRect(android.graphics.RectF(0f, 0f, w + radius, w + radius), radius, radius, Path.Direction.CW)
        }
        path.reset()
        path.op(band, corner, Path.Op.INTERSECT)
        path.offset(bounds.left.toFloat(), bounds.top.toFloat())
    }

    override fun draw(canvas: android.graphics.Canvas) {
        val mirrored = layoutDirection == View.LAYOUT_DIRECTION_RTL
        if (mirrored) { canvas.save(); canvas.scale(-1f, 1f, bounds.exactCenterX(), bounds.exactCenterY()) }
        canvas.drawPath(path, paint)
        if (mirrored) canvas.restore()
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
    override fun getIntrinsicWidth() = -1
    override fun getIntrinsicHeight() = -1
}
