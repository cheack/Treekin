package app.familygem.geni

import android.app.Activity
import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import app.familygem.LauncherActivity
import app.familygem.TreesActivity
import app.familygem.geni.ui.GeniLoginActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Collections

/**
 * With no Geni tree saved the launch opens the Geni login as the root of the task: Back leaves the app, a relaunch in the same
 * process shows the login again, and the Trees list never starts. Skipped when the device already holds a Geni tree (it is not touched).
 */
@RunWith(AndroidJUnit4::class)
class StartupNavigationTest {

    private val created = Collections.synchronizedList(mutableListOf<Class<out Activity>>())
    private val callback = ActivityLifecycleCallback { activity, stage -> if (stage == Stage.CREATED) created.add(activity.javaClass) }

    @Before
    fun setUp() {
        GeniGlue.install()
        assumeTrue("needs a device without a Geni tree", GeniGlue.registrationRead() && GeniGlue.eligibleTrees().isEmpty())
        ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(callback)
    }

    @After
    fun tearDown() = ActivityLifecycleMonitorRegistry.getInstance().removeLifecycleCallback(callback)

    private fun active(): List<Activity> = InstrumentationRegistry.getInstrumentation().let { instrumentation ->
        var list: List<Activity> = emptyList()
        instrumentation.runOnMainSync {
            val monitor = ActivityLifecycleMonitorRegistry.getInstance()
            list = listOf(Stage.RESUMED, Stage.STARTED, Stage.CREATED, Stage.PAUSED, Stage.STOPPED).flatMap { monitor.getActivitiesInStage(it) }
        }
        list
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!condition()) {
            if (System.currentTimeMillis() > end) throw AssertionError("Timed out waiting for $what; created: $created")
            Thread.sleep(100)
        }
    }

    private fun launch() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ActivityScenario.launch<LauncherActivity>(Intent(context, LauncherActivity::class.java)).close()
        waitUntil("the login") { active().any { it is GeniLoginActivity } }
    }

    @Test
    fun loginIsTheRootAndBackLeavesTheApp() {
        launch()
        assertEquals(listOf(GeniLoginActivity::class.java), active().map { it.javaClass }.filter { it != LauncherActivity::class.java })
        Espresso.pressBackUnconditionally()
        waitUntil("the app to close") { active().none { !it.isFinishing && it is GeniLoginActivity } }

        // Same process, second launch: the login again, never the Trees list
        launch()
        assertTrue(active().any { it is GeniLoginActivity && !it.isFinishing })
        Espresso.pressBackUnconditionally()
        waitUntil("the app to close") { active().none { !it.isFinishing && it is GeniLoginActivity } }
        assertFalse("Trees list started: $created", created.contains(TreesActivity::class.java))
    }
}
