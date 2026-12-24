package app.familygem.geni

import app.familygem.Global
import app.familygem.Settings
import app.familygem.util.TreeUtil
import app.familygem.geni.sync.LocalPerson
import app.familygem.geni.sync.LocalTree
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.commons.io.FileUtils
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.parser.JsonParser
import java.io.File

/** Tree host on top of FamilyGem's settings and JSON tree files. */
object AppTreeHost : TreeHost {

    private val mutex = Mutex()

    override suspend fun createTree(title: String, gedcom: Gedcom, onReserved: suspend (Int) -> Unit): Int = mutex.withLock {
        // The registration is read first: if it cannot be, the failure is retryable and no ID is taken
        val registered = withContext(Dispatchers.IO) { Geni.store(Global.context).trees().map { it.treeId }.toSet() }
        var reserved = 0 // Set on the main thread as soon as the tree is in the settings, so the release below always knows it
        try {
            // The limit is checked here, under the lock, before an ID is taken or anything is written
            val treeId = withContext(Dispatchers.Main) {
                // Only a Geni tree takes the slot: preserved standalone trees stay as they are and are never opened
                if (Global.settings.trees.any { it.id in registered }) throw TreeLimitException()
                // An ID whose Geni rows are still being deleted would see the new tree wiped by that cleanup;
                // one with files left on the device (a tree out of the settings) would see them overwritten
                val mediaRoot = Global.context.getExternalFilesDir(null)
                var id = Global.settings.max() + 1
                while (Geni.isCleaning(id) || hasLeftovers(id, mediaRoot)) id++
                // The tree must be in the settings before saveJson(), which updates its birthday notifications
                Global.settings.addTree(Settings.Tree(id, title, 0, 0, null, null, null, 0))
                Global.settings.save()
                reserved = id
                id
            }
            onReserved(treeId)
            gedcom.header = TreeUtil.createHeader("$treeId.json")
            gedcom.createIndexes()
            // saveJson reports a failed write to the user and returns false: without the file there is no tree, so release it
            if (!TreeUtil.saveJson(gedcom, treeId, false)) throw java.io.IOException("The tree file $treeId.json was not written")
            treeId
        } catch (e: Throwable) {
            // Released, whatever the reason (also a cancellation, even one that hit the return from the main thread):
            // a retry must find no tree that this attempt left behind
            if (reserved != 0) withContext(NonCancellable + Dispatchers.Main) { TreeUtil.deleteTree(reserved) }
            throw e
        }
    }

    /** Files of a tree that is not in the settings: the ID is not free. */
    private fun hasLeftovers(id: Int, mediaRoot: File?) = File(Global.context.filesDir, "$id.json").exists()
        || (mediaRoot != null && File(mediaRoot, id.toString()).exists()) // getExternalFilesDir(name) would create the folder it looks for

    override suspend fun <T> edit(treeId: Int, block: (Gedcom) -> T): T = edit(treeId, { true }, block)

    override suspend fun editIfChanged(treeId: Int, block: (Gedcom) -> Boolean): Boolean = edit(treeId, { it }, block)

    /** @param changed From the result of [block], whether there is anything to save */
    private suspend fun <T> edit(treeId: Int, changed: (T) -> Boolean, block: (Gedcom) -> T): T = mutex.withLock {
        if (!treeExists(treeId)) error("Tree $treeId does not exist")
        // Screens replace Global.gc on the main thread, so the open tree is picked there
        val (gedcom, result) = editOpened(treeId, block) ?: run {
            val copy = TreeUtil.openGedcomTemporarily(treeId, false) ?: error("Tree $treeId not readable")
            val copyResult = withContext(Dispatchers.Main) { block(copy) }
            // If the tree was opened meanwhile, the live copy gets the change instead (merges are repeatable)
            editOpened(treeId, block) ?: (copy to copyResult)
        }
        if (!changed(result)) return@withLock result
        val isOpen = withContext(Dispatchers.Main) { gedcom === Global.gc }
        if (isOpen) TreeUtil.markEdited() // The open tree changed in memory: a save that started earlier must not clear the unsaved flag
        if (isOpen && !Global.settings.autoSave) {
            Global.shouldSave = true // Like upstream: the user's unsaved edits are not written without the Save button
        } else {
            // On failure the old file is intact: an edit of the open tree stays in memory and offers Save (saveOpenTree turns the flag on),
            // an edit made on a copy is dropped and repeatable. Nothing below runs, so no metadata assumes the edit landed
            val saved = withContext(Dispatchers.IO) {
                if (isOpen) TreeUtil.saveOpenTree(gedcom, treeId, false) else TreeUtil.saveJson(gedcom, treeId, false)
            }
            if (!saved) throw java.io.IOException("Tree $treeId could not be saved")
        }
        withContext(Dispatchers.Main) {
            Global.settings.getTree(treeId)?.let { TreeUtil.refreshData(gedcom, it) }
        }
        result
    }

    override suspend fun savesEdits(treeId: Int): Boolean = withContext(Dispatchers.Main) {
        Global.settings.autoSave || Global.gc == null || Global.settings.openTree != treeId
    }

    override suspend fun <T> readOpen(treeId: Int, block: (Gedcom) -> T): T? = withContext(Dispatchers.Main) {
        Global.gc?.takeIf { Global.settings.openTree == treeId }?.let(block)
    }

    /** Runs the block on the open tree if it is [treeId], on the main thread. */
    private suspend fun <T> editOpened(treeId: Int, block: (Gedcom) -> T): Pair<Gedcom, T>? = withContext(Dispatchers.Main) {
        Global.gc?.takeIf { Global.settings.openTree == treeId }?.let { it to block(it) }
    }

    /** Reads the JSON file directly: TreeUtil.readJson toasts errors and may create a notifier, and nothing here may touch Global.gc. */
    override suspend fun savedPerson(treeId: Int, gedcomId: String): LocalPerson? = withContext(Dispatchers.IO) {
        readSavedGedcom(treeId).people.orEmpty().firstOrNull { it.id == gedcomId }?.let { LocalTree.capturePerson(it) }
    }

    override suspend fun savedTree(treeId: Int): LocalTree = withContext(Dispatchers.IO) {
        LocalTree.captureSaved { readSavedGedcom(treeId) }
    }

    private fun readSavedGedcom(treeId: Int): Gedcom {
        val text = FileUtils.readFileToString(File(Global.context.filesDir, "$treeId.json"), "UTF-8")
        return JsonParser().fromJson(text) ?: error("Tree $treeId not readable")
    }

    override fun treeTitle(treeId: Int): String? = Global.settings.getTree(treeId)?.title

    override fun treeExists(treeId: Int) = treeOf(treeId) != null

    override fun rootOf(treeId: Int): String? = treeOf(treeId)?.root

    /**
     * The tree's settings, read from any thread: the list is copied as an array, not iterated, so a tree the main thread adds or removes
     * meanwhile cannot throw a ConcurrentModificationException here.
     */
    private fun treeOf(treeId: Int): app.familygem.Settings.Tree? =
        Global.settings.trees?.toTypedArray()?.firstOrNull { it?.id == treeId }

    override suspend fun setRoot(treeId: Int, personId: String) = withContext(Dispatchers.Main) {
        Global.settings.getTree(treeId)?.let {
            it.root = personId
            Global.settings.save()
        }
        Unit
    }

    override fun schedulePrefetch(treeId: Int, startGeniId: String, depth: Int) =
        GeniPrefetch.enqueue(Global.context, treeId, startGeniId, depth)

    override fun mediaDir(treeId: Int): File {
        val dir = Global.context.getExternalFilesDir(treeId.toString()) ?: error("No external storage")
        dir.mkdirs()
        return dir
    }

    /** Holds the edit lock, so no edit of the tree being replaced lands in the new one; the tree already open is kept as it is. */
    override suspend fun openTree(activity: android.app.Activity, treeId: Int): Boolean = mutex.withLock {
        // Only a Geni tree opens, whoever asks (Home, a notification, a link)
        if (!withContext(Dispatchers.IO) { GeniGlue.isEligible(treeId) }) return@withLock false
        val alreadyOpen = withContext(Dispatchers.Main) { Global.gc != null && Global.settings.openTree == treeId }
        // As the trees list does: files are read off the main thread
        val opened = alreadyOpen || withContext(Dispatchers.IO) { TreeUtil.openGedcom(treeId, true) }
        if (opened) withContext(Dispatchers.Main) {
            activity.startActivity(app.familygem.geni.home.HomeFragment.intent(activity))
        }
        opened
    }

    override fun refreshScreens() {
        Global.edited = true
    }

    override fun showMain(activity: android.app.Activity, target: MainTarget) = app.familygem.geni.home.AccountActions.showMain(activity, target)

    override fun setBirthdayReminders(activity: android.app.Activity, on: Boolean) = app.familygem.geni.home.AccountActions.setBirthdayReminders(activity, on)

    override fun languageName(activity: android.app.Activity) = app.familygem.geni.home.AccountActions.languageName(activity)

    override fun dateText(gedcom: String) = app.familygem.geni.profile.ProfileOverviewModel.dateText(gedcom)

    override fun chooseLanguage(activity: android.app.Activity) = app.familygem.geni.home.AccountActions.chooseLanguage(activity)

    override fun openAbout(activity: android.app.Activity) = app.familygem.geni.home.AccountActions.openAbout(activity)

    override fun openSettings(activity: android.app.Activity) = app.familygem.geni.home.AccountActions.openSettings(activity)

    override fun reminder(activity: android.app.Activity) = app.familygem.geni.home.AccountActions.reminder(activity)

    override fun chooseReminderTime(activity: android.app.Activity, onChanged: () -> Unit) =
        app.familygem.geni.home.AccountActions.chooseReminderTime(activity, onChanged)

    override fun allowReminders(activity: android.app.Activity) = app.familygem.geni.home.AccountActions.allowReminders(activity)

    override fun chooseAppearance(activity: android.app.Activity, mode: AppearanceMode) = GeniAppearance.choose(activity, mode)

    override fun availableExports() = app.familygem.geni.home.AccountActions.availableExports()

    override fun export(activity: androidx.appcompat.app.AppCompatActivity, export: TreeExport) =
        app.familygem.geni.home.AccountActions.export(activity, export)
}
