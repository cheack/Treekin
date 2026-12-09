package app.familygem.geni.media

import android.content.Context
import app.familygem.R
import app.familygem.U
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

/** A record the media belongs to. [person] is set for a person, who gets a portrait row; the others show [name] under [kind]. */
class MediaUser(val record: Any, val name: String, val details: String?, val kind: String?, val person: Person?)

/** A label and value of the media's facts. */
class MediaFact(val label: String, val value: String)

/** Everything the Media card shows. [users] are the records using a shared media, or the record a simple media is inside of. */
class MediaCard(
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
        return MediaCard(
            media = media,
            shared = media.id != null,
            primary = media.primary == "Y",
            fileType = fileType(media),
            title = media.title?.trim()?.ifEmpty { null },
            facts = facts,
            notes = notes,
            usersTitle = if (media.id != null) R.string.used_by else GR.string.geni_media_belongs_to,
            users = leaders.map { user(context, gedcom, it) },
            options = options
        )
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
