package app.familygem.geni.people

import app.familygem.Global
import org.folg.gedcom.model.ChildRef
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.ParentFamilyRef
import org.folg.gedcom.model.Person
import org.folg.gedcom.model.SpouseFamilyRef
import org.folg.gedcom.model.SpouseRef
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Who the picker greys out when linking an existing person: Anna (I1) with parents, a brother, a half-sister, a husband, a child and a grandchild. */
@RunWith(RobolectricTestRunner::class)
class PickerRulesTest {

    @After fun closeTree() { Global.gc = null }

    private fun person(id: String) = Person().apply { this.id = id; addName(Name().apply { value = "P$id /X/" }) }

    private fun family(id: String, husband: String?, wife: String?, vararg children: String) = Family().apply {
        this.id = id
        husband?.let { addHusband(SpouseRef().apply { ref = it }) }
        wife?.let { addWife(SpouseRef().apply { ref = it }) }
        children.forEach { addChild(ChildRef().apply { ref = it }) }
    }

    private fun tree(): Gedcom {
        // F1: I2 + I3 with I1 and I4 (brother); F2: I2 with I5 (half-sister); F3: I1 + I6 with I7 (child); F4: I7 + I8 with I9 (grandchild); F5: I10 + I11 with I2 (grandparents)
        val people = (1..12).associate { "I$it" to person("I$it") }
        fun child(of: String, family: String) = people[of]!!.addParentFamilyRef(ParentFamilyRef().apply { ref = family })
        fun spouse(of: String, family: String) = people[of]!!.addSpouseFamilyRef(SpouseFamilyRef().apply { ref = family })
        child("I1", "F1"); child("I4", "F1"); child("I5", "F2"); child("I7", "F3"); child("I9", "F4"); child("I2", "F5")
        spouse("I2", "F1"); spouse("I3", "F1"); spouse("I2", "F2"); spouse("I1", "F3"); spouse("I6", "F3"); spouse("I7", "F4"); spouse("I8", "F4")
        spouse("I10", "F5"); spouse("I11", "F5")
        val gedcom = Gedcom()
        people.values.forEach { gedcom.addPerson(it) }
        listOf(family("F1", "I2", "I3", "I1", "I4"), family("F2", "I2", null, "I5"), family("F3", "I6", "I1", "I7"),
            family("F4", "I7", "I8", "I9"), family("F5", "I10", "I11", "I2")).forEach { gedcom.addFamily(it) }
        gedcom.createIndexes()
        Global.gc = gedcom
        return gedcom
    }

    @Test fun thePersonItselfCannotBeChosen() {
        val gedcom = tree()
        assertEquals(Unavailable.SELF, PickerRules.forPerson(gedcom, gedcom.getPerson("I1"))["I1"])
    }

    @Test fun everyCloseRelativeIsAlreadyOne() {
        val gedcom = tree()
        val rules = PickerRules.forPerson(gedcom, gedcom.getPerson("I1"))
        for (id in listOf("I2", "I3", "I4", "I5", "I6", "I7")) assertEquals(id, Unavailable.RELATIVE, rules[id])
    }

    @Test fun ancestorsAndDescendantsBeyondTheCloseOnesAreTagged() {
        val gedcom = tree()
        val rules = PickerRules.forPerson(gedcom, gedcom.getPerson("I1"))
        assertEquals(Unavailable.ANCESTOR, rules["I10"])
        assertEquals(Unavailable.ANCESTOR, rules["I11"])
        assertEquals(Unavailable.DESCENDANT, rules["I9"])
    }

    @Test fun unrelatedPeopleStayAvailable() {
        val gedcom = tree()
        val rules = PickerRules.forPerson(gedcom, gedcom.getPerson("I1"))
        assertFalse(rules.containsKey("I8"))
        assertFalse(rules.containsKey("I12"))
    }

    @Test fun aFamilyBlocksItsPartnersAndChildren() {
        val gedcom = tree()
        val rules = PickerRules.forFamily(gedcom, gedcom.getFamily("F1"))
        assertEquals(setOf("I2", "I3", "I1", "I4"), rules.keys)
        assertEquals(Unavailable.IN_FAMILY, rules["I4"])
    }
}
