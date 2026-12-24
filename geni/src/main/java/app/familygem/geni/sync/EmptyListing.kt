package app.familygem.geni.sync

import app.familygem.geni.api.GeniApiException
import kotlinx.coroutines.CancellationException

/**
 * An empty listing would take every photo, document or video of a profile off the device, so one of them is asked for first:
 * if Geni still has it, or does not say that it is gone (hidden, no answer), the listing is not taken at its word.
 */
internal object EmptyListing {

    /**
     * @param isListed True for a link of the kind the listing is about
     * @param ask Asks Geni for the media of an ID and gives the ID of the answer, null if Geni has none
     * @return true if what is on the device must stay
     */
    suspend fun isDoubtful(store: SyncStore, treeId: Int, geniProfileId: String, isListed: (PhotoLink) -> Boolean, ask: suspend (String) -> String?): Boolean {
        val known = store.photoLinks(treeId, geniProfileId).firstOrNull { it.state == PhotoState.DOWNLOADED && isListed(it) } ?: return false
        return try {
            ask(known.geniPhotoId) == known.geniPhotoId
        } catch (e: CancellationException) {
            throw e
        } catch (e: GeniApiException) {
            e.code != 404 && e.code != 200 // 200: an answer without the media, as Geni gives for a deleted object
        } catch (e: Exception) {
            true
        }
    }
}
