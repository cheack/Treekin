package app.familygem.geni.log

import app.familygem.geni.sync.logKey
import org.junit.Assert.assertEquals
import org.junit.Test

class LogKeyTest {

    @Test
    fun fileNamesAreDropped() {
        assertEquals("photo:I12:[file]", logKey("photo:I12:Anna Petrova 1950.jpg"))
        assertEquals("doc:I3:[file]", logKey("doc:I3:passport_Ivan.pdf"))
        assertEquals("vid:I3:[file]", logKey("vid:I3:C:/x:y.mp4"))
    }

    @Test
    fun idKeysStay() {
        for (key in listOf("profile:profile-36431", "add:I12", "tags:photo-2:profile-3", "delete:profile-1", "mainphoto:profile-9", "doc:I3"))
            assertEquals(key, logKey(key))
    }
}
