package app.familygem.geni.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** After the Account screen's PDF export, the save dialog (saved or cancelled) leads back to Account. */
class ExportReturnTest {

    @Test
    fun theSaveDialogClosingReturnsOnce() {
        val back = ExportReturn(startedAt = 1_000)
        back.paused(at = 1_800) // The save dialog opens
        assertTrue(back.resumed(diagramInFront = true))
        assertFalse(back.resumed(diagramInFront = true)) // Later visits to the Tree stay on the Tree
    }

    @Test
    fun aResumeWithoutTheDialogDoesNothing() {
        val back = ExportReturn(startedAt = 1_000)
        assertFalse(back.resumed(diagramInFront = true))
    }

    @Test
    fun aPauseLongAfterTheExportIsNotTheDialog() {
        // The export failed before the dialog: the user later switches apps and comes back to the Tree
        val back = ExportReturn(startedAt = 1_000)
        back.paused(at = 1_000 + ExportReturn.DIALOG_WINDOW_MILLIS + 1)
        assertFalse(back.resumed(diagramInFront = true))
    }

    @Test
    fun anotherPageInFrontStaysThere() {
        val back = ExportReturn(startedAt = 1_000)
        back.paused(at = 1_500)
        assertFalse(back.resumed(diagramInFront = false))
    }
}
