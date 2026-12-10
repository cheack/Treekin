package app.familygem.geni

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.SettingsActivity
import app.familygem.geni.log.AppLog
import app.familygem.geni.report.ReportOffer
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** A crash of the last run is offered once, on the first screen of the next start, and any answer settles it. */
class ReportOfferTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val marker = File(AppLog.dir(context), AppLog.CRASH_MARKER)
    private var seenBefore = 0L

    @Before
    fun setUp() {
        seenBefore = GeniSettings.lastExitSeen(context)
    }

    @After
    fun tearDown() {
        marker.delete()
        GeniSettings.setLastExitSeen(context, maxOf(seenBefore, GeniSettings.lastExitSeen(context)))
    }

    @Test
    fun pendingCrashOffersOnce() {
        val crashTime = System.currentTimeMillis()
        GeniSettings.setLastExitSeen(context, crashTime - 60_000)
        marker.parentFile!!.mkdirs()
        marker.writeText("$crashTime\njava.lang.IllegalStateException: test crash\n")
        ReportOffer.offerAgainInThisProcess()

        ActivityScenario.launch(SettingsActivity::class.java).use {
            onView(withText(R.string.geni_report_crash_title)).inRoot(isDialog()).check(matches(isDisplayed()))
            onView(withText(R.string.geni_report_not_now)).inRoot(isDialog()).perform(click())
        }
        assertFalse("The marker is settled", marker.exists())
        assertTrue(GeniSettings.lastExitSeen(context) >= crashTime)

        // Next start: nothing pending, no dialog
        ReportOffer.offerAgainInThisProcess()
        ActivityScenario.launch(SettingsActivity::class.java).use {
            Thread.sleep(1500) // The pending report is read off the main thread
            onView(withText(R.string.geni_report_crash_title)).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist())
        }
    }
}
