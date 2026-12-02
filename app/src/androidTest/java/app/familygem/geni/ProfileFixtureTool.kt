package app.familygem.geni

import android.content.Intent
import androidx.appcompat.app.AppCompatDelegate
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.Global
import app.familygem.Memory
import app.familygem.geni.map.GeniMapper
import app.familygem.geni.sync.GeniLink
import app.familygem.geni.sync.GeniTreeInfo
import app.familygem.detail.FamilyActivity
import app.familygem.profile.ProfileActivity
import app.familygem.util.TreeUtil
import kotlinx.coroutines.runBlocking
import org.folg.gedcom.model.ChildRef
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Media
import org.folg.gedcom.model.MediaRef
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.ParentFamilyRef
import org.folg.gedcom.model.Person
import org.folg.gedcom.model.SpouseRef
import org.folg.gedcom.model.SpouseFamilyRef
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Not a test: opens the Profile card on Anna Orlova of the Profile artboard (an in-memory tree, auto save off, the open tree made a Geni
 * tree with a stored snapshot) and keeps it open for `-e profileHold <seconds>`, so that it can be driven and captured with adb.
 * `-e profileMode`: `dark` (Geni Dark appearance), `local` (not on Geni, no media), `long` (very long names), `bare` (no details at all).
 * `-e profileTarget family` opens the Family card of the couple instead (with the dates, the marriage, an adopted and a foster child, and Anna's parents of the Family artboard);
 * `profileMode` `empty` there gives a family without a partner or a child.
 */
@RunWith(AndroidJUnit4::class)
class ProfileFixtureTool {

    private fun fact(tag: String, date: String? = null, place: String? = null, value: String? = null, cause: String? = null) = EventFact().apply {
        this.tag = tag
        date?.let { this.date = it }
        place?.let { this.place = it }
        value?.let { this.value = it }
        cause?.let { this.cause = it }
    }

    private fun person(id: String, name: String, sex: String) = Person().apply {
        this.id = id
        addName(Name().apply { value = name })
        addEventFact(fact("SEX", value = sex))
    }

    /**
     * `-e profileMode cleanup` with any hold: removes the rows a run that was killed (an APK reinstalled during the hold) left on the open tree,
     * only when they are exactly the fixture's (root profile-1, one link of I1 to profile-1).
     */
    private fun cleanup() {
        GeniGlue.install()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val treeId = Global.settings.openTree
        val store = Geni.store(context)
        val tree = runBlocking { store.tree(treeId) }
        val links = runBlocking { store.links(treeId) }
        android.util.Log.i("ProfileFixture", "cleanup: tree=$tree links=${links.map { it.gedcomId to it.geniId }}")
        assumeTrue("not the fixture's rows", tree?.rootGeniId == "profile-1" && links.all { it.geniId == "profile-1" && it.gedcomId == "I1" })
        runBlocking { store.deleteTree(treeId) }
        GeniTrees.remove(treeId)
    }

    @Test
    fun hold() {
        val args = InstrumentationRegistry.getArguments()
        val seconds = args.getString("profileHold")?.toLongOrNull()
        assumeTrue("not requested", seconds != null)
        val mode = args.getString("profileMode") ?: ""
        if (mode == "cleanup") return cleanup()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        GeniGlue.install()
        assumeTrue("needs an open tree", Global.settings.currentTree != null)
        val treeId = Global.settings.openTree
        val autoSave = Global.settings.autoSave
        Global.settings.autoSave = false
        val geni = mode != "local"
        val long = mode == "long"
        val anna = person("I1", if (long) "Anna Petrovna Konstantinovna Orlova-Vishnevetskaya of the Lower Volga /Orlova-Vishnevetskaya/" else "Anna Petrovna /Orlova/", "F").apply {
            // The Russian name as Geni's sync stores it (a name in another language), with a birth surname
            if (!long) app.familygem.geni.map.LocaleNames.set(this, "ru", app.familygem.geni.map.LocaleName.of(mapOf(
                app.familygem.geni.map.LocaleName.FIRST to "Анна", app.familygem.geni.map.LocaleName.MIDDLE to "Петровна",
                app.familygem.geni.map.LocaleName.LAST to "Орлова", app.familygem.geni.map.LocaleName.MAIDEN to "Петрова")))
            if (!long) addName(Name().apply { value = "Anna /Petrova/"; type = "birth" })
            GeniMapper.setGivenNameParts(this, app.familygem.geni.map.GivenNameParts("Anna", "Petrovna"))
            GeniMapper.setTag(this, GeniMapper.DISPLAY_NAME_TAG, "")
            addEventFact(fact("BIRT", "BET 1937 AND 1938").also {
                // A structured place: the editor shows each part, and editing one keeps the others
                GeniMapper.setLocation(it, app.familygem.geni.map.LocationParts.of(mapOf("city" to "Kazan", "state" to "Tatarstan", "country" to "Russia")))
                it.addSourceCitation(org.folg.gedcom.model.SourceCitation().apply { value = "Brother's letter" })
            })
            addEventFact(fact("BAPM", "1939", "St. Nicholas Church, Tula"))
            addEventFact(fact("DEAT", "BEF MAR 1990", "Tula", cause = "Old age"))
            addEventFact(fact("BURI", "1990", "Vvedenskoye Cemetery, Tula"))
            addEventFact(fact("OCCU", value = "Teacher"))
            if (!long) names.first { it.type == null && !app.familygem.geni.map.LocaleNames.isLocalized(it) }.nickname = "Anya, Aunt Anya"
            if (mode != "bare" && mode != "local") {
                GeniMapper.setTag(this, GeniMapper.NAME_TITLE_TAG, "Dr.")
                GeniMapper.setTag(this, GeniMapper.ABOUT_TAG, "Taught literature in Tula for thirty years. Known in the family as Aunt Anya.")
                GeniMapper.setBoolean(this, GeniMapper.PUBLIC_TAG, false)
            }
            if (geni) GeniMapper.setGeniId(this, "profile-1")
        }
        val nikolai = person("I2", "Nikolai /Petrov/", "M")
        val ivan = person("I3", "Ivan /Petrov/", "M")
        val mary = person("I4", "Mary Ann /Petrova/", "F").apply {
            addParentFamilyRef(ParentFamilyRef().apply { ref = "F1"; relationshipType = "adopted" })
        }
        ivan.addParentFamilyRef(ParentFamilyRef().apply { ref = "F1" })
        val family = Family().apply {
            id = "F1"
            addHusband(SpouseRef().apply { ref = "I2" })
            addWife(SpouseRef().apply { ref = "I1" })
            addChild(ChildRef().apply { ref = "I3" })
            addChild(ChildRef().apply { ref = "I4" })
        }
        anna.addSpouseFamilyRef(SpouseFamilyRef().apply { ref = "F1" })
        nikolai.addSpouseFamilyRef(SpouseFamilyRef().apply { ref = "F1" })
        val gedcom = Gedcom()
        gedcom.header = TreeUtil.createHeader("test.json")
        listOf(anna, nikolai, ivan, mary).forEach { gedcom.addPerson(it) }
        gedcom.addFamily(family)
        val familyTarget = args.getString("profileTarget") == "family"
        if (familyTarget) {
            nikolai.addEventFact(fact("BIRT", "1935")); nikolai.addEventFact(fact("DEAT", "2001"))
            ivan.addEventFact(fact("BIRT", "1960")); ivan.addEventFact(fact("DEAT", "2020"))
            mary.addEventFact(fact("BIRT", "1965"))
            val sergei = person("I5", "Sergei /Kuznetsov/", "M").apply {
                addEventFact(fact("BIRT", "1970"))
                addParentFamilyRef(ParentFamilyRef().apply { ref = "F1"; relationshipType = "foster" })
            }
            family.addChild(ChildRef().apply { ref = "I5" })
            family.addEventFact(fact("MARR", "AFT 1958", "Tula"))
            val pyotr = person("I6", "Pyotr /Orlov/", "M").apply { addSpouseFamilyRef(SpouseFamilyRef().apply { ref = "F2" }) }
            val maria = person("I7", "Maria /Orlova/", "F").apply { addSpouseFamilyRef(SpouseFamilyRef().apply { ref = "F2" }) }
            anna.addParentFamilyRef(ParentFamilyRef().apply { ref = "F2" })
            gedcom.addFamily(Family().apply {
                id = "F2"
                addHusband(SpouseRef().apply { ref = "I6" }); addWife(SpouseRef().apply { ref = "I7" })
                addChild(ChildRef().apply { ref = "I1" })
                addEventFact(fact("MARR", "1934"))
            })
            listOf(sergei, pyotr, maria).forEach { gedcom.addPerson(it) }
            if (mode == "empty") {
                family.husbandRefs.clear(); family.wifeRefs.clear(); family.childRefs.clear(); family.eventsFacts.clear()
            }
        }
        if (mode != "local" && mode != "bare") repeat(12) { i ->
            gedcom.addMedia(Media().apply { id = "M$i"; fileTag = "FILE"; file = "g$i.jpg" })
            anna.addMediaRef(MediaRef().apply { ref = "M$i" })
        }
        gedcom.createIndexes()
        Global.gc = gedcom
        Global.shouldSave = false
        Global.edited = false
        val snapshot = """{"id":"profile-1","guid":"1","email":"anna.orlova@example.org","phone_numbers":["Home · +7 [PHONE]"],
            "current_residence":{"formatted_location":"Tula, Russia"},"profile_url":"https://${Geni.config.host}/people/Anna-Orlova/1",
            "events":[{"name":"Graduation","date":{"formatted_date":"1958"}},{"name":"Moved to Tula","date":{"formatted_date":"1962"}}],
            "managers":[{"id":"profile-1"},{"id":"profile-2"}]}"""
        val store = Geni.store(context)
        val appearance = GeniSettings.appearance(context)
        fun choose(appearanceMode: AppearanceMode) {
            GeniSettings.setAppearance(context, appearanceMode)
            InstrumentationRegistry.getInstrumentation().runOnMainSync { AppCompatDelegate.setDefaultNightMode(appearanceMode.nightMode) }
        }
        // The fixture writes rows for the open tree and removes them afterwards: never over a tree that already has Geni data
        if (geni) assumeTrue("the open tree already has Geni data", runBlocking { store.tree(treeId) == null && store.links(treeId).isEmpty() })
        try {
            if (geni) {
                runBlocking {
                    store.saveTree(GeniTreeInfo(treeId, "profile-1"))
                    store.saveLinks(listOf(GeniLink(treeId, "profile-1", "I1", true, null, if (mode == "bare") null else snapshot, System.currentTimeMillis())))
                }
                GeniTrees.add(treeId)
            }
            if (mode == "dark") choose(AppearanceMode.GENI_DARK)
            if (familyTarget) {
                Memory.setLeader(family)
                ActivityScenario.launch<FamilyActivity>(Intent(context, FamilyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)).use {
                    Thread.sleep(seconds!! * 1000)
                }
            } else {
                Memory.setLeader(anna)
                ActivityScenario.launch<ProfileActivity>(Intent(context, ProfileActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)).use {
                    Thread.sleep(seconds!! * 1000)
                }
            }
        } finally {
            choose(appearance)
            if (geni) {
                GeniTrees.remove(treeId)
                runBlocking { store.deleteTree(treeId) }
            }
            Global.settings.autoSave = autoSave
            Global.settings.save()
            Global.gc = null
            Memory.clear()
        }
    }
}
