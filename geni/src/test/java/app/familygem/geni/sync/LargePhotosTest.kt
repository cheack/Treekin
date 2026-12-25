package app.familygem.geni.sync

import app.familygem.geni.api.GeniPhoto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class LargePhotosTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val dir by lazy { File(folder.root, "large") }
    private val local by lazy { folder.newFile("geni-photo-1.jpg") }
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4, 5, 6)
    private val downloads = mutableListOf<String>()
    private var bytes = jpeg
    private var localSize: Pair<Int, Int>? = 200 to 133
    private var largeSize: Pair<Int, Int>? = 600 to 400
    private var sizes = mapOf("medium" to "m", "large" to "l", "original" to "o")
    private var clock = 1_000_000L

    private val photos by lazy { LargePhotos(
        dir, { GeniPhoto(it, null, null, sizes, null, null) }, maxBytes = 25, now = { clock += 10_000; clock },
        size = { if (it == local) localSize else largeSize }
    ) { url, target -> downloads += url; target.writeBytes(bytes); "image/jpeg" } }

    @Test
    fun fetchesTheLargeCopyOnceAndThenWorksOffline() = runTest {
        assertNull(photos.find("photo-1", local, online = false))
        val file = photos.find("photo-1", local, online = true)
        assertNotNull(file)
        assertEquals(file, photos.find("photo-1", local, online = false))
        assertEquals(listOf("l"), downloads)
        assertEquals(listOf("photo-1"), dir.list()!!.toList())
    }

    @Test
    fun takesTheOriginalWhenThereIsNoLargeOne() = runTest {
        sizes = mapOf("medium" to "m", "original" to "o")
        assertNotNull(photos.find("photo-1", local, online = true))
        assertEquals(listOf("o"), downloads)
    }

    @Test
    fun aLocalFileAlreadyLargeOrUnreadableAsksForNothing() = runTest {
        localSize = 750 to 1000
        assertNull(photos.find("photo-1", local, online = true))
        localSize = null
        assertNull(photos.find("photo-1", local, online = true))
        assertTrue(downloads.isEmpty())
    }

    @Test
    fun aPictureCroppedHereOrNoSmallerThanGenisStays() = runTest {
        localSize = 150 to 133
        assertNull(photos.find("photo-1", local, online = true))
        localSize = 600 to 400
        assertNull(photos.find("photo-1", local, online = true))
    }

    @Test
    fun aFailedOrWrongDownloadLeavesNothingBehind() = runTest {
        bytes = "<html>no</html>".toByteArray()
        try {
            photos.find("photo-1", local, online = true)
            fail("not an image")
        } catch (e: IOException) {
            assertEquals(0, dir.list()!!.size)
        }
    }

    @Test
    fun theCopiesOpenedLongestAgoGoFirst() = runTest {
        photos.find("photo-1", local, online = true)
        photos.find("photo-2", local, online = true)
        photos.find("photo-1", local, online = true) // Opened again: photo-2 is now the oldest
        photos.find("photo-3", local, online = true)
        assertTrue(File(dir, "photo-1").isFile)
        assertFalse(File(dir, "photo-2").isFile)
        assertTrue(File(dir, "photo-3").isFile)
    }

    @Test
    fun anIdThatIsNotAPhotoNeverBecomesAFileName() = runTest {
        assertNull(photos.find("photo-1/../../x", local, online = true))
        assertTrue(downloads.isEmpty())
    }
}
