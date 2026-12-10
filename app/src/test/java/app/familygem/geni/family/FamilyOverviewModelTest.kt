package app.familygem.geni.family

import androidx.test.core.app.ApplicationProvider
import app.familygem.Global
import app.familygem.constant.Relation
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the Family card shows, read from the tree: the Family artboard's couple, an adopted and a foster child, the parents of Anna. */
@RunWith(RobolectricTestRunner::class)
class FamilyOverviewModelTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @After fun closeTree() { Global.gc = null }

    private fun fact(tag: String, date: String? = null, place: String? = null) = EventFact().apply { this.tag = tag; this.date = date; this.place = place }

    private fun person(id: String, name: String, vararg facts: EventFact) = Person().apply {
        this.id = id
        addName(Name().apply { value = name })
        facts.forEach { addEventFact(it) }
    }

    private fun tree(withParents: Boolean = true): Pair<Gedcom, Family> {
        val nikolai = person("I1", "Nikolai /Petrov/", fact("BIRT", "1935"), fact("DEAT", "2001"))
        val anna = person("I2", "Anna /Orlova/", fact("BIRT", "ABT 1938"), fact("DEAT", "1990"))
        val ivan = person("I3", "Ivan /Petrov/", fact("BIRT", "1960"), fact("DEAT", "2020"))
        val mary = person("I4", "Mary Ann /Petrova/", fact("BIRT", "1965")).apply { addParentFamilyRef(ParentFamilyRef().apply { ref = "F1"; relationshipType = "adopted" }) }
        val sergei = person("I5", "Sergei /Kuznetsov/", fact("BIRT", "1970")).apply { addParentFamilyRef(ParentFamilyRef().apply { ref = "F1"; relationshipType = "foster" }) }
        ivan.addParentFamilyRef(ParentFamilyRef().apply { ref = "F1" })
        val family = Family().apply {
            id = "F1"
            addHusband(SpouseRef().apply { ref = "I1" }); addWife(SpouseRef().apply { ref = "I2" })
            listOf("I3", "I4", "I5").forEach { id -> addChild(ChildRef().apply { ref = id }) }
            addEventFact(fact("MARR", "AFT 1958", "Tula"))
        }
        nikolai.addSpouseFamilyRef(SpouseFamilyRef().apply { ref = "F1" })
        anna.addSpouseFamilyRef(SpouseFamilyRef().apply { ref = "F1" })
        val gedcom = Gedcom()
        listOf(nikolai, anna, ivan, mary, sergei).forEach { gedcom.addPerson(it) }
        gedcom.addFamily(family)
        if (withParents) {
            val pyotr = person("I6", "Pyotr /Orlov/"); val maria = person("I7", "Maria /Orlova/")
            anna.addParentFamilyRef(ParentFamilyRef().apply { ref = "F2" })
            gedcom.addPerson(pyotr); gedcom.addPerson(maria)
            gedcom.addFamily(Family().apply {
                id = "F2"
                addHusband(SpouseRef().apply { ref = "I6" }); addWife(SpouseRef().apply { ref = "I7" })
                addChild(ChildRef().apply { ref = "I2" })
                addEventFact(fact("MARR", "1934"))
            })
        }
        gedcom.createIndexes()
        Global.gc = gedcom
        return gedcom to family
    }

    private fun overview(withParents: Boolean = true): FamilyOverview {
        val (gedcom, family) = tree(withParents)
        return FamilyOverviewModel.build(context, gedcom, family) { if (it.tag == "MARR") "Marriage" else "Divorce" }
    }

    private fun plain(text: String?) = text?.filter { it != '⁦' && it != '⁩' }

    @Test fun partnersChildrenAndLineage() {
        val o = overview()
        assertEquals(listOf("Nikolai Petrov", "Anna Orlova"), o.partners.map { it.name })
        assertEquals(listOf("1935 – 2001", "about 1938 – 1990"), o.partners.map { plain(it.details) })
        assertEquals(listOf("Ivan Petrov", "Mary Ann Petrova", "Sergei Kuznetsov"), o.children.map { it.name })
        assertEquals(listOf(null, ChildLineage.ADOPTED, ChildLineage.FOSTER), o.children.map { it.lineage })
    }

    @Test fun aLivingChildWithOnlyABirthReadsBorn() {
        val o = overview()
        assertEquals(listOf("1960 – 2020", "born 1965", "born 1970"), o.children.map { plain(it.details) })
    }

    @Test fun eventsAndWhatCanStillBeAdded() {
        val o = overview()
        assertEquals(listOf("after 1958 · Tula"), o.events.map { it.summary })
        assertFalse(o.canAddMarriage)
        assertTrue(o.canAddDivorce)
        assertNull("a family with two partners has no room", o.addPartner)
    }

    @Test fun parentsOfAPartner() {
        val o = overview()
        val parents = o.parents.single()
        assertEquals("Parents of Anna", parents.title)
        assertEquals("Pyotr Orlov and Maria Orlova · married 1934", parents.text)
        assertEquals("I2", parents.partner.id)
        assertTrue(overview(withParents = false).parents.isEmpty())
    }

    @Test fun roomForAPartnerOrAParent() {
        val (gedcom, family) = tree()
        family.husbandRefs.clear()
        assertEquals(Relation.PARENT, FamilyOverviewModel.build(context, gedcom, family) { "" }.addPartner)
        family.childRefs.clear()
        assertEquals(Relation.PARTNER, FamilyOverviewModel.build(context, gedcom, family) { "" }.addPartner)
    }

    @Test
    fun anEventWithNothingEnteredIsBlank() {
        assertTrue(FamilyOverviewModel.isBlank(fact("DIV", date = "")))
        assertTrue(FamilyOverviewModel.isBlank(fact("DIV").apply { value = "Y" }))
        assertTrue(FamilyOverviewModel.isBlank(fact("MARR", date = "").apply { type = ""; place = "" }))
        assertFalse(FamilyOverviewModel.isBlank(fact("MARR", date = "1990")))
        assertFalse(FamilyOverviewModel.isBlank(fact("DIV", place = "Moscow")))
        assertFalse(FamilyOverviewModel.isBlank(fact("MARR").apply { type = "civil" }))
        assertFalse(FamilyOverviewModel.isBlank(fact("DIV").apply { addNote(org.folg.gedcom.model.Note().apply { value = "n" }) }))
    }
}
