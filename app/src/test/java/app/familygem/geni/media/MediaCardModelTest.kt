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
    fun geniTagsListTheOwnerThenThePeopleOfTheTreeThenTheOthers() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val own = media(PhotoSync.PHOTO_TAG, "photo-1")
        val owner = person("I1", "Vera /Petrova/", own).apply { GeniMapper.setTag(this, GeniMapper.GENI_ID_TAG, "profile-1") }
        // Ivan is tagged on Geni, though the tree holds no copy of the photo for him yet
        val ivan = person("I2", "Ivan /Petrov/").apply { GeniMapper.setTag(this, GeniMapper.GENI_ID_TAG, "profile-2") }
        val gedcom = Gedcom().apply { addPerson(owner); addPerson(ivan) }
        val card = MediaCardModel.build(context, gedcom, own, 0, owner)
        val tags = listOf(
            app.familygem.geni.api.GeniTagged("profile-9", "Zoe Smith", "https://www.geni.com/people/Zoe/9"),
            app.familygem.geni.api.GeniTagged("profile-2", "Ivan Petrov"),
            app.familygem.geni.api.GeniTagged("profile-1", "Vera Petrova"),
            app.familygem.geni.api.GeniTagged("profile-8", "Adam Smith")
        )
        val users = MediaCardModel.withGeniTags(context, gedcom, card, tags).users
        assertEquals(listOf("I1", "I2", null, null), users.map { it.person?.id })
        assertEquals(listOf("Adam Smith", "Zoe Smith"), users.drop(2).map { it.name })
        assertEquals("https://www.geni.com/people/Zoe/9", users[3].geniUrl)
    }

    @Test
    fun aMediaNotFromGeniHasNoTags() {
        val own = media()
        val owner = person("I1", "Vera /Petrova/", own)
        assertNull(MediaCardModel.taggedOthers(Gedcom().apply { addPerson(owner) }, own, listOf(owner)))
    }
}
