package app.familygem.geni

import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.Global
import app.familygem.Memory
import app.familygem.geni.people.PeopleFragment
import app.familygem.geni.sync.JobKind
import app.familygem.geni.sync.JobState
import app.familygem.geni.sync.UploadJob
import app.familygem.constant.Choice
import app.familygem.main.MainActivity
import app.familygem.util.TreeUtil
import kotlinx.coroutines.runBlocking
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.Person
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Not a test: opens the People screen on the people of the People artboard (an in-memory tree, auto save off, two sync marks)
 * and keeps it open for `-e peopleHold <seconds>`, so that it can be driven and captured with adb. Skipped without the argument.
 * `-e peoplePicker 1` opens a person picker (`Choice.PERSON`) instead. `-e peopleDate 1` adds a person per kind of birth date, to look at unknown, approximate and range dates.
 */
@RunWith(AndroidJUnit4::class)
class PeopleFixtureTool {

    private fun person(id: String, name: String, birth: String?, death: String?, place: String?, deathPlace: String? = place) = Person().apply {
        this.id = id
        addName(Name().apply { value = name })
        birth?.let { addEventFact(EventFact().apply { tag = "BIRT"; date = it; if (place != null) this.place = place }) }
        death?.let { addEventFact(EventFact().apply { tag = "DEAT"; date = it; if (deathPlace != null) this.place = deathPlace }) }
    }

    @Test
    fun hold() {
        val args = InstrumentationRegistry.getArguments()
        val seconds = args.getString("peopleHold")?.toLongOrNull()
        assumeTrue("not requested", seconds != null)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        GeniGlue.install()
        val treeId = Global.settings.openTree
        assumeTrue("needs an open tree", Global.settings.currentTree != null)
        val autoSave = Global.settings.autoSave
        Global.settings.autoSave = false
        val gedcom = Gedcom()
        gedcom.header = TreeUtil.createHeader("test.json")
        gedcom.addPerson(person("I1", "Fyodor /Petrov/", "1905", "ABT 1972", "Tula"))
        gedcom.addPerson(person("I2", "Ivan /Petrov/", "1960", "2020", "Moscow"))
        gedcom.addPerson(person("I3", "Mary Ann /Petrova/", "1965", null, null))
        gedcom.addPerson(person("I4", "Nikolai /Petrov/", "1935", "2001", "Tula"))
        gedcom.addPerson(person("I5", "Anna /Orlova/", "ABT 1950", null, "Tula"))
        if (args.getString("peopleDate") != null) {
            gedcom.addPerson(person("I6", "Range /Born/", "BET 1900 AND 1910", null, "Kazan"))
            gedcom.addPerson(person("I7", "Before /Born/", "BEF 1890", null, null))
            gedcom.addPerson(person("I8", "Unknown /Born/", null, null, null))
            gedcom.addPerson(person("I9", "Phrase /Born/", "(about spring)", null, null))
        }
        gedcom.createIndexes()
        Global.gc = gedcom
        Global.shouldSave = false
        Global.edited = false
        val store = Geni.store(context)
        val jobs = listOf(
            UploadJob(treeId = treeId, key = "fixture:waiting", kind = JobKind.ADD_PHOTO, personGedcomId = "I3", params = emptyList(), label = "x", localHash = 0),
            UploadJob(treeId = treeId, key = "fixture:conflict", kind = JobKind.ADD_PHOTO, personGedcomId = "I4", params = emptyList(), label = "x", localHash = 0,
                state = JobState.CONFLICT)
        )
        // A run that was force-stopped left its jobs behind
        runBlocking { store.jobs(treeId).filter { it.key.startsWith("fixture:") }.forEach { store.deleteJob(it.id) } }
        val ids = mutableListOf<Long>()
        try {
            runBlocking { jobs.forEach { ids.add(store.saveJob(it)) } }
            if (args.getString("peoplePicker") != null) {
                // A person picker: the upstream list, and a tap on a row returns the person to the caller
                ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java).putExtra(Choice.PERSON, true)).use {
                    Thread.sleep(seconds!! * 1000)
                }
            } else ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { it.showFragment(if (args.getString("peopleFocus") != null) PeopleFragment.withSearchFocus() else PeopleFragment()) }
                Thread.sleep(seconds!! * 1000)
            }
        } finally {
            try {
                runBlocking { ids.forEach { store.deleteJob(it) } }
            } finally {
                Global.settings.autoSave = autoSave
                Global.settings.save()
                Global.gc = null
                Memory.clear()
            }
        }
    }
}
