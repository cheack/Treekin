package app.familygem.geni

import app.familygem.geni.sync.LocalPerson
import app.familygem.geni.sync.LocalTree
import org.folg.gedcom.model.Gedcom
import java.io.File

/** What :geni needs from the app to read and write FamilyGem trees (implemented in the app module). */
interface TreeHost {

    /**
     * Creates a FamilyGem tree with the given content (the host adds the header) and returns its ID.
     * The host allows one tree: with a tree already there it throws [TreeLimitException] before it allocates an ID.
     * [onReserved] runs with the new ID once the tree is registered and before its content is written;
     * if it or the write fails, the host removes the tree again, so no half-made tree stays behind.
     */
    suspend fun createTree(title: String, gedcom: Gedcom, onReserved: suspend (treeId: Int) -> Unit = {}): Int

    /**
     * Runs [block] on a tree and saves it once.
     * The opened tree is edited in memory on the main thread; any other tree is read and written back.
     * Calls are serialized.
     */
    suspend fun <T> edit(treeId: Int, block: (Gedcom) -> T): T

    /** Like [edit] for a change that often turns out to be none: [block] tells if it changed the tree, which is not saved otherwise. */
    suspend fun editIfChanged(treeId: Int, block: (Gedcom) -> Boolean): Boolean = edit(treeId, block)

    /**
     * False while [edit] of the tree only changes memory, waiting for the user's Save (the tree is open and Auto Save is off):
     * the user may still discard it, so a change whose links cannot be redone (a removal, a move) waits.
     */
    suspend fun savesEdits(treeId: Int): Boolean = true

    /** Runs [block] on the tree if it is open (in memory, nothing saved); null if it is not open. Cheap: no file is read. */
    suspend fun <T> readOpen(treeId: Int, block: (Gedcom) -> T): T? = null

    /**
     * A person as the tree is saved on disk (not the unsaved edits of an open tree), or null if the tree has no such person.
     * Read-only, with no screen or tree side effects. Throws if the saved tree cannot be read (e.g. during a write).
     */
    suspend fun savedPerson(treeId: Int, gedcomId: String): LocalPerson?

    /** The upload projection of the tree on disk, independent of any unsaved changes in the open tree. */
    suspend fun savedTree(treeId: Int): LocalTree

    /** Title of the tree as the trees list shows it, null if unknown. Read it on the main thread. */
    fun treeTitle(treeId: Int): String? = null

    /** True if the FamilyGem tree still exists (the user may have deleted it). */
    fun treeExists(treeId: Int): Boolean

    /** The root person of the tree, null until [setRoot]. It is set last in the tree's setup, so it also tells a finished setup from an interrupted one. */
    fun rootOf(treeId: Int): String?

    /** Sets the root person of the tree, the one the diagram starts from. */
    suspend fun setRoot(treeId: Int, personId: String)

    /** Starts loading the relatives of a profile in background, up to [depth] relationship steps. */
    fun schedulePrefetch(treeId: Int, startGeniId: String, depth: Int)

    /** Media folder of the tree (created if missing): files named in `OBJE.FILE` live here. */
    fun mediaDir(treeId: Int): File

    /**
     * Opens the tree and shows its diagram, as when the user taps it in the trees list (an already open tree keeps its unsaved edits).
     * @return false if the tree could not be read
     */
    suspend fun openTree(activity: android.app.Activity, treeId: Int): Boolean

    /** Tells the open screens that the tree changed. */
    fun refreshScreens()

    // What the Account screen needs from the app's own settings and screens. Defaults do nothing, for hosts of tests.

    /**
     * Shows a main screen of the app (Home, Tree or People) and leaves [activity], which sits on top of it,
     * so no second copy of the main screen is stacked. Returns false if there is nothing to show (no tree is open).
     */
    fun showMain(activity: android.app.Activity, target: MainTarget): Boolean = false

    /** The name of the language the app uses now (or "System language"), null if the app has no choice. */
    fun languageName(activity: android.app.Activity): String? = null

    /** A GEDCOM date written out in the app's language ("between 1959 and about 1961"), null when it cannot be read. */
    fun dateText(gedcom: String): String? = null

    /** Shows the list of languages; the app restarts its screens in the chosen one. */
    fun chooseLanguage(activity: android.app.Activity) {}

    /** Opens the About screen of the app. */
    fun openAbout(activity: android.app.Activity) {}

    /** Opens the app's settings (auto save, advanced tools, local backup...). */
    fun openSettings(activity: android.app.Activity) {}

    /** The birthday reminder time and whether the system still has to allow exact alarms, null if the app has none. */
    fun reminder(activity: android.app.Activity): Reminder? = null

    /** Shows the time picker of the birthday reminders (null if the app has none); [onChanged] runs after a new time was saved. */
    fun chooseReminderTime(activity: android.app.Activity, onChanged: () -> Unit): android.app.Dialog? = null

    /** Switches the birthday notifications on or off: off cancels every alarm, on plans them again. */
    fun setBirthdayReminders(activity: android.app.Activity, on: Boolean) {}

    /** Saves [mode] and applies it to every screen of the app at once. */
    fun chooseAppearance(activity: android.app.Activity, mode: AppearanceMode) {}

    /** Opens the system page that allows exact alarms, which the birthday reminders need. */
    fun allowReminders(activity: android.app.Activity) {}

    /** The exports of the open tree that can run now; empty when no tree is open. */
    fun availableExports(): List<TreeExport> = emptyList()

    /** Runs one of [availableExports] on the open tree, with the app's own flow (saving first, asking where to save, reporting). */
    fun export(activity: androidx.appcompat.app.AppCompatActivity, export: TreeExport) {}
}

/** A main screen of the app that the Account screen can go to. */
enum class MainTarget { HOME, TREE, PEOPLE }

/** The birthday reminder: [time] as the user reads it (for example "12:00"), [needsPermission] while exact alarms are not allowed. */
data class Reminder(val time: String, val needsPermission: Boolean)

/** An export of the open tree: the diagram as a PDF. */
enum class TreeExport { PDF }

/** The app keeps one tree and it already has it. */
class TreeLimitException : IllegalStateException("Treekin keeps one tree: delete it before making another")
