package app.familygem.geni.people

import app.familygem.geni.backlog.BacklogStatus
import app.familygem.geni.backlog.SyncBacklog
import app.familygem.geni.sync.DownloadTask
import app.familygem.geni.sync.JobKind
import app.familygem.geni.sync.JobWait
import app.familygem.geni.sync.QueueStatus
import app.familygem.geni.sync.TreeWait
import app.familygem.geni.sync.UploadJob

/** What the sync says about one person of the open tree. The order is the priority when several jobs touch the same person. */
enum class PersonSync { WAITING, FAILED, CONFLICT }

object PeopleSync {

    /**
     * The sync state of each person that a stored upload job names, by GEDCOM ID. Jobs about a photo, document or video
     * of a person count for the person; a profile update names the person by Geni ID, resolved with [gedcomIdOf].
     * Jobs of other trees, dismissed jobs and jobs about no person (relationships) say nothing.
     */
    fun states(
        treeId: Int,
        jobs: List<UploadJob>,
        queue: QueueStatus,
        waits: Map<Int, TreeWait>,
        waitReason: (UploadJob) -> JobWait?,
        gedcomIdOf: (String) -> String?
    ): Map<String, PersonSync> {
        val mine = jobs.filter { it.treeId == treeId }
        val statuses = SyncBacklog.build(mine, queue, waits, emptyList<DownloadTask>(), waitReason)
            .associate { it.key to it.status }
        val result = mutableMapOf<String, PersonSync>()
        for (job in mine) {
            val status = statuses["job:${job.id}"] ?: continue // Dismissed
            val person = job.personGedcomId
                ?: if (job.kind == JobKind.UPDATE_PROFILE) job.geniId?.let(gedcomIdOf) else null
            if (person == null) continue
            val state = when (status) {
                BacklogStatus.Conflict -> PersonSync.CONFLICT
                BacklogStatus.Failed, BacklogStatus.FailedInterrupted -> PersonSync.FAILED
                else -> PersonSync.WAITING
            }
            result.merge(person, state) { old, new -> if (new.ordinal > old.ordinal) new else old }
        }
        return result
    }
}
