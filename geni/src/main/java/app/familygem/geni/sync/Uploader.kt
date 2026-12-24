package app.familygem.geni.sync

import app.familygem.geni.TreeHost
import app.familygem.geni.api.GeniAccountMismatchException
import app.familygem.geni.api.GeniApiException
import app.familygem.geni.api.GeniNotConfirmedException
import app.familygem.geni.api.GeniSendRejectedException
import app.familygem.geni.api.GeniSessionChangedException
import app.familygem.geni.api.GeniAuthRequiredException
import app.familygem.geni.api.GeniClient
import app.familygem.geni.api.DocumentTypes
import app.familygem.geni.api.GeniDocument
import app.familygem.geni.api.GeniVideo
import app.familygem.geni.api.VideoTypes
import app.familygem.geni.api.GeniPhoto
import app.familygem.geni.api.geniId
import app.familygem.geni.api.GeniProfile
import app.familygem.geni.api.GeniUnion
import app.familygem.geni.map.GeniMapper
import app.familygem.geni.map.GeniParams
import app.familygem.geni.map.PhotoDetails
import app.familygem.geni.map.ProfileFields
import app.familygem.geni.map.SnapshotOverlay
import app.familygem.geni.map.UnionFields
import app.familygem.geni.map.threeWay
import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException

/** How a job ended. */
sealed interface Outcome {
    data object Done : Outcome
    /** Temporary problem (network, Geni server error): try again later. */
    data class Retry(val reason: String) : Outcome
    /** Geni refused the change, or it cannot be sent: the user decides. */
    data class Failed(val message: String) : Outcome {
        /** The HTTP code when Geni refused the change: [message] is then Geni's own text, which may name the person. */
        var geniCode: Int? = null
            internal set
    }
    data object NeedsLogin : Outcome
    /** Geni changed these field groups since the snapshot, and the user changed them too: nothing was sent. */
    data class Conflict(val groups: List<String>) : Outcome
    /** The job changed while it was checked: nothing was sent, the new version runs next. */
    data object Superseded : Outcome
    /** The target of the job could not be verified against the saved tree: nothing was sent, the job stays waiting. */
    data object Deferred : Outcome
}

private val gson = Gson()

/** Conflict group of a profile deleted or merged on Geni. */
const val GONE = "GONE"

private class SnapshotConflict : Exception("the snapshot kept changing during the refresh")

private const val WRONG_ACCOUNT = "not deleted: it was confirmed under another Geni account; sign in to that account, then retry"

private const val NOT_CONFIRMED = "not deleted: it was queued before the account was recorded; choose Delete on Geni for this person again"

private const val CHECK_PHOTO = "check on Geni whether the photo was added, then retry or dismiss"

private const val CHECK_GENI = "check on Geni whether the person was created, then retry or dismiss"

/** Runs one upload job against Geni and records the result in the sync store and the tree. */
open class Uploader(
    private val client: GeniClient,
    private val store: SyncStore,
    private val host: TreeHost,
    private val now: () -> Long = System::currentTimeMillis,
    /** The bytes to send for a photo file (a place to shrink big photos); the file as it is by default. */
    private val prepare: suspend (File) -> ByteArray = { it.readBytes() },
    private val photos: PhotoSync = PhotoSync(store, host),
    private val documents: DocumentSync = DocumentSync(store, host, photos.guard),
    private val videos: VideoSync = VideoSync(store, host, photos.guard)
) {

    /** Told about the tree after every edit the uploader makes, so plans never use a tree saved before it. */
    var onTreeEdited: (Int, LocalTree) -> Unit = { _, _ -> }

    open suspend fun run(job: UploadJob): Outcome = try {
        when (job.kind) {
            JobKind.UPDATE_PROFILE, JobKind.UPDATE_UNION -> update(job)
            JobKind.ADD_CHILD, JobKind.ADD_PARTNER -> add(job)
            JobKind.DELETE_PROFILE -> delete(job)
            JobKind.ADD_PHOTO -> addPhoto(job)
            JobKind.DELETE_PHOTO -> deletePhoto(job)
            JobKind.UPDATE_PHOTO -> updatePhoto(job)
            JobKind.TAG_PHOTO -> tagPhoto(job)
            JobKind.UNTAG_PHOTO -> untagPhoto(job)
            JobKind.SET_MAIN_PHOTO -> setMainPhoto(job)
            JobKind.ADD_DOCUMENT -> addDocument(job)
            JobKind.DELETE_DOCUMENT -> deleteDocument(job)
            JobKind.UPDATE_DOCUMENT -> updatePhoto(job)
            JobKind.TAG_DOCUMENT -> tagDocument(job)
            JobKind.UNTAG_DOCUMENT -> untagDocument(job)
            JobKind.ADD_VIDEO -> addVideo(job)
            JobKind.DELETE_VIDEO -> deleteVideo(job)
            JobKind.UPDATE_VIDEO -> updatePhoto(job)
            JobKind.TAG_VIDEO -> tagVideo(job)
            JobKind.UNTAG_VIDEO -> untagVideo(job)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: GeniAuthRequiredException) {
        Outcome.NeedsLogin
    } catch (e: GeniApiException) {
        if (e.code in 400..499 && e.code != 408 && e.code != 429) refused(e)
        else Outcome.Retry(retryReason(e))
    } catch (e: IOException) {
        Outcome.Retry(e.message ?: e.javaClass.simpleName)
    } catch (e: Exception) {
        // Never throw out of the queue; adds handle their own errors after the POST, so this is an update or a lookup
        Outcome.Retry(e.message ?: e.javaClass.simpleName)
    }

    /**
     * Sends the changed fields (if any), then stores Geni's new version as the snapshot.
     * First Geni's current version is compared with the snapshot: changes made on Geni meanwhile are merged into the tree
     * (the job's fields are the user's, in other groups), or the job stops as a conflict when they touch the same groups.
     */
    private suspend fun update(job: UploadJob): Outcome {
        val geniId = job.geniId ?: return Outcome.Failed("no Geni ID")
        val params = job.paramsToSend() // A job queued before structured places must not clear parts it never changed
        if (params.isEmpty()) return refreshOnly(job.treeId, geniId)
        mergeGeniChanges(job.treeId, geniId)?.let { return it }
        // A save during the check replaced the params: never post the old ones
        val current = store.jobs(job.treeId).firstOrNull { it.id == job.id }
        if (current == null || current.version != job.version) return Outcome.Superseded
        val before = store.link(job.treeId, geniId)?.snapshot
        try {
            client.post("$geniId/update", params)
        } catch (e: GeniApiException) {
            // A locale Geni refuses never works on a retry; only the POST can say so, and only for a locale this job sent
            if (refusesSentLocale(e, params)) return refused(e)
            throw e
        }
        // Geni took the change. Without its new version, the old snapshot would make this change look like someone else's:
        // the snapshot becomes the old one with the sent fields written over it
        return try {
            refreshSnapshot(job.treeId, geniId)
            Outcome.Done
        } catch (e: CancellationException) {
            throw e
        } catch (e: SnapshotConflict) {
            Outcome.Retry(e.message!!) // Loads keep storing other versions: send again later, that is safe
        } catch (e: Exception) {
            val link = store.link(job.treeId, geniId)
            if (before != null) store.updateSnapshot(job.treeId, geniId, before, SnapshotOverlay.apply(before, params, geniId), link?.geniUpdatedAt)
            Outcome.Done
        }
    }

    /** Deletes the profile on Geni; only after Geni answered does the person leave the tree. */
    private suspend fun delete(job: UploadJob): Outcome {
        val geniId = job.geniId ?: return Outcome.Failed("no Geni ID")
        // Only under the account that confirmed it; a mismatch or an unconfirmed job leaves the person and the link alone
        try {
            client.deleteProfile(geniId, job.confirmedByProfileId)
        } catch (e: GeniAccountMismatchException) {
            return Outcome.Failed(WRONG_ACCOUNT)
        } catch (e: GeniNotConfirmedException) {
            return Outcome.Failed(NOT_CONFIRMED)
        } catch (e: GeniSessionChangedException) {
            return Outcome.Retry("the Geni login changed; the account is checked again")
        }
        // Geni has deleted it: a failure here must not make the job post the delete again
        bestEffort { PersonRemoval(store, host, now).removeFromTree(job.treeId, geniId, FeedRecordKind.DELETED_ON_GENI) }
        bestEffort { store.deleteLink(job.treeId, geniId) }
        return Outcome.Done
    }

    /** Deletes the photo on Geni; already gone there counts as done. A repeat is safe. */
    private suspend fun deletePhoto(job: UploadJob): Outcome {
        val photoId = job.geniId ?: return Outcome.Failed("no Geni photo ID")
        try {
            client.deletePhoto(photoId)
        } catch (e: GeniApiException) {
            if (e.code != 404) throw e
        }
        // Geni has deleted it: from now no profile response or download may attach it again
        photos.guard.confirm(job.treeId, photoId)
        // The local follow-up must never make the job post the delete again
        bestEffort { afterPhotoDeleted(job, photoId) }
        return Outcome.Done
    }

    /**
     * Sends the edited title, description and date of a photo. Geni's photo is read first, which also answers a lost
     * response: when it already has the wanted values nothing is sent again. A field Geni changed meanwhile to something
     * else than the wanted value is not overwritten: the job fails with the draft kept, and its starting point moves to
     * what Geni has now, so a retry from the backlog sends the draft over it. After the write, the values Geni confirms
     * replace the local ones of every person that has the photo.
     */
    private suspend fun updatePhoto(job: UploadJob): Outcome {
        val photoId = job.geniId ?: return Outcome.Failed("no Geni photo ID")
        val isDocument = job.kind == JobKind.UPDATE_DOCUMENT // A document or video has the same three details; its ID stands in [photoId]
        val isVideo = job.kind == JobKind.UPDATE_VIDEO
        val base = PhotoDetails.fromParams(job.params, UploadJob.BASE_PREFIX)
        val want = PhotoDetails.fromParams(job.params, UploadJob.WANT_PREFIX)
        val fields = base.differences(want)
        if (fields.isEmpty()) return Outcome.Done
        var latestPhoto: GeniPhoto? = null
        var latestDocument: GeniDocument? = null
        var latestVideo: GeniVideo? = null
        val now = try {
            if (isVideo) {
                latestVideo = client.video(photoId) ?: return Outcome.Failed("the video is gone from Geni; dismiss this change")
                VideoSync.details(latestVideo)
            } else if (isDocument) {
                latestDocument = client.document(photoId) ?: return Outcome.Failed("the document is gone from Geni; dismiss this change")
                DocumentSync.details(latestDocument)
            } else {
                latestPhoto = client.photo(photoId)
                PhotoDetails.of(latestPhoto)
            }
        } catch (e: GeniApiException) {
            if (e.code == 404) return Outcome.Failed("the ${if (isVideo) "video" else if (isDocument) "document" else "photo"} is gone from Geni; dismiss this change") else throw e
        }
        val send = fields.filter { now[it] != want[it] }
        if (send.isNotEmpty()) {
            val moved = send.filter { now[it] != base[it] }
            if (moved.isNotEmpty()) {
                // Keep the draft (same version, so the queue records the failure); a retry takes Geni's current values as its starting point and overwrites them
                val stored = store.jobs(job.treeId).firstOrNull { it.id == job.id }
                if (stored != null && stored.version == job.version) {
                    val rebased = moved.fold(base) { details, field -> details.with(field, now) }
                    store.saveJob(stored.copy(params = rebased.toParams(UploadJob.BASE_PREFIX) + want.toParams(UploadJob.WANT_PREFIX)))
                }
                return Outcome.Failed("changed on Geni meanwhile: ${moved.joinToString(", ") { it.name.lowercase() }}; retry replaces it with your text")
            }
            val current = store.jobs(job.treeId).firstOrNull { it.id == job.id }
            if (current == null || current.version != job.version) return Outcome.Superseded
            val params = GeniParams.photo(now, now.let { details -> send.fold(details) { acc, field -> acc.with(field, want) } })
            if (isVideo) latestVideo = client.updateVideo(photoId, params)
            else if (isDocument) latestDocument = client.updateDocument(photoId, params) else latestPhoto = client.updatePhoto(photoId, params)
        }
        // Geni took the change: from now a failure of the local follow-up must not post it again
        bestEffort {
            val newer = store.jobs(job.treeId).firstOrNull { it.id == job.id }?.takeIf { it.version != job.version }
            if (newer == null) {
                if (isVideo) videos.applyConfirmed(job.treeId, latestVideo!!, fields)
                else if (isDocument) documents.applyConfirmed(job.treeId, latestDocument!!, fields) else photos.applyConfirmed(job.treeId, latestPhoto!!, fields)
            } else {
                // Edited again while this was sent: the newer draft stays on screen and starts from what Geni has now
                val confirmed = if (isVideo) VideoSync.details(latestVideo!!) else if (isDocument) DocumentSync.details(latestDocument!!) else PhotoDetails.of(latestPhoto!!)
                val start = fields.fold(PhotoDetails.fromParams(newer.params, UploadJob.BASE_PREFIX)) { details, field -> details.with(field, confirmed) }
                store.saveJob(newer.copy(params = start.toParams(UploadJob.BASE_PREFIX) + PhotoDetails.fromParams(newer.params, UploadJob.WANT_PREFIX).toParams(UploadJob.WANT_PREFIX)))
            }
            host.refreshScreens()
        }
        return Outcome.Done
    }

    /** Tags the profile in the photo, then downloads the photo for that person (never a second time for a file already there). */
    private suspend fun tagPhoto(job: UploadJob): Outcome {
        val photoId = job.geniId ?: return Outcome.Failed("no Geni photo ID")
        val profileId = job.params.firstOrNull { it.first == "profile" }?.second ?: return Outcome.Failed("no Geni profile ID")
        client.tagPhoto(photoId, profileId)
        bestEffort {
            val personId = job.personGedcomId ?: return@bestEffort
            if (photos.addAlbumPhoto(job.treeId, profileId, personId, client.photo(photoId))) host.refreshScreens()
        }
        return Outcome.Done
    }

    /**
     * Removes the profile from the photo's tags; a photo or tag already gone counts as done. The photo stays on Geni for its other
     * tags. If it was the main photo of that profile, the local link goes and the photo Geni chose instead is fetched.
     */
    private suspend fun untagPhoto(job: UploadJob): Outcome {
        val photoId = job.geniId ?: return Outcome.Failed("no Geni photo ID")
        val profileId = job.params.firstOrNull { it.first == "profile" }?.second ?: return Outcome.Failed("no Geni profile ID")
        try {
            client.untagPhoto(photoId, profileId)
        } catch (e: GeniApiException) {
            if (e.code != 404) throw e
        }
        bestEffort {
            val personId = job.personGedcomId ?: return@bestEffort
            val changed = { host.refreshScreens(); PersonPhotoChanges.notify(job.treeId, personId) }
            photos.mainDeleted(job.treeId, profileId, personId, photoId, { client.profiles(listOf(profileId))[profileId]?.first }, changed)
        }
        return Outcome.Done
    }

    /** Makes the photo the main one of the profile on Geni, then takes the profile's new main photo into the tree. */
    private suspend fun setMainPhoto(job: UploadJob): Outcome {
        val profileId = job.geniId ?: return Outcome.Failed("no Geni profile ID")
        val photoId = job.params.firstOrNull { it.first == "photo_id" }?.second ?: return Outcome.Failed("no Geni photo ID")
        client.setMainPhoto(profileId, photoId)
        bestEffort {
            val personId = job.personGedcomId ?: return@bestEffort
            val profile = client.profiles(listOf(profileId))[profileId]?.first ?: return@bestEffort
            if (photos.sync(job.treeId, profile, personId)) {
                host.refreshScreens()
                PersonPhotoChanges.notify(job.treeId, personId)
            }
        }
        return Outcome.Done
    }

    /** Takes a deleted main photo off the person and fetches the one Geni chose instead, then tells the open profile. */
    private suspend fun afterPhotoDeleted(job: UploadJob, photoId: String) {
        val treeId = job.treeId
        val personId = job.personGedcomId ?: return
        val profileId = store.linkByGedcomId(treeId, personId)?.geniId?.takeIf { it.startsWith("profile-") } ?: return
        val changed = { host.refreshScreens(); PersonPhotoChanges.notify(treeId, personId) }
        photos.mainDeleted(treeId, profileId, personId, photoId, { client.profiles(listOf(profileId))[profileId]?.first }, changed)
    }

    /** An update without parameters only fetches the snapshot (after an add whose snapshot could not be fetched). */
    private suspend fun refreshOnly(treeId: Int, geniId: String): Outcome {
        return try {
            refreshSnapshot(treeId, geniId)
            Outcome.Done
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Outcome.Retry("snapshot after update: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /** Creates the profile on Geni under the family's union or an anchor relative, then links the person (and the family). */
    private suspend fun add(job: UploadJob): Outcome {
        val treeId = job.treeId
        val personId = job.personGedcomId ?: return Outcome.Failed("no person")
        val identity = job.addIdentity
        if (identity != null && host.savedPerson(treeId, personId)?.addIdentity != identity)
            return Outcome.Failed("the original person is no longer in the saved tree")
        val familyLink = job.familyGedcomId?.let { store.linkByGedcomId(treeId, it) }?.takeIf { it.geniId.startsWith("union-") }
        // Already created (a finished job run again): never create a second profile
        val linked = store.linkByGedcomId(treeId, personId)?.takeIf { it.geniId.startsWith("profile-") }
        if (linked != null) {
            if (identity != linked.addIdentity || linked.orphaned) return Outcome.Failed("the Geni link belongs to another person")
            if (identity == null) {
                bestEffort { store.saveNewEmail(treeId, personId, null) }
                return Outcome.Done // Legacy adds have no stable identity to restore a lost tag.
            }
            val checkNames = job.params.any { it.first.startsWith("names[") } ||
                    linked.snapshot?.let { ProfileFields.ofSnapshot(it)?.locales?.isNotEmpty() } == true
            if (familyLink != null && familyLink.snapshot == null && !refreshSnapshot(treeId, familyLink.geniId))
                return Outcome.Retry("Geni did not return the new union")
            return finishAdd(job, personId, linked.geniId, familyLink?.geniId, checkNames)
        }
        suspend fun anchor(role: String): GeniLink? = job.anchors.filter { it.startsWith("$role:") }.firstNotNullOfOrNull {
            store.linkByGedcomId(treeId, it.substringAfter(':'))?.takeIf { link -> link.geniId.startsWith("profile-") }
        }
        val path = when (job.kind) {
            JobKind.ADD_CHILD -> familyLink?.let { "${it.geniId}/add-child" } ?: singleParent(job)?.let { "${it.geniId}/add-child" }
            else -> familyLink?.let { "${it.geniId}/add-partner" } ?: anchor("child")?.let { "${it.geniId}/add-parent" }
                ?: anchor("partner")?.let { "${it.geniId}/add-partner" }
        } ?: return Outcome.Failed("depends on a change that was not uploaded")

        // The email typed for the new relative goes with this one request only: not into the job, the snapshot or any later update
        val emailParam = try {
            store.newEmails(treeId)[personId]?.takeIf { it.isNotBlank() }?.let { listOf("email" to it) }.orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Outcome.Retry("email not read: ${e.message ?: e.javaClass.simpleName}") // Nothing was sent yet
        }

        val draft = job.paramsToSend()
        val hasNames = draft.any { it.first.startsWith("names[") }
        // All five sandbox add routes store alternate names. Read back the profile before planning any remainder.
        // From here Geni may have created the profile even when the request fails: never retry automatically
        val response = try {
            client.post(path, draft + emailParam)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GeniAuthRequiredException) {
            return Outcome.NeedsLogin // Refused before anything was created
        } catch (e: GeniApiException) {
            if (e.code == 429) return Outcome.Retry("HTTP 429") // Not processed
            return refused(e, CHECK_GENI)
        } catch (e: UnknownHostException) {
            return Outcome.Retry("offline: ${e.message}") // No connection was made: nothing reached Geni
        } catch (e: ConnectException) {
            return Outcome.Retry("offline: ${e.message}")
        } catch (e: NoRouteToHostException) {
            return Outcome.Retry("offline: ${e.message}")
        } catch (e: Exception) {
            return Outcome.Failed("connection lost while adding; $CHECK_GENI")
        }
        val json = runCatching { JsonParser.parseString(response).asJsonObject }.getOrNull()
        val profileId = runCatching { json?.get("id")?.asString }.getOrNull()?.takeIf { it.startsWith("profile-") }
            ?: return Outcome.Failed("unexpected answer from Geni; $CHECK_GENI")
        val unionId = runCatching { json?.getAsJsonArray("unions")?.firstOrNull()?.asString?.let { geniId(it) } }.getOrNull()
        val familyId = job.familyGedcomId
        val linkFamily = familyLink == null && unionId != null && familyId != null

        // Links first: once stored, this person can never be added again; the tags in the tree follow
        // What was sent stands for Geni's version until the full one is fetched: an edit made meanwhile goes as an update
        val snapshot = SnapshotOverlay.apply(null, job.profileParams(), profileId)
        val links = mutableListOf(GeniLink(treeId, profileId, personId, false, null, snapshot, 0, addIdentity = identity))
        if (linkFamily) links += GeniLink(treeId, unionId, familyId, true, null, null, now())
        try {
            store.saveLinks(links)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Geni created the profile but this device could not record it: never send the add again by itself
            return Outcome.Failed("Geni created $profileId but the app could not save the link (${e.message}); $CHECK_GENI")
        }
        FeedRecords.addedHere(store, treeId, profileId, personId, now())
        val finished = finishAdd(job, personId, profileId, unionId?.takeIf { linkFamily } ?: familyLink?.geniId, hasNames)
        if (finished != Outcome.Done) return finished
        bestEffort {
            if (!hasNames) refreshSnapshot(treeId, profileId)
            (unionId ?: familyLink?.geniId)?.let { refreshSnapshot(treeId, it) }
        }
        bestEffort { if (hasLocalOnlyFamily(treeId, personId, job.familyGedcomId)) FeedRecords.localOnlyRelation(store, treeId, profileId, personId, now()) }
        return Outcome.Done
    }

    /**
     * True if the person just added through [addedThrough] also belongs to another family that no later add can bring to Geni: one Geni
     * already has, or one whose other members are all on Geni (Geni has no call to add an existing profile to a family).
     */
    private suspend fun hasLocalOnlyFamily(treeId: Int, personId: String, addedThrough: String?): Boolean =
        host.savedTree(treeId).families.any { family ->
            if (family.gedcomId == addedThrough || personId !in family.partners + family.children) return@any false
            val others = (family.partners + family.children).filter { it != personId }
            store.linkByGedcomId(treeId, family.gedcomId)?.geniId?.startsWith("union-") == true ||
                    (others.isNotEmpty() && others.all { store.linkByGedcomId(treeId, it)?.geniId?.startsWith("profile-") == true })
        }

    /** Finishes a linked add. If interrupted, the saved link lets the queue resume from here. */
    private suspend fun finishAdd(job: UploadJob, personId: String, profileId: String, unionId: String?, checkNames: Boolean): Outcome {
        val treeId = job.treeId
        bestEffort { store.saveNewEmail(treeId, personId, null) }
        if (checkNames && !refreshSnapshot(treeId, profileId)) throw IOException("Geni did not return the new profile")
        suspend fun tagAndCapture(): Outcome {
            val tagged = host.edit(treeId) { gedcom ->
                val person = gedcom.people.orEmpty().firstOrNull { it.id == personId } ?: return@edit false
                if (GeniMapper.getTag(person, GeniMapper.ADD_IDENTITY_TAG) != job.addIdentity) return@edit false
                GeniMapper.setGeniId(person, profileId)
                if (unionId != null) gedcom.families.orEmpty().firstOrNull { it.id == job.familyGedcomId }
                    ?.let { GeniMapper.setGeniId(it, unionId) }
                true
            }
            if (!tagged) return Outcome.Failed("the original person is no longer in the tree")
            val saved = host.savedTree(treeId)
            if (job.addIdentity != null && saved.people.none { it.gedcomId == personId && it.addIdentity == job.addIdentity })
                return Outcome.Failed("the original person is no longer in the saved tree")
            onTreeEdited(treeId, saved)
            host.refreshScreens()
            return Outcome.Done
        }
        if (checkNames || job.addIdentity != null) return tagAndCapture()
        var result: Outcome = Outcome.Done
        bestEffort { result = tagAndCapture() } // Legacy adds kept their link even if the tree could not be edited.
        return result
    }

    /** Sends the photo file of a person to its Geni profile, then links it and tags the media in the tree. */
    private suspend fun addPhoto(job: UploadJob): Outcome {
        val treeId = job.treeId
        val profileId = job.geniId ?: return Outcome.Failed("no Geni ID")
        val personId = job.personGedcomId ?: return Outcome.Failed("no person")
        val fileName = job.params.firstOrNull { it.first == "file" }?.second
        if (fileName.isNullOrEmpty() || fileName == "." || fileName == ".." || '/' in fileName || '\\' in fileName)
            return Outcome.Failed("the photo file name is not a plain file name")
        // Already uploaded (a finished job run again): never send a second copy
        if (store.photoLinks(treeId, profileId).any { it.fileName == fileName }) return Outcome.Done
        if (!ownerStillMatches(treeId, profileId, personId, fileName)) return Outcome.Deferred
        val file = File(host.mediaDir(treeId), fileName)
        if (!file.isFile) return Outcome.Failed("the photo file is missing: $fileName")
        val title = job.params.firstOrNull { it.first == "title" }?.second
        val bytes = try {
            prepare(file)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Nothing was sent, so a failure is safe to report; fatal errors other than memory are not ours to catch
            if (e is Error && e !is OutOfMemoryError) throw e
            return Outcome.Failed("cannot read the photo: ${e.message ?: e.javaClass.simpleName}")
        }

        // From here Geni may have stored the photo even when the request fails: never retry automatically
        val photo: GeniPhoto = try {
            client.addPhoto(profileId, fileName, title, bytes) { ownerStillMatches(treeId, profileId, personId, fileName) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GeniSendRejectedException) {
            return Outcome.Deferred // Refused before the request went out
        } catch (e: GeniAuthRequiredException) {
            return Outcome.NeedsLogin // Refused before anything was stored
        } catch (e: GeniApiException) {
            if (e.code == 429) return Outcome.Retry("HTTP 429") // Not processed
            return refused(e, CHECK_PHOTO)
        } catch (e: UnknownHostException) {
            return Outcome.Retry("offline: ${e.message}") // No connection was made: nothing reached Geni
        } catch (e: ConnectException) {
            return Outcome.Retry("offline: ${e.message}")
        } catch (e: NoRouteToHostException) {
            return Outcome.Retry("offline: ${e.message}")
        } catch (e: Exception) {
            return Outcome.Failed("connection lost while sending the photo; $CHECK_PHOTO")
        }

        // The link first: once stored, this file is never sent again; the tag in the tree follows
        try {
            store.savePhotoLink(PhotoLink(treeId, profileId, photo.id, null, false, PhotoSync.marker(photo), fileName, PhotoState.DOWNLOADED))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Outcome.Failed("Geni stored ${photo.id} but the app could not save the link (${e.message}); $CHECK_PHOTO")
        }
        bestEffort {
            host.edit(treeId) { gedcom ->
                val media = gedcom.people.orEmpty().firstOrNull { it.id == personId }?.media.orEmpty()
                    .firstOrNull { it.file?.substringAfterLast('/') == fileName && GeniMapper.getTag(it, PhotoSync.PHOTO_TAG) == null }
                media?.let { GeniMapper.setTag(it, PhotoSync.PHOTO_TAG, photo.id) }
                onTreeEdited(treeId, LocalTree.capture(gedcom))
            }
            host.refreshScreens()
        }
        return Outcome.Done
    }


    /** Message when the answer to a document upload was lost: Geni may or may not have stored it. */
    private val checkDocument = "check on Geni whether the document was added, then retry or dismiss"

    /**
     * Sends the document file of a person to its Geni profile (Geni tags the profile itself), then links it and tags the media in the tree.
     * Like a photo or an add, once the request may have reached Geni it is never sent again by itself.
     */
    private suspend fun addDocument(job: UploadJob): Outcome {
        val treeId = job.treeId
        val profileId = job.geniId ?: return Outcome.Failed("no Geni ID")
        val personId = job.personGedcomId ?: return Outcome.Failed("no person")
        val fileName = job.params.firstOrNull { it.first == "file" }?.second
        if (fileName.isNullOrEmpty() || fileName == "." || fileName == ".." || '/' in fileName || '\\' in fileName)
            return Outcome.Failed("the document file name is not a plain file name")
        val contentType = job.params.firstOrNull { it.first == "content_type" }?.second ?: DocumentTypes.contentTypeFor(fileName)
            ?: return Outcome.Failed("Geni takes only PDF, JPEG, PNG, GIF and TIFF documents")
        // Already uploaded (a finished job run again): never send a second copy
        if (store.photoLinks(treeId, profileId).any { it.fileName == fileName && DocumentSync.isDocumentId(it.geniPhotoId) }) return Outcome.Done
        if (!documentOwnerMatches(treeId, profileId, personId)) return Outcome.Deferred
        // The user may have removed the media meanwhile: the file is no longer wanted on Geni
        if (!stillQueued(treeId, personId, fileName)) return Outcome.Failed("the document was removed from this device before it was sent; dismiss this change")
        val file = File(host.mediaDir(treeId), fileName)
        if (!file.isFile) return Outcome.Failed("the document file is missing: $fileName")
        if (file.length() > DocumentTypes.MAX_UPLOAD_BYTES) return Outcome.Failed("the document is larger than ${DocumentTypes.MAX_UPLOAD_BYTES / 1_000_000} MB, which Geni does not take; dismiss this change")
        val title = job.params.firstOrNull { it.first == "title" }?.second
        val description = job.params.firstOrNull { it.first == "description" }?.second
        val bytes = try {
            withContext(Dispatchers.IO) { file.readBytes() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (e is Error && e !is OutOfMemoryError) throw e
            return Outcome.Failed("cannot read the document: ${e.message ?: e.javaClass.simpleName}")
        }
        val document: GeniDocument = try {
            client.addDocument(profileId, fileName, contentType, title, description, bytes) { documentOwnerMatches(treeId, profileId, personId) && stillQueued(treeId, personId, fileName) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GeniSendRejectedException) {
            return Outcome.Deferred
        } catch (e: GeniAuthRequiredException) {
            return Outcome.NeedsLogin
        } catch (e: GeniApiException) {
            if (e.code == 429) return Outcome.Retry("HTTP 429")
            return refused(e, checkDocument)
        } catch (e: UnknownHostException) {
            return Outcome.Retry("offline: ${e.message}")
        } catch (e: ConnectException) {
            return Outcome.Retry("offline: ${e.message}")
        } catch (e: NoRouteToHostException) {
            return Outcome.Retry("offline: ${e.message}")
        } catch (e: Exception) {
            return Outcome.Failed("connection lost while sending the document; $checkDocument")
        }
        // The link first: once stored, this file is never sent again; the tag in the tree follows
        try {
            store.savePhotoLink(PhotoLink(treeId, profileId, document.id, null, false, DocumentSync.marker(document), fileName, PhotoState.DOWNLOADED))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Outcome.Failed("Geni stored ${document.id} but the app could not save the link (${e.message}); $checkDocument")
        }
        bestEffort {
            val details = DocumentSync.details(document)
            host.edit(treeId) { gedcom ->
                val media = gedcom.people.orEmpty().firstOrNull { it.id == personId }?.media.orEmpty()
                    .firstOrNull { it.file?.substringAfterLast('/') == fileName && GeniMapper.getTag(it, DocumentSync.QUEUED_TAG) != null }
                if (media != null) {
                    GeniMapper.setTag(media, DocumentSync.DOCUMENT_TAG, document.id)
                    GeniMapper.setTag(media, DocumentSync.QUEUED_TAG, null)
                    PhotoDetails.apply(media, details)
                }
                onTreeEdited(treeId, LocalTree.capture(gedcom))
            }
            host.refreshScreens()
        }
        return Outcome.Done
    }

    /** True while the person still has the media of the queued document file: the user may remove it before the send. */
    private suspend fun stillQueued(treeId: Int, personId: String, fileName: String): Boolean = host.edit(treeId) { gedcom ->
        gedcom.people.orEmpty().firstOrNull { it.id == personId }?.media.orEmpty()
            .any { it.file?.substringAfterLast('/') == fileName && GeniMapper.getTag(it, DocumentSync.QUEUED_TAG) != null }
    }

    /** True if the link rules still resolve the person (as the tree is saved) to [profileId]; anything that cannot be verified counts as no. */
    private suspend fun documentOwnerMatches(treeId: Int, profileId: String, personId: String): Boolean {
        val person = try {
            host.savedPerson(treeId, personId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return false
        return resolvesTo(treeId, profileId, person)
    }

    /** Deletes the document on Geni; already gone there counts as done. A repeat is safe. */
    private suspend fun deleteDocument(job: UploadJob): Outcome {
        val documentId = job.geniId ?: return Outcome.Failed("no Geni document ID")
        try {
            client.deleteDocument(documentId)
        } catch (e: GeniApiException) {
            if (e.code != 404) throw e
        }
        // Geni has deleted it: from now no listing or download may attach it again
        documents.guard.confirm(job.treeId, documentId)
        bestEffort {
            if (documents.deletedOnGeni(job.treeId, documentId) > 0) host.refreshScreens()
        }
        return Outcome.Done
    }

    /** Tags the profile in the document, then downloads it for that person (never a second time for a file already there). */
    private suspend fun tagDocument(job: UploadJob): Outcome {
        val documentId = job.geniId ?: return Outcome.Failed("no Geni document ID")
        val profileId = job.params.firstOrNull { it.first == "profile" }?.second ?: return Outcome.Failed("no Geni profile ID")
        client.tagDocument(documentId, profileId)
        bestEffort {
            val personId = job.personGedcomId ?: return@bestEffort
            val document = client.document(documentId) ?: return@bestEffort
            if (documents.attach(job.treeId, profileId, personId, document)) host.refreshScreens()
        }
        return Outcome.Done
    }

    /** Removes the profile from the document's tags; a document or tag already gone counts as done. The document stays on Geni for its other tags. */
    private suspend fun untagDocument(job: UploadJob): Outcome {
        val documentId = job.geniId ?: return Outcome.Failed("no Geni document ID")
        val profileId = job.params.firstOrNull { it.first == "profile" }?.second ?: return Outcome.Failed("no Geni profile ID")
        try {
            client.untagDocument(documentId, profileId)
        } catch (e: GeniApiException) {
            if (e.code != 404) throw e
        }
        bestEffort {
            val personId = job.personGedcomId ?: return@bestEffort
            if (documents.removeLocal(job.treeId, profileId, personId, documentId, detachIfEdited = true)) host.refreshScreens()
        }
        return Outcome.Done
    }

    /** Message when the answer to a video upload was lost: Geni may or may not have stored it. */
    private val checkVideo = "check on Geni whether the video was added, then retry or dismiss"

    /**
     * Sends the video file of a person to its Geni profile (Geni tags the profile itself), then links it and tags the media in the tree.
     * Like a photo or an add, once the request may have reached Geni it is never sent again by itself.
     */
    private suspend fun addVideo(job: UploadJob): Outcome {
        val treeId = job.treeId
        val profileId = job.geniId ?: return Outcome.Failed("no Geni ID")
        val personId = job.personGedcomId ?: return Outcome.Failed("no person")
        val fileName = job.params.firstOrNull { it.first == "file" }?.second
        if (fileName.isNullOrEmpty() || fileName == "." || fileName == ".." || '/' in fileName || '\\' in fileName)
            return Outcome.Failed("the video file name is not a plain file name")
        if (VideoTypes.contentTypeFor(fileName) == null) return Outcome.Failed("Geni video upload takes only MP4 files")
        // Already uploaded (a finished job run again): never send a second copy
        val stored = store.photoLinks(treeId, profileId).firstOrNull { it.fileName == fileName && VideoSync.isVideoId(it.geniPhotoId) }
        if (stored != null) {
            // The app stopped after the link and before the tree edit: finish the media from the stored link, send nothing
            bestEffort { completeVideoMedia(treeId, personId, fileName, stored.geniPhotoId, null) }
            return Outcome.Done
        }
        if (!documentOwnerMatches(treeId, profileId, personId)) return Outcome.Deferred
        // The user may have removed the media meanwhile: the file is no longer wanted on Geni
        if (!stillQueuedVideo(treeId, personId, fileName)) return Outcome.Failed("the video was removed from this device before it was sent; dismiss this change")
        val file = File(host.mediaDir(treeId), fileName)
        if (!file.isFile) return Outcome.Failed("the video file is missing: $fileName")
        if (file.length() > VideoTypes.MAX_UPLOAD_BYTES) return Outcome.Failed("the video is larger than ${VideoTypes.MAX_UPLOAD_BYTES / 1_000_000.0} MB, which Geni does not take; dismiss this change")
        val title = job.params.firstOrNull { it.first == "title" }?.second
        val description = job.params.firstOrNull { it.first == "description" }?.second
        val bytes = try {
            withContext(Dispatchers.IO) { file.readBytes() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (e is Error && e !is OutOfMemoryError) throw e
            return Outcome.Failed("cannot read the video: ${e.message ?: e.javaClass.simpleName}")
        }
        val video: GeniVideo = try {
            client.addVideo(profileId, fileName, title, description, bytes) { documentOwnerMatches(treeId, profileId, personId) && stillQueuedVideo(treeId, personId, fileName) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GeniSendRejectedException) {
            return Outcome.Deferred
        } catch (e: GeniAuthRequiredException) {
            return Outcome.NeedsLogin
        } catch (e: GeniApiException) {
            if (e.code == 429) return Outcome.Retry("HTTP 429")
            return refused(e, checkVideo)
        } catch (e: UnknownHostException) {
            return Outcome.Retry("offline: ${e.message}")
        } catch (e: ConnectException) {
            return Outcome.Retry("offline: ${e.message}")
        } catch (e: NoRouteToHostException) {
            return Outcome.Retry("offline: ${e.message}")
        } catch (e: Exception) {
            return Outcome.Failed("connection lost while sending the video; $checkVideo")
        }
        // The link first: once stored, this file is never sent again; the tag in the tree follows
        try {
            store.savePhotoLink(PhotoLink(treeId, profileId, video.id, null, false, VideoSync.marker(video), fileName, PhotoState.DOWNLOADED))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Outcome.Failed("Geni stored ${video.id} but the app could not save the link (${e.message}); $checkVideo")
        }
        bestEffort { completeVideoMedia(treeId, personId, fileName, video.id, VideoSync.details(video)) }
        return Outcome.Done
    }

    /** Gives the queued media of [fileName] its Geni video ID and clears the queued mark; [details] (when known) fill title, description and date. */
    private suspend fun completeVideoMedia(treeId: Int, personId: String, fileName: String, videoId: String, details: PhotoDetails?) {
        host.edit(treeId) { gedcom ->
            val media = gedcom.people.orEmpty().firstOrNull { it.id == personId }?.media.orEmpty()
                .firstOrNull { it.file?.substringAfterLast('/') == fileName && GeniMapper.getTag(it, VideoSync.QUEUED_TAG) != null }
            if (media != null) {
                GeniMapper.setTag(media, VideoSync.VIDEO_TAG, videoId)
                GeniMapper.setTag(media, VideoSync.QUEUED_TAG, null)
                if (details != null) PhotoDetails.apply(media, details)
            }
            onTreeEdited(treeId, LocalTree.capture(gedcom))
        }
        host.refreshScreens()
    }

    /** True while the person still has the media of the queued video file: the user may remove it before the send. */
    private suspend fun stillQueuedVideo(treeId: Int, personId: String, fileName: String): Boolean = host.edit(treeId) { gedcom ->
        gedcom.people.orEmpty().firstOrNull { it.id == personId }?.media.orEmpty()
            .any { it.file?.substringAfterLast('/') == fileName && GeniMapper.getTag(it, VideoSync.QUEUED_TAG) != null }
    }

    /** Deletes the video on Geni; already gone there counts as done. A repeat is safe. */
    private suspend fun deleteVideo(job: UploadJob): Outcome {
        val videoId = job.geniId ?: return Outcome.Failed("no Geni video ID")
        try {
            client.deleteVideo(videoId)
        } catch (e: GeniApiException) {
            if (e.code != 404) throw e
        }
        // Geni has deleted it: from now no listing or download may attach it again
        videos.guard.confirm(job.treeId, videoId)
        bestEffort {
            if (videos.deletedOnGeni(job.treeId, videoId) > 0) host.refreshScreens()
        }
        return Outcome.Done
    }

    /** Tags the profile in the video, then downloads it for that person (never a second time for a file already there). */
    private suspend fun tagVideo(job: UploadJob): Outcome {
        val videoId = job.geniId ?: return Outcome.Failed("no Geni video ID")
        val profileId = job.params.firstOrNull { it.first == "profile" }?.second ?: return Outcome.Failed("no Geni profile ID")
        client.tagVideo(videoId, profileId)
        bestEffort {
            val personId = job.personGedcomId ?: return@bestEffort
            val video = client.video(videoId) ?: return@bestEffort
            if (videos.attach(job.treeId, profileId, personId, video)) host.refreshScreens()
        }
        return Outcome.Done
    }

    /** Removes the profile from the video's tags; a video or tag already gone counts as done. The video stays on Geni for its other tags. */
    private suspend fun untagVideo(job: UploadJob): Outcome {
        val videoId = job.geniId ?: return Outcome.Failed("no Geni video ID")
        val profileId = job.params.firstOrNull { it.first == "profile" }?.second ?: return Outcome.Failed("no Geni profile ID")
        try {
            client.untagVideo(videoId, profileId)
        } catch (e: GeniApiException) {
            if (e.code != 404) throw e
        }
        bestEffort {
            val personId = job.personGedcomId ?: return@bestEffort
            if (videos.removeLocal(job.treeId, profileId, personId, videoId, detachIfEdited = true)) host.refreshScreens()
        }
        return Outcome.Done
    }

    /**
     * True if the saved tree still gives the photo to the person, and the link rules still resolve that person to [profileId].
     * Anything that cannot be verified (unreadable tree, missing person, ambiguous or other link) counts as no.
     */
    private suspend fun ownerStillMatches(treeId: Int, profileId: String, personId: String, fileName: String): Boolean {
        val person = try {
            host.savedPerson(treeId, personId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return false
        if (person.media.none { it.file == fileName && it.geniPhotoId == null }) return false
        return resolvesTo(treeId, profileId, person)
    }

    /** True if the link rules resolve [person] to [profileId] without doubt; anything that cannot be verified counts as no. */
    private suspend fun resolvesTo(treeId: Int, profileId: String, person: LocalPerson): Boolean {
        val personId = person.gedcomId
        val (tagged, untagged) = try {
            person.geniId?.let { store.link(treeId, it) } to (if (person.geniId == null) store.linkByGedcomId(treeId, personId) else null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return false // A database error is not a verified owner
        }
        val match = matchLink(person.gedcomId, person.geniId, "profile-", { tagged }, { untagged }, person.addIdentity) { sameProfile(it, person) }
        return match is LinkMatch.Linked && match.link.geniId == profileId
    }

    /** Merges what Geni changed since the snapshot into the tree; a conflict, a retry or null to go on. */
    private suspend fun mergeGeniChanges(treeId: Int, geniId: String): Outcome? {
        val link = store.link(treeId, geniId) ?: return null
        val snapshot = link.snapshot ?: return null
        val isProfile = geniId.startsWith("profile-")
        val (raw, updatedAt) = if (isProfile) {
            val (profile, raw) = client.profiles(listOf(geniId))[geniId] ?: return null
            raw to profile.updatedAt
        } else {
            val (_, raw) = client.unions(listOf(geniId))[geniId] ?: return null
            raw to link.geniUpdatedAt
        }
        // Deleted or merged on Geni: only the user can say what happens to the edits
        if (isProfile && gson.fromJson(raw, GeniProfile::class.java).deleted == true) return Outcome.Conflict(listOf(GONE))
        val changed = if (isProfile) ProfileFields.ofSnapshot(snapshot) != ProfileFields.ofSnapshot(raw)
        else UnionFields.ofSnapshot(snapshot) != UnionFields.ofSnapshot(raw)
        if (!changed) return null
        val conflicts = host.edit(treeId) { gedcom ->
            val conflicts = if (isProfile) {
                val person = gedcom.people.orEmpty().firstOrNull { it.id == link.gedcomId } ?: return@edit null
                val geni = gson.fromJson(raw, GeniProfile::class.java)
                val result = threeWay(ProfileFields.ofSnapshot(snapshot)!!, ProfileFields.of(person), ProfileFields.ofSnapshot(raw)!!)
                result.conflicts.map { it.name }.ifEmpty {
                        GeniMapper.applyProfile(gedcom, person, geni, gson.fromJson(snapshot, GeniProfile::class.java), result.local)
                        emptyList()
                    }
            } else {
                val family = gedcom.families.orEmpty().firstOrNull { it.id == link.gedcomId } ?: return@edit null
                val geni = gson.fromJson(raw, GeniUnion::class.java)
                val result = threeWay(UnionFields.ofSnapshot(snapshot)!!, UnionFields.of(family), UnionFields.ofSnapshot(raw)!!)
                result.conflicts.map { it.name }.ifEmpty {
                        GeniMapper.applyUnion(gedcom, family, geni, gson.fromJson(snapshot, GeniUnion::class.java), result.local, personFor = GeniMapper.peopleByGeniId(gedcom))
                        emptyList()
                    }
            }
            if (conflicts.isEmpty()) onTreeEdited(treeId, LocalTree.capture(gedcom))
            conflicts
        } ?: return Outcome.Failed("the record is no longer in the tree")
        if (conflicts.isNotEmpty()) {
            // A load may have stored a newer base during the check: compare again against it
            if (store.link(treeId, geniId)?.snapshot != snapshot) return Outcome.Retry("the snapshot changed during the check")
            return Outcome.Conflict(conflicts)
        }
        host.refreshScreens()
        // Geni's version is now merged: it is the new base. A load that stored another one meanwhile makes this run again
        if (!store.updateSnapshot(treeId, geniId, snapshot, raw, updatedAt)) return Outcome.Retry("the snapshot changed during the check")
        return null
    }

    /**
     * The only parent of a family that has no union on Geni yet: profile-X/add-child creates the union.
     * With two parents the child must wait for (or fail with) the couple's union, never go under one parent alone.
     */
    private suspend fun singleParent(job: UploadJob): GeniLink? {
        val partners = job.anchors.filter { it.startsWith("partner:") }
        if (partners.size != 1) return null
        return store.linkByGedcomId(job.treeId, partners[0].substringAfter(':'))?.takeIf { it.geniId.startsWith("profile-") }
    }

    /**
     * Fetches the full Geni version of a linked record (write responses lack fields) and stores it as the snapshot.
     * A load may store a newer snapshot during the fetch: the write happens only over the snapshot read before it,
     * else the record is fetched again; after a few conflicts it throws, so an update is retried later.
     */
    private suspend fun refreshSnapshot(treeId: Int, geniId: String): Boolean {
        repeat(3) {
            val before = store.link(treeId, geniId) ?: return false
            val written = if (geniId.startsWith("profile-")) {
                val (profile, raw) = client.profiles(listOf(geniId))[geniId] ?: return false
                store.updateSnapshot(treeId, geniId, before.snapshot, raw, profile.updatedAt)
            } else {
                val (_, raw) = client.unions(listOf(geniId))[geniId] ?: return false
                store.updateSnapshot(treeId, geniId, before.snapshot, raw, before.geniUpdatedAt)
            }
            if (written) return true
        }
        throw SnapshotConflict()
    }

    private suspend fun bestEffort(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The change itself is on Geni; the snapshot comes with the next load
        }
    }

    /** The message of a Geni error body like {"error":{"message":"Access Denied"}}, else the body itself (shortened). */
    /** Geni answers 500 "Unsupported locale: <code>" for a name locale it does not take, and the job sent `names[<code>]`. */
    private fun refusesSentLocale(e: GeniApiException, params: List<Pair<String, String>>): Boolean {
        if (e.code != 500) return false
        // Geni's words: "Unsupported locale: `chr`. A list of valid locale can be found at: ..." (sandbox, 2026-12-05)
        val code = Regex("^Unsupported locale:\\s*`?([A-Za-z0-9_-]+)`?(?:[.\\s]|$)", RegexOption.IGNORE_CASE).find(geniMessage(e.message).trim())?.groupValues?.get(1) ?: return false
        return params.any { (key, _) -> key.startsWith("names[$code][") }
    }

    /** "HTTP 500", with Geni's own message when it sent one. */
    private fun retryReason(e: GeniApiException): String {
        val message = runCatching {
            JsonParser.parseString(e.message).asJsonObject.getAsJsonObject("error").get("message").asString
        }.getOrNull()?.ifBlank { null }
        return if (message == null) "HTTP ${e.code}" else "HTTP ${e.code}: ${message.take(200)}"
    }

    /** Geni's refusal [e] in its own words, with [advice] on what to check first. */
    private fun refused(e: GeniApiException, advice: String? = null) =
        Outcome.Failed(listOfNotNull(geniMessage(e.message), advice).joinToString("; ")).apply { geniCode = e.code }

    private fun geniMessage(body: String?): String {
        val message = runCatching {
            JsonParser.parseString(body).asJsonObject.getAsJsonObject("error").get("message").asString
        }.getOrNull()
        return message ?: body?.take(200)?.ifBlank { null } ?: "Geni refused the change"
    }
}
