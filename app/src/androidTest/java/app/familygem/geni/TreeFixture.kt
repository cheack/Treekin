package app.familygem.geni

import android.content.Context
import app.familygem.Global
import app.familygem.Memory
import app.familygem.Settings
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
import java.io.File

/**
 * The Petrov lineage of the Tree artboard in a throwaway local tree: Anna (I3) with her parents (I1, I2), her partner Nikolai (I4) and
 * their children Ivan (I5), Mary Ann (I6, adopted) and Sergei (I7, foster). [multi] adds a second parent family (F3, I8 and I9) in which
 * Mary Ann is a foster child. Used by [TreeFixtureTool] and `TreeScreenTest`.
 */
object TreeFixture {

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

    /** [mode]: null for the whole lineage, "one" for Anna alone, "empty" for nobody. */
    fun build(multi: Boolean = false, long: Boolean = false, mode: String? = null): Gedcom {
        val anna = if (long) "Anna Maria Alexandrovna /Orlova-Petrova Ольга/" else "Anna /Orlova/"
        val gedcom = Gedcom()
        when (mode) {
            "empty" -> {}
            "one" -> gedcom.addPerson(person("I3", anna, "F", "ABT 1950"))
            else -> {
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
                if (multi) {
                    gedcom.addPerson(person("I8", "Boris /Sidorov/", "M", "1940"))
                    gedcom.addPerson(person("I9", "Vera /Sidorova/", "F", "1942"))
                    gedcom.createIndexes()
                    family(gedcom, "F3", "I8", "I9", "I6")
                    lineage(gedcom, "I6", "F3", "foster")
                }
                lineage(gedcom, "I6", "F2", "adopted")
                lineage(gedcom, "I7", "F2", "foster")
            }
        }
        gedcom.header = TreeUtil.createHeader("fixture.json")
        gedcom.createIndexes()
        return gedcom
    }

    /** Adds [gedcom] as a new tree, opens it and selects [selected]; returns the tree ID for [close]. */
    fun open(gedcom: Gedcom, selected: String = "I3"): Int {
        val treeId = Global.settings.max() + 1
        Global.settings.addTree(Settings.Tree(treeId, "Petrov fixture", 0, 0, null, null, null, 0))
        Global.settings.openTree = treeId
        Global.settings.save()
        runBlocking { TreeUtil.saveJson(gedcom, treeId, false) }
        Global.gc = gedcom
        Global.settings.currentTree.root = selected
        Global.indi = selected
        Global.familyNum = 0
        Global.shouldSave = false
        Global.edited = false
        return treeId
    }

    fun close(context: Context, treeId: Int) {
        Global.gc = null
        Memory.clear()
        runBlocking { TreeUtil.deleteTree(treeId) }
        File(context.filesDir, "$treeId.json").delete()
    }
}
