package app.familygem.geni.sync

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Per tree, for the whole app: a load reads, merges and saves its links under it, and a removal changes the tree and the links
 * under it, so neither saves links from a view of the tree the other has just changed; the upload queue plans under it, so it
 * never compares a tree with older links. Not reentrant; taken after the queue's lock, never before.
 */
internal object LinkLock {
    private val locks = ConcurrentHashMap<Int, Mutex>()

    /** Runs [block] under the tree's lock, and to its end even if the caller is cancelled once it started. */
    suspend fun <T> writing(treeId: Int, block: suspend () -> T): T =
        locks.getOrPut(treeId) { Mutex() }.withLock { withContext(NonCancellable) { block() } }
}
