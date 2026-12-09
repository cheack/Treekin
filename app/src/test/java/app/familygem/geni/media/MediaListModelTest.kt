package app.familygem.geni.media

import app.familygem.Global
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Media
import org.folg.gedcom.model.MediaRef
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.Person
import org.folg.gedcom.model.Source
import org.folg.gedcom.model.SpouseRef
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaListModelTest {

    private fun media(title: String?) = Media().apply { this.title = title; file = "${title ?: "x"}.jpg" }

    private fun person(id: String, name: String) = Person().apply { this.id = id; addName(Name().apply { value = name }) }

    private lateinit var gedcom: Gedcom

    @Before
    fun tree() {
        Global.settings.expert = false
        gedcom = Gedcom()
        val anna = person("I1", "Anna /Orlova/").apply { addMedia(media("Portrait")) }
        val nikolai = person("I2", "Nikolai /Petrov/")
        val nameless = person("I3", "").apply { addMedia(media(null)) }
        listOf(anna, nikolai, nameless).forEach(gedcom::addPerson)
        val family = Family().apply {
            id = "F1"
            addHusband(SpouseRef().apply { ref = "I2" })
            addWife(SpouseRef().apply { ref = "I1" })
            addMedia(media("Wedding"))
        }
        gedcom.addFamily(family)
        gedcom.addSource(Source().apply { id = "S1"; title = "Parish book"; addMedia(media("Page 12")) })
        // A shared media used twice, and one used by nobody
        gedcom.addMedia(media("Letter").apply { id = "M1" })
        gedcom.addMedia(media("Spare").apply { id = "M2" })
        anna.addMediaRef(MediaRef().apply { ref = "M1" })
        nikolai.addMediaRef(MediaRef().apply { ref = "M1" })
        gedcom.createIndexes()
    }

    @Test
    fun everyMediaComesWithItsOwnerSharedFirst() {
        val entries = MediaEntries.build(gedcom, sharedOnly = false, unnamed = "[No name]")
        assertEquals(
            listOf(
                "Letter" to MediaOwner.Shared(2),
                "Spare" to MediaOwner.Shared(0),
                "Portrait" to MediaOwner.OfPerson("Anna Orlova"),
                null to MediaOwner.OfPerson("[" + org.robolectric.RuntimeEnvironment.getApplication().getString(app.familygem.R.string.empty_name) + "]"),
                "Wedding" to MediaOwner.OfFamily(listOf("Nikolai Petrov", "Anna Orlova")),
                "Page 12" to MediaOwner.OfSource("Parish book")
            ).sortedBy { it.first.toString() },
            entries.map { it.caption to it.owner }.sortedBy { it.first.toString() }
        )
        assertEquals(listOf("Letter", "Spare"), entries.take(2).map { it.caption })
    }

    @Test
    fun aPickerListsTheSharedMediaOnly() {
        assertEquals(listOf("Letter", "Spare"), MediaEntries.build(gedcom, sharedOnly = true, unnamed = "").map { it.caption })
    }

    @Test
    fun expertCaptionsAddTheFileName() {
        Global.settings.expert = true
        try {
            assertEquals("Letter\nLetter.jpg", MediaEntries.build(gedcom, sharedOnly = true, unnamed = "").first().caption)
        } finally {
            Global.settings.expert = false
        }
    }
}
