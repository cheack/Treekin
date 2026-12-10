package app.familygem.geni.media

import app.familygem.geni.map.GeniMapper
import app.familygem.geni.sync.DocumentSync
import app.familygem.geni.sync.PhotoSync
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Media
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.Person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Who else is tagged in a Geni photo or document: the people of the tree holding a copy with the same Geni ID. */
@RunWith(RobolectricTestRunner::class)
class MediaCardModelTest {

    private fun media(tag: String? = null, id: String? = null) = Media().apply { if (tag != null) GeniMapper.setTag(this, tag, id) }

    private fun person(id: String, name: String, vararg media: Media) = Person().apply {
        this.id = id
        addName(Name().apply { value = name })
        media.forEach { addMedia(it) }
    }

    @Test
    fun listsTheOthersHoldingTheSamePhotoByName() {
        val own = media(PhotoSync.PHOTO_TAG, "photo-1")
        val owner = person("I1", "Vera /Petrova/", own)
        val ivan = person("I2", "Ivan /Petrov/", media(PhotoSync.PHOTO_TAG, "photo-1"))
        val anna = person("I3", "Anna /Petrova/", media(PhotoSync.PHOTO_TAG, "photo-1"))
        val other = person("I4", "Oleg /Orlov/", media(PhotoSync.PHOTO_TAG, "photo-2"))
        // The same ID as a document is another record: not this photo
        val document = person("I5", "Boris /Sidorov/", media(DocumentSync.DOCUMENT_TAG, "photo-1"))
        val gedcom = Gedcom().apply { listOf(owner, ivan, anna, other, document).forEach { addPerson(it) } }

        assertEquals(listOf("I3", "I2"), MediaCardModel.taggedOthers(gedcom, own, listOf(owner))!!.map { it.id })
    }

    @Test
    fun aMediaNotFromGeniHasNoTags() {
        val own = media()
        val owner = person("I1", "Vera /Petrova/", own)
        assertNull(MediaCardModel.taggedOthers(Gedcom().apply { addPerson(owner) }, own, listOf(owner)))
    }
}
