package app.familygem.geni.profile

import app.familygem.Global
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Media
import org.folg.gedcom.model.MediaRef
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.Person
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The Photos and documents screen's tiles: Anna has a simple photo, a shared one also used by Boris, and a shared one on her birth. */
@RunWith(RobolectricTestRunner::class)
class MediaOverviewModelTest {

    @After fun closeTree() { Global.gc = null }

    private fun ref(id: String) = MediaRef().apply { ref = id }

    @Test fun everyMediaOfThePersonWithTheReferencesOfTheSharedOnes() {
        val gedcom = Gedcom()
        gedcom.addMedia(Media().apply { id = "M1"; title = "Wedding" })
        gedcom.addMedia(Media().apply { id = "M2" })
        val anna = Person().apply {
            id = "I1"
            addName(Name().apply { value = "Anna /Orlova/" })
            addMedia(Media().apply { title = "Portrait" })
            addMediaRef(ref("M1"))
            addEventFact(EventFact().apply { tag = "BIRT"; addMediaRef(ref("M2")) })
        }
        val boris = Person().apply { id = "I2"; addMediaRef(ref("M1")) }
        gedcom.addPerson(anna)
        gedcom.addPerson(boris)
        gedcom.createIndexes()
        Global.gc = gedcom
        val overview = MediaOverviewModel.build(gedcom, anna)
        assertEquals("Anna Orlova", overview.name)
        assertEquals(3, overview.items.size)
        val byTitle = overview.items.associate { (it.caption ?: it.wrapper.media.id) to it.references }
        assertEquals(mapOf("Wedding" to 2, "Portrait" to null, "M2" to 1), byTitle)
    }
}
