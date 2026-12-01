package app.familygem.geni.people

import app.familygem.geni.sync.JobKind
import app.familygem.geni.sync.JobState
import app.familygem.geni.sync.JobWait
import app.familygem.geni.sync.QueueStatus
import app.familygem.geni.sync.UploadJob
import org.junit.Assert.assertEquals
import org.junit.Test

class PeopleSyncTest {

    private var next = 0L

    private fun job(kind: JobKind, state: JobState = JobState.PENDING, person: String? = null, geniId: String? = null, tree: Int = 1, error: String? = null) =
        UploadJob(id = ++next, treeId = tree, key = "k$next", kind = kind, geniId = geniId, personGedcomId = person, params = emptyList(),
            label = "x", localHash = 0, state = state, error = error)

    private fun states(vararg jobs: UploadJob, links: Map<String, String> = emptyMap(), tree: Int = 1) =
        PeopleSync.states(tree, jobs.toList(), QueueStatus(), emptyMap(), { null as JobWait? }, links::get)

    @Test
    fun pendingJobWaits() {
        assertEquals(mapOf("I1" to PersonSync.WAITING), states(job(JobKind.ADD_CHILD, person = "I1")))
    }

    @Test
    fun profileUpdateIsFoundByGeniId() {
        val result = states(job(JobKind.UPDATE_PROFILE, geniId = "profile-5", state = JobState.CONFLICT), links = mapOf("profile-5" to "I7"))
        assertEquals(mapOf("I7" to PersonSync.CONFLICT), result)
    }

    @Test
    fun conflictBeatsFailedBeatsWaiting() {
        val result = states(
            job(JobKind.ADD_PHOTO, person = "I1"), job(JobKind.ADD_PHOTO, JobState.FAILED, person = "I1"),
            job(JobKind.ADD_VIDEO, JobState.CONFLICT, person = "I1"), job(JobKind.ADD_PHOTO, person = "I2"),
            job(JobKind.ADD_PHOTO, JobState.FAILED, person = "I2")
        )
        assertEquals(mapOf("I1" to PersonSync.CONFLICT, "I2" to PersonSync.FAILED), result)
    }

    @Test
    fun failedKeepsItsOwnMeaning() {
        assertEquals(mapOf("I1" to PersonSync.FAILED), states(job(JobKind.ADD_PARTNER, JobState.FAILED, person = "I1", error = "boom")))
    }

    @Test
    fun otherTreesDismissedAndPersonlessJobsSayNothing() {
        val result = states(
            job(JobKind.ADD_CHILD, person = "I1", tree = 2), job(JobKind.ADD_CHILD, JobState.DISMISSED, person = "I2"),
            job(JobKind.UPDATE_UNION, geniId = "union-1"), job(JobKind.UPDATE_PROFILE, geniId = "profile-9") // Not linked
        )
        assertEquals(emptyMap<String, PersonSync>(), result)
    }
}
