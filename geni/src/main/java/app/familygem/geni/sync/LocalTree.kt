package app.familygem.geni.sync

import app.familygem.geni.map.GeniMapper
import app.familygem.geni.map.ProfileFields
import app.familygem.geni.map.UnionFields
import org.folg.gedcom.model.Gedcom
import java.util.concurrent.atomic.AtomicLong

/** A person of a saved tree, reduced to what the upload planner needs. */
data class LocalPerson(
    val gedcomId: String,
    val geniId: String?,
    val label: String,
    val fields: ProfileFields,
    val media: List<LocalMedia> = emptyList(),
    val addIdentity: String? = null
)

/** An inline media of a person: [file] is the plain file name, [geniPhotoId] is set once the photo is on Geni. */
data class LocalMedia(val file: String, val title: String?, val geniPhotoId: String?)

/**
 * A family of a saved tree: partners (husbands then wives) and children by GEDCOM ID.
 * @param lineages The lineage of the children in this family that are not birth children: child's GEDCOM ID to Geni's
 * `relationship_modifier` ("adopt" or "foster"), from the `PEDI` of the child's link to this family
 */
data class LocalFamily(
    val gedcomId: String,
    val geniId: String?,
    val partners: List<String>,
    val children: List<String>,
    val fields: UnionFields,
    val lineages: Map<String, String> = emptyMap()
)

/**
 * Snapshot of a saved tree taken on the saving thread, so planning can run later without touching the live tree.
 * @param stamp Order of the capture: captures are planned in background and may arrive out of order
 */
data class LocalTree(val people: List<LocalPerson>, val families: List<LocalFamily>, val stamp: Long = 0) {
    companion object {
        private val captures = AtomicLong()
        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")

        /** One person reduced to what the planner needs (also used to read a saved person alone). */
        fun capturePerson(person: org.folg.gedcom.model.Person): LocalPerson {
            val fields = ProfileFields.of(person)
            val label = listOfNotNull(fields.given, fields.surname).joinToString(" ").ifEmpty { person.id }
            val media = person.media.orEmpty().mapNotNull { m ->
                if (m.file?.contains("://") != false) return@mapNotNull null // Not a file of this device
                // A photo deleted on Geni that stays here is not sent back.
                // A Geni document or video (or one queued for upload) is never a photo, even a scan saved as a JPEG
                if (GeniMapper.getTag(m, PhotoSync.DETACHED_TAG) != null || GeniMapper.getTag(m, DocumentSync.DOCUMENT_TAG) != null || GeniMapper.getTag(m, DocumentSync.QUEUED_TAG) != null ||
                    GeniMapper.getTag(m, DocumentSync.DETACHED_TAG) != null ||
                    GeniMapper.getTag(m, VideoSync.VIDEO_TAG) != null || GeniMapper.getTag(m, VideoSync.QUEUED_TAG) != null ||
                    GeniMapper.getTag(m, VideoSync.DETACHED_TAG) != null) return@mapNotNull null
                // Only a plain file name of the tree's media folder, and only an image, is a candidate
                if ('/' in m.file || '\\' in m.file || m.file.isEmpty()) return@mapNotNull null
                if (m.file.substringAfterLast('.', "").lowercase() !in IMAGE_EXTENSIONS) return@mapNotNull null
                val file = m.file
                LocalMedia(file, m.title, GeniMapper.getTag(m, PhotoSync.PHOTO_TAG))
            }
            return LocalPerson(person.id, GeniMapper.getGeniId(person), label, fields, media, GeniMapper.getTag(person, GeniMapper.ADD_IDENTITY_TAG))
        }

        /** Geni's modifier of each adopted or foster child of the family, by the type on the child's own link to it. */
        private fun lineages(family: org.folg.gedcom.model.Family, people: Map<String, org.folg.gedcom.model.Person>): Map<String, String> =
            family.childRefs.orEmpty().mapNotNull { childRef ->
                val type = people[childRef.ref]?.parentFamilyRefs.orEmpty().firstOrNull { it.ref == family.id }?.relationshipType
                when (type) {
                    "adopted" -> childRef.ref to "adopt"
                    "foster" -> childRef.ref to "foster"
                    else -> null
                }
            }.toMap()

        fun capture(gedcom: Gedcom): LocalTree = capture(gedcom, captures.incrementAndGet())

        /** A save captured after the read began takes precedence over this snapshot. */
        fun captureSaved(read: () -> Gedcom): LocalTree {
            val stamp = captures.incrementAndGet()
            return capture(read(), stamp)
        }

        private fun capture(gedcom: Gedcom, stamp: Long): LocalTree {
            val byId = gedcom.people.orEmpty().associateBy { it.id }
            return LocalTree(
                stamp = stamp,
                people = gedcom.people.orEmpty().map { capturePerson(it) },
                families = gedcom.families.orEmpty().map { family ->
                    LocalFamily(
                        gedcomId = family.id,
                        geniId = GeniMapper.getGeniId(family),
                        partners = family.husbandRefs.orEmpty().map { it.ref } + family.wifeRefs.orEmpty().map { it.ref },
                        children = family.childRefs.orEmpty().map { it.ref },
                        fields = UnionFields.of(family),
                        lineages = lineages(family, byId)
                    )
                }
            )
        }
    }
}
