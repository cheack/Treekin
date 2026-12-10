package app.familygem.geni.ui

import app.familygem.geni.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which resource each stored clause gets; the fake strings name the resource and its arguments. */
class SyncErrorTextTest {

    private val names = mapOf(
        R.string.geni_sync_err_different_value to "different", R.string.geni_sync_err_check_profile to "checkProfile",
        R.string.geni_sync_err_stopped_adding to "stopped", R.string.geni_sync_err_check_created to "checkCreated",
        R.string.geni_sync_err_lost_photo to "lostPhoto", R.string.geni_sync_err_check_photo to "checkPhoto",
        R.string.geni_sync_err_video_missing to "videoMissing", R.string.geni_sync_err_document_large to "documentLarge",
        R.string.geni_sync_err_changed to "changed", R.string.geni_sync_field_title to "title", R.string.geni_sync_field_date to "date",
        R.string.geni_sync_err_link_not_saved to "linkNotSaved", R.string.geni_sync_err_check_person to "checkPerson",
        R.string.geni_sync_err_changed_again to "changedAgain", R.string.geni_sync_err_open_conflict to "openConflict",
    )

    private fun tr(text: String?) = SyncErrorText.translate(text) { id, args ->
        (names[id] ?: "res$id") + if (args.isEmpty()) "" else args.joinToString(",", "(", ")")
    }

    @Test
    fun everyClauseOfAStoredReasonIsTranslated() {
        assertEquals("Different; checkProfile", tr("sent, but Geni stored a different value; check the profile on Geni"))
        assertEquals("Stopped; checkCreated", tr("the app stopped while adding; check on Geni whether it was created, then retry or dismiss"))
        assertEquals("LostPhoto; checkPhoto", tr("connection lost while sending the photo; check on Geni whether the photo was added, then retry or dismiss"))
        assertEquals("ChangedAgain; openConflict", tr("Geni changed again meanwhile; open the conflict again"))
    }

    @Test
    fun valuesInsideAReasonAreKept() {
        assertEquals("VideoMissing(clip 1.mp4)", tr("the video file is missing: clip 1.mp4"))
        assertEquals("DocumentLarge(20)", tr("the document is larger than 20 MB, which Geni does not take"))
        assertEquals("Changed(title, date)", tr("changed on Geni meanwhile: title, date"))
        assertEquals("LinkNotSaved(profile-7,disk full; retry); checkPerson",
            tr("Geni created profile-7 but the app could not save the link (disk full; retry); check on Geni whether the person was created, then retry or dismiss"))
    }

    @Test
    fun genisOwnMessageStaysAsItCame() {
        assertEquals("Access denied; checkPhoto", tr("Access denied; check on Geni whether the photo was added, then retry or dismiss"))
        assertEquals("Profile is locked", tr("Profile is locked"))
        assertNull(tr(null))
    }
}
