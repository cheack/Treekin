package app.familygem.geni

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.Global
import app.familygem.Memory
import app.familygem.Settings
import app.familygem.main.DiagramFragment
import app.familygem.main.MainActivity
import app.familygem.util.TreeUtil
import kotlinx.coroutines.runBlocking
import org.folg.gedcom.model.ChildRef
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.ParentFamilyRef
import org.folg.gedcom.model.Person
import org.folg.gedcom.model.SpouseFamilyRef
import org.folg.gedcom.model.SpouseRef
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Not a test: opens the Tree tab on the Petrov lineage of the Tree artboard (a throwaway local tree, deleted at the end) and keeps it open
 * for `-e treeHold <seconds>`, so that it can be driven and captured with adb. Skipped without the argument.
 * `-e treeSelect I6` selects another person; `-e treeLong 1` gives Anna a long mixed-script name; `-e treeMulti 1` adds a second parent family
 * for Mary Ann (I6); `-e treeMode empty|one` an empty tree or one person.
 */
@RunWith(AndroidJUnit4::class)
class TreeFixtureTool {

    private fun person(id: String, name: String, sex: String, birth: String?, death: String? = null) = Person().apply {
        this.id = id
        addName(Name().apply { value = name })
        addEventFact(EventFact().apply { tag = "SEX"; value = sex })
        birth?.let { addEventFact(EventFact().apply { tag = "BIRT"; date = it }) }
        death?.let { addEventFact(EventFact().apply { tag = "DEAT"; date = it }) }
    }

    private fun lineage(gedcom: Gedcom, child: String, family: String, type: String) {
        gedcom.getPerson(child).parentFamilyRefs.first { it.ref == family }.relationshipType = type
    }

    private fun family(gedcom: Gedcom, id: String, husband: String?, wife: String?, vararg children: String) {
        val family = Family().apply {
            this.id = id
            husband?.let { addHusband(SpouseRef().apply { ref = it }) }
            wife?.let { addWife(SpouseRef().apply { ref = it }) }
            children.forEach { addChild(ChildRef().apply { ref = it }) }
        }
        gedcom.addFamily(family)
        listOfNotNull(husband, wife).forEach { gedcom.getPerson(it).addSpouseFamilyRef(SpouseFamilyRef().apply { ref = id }) }
        children.forEach { gedcom.getPerson(it).addParentFamilyRef(ParentFamilyRef().apply { ref = id }) }
    }

    @Test
    fun hold() {
        val args = InstrumentationRegistry.getArguments()
        val seconds = args.getString("treeHold")?.toLongOrNull()
        assumeTrue("not requested", seconds != null)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        GeniGlue.install()
        var gedcom = Gedcom()
        val anna = if (args.getString("treeLong") != null) "Anna Maria Alexandrovna /Orlova-Petrova Ольга/" else "Anna /Orlova/"
        gedcom.addPerson(person("I1", "Pyotr /Orlov/", "M", "1925", "1990"))
        gedcom.addPerson(person("I2", "Maria /Orlova/", "F", "1928", "2001"))
        gedcom.addPerson(person("I3", anna, "F", "ABT 1950"))
        gedcom.addPerson(person("I4", "Nikolai /Petrov/", "M", "1948"))
        gedcom.addPerson(person("I5", "Ivan /Petrov/", "M", "1975"))
        gedcom.addPerson(person("I6", "Mary Ann /Petrova/", "F", "1978"))
        gedcom.addPerson(person("I7", "Sergei /Petrov/", "M", "1980"))
        gedcom.createIndexes()
        family(gedcom, "F1", "I1", "I2", "I3")
        family(gedcom, "F2", "I4", "I3", "I5", "I6", "I7")
        if (args.getString("treeMulti") != null) {
            // Mary Ann is also a child of a second family, as a foster child there: the badge follows the family the card hangs from
            gedcom.addPerson(person("I8", "Boris /Sidorov/", "M", "1940"))
            gedcom.addPerson(person("I9", "Vera /Sidorova/", "F", "1942"))
            gedcom.createIndexes()
            family(gedcom, "F3", "I8", "I9", "I6")
            lineage(gedcom, "I6", "F3", "foster")
        }
        lineage(gedcom, "I6", "F2", "adopted")
        lineage(gedcom, "I7", "F2", "foster")
        when (args.getString("treeMode")) {
            "empty" -> gedcom = Gedcom()
            "one" -> gedcom = Gedcom().also { it.addPerson(person("I3", anna, "F", "ABT 1950")) }
        }
        gedcom.header = TreeUtil.createHeader("fixture.json")
        gedcom.createIndexes()
        val treeId = Global.settings.max() + 1
        Global.settings.addTree(Settings.Tree(treeId, "Petrov fixture", 0, 0, null, null, null, 0))
        Global.settings.openTree = treeId
        Global.settings.save()
        try {
            runBlocking { TreeUtil.saveJson(gedcom, treeId, false) }
            Global.gc = gedcom
            Global.settings.currentTree.root = "I3"
            Global.indi = args.getString("treeSelect") ?: "I3"
            Global.shouldSave = false
            Global.edited = false
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { it.showFragment(DiagramFragment()) }
                Thread.sleep(seconds!! * 1000)
            }
        } finally {
            Global.gc = null
            Memory.clear()
            runBlocking { TreeUtil.deleteTree(treeId) }
            File(context.filesDir, "$treeId.json").delete()
        }
    }
}
