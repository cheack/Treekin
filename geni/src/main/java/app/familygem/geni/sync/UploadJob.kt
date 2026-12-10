package app.familygem.geni.sync

enum class JobKind { UPDATE_PROFILE, UPDATE_UNION, ADD_PARTNER, ADD_CHILD, DELETE_PROFILE, ADD_PHOTO, DELETE_PHOTO, UPDATE_PHOTO, TAG_PHOTO, UNTAG_PHOTO, SET_MAIN_PHOTO,
    ADD_DOCUMENT, DELETE_DOCUMENT, UPDATE_DOCUMENT, TAG_DOCUMENT, UNTAG_DOCUMENT,
    ADD_VIDEO, DELETE_VIDEO, UPDATE_VIDEO, TAG_VIDEO, UNTAG_VIDEO }

/** PENDING runs; FAILED waits for the user; DISMISSED is hidden and kept so the same change is not planned again. */
enum class JobState {
    PENDING, SENDING, FAILED, DISMISSED,
    /** Geni changed the same fields meanwhile: waits for the user to choose, never runs by itself. */
    CONFLICT
}

/**
 * A change waiting to be uploaded to Geni. One job per record, identified by [key] within the tree:
 * `profile:<geniId>`, `union:<geniId>`, `add:<personGedcomId>`, `delete:<geniId>`, `delphoto:<photoId>`, `updphoto:<photoId>`, `tags:<photoId>:<profileId>`, `mainphoto:<profileId>`, `photo:<personGedcomId>:<fileName>`, `doc:<personGedcomId>:<fileName>`, `deldoc:<documentId>`, `upddoc:<documentId>`, `doctags:<documentId>:<profileId>`, `vid:<personGedcomId>:<fileName>`, `delvid:<videoId>`, `updvid:<videoId>` or `vidtags:<videoId>:<profileId>`.
 * @param anchors For adds: relatives to attach the new profile to, as "child:<gedcomId>" or "partner:<gedcomId>"
 * @param params Form parameters for Geni; an UPDATE_PHOTO has the details it started from and the wanted ones as `base:<FIELD>` and `want:<FIELD>` pairs (see [app.familygem.geni.map.PhotoDetails.toParams]); an add of an adopted or foster child also has [MODIFIER_PARAM]
 * An ADD_DOCUMENT has the profile as [geniId] and `file` (plain name in the tree's media folder), `content_type`, `title` and `description` as params; an UPDATE_DOCUMENT works like an UPDATE_PHOTO. Videos work the same way as documents (ADD_VIDEO has `content_type` video/mp4).
 * A TAG_PHOTO or UNTAG_PHOTO (a TAG_DOCUMENT or UNTAG_DOCUMENT likewise) has the photo as [geniId] and the profile as `profile` param; a SET_MAIN_PHOTO has the profile as [geniId] and `photo_id`.
 * @param label What the user sees in the list of failed changes
 * @param localHash Hash of the local projection the job was planned from
 * @param confirmedByProfileId For deletes: the Geni account (its profile ID) that confirmed it; null for jobs from before this was recorded
 * @param version Increased on every change of the job, so a finished upload does not delete a newer version
 * @param paramsFormat How the params were made: 0 for jobs queued before places were structured, whose `place_name` change also
 *  carries empty city, county, state and country; [CURRENT_PARAMS_FORMAT] for jobs that send only the parts that changed
 */
data class UploadJob(
    val id: Long = 0,
    val treeId: Int,
    val key: String,
    val kind: JobKind,
    val geniId: String? = null,
    val personGedcomId: String? = null,
    val familyGedcomId: String? = null,
    val anchors: List<String> = emptyList(),
    val params: List<Pair<String, String>>,
    val label: String,
    val localHash: Int,
    val state: JobState = JobState.PENDING,
    val error: String? = null,
    val version: Int = 0,
    val confirmedByProfileId: String? = null,
    val paramsFormat: Int = CURRENT_PARAMS_FORMAT
) {
    internal val addIdentity: String? get() = params.firstOrNull { it.first == ADD_IDENTITY_PARAM }?.second

    /** The params to send: a job of format 0 does not clear the structured parts its place edit never meant to clear. */
    fun paramsToSend(): List<Pair<String, String>> {
        if (paramsFormat >= CURRENT_PARAMS_FORMAT) return params.filterNot { it.first == ADD_IDENTITY_PARAM }
        val renamed = params.filter { it.first.endsWith("[location][place_name]") }.map { it.first.removeSuffix("[location][place_name]") }.toSet()
        return params.filterNot { (key, value) ->
            key == ADD_IDENTITY_PARAM || (value.isEmpty() && LEGACY_CLEARS.any { part -> renamed.any { key == "$it[location][$part]" } })
        }
    }

    /** The params that describe the profile: without the modifier, which only tells Geni how the add links the child. */
    fun profileParams(): List<Pair<String, String>> = paramsToSend().filter { it.first != MODIFIER_PARAM }

    companion object {
        /** Local identity of a new person, kept in the queued draft and stripped from the request. */
        internal const val ADD_IDENTITY_PARAM = "local:add_identity"
        /** Geni's lineage of a new child ("adopt" or "foster"), sent with the add only; a birth child has none. */
        const val MODIFIER_PARAM = "relationship_modifier"
        /** Prefixes of the params of an UPDATE_PHOTO: the details it started from and the ones it wants. */
        const val BASE_PREFIX = "base:"
        const val WANT_PREFIX = "want:"
        const val CURRENT_PARAMS_FORMAT = 1
        private val LEGACY_CLEARS = listOf("city", "county", "state", "country")
    }
}

/** Jobs keyed by a file: `photo:`, `doc:` and `vid:` keys end with the file name the user chose, which may hold a person's name. */
private val FILE_KEYS = listOf("photo:", "doc:", "vid:")

/** [key] safe for the app log and reports: a file name is replaced by `[file]`; IDs stay. */
fun logKey(key: String): String {
    if (FILE_KEYS.none { key.startsWith(it) }) return key
    val parts = key.split(':', limit = 3)
    return if (parts.size < 3) key else "${parts[0]}:${parts[1]}:[file]"
}
