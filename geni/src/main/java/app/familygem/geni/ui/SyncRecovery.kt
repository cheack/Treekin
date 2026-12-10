package app.familygem.geni.ui

import android.content.Context
import android.content.Intent
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import app.familygem.geni.Geni
import app.familygem.geni.R
import app.familygem.geni.report.ReportOffer
import app.familygem.geni.sync.logKey
import app.familygem.geni.sync.JobKind
import app.familygem.geni.sync.JobState
import app.familygem.geni.sync.SyncQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The uploads that need the user: the counts, the dialog that retries or dismisses the failed ones, and the choice of a conflict to
 * resolve. Shared by the sign-in screen and the Account page; [done] runs after anything that changes the counts.
 */
internal object SyncRecovery {

    class Counts(val pending: Int, val failed: Int, val conflicts: Int)

    suspend fun counts(context: Context): Counts {
        val jobs = Geni.store(context.applicationContext).allJobs()
        return Counts(jobs.count { it.state == JobState.PENDING || it.state == JobState.SENDING }, jobs.count { it.state == JobState.FAILED },
            jobs.count { it.state == JobState.CONFLICT })
    }

    /** Lists the failed changes with Geni's reason; they can be retried or dismissed together. */
    fun showFailed(activity: AppCompatActivity, scope: CoroutineScope, done: () -> Unit) {
        scope.launch {
            val failed = Geni.store(activity.applicationContext).allJobs().filter { it.state == JobState.FAILED }
            if (failed.isEmpty()) return@launch done()
            val text = failed.joinToString("\n\n") { "${it.label}\n${SyncErrorText.of(activity, it.error).orEmpty()}" }
            AlertDialog.Builder(activity)
                .setTitle(R.string.geni_failed_title)
                .setMessage(text)
                .setPositiveButton(R.string.geni_retry_all) { _, _ ->
                    val ids = failed.map { it.id }.toSet() // Only the jobs shown here, also after confirmation
                    if (failed.any { it.kind == JobKind.ADD_CHILD || it.kind == JobKind.ADD_PARTNER || it.kind == JobKind.ADD_PHOTO || it.kind == JobKind.ADD_DOCUMENT || it.kind == JobKind.ADD_VIDEO })
                        confirmRetryAdds(activity, scope, ids, done)
                    else retryAll(activity, scope, ids, done)
                }
                .setNegativeButton(R.string.geni_dismiss_all) { _, _ -> queueAction(activity, scope, done) { dismissFailed(failed.map { it.id }.toSet()) } }
                // Close is Back or a tap outside; the third button sends a report. Labels hold names: only kinds, keys and Geni's errors go
                .setNeutralButton(R.string.geni_report_send) { _, _ ->
                    ReportOffer.show(activity, failed.joinToString("\n") { "Failed ${it.kind} ${logKey(it.key)}: ${it.error.orEmpty()}" })
                }
                .show()
        }
    }

    /** Lets the user pick one of the jobs stopped by a conflict, then [open]s the Conflict screen for it. */
    fun chooseConflict(activity: AppCompatActivity, scope: CoroutineScope, open: (Intent) -> Unit, done: () -> Unit) {
        scope.launch {
            val conflicts = Geni.store(activity.applicationContext).allJobs().filter { it.state == JobState.CONFLICT }
            fun show(index: Int) = conflicts[index].let { open(GeniConflictActivity.intent(activity, it.treeId, it.id, it.label)) }
            when (conflicts.size) {
                0 -> done()
                1 -> show(0)
                else -> AlertDialog.Builder(activity)
                    .setItems(conflicts.map { it.label }.toTypedArray()) { _, which -> show(which) }
                    .show()
            }
        }
    }

    private fun confirmRetryAdds(activity: AppCompatActivity, scope: CoroutineScope, ids: Set<Long>, done: () -> Unit) {
        AlertDialog.Builder(activity)
            .setMessage(R.string.geni_retry_adds_warning)
            .setPositiveButton(R.string.geni_retry_anyway) { _, _ -> retryAll(activity, scope, ids, done) }
            .setNegativeButton(R.string.geni_close, null)
            .show()
    }

    private fun retryAll(activity: AppCompatActivity, scope: CoroutineScope, ids: Set<Long>, done: () -> Unit) = queueAction(activity, scope, done) {
        retryFailed(ids)
        Geni.resumeUploads?.invoke()
    }

    private fun queueAction(activity: AppCompatActivity, scope: CoroutineScope, done: () -> Unit, action: suspend SyncQueue.() -> Unit) {
        scope.launch {
            Geni.queue(activity.applicationContext).action()
            done()
        }
    }
}
