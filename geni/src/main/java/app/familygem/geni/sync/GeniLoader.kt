package app.familygem.geni.sync

import app.familygem.geni.TreeHost
import app.familygem.geni.TreeLimitException
import app.familygem.geni.api.GeniAuthRequiredException
import app.familygem.geni.api.GeniClient
import app.familygem.geni.api.GeniProfile
import app.familygem.geni.api.geniId
import app.familygem.geni.map.GeniMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import org.folg.gedcom.model.Gedcom

sealed interface LoadResult {
    /** @param profileId The profile whose family was loaded: the survivor when the requested one was merged */
    data class Loaded(val newPeople: Int, val profileId: String? = null) : LoadResult
    data object NotAGeniTree : LoadResult
    data object NeedsLogin : LoadResult
    data class Failed(val message: String) : LoadResult {
        /** The error behind the message, to tell a missing network from the rest; not part of equality. */
        var cause: Exception? = null
            internal set
    }
    /** The profile was deleted on Geni (or merged into one already cached); [removed] if the person left the tree. */
    data class Gone(val removed: Boolean) : LoadResult
}

/** Loads the immediate family of Geni profiles into FamilyGem trees. */
class GeniLoader(
    private val client: GeniClient,
    private val store: SyncStore,
    private val host: TreeHost,
    private val now: () -> Long = System::currentTimeMillis,
    private val photos: PhotoSync? = null,
    private val onPhotoError: (String, Exception) -> Unit = { _, _ -> },
    /** Where the load shows in the sync backlog; inside a branch pass it is a stage of that pass. */
    private val feed: DownloadFeed = DownloadFeed()
) {

    /**
     * Fetches the immediate family of a profile (3 requests) and merges it into the tree.
     * Nothing changes if any request fails.
     */
    suspend fun load(treeId: Int, geniProfileId: String): LoadResult = load(treeId, geniProfileId, DownloadKind.PERSON_REFRESH)

    private suspend fun load(treeId: Int, geniProfileId: String, kind: DownloadKind): LoadResult {
        if (!host.treeExists(treeId)) return LoadResult.NotAGeniTree
        return feed.track(treeId, kind, geniProfileId) { fetch(treeId, geniProfileId) }
    }

    private suspend fun fetch(treeId: Int, geniProfileId: String): LoadResult {
        return try {
            store.tree(treeId) ?: return LoadResult.NotAGeniTree
            // Removed from this device or deleted on Geni by the user: never loaded again
            store.droppedProfiles(treeId)[geniProfileId]?.let { why ->
                // Its removal stopped before the end: finished now
                val removed = store.link(treeId, geniProfileId) != null && PersonRemoval(store, host, now).removeFromTree(treeId, geniProfileId, why)
                return LoadResult.Gone(removed)
            }
            val family = client.immediateFamily(geniProfileId)
            // Relatives deleted or merged on Geni never come in: a person kept as local after its profile went keeps
            // the old Geni ID, and must not be relinked to it
            val profiles = client.profiles(family.profileIds).filter { (id, value) -> id == geniProfileId || value.first.deleted != true }
            profiles[geniProfileId]?.first?.takeIf { it.deleted == true }?.let { return gone(treeId, it) }
            // A merged profile may be answered only under the survivor's ID (the sandbox answers under the requested one with
            // merged_into): the requested profile then moves to the focus instead of the focus coming in as a second person
            if (geniProfileId !in profiles && family.focusId != geniProfileId && family.focusId in profiles)
                return gone(treeId, GeniProfile(id = geniProfileId, deleted = true, mergedInto = family.focusId))
            val unions = client.unions(family.unionIds)
            // Links are read, merged and saved under the tree's lock, so an overlapping load cannot save an older view of them
            // (a person another load just fully loaded would go back to an edge); once the tree changed, its links are saved even if cancelled
            val (existing, links) = writing(treeId) {
                val existing = store.links(treeId).associateBy { it.geniId }
                // Read under the lock: a person removed while this load fetched stays removed
                val dropped = store.droppedProfiles(treeId)
                val links = host.edit(treeId) { gedcom ->
                    FamilyMerger.merge(
                        gedcom, treeId, family,
                        profiles.values.map { it.first }.filter { it.id !in dropped }, unions.values.map { it.first },
                        profiles.mapValues { it.value.second }, unions.mapValues { it.value.second },
                        existing, now()
                    )
                }
                store.saveLinks(links)
                FeedRecords.added(store, treeId, profiles.values.map { it.first }, links.associate { it.geniId to it.gedcomId }, now())
                existing to links
            }
            host.refreshScreens() // Before the photos: a download must not delay the card
            // The opened person's photo first and shown at once, then the relatives' together
            val (own, relatives) = profiles.values.map { it.first }.partition { it.id == geniProfileId }
            if (syncPhotos(treeId, own, links)) host.refreshScreens()
            if (syncPhotos(treeId, relatives, links)) host.refreshScreens()
            LoadResult.Loaded(newPeople = links.count { it.geniId.startsWith("profile-") && it.geniId !in existing }, profileId = geniProfileId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GeniAuthRequiredException) {
            LoadResult.NeedsLogin
        } catch (e: Exception) {
            LoadResult.Failed(e.message ?: e.javaClass.simpleName).also { it.cause = e }
        }
    }

    /** Main photos of the loaded profiles, a few at a time; a failure is reported and never fails the load. */
    private suspend fun syncPhotos(treeId: Int, profiles: List<GeniProfile>, links: List<GeniLink>): Boolean {
        val sync = photos ?: return false
        val gedcomIds = links.associate { it.geniId to it.gedcomId }
        val slots = Semaphore(PHOTOS_AT_ONCE)
        return coroutineScope {
            profiles.filter { it.deleted != true }.mapNotNull { profile ->
                val gedcomId = gedcomIds[profile.id] ?: return@mapNotNull null
                async {
                    try {
                        slots.withPermit { sync.sync(treeId, profile, gedcomId) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        onPhotoError(profile.id, e)
                        false
                    }
                }
            }.awaitAll().any { it }
        }
    }

    private enum class GoneAction {
        MISSING, KEPT, MOVED, REMOVED,
        /** Holds only data Geni never had, so no upload job asks the user: kept as a local person. */
        KEPT_ON_DEVICE,
        /** Moved to the survivor's ID by an earlier pass that stopped before its link writes. */
        MOVED_BEFORE
    }

    /**
     * A profile deleted on Geni: its person leaves the tree, unless it holds local work (the user decides through the
     * conflict of its upload; without one the person stays as a local one). A profile merged into one not cached yet moves
     * to it: tag and link, then a load.
     */
    private suspend fun gone(treeId: Int, profile: GeniProfile): LoadResult {
        val outcome = writing(treeId) { removeOrMove(treeId, profile) }
        // A profile merged into one not cached yet: its family is loaded once the lock is free
        outcome.survivor?.let { return load(treeId, it) }
        if (outcome.removed) host.refreshScreens()
        return LoadResult.Gone(outcome.removed)
    }

    /** What [removeOrMove] did: [removed] the person left the tree; [survivor] the person moved to this profile, to be loaded. */
    private class GoneOutcome(val removed: Boolean, val survivor: String? = null)

    private suspend fun removeOrMove(treeId: Int, profile: GeniProfile): GoneOutcome {
        val link = store.link(treeId, profile.id) ?: return GoneOutcome(removed = false)
        // A discarded removal or move would leave links that no longer match the tree: it waits for a load once edits are saved
        if (!host.savesEdits(treeId)) return GoneOutcome(removed = false)
        val mergedInto = profile.mergedInto?.let { geniId(it) }
        val cachedSurvivor = mergedInto?.let { store.link(treeId, it) }
        val survivor = mergedInto?.takeIf { cachedSurvivor == null }
        var emptied = emptyList<String>()
        var name: String? = null
        // Edits of Geni fields have an update job, whose conflict lets the user keep or remove the person
        val hasJob = store.jobs(treeId).any { it.geniId == profile.id }
        val unionLinks = store.unionLinks(treeId).associateBy { it.gedcomId }
        val action = host.edit(treeId) { gedcom ->
            val person = gedcom.people.orEmpty().firstOrNull { it.id == link.gedcomId && GeniMapper.getGeniId(it) == profile.id }
            when {
                // A move the app stopped after the tree save: the person already carries the survivor's ID
                person == null && mergedInto != null &&
                        gedcom.people.orEmpty().any { it.id == link.gedcomId && GeniMapper.getGeniId(it) == mergedInto } -> GoneAction.MOVED_BEFORE
                person == null -> GoneAction.MISSING
                GoneProfiles.hasLocalWork(person, link) -> if (hasJob) GoneAction.KEPT else GoneAction.KEPT_ON_DEVICE
                survivor != null -> GoneAction.MOVED.also { GeniMapper.setGeniId(person, survivor) }
                else -> GoneAction.REMOVED.also {
                    name = FeedRecords.displayName(person)
                    emptied = GoneProfiles.remove(gedcom, person.id, unionLinks)
                }
            }
        }
        if (action == GoneAction.KEPT) return GoneOutcome(removed = false)
        store.deleteLink(treeId, profile.id)
        // Only data Geni never had: the person stays as a local one (the tag stays, the link goes, as when the user keeps it
        // in the conflict), and Home says so; the user may still delete it
        if (action == GoneAction.KEPT_ON_DEVICE) {
            FeedRecords.keptOnDevice(store, treeId, profile.id, link.gedcomId, now())
            return GoneOutcome(removed = false)
        }
        if (action == GoneAction.MOVED_BEFORE) {
            store.updateRoot(treeId, profile.id, mergedInto!!)
            if (cachedSurvivor != null) return GoneOutcome(removed = false)
            store.saveLinks(listOf(GeniLink(treeId, mergedInto, link.gedcomId, false, null, null, 0)))
            return GoneOutcome(removed = false, survivor = mergedInto)
        }
        if (action == GoneAction.MOVED) {
            store.saveLinks(listOf(GeniLink(treeId, survivor!!, link.gedcomId, false, null, null, 0)))
            store.updateRoot(treeId, profile.id, survivor)
            return GoneOutcome(removed = false, survivor = survivor)
        }
        emptied.forEach { family -> store.linkByGedcomId(treeId, family)?.let { store.deleteLink(treeId, it.geniId) } }
        // Merged into a profile already cached: that record stays, and the tree's root moves to it if the absorbed one was the root
        if (action == GoneAction.REMOVED && cachedSurvivor != null) {
            store.updateRoot(treeId, profile.id, cachedSurvivor.geniId)
            if (host.rootOf(treeId) == link.gedcomId) host.setRoot(treeId, cachedSurvivor.gedcomId)
        }
        if (action == GoneAction.REMOVED) FeedRecords.removed(store, treeId, FeedRecordKind.GONE_ON_GENI, profile.id, name, now())
        return GoneOutcome(removed = true)
    }

    /** Runs [block] under the tree's link lock, and to its end even if the caller is cancelled once it started. */
    private suspend fun <T> writing(treeId: Int, block: suspend () -> T): T = LinkLock.writing(treeId, block)

    /**
     * Creates the tree of the signed-in account, rooted at the profile of the account, or finishes the setup of an interrupted one.
     * Never makes a second tree. The calls are serialized, so a retry cannot overlap the attempt that failed.
     * @return ID of the tree
     * @throws AccountMismatchException if the tree on this device belongs to another account
     */
    suspend fun ensureTree(): Int = setupLock.withLock {
        val me = client.currentProfile()
        when (val own = ownership(me.id)) {
            is TreeOwnership.Own -> own.treeId.also { if (!own.complete) finishSetup(it, store.tree(it)?.rootGeniId ?: me.id) }
            TreeOwnership.Other -> throw AccountMismatchException()
            TreeOwnership.None -> create(me, me, null)
        }
    }

    /**
     * Creates a Geni tree rooted at the logged-in user's profile and loads the root's immediate family.
     * @param title Tree title, by default the name of the root profile
     * @param rootGeniId Another root than the user's own profile (developer tools; sandbox checks)
     * @return ID of the new tree
     * @throws TreeLimitException if a tree exists already
     */
    suspend fun createTree(title: String? = null, rootGeniId: String? = null): Int = setupLock.withLock {
        val me = client.currentProfile()
        val root = if (rootGeniId == null) me
        else client.profiles(listOf(rootGeniId))[rootGeniId]?.first ?: error("$rootGeniId not found")
        create(me, root, title)
    }

    private suspend fun create(owner: GeniProfile, root: GeniProfile, title: String?): Int {
        val treeId = host.createTree(title ?: root.name ?: root.id, Gedcom()) { id ->
            // Registered before the content is written, so a tree is never there without its owner
            store.deleteTree(id) // Rows left by a deleted tree that had the same ID
            store.saveTree(GeniTreeInfo(id, root.id, ownerGeniId = owner.id))
            app.familygem.geni.GeniTrees.add(id)
        }
        finishSetup(treeId, root.id)
        return treeId
    }

    /** Loads the root's family, makes the root person the diagram's start and plans the prefetch. A failed load is thrown, so a retry runs this again. */
    private suspend fun finishSetup(treeId: Int, rootGeniId: String) {
        when (val result = load(treeId, rootGeniId, DownloadKind.ROOT_LOAD)) {
            is LoadResult.Loaded -> Unit
            LoadResult.NeedsLogin -> throw GeniAuthRequiredException()
            is LoadResult.Failed -> throw result.cause ?: IllegalStateException(result.message)
            else -> throw IllegalStateException("The tree of $rootGeniId could not be loaded: $result")
        }
        // The root may have moved while loading (merged profile)
        val info = store.tree(treeId) ?: return
        // The root person is set last: it is the mark of a finished setup, so a process that ended before it is finished by a retry
        host.schedulePrefetch(treeId, info.rootGeniId, info.prefetchDepth)
        store.link(treeId, info.rootGeniId)?.let { host.setRoot(treeId, it.gedcomId) }
    }

    /** Who the tree on this device belongs to, seen from the signed-in account. */
    suspend fun ownership(accountId: String): TreeOwnership {
        val info = store.trees().firstOrNull { host.treeExists(it.treeId) } ?: return TreeOwnership.None
        if (info.ownerGeniId != accountId) return TreeOwnership.Other
        return TreeOwnership.Own(info.treeId, complete = store.link(info.treeId, info.rootGeniId) != null && host.rootOf(info.treeId) != null)
    }

    private companion object {
        /** One setup at a time for the whole app: every screen builds its own loader. */
        val setupLock = Mutex()

        /** Photo files downloaded together during one load. */
        const val PHOTOS_AT_ONCE = 3
    }
}

/** The tree on this device compared with the account that signs in. */
sealed interface TreeOwnership {
    /** No tree yet. */
    data object None : TreeOwnership

    /** The tree of this account; [complete] once its root person is loaded and set as the diagram's start (else the setup was interrupted and a retry finishes it). */
    data class Own(val treeId: Int, val complete: Boolean) : TreeOwnership

    /** A tree of another account: this one cannot sign in until the tree is deleted. */
    data object Other : TreeOwnership
}

/** The signed-in account is not the owner of the tree on this device. */
class AccountMismatchException : IllegalStateException("The tree belongs to another Geni account")
