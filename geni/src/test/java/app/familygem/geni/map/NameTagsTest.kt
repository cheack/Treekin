package app.familygem.geni.map

import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Header
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.Person
import org.folg.gedcom.visitors.GedcomWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Trees saved before the fix have birth names without a type tag, which stopped the GEDCOM export. */
class NameTagsTest {

    private fun tree(vararg names: Name) = Gedcom().apply {
        header = Header()
        addPerson(Person().apply { id = "I1"; names.forEach { addName(it) } })
    }

    @Test
    fun aTypeWithoutTagGetsTheTypeTag() {
        val birth = Name().apply { value = "Maria /Smirnova/"; type = "birth" }
        val plain = Name().apply { value = "Maria /User/" }
        NameTags.repair(tree(plain, birth))
        assertEquals("TYPE", birth.typeTag)
        assertNull(plain.typeTag)
    }

    @Test
    fun anOwnTagStays() {
        val custom = Name().apply { value = "Masha"; type = "aka"; typeTag = "_TYPE" }
        NameTags.repair(tree(custom))
        assertEquals("_TYPE", custom.typeTag)
    }

    @Test
    fun aRepairedTreeExports() {
        val gedcom = tree(Name().apply { value = "Maria /Smirnova/"; type = "birth" })
        NameTags.repair(gedcom)
        val file = File.createTempFile("tree", ".ged").apply { deleteOnExit() }
        GedcomWriter().write(gedcom, file)
        assertTrue(file.readText().contains("2 TYPE birth"))
    }
}
