package app.familygem.geni.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileSplitTest {

    @Test fun belowTheThresholdThereIsOnePane() {
        assertNull(ProfileSplit.split(839f, 800f, 1f))
        assertNull(ProfileSplit.split(800f, 800f, 1f)) // A tablet in portrait
        assertNull(ProfileSplit.split(844f, 390f, 1f)) // A phone in landscape
    }

    @Test fun thePanesAreSetUpWhereScreensSurviveOrMayBeWide() {
        assertFalse(ProfileSplit.worthIt(7, 411, false)) // A phone that would lose its screens for nothing
        assertTrue(ProfileSplit.worthIt(8, 411, false))
        assertTrue(ProfileSplit.worthIt(6, 800, false)) // A tablet
        assertTrue(ProfileSplit.worthIt(6, 380, true)) // A foldable started closed
    }

    @Test fun aWideWindowGivesTheRailAndListTheirWidth() {
        assertEquals(476f / 1280f, ProfileSplit.split(1280f, 800f, 1f)!!, 0.0001f) // The tablet artboard
        assertEquals(476f / 840f, ProfileSplit.split(840f, 800f, 1f)!!, 0.0001f) // The Profile keeps 364 dp
    }

    @Test fun largeTextNeedsWiderPanesOrFallsBackToOne() {
        // At 130% each pane needs 416 dp: the list grows to 96 + 416, the Profile keeps the rest
        assertEquals(512f / 1280f, ProfileSplit.split(1280f, 800f, 1.3f)!!, 0.0001f)
        assertNull(ProfileSplit.split(900f, 800f, 1.3f))
        assertNull(ProfileSplit.split(1280f, 800f, 2f)) // 640 dp a pane do not fit twice
    }

    @Test fun aVerticalFoldSetsWherePanesMeetUnlessOneIsTooNarrow() {
        assertEquals(0.5f, ProfileSplit.split(880f, 800f, 1f, 440f)!!, 0.0001f)
        assertNull(ProfileSplit.split(880f, 800f, 1f, 300f))
        assertNull(ProfileSplit.split(1280f, 800f, 1f, -1f)) // A horizontal fold: one pane
    }
}
