package app.familygem.geni

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.coordinatorlayout.widget.CoordinatorLayout
import app.familygem.Global
import app.familygem.R
import app.familygem.U
import app.familygem.geni.ui.initialsOf
import app.familygem.util.FileUtil
import org.folg.gedcom.model.Person

/**
 * What the Tree shows around the diagram, outside the exported box: the zoom and center buttons at the trailing edge and the panel of the
 * selected person above the shared navigation. Built in code from the Treekin palette; the diagram stays in `DiagramFragment`.
 */
class TreeChrome(parent: ViewGroup, private val host: Host) {

    interface Host {
        fun zoom(factor: Float)
        fun center()
        fun openProfile(person: Person)
        fun canZoomIn(): Boolean
        fun canZoomOut(): Boolean
        /** Makes the person with this ID the selected one (asking for the parent family when there are several); false if the person is gone. */
        fun select(personId: String): Boolean
    }

    private val context: Context = parent.context
    private val density = context.resources.displayMetrics.density
    private var palette = GeniDiagram.palette(context)
    private val buttons = ArrayList<ImageButton>()
    private lateinit var tile: FrameLayout
    private val root = LinearLayout(context)
    private val controls = LinearLayout(context)
    private val zoomIn: ImageButton
    private val zoomOut: ImageButton
    private val panel = LinearLayout(context)
    private val photo = ImageView(context)
    private val initials = TextView(context)
    private val name = TextView(context)
    private val copy = TextView(context)
    private val profile = TextView(context)
    private var person: Person? = null
    private val search: ImageButton
    private var topInset = 0
    private var rightInset = 0

    private fun dp(value: Float) = (value * density).toInt()

    private fun shape(fill: Int, radius: Float, stroke: Int = 0) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = radius * density
        if (stroke != 0) setStroke(dp(1f), stroke)
    }

    private fun ripple(content: GradientDrawable) = RippleDrawable(ColorStateList.valueOf(palette.outline), content, null)

    private fun button(icon: Int, description: Int, action: () -> Unit) = ImageButton(context).apply {
        setImageResource(icon)
        buttons.add(this)
        contentDescription = context.getString(description)
        setOnClickListener { action(); refreshZoom() }
    }

    init {
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        root.visibility = View.GONE
        root.setPadding(dp(16f), 0, dp(16f), dp(16f))

        controls.orientation = LinearLayout.VERTICAL
        zoomIn = button(R.drawable.geni_tree_zoom_in, R.string.geni_tree_zoom_in) { host.zoom(1.25f) }
        zoomOut = button(R.drawable.geni_tree_zoom_out, R.string.geni_tree_zoom_out) { host.zoom(0.8f) }
        val center = button(R.drawable.geni_tree_center, R.string.geni_tree_center) { host.center() }
        for ((index, view) in listOf(zoomIn, zoomOut, center).withIndex()) {
            controls.addView(view, LinearLayout.LayoutParams(dp(48f), dp(48f)).apply { if (index > 0) topMargin = dp(8f) })
        }
        root.addView(controls, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.END
            bottomMargin = dp(16f)
        })

        panel.orientation = LinearLayout.HORIZONTAL
        panel.gravity = Gravity.CENTER_VERTICAL
        panel.minimumHeight = dp(68f)
        panel.setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
        tile = FrameLayout(context).apply {
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, 16f * density)
            }
            clipToOutline = true
        }
        photo.scaleType = ImageView.ScaleType.CENTER_CROP
        tile.addView(photo, FrameLayout.LayoutParams(dp(44f), dp(44f)))
        initials.gravity = Gravity.CENTER
        initials.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 16f) // The tile is fixed: its letters do not grow with the font
        initials.typeface = TreekinTypeface.typeface(context, 700)
        tile.addView(initials, FrameLayout.LayoutParams(dp(44f), dp(44f)))
        panel.addView(tile, LinearLayout.LayoutParams(dp(44f), dp(44f)))

        val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        name.textSize = 15f
        name.maxLines = 2
        name.ellipsize = android.text.TextUtils.TruncateAt.END
        name.typeface = TreekinTypeface.typeface(context, 700)
        copy.textSize = 13f
        copy.maxLines = 2
        copy.ellipsize = android.text.TextUtils.TruncateAt.END
        copy.typeface = TreekinTypeface.typeface(context, 400)
        texts.addView(name)
        texts.addView(copy)
        panel.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12f); marginEnd = dp(8f) })

        profile.text = context.getString(R.string.geni_tree_panel_profile)
        profile.textSize = 14f
        profile.gravity = Gravity.CENTER
        profile.minHeight = dp(48f)
        profile.minWidth = dp(72f)
        profile.setPadding(dp(16f), 0, dp(16f), 0)
        profile.typeface = TreekinTypeface.typeface(context, 650)
        profile.setOnClickListener { person?.let(host::openProfile) }
        panel.addView(profile, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(panel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        search = button(R.drawable.geni_tree_search, R.string.geni_tree_search) { TreeSearchDialog.show(context, host) }
        search.visibility = View.GONE
        parent.addView(search, CoordinatorLayout.LayoutParams(dp(48f), dp(48f)).apply {
            gravity = Gravity.TOP or Gravity.END
            marginEnd = dp(56f)
            topMargin = dp(4f)
        })
        paint()
        parent.addView(root, CoordinatorLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM
        })
    }

    /** Puts the colors of [palette] on every view. */
    private fun paint() {
        for (button in buttons) {
            androidx.core.widget.ImageViewCompat.setImageTintList(button, ColorStateList.valueOf(palette.onBackground))
            button.background = ripple(shape(palette.surface, 16f, palette.outline))
        }
        panel.background = shape(palette.surface, 28f, palette.outline)
        tile.background = shape(palette.portraits[0], 16f)
        initials.setTextColor(palette.portraitText)
        name.setTextColor(palette.onBackground)
        copy.setTextColor(palette.onSurfaceVariant)
        profile.setTextColor(palette.onPrimary)
        profile.background = ripple(shape(palette.primary, 24f))
    }

    /**
     * Takes the current palette when it changed while the Tree was in the background (appearance or wallpaper colors chosen on another page);
     * true when it did, so that the host redraws the cards too.
     */
    fun repaintIfStale(): Boolean {
        val current = GeniDiagram.palette(context)
        if (current === palette) return false
        palette = current
        paint()
        return true
    }

    private var bottomInset = 0

    /** Keeps the chrome clear of the system bars and the shared navigation: [bottom] is the space the page leaves below. */
    fun setInsets(left: Int, top: Int, right: Int, bottom: Int) {
        bottomInset = bottom
        topInset = top
        rightInset = right
        // Set again as new params: a margin changed in place is not resolved for the layout direction
        search.layoutParams = CoordinatorLayout.LayoutParams(dp(48f), dp(48f)).apply {
            gravity = Gravity.TOP or Gravity.END
            topMargin = dp(4f) + top
            marginEnd = dp(56f) + right
        }
        root.setPadding(dp(16f) + left, 0, dp(16f) + right, dp(16f) + bottom)
    }

    /** Shows [selected] in the panel, or hides the chrome (an empty tree, or while the diagram is drawn). */
    fun showPerson(selected: Person?) {
        person = selected
        search.visibility = if (selected == null) View.GONE else View.VISIBLE
        if (selected == null) {
            root.visibility = View.GONE
            return
        }
        val full = U.properName(selected, true).replace('\n', ' ').trim()
        name.text = full
        panel.contentDescription = context.getString(R.string.geni_tree_panel_selected, full)
        val children = selected.getSpouseFamilies(Global.gc).sumOf { it.getChildRefs().size }
        val childText = when (children) {
            0 -> null
            1 -> context.getString(R.string.geni_tree_child)
            else -> context.getString(R.string.geni_tree_children, children)
        }
        val dates = U.twoDates(selected, true).replace('\n', ' ').trim()
        copy.text = listOf(dates, childText).filter { !it.isNullOrEmpty() }.joinToString(" · ")
        copy.visibility = if (copy.text.isEmpty()) View.GONE else View.VISIBLE
        val wrapper = FileUtil.selectMainMedia(selected)
        if (wrapper != null) {
            initials.visibility = View.GONE
            photo.visibility = View.VISIBLE
            FileUtil.showImage(wrapper.media, photo, wrapper.options)
        } else {
            photo.visibility = View.GONE
            initials.visibility = View.VISIBLE
            initials.text = initialsOf(full) ?: ""
        }
        root.visibility = View.VISIBLE
        refreshZoom()
    }

    /** Dims the zoom button that has reached its limit. */
    fun refreshZoom() {
        for ((button, enabled) in listOf(zoomIn to host.canZoomIn(), zoomOut to host.canZoomOut())) {
            button.isEnabled = enabled
            button.alpha = if (enabled) 1f else 0.38f
        }
    }
}
