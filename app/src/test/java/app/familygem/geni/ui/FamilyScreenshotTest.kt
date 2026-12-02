package app.familygem.geni.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import app.familygem.Global
import app.familygem.constant.Relation
import app.familygem.geni.family.FamilyActions
import app.familygem.geni.family.FamilyMember
import app.familygem.geni.family.FamilyOverviewModel
import app.familygem.geni.family.FamilyOverviewScreen
import app.familygem.geni.family.FamilyParents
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The production Family card (`FamilyOverviewScreen` on the model read from a tree) with the couple of the "Family" artboard:
 * Nikolai Petrov and Anna Orlova, an adopted and a foster child, and Anna's parents. 390 x 1000 like the artboard.
 * Compare these with the artboard render (docs/superpowers/plans/family-parity/README.md) before recording a change.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w390dp-h1000dp-notnight-xhdpi")
class FamilyScreenshotTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @After fun closeTree() { Global.gc = null }

    private fun fact(tag: String, date: String? = null, place: String? = null) = EventFact().apply { this.tag = tag; this.date = date; this.place = place }

    private fun person(id: String, name: String, vararg facts: EventFact) = Person().apply {
        this.id = id
        addName(Name().apply { value = name })
        facts.forEach { addEventFact(it) }
    }

    private fun overview() : app.familygem.geni.family.FamilyOverview {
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
        anna.addParentFamilyRef(ParentFamilyRef().apply { ref = "F2" })
        val pyotr = person("I6", "Pyotr /Orlov/"); val maria = person("I7", "Maria /Orlova/")
        val gedcom = Gedcom()
        listOf(nikolai, anna, ivan, mary, sergei, pyotr, maria).forEach { gedcom.addPerson(it) }
        gedcom.addFamily(family)
        gedcom.addFamily(Family().apply {
            id = "F2"
            addHusband(SpouseRef().apply { ref = "I6" }); addWife(SpouseRef().apply { ref = "I7" })
            addChild(ChildRef().apply { ref = "I2" })
            addEventFact(fact("MARR", "1934"))
        })
        gedcom.createIndexes()
        Global.gc = gedcom // The portraits ask the open tree for the person's main media
        return FamilyOverviewModel.build(ApplicationProvider.getApplicationContext(), gedcom, family) { "Married" }
    }

    private val actions = object : FamilyActions {
        override fun back() {}
        override fun openPerson(member: FamilyMember) {}
        override fun memberMenu(member: FamilyMember) {}
        override fun openEvent(event: EventFact) {}
        override fun addMarriage() {}
        override fun addDivorce() {}
        override fun addPartner(relation: Relation) {}
        override fun addChild() {}
        override fun linkChild() {}
        override fun openParents(parents: FamilyParents) {}
        override fun showDetails() {}
    }

    private fun shoot(look: Look) {
        val overview = overview()
        rule.shoot("family", look) { FamilyOverviewScreen(overview, intArrayOf(0, 0, 0, 0), actions) }
    }

    @Test fun light() = shoot(Look.LIGHT)
    @Test fun dark() = shoot(Look.DARK)
    @Test fun largeText() = shoot(Look.LARGE_TEXT)
    @Test fun rtl() = shoot(Look.RTL)
}
