package app.familygem.geni.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap

/**
 * Remembers which Geni photos Geni confirmed deleted, so a profile response fetched before
 * the deletion or a download already in flight cannot bring the photo back. One instance is shared by everything that
 * attaches or removes photos (uploader, profile loader, album loader).
 *
 * Confirmation and the final attachment of a photo (file, media, links) run under one lock per tree: whichever comes
 * first wins, and the other one cleans up or is skipped. Network work stays outside the lock.
 * With a [store] the record also outlives the process: Geni may still answer with the photo for a while.
 */
class PhotoDeletionGuard(private val store: SyncStore? = null) {

    private val deleted = ConcurrentHashMap.newKeySet<Pair<Int, String>>()
    /** Trees whose stored record is in [deleted]. */
    private val read = ConcurrentHashMap.newKeySet<Int>()
    private val locks = ConcurrentHashMap<Int, Mutex>()

    suspend fun isDeleted(treeId: Int, geniPhotoId: String): Boolean {
        if (store != null && treeId !in read) {
            store.deletedMedia(treeId).forEach { deleted.add(treeId to it) }
            read.add(treeId)
        }
        return (treeId to geniPhotoId) in deleted
    }

    /** Records the confirmed deletion; waits for an attachment of the same tree that is running now. */
    suspend fun confirm(treeId: Int, geniPhotoId: String) = withTree(treeId) {
        deleted.add(treeId to geniPhotoId)
        try {
            store?.saveDeletedMedia(treeId, geniPhotoId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Geni has deleted it: a failure here must not make the caller send the delete again. Memory still covers this process
            Timber.tag("GeniSync").w(e, "Deletion of $geniPhotoId not recorded")
        }
    }

    /** Runs [block] holding the tree's lock. Not reentrant: [block] must not call this again for the same tree. */
    suspend fun <T> withTree(treeId: Int, block: suspend () -> T): T = locks.getOrPut(treeId) { Mutex() }.withLock { block() }
}
