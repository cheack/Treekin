package app.familygem.geni.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.familygem.geni.Geni
import app.familygem.geni.R
import app.familygem.geni.api.GeniProfile
import app.familygem.geni.backlog.BacklogItem
import app.familygem.geni.backlog.BacklogOperation
import app.familygem.geni.backlog.BacklogSection
import app.familygem.geni.backlog.BacklogStatus
import app.familygem.geni.backlog.BacklogSummary
import app.familygem.geni.backlog.SyncBacklog
import app.familygem.geni.sync.DownloadKind
import app.familygem.geni.sync.QueueStatus
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Date
import timber.log.Timber

/**
 * What Treekin is sending to Geni, downloading, holding back and what needs the user, across every Geni tree.
 * Reads only what the device knows: opening it starts no sync and needs no network or login.
 * Failed changes are handled in the Geni account screen, conflicts in the Conflict screen.
 * Looks like the Sync backlog artboard of the design (a summary card, then attention cards, grouped waiting rows and download cards).
 */
class GeniSyncBacklogActivity : AppCompatActivity(), WallpaperPainted {

    private sealed interface UiState {
        data class Ready(val items: List<BacklogItem>, val names: Map<Pair<Int, String>, String>) : UiState
        data object Unreadable : UiState
    }

    /** The colors of the design, light and dark (the same sets as Home). */
    private class Colors(
        val background: Int, val text: Int, val variant: Int, val primary: Int, val card: Int, val container: Int,
        val summary: Int, val onSummary: Int, val onSummaryVariant: Int, val amber: Int, val onAmber: Int, val avatar: Int, val onAvatar: Int
    )

    private val light = Colors(0xFFF6F8F3.toInt(), 0xFF191D19.toInt(), 0xFF414941.toInt(), 0xFF2E6A3F.toInt(), Color.WHITE, 0xFFE8EEE4.toInt(),
        0xFF2E6A3F.toInt(), Color.WHITE, 0xFFDCEFE0.toInt(), 0xFFFFDDB0.toInt(), 0xFF2A1800.toInt(), 0xFFF4B860.toInt(), 0xFF2A1800.toInt())
    private val dark = Colors(0xFF101410.toInt(), 0xFFE1E4DD.toInt(), 0xFFC1C9BE.toInt(), 0xFF9CDDAA.toInt(), 0xFF1A211C.toInt(), 0xFF232B25.toInt(),
        0xFF14522C.toInt(), 0xFFE1E4DD.toInt(), 0xFFC7E3CD.toInt(), 0xFF5A3A00.toInt(), 0xFFFFDDB0.toInt(), 0xFF8A5A00.toInt(), 0xFFE1E4DD.toInt())
    private lateinit var c: Colors

    /** The roles of a wallpaper palette in this screen's colors (the brand sets above are the artboard's own values). */
    private fun colorsOf(p: TreekinPalette, dark: Boolean): Colors {
        val summary = if (dark) p.primaryContainer else p.primary
        val onSummary = if (dark) p.onPrimaryContainer else p.onPrimary
        return Colors(p.background, p.onBackground, p.onSurfaceVariant, p.primary, p.surface, p.container, summary, onSummary,
            blend(onSummary, summary, 0.15f), p.warningContainer, p.onWarningContainer, tileOn(p.warningContainer, p.onWarningContainer), p.onWarningContainer)
    }

    private lateinit var scroll: ScrollView
    private lateinit var list: LinearLayout
    private lateinit var loading: ProgressBar
    private lateinit var message: TextView
    private lateinit var summaryTitle: TextView
    private lateinit var summarySubtitle: TextView
    private lateinit var summaryCard: View
    private lateinit var attentionSection: Section
    private lateinit var waitingSection: Section
    private lateinit var downloadSection: Section
    private var offline = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBars.apply(this) // Same bars as App settings, in the first frame
        // The app's own palette (Geni Light or Geni Dark) decides, which is not always the system's night mode
        val night = TypedValue().let { value ->
            if (theme.resolveAttribute(R.attr.geni_background, value, true) && value.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT)
                ColorUtils.calculateLuminance(value.data) < 0.5
            else resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }
        c = TreekinPalette.current(this, night).let { p -> if (p.isBrand) (if (night) dark else light) else colorsOf(p, night) }
        setContentView(R.layout.geni_activity_sync_backlog)
        ReadableWidth.apply(findViewById(R.id.geni_backlog_list)) // A readable column on a tablet
        app.familygem.geni.TreekinTypeface.applyTo(findViewById(android.R.id.content))
        findViewById<View>(R.id.geni_backlog_root).setBackgroundColor(c.background)
        findViewById<TextView>(R.id.geni_backlog_title).apply {
            setTextColor(c.text)
            weight(700)
            accessibilityHeading()
        }
        findViewById<ImageButton>(R.id.geni_backlog_back).apply {
            background = ripple(oval = true)
            imageTintList = ColorStateList.valueOf(c.text)
            setOnClickListener { finish() }
        }
        scroll = findViewById(R.id.geni_backlog_scroll)
        list = findViewById(R.id.geni_backlog_list)
        loading = findViewById(R.id.geni_backlog_loading)
        loading.indeterminateTintList = ColorStateList.valueOf(c.primary)
        message = findViewById(R.id.geni_backlog_message)
        message.setTextColor(c.variant)
        list.showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
        list.dividerDrawable = gap(14)
        summaryCard = buildSummary()
        attentionSection = Section(R.string.geni_backlog_needs_attention, hint = R.string.geni_backlog_attention_hint, card = false)
        waitingSection = Section(R.string.geni_backlog_to_send, card = true)
        downloadSection = Section(R.string.geni_backlog_downloading, card = false)
        listOf(summaryCard, attentionSection.view, waitingSection.view, downloadSection.view).forEach { list.addView(it) }
        // Only observes: the work lives in the app's runners, so a rotation or a new visit shows it as it is
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(backlog(), offlineState(applicationContext)) { state, isOffline -> state to isOffline }.collect { (state, isOffline) ->
                    offline = isOffline
                    render(state)
                }
            }
        }
    }

    private fun backlog(): Flow<UiState> {
        val app = applicationContext
        val names = mutableMapOf<Pair<Int, String>, String>() // Kept while collecting: a name rarely changes during a download
        return flow {
            // Inside the flow, so a store that cannot be opened shows as unreadable
            val store = Geni.store(app)
            val queue = Geni.queueOrNull(app)
            val rows = combine(
                store.observeJobs(), queue?.status ?: MutableStateFlow(QueueStatus()), Geni.uploadWaits.waits, Geni.downloads.tasks
            ) { jobs, status, waits, downloads ->
                SyncBacklog.build(jobs, status, waits, downloads) { queue?.waitReason(it) }
            }
            emitAll(rows.map { items ->
                for (item in items) for (geniId in listOfNotNull(item.targetGeniId, (item.status as? BacklogStatus.Downloading)?.stage?.geniId)) {
                    val key = item.treeId to geniId
                    if (key !in names) profileName(item.treeId, geniId)?.let { names[key] = it }
                }
                UiState.Ready(items, names.toMap())
            })
        }.flowOn(Dispatchers.IO).catch<UiState> { e ->
            if (e is CancellationException) throw e
            Timber.tag("GeniSync").e(e, "Sync backlog not read")
            emit(UiState.Unreadable)
        }
    }

    /** The name of a cached profile, from its last loaded snapshot; null if not cached yet. */
    private suspend fun profileName(treeId: Int, geniId: String): String? = try {
        Geni.store(applicationContext).link(treeId, geniId)?.snapshot?.let { Gson().fromJson(it, GeniProfile::class.java) }?.let { profile ->
            profile.name?.takeIf { it.isNotBlank() }
                ?: listOfNotNull(profile.firstName, profile.lastName).joinToString(" ").takeIf { it.isNotBlank() }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null // The row shows without a name
    }

    private fun render(state: UiState) {
        loading.visibility = View.GONE
        if (state is UiState.Unreadable) return showMessage(getString(R.string.geni_backlog_unreadable))
        state as UiState.Ready
        val host = Geni.host
        // A deleted tree's rows go with it, also before its stored jobs are wiped
        val items = state.items.filter { host?.treeExists(it.treeId) != false && !Geni.isCleaning(it.treeId) }
        if (items.isEmpty()) return showMessage(getString(R.string.geni_backlog_empty))
        message.visibility = View.GONE
        scroll.visibility = View.VISIBLE
        bindSummary(BacklogSummary.of(items, offline))
        val focusedKey = focusedRowKey()
        // Views are kept by key and filled again in place: a progress update leaves the list and the focus as they are
        val data = RowData(state.names)
        fun rows(wanted: List<BacklogItem>) = wanted.map { item -> rowFor(item).also { it.bind(item, data, host?.treeTitle(item.treeId)) } }
        val attention = rows(items.filter { it.section == BacklogSection.NEEDS_ATTENTION })
        val waiting = rows(items.filter { it.section != BacklogSection.NEEDS_ATTENTION && it.status !is BacklogStatus.Downloading && it.status != BacklogStatus.QueuedDownload })
        val downloads = rows(items.filter { it.status is BacklogStatus.Downloading || it.status == BacklogStatus.QueuedDownload })
        waiting.forEachIndexed { index, row -> row.setLast(index == waiting.lastIndex) }
        val moved = attentionSection.show(attention) or waitingSection.show(waiting) or downloadSection.show(downloads)
        val keys = items.map { it.key }.toSet()
        rowViews.keys.retainAll(keys) // Finished work leaves
        // A row that moved to another section was detached: the keyboard focus goes back to it
        if (moved) focusedKey?.let { key -> rowViews[key]?.view?.takeIf { it.isFocusable && !it.hasFocus() }?.requestFocus() }
    }

    private val rowViews = mutableMapOf<String, Row>()

    /** The row of this item, kept while its key stays in the list; a new one when the item turns into another kind of row. */
    private fun rowFor(item: BacklogItem): Row {
        val kind = when {
            item.section == BacklogSection.NEEDS_ATTENTION -> RowKind.ATTENTION
            item.status is BacklogStatus.Downloading || item.status == BacklogStatus.QueuedDownload -> RowKind.DOWNLOAD
            else -> RowKind.WAITING
        }
        rowViews[item.key]?.takeIf { it.kind == kind }?.let { return it }
        return when (kind) {
            RowKind.ATTENTION -> AttentionRow(item.key)
            RowKind.WAITING -> WaitingRow(item.key)
            RowKind.DOWNLOAD -> DownloadRow(item.key)
        }.also { rowViews[item.key] = it }
    }

    /** Key of the row holding the keyboard focus, if any. */
    private fun focusedRowKey(): String? {
        var view: View? = list.findFocus()
        while (view != null && view !== list) {
            (view.tag as? String)?.let { return it }
            view = view.parent as? View
        }
        return null
    }

    private fun showMessage(text: String) {
        scroll.visibility = View.GONE
        message.visibility = View.VISIBLE
        message.text = text
    }

    private val dp get() = resources.displayMetrics.density
    private fun px(dp: Int) = (dp * this.dp).toInt()

    private fun gap(size: Int) = GradientDrawable().apply { setSize(1, px(size)) }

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

    private fun icon(drawable: Int, size: Int, tint: Int) = ImageView(this).apply {
        setImageResource(drawable)
        imageTintList = ColorStateList.valueOf(tint)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        layoutParams = LinearLayout.LayoutParams(px(size), px(size))
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun View.mathParent(height: Int = ViewGroup.LayoutParams.WRAP_CONTENT) =
        apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height) }

    // The green summary card

    private fun buildSummary(): View {
        summaryTitle = text(20, 750, c.onSummary)
        summarySubtitle = text(14, 400, c.onSummaryVariant)
        val tile = FrameLayout(this).apply {
            background = shape(Color.argb(41, 255, 255, 255), 20)
            addView(icon(R.drawable.geni_backlog_sync, 28, c.onSummary), FrameLayout.LayoutParams(px(28), px(28), Gravity.CENTER))
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = shape(c.summary, 28)
            setPadding(px(18), px(18), px(18), px(18))
            addView(tile, LinearLayout.LayoutParams(px(56), px(56)).apply { marginEnd = px(16) })
            addView(column().apply {
                addView(summaryTitle)
                addView(summarySubtitle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(4) })
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }.mathParent()
    }

    private fun bindSummary(s: BacklogSummary) {
        val title = when (s.headline) {
            BacklogSummary.Headline.WAITING -> resources.getQuantityString(R.plurals.geni_backlog_summary_waiting, s.waitingUploads, s.waitingUploads)
            BacklogSummary.Headline.SENDING -> resources.getQuantityString(R.plurals.geni_backlog_summary_sending, s.sending, s.sending)
            BacklogSummary.Headline.ATTENTION -> resources.getQuantityString(R.plurals.geni_backlog_summary_attention, s.attention, s.attention)
            BacklogSummary.Headline.DOWNLOADING -> getString(R.string.geni_backlog_summary_downloading)
            BacklogSummary.Headline.QUEUED -> resources.getQuantityString(R.plurals.geni_backlog_summary_queued, s.queuedDownloads, s.queuedDownloads)
            BacklogSummary.Headline.NONE -> getString(R.string.geni_backlog_title)
        }
        val parts = mutableListOf<String>()
        // Connectivity and the missing login are reported apart; the promise to send later only when nothing else holds the changes back
        if (s.offline) parts += getString(R.string.geni_backlog_summary_offline)
        if (s.needsLogin) parts += getString(R.string.geni_backlog_summary_sign_in)
        else if (s.offline && s.waitingUploads + s.sending > 0) parts += getString(R.string.geni_backlog_summary_offline_uploads)
        val h = s.headline
        if (s.sending > 0 && h == BacklogSummary.Headline.WAITING) parts += resources.getQuantityString(R.plurals.geni_backlog_summary_part_sending, s.sending, s.sending)
        if (s.attention > 0 && h != BacklogSummary.Headline.ATTENTION) parts += resources.getQuantityString(R.plurals.geni_backlog_summary_part_attention, s.attention, s.attention)
        if (s.activeDownloads > 0 && h != BacklogSummary.Headline.DOWNLOADING) parts += resources.getQuantityString(R.plurals.geni_backlog_summary_part_downloading, s.activeDownloads, s.activeDownloads)
        if (s.queuedDownloads > 0 && h != BacklogSummary.Headline.QUEUED) parts += resources.getQuantityString(R.plurals.geni_backlog_summary_part_queued, s.queuedDownloads, s.queuedDownloads)
        summaryTitle.text = title
        summarySubtitle.text = parts.joinToString(" · ")
        summarySubtitle.visibility = if (parts.isEmpty()) View.GONE else View.VISIBLE
    }

    /** A titled group of rows. A card section is one rounded surface with its rows inside; the others show one card per row. */
    private inner class Section(title: Int, hint: Int? = null, card: Boolean) {
        val body = LinearLayout(this@GeniSyncBacklogActivity).apply {
            orientation = LinearLayout.VERTICAL
            if (card) {
                background = shape(c.card, 28)
                setPadding(px(16), px(8), px(16), px(8))
            } else {
                showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
                dividerDrawable = gap(8)
            }
        }
        val view = column().apply {
            addView(text(16, 700).apply {
                setText(title)
                accessibilityHeading()
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = px(if (hint == null) 8 else 2) })
            if (hint != null) addView(text(13, 400, c.variant).apply { setText(hint) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = px(8) })
            addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            visibility = View.GONE
        }

        /** Shows these rows in this order; true if the children changed. */
        fun show(rows: List<Row>): Boolean {
            view.visibility = if (rows.isEmpty()) View.GONE else View.VISIBLE
            val wanted = rows.map { it.view }
            if (body.childCount == wanted.size && wanted.indices.all { body.getChildAt(it) === wanted[it] }) return false
            // A row that moved here may still sit in its old section
            wanted.forEach { (it.parent as? ViewGroup)?.removeView(it) }
            body.removeAllViews()
            wanted.forEach { body.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)) }
            return true
        }
    }

    private enum class RowKind { ATTENTION, WAITING, DOWNLOAD }

    private class RowData(val names: Map<Pair<Int, String>, String>)

    /** The views of one backlog row, kept while its key stays in the list. */
    private abstract inner class Row(val key: String, val kind: RowKind) {
        abstract val view: View
        abstract fun bind(item: BacklogItem, data: RowData, treeTitle: String?)
        open fun setLast(last: Boolean) {}

        fun targetOf(item: BacklogItem, data: RowData) = item.target ?: item.targetGeniId?.let { data.names[item.treeId to it] }
    }

    /** A failed change or a conflict: an amber card that opens the Geni account screen (retry, dismiss) or the Conflict screen. */
    private inner class AttentionRow(key: String) : Row(key, RowKind.ATTENTION) {
        private val initials = text(16, 700, c.onAvatar).apply { gravity = Gravity.CENTER }
        private val mark = icon(R.drawable.geni_attention, 24, c.onAvatar)
        private val name = text(16, 700, c.onAmber)
        private val reason = text(14, 400, c.onAmber)
        private val detail = text(13, 400, c.onAmber).apply { alpha = 0.8f }
        override val view = LinearLayout(this@GeniSyncBacklogActivity).apply {
            tag = key
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = shape(c.amber, 24)
            foreground = RippleDrawable(ColorStateList.valueOf((c.onAmber and 0xFFFFFF) or 0x1F000000), null, shape(Color.BLACK, 24))
            setPadding(px(16), px(14), px(16), px(14))
            minimumHeight = px(48)
            isClickable = true
            isFocusable = true
            addView(FrameLayout(context).apply {
                background = shape(c.avatar, 0, oval = true)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                addView(initials, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                addView(mark, FrameLayout.LayoutParams(px(24), px(24), Gravity.CENTER))
            }, LinearLayout.LayoutParams(px(44), px(44)).apply { marginEnd = px(14) })
            addView(column().apply {
                addView(name)
                addView(reason, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(2) })
                addView(detail, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(2) })
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(icon(R.drawable.geni_backlog_chevron, 20, c.onAmber), LinearLayout.LayoutParams(px(20), px(20)).apply { marginStart = px(14) })
        }

        override fun bind(item: BacklogItem, data: RowData, treeTitle: String?) {
            val target = targetOf(item, data)
            val operation = getString(operationLabel(item.operation))
            // A conflict opens its own screen; a failed change opens the account screen, where retry and dismiss live
            val jobId = if (item.status == BacklogStatus.Conflict) item.key.removePrefix("job:").toLongOrNull() else null
            view.setOnClickListener {
                startActivity(
                    if (jobId != null) GeniConflictActivity.intent(this@GeniSyncBacklogActivity, item.treeId, jobId, target)
                    else Intent(this@GeniSyncBacklogActivity, GeniLoginActivity::class.java)
                )
            }
            name.text = target ?: operation
            reason.text = listOfNotNull(reasonText(item.status), SyncErrorText.of(this@GeniSyncBacklogActivity, item.error)).joinToString("\n").ifEmpty { null }
            val line = listOfNotNull(operation.takeIf { target != null }, treeTitle).joinToString(" · ")
            detail.text = line
            detail.visibility = if (line.isEmpty()) View.GONE else View.VISIBLE
            val letters = target?.split(' ')?.mapNotNull { word -> word.firstOrNull { it.isLetterOrDigit() } }?.take(2)?.joinToString("")?.uppercase().orEmpty()
            initials.text = letters
            initials.visibility = if (letters.isEmpty()) View.GONE else View.VISIBLE
            mark.visibility = if (letters.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    /** One change on its way to Geni or held back, a row of the grouped card. */
    private inner class WaitingRow(key: String) : Row(key, RowKind.WAITING) {
        private val name = text(16, 600)
        private val operation = text(14, 400, c.variant)
        private val reason = text(13, 400, c.variant)
        private val label = text(13, 400, c.variant).apply {
            gravity = Gravity.END
            maxWidth = px(120)
        }
        private val divider = View(this@GeniSyncBacklogActivity).apply { setBackgroundColor(c.container) }
        override val view = LinearLayout(this@GeniSyncBacklogActivity).apply {
            tag = key
            orientation = LinearLayout.VERTICAL
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = px(64)
                setPadding(0, px(4), 0, px(4))
                addView(column().apply {
                    addView(name)
                    addView(operation, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(2) })
                    addView(reason, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(2) })
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = px(14) })
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(divider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxOf(1, px(1))).apply { bottomMargin = px(4) })
        }

        override fun setLast(last: Boolean) {
            divider.visibility = if (last) View.GONE else View.VISIBLE
        }

        override fun bind(item: BacklogItem, data: RowData, treeTitle: String?) {
            val target = targetOf(item, data)
            val operationText = getString(operationLabel(item.operation))
            name.text = target ?: operationText
            val line = listOfNotNull(operationText.takeIf { target != null }, treeTitle).joinToString(" · ")
            operation.text = line
            operation.visibility = if (line.isEmpty()) View.GONE else View.VISIBLE
            val why = reasonText(item.status)
            reason.text = why
            reason.visibility = if (why == null) View.GONE else View.VISIBLE
            label.text = labelText(item.status)
            val sending = item.status == BacklogStatus.Sending
            label.setTextColor(if (sending) c.primary else c.variant)
            label.weight(if (sending) 600 else 400)
        }
    }

    /** A download running or waiting for another of its tree: a card with a progress bar. */
    private inner class DownloadRow(key: String) : Row(key, RowKind.DOWNLOAD) {
        private val title = text(15, 600)
        private val count = text(15, 400, c.variant).apply { gravity = Gravity.END }
        private val detail = text(13, 400, c.variant)
        private val progress = ProgressBar(this@GeniSyncBacklogActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
            val track = shape(c.container, 4)
            val fill = ClipDrawable(shape(c.primary, 4), Gravity.START, ClipDrawable.HORIZONTAL)
            progressDrawable = LayerDrawable(arrayOf(track, fill)).apply {
                setId(0, android.R.id.background)
                setId(1, android.R.id.progress)
            }
            indeterminateTintList = ColorStateList.valueOf(c.primary)
            // An indeterminate bar of the horizontal style has its own padding: the track stays 8 dp tall
            setPadding(0, 0, 0, 0)
        }
        override val view = LinearLayout(this@GeniSyncBacklogActivity).apply {
            tag = key
            orientation = LinearLayout.VERTICAL
            background = shape(c.card, 28)
            setPadding(px(16), px(16), px(16), px(16))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(count, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = px(14) })
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(progress, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(8)).apply { topMargin = px(10) })
            addView(detail, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(10) })
        }

        override fun bind(item: BacklogItem, data: RowData, treeTitle: String?) {
            title.text = getString(operationLabel(item.operation))
            val status = item.status
            val parts = mutableListOf<String>()
            treeTitle?.let { parts += it }
            targetOf(item, data)?.let { parts += it }
            if (status is BacklogStatus.Downloading) {
                val stage = status.stage
                if (stage != null) {
                    parts += getString(operationLabel(BacklogOperation.of(stage.kind)))
                    stage.geniId?.let { data.names[item.treeId to it] }?.takeIf { stage.kind != DownloadKind.ROOT_LOAD }?.let { parts += it }
                }
                val stageTotal = stage?.total
                count.text = when {
                    item.total != null -> getString(R.string.geni_backlog_count_of, item.done ?: 0, item.total)
                    stageTotal != null && stageTotal > 0 -> getString(R.string.geni_backlog_count_of, stage.done, stageTotal)
                    item.done != null -> getString(R.string.geni_backlog_count_done, item.done)
                    else -> ""
                }
                progress.visibility = View.VISIBLE
                val total = item.total
                // A branch pass, a listing or a single file has no known size
                val known = total != null && total > 0
                if (progress.isIndeterminate != !known) progress.isIndeterminate = !known
                if (known) {
                    progress.max = total!!
                    progress.progress = item.done ?: 0
                }
            } else {
                count.text = getString(R.string.geni_backlog_label_queued)
                parts += getString(R.string.geni_backlog_queued_download)
                progress.visibility = View.GONE
            }
            count.visibility = if (count.text.isEmpty()) View.GONE else View.VISIBLE
            detail.text = parts.joinToString(" · ")
            detail.visibility = if (parts.isEmpty()) View.GONE else View.VISIBLE
        }
    }

    /** The short word at the end of a waiting row. */
    private fun labelText(status: BacklogStatus): String = when (status) {
        BacklogStatus.Sending -> getString(R.string.geni_backlog_label_sending)
        BacklogStatus.PhotosOff, BacklogStatus.CropHold, BacklogStatus.Verifying -> getString(R.string.geni_backlog_label_on_hold)
        BacklogStatus.NeedsLogin -> getString(R.string.geni_backlog_label_sign_in)
        is BacklogStatus.RetryAt -> getString(R.string.geni_backlog_label_retry_at, DateFormat.getTimeFormat(this).format(Date(status.atMillis)))
        else -> getString(R.string.geni_backlog_label_waiting)
    }

    /** The reason a change is held back or needs the user; null where the label says all. */
    private fun reasonText(status: BacklogStatus): String? = when (status) {
        BacklogStatus.Sending, BacklogStatus.Queued, is BacklogStatus.Downloading -> null
        BacklogStatus.QueuedDownload -> getString(R.string.geni_backlog_queued_download)
        BacklogStatus.PhotosOff -> getString(R.string.geni_backlog_photos_off)
        BacklogStatus.CropHold -> getString(R.string.geni_backlog_crop_hold)
        BacklogStatus.Verifying -> getString(R.string.geni_backlog_verifying)
        BacklogStatus.NeedsLogin -> getString(R.string.geni_backlog_needs_login)
        is BacklogStatus.RetryAt -> status.reason?.let { getString(R.string.geni_backlog_retry_at_reason, it) } ?: getString(R.string.geni_backlog_retry_at)
        BacklogStatus.Interrupted -> getString(R.string.geni_backlog_interrupted)
        BacklogStatus.Failed -> getString(R.string.geni_backlog_failed)
        BacklogStatus.FailedInterrupted -> getString(R.string.geni_backlog_failed_interrupted)
        BacklogStatus.Conflict -> getString(R.string.geni_backlog_conflict)
    }

    private fun operationLabel(operation: BacklogOperation) = when (operation) {
        BacklogOperation.UPDATE_PROFILE -> R.string.geni_backlog_op_update_profile
        BacklogOperation.UPDATE_RELATIONSHIP -> R.string.geni_backlog_op_update_relationship
        BacklogOperation.ADD_PERSON -> R.string.geni_backlog_op_add_person
        BacklogOperation.DELETE_PERSON -> R.string.geni_backlog_op_delete_person
        BacklogOperation.ADD_PHOTO -> R.string.geni_backlog_op_add_photo
        BacklogOperation.DELETE_PHOTO -> R.string.geni_backlog_op_delete_photo
        BacklogOperation.UPDATE_PHOTO -> R.string.geni_backlog_op_update_photo
        BacklogOperation.TAG_PHOTO -> R.string.geni_backlog_op_tag_photo
        BacklogOperation.UNTAG_PHOTO -> R.string.geni_backlog_op_untag_photo
        BacklogOperation.SET_MAIN_PHOTO -> R.string.geni_backlog_op_set_main_photo
        BacklogOperation.PREFETCH -> R.string.geni_backlog_op_prefetch
        BacklogOperation.KEEP_OFFLINE -> R.string.geni_backlog_op_keep_offline
        BacklogOperation.DAILY_REFRESH -> R.string.geni_backlog_op_daily_refresh
        BacklogOperation.PERSON_REFRESH -> R.string.geni_backlog_op_person_refresh
        BacklogOperation.ROOT_LOAD -> R.string.geni_backlog_op_root_load
        BacklogOperation.ALBUM_LIST -> R.string.geni_backlog_op_album_list
        BacklogOperation.ALBUM_DOWNLOAD -> R.string.geni_backlog_op_album_download
        BacklogOperation.PHOTO_DOWNLOAD -> R.string.geni_backlog_op_photo_download
        BacklogOperation.ADD_DOCUMENT -> R.string.geni_backlog_op_add_document
        BacklogOperation.DELETE_DOCUMENT -> R.string.geni_backlog_op_delete_document
        BacklogOperation.UPDATE_DOCUMENT -> R.string.geni_backlog_op_update_document
        BacklogOperation.TAG_DOCUMENT -> R.string.geni_backlog_op_tag_document
        BacklogOperation.UNTAG_DOCUMENT -> R.string.geni_backlog_op_untag_document
        BacklogOperation.DOCUMENT_LIST -> R.string.geni_backlog_op_document_list
        BacklogOperation.DOCUMENT_DOWNLOAD -> R.string.geni_backlog_op_document_download
        BacklogOperation.ADD_VIDEO -> R.string.geni_backlog_op_add_video
        BacklogOperation.DELETE_VIDEO -> R.string.geni_backlog_op_delete_video
        BacklogOperation.UPDATE_VIDEO -> R.string.geni_backlog_op_update_video
        BacklogOperation.TAG_VIDEO -> R.string.geni_backlog_op_tag_video
        BacklogOperation.UNTAG_VIDEO -> R.string.geni_backlog_op_untag_video
        BacklogOperation.VIDEO_LIST -> R.string.geni_backlog_op_video_list
        BacklogOperation.VIDEO_DOWNLOAD -> R.string.geni_backlog_op_video_download
    }
}
