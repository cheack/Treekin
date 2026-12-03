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
 * for Mary Ann (I6); `-e treeMode empty|one` an empty tree or one person.
 */
@RunWith(AndroidJUnit4::class)
class TreeFixtureTool {

    @Test
    fun hold() {
        val args = InstrumentationRegistry.getArguments()
        val seconds = args.getString("treeHold")?.toLongOrNull()
        assumeTrue("not requested", seconds != null)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        GeniGlue.install()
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
