package app.familygem.geni.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadableWidthTest {

    @Test fun aPhoneKeepsItsGutter() {
        assertEquals(32, ReadableWidth.sidePadding(780, 32, 1440))
    }

    @Test fun aWideWindowCentersTheColumnAtItsMaximum() {
        // 1184 dp beside the rail at 2 px a dp: 2368 px, 720 dp = 1440 px of content, 464 px each side
        assertEquals(464, ReadableWidth.sidePadding(2368, 32, 1440))
        assertEquals(2368 - 2 * 464, 1440)
    }

    @Test fun justAboveTheMaximumTheGutterStillWins() {
        assertEquals(32, ReadableWidth.sidePadding(1480, 32, 1440))
    }
}
