package app.familygem.geni.home

import android.app.Activity
import android.app.AlarmManager
import android.app.Application
import android.app.Dialog
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateFormat
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.getSystemService
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.familygem.AboutActivity
import app.familygem.GeniReminderTime
import app.familygem.Global
import app.familygem.Notifier
import app.familygem.constant.Choice
import app.familygem.geni.MainTarget
import app.familygem.geni.Reminder
import app.familygem.geni.TreeExport
import app.familygem.main.BaseFragment
import app.familygem.main.DiagramFragment
import app.familygem.main.MainActivity
import org.joda.time.LocalTime
import org.joda.time.format.DateTimeFormat
import java.lang.ref.WeakReference

/**
 * What the Account screen (in :geni) asks of the app: the main screens, the app settings, the birthday reminder time,
 * and the exports of the open tree. Reuses the existing flows; the only state kept here is which main screens are alive.
 */
object AccountActions {

    private val mains = ArrayList<WeakReference<MainActivity>>()

    /** The target to show once a main screen exists (set when none was alive), and the PDF export waiting for the diagram. */
    private var pendingTarget: MainTarget? = null
    private var pendingPdf = false
    private var pendingFresh = false
    private var pdfTarget: WeakReference<DiagramFragment>? = null

    /** Called by the appearance lifecycle callbacks, which see every activity. */
    fun created(activity: Activity) {
        if (activity !is MainActivity) return
        mains.removeAll { it.get() == null }
        mains.add(WeakReference(activity))
    }

    /** A main screen that comes to the front shows the screen asked for: only now may it change its fragments (it saved its state while covered). */
    fun resumed(activity: Activity) {
        if (activity !is MainActivity || activity !== liveMain()) return
        val target = pendingTarget ?: return
        pendingTarget = null
        show(activity, target, pendingFresh)
    }

    fun destroyed(activity: Activity) {
        mains.removeAll { it.get() == null || it.get() === activity }
    }

    /** The newest main screen that shows the tree itself, not a picker of a person, media, note... */
    private fun liveMain(): MainActivity? = mains.asReversed().mapNotNull { it.get() }.firstOrNull { main ->
        !main.isFinishing && !main.isDestroyed &&
            listOf(Choice.PERSON, Choice.MEDIA, Choice.NOTE, Choice.SOURCE, Choice.REPOSITORY).none { main.intent.getBooleanExtra(it, false) }
    }

    fun showMain(from: Activity, target: MainTarget, fresh: Boolean = false): Boolean {
        if (Global.gc == null) return false
        if (!fresh) pendingPdf = false // Going somewhere else cancels a PDF that was asked for
        pendingTarget = target
        pendingFresh = fresh
        // The screen shows it when it resumes. An existing main screen comes back to the front instead of a new one being stacked
        if (liveMain() != null) from.startActivity(Intent(from, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        else from.startActivity(HomeFragment.intent(from))
        from.finish()
        return true
    }

    /** As the drawer does: a screen already in the back stack comes to the front, so none is stacked twice. */
    private fun show(main: MainActivity, target: MainTarget, fresh: Boolean) {
        val fragmentClass: Class<out BaseFragment> = when (target) {
            MainTarget.HOME -> HomeFragment::class.java
            MainTarget.TREE -> DiagramFragment::class.java
            MainTarget.PEOPLE -> app.familygem.geni.people.PeopleFragment::class.java
        }
        if (!fresh && fragmentClass.isInstance(main.frontFragment)) return
        val existing = if (fresh) null else main.pageOf(fragmentClass)
        if (existing != null) main.showFragment(existing)
        else {
            val fragment = fragmentClass.getDeclaredConstructor().newInstance()
            // The PDF belongs to this diagram only
            if (pendingPdf && fragment is DiagramFragment) pdfTarget = WeakReference(fragment)
            main.showFragment(fragment, replace = fresh)
        }
    }

    fun openAbout(activity: Activity) = activity.startActivity(Intent(activity, AboutActivity::class.java))

    fun openSettings(activity: Activity) = activity.startActivity(Intent(activity, app.familygem.SettingsActivity::class.java))

    // Language: the list of locales_config, as the old settings page offers it

    private class Language(val code: String?, val percent: Int)

    private fun languages(activity: Activity): List<Language> {
        val list = arrayListOf(Language(null, 0)) // System language first
        val parser = activity.resources.getXml(app.familygem.R.xml.locales_config)
        while (parser.eventType != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && parser.name == "locale")
                list.add(Language(parser.getAttributeValue(0), parser.getAttributeValue(null, "percent")?.toInt() ?: 100))
            parser.next()
        }
        return list
    }

    private fun label(activity: Activity, language: Language): String {
        val code = language.code ?: return systemLanguage(activity)
        val locale = java.util.Locale.forLanguageTag(code)
        val name = locale.getDisplayLanguage(locale).replaceFirstChar { it.uppercase() }
        return if (language.percent in 1..99) "$name (${language.percent}%)" else name
    }

    /** "System language" in the device's language, not the app's: a wrongly chosen language can still be undone. */
    private fun systemLanguage(activity: Activity): String {
        val supported = languages(activity).mapNotNull { it.code }.toTypedArray()
        val device = androidx.core.app.LocaleManagerCompat.getSystemLocales(Global.context).getFirstMatch(supported)
            ?: return activity.getString(app.familygem.R.string.system_language)
        val configuration = android.content.res.Configuration(activity.resources.configuration).apply { setLocale(device) }
        return activity.createConfigurationContext(configuration).getText(app.familygem.R.string.system_language).toString()
    }

    fun languageName(activity: Activity): String {
        val first = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales()[0]
        val actual = first?.let { locale -> languages(activity).drop(1).firstOrNull { locale.toString().startsWith(it.code!!.replace('-', '_')) } }
        return label(activity, actual ?: languages(activity)[0])
    }

    fun chooseLanguage(activity: Activity) {
        val all = languages(activity).sortedWith(compareBy({ it.code != null }, { label(activity, it) }))
        val actual = all.indexOfFirst { label(activity, it) == languageName(activity) }
        androidx.appcompat.app.AlertDialog.Builder(activity)
            .setSingleChoiceItems(all.map { label(activity, it) }.toTypedArray(), actual) { dialog, item ->
                androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(androidx.core.os.LocaleListCompat.forLanguageTags(all[item].code ?: ""))
                // Updates the app's global context for this session only, as the settings page does
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) activity.window.decorView.postDelayed({
                    Global.context = androidx.core.content.ContextCompat.getContextForLanguage(activity.applicationContext)
                }, 50)
                dialog.dismiss()
            }.show()
    }

    // Birthday reminders (the flow of SettingsActivity: saved time, picker, exact alarms permission)

    private fun exactAlarmsGranted(activity: Activity) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || activity.getSystemService<AlarmManager>()!!.canScheduleExactAlarms()

    fun reminder(activity: Activity): Reminder {
        val time = LocalTime.parse(GeniReminderTime.value).toString(DateTimeFormat.shortTime()).replace("^0".toRegex(), "")
        return Reminder(time, !exactAlarmsGranted(activity))
    }

    /** Saves the choice first (the Notifier reads it), then cancels every tree's alarms or plans them again. */
    fun setBirthdayReminders(activity: Activity, on: Boolean) {
        app.familygem.geni.GeniSettings.setBirthdayReminders(activity, on)
        if (on) Notifier(activity, null, 0, Notifier.What.UPDATE)
        else for (tree in Global.settings.trees) Notifier(activity, null, tree.id, Notifier.What.DELETE)
    }

    fun chooseReminderTime(activity: Activity, onChanged: () -> Unit): Dialog {
        val time = GeniReminderTime.value.split(":")
        val dialog = TimePickerDialog(activity, { _, hour, minute ->
            // Hours come in 24 hour format, also for an AM/PM picker
            GeniReminderTime.value = LocalTime(hour, minute).toString(DateTimeFormat.forPattern("HH:mm")) // Notifier will save settings
            Notifier(activity, null, 0, Notifier.What.UPDATE)
            onChanged()
        }, time[0].toInt(), time[1].toInt(), DateFormat.is24HourFormat(activity))
        dialog.show()
        return dialog
    }

    /** The exact alarm page of the system settings, as the app settings button opens it. */
    fun allowReminders(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) activity.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
    }

    // Exports of the open tree

    /** The diagram as a PDF, when it has people. */
    fun availableExports(): List<TreeExport> {
        val treeId = Global.settings.openTree
        if (Global.gc == null || treeId <= 0 || Global.settings.getTree(treeId) == null) return emptyList()
        return buildList {
            if (Global.gc.people.isNotEmpty()) add(TreeExport.PDF)
        }
    }

    fun export(activity: AppCompatActivity, export: TreeExport) {
        if (export !in availableExports()) return
        when (export) {
            TreeExport.PDF -> {
                // The PDF is drawn from the diagram on screen: a new diagram is shown and exports itself once drawn
                pendingPdf = true
                // From the Account page the main screen is the caller itself: it shows the diagram (showMain would finish it)
                if (activity is MainActivity) show(activity, MainTarget.TREE, fresh = true)
                else if (!showMain(activity, MainTarget.TREE, fresh = true)) pendingPdf = false
            }
        }
    }

    /** Called by the diagram when it finished drawing: runs the PDF export asked for by the Account screen. */
    @JvmStatic
    fun diagramDrawn(fragment: DiagramFragment) {
        if (!pendingPdf || pdfTarget?.get() !== fragment) return
        pendingPdf = false
        pdfTarget = null
        // The user moved on while the diagram was drawing: no save dialog over another page
        if (!fragment.isResumed) return
        fragment.generatePdf()
        backToAccountAfterSaving(fragment)
    }

    /** The PDF was asked for on Account: once the save dialog closes (saved or cancelled), the user is taken back there, not left on the Tree. */
    private fun backToAccountAfterSaving(fragment: DiagramFragment) {
        val main = fragment.activity as? MainActivity ?: return
        val back = ExportReturn(System.currentTimeMillis())
        main.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onPause(owner: LifecycleOwner) = back.paused(System.currentTimeMillis())

            override fun onResume(owner: LifecycleOwner) {
                val toAccount = back.resumed(diagramInFront = main.frontFragment === fragment)
                if (back.done) owner.lifecycle.removeObserver(this)
                if (toAccount) MainTabs.show(main, MainTab.ACCOUNT)
            }

            override fun onDestroy(owner: LifecycleOwner) = owner.lifecycle.removeObserver(this)
        })
    }
}
