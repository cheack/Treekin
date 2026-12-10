package app.familygem.geni.ui

import android.content.Context
import app.familygem.geni.R

/**
 * A sync failure in the user's language. The queue stores its reasons in English (the jobs of older versions too), as clauses joined
 * by "; ": each clause the app writes is matched here and shown from the string resources; any other clause (Geni's own message)
 * stays as it came. Keep the patterns in step with the texts in `Uploader`, `SyncQueue` and `ConflictResolver`.
 */
object SyncErrorText {

    fun of(context: Context, stored: String?): String? = translate(stored) { id, args -> context.getString(id, *args) }

    /** [stored] with every known clause from [string]; the first letter upper case. */
    fun translate(stored: String?, string: (Int, Array<out Any>) -> String): String? {
        if (stored.isNullOrBlank()) return stored
        val text = clauses(stored).joinToString("; ") { clause(it.trim(), string) }
        return text.replaceFirstChar { it.uppercaseChar() }
    }

    /** Split at "; " but not inside parentheses (an exception message in "(...)" may hold one). */
    private fun clauses(text: String): List<String> {
        val out = mutableListOf<String>()
        var depth = 0
        var start = 0
        var i = 0
        while (i < text.length) {
            when (text[i]) {
                '(' -> depth++
                ')' -> if (depth > 0) depth--
                ';' -> if (depth == 0 && text.startsWith("; ", i)) {
                    out += text.substring(start, i)
                    start = i + 2
                    i++
                }
            }
            i++
        }
        out += text.substring(start)
        return out
    }

    private val EXACT = mapOf(
        "the app stopped while adding" to R.string.geni_sync_err_stopped_adding,
        "check on Geni whether it was created, then retry or dismiss" to R.string.geni_sync_err_check_created,
        "check on Geni whether the person was created, then retry or dismiss" to R.string.geni_sync_err_check_person,
        "check on Geni whether the photo was added, then retry or dismiss" to R.string.geni_sync_err_check_photo,
        "check on Geni whether the document was added, then retry or dismiss" to R.string.geni_sync_err_check_document,
        "check on Geni whether the video was added, then retry or dismiss" to R.string.geni_sync_err_check_video,
        "sent, but Geni stored a different value" to R.string.geni_sync_err_different_value,
        "check the profile on Geni" to R.string.geni_sync_err_check_profile,
        "not deleted: it was confirmed under another Geni account" to R.string.geni_sync_err_other_account,
        "sign in to that account, then retry" to R.string.geni_sync_err_sign_in_that,
        "not deleted: it was queued before the account was recorded" to R.string.geni_sync_err_not_confirmed,
        "choose Delete on Geni for this person again" to R.string.geni_sync_err_delete_again,
        "dismiss this change" to R.string.geni_sync_err_dismiss,
        "retry replaces it with your text" to R.string.geni_sync_err_retry_replaces,
        "connection lost while adding" to R.string.geni_sync_err_lost_adding,
        "connection lost while sending the photo" to R.string.geni_sync_err_lost_photo,
        "connection lost while sending the document" to R.string.geni_sync_err_lost_document,
        "connection lost while sending the video" to R.string.geni_sync_err_lost_video,
        "unexpected answer from Geni" to R.string.geni_sync_err_unexpected,
        "depends on a change that was not uploaded" to R.string.geni_sync_err_depends,
        "Geni takes only PDF, JPEG, PNG, GIF and TIFF documents" to R.string.geni_sync_err_document_types,
        "Geni video upload takes only MP4 files" to R.string.geni_sync_err_video_types,
        "no Geni ID" to R.string.geni_sync_err_no_id,
        "no Geni photo ID" to R.string.geni_sync_err_no_id,
        "no Geni profile ID" to R.string.geni_sync_err_no_id,
        "no Geni document ID" to R.string.geni_sync_err_no_id,
        "no Geni video ID" to R.string.geni_sync_err_no_id,
        "no person" to R.string.geni_sync_err_no_person,
        "the photo file name is not a plain file name" to R.string.geni_sync_err_file_name,
        "the document file name is not a plain file name" to R.string.geni_sync_err_file_name,
        "the video file name is not a plain file name" to R.string.geni_sync_err_file_name,
        "the photo is gone from Geni" to R.string.geni_sync_err_photo_gone,
        "the document is gone from Geni" to R.string.geni_sync_err_document_gone,
        "the video is gone from Geni" to R.string.geni_sync_err_video_gone,
        "the document was removed from this device before it was sent" to R.string.geni_sync_err_document_removed,
        "the video was removed from this device before it was sent" to R.string.geni_sync_err_video_removed,
        "the Geni link belongs to another person" to R.string.geni_sync_err_link_other,
        "the original person is no longer in the saved tree" to R.string.geni_sync_err_person_gone,
        "the original person is no longer in the tree" to R.string.geni_sync_err_person_gone,
        "the record is no longer in the tree" to R.string.geni_sync_err_record_gone,
        "Geni refused the change" to R.string.geni_sync_err_refused,
        "Geni changed again meanwhile" to R.string.geni_sync_err_changed_again,
        "open the conflict again" to R.string.geni_sync_err_open_conflict,
    )

    private val MISSING = Regex("the (photo|document|video) file is missing: (.*)")
    private val UNREADABLE = Regex("cannot read the (photo|document|video): (.*)")
    private val TOO_LARGE = Regex("the (document|video) is larger than ([\\d.]+) MB, which Geni does not take")
    private val MOVED = Regex("changed on Geni meanwhile: (.*)")
    private val LINK_NOT_SAVED = Regex("Geni (?:created|stored) (\\S+) but the app could not save the link \\((.*)\\)")

    /** The names of what changed on Geni (profile and union groups, photo fields), as the queue writes them. */
    private val FIELDS = mapOf(
        "names" to R.string.geni_sync_field_names, "display_name" to R.string.geni_sync_field_display_name,
        "title" to R.string.geni_sync_field_title, "sex" to R.string.geni_sync_field_sex, "public" to R.string.geni_sync_field_public,
        "birth" to R.string.geni_sync_field_birth, "baptism" to R.string.geni_sync_field_baptism, "death" to R.string.geni_sync_field_death,
        "burial" to R.string.geni_sync_field_burial, "occupation" to R.string.geni_sync_field_occupation, "about" to R.string.geni_sync_field_about,
        "marriage" to R.string.geni_sync_field_marriage, "divorce" to R.string.geni_sync_field_divorce, "gone" to R.string.geni_sync_field_gone,
        "description" to R.string.geni_sync_field_description, "date" to R.string.geni_sync_field_date,
    )

    private fun clause(text: String, string: (Int, Array<out Any>) -> String): String {
        EXACT[text]?.let { return string(it, emptyArray()) }
        MISSING.matchEntire(text)?.let { m ->
            val id = when (m.groupValues[1]) {
                "photo" -> R.string.geni_sync_err_photo_missing
                "document" -> R.string.geni_sync_err_document_missing
                else -> R.string.geni_sync_err_video_missing
            }
            return string(id, arrayOf(m.groupValues[2]))
        }
        UNREADABLE.matchEntire(text)?.let { m ->
            val id = when (m.groupValues[1]) {
                "photo" -> R.string.geni_sync_err_photo_unreadable
                "document" -> R.string.geni_sync_err_document_unreadable
                else -> R.string.geni_sync_err_video_unreadable
            }
            return string(id, arrayOf(m.groupValues[2]))
        }
        TOO_LARGE.matchEntire(text)?.let { m ->
            val id = if (m.groupValues[1] == "document") R.string.geni_sync_err_document_large else R.string.geni_sync_err_video_large
            return string(id, arrayOf(m.groupValues[2]))
        }
        MOVED.matchEntire(text)?.let { m ->
            val fields = m.groupValues[1].split(", ").joinToString(", ") { name -> FIELDS[name]?.let { string(it, emptyArray()) } ?: name }
            return string(R.string.geni_sync_err_changed, arrayOf(fields))
        }
        LINK_NOT_SAVED.matchEntire(text)?.let { m -> return string(R.string.geni_sync_err_link_not_saved, arrayOf(m.groupValues[1], m.groupValues[2])) }
        return text
    }
}
