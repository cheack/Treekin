package app.familygem.geni.sync

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class PhotoScalerTest {

    private val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "photoscaler").apply { mkdirs() }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun jpeg(name: String, width: Int, height: Int): File = File(dir, name).also { file ->
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bitmap.recycle()
    }

    @Test
    fun bigPhotoIsScaledDown() = runTest {
        val bytes = PhotoScaler.scaled(jpeg("big.jpg", 4000, 3000))
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertNotNull(decoded)
        assertTrue(maxOf(decoded.width, decoded.height) <= 2048)
        assertEquals(2048, maxOf(decoded.width, decoded.height))
    }

    @Test
    fun smallJpegLosesGpsButOriginalKeepsIt() = runTest {
        val file = jpeg("small.jpg", 100, 100)
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_GPS_LATITUDE, "50/1,30/1,0/1")
            setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
            setAttribute(ExifInterface.TAG_GPS_LONGITUDE, "30/1,15/1,0/1")
            setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, "E")
            saveAttributes()
        }
        assertNotNull(ExifInterface(file.path).getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        val original = file.readBytes()

        val bytes = PhotoScaler.scaled(file)

        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertEquals(100, decoded.width)
        assertEquals(100, decoded.height)
        val exif = ExifInterface(ByteArrayInputStream(bytes))
        assertFalse(exif.getLatLong(FloatArray(2)))
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE))
        assertArrayEquals(original, file.readBytes())
        assertNotNull(ExifInterface(file.path).getAttribute(ExifInterface.TAG_GPS_LATITUDE))
    }

    @Test
    fun exifOrientationIsAppliedEvenToSmallJpeg() = runTest {
        val file = jpeg("rotated.jpg", 200, 100)
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        val bytes = PhotoScaler.scaled(file)
        assertFalse(bytes.contentEquals(file.readBytes()))
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertEquals(100, decoded.width)
        assertEquals(200, decoded.height)
    }

    @Test
    fun transparencyBecomesWhite() = runTest {
        val file = File(dir, "clear.png")
        val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawRect(0f, 0f, 50f, 100f, Paint().apply { color = Color.RED })
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val bytes = PhotoScaler.scaled(file)
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertEquals("red", nameOf(decoded.getPixel(20, 50)))
        assertEquals("white", nameOf(decoded.getPixel(80, 50)))
    }

    /** Each EXIF orientation, with the corners of the upright photo: top left, top right, bottom left, bottom right. */
    @Test
    fun everyExifOrientationIsTurnedUpright() = runTest {
        val expected = mapOf(
            ExifInterface.ORIENTATION_NORMAL to listOf("red", "green", "blue", "white"),
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL to listOf("green", "red", "white", "blue"),
            ExifInterface.ORIENTATION_ROTATE_180 to listOf("white", "blue", "green", "red"),
            ExifInterface.ORIENTATION_FLIP_VERTICAL to listOf("blue", "white", "red", "green"),
            ExifInterface.ORIENTATION_TRANSPOSE to listOf("red", "blue", "green", "white"),
            ExifInterface.ORIENTATION_ROTATE_90 to listOf("blue", "red", "white", "green"),
            ExifInterface.ORIENTATION_TRANSVERSE to listOf("white", "green", "blue", "red"),
            ExifInterface.ORIENTATION_ROTATE_270 to listOf("green", "white", "red", "blue")
        )
        for ((orientation, corners) in expected) {
            val file = File(dir, "corners$orientation.jpg")
            val bitmap = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            fun fill(left: Float, top: Float, paint: Int) = canvas.drawRect(left, top, left + 100, top + 50, Paint().apply { color = paint })
            fill(0f, 0f, Color.RED); fill(100f, 0f, Color.GREEN); fill(0f, 50f, Color.BLUE); fill(100f, 50f, Color.WHITE)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            ExifInterface(file.path).apply { setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString()); saveAttributes() }
            val bytes = PhotoScaler.scaled(file)
            val out = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            val (w, h) = out.width to out.height
            assertEquals("orientation $orientation", corners,
                listOf(w / 4 to h / 4, w * 3 / 4 to h / 4, w / 4 to h * 3 / 4, w * 3 / 4 to h * 3 / 4).map { (x, y) -> nameOf(out.getPixel(x, y)) })
        }
    }

    /** JPEG shifts colors a little: each channel counts as on or off. */
    private fun nameOf(pixel: Int) = when (listOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel)).map { it > 127 }) {
        listOf(true, false, false) -> "red"
        listOf(false, true, false) -> "green"
        listOf(false, false, true) -> "blue"
        listOf(true, true, true) -> "white"
        else -> "#" + Integer.toHexString(pixel)
    }
}
