package app.familygem.geni.home

/**
 * When the Account screen's PDF export is over. The export shows a Tree page and opens the system save dialog, which pauses the app;
 * the app resuming after a pause soon after [startedAt] is the dialog closing, saved or cancelled. Answers once.
 */
internal class ExportReturn(private val startedAt: Long) {
    private var dialogOpened = false
    /** The one answer was given: nothing more to watch. */
    var done = false
        private set

    fun paused(at: Long) {
        if (at - startedAt <= DIALOG_WINDOW_MILLIS) dialogOpened = true
    }

    /** True once: the dialog closed while the export's Tree page is still in front, so the user goes back to Account. */
    fun resumed(diagramInFront: Boolean): Boolean {
        if (done || !dialogOpened) return false
        done = true
        return diagramInFront
    }

    companion object {
        /** The dialog opens within moments of the drawing; a pause later is the user leaving the app. */
        const val DIALOG_WINDOW_MILLIS = 10_000L
    }
}
