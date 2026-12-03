package app.familygem.geni.ui

import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import app.familygem.geni.AppearanceMode
import app.familygem.geni.MainTarget
import app.familygem.geni.R
import app.familygem.geni.Reminder
import app.familygem.geni.backlog.BacklogSummary

/** The colors of the Account artboard, from a Treekin palette ([TreekinPalette.current]: the brand's or the wallpaper's). */
internal class AccountColors(
    val background: Int, val text: Int, val variant: Int, val primary: Int, val onPrimary: Int, val container: Int, val card: Int,
    val accent: Int, val error: Int, val onError: Int, val outline: Int, val navigation: Int
) {
    companion object {
        fun of(p: TreekinPalette) = AccountColors(p.background, p.onBackground, p.onSurfaceVariant, p.primary, p.onPrimary, p.container, p.surface,
            p.primaryContainer, p.error, p.onError, p.outlineStrong, p.navigation)
        val LIGHT = of(TreekinPalette.LIGHT)
        val DARK = of(TreekinPalette.DARK)
    }
}

/** What the signed-in Account screen asks of its activity. */
internal interface AccountCallbacks {
    fun onSync()
    fun onPhotos(on: Boolean)
    fun onAppearance(mode: AppearanceMode)
    fun onWallpaperColors(on: Boolean)
    fun onReminders()
    fun onRemindersOn(on: Boolean)
    fun onExport()
    fun onDailyRefresh(on: Boolean)
    fun onLanguage()
    fun onNetwork()
    fun onPrivacy()
    fun onTerms()
    fun onAbout()
    fun onAppSettings()
    fun onLogout()
    fun onNavigate(target: MainTarget)
}

/**
 * The signed-in presentation of the Geni screen, built from the Settings ("Account") artboard: title, account card,
 * sync card, appearance and settings card, legal card, Log out, and the bottom bar with Account selected.
 * The settings scroll; the bar stays. Sizes are the artboard's CSS px read as dp.
 */
internal class GeniAccountView(
    private val activity: AppCompatActivity,
    private val c: AccountColors,
    private val callbacks: AccountCallbacks,
    /** Puts a menu button before the title when set. */
    private val onMenu: (() -> Unit)? = null
) {

    private val density = activity.resources.displayMetrics.density

    private fun px(dp: Int) = (dp * density).toInt()

    /** Scroll area and bar. */
    val root = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

    /** Where the activity keeps its status line, progress and recovery buttons while signed in. */
    val stateSlot = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

    private val content = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPaddingRelative(px(16), px(24), px(16), px(16))
    }
    private val nav = LinearLayout(activity)
    private val avatar = text(20, 700, c.text).apply { gravity = Gravity.CENTER }
    private val accountName = text(17, 700, c.text)
    private val accountNote = text(14, 400, c.variant)
    private val syncNote = text(14, 400, c.variant)
    private val syncBadge = text(12, 700, c.onError).apply { gravity = Gravity.CENTER; visibility = View.GONE }
    private val photosSwitch = TreekinSwitch(activity, c)
    private val refreshSwitch = TreekinSwitch(activity, c)
    private var refreshOn = true
    private var syncOnMobile = false
    private val networkNote = text(14, 400, c.variant)
    private val refreshNote = text(14, 400, c.variant)
    private val languageNote = text(14, 400, c.variant)
    private val reminderSwitch = TreekinSwitch(activity, c)
    private val reminderNote = text(14, 400, c.variant)
    private val exportNote = text(14, 400, c.variant)
    private val modeButtons = LinkedHashMap<AppearanceMode, TextView>()
    private val wallpaperSwitch = TreekinSwitch(activity, c)

    /** The settings scroll. */
    val scroll = ScrollView(activity)

    /** The wallpaper colors row, null below Android 12 (where it is not offered). */
    var wallpaperRow: View? = null
        private set

    /** The Log out button. */
    val logout = text(15, 650, c.error).apply {
        gravity = Gravity.CENTER_VERTICAL
        minHeight = px(44)
        setPaddingRelative(px(12), 0, px(12), 0)
        setText(R.string.geni_logout)
        background = ripple(null, 22)
        isClickable = true
        isFocusable = true
        contentDescription = null
        setOnClickListener { callbacks.onLogout() }
    }

    init {
        scroll.apply { id = R.id.geni_account_scroll; isFillViewport = false; clipToPadding = false }
        scroll.addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(nav, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.setBackgroundColor(c.background)

        val title = text(34, 750, c.text).apply {
            setText(R.string.geni_account_title)
            letterSpacing = -0.0147f // -0.5 px at 34 px, as the artboard
            if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
        }
        if (onMenu == null) content.addView(title)
        else content.addView(LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(menuButton(onMenu), LinearLayout.LayoutParams(px(48), px(48)).apply { marginStart = -px(12); marginEnd = px(4) })
            addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        })
        content.addView(accountCard(), gap())
        content.addView(stateSlot, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)) // Empty (no height) unless there is a status to show
        content.addView(syncCard(), gap())
        content.addView(settingsCard(), gap())
        content.addView(legalCard(), gap())
        content.addView(logout, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = px(14)
            gravity = Gravity.START
        })
        buildNav()
    }

    /** The drawer button of the main screen's Account tab: a 48 dp target whose 24 dp icon lines up with the column's start. */
    private fun menuButton(click: () -> Unit) = ImageView(activity).apply {
        setImageResource(R.drawable.geni_menu)
        imageTintList = ColorStateList.valueOf(c.text)
        scaleType = ImageView.ScaleType.CENTER
        background = ripple(null, 24)
        contentDescription = activity.getString(R.string.geni_open_menu)
        isClickable = true
        isFocusable = true
        setOnClickListener { click() }
    }

    /** 14 dp between the blocks of the column (the artboard's gap). */
    private fun gap() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(14) }

    // Cards

    private fun accountCard(): View {
        val tile = FrameLayout(activity).apply {
            background = shape(c.accent, 20)
            addView(avatar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val texts = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(accountName)
            addView(accountNote, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(2) })
        }
        return LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(px(16), px(16), px(16), px(16))
            background = shape(c.card, 28)
            addView(tile, LinearLayout.LayoutParams(px(56), px(56)))
            addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = px(14) })
        }
    }

    private fun card() = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        // No side padding: rows run edge to edge and carry their own, so a pressed row is highlighted across the whole card
        setPaddingRelative(0, px(4), 0, px(4))
        background = shape(c.card, 28)
        clipToOutline = true
    }

    private fun divider() = View(activity).apply {
        setBackgroundColor(c.container)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxOf(1, px(1))).apply { marginStart = px(16); marginEnd = px(16) }
    }

    private fun syncCard(): View {
        val card = card()
        val sync = row(R.drawable.geni_backlog_sync, activity.getString(R.string.geni_account_sync), syncNote, trailing = syncBadge) { callbacks.onSync() }
        card.addView(sync)
        card.addView(divider())
        val photos = row(R.drawable.geni_account_mail, activity.getString(R.string.geni_upload_photos), text(14, 400, c.variant).apply { setText(R.string.geni_account_photos_note) },
            trailing = photosSwitch) { photosSwitch.toggle() }
        asSwitchRow(photos, photosSwitch)
        photosSwitch.setOnCheckedChangeListener { _, on -> callbacks.onPhotos(on) }
        card.addView(photos)
        card.addView(divider())
        val refresh = row(R.drawable.geni_account_download, activity.getString(R.string.geni_account_refresh), refreshNote, trailing = refreshSwitch) { refreshSwitch.toggle() }
        asSwitchRow(refresh, refreshSwitch)
        refreshSwitch.setOnCheckedChangeListener { _, on ->
            refreshOn = on
            showRefreshNote()
            callbacks.onDailyRefresh(on)
        }
        card.addView(refresh)
        card.addView(divider())
        card.addView(row(R.drawable.geni_account_wifi, activity.getString(R.string.geni_account_network), networkNote, trailing = null) { callbacks.onNetwork() })
        return card
    }

    private fun settingsCard(): View {
        val card = card()
        card.addView(appearanceBlock())
        card.addView(divider())
        // Dynamic colors exist from Android 12; older devices have nothing to switch
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val wallpaper = row(null, activity.getString(R.string.geni_account_wallpaper),
                text(14, 400, c.variant).apply { setText(R.string.geni_account_wallpaper_note) }, trailing = wallpaperSwitch) { wallpaperSwitch.toggle() }
            wallpaper.id = R.id.geni_account_wallpaper
            wallpaperRow = wallpaper
            asSwitchRow(wallpaper, wallpaperSwitch)
            wallpaperSwitch.setOnCheckedChangeListener { _, on -> callbacks.onWallpaperColors(on) }
            card.addView(wallpaper)
            card.addView(divider())
        }
        reminderSwitch.isClickable = true // Unlike the other switches, it is tapped itself: the row around it opens the time picker
        reminderSwitch.isFocusable = true
        reminderSwitch.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        reminderSwitch.contentDescription = activity.getString(R.string.geni_account_reminders)
        reminderSwitch.setOnCheckedChangeListener { _, on -> callbacks.onRemindersOn(on) }
        card.addView(row(null, activity.getString(R.string.geni_account_reminders), reminderNote, trailing = reminderSwitch) { callbacks.onReminders() })
        card.addView(divider())
        card.addView(row(null, activity.getString(R.string.geni_account_export), exportNote, trailing = null) { callbacks.onExport() })
        card.addView(divider())
        card.addView(row(null, activity.getString(R.string.geni_account_language), languageNote, trailing = null) { callbacks.onLanguage() })
        card.addView(divider())
        card.addView(row(null, activity.getString(R.string.geni_account_app_settings),
            text(14, 400, c.variant).apply { setText(R.string.geni_account_app_settings_note) }, trailing = null) { callbacks.onAppSettings() })
        return card
    }

    private fun appearanceBlock(): View {
        val label = text(16, 600, c.text).apply { setText(R.string.geni_appearance) }
        val segments = LinearLayout(activity).apply {
            setPaddingRelative(px(4), px(4), px(4), px(4))
            background = shape(c.container, 24)
        }
        for (mode in AppearanceMode.entries) {
            val button = text(15, 400, c.variant).apply {
                gravity = Gravity.CENTER
                minHeight = px(40)
                background = shape(c.primary, 20)
                text = activity.getString(if (mode == AppearanceMode.GENI_DARK) R.string.geni_appearance_dark else R.string.geni_appearance_light)
                isClickable = true
                isFocusable = true
                setPaddingRelative(px(8), 0, px(8), 0)
                setOnClickListener { chooseAppearance(mode) }
                ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
                    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.className = "android.widget.RadioButton"
                        info.isCheckable = true
                        info.isChecked = host.isSelected
                    }
                })
            }
            modeButtons[mode] = button
            segments.addView(button, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(px(16), px(14), px(16), px(14))
            addView(label)
            addView(segments, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(10) })
        }
    }

    private fun legalCard(): View {
        val disclaimer = text(13, 400, c.variant).apply {
            setText(R.string.geni_about_disclaimer)
            setLineSpacing(0f, 1.24f)
        }
        val links = FlowRow(activity, px(16))
        fun link(label: Int, open: () -> Unit) = text(14, 400, c.primary).apply {
            setText(label)
            paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
            gravity = Gravity.CENTER_VERTICAL
            minHeight = px(48)
            isClickable = true
            isFocusable = true
            background = ripple(null, 8)
            setOnClickListener { open() }
        }
        links.addView(link(R.string.geni_privacy_policy) { callbacks.onPrivacy() })
        links.addView(link(R.string.geni_terms) { callbacks.onTerms() })
        links.addView(link(R.string.geni_account_about) { callbacks.onAbout() })
        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(px(16), px(14), px(16), px(14))
            background = shape(c.container, 28)
            addView(disclaimer)
            addView(links, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(4) })
        }
    }

    // Bottom bar

    private fun buildNav() {
        nav.setBackgroundColor(c.navigation)
        nav.setPaddingRelative(px(8), px(12), px(8), px(16))
        nav.contentDescription = activity.getString(R.string.geni_account_main_bar)
        data class Tab(val target: MainTarget?, val icon: Int, val label: Int)
        for (tab in listOf(
            Tab(MainTarget.HOME, R.drawable.geni_nav_home, R.string.geni_home), Tab(MainTarget.TREE, R.drawable.geni_nav_tree, R.string.geni_home_nav_tree),
            Tab(MainTarget.PEOPLE, R.drawable.geni_nav_people, R.string.geni_home_nav_people), Tab(null, R.drawable.geni_nav_account, R.string.geni_home_nav_account)
        )) {
            val selected = tab.target == null
            val icon = ImageView(activity).apply {
                setImageResource(tab.icon)
                imageTintList = ColorStateList.valueOf(if (selected) c.text else c.variant)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            val pill = FrameLayout(activity).apply {
                if (selected) background = shape(c.accent, 16)
                addView(icon, FrameLayout.LayoutParams(px(22), px(22), Gravity.CENTER))
            }
            val label = text(12, if (selected) 700 else 500, if (selected) c.text else c.variant).apply {
                setText(tab.label)
                gravity = Gravity.CENTER
            }
            val item = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                isClickable = true
                isFocusable = true
                isSelected = selected
                background = ripple(null, 16)
                addView(pill, LinearLayout.LayoutParams(px(64), px(32)))
                addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(4) })
                ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
                    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.className = "android.widget.Button"
                        info.isSelected = selected
                    }
                })
                if (tab.target != null) setOnClickListener { callbacks.onNavigate(tab.target) }
            }
            nav.addView(item, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    /** The system bars are the bar's own padding, so its color reaches the screen edge; the left and right ones pad the whole screen. */
    fun applyBottomInset(bottom: Int) {
        nav.setPaddingRelative(px(8), px(12), px(8), px(16) + bottom)
    }

    // Binding

    fun bindProfile(name: String?, profiles: Int) {
        val shown = name?.takeIf { it.isNotBlank() } ?: activity.getString(R.string.geni_menu_account)
        accountName.text = shown
        avatar.text = initialsOf(name.orEmpty()) ?: "" // The same initials as every other portrait; none for an unknown name
        accountNote.text = if (profiles > 0) activity.getString(R.string.geni_account_signed_in_profiles,
            activity.resources.getQuantityString(R.plurals.geni_account_profiles, profiles, profiles)) else activity.getString(R.string.geni_account_signed_in)
    }

    fun bindSync(summary: BacklogSummary?) {
        val waiting = (summary?.waitingUploads ?: 0) + (summary?.sending ?: 0)
        val attention = summary?.attention ?: 0
        val parts = mutableListOf<String>()
        if (waiting > 0) parts += activity.resources.getQuantityString(R.plurals.geni_account_sync_waiting, waiting, waiting)
        if (attention > 0) parts += activity.resources.getQuantityString(R.plurals.geni_account_sync_attention, attention, attention)
        if (summary != null && summary.activeDownloads + summary.queuedDownloads > 0) parts += activity.getString(R.string.geni_account_sync_downloading)
        syncNote.text = if (parts.isEmpty()) activity.getString(R.string.geni_account_sync_idle) else parts.joinToString(" · ")
        syncBadge.visibility = if (attention > 0) View.VISIBLE else View.GONE
        syncBadge.text = attention.toString()
        syncBadge.contentDescription = activity.getString(R.string.geni_account_sync_badge, attention)
    }

    fun bindPhotos(on: Boolean) {
        photosSwitch.setCheckedSilently(on)
    }

    fun bindWallpaperColors(on: Boolean) {
        wallpaperSwitch.setCheckedSilently(on)
    }

    fun bindDailyRefresh(on: Boolean, mobile: Boolean) {
        refreshSwitch.setCheckedSilently(on)
        refreshOn = on
        syncOnMobile = mobile
        showRefreshNote()
        networkNote.setText(if (mobile) R.string.geni_account_network_any else R.string.geni_account_network_wifi)
    }

    private fun showRefreshNote() {
        refreshNote.setText(when {
            !refreshOn -> R.string.geni_account_refresh_off
            syncOnMobile -> R.string.geni_account_refresh_note_any
            else -> R.string.geni_account_refresh_note
        })
    }

    fun bindLanguage(name: String?) {
        languageNote.text = name.orEmpty()
    }

    fun bindAppearance(mode: AppearanceMode) {
        for ((key, button) in modeButtons) {
            val on = key == mode
            button.isSelected = on
            (button.background as GradientDrawable).alpha = if (on) 255 else 0
            button.setTextColor(if (on) c.onPrimary else c.variant)
            weight(button, if (on) 650 else 400)
        }
    }

    /**
     * The chosen segment fills in and the old one fades out (150 ms, none when animations are off), then the choice is applied:
     * applying it rebuilds the screen, which would cut the transition short.
     */
    private fun chooseAppearance(mode: AppearanceMode) {
        if (modeButtons[mode]?.isSelected == true) return
        val animator = android.animation.ValueAnimator.ofFloat(0f, 1f).apply { duration = 150 }
        val evaluator = android.animation.ArgbEvaluator()
        animator.addUpdateListener { a ->
            val t = a.animatedFraction
            for ((key, button) in modeButtons) {
                val on = key == mode
                val wasOn = button.isSelected
                if (!on && !wasOn) continue
                val progress = if (on) t else 1 - t
                (button.background as GradientDrawable).alpha = (progress * 255).toInt()
                button.setTextColor(evaluator.evaluate(progress, c.variant, c.onPrimary) as Int)
            }
        }
        animator.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                bindAppearance(mode)
                callbacks.onAppearance(mode)
            }
        })
        animator.start()
    }

    fun bindReminder(reminder: Reminder?, on: Boolean) {
        reminderSwitch.setCheckedSilently(on)
        reminderNote.text = when {
            reminder == null -> ""
            !on -> activity.getString(R.string.geni_account_refresh_off)
            reminder.needsPermission -> activity.getString(R.string.geni_account_reminders_permission, reminder.time)
            else -> reminder.time
        }
    }

    fun bindExport(available: Int) {
        exportNote.text = activity.getString(when (available) {
            0 -> R.string.geni_account_export_none
            1 -> R.string.geni_account_export_pdf_only
            else -> R.string.geni_account_export_all
        })
    }

    // Building blocks

    private fun asSwitchRow(row: View, switch: CompoundButton) {
        ViewCompat.setAccessibilityDelegate(row, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = "android.widget.Switch"
                info.isCheckable = true
                info.isChecked = switch.isChecked
            }
        })
    }

    /** A row of a card: optional icon, title and subtitle, optional trailing view; at least 64 dp high. */
    private fun row(icon: Int?, title: String, subtitle: TextView, trailing: View?, onClick: (() -> Unit)?): View {
        val texts = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(16, 600, c.text).apply { text = title })
            addView(subtitle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(2) })
        }
        return LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = px(64)
            setPaddingRelative(px(16), 0, px(16), 0)
            if (icon != null) addView(ImageView(activity).apply {
                setImageResource(icon)
                imageTintList = ColorStateList.valueOf(c.text)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(px(22), px(22)).apply { marginEnd = px(14) })
            addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (trailing != null) marginEnd = px(14) })
            if (trailing is TreekinSwitch) addView(trailing, LinearLayout.LayoutParams(px(52), px(32)))
            else if (trailing != null) addView(trailing, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(24)).apply { })
            if (onClick != null) {
                isClickable = true
                isFocusable = true
                foreground = ripple(null, 16)
                setOnClickListener { onClick() }
            }
            if (trailing === syncBadge) {
                syncBadge.minWidth = px(24)
                syncBadge.setPaddingRelative(px(6), 0, px(6), 0)
                syncBadge.background = shape(c.error, 12)
                syncBadge.setTextColor(c.onError)
            }
        }
    }

    /** Leaves the bottom bar to the host (the main screen draws its own). */
    fun hideBar() {
        nav.visibility = View.GONE
    }

    /** A tonal action button of this screen (48 dp, full width), for the host's own actions under the account card. */
    fun actionButton(onClick: () -> Unit): TextView = text(15, 500, c.text).apply {
        gravity = Gravity.CENTER
        minHeight = px(48)
        setPaddingRelative(px(16), px(8), px(16), px(8))
        background = ripple(shape(c.container, 24), 24)
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    /** A line of quiet text under the account card (a status). */
    fun statusText(): TextView = text(14, 400, c.text).apply { setPaddingRelative(px(4), px(8), px(4), px(4)) }

    private fun text(size: Int, weight: Int, color: Int) = TextView(activity).apply {
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, size.toFloat())
        setTextColor(color)
        includeFontPadding = false // The artboard's line boxes have no extra font padding
        weight(this, weight)
    }

    private fun weight(view: TextView, weight: Int) {
        view.typeface = app.familygem.geni.TreekinTypeface.typeface(view.context, weight)
    }

    private fun shape(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius * density
    }

    private fun ripple(base: android.graphics.drawable.Drawable?, radius: Int) =
        RippleDrawable(ColorStateList.valueOf((c.text and 0xFFFFFF) or 0x1F000000), base, shape(Color.BLACK, radius))
}

/**
 * The switch of the design: a 52 x 32 dp track. On: filled with the primary color and a 24 dp thumb at the end.
 * Off: a 2 dp outline and a 16 dp thumb at the start. Drawn here because the platform switch cannot change its thumb size.
 */
internal class TreekinSwitch(context: android.content.Context, private val c: AccountColors) : CompoundButton(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density
    private var silent = false

    /** 0 for off, 1 for on; moves between them in 150 ms (instantly when animations are off or the switch is not shown yet). */
    private var progress = 0f
    private var animator: android.animation.ValueAnimator? = null

    private fun moveTo(target: Float, animate: Boolean) {
        animator?.cancel()
        if (!animate || !isAttachedToWindow) {
            progress = target
            invalidate()
            return
        }
        animator = android.animation.ValueAnimator.ofFloat(progress, target).apply {
            duration = 150
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    init {
        isClickable = false // The row around it takes the taps
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        buttonDrawable = null
    }

    /** Sets the state without telling the listener. */
    fun setCheckedSilently(on: Boolean) {
        silent = true
        isChecked = on
        silent = false
        moveTo(if (on) 1f else 0f, animate = false)
    }

    override fun setChecked(checked: Boolean) {
        val changed = checked != isChecked
        super.setChecked(checked)
        if (changed && !silent) moveTo(if (checked) 1f else 0f, animate = true)
    }

    override fun setOnCheckedChangeListener(listener: OnCheckedChangeListener?) {
        super.setOnCheckedChangeListener(listener?.let { l -> OnCheckedChangeListener { b, on -> if (!silent) l.onCheckedChanged(b, on) } })
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension((52 * d).toInt(), (32 * d).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        // The filled track fades in as the outline fades out; the thumb grows from 8 to 12 dp and moves to the end
        paint.style = Paint.Style.FILL
        paint.color = c.primary
        paint.alpha = (progress * 255).toInt()
        canvas.drawRoundRect(RectF(0f, 0f, w, h), h / 2, h / 2, paint)
        val stroke = 2 * d
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.color = c.outline
        paint.alpha = ((1 - progress) * 255).toInt()
        val inset = stroke / 2
        canvas.drawRoundRect(RectF(inset, inset, w - inset, h - inset), h / 2 - inset, h / 2 - inset, paint)
        val offX = 6 * d + 8 * d
        val onX = w - 4 * d - 12 * d
        val x = offX + (onX - offX) * progress
        paint.style = Paint.Style.FILL
        paint.color = android.animation.ArgbEvaluator().evaluate(progress, c.outline, c.onPrimary) as Int
        canvas.drawCircle(if (rtl) w - x else x, h / 2, (8 + 4 * progress) * d, paint)
    }
}

/** Children side by side with a gap, moving to the next line when the row is full (large text, narrow phones). */
internal class FlowRow(context: android.content.Context, private val gap: Int) : ViewGroup(context) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val maxWidth = MeasureSpec.getSize(widthMeasureSpec)
        var x = 0
        var lineHeight = 0
        var height = 0
        var widest = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.visibility == GONE) continue
            child.measure(MeasureSpec.makeMeasureSpec(maxWidth, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED)
            if (x > 0 && x + child.measuredWidth > maxWidth) {
                height += lineHeight
                x = 0
                lineHeight = 0
            }
            x += child.measuredWidth + gap
            lineHeight = maxOf(lineHeight, child.measuredHeight)
            widest = maxOf(widest, x - gap)
        }
        height += lineHeight
        setMeasuredDimension(resolveSize(widest, widthMeasureSpec), resolveSize(height, heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val width = r - l
        var x = 0
        var y = 0
        var lineHeight = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.visibility == GONE) continue
            if (x > 0 && x + child.measuredWidth > width) {
                y += lineHeight
                x = 0
                lineHeight = 0
            }
            val left = if (rtl) width - x - child.measuredWidth else x
            child.layout(left, y, left + child.measuredWidth, y + child.measuredHeight)
            x += child.measuredWidth + gap
            lineHeight = maxOf(lineHeight, child.measuredHeight)
        }
    }
}
