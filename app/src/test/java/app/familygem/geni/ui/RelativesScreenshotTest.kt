package app.familygem.geni.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import app.familygem.Global
import app.familygem.geni.profile.RelativeMember
import app.familygem.geni.profile.RelativesActions
import app.familygem.geni.profile.RelativesGroup
import app.familygem.geni.profile.RelativesOverviewModel
import app.familygem.geni.profile.RelativesOverviewScreen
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
 * The production Relatives screen on the model read from a tree: Anna Orlova with her parents and a brother, a half-sister through her father,
 * and her own family with Nikolai, a child and an adopted and a foster child. 390 x 1000 like the other screens.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w390dp-h1000dp-notnight-xhdpi")
class RelativesScreenshotTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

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

    private fun overview(): app.familygem.geni.profile.RelativesOverview {
        val anna = person("I1", "Anna /Orlova/", fact("BIRT", "ABT 1938"), fact("DEAT", "1990"))
        val pyotr = person("I2", "Pyotr /Orlov/", fact("BIRT", "1910"), fact("DEAT", "1975"))
        val maria = person("I3", "Maria /Orlova/", fact("BIRT", "1914"))
        val boris = person("I4", "Boris /Orlov/", fact("BIRT", "1936"))
        val olga = person("I5", "Olga /Orlova/", fact("BIRT", "1946"))
        val nikolai = person("I6", "Nikolai /Petrov/", fact("BIRT", "1935"), fact("DEAT", "2001"))
        val ivan = person("I7", "Ivan /Petrov/", fact("BIRT", "1960"))
        val mary = person("I8", "Mary Ann /Petrova/", fact("BIRT", "1965"))
        val sergei = person("I9", "Sergei /Kuznetsov/", fact("BIRT", "1970"))
        anna.addParentFamilyRef(ParentFamilyRef().apply { ref = "F1" })
        boris.addParentFamilyRef(ParentFamilyRef().apply { ref = "F1" })
        olga.addParentFamilyRef(ParentFamilyRef().apply { ref = "F2" })
        ivan.addParentFamilyRef(ParentFamilyRef().apply { ref = "F3" })
        mary.addParentFamilyRef(ParentFamilyRef().apply { ref = "F3"; relationshipType = "adopted" })
        sergei.addParentFamilyRef(ParentFamilyRef().apply { ref = "F3"; relationshipType = "foster" })
        pyotr.addSpouseFamilyRef(SpouseFamilyRef().apply { ref = "F1" })
        pyotr.addSpouseFamilyRef(SpouseFamilyRef().apply { ref = "F2" })
        maria.addSpouseFamilyRef(SpouseFamilyRef().apply { ref = "F1" })
        anna.addSpouseFamilyRef(SpouseFamilyRef().apply { ref = "F3" })
        nikolai.addSpouseFamilyRef(SpouseFamilyRef().apply { ref = "F3" })
        val gedcom = Gedcom()
        listOf(anna, pyotr, maria, boris, olga, nikolai, ivan, mary, sergei).forEach { gedcom.addPerson(it) }
        gedcom.addFamily(family("F1", "I2", "I3", "I1", "I4"))
        gedcom.addFamily(family("F2", "I2", null, "I5"))
        gedcom.addFamily(family("F3", "I6", "I1", "I7", "I8", "I9"))
        gedcom.createIndexes()
        Global.gc = gedcom // The portraits ask the open tree for the person's main media
        return RelativesOverviewModel.build(ApplicationProvider.getApplicationContext(), gedcom, anna)
    }

    private val actions = object : RelativesActions {
        override val canLink = true
        override fun back() {}
        override fun openRelative(member: RelativeMember) {}
        override fun memberMenu(group: RelativesGroup, member: RelativeMember) {}
        override fun groupMenu(group: RelativesGroup) {}
        override fun openFamily(group: RelativesGroup) {}
        override fun newRelative() {}
        override fun linkRelative() {}
    }

    private fun shoot(look: Look) {
        val overview = overview()
        rule.shoot("relatives", look) { RelativesOverviewScreen(overview, intArrayOf(0, 0, 0, 0), actions) }
    }

    @Test fun light() = shoot(Look.LIGHT)
    @Test fun dark() = shoot(Look.DARK)
    @Test fun largeText() = shoot(Look.LARGE_TEXT)
    @Test fun rtl() = shoot(Look.RTL)
}
