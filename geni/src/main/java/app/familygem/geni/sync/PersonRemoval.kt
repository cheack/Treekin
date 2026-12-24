package app.familygem.geni.sync

import app.familygem.geni.TreeHost
import app.familygem.geni.map.GeniMapper
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Person

/** Takes a person out of a Geni tree on this device only; nothing is sent to Geni. */
class PersonRemoval(private val store: SyncStore, private val host: TreeHost, private val now: () -> Long = System::currentTimeMillis) {

    /**
     * Removes the person of [geniId], and the families this leaves empty, from the tree and drops their links
     * and waiting jobs (an edit, or a queued delete on Geni: the user chose this device only). The root is never removed.
     * @param why What the Home feed tells: removed from this device, or deleted on Geni by the user
     * @return false if the tree has no such person, or it is the root
     */
    suspend fun removeFromTree(treeId: Int, geniId: String, why: FeedRecordKind = FeedRecordKind.REMOVED_FROM_DEVICE): Boolean =
        // Under the loads' lock: a load cannot bring the person back between the removal and its link writes
        LinkLock.writing(treeId) { remove(treeId, geniId, why) }

    private suspend fun remove(treeId: Int, geniId: String, why: FeedRecordKind): Boolean {
        if (store.tree(treeId)?.rootGeniId == geniId) return false
        val link = store.link(treeId, geniId) ?: return false
        // First: a load running now, or a later load of a relative, must not bring the person back
        store.dropProfile(treeId, geniId, why)
        // Before the tree save, whose hook starts the uploads: a queued delete on Geni must not run (the user chose this device only)
        store.jobs(treeId).filter { it.key == "delete:$geniId" }.forEach { store.deleteJob(it.id) }
        var emptied: List<String>? = null
        var name: String? = null
        val unionLinks = store.unionLinks(treeId).associateBy { it.gedcomId }
        val saves = host.savesEdits(treeId)
        // Nothing found, nothing saved: each save looks for unfinished removals again, so saving here would never end
        host.editIfChanged(treeId) { gedcom ->
            val person = find(gedcom, link.gedcomId, geniId)
            if (person != null) {
                name = FeedRecords.displayName(person)
                emptied = GoneProfiles.remove(gedcom, person.id, unionLinks)
            }
            person != null
        }
        val families = emptied ?: return false
        if (!saves) {
            // Only in memory until the user saves (Auto Save off): the links stay, so a discard brings the person back linked,
            // and the removal is finished once the saved tree lacks the person (or done again after a discard)
            host.refreshScreens()
            FeedRecords.removed(store, treeId, why, geniId, name, now())
            return true
        }
        store.deleteLink(treeId, geniId)
        families.forEach { family -> store.linkByGedcomId(treeId, family)?.let { store.deleteLink(treeId, it.geniId) } }
        store.jobs(treeId).filter { it.key == "profile:$geniId" }.forEach { store.deleteJob(it.id) }
        host.refreshScreens()
        FeedRecords.removed(store, treeId, why, geniId, name, now()) // Last: only an optional history record
        return true
    }

    /**
     * Finishes the removals that stopped after the profile was recorded as dropped (the app closed, the tree could not be saved):
     * a dropped profile that still has a link. Best effort; a failure is tried again next time.
     */
    suspend fun finishDropped(treeId: Int) {
        val pending = store.droppedProfiles(treeId).filterKeys { store.link(treeId, it) != null }
        if (pending.isEmpty()) return
        val saves = host.savesEdits(treeId)
        val saved = host.savedTree(treeId).people.mapNotNull { it.geniId }.toSet()
        for ((geniId, why) in pending) when {
            // Saved without the person (removed while Auto Save was off, then saved): only its link is left
            geniId !in saved -> store.deleteLink(treeId, geniId)
            saves -> removeFromTree(treeId, geniId, why)
            else -> Unit // An unsaved removal, or one the user discarded: done once edits are saved
        }
    }

    /** The person under the linked GEDCOM ID, or, if the ID was edited since, the only person with this Geni tag. */
    private fun find(gedcom: Gedcom, gedcomId: String, geniId: String): Person? {
        val people = gedcom.people.orEmpty()
        people.firstOrNull { it.id == gedcomId && GeniMapper.getGeniId(it) == geniId }?.let { return it }
        return people.filter { GeniMapper.getGeniId(it) == geniId }.singleOrNull()
    }
}
