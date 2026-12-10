package app.familygem.geni

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.main.DiagramFragment
import app.familygem.main.MainActivity
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Not a test: opens the Tree tab on the Petrov lineage of the Tree artboard (a throwaway local tree, deleted at the end) and keeps it open
 * for `-e treeHold <seconds>`, so that it can be driven and captured with adb. Skipped without the argument.
 * `-e treeSelect I6` selects another person; `-e treeLong 1` gives Anna a long mixed-script name; `-e treeMulti 1` adds a second parent family
 * for Mary Ann (I6); `-e treeMode empty|one` an empty tree or one person; `-e treeOpen 1` the main screen on the tree already open.
 */
@RunWith(AndroidJUnit4::class)
class TreeFixtureTool {

    /**
     * `-e treeKeep small|large`: adds the Petrov tree (with the second parent family) or the large tree as a normal local tree, opens it and
     * leaves it, so that tests needing an open tree and manual checks can run. Its title is not a fixture title, so tests leave it alone;
     * remove it from the Trees screen afterwards. `-e treeSoon 1` moves the first three birthdays of living people to 3 and 10 days
     * from today and 5 days ago (same years), so that Home shows upcoming cards and a recent row.
     * With `large`, `-e treeGenerations N` and `-e treeChildren N` set its size (5 and 3 by default: 485 people);
     * 6 and 4 give about 6,800 people, a tree whose diagram takes seconds to draw.
     */
    @Test
    fun keep() {
        val kind = InstrumentationRegistry.getArguments().getString("treeKeep")
        assumeTrue("not requested", kind != null)
        GeniGlue.install()
        val args = InstrumentationRegistry.getArguments()
        val gedcom = if (kind == "large") TreeFixture.large(args.getString("treeGenerations")?.toInt() ?: 5, args.getString("treeChildren")?.toInt() ?: 3)
        else TreeFixture.build(multi = true)
        if (InstrumentationRegistry.getArguments().getString("treeSoon") != null) {
            // Living people: Home leaves out the birthdays of the dead
            val births = gedcom.people.filter { person -> person.eventsFacts.none { it.tag == "DEAT" } }
                .flatMap { it.eventsFacts }.filter { it.tag == "BIRT" && it.date?.trim()?.length == 4 }
            births.take(3).zip(listOf(3L, 10L, -5L)) { birth, days ->
                val day = java.time.LocalDate.now().plusDays(days)
                birth.date = "${day.dayOfMonth} ${day.month.name.take(3)} ${birth.date.trim()}"
            }
        }
        val treeId = TreeFixture.open(gedcom, if (kind == "large") "I1" else "I3")
        app.familygem.Global.settings.currentTree.title = if (kind == "large") "Large test tree" else "Petrov test tree" // Not a fixture title: tests do not remove it
        app.familygem.Global.settings.save()
        android.util.Log.i("TreeFixtureTool", "kept tree $treeId with ${gedcom.people.size} people and ${gedcom.families.size} families")
    }

    /** `-e treeCleanup 1`: deletes every fixture tree. */
    @Test
    fun cleanup() {
        assumeTrue("not requested", InstrumentationRegistry.getArguments().getString("treeCleanup") != null)
        GeniGlue.install()
        TreeFixture.removeLeftovers(InstrumentationRegistry.getInstrumentation().targetContext)
    }

    @Test
    fun hold() {
        val args = InstrumentationRegistry.getArguments()
        val seconds = args.getString("treeHold")?.toLongOrNull()
        assumeTrue("not requested", seconds != null)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        GeniGlue.install()
        if (args.getString("treeOpen") != null) {
            // The tree already open (a kept fixture): the main screen on it, nothing created or deleted. Starts on Home
            val gedcom = kotlinx.coroutines.runBlocking { app.familygem.util.TreeUtil.readJson(app.familygem.Global.settings.openTree) }
            assumeTrue("needs an open tree", gedcom != null)
            app.familygem.Global.gc = gedcom
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                if (args.getString("treeTime") != null) {
                    // Times the Tree's first draw: from asking for the page to the panel of the selected person (shown once the diagram is drawn)
                    val zoom = InstrumentationRegistry.getInstrumentation().targetContext.getString(app.familygem.R.string.geni_tree_zoom_in)
                    Thread.sleep(2000) // Home settles first
                    val start = android.os.SystemClock.elapsedRealtime()
                    scenario.onActivity { it.showFragment(DiagramFragment()) }
                    var drawn = false
                    while (!drawn && android.os.SystemClock.elapsedRealtime() - start < 60000) {
                        Thread.sleep(20)
                        scenario.onActivity { activity ->
                            val found = ArrayList<android.view.View>()
                            activity.window.decorView.findViewsWithText(found, zoom, android.view.View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
                            drawn = found.any { it.isShown }
                        }
                    }
                    android.util.Log.i("TreeFixtureTool", "first draw ${android.os.SystemClock.elapsedRealtime() - start} ms, " +
                        "${app.familygem.Global.gc.people.size} people")
                }
                Thread.sleep(seconds!! * 1000)
            }
            return
        }
        val gedcom = TreeFixture.build(args.getString("treeMulti") != null, args.getString("treeLong") != null, args.getString("treeMode"))
        val treeId = TreeFixture.open(gedcom, args.getString("treeSelect") ?: "I3")
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { it.showFragment(DiagramFragment()) }
                Thread.sleep(seconds!! * 1000)
            }
        } finally {
            TreeFixture.close(context, treeId)
        }
    }
}
