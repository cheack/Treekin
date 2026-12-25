package app.familygem.geni.sync

import android.graphics.BitmapFactory
import android.media.ExifInterface
import app.familygem.geni.api.GeniPhoto
import app.familygem.geni.api.PhotoDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.abs

/**
 * The large copies of Geni photos the user opened. The tree keeps the small ones of [PhotoSync], enough for lists and the diagram;
 * a large one is fetched when its photo is opened and stays in the app's cache, so it is never part of the tree, its backups or the sync.
 * @param dir the folder of the copies, in the app's cache: Android may empty it at any time
 * @param photo reads the photo from Geni, as its file links expire
 * @param download saves the photo at a URL to a file and returns its content type
 * @param size width and height of an image file as it is shown, or null if it cannot be read
 * @param maxBytes the copies opened longest ago are deleted above this
 */
class LargePhotos(
    private val dir: File,
    private val photo: suspend (String) -> GeniPhoto,
    private val maxBytes: Long = 50_000_000,
    private val now: () -> Long = System::currentTimeMillis,
    private val size: (File) -> Pair<Int, Int>? = ::imageSize,
    private val download: suspend (String, File) -> String = PhotoDownloader()::download
) {

    /**
     * The large copy of [photoId], or null when [local], the photo's file in the tree, is as good: already large, or not
     * the same picture any more (cropped here).
     * @param online false to look only at the copies already here
     */
    suspend fun find(photoId: String, local: File, online: Boolean): File? = withContext(Dispatchers.IO) {
        val here = size(local) ?: return@withContext null
        if (maxOf(here.first, here.second) >= LARGE_ENOUGH) return@withContext null
        if (!photoId.matches(SAFE_ID)) return@withContext null // It becomes a file name
        val file = File(dir, photoId)
        if (file.isFile) file.setLastModified(now()) else if (!online || !fetch(photoId, file)) return@withContext null
        file.takeIf { isLarger(size(it), here) }
    }

    private suspend fun fetch(photoId: String, file: File): Boolean {
        val url = photo(photoId).urlFor("large", "original") ?: return false
        dir.mkdirs()
        val temp = File.createTempFile(photoId, ".download", dir)
        try {
            download(url, temp)
            if (!PhotoSync.looksLikeImage(temp)) throw IOException("Downloaded file is not an image")
            if (!temp.renameTo(file)) throw IOException("Cannot save the large photo")
        } finally {
            temp.delete()
        }
        file.setLastModified(now())
        prune(file)
        return true
    }

    private fun prune(newest: File) {
        var total = 0L
        (listOf(newest) + dir.listFiles().orEmpty().filter { it != newest && it.name.matches(SAFE_ID) }.sortedByDescending { it.lastModified() }).forEach {
            total += it.length()
            if (total > maxBytes && it != newest) it.delete()
        }
    }

    companion object {
        /** The longest side, in px, from which a local file is shown as it is: an own upload, not a small copy from Geni. */
        private const val LARGE_ENOUGH = 1000
        private val SAFE_ID = Regex("photo-\\w+")

        private fun isLarger(large: Pair<Int, Int>?, here: Pair<Int, Int>): Boolean {
            if (large == null || large.first <= here.first) return false
            // The small copy is rounded to whole pixels: its height may be off by one
            return abs(large.second.toDouble() * here.first / large.first - here.second) <= maxOf(1.5, here.second * 0.02)
        }

        private fun imageSize(file: File): Pair<Int, Int>? {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, options)
            if (options.outWidth <= 0 || options.outHeight <= 0) return null
            val turned = try {
                ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0) in ExifInterface.ORIENTATION_TRANSPOSE..ExifInterface.ORIENTATION_ROTATE_270
            } catch (e: IOException) {
                false
            }
            return if (turned) options.outHeight to options.outWidth else options.outWidth to options.outHeight
        }
    }
}
