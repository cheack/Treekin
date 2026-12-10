package app.familygem.geni

import org.junit.Assert.assertEquals
import org.junit.Test

class TreeRoomTest {

    private fun upstream(x: Int, contentWidth: Float, width: Int): Int {
        var result = x
        if (contentWidth - result < width) result = (contentWidth - width).toInt()
        if (result < 0) result = minOf(0, (contentWidth - width).toInt() / 2)
        return result
    }

    @Test
    fun withNoRoomItPansAsUpstreamDid() {
        for (x in listOf(-500, -40, 0, 120, 600, 2000)) for (content in listOf(300f, 780f, 1500f)) {
            assertEquals("x $x content $content", upstream(x, content, 780), TreeRoom.panX(x, content, 780, 0, 0))
        }
    }

    @Test
    fun aCardAtTheRightEdgeCanBeCenteredClearOfTheButtons() {
        // Content 1500 wide in a 780 view; centering a card at 1450 asks for x = 1450 - 390 = 1060
        assertEquals(720, TreeRoom.panX(1060, 1500f, 780, 0, 0))
        assertEquals(880, TreeRoom.panX(1060, 1500f, 780, 0, 160))
        // The card's center then lies at 1450 - 880 = 570, left of the buttons at 780 - 160 = 620
    }

    @Test
    fun aCardAtTheLeftEdgeCanBeCenteredClearOfButtonsOnTheLeft() {
        assertEquals(0, TreeRoom.panX(-340, 1500f, 780, 0, 0))
        assertEquals(-160, TreeRoom.panX(-340, 1500f, 780, 160, 0))
    }

    @Test
    fun narrowContentIsCenteredInTheFreePart() {
        // 300 wide content, free part 0..620: its left edge goes to (620 - 300) / 2 = 160, so x = -160
        assertEquals(-160, TreeRoom.panX(0, 300f, 780, 0, 160))
        // Buttons on the left: free part 160..780, left edge at 160 + 160 = 320
        assertEquals(-320, TreeRoom.panX(0, 300f, 780, 160, 0))
    }
}
