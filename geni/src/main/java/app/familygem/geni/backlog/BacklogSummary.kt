package app.familygem.geni.backlog

/**
 * The counts behind the summary card of the sync backlog, taken from the live rows.
 * Uploads (sent or waiting), downloads and items that need the user are counted apart.
 * @param waitingUploads Changes not sent yet, held back for any reason
 * @param sending Changes being sent now
 * @param activeDownloads Downloads running now
 * @param queuedDownloads Downloads waiting for another one of the same tree
 * @param attention Failed changes and conflicts
 * @param needsLogin True if some change waits only for the user to sign in
 * @param offline True only when the device is known to have no network
 */
data class BacklogSummary(
    val waitingUploads: Int,
    val sending: Int,
    val activeDownloads: Int,
    val queuedDownloads: Int,
    val attention: Int,
    val needsLogin: Boolean,
    val offline: Boolean
) {
    /** What the card's title says: the most urgent kind of work first. */
    enum class Headline { NONE, WAITING, SENDING, ATTENTION, DOWNLOADING, QUEUED }

    val headline: Headline
        get() = when {
            waitingUploads > 0 -> Headline.WAITING
            sending > 0 -> Headline.SENDING
            attention > 0 -> Headline.ATTENTION
            activeDownloads > 0 -> Headline.DOWNLOADING
            queuedDownloads > 0 -> Headline.QUEUED
            else -> Headline.NONE
        }

    companion object {
        fun of(items: List<BacklogItem>, offline: Boolean) = BacklogSummary(
            waitingUploads = items.count { it.section == BacklogSection.WAITING && it.status != BacklogStatus.QueuedDownload },
            sending = items.count { it.status == BacklogStatus.Sending },
            activeDownloads = items.count { it.status is BacklogStatus.Downloading },
            queuedDownloads = items.count { it.status == BacklogStatus.QueuedDownload },
            attention = items.count { it.section == BacklogSection.NEEDS_ATTENTION },
            needsLogin = items.any { it.status == BacklogStatus.NeedsLogin },
            offline = offline
        )
    }
}
