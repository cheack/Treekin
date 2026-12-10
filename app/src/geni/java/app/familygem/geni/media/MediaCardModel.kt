package app.familygem.geni.media

import android.content.Context
import app.familygem.R
import app.familygem.U
import app.familygem.geni.api.GeniTagged
import app.familygem.geni.map.GeniMapper
import app.familygem.geni.profile.ProfileOverviewModel
import app.familygem.util.FamilyUtil
import app.familygem.visitor.MediaReferences
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Media
import org.folg.gedcom.model.Note
import org.folg.gedcom.model.Person
import org.folg.gedcom.model.Source
import app.familygem.geni.R as GR

/**
 * A record the media belongs to. [person] is set for a person, who gets a portrait row; the others show [name] under [kind].
 * A profile tagged on Geni that is not in the tree has its [record] a [GeniTagged] and opens [geniUrl], its page on Geni, if any.
 */
class MediaUser(val record: Any, val name: String, val details: String?, val kind: String?, val person: Person?, val geniUrl: String? = null)

/** A label and value of the media's facts. */
class MediaFact(val label: String, val value: String)

/**
 * Everything the Media card shows. [users] are the records using a shared media, or the record a simple media is inside of;
 * for a Geni photo, document or video ([tagged] true) they are followed by everyone else of the tree tagged in it on Geni.
 */
data class MediaCard(
    val media: Media,
    val shared: Boolean,
    val primary: Boolean,
    /** "JPG", "PDF": the media's format, or else its file extension. */
    val fileType: String?,
    val title: String?,
    val facts: List<MediaFact>,
    val notes: List<Note>,
    val usersTitle: Int,
    val users: List<MediaUser>,
    /** How many of [users] are the records the media belongs to; the rest are the others tagged in it. */
    val ownCount: Int,
    /** The Geni ID of a photo, document or video synced from Geni; its [users] are then everyone tagged in it. */
    val geniId: String?,
    /** A note under the tagged people: set while they are only the ones of this tree, because Geni's tags could not be read. */
    val tagsNote: Int? = null,
    /** The image options of the old screen: a media inside a source shows the source placeholder. */
    val options: Int
)

object MediaCardModel {

    /** [inside] is the record the old screen lists for a simple media opened alone, or null. */
    fun build(context: Context, gedcom: Gedcom, media: Media, options: Int, inside: Any?): MediaCard {
        val facts = mutableListOf<MediaFact>()
        fun fact(label: Int, value: String?) {
            if (!value.isNullOrBlank()) facts += MediaFact(context.getString(label), value.trim())
        }
        fact(R.string.type, media.type)
        fact(R.string.file, media.file?.replace('\\', '/')?.trimEnd('/')?.substringAfterLast('/'))
        val notes = media.noteRefs.mapNotNull { it.getNote(gedcom) } + media.notes
        val leaders: List<Any> = if (media.id != null) MediaReferences(gedcom, media, false).leaders.toList() else listOfNotNull(inside)
        val others = taggedOthers(gedcom, media, leaders)
        val geniId = geniId(media)
        return MediaCard(
            media = media,
            shared = media.id != null,
            primary = media.primary == "Y",
            fileType = fileType(media),
            title = media.title?.trim()?.ifEmpty { null },
            facts = facts,
            notes = notes,
            usersTitle = if (others != null) GR.string.geni_media_tagged else if (media.id != null) R.string.used_by else GR.string.geni_media_belongs_to,
            users = (leaders + others.orEmpty()).map { user(context, gedcom, it) },
            ownCount = leaders.size,
            geniId = geniId,
            options = options
        )
    }

    /**
     * [card] with its tagged people as Geni lists them ([tags]): the records the media belongs to, then the people of the tree tagged in it,
     * then the profiles not in the tree, each by name.
     */
    fun withGeniTags(context: Context, gedcom: Gedcom, card: MediaCard, tags: List<GeniTagged>): MediaCard {
        val own = card.users.take(card.ownCount)
        val byGeniId = gedcom.people.orEmpty().mapNotNull { person -> GeniMapper.getGeniId(person)?.let { it to person } }.toMap()
        val inTree = tags.mapNotNull { byGeniId[it.id] }.distinct().filter { person -> own.none { it.person === person } }
            .sortedBy { U.properName(it).lowercase() }
        val outside = tags.filter { it.id !in byGeniId }.sortedBy { it.name.orEmpty().lowercase() }.map {
            MediaUser(it, it.name ?: "[" + context.getString(R.string.no_name) + "]", context.getString(GR.string.geni_media_tagged_outside), null, null,
                it.profileUrl)
        }
        return card.copy(users = own + inTree.map { user(context, gedcom, it) } + outside, tagsNote = null)
    }

    /** [card] keeping the tagged people of the tree only, with the note that says so. */
    fun withoutGeniTags(card: MediaCard): MediaCard = card.copy(tagsNote = GR.string.geni_media_tagged_note)

    /** The Geni ID of a photo, document or video synced from Geni; null for any other media. */
    fun geniId(media: Media): String? = GENI_IDS.firstNotNullOfOrNull { GeniMapper.getTag(media, it) }

    private val GENI_IDS = listOf(
        app.familygem.geni.sync.PhotoSync.PHOTO_TAG, app.familygem.geni.sync.DocumentSync.DOCUMENT_TAG, app.familygem.geni.sync.VideoSync.VIDEO_TAG
    )

    /**
     * For a media synced from Geni: the other people of [gedcom], besides [leaders], who hold the same Geni photo, document or video,
     * that is who are tagged in it, by name. Null for any other media. Sync gives each tagged profile of the tree its own copy of the media.
     */
    fun taggedOthers(gedcom: Gedcom, media: Media, leaders: List<Any>): List<Person>? {
        val (tag, id) = GENI_IDS.firstNotNullOfOrNull { tag -> GeniMapper.getTag(media, tag)?.let { tag to it } } ?: return null
        return gedcom.people.orEmpty().filter { person ->
            leaders.none { it === person } && person.media.orEmpty().any { GeniMapper.getTag(it, tag) == id }
        }.sortedBy { U.properName(it).lowercase() }
    }

    fun fileType(media: Media): String? {
        media.format?.trim()?.takeIf { it.isNotEmpty() }?.let { return it.uppercase() }
        val name = media.file?.replace('\\', '/')?.trimEnd('/')?.substringAfterLast('/') ?: return null
        val dot = name.lastIndexOf('.')
        return if (dot > 0 && dot < name.length - 1) name.substring(dot + 1).uppercase() else null
    }

    private fun user(context: Context, gedcom: Gedcom, record: Any): MediaUser = when (record) {
        is Person -> MediaUser(record, U.properName(record), ProfileOverviewModel.lifespan(context, record), null, record)
        is Family -> MediaUser(record, FamilyUtil.writeMembers(context, gedcom, record), null, context.getString(R.string.family), null)
        is Source -> MediaUser(record, record.title ?: record.abbreviation ?: record.id.orEmpty(), null, context.getString(R.string.source), null)
        is Note -> MediaUser(record, record.value.orEmpty().lineSequence().firstOrNull().orEmpty(), null, context.getString(R.string.note), null)
        is Media -> MediaUser(record, record.title ?: record.file.orEmpty(), null, context.getString(R.string.media), null)
        else -> MediaUser(record, record.javaClass.simpleName, null, null, null)
    }
}
