package app.familygem.geni.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeColumnsTest {
    @Test
    fun phoneHasOneColumnAtTheGutter() {
        val layout = HomeColumns.layout(412f, 1f, 720f)
        assertFalse(layout.twoColumns)
        assertEquals(16f, layout.side)
    }

    @Test
    fun tabletPortraitKeepsOneReadableColumn() {
        // Pixel Tablet portrait less the navigation rail: 800 - 96 dp
        val layout = HomeColumns.layout(704f, 1f, 720f)
        assertFalse(layout.twoColumns)
        assertEquals(16f, layout.side)
    }

    @Test
    fun twoColumnsFromTwiceTheColumnAndTheGap() {
        assertFalse(HomeColumns.layout(775f, 1f, 720f).twoColumns)
        assertTrue(HomeColumns.layout(776f, 1f, 720f).twoColumns) // 2 * 16 + 2 * 360 + 24
    }

    @Test
    fun tabletLandscapeHasTwoColumnsAtTheGutter() {
        val layout = HomeColumns.layout(1184f, 1f, 720f)
        assertTrue(layout.twoColumns)
        assertEquals(16f, layout.side)
    }

    @Test
    fun veryWideWindowCentersTheTwoColumns() {
        val layout = HomeColumns.layout(1600f, 1f, 720f)
        assertTrue(layout.twoColumns)
        assertEquals(200f, layout.side)
    }

    @Test
    fun bigTextNeedsWiderColumns() {
        assertFalse(HomeColumns.layout(1000f, 1.5f, 720f).twoColumns) // needs 2 * 540 + 24 + 32
        assertTrue(HomeColumns.layout(1136f, 1.5f, 720f).twoColumns)
    }

    @Test
    fun oneColumnWiderThanTheCapIsCentered() {
        val layout = HomeColumns.layout(760f, 1f, 720f)
        assertFalse(layout.twoColumns)
        assertEquals(20f, layout.side)
    }

    @Test
    fun sideKeepsTheGutterAndCentersWiderWindows() {
        assertEquals(16f, HomeColumns.side(700f, 720f))
        assertEquals(140f, HomeColumns.side(1000f, 720f))
    }
}
