package app.familygem.geni.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import app.familygem.BackupViewModel
import app.familygem.Exporter
import app.familygem.Global
import app.familygem.geni.GeniGlue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.joda.time.LocalDateTime
import org.joda.time.format.DateTimeFormat
import app.familygem.geni.R as GR
import timber.log.Timber

/**
 * Local backup in one step: Settings opens the system folder picker, and the tree is saved there as a ZIP (tree, settings and media),
 * named as the automatic backups are (`12_20261209_183000.zip`). The folder is remembered: the picker opens there next time, and
 * automatic backups, if they are on, go there too. Must be created while the activity is created (it registers the picker).
 */
class LocalBackup(private val activity: AppCompatActivity) {

    private val picker = activity.registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) save(uri) }

    /** Opens the folder picker, at the last folder chosen. */
    fun start() {
        val last = Global.settings.backupUri.takeIf { it != BackupViewModel.NO_URI }?.let(Uri::parse)
        try {
            picker.launch(last)
        } catch (e: android.content.ActivityNotFoundException) {
            toast(activity.getString(GR.string.geni_backup_no_picker))
        }
    }

    private fun save(folderUri: Uri) {
        val context = activity.applicationContext
        // Kept for the next picker and for the automatic backups; a provider that refuses a lasting permission still gets this backup
        try {
            context.contentResolver.takePersistableUriPermission(folderUri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            Global.settings.backupUri = folderUri.toString()
            Global.settings.save()
        } catch (e: SecurityException) {
            Timber.tag(TAG).w(e, "No lasting permission on the backup folder")
        }
        toast(activity.getString(GR.string.geni_backup_saving))
        activity.lifecycleScope.launch {
            val failure = withContext(Dispatchers.IO) { write(folderUri) }
            toast(if (failure == null) activity.getString(GR.string.geni_backup_saved) else activity.getString(GR.string.geni_backup_failed, failure))
        }
    }

    /** Writes a ZIP of every Geni tree into the folder; null on success, else the reason. */
    private suspend fun write(folderUri: Uri): String? {
        val context = activity.applicationContext
        val trees = GeniGlue.eligibleTrees().filter { it.grade < 20 } // As the old backup page: not a received tree
        if (trees.isEmpty()) return activity.getString(GR.string.geni_backup_no_tree)
        return try {
            val folder = DocumentFile.fromTreeUri(context, folderUri) ?: return activity.getString(GR.string.geni_backup_no_folder)
            val date = LocalDateTime.now().toString(DateTimeFormat.forPattern("yyyyMMdd_HHmmss"))
            for (tree in trees) {
                val exporter = Exporter(context)
                if (!exporter.openTreeStrict(tree.id)) return exporter.errorMessage ?: "?"
                val file = folder.createFile("application/zip", "${tree.id}_$date.zip") ?: return activity.getString(GR.string.geni_backup_no_folder)
                if (!exporter.exportZipBackup(null, -1, file.uri)) {
                    file.delete()
                    return exporter.errorMessage ?: "?"
                }
            }
            null
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Backup failed")
            e.localizedMessage ?: e.javaClass.simpleName
        }
    }

    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()

    private companion object {
        const val TAG = "LocalBackup"
    }
}
