package app.familygem.geni

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.widget.TextView
import androidx.annotation.AttrRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import app.familygem.geni.home.AccountActions
import app.familygem.geni.ui.theme.TreekinThemeMode
import java.util.WeakHashMap

/**
 * The appearance of the app (Light, Dark): night mode, palette overlay and live switching.
 * Light and Dark each fix the palette and the night mode.
 */
object GeniAppearance {

    /** The appearance each live activity was created with: tells which ones are stale after a change. */
    private val applied = WeakHashMap<Activity, AppearanceMode>()

    /**
     * The wallpaper colors option the themed Compose screens of an activity were built with (see [wallpaperShown]). Only these activities
     * become stale when the option changes: the others (Account, the upstream screens) keep the brand colors and are not rebuilt.
     */
    private val wallpaper = WeakHashMap<Activity, Boolean>()

    /** Records that [activity] now shows a themed Compose screen built with the wallpaper colors option [on]. */
    fun wallpaperShown(activity: Activity, on: Boolean) {
        wallpaper[activity] = on
    }

    /** Applies the stored night mode and the palette to every activity before it inflates its views. */
    fun install(app: Application) {
        AppCompatDelegate.setDefaultNightMode(themeMode(app).nightMode)
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) = apply(activity)

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                AccountActions.created(activity)
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) apply(activity) // No "pre created" callback before Android 10
            }

            override fun onActivityResumed(activity: Activity) {
                // A screen being rebuilt must not change fragments any more: its posted menu work would reach a detached fragment.
                // The new instance resumes in turn and takes the pending Account target
                if (!recreateIfStale(activity)) AccountActions.resumed(activity)
            }
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {
                applied.remove(activity)
                wallpaper.remove(activity)
                AccountActions.destroyed(activity)
            }
        })
    }

    /** Light, Dark or System from the stored preference: Compose and the Views both follow this one reading (the retired `original` is System). */
    private fun themeMode(context: Context) = TreekinThemeMode.fromStored(GeniSettings.storedAppearance(context))

    private fun apply(activity: Activity) {
        val mode = GeniSettings.appearance(activity)
        applied[activity] = mode
        val night = (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val dark = themeMode(activity).isDark(night)
        activity.theme.applyStyle(if (dark) R.style.Geni_Palette_Dark else R.style.Geni_Palette_Light, true)
    }

    /**
     * An activity left behind in the back stack while the user changed the appearance is rebuilt when it comes back; one whose Compose
     * screens show the wallpaper colors option too when that changed, since they read it only when they are built.
     */
    private fun recreateIfStale(activity: Activity): Boolean {
        val created = applied[activity] ?: return false
        val wallpaperStale = wallpaper[activity]?.let { it != GeniSettings.wallpaperColors(activity) } == true
        if ((created == GeniSettings.appearance(activity) && !wallpaperStale) || activity.isFinishing || activity.isDestroyed) return false
        activity.recreate()
        return true
    }

    /**
     * Saves [mode] and applies it at once. A night mode change makes AppCompat rebuild the started activities;
     * the palette alone does not, so the current one is rebuilt here, and the others when they resume.
     */
    fun choose(activity: Activity, mode: AppearanceMode) {
        if (mode.stored == GeniSettings.storedAppearance(activity)) return // Not the resolved mode: a stored `original` still has to be replaced
        GeniSettings.setAppearance(activity, mode)
        AppCompatDelegate.setDefaultNightMode(themeMode(activity).nightMode)
        activity.window.decorView.post { recreateIfStale(activity) }
    }

    /** The name of [mode] as the settings and the Account screen show it. */
    fun label(context: Context, mode: AppearanceMode): String = context.getString(
        when (mode) {
            AppearanceMode.GENI_LIGHT -> R.string.geni_appearance_light
            AppearanceMode.GENI_DARK -> R.string.geni_appearance_dark
        }
    )

    /** Makes [view] the Appearance row of the settings: shows the current choice and opens the picker. */
    fun bindPicker(activity: Activity, view: TextView) {
        val modes = AppearanceMode.entries
        val actual = GeniSettings.appearance(activity)
        view.text = activity.getString(R.string.geni_appearance) + ": " + label(activity, actual)
        view.isFocusable = true // reachable with a keyboard or a switch
        view.setOnClickListener {
            AlertDialog.Builder(activity)
                .setTitle(R.string.geni_appearance)
                .setSingleChoiceItems(modes.map { label(activity, it) }.toTypedArray(), modes.indexOf(actual)) { dialog, item ->
                    dialog.dismiss()
                    choose(activity, modes[item])
                }.show()
        }
    }

    /** The color of a palette attribute in the theme of [context]. */
    fun color(context: Context, @AttrRes attr: Int): Int {
        val value = TypedValue()
        context.theme.resolveAttribute(attr, value, true)
        return value.data
    }

    val text get() = R.attr.geni_text
    val textGray get() = R.attr.geni_textGray
    val accent get() = R.attr.geni_accent
    val surface get() = R.attr.geni_surface
    val primary get() = R.attr.geni_primary
    val primaryLight get() = R.attr.geni_primaryLight
    val accentLight get() = R.attr.geni_accentLight
}
