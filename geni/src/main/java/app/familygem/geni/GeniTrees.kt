package app.familygem.geni

import app.familygem.geni.sync.SyncStore
import java.util.concurrent.ConcurrentHashMap

/** IDs of the Geni trees in memory, so UI code can ask on any thread without touching Room. */
object GeniTrees {
    private val ids = ConcurrentHashMap.newKeySet<Int>()

    /** False until [load] succeeded: which trees are Geni's is not known yet. */
    @Volatile
    var known = false
        private set

    /** True for a tree registered as a Geni tree; false also while [known] is false. */
    fun isGeni(treeId: Int) = treeId in ids

    /**
     * For hooks that guard Geni behavior: true for a Geni tree, and for any tree while the registration could not be read,
     * so a failed read never lets a Geni tree be edited as a local one (the hooks still need Geni tags on the records).
     */
    fun mayBeGeni(treeId: Int) = !known || treeId in ids

    suspend fun load(store: SyncStore) {
        ids.addAll(store.trees().map { it.treeId })
        known = true
    }

    fun add(treeId: Int) {
        ids.add(treeId)
    }

    fun remove(treeId: Int) {
        ids.remove(treeId)
    }

    /** For tests. */
    internal fun clear() {
        ids.clear()
        known = false
    }
}
