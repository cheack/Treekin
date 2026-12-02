package app.familygem.geni.ui

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.familygem.geni.R
import app.familygem.geni.map.GeniLocales
import app.familygem.geni.map.LocaleGroup
import app.familygem.geni.sync.FieldConflict
import kotlinx.coroutines.launch

/**
 * Resolves the field conflicts of one upload job: both values of each field are shown, one choice per field,
 * and "Keep my choices" applies them through the conflict resolver. "Later" and Back leave the conflict open.
 * Looks like the Conflict artboard of the design. The job is read again on opening, so a conflict that is
 * already resolved is reported instead of shown.
 */
class GeniConflictActivity : AppCompatActivity(), WallpaperPainted {

    companion object {
        private const val EXTRA_TREE = "treeId"
        private const val EXTRA_JOB = "jobId"
        private const val EXTRA_LABEL = "label"

        fun intent(context: Context, treeId: Int, jobId: Long, label: String?) =
            Intent(context, GeniConflictActivity::class.java).putExtra(EXTRA_TREE, treeId).putExtra(EXTRA_JOB, jobId).putExtra(EXTRA_LABEL, label)
    }

    /** The colors of the design, light and dark (the same sets as Home and the sync backlog, plus the option colors). */
    private class Colors(
        val background: Int, val text: Int, val variant: Int, val primary: Int, val onPrimary: Int, val card: Int, val container: Int,
        val selected: Int, val onSelected: Int, val border: Int, val radio: Int, val amber: Int, val onAmber: Int
    )

    private val light = Colors(0xFFF6F8F3.toInt(), 0xFF191D19.toInt(), 0xFF414941.toInt(), 0xFF2E6A3F.toInt(), Color.WHITE, Color.WHITE, 0xFFE8EEE4.toInt(),
        0xFFB7F0C0.toInt(), 0xFF002110.toInt(), 0xFFC9D2C6.toInt(), 0xFF767676.toInt(), 0xFFFFDDB0.toInt(), 0xFF2A1800.toInt())
    private val dark = Colors(0xFF101410.toInt(), 0xFFE1E4DD.toInt(), 0xFFC1C9BE.toInt(), 0xFF9CDDAA.toInt(), 0xFF003919.toInt(), 0xFF1A211C.toInt(), 0xFF232B25.toInt(),
        0xFF14522C.toInt(), 0xFFE1E4DD.toInt(), 0xFF3A443C.toInt(), 0xFF8B938A.toInt(), 0xFF5A3A00.toInt(), 0xFFFFDDB0.toInt())
    private lateinit var c: Colors

    /** The roles of a wallpaper palette in this screen's colors (the brand sets above are the artboard's own values). */
    private fun colorsOf(p: TreekinPalette) = Colors(p.background, p.onBackground, p.onSurfaceVariant, p.primary, p.onPrimary, p.surface, p.container,
        p.primaryContainer, p.onPrimaryContainer, p.outline, p.outlineStrong, p.warningContainer, p.onWarningContainer)

    private lateinit var model: GeniConflictModel
    private lateinit var title: TextView
    private lateinit var scroll: ScrollView
    private lateinit var content: LinearLayout
    private lateinit var loading: ProgressBar
    private lateinit var messagePane: LinearLayout
    private lateinit var messageText: TextView
    private lateinit var messageActions: LinearLayout

    /** The cards and buttons of the conflict now on screen, rebuilt when the phase changes. */
    private var shownPhase: GeniConflictModel.Phase? = null
    private val options = HashMap<String, Pair<Option, Option>>()
    private val reviewNotes = HashMap<String, TextView>()
    private var errorBox: LinearLayout? = null
    private val actionButtons = ArrayList<TextView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app's own palette (Geni Light or Geni Dark) decides, which is not always the system's night mode
        val night = TypedValue().let { value ->
            if (theme.resolveAttribute(R.attr.geni_background, value, true) && value.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT)
                ColorUtils.calculateLuminance(value.data) < 0.5
            else resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }
        c = TreekinPalette.current(this, night).let { p -> if (p.isBrand) (if (night) dark else light) else colorsOf(p) }
        setContentView(R.layout.geni_activity_conflict)
        app.familygem.geni.TreekinTypeface.applyTo(findViewById(android.R.id.content))
        findViewById<View>(R.id.geni_conflict_root).setBackgroundColor(c.background)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
        model = ViewModelProvider(this)[GeniConflictModel::class.java]
        model.start(intent.getIntExtra(EXTRA_TREE, -1), intent.getLongExtra(EXTRA_JOB, -1), intent.getStringExtra(EXTRA_LABEL))
        title = findViewById<TextView>(R.id.geni_conflict_title).apply {
            setTextColor(c.text)
            weight(700)
            accessibilityHeading()
        }
        findViewById<ImageButton>(R.id.geni_conflict_back).apply {
            background = ripple(oval = true)
            imageTintList = ColorStateList.valueOf(c.text)
            setOnClickListener { later() }
        }
        scroll = findViewById(R.id.geni_conflict_scroll)
        content = findViewById(R.id.geni_conflict_content)
        loading = findViewById(R.id.geni_conflict_loading)
        loading.indeterminateTintList = ColorStateList.valueOf(c.primary)
        messagePane = findViewById(R.id.geni_conflict_message_pane)
        messageText = findViewById<TextView>(R.id.geni_conflict_message).apply { setTextColor(c.variant) }
        messageActions = findViewById(R.id.geni_conflict_message_actions)
        // Choices are kept for the next visit; a submission in flight cannot be left half way from the screen
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                later()
            }
        })
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { model.state.collect { render(it) } }
        }
    }

    override fun onStop() {
        super.onStop()
        model.saveDraft()
    }

    private fun later() {
        if (model.state.value.submitting) return // Leaving would cancel a resolution half way
        model.saveDraft()
        finish()
    }

    private fun render(state: GeniConflictModel.State) {
        if (state.done) {
            setResult(RESULT_OK)
            finish()
            return
        }
        title.text = state.label ?: getString(R.string.geni_people_conflict)
        loading.visibility = if (state.phase == GeniConflictModel.Phase.Loading || state.submitting) View.VISIBLE else View.GONE
        if (state.phase != shownPhase) {
            shownPhase = state.phase
            build(state)
        }
        val ready = state.phase as? GeniConflictModel.Phase.Ready
        if (ready != null) for (field in ready.fields) {
            val (mine, geni) = options[field.group] ?: continue
            val keepMine = field.group in state.keepMine
            mine.setChecked(keepMine)
            geni.setChecked(!keepMine)
            reviewNotes[field.group]?.visibility = if (field.group in state.review) View.VISIBLE else View.GONE
        }
        options.values.forEach { (a, b) -> a.isEnabled = !state.submitting; b.isEnabled = !state.submitting }
        actionButtons.forEach { it.isEnabled = !state.submitting; it.alpha = if (state.submitting) 0.5f else 1f }
        bindError(state)
    }

    /** Rebuilds the body for a new phase. */
    private fun build(state: GeniConflictModel.State) {
        content.removeAllViews()
        options.clear()
        reviewNotes.clear()
        actionButtons.clear()
        errorBox = null
        messageActions.removeAllViews()
        when (val phase = state.phase) {
            GeniConflictModel.Phase.Loading -> {
                scroll.visibility = View.GONE
                messagePane.visibility = View.GONE
            }
            GeniConflictModel.Phase.Unavailable -> {
                showMessage(R.string.geni_conflict_unavailable)
                addMessageButton(R.string.geni_backlog_back, filled = true) { later() }
            }
            is GeniConflictModel.Phase.Failed -> {
                showMessage(if (phase.offline) getString(R.string.geni_offline) else getString(R.string.geni_conflict_failed, phase.message))
                addMessageButton(R.string.geni_conflict_retry, filled = true) { model.reload() }
                addMessageButton(R.string.geni_backlog_back, filled = false) { later() }
            }
            GeniConflictModel.Phase.Gone -> {
                showBody()
                addText(getString(R.string.geni_gone_message), 15, 400, c.variant, intro = true)
                content.addView(View(this), LinearLayout.LayoutParams(0, 0, 1f))
                addErrorBox()
                val footer = column()
                footer.addView(button(R.string.geni_gone_keep, filled = true) { model.submit(keepGone = true) }, buttonParams(0))
                footer.addView(button(R.string.geni_gone_remove, filled = false) { model.submit(keepGone = false) }, buttonParams(10))
                footer.addView(button(R.string.geni_conflict_later, filled = false) { later() }, buttonParams(10))
                content.addView(footer, params(topMargin = 14))
            }
            is GeniConflictModel.Phase.Ready -> {
                showBody()
                addText(getString(if (state.union) R.string.geni_conflict_intro_union else R.string.geni_conflict_intro), 15, 400, c.variant, intro = true)
                phase.fields.forEach { content.addView(card(it), params(topMargin = 14)) }
                content.addView(text(14, 400, c.variant).apply { setText(R.string.geni_conflict_note) }, params(topMargin = 14, side = 4))
                content.addView(View(this), LinearLayout.LayoutParams(0, 0, 1f)) // Pushes the buttons to the bottom of a short screen
                addErrorBox()
                val footer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                footer.addView(button(R.string.geni_conflict_later, filled = false) { later() }, LinearLayout.LayoutParams(0, px(52), 1f).apply { marginEnd = px(10) })
                footer.addView(button(R.string.geni_conflict_keep, filled = true) { model.submit() }, LinearLayout.LayoutParams(0, px(52), 2f))
                content.addView(footer, params(topMargin = 14))
            }
        }
    }

    private fun showBody() {
        scroll.visibility = View.VISIBLE
        messagePane.visibility = View.GONE
    }

    private fun showMessage(res: Int) = showMessage(getString(res))

    private fun showMessage(text: String) {
        scroll.visibility = View.GONE
        messagePane.visibility = View.VISIBLE
        messageText.text = text
    }

    private fun addMessageButton(label: Int, filled: Boolean, onClick: () -> Unit) {
        messageActions.addView(button(label, filled, onClick), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(52)).apply { topMargin = px(10) })
    }

    private fun addText(value: String, sp: Int, weight: Int, color: Int, intro: Boolean = false) {
        content.addView(text(sp, weight, color).apply {
            text = value
            // 1.45 times the font size between lines, as the artboard
            if (intro) setLineSpacing(sp * 0.28f * resources.displayMetrics.scaledDensity, 1f)
        }, params(side = 4))
    }

    /** One field group: its name, then the app's value and Geni's value as two options of one radio group. */
    private fun card(field: FieldConflict): View {
        val locale = LocaleGroup.localeOf(field.group)
        val known = resources.getIdentifier("geni_group_${field.group}", "string", packageName)
        val name = if (locale != null) getString(R.string.geni_group_locale, GeniLocales.label(locale)) else if (known != 0) getString(known) else field.group
        val mine = Option(getString(R.string.geni_conflict_label_mine), field.mine, splitLine(field.mineSplit)) { model.choose(field.group, true) }
        val geni = Option(getString(R.string.geni_conflict_label_geni), field.geni, splitLine(field.geniSplit)) { model.choose(field.group, false) }
        options[field.group] = mine to geni
        val group = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(mine, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(geni, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(8) })
            contentDescription = getString(R.string.geni_conflict_group_description, name)
        }
        val note = text(13, 600, c.onAmber).apply {
            setText(R.string.geni_conflict_review)
            background = shape(c.amber, 12)
            setPadding(px(10), px(4), px(10), px(4))
            visibility = View.GONE
        }
        reviewNotes[field.group] = note
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(c.card, 28)
            setPadding(px(16), px(16), px(16), px(16))
            addView(text(15, 700, c.primary).apply {
                text = name
                accessibilityHeading()
            })
            addView(note, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(6) })
            addView(group, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(10) })
        }
    }

    /** "first Nikolai · middle Ivanovich" for a given name that is split differently on the two sides. */
    private fun splitLine(parts: Pair<String?, String?>?): String? {
        parts ?: return null
        val first = parts.first?.let { getString(R.string.geni_conflict_first, it) } ?: getString(R.string.geni_conflict_no_first)
        val middle = parts.second?.let { getString(R.string.geni_conflict_middle, it) } ?: getString(R.string.geni_conflict_no_middle)
        return "$first · $middle"
    }

    /** The whole option is the touch target: a radio mark, the version's label, its value and an optional second line. */
    private inner class Option(label: String, value: String, detail: String?, onChoose: () -> Unit) : LinearLayout(this@GeniConflictActivity) {
        private val mark = RadioMark()
        private val labelView = text(13, 600, c.variant).apply { text = label }
        private val valueView = text(16, 700, c.text).apply { text = value }
        private val detailView = text(13, 400, c.variant).apply {
            text = detail
            visibility = if (detail == null) View.GONE else View.VISIBLE
        }
        private var checked = false

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = px(48)
            isClickable = true
            isFocusable = true
            setOnClickListener { onChoose() }
            foreground = RippleDrawable(ColorStateList.valueOf((c.text and 0xFFFFFF) or 0x1F000000), null, shape(Color.BLACK, 20))
            addView(mark, LayoutParams(px(22), px(22)).apply { marginEnd = px(14) })
            addView(LinearLayout(context).apply {
                orientation = VERTICAL
                addView(labelView)
                addView(valueView, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(2) })
                addView(detailView, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(2) })
            }, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
            ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = RadioButton::class.java.name
                    info.isCheckable = true
                    info.isChecked = checked
                }
            })
            applyState()
        }

        fun setChecked(value: Boolean) {
            if (value == checked) return
            checked = value
            applyState()
        }

        /** Selected: a 2 dp primary outline on the green fill; else a 1 dp outline. The padding makes up the border so the text sits as in the artboard. */
        private fun applyState() {
            val pad = px(if (checked) 16 else 15)
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                cornerRadius = 20 * dp
                setColor(if (checked) c.selected else c.card)
                setStroke(px(if (checked) 2 else 1), if (checked) c.primary else c.border)
            }
            labelView.setTextColor(if (checked) c.onSelected else c.variant)
            valueView.setTextColor(if (checked) c.onSelected else c.text)
            detailView.setTextColor(if (checked) c.onSelected else c.variant)
            mark.checked = checked
        }
    }

    /** The 22 dp radio mark: a grey ring, or a thin primary ring around a gap and a primary dot. */
    private inner class RadioMark : View(this@GeniConflictActivity) {
        var checked = false
            set(value) {
                field = value
                invalidate()
            }
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width / 2f
            if (checked) {
                paint.color = c.primary
                canvas.drawCircle(cx, cy, r, paint)
                paint.color = c.card
                canvas.drawCircle(cx, cy, r - dp * 1.5f, paint)
                paint.color = c.primary
                canvas.drawCircle(cx, cy, r * 0.5f, paint)
            } else {
                paint.color = c.radio
                canvas.drawCircle(cx, cy, r - dp * 0.5f, paint)
                paint.color = c.card
                canvas.drawCircle(cx, cy, r - dp * 1.5f, paint)
            }
        }
    }

    /** The error of the last attempt, with the way on: try again when offline, or read the values again when they changed. */
    private fun addErrorBox() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(c.amber, 20)
            setPadding(px(14), px(12), px(14), px(12))
            visibility = View.GONE
            addView(text(14, 400, c.onAmber).apply { tag = "text" })
            addView(text(14, 700, c.onAmber).apply {
                tag = "action"
                setPadding(0, px(8), 0, px(8))
                minimumHeight = px(48)
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
            })
        }
        errorBox = box
        content.addView(box, params(topMargin = 14))
    }

    private fun bindError(state: GeniConflictModel.State) {
        val box = errorBox ?: return
        val error = state.error
        box.visibility = if (error == null) View.GONE else View.VISIBLE
        if (error == null) return
        box.findViewWithTag<TextView>("text").text =
            if (error.offline) getString(R.string.geni_offline) else getString(R.string.geni_conflict_failed, error.message)
        box.findViewWithTag<TextView>("action").apply {
            setText(if (error.offline) R.string.geni_conflict_retry else R.string.geni_conflict_reload)
            setOnClickListener { if (error.offline) model.retry() else model.reload() }
        }
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    // Helpers, as in the sync backlog screen

    private val dp get() = resources.displayMetrics.density
    private fun px(dp: Int) = (dp * this.dp).toInt()

    private fun shape(color: Int, radius: Int, oval: Boolean = false) = GradientDrawable().apply {
        setColor(color)
        if (oval) shape = GradientDrawable.OVAL else cornerRadius = radius * dp
    }

    private fun ripple(radius: Int = 0, oval: Boolean = false) =
        RippleDrawable(ColorStateList.valueOf((c.text and 0xFFFFFF) or 0x1F000000), null, shape(Color.BLACK, radius, oval))

    private fun TextView.weight(weight: Int) {
        typeface = app.familygem.geni.TreekinTypeface.typeface(context, weight)
    }

    private fun TextView.accessibilityHeading() {
        if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
    }

    private fun text(sp: Int, weight: Int = 400, color: Int = c.text) = TextView(this).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp.toFloat())
        setTextColor(color)
        weight(weight)
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun params(topMargin: Int = 0, side: Int = 0) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            this.topMargin = px(topMargin)
            marginStart = px(side)
            marginEnd = px(side)
        }

    private fun buttonParams(topMargin: Int) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(52)).apply { this.topMargin = px(topMargin) }

    /** A 52 dp pill: primary when [filled], else the tonal container. Counts as a Button for accessibility. */
    private fun button(label: Int, filled: Boolean, onClick: () -> Unit): TextView {
        val view = text(15, 650, if (filled) c.onPrimary else c.text).apply {
            setText(label)
            gravity = Gravity.CENTER
            minHeight = px(52)
            setPadding(px(12), 0, px(12), 0)
            background = shape(if (filled) c.primary else c.container, 26)
            foreground = RippleDrawable(ColorStateList.valueOf(((if (filled) c.onPrimary else c.text) and 0xFFFFFF) or 0x1F000000), null, shape(Color.BLACK, 26))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = Button::class.java.name
                }
            })
        }
        // The buttons that would resolve or reload are blocked while a submission runs
        if (view.hasOnClickListeners()) actionButtons += view
        return view
    }
}
