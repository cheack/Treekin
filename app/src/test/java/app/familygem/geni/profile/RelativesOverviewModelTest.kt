package app.familygem.geni.profile

import androidx.test.core.app.ApplicationProvider
import app.familygem.Global
import app.familygem.geni.family.ChildLineage
import org.folg.gedcom.model.ChildRef
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.ParentFamilyRef
import org.folg.gedcom.model.Person
import org.folg.gedcom.model.SpouseFamilyRef
import org.folg.gedcom.model.SpouseRef
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The Relatives screen's groups, read from a tree: Anna with her parents, a brother, a half-sister, a husband, and an adopted child. */
@RunWith(RobolectricTestRunner::class)
class RelativesOverviewModelTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @After fun closeTree() { Global.gc = null }

    private fun fact(tag: String, date: String) = EventFact().apply { this.tag = tag; this.date = date }

    private fun person(id: String, name: String, vararg facts: EventFact) = Person().apply {
        this.id = id
        addName(Name().apply { value = name })
        facts.forEach { addEventFact(it) }
    }

    private fun family(id: String, husband: String?, wife: String?, vararg children: String) = Family().apply {
        this.id = id
        husband?.let { addHusband(SpouseRef().apply { ref = it }) }
        wife?.let { addWife(SpouseRef().apply { ref = it }) }
        children.forEach { addChild(ChildRef().apply { ref = it }) }
    }

    private fun tree(): Pair<Gedcom, Person> {
        val anna = person("I1", "Anna /Orlova/", fact("BIRT", "1938"))
        val pyotr = person("I2", "Pyotr /Orlov/")
        val maria = person("I3", "Maria /Orlova/")
        val boris = person("I4", "Boris /Orlov/")
        val olga = person("I5", "Olga /Orlova/")
        val nikolai = person("I6", "Nikolai /Petrov/")
        val ivan = person("I7", "Ivan /Petrov/")
        val mary = person("I8", "Mary /Petrova/")
        anna.addParentFamilyRef(ParentFamilyRef().apply { ref = "F1" })
        boris.addParentFamilyRef(ParentFamilyRef().apply { ref = "F1" })
        olga.addParentFamilyRef(ParentFamilyRef().apply { ref = "F2" })
        ivan.addParentFamilyRef(ParentFamilyRef().apply { ref = "F3" })
        mary.addParentFamilyRef(ParentFamilyRef().apply { ref = "F3"; relationshipType = "adopted" })
        pyotr.addSpouseFamilyRef(SpouseFamilyRef().apply { ref = "F1" })
        pyotr.addSpouseFamilyRef(SpouseFamilyRef().apply { ref = "F2" })
        maria.addSpouseFamilyRef(SpouseFamilyRef().apply { ref = "F1" })
        anna.addSpouseFamilyRef(SpouseFamilyRef().apply { ref = "F3" })
        nikolai.addSpouseFamilyRef(SpouseFamilyRef().apply { ref = "F3" })
        val gedcom = Gedcom()
        listOf(anna, pyotr, maria, boris, olga, nikolai, ivan, mary).forEach { gedcom.addPerson(it) }
        gedcom.addFamily(family("F1", "I2", "I3", "I1", "I4"))
        gedcom.addFamily(family("F2", "I2", null, "I5"))
        gedcom.addFamily(family("F3", "I6", "I1", "I7", "I8"))
        gedcom.createIndexes()
        Global.gc = gedcom
        return gedcom to anna
    }

    @Test fun groupsInTheOrderOfTheOldPage() {
        val (gedcom, anna) = tree()
        val overview = RelativesOverviewModel.build(context, gedcom, anna)
        assertEquals("Anna Orlova", overview.name)
        assertEquals(listOf(RelativesGroupKind.ORIGIN, RelativesGroupKind.HALF, RelativesGroupKind.OWN), overview.groups.map { it.kind })
        assertEquals(listOf("F1", "F2", "F3"), overview.groups.map { it.family.id })
    }

    @Test fun originFamilyListsParentsThenSiblingsWithoutThePerson() {
        val (gedcom, anna) = tree()
        val origin = RelativesOverviewModel.build(context, gedcom, anna).groups[0]
        assertEquals(listOf("Pyotr Orlov", "Maria Orlova", "Boris Orlov"), origin.members.map { it.name })
        assertEquals("Parent", origin.members[0].details)
        assertEquals("Sibling", origin.members[2].details)
    }

    @Test fun halfSiblingsComeFromTheOtherFamilyOfAParent() {
        val (gedcom, anna) = tree()
        val half = RelativesOverviewModel.build(context, gedcom, anna).groups[1]
        assertEquals(listOf("Olga Orlova"), half.members.map { it.name })
    }

    @Test fun ownFamilyListsThePartnerAndTheChildrenWithTheirLineage() {
        val (gedcom, anna) = tree()
        val own = RelativesOverviewModel.build(context, gedcom, anna).groups[2]
        assertEquals(listOf("Nikolai Petrov", "Ivan Petrov", "Mary Petrova"), own.members.map { it.name })
        assertNull(own.members[1].lineage)
        assertEquals(ChildLineage.ADOPTED, own.members[2].lineage)
        assertNull(own.members[0].lineage)
    }

    @Test fun aPersonWithoutRelativesHasNoGroups() {
        val lone = person("I9", "Lone /Person/")
        val gedcom = Gedcom().apply { addPerson(lone); createIndexes() }
        Global.gc = gedcom
        assertEquals(0, RelativesOverviewModel.build(context, gedcom, lone).groups.size)
    }
}
