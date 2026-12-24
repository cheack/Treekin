package app.familygem.geni.sync

import app.familygem.geni.FakeTreeHost
import app.familygem.geni.map.GeniMapper
import kotlinx.coroutines.test.runTest
import org.folg.gedcom.model.ChildRef
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Person
import org.folg.gedcom.model.SpouseRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeleteRulesTest {

    @Test
    fun treeThatIsNotGeniDeletesAsUpstream() =
        assertEquals(DeleteDecision.Upstream, DeleteRules.decide(false, "profile-2", "profile-1"))

    @Test
    fun personWithoutGeniIdDeletesAsUpstream() =
        assertEquals(DeleteDecision.Upstream, DeleteRules.decide(true, null, "profile-1"))

    @Test
    fun rootPersonIsBlocked() =
        assertEquals(DeleteDecision.BlockedRoot, DeleteRules.decide(true, "profile-1", "profile-1"))

    @Test
    fun otherGeniPersonGetsTheDialog() =
        assertEquals(DeleteDecision.Dialog, DeleteRules.decide(true, "profile-2", "profile-1"))

    @Test
    fun managedIsDecidedByGuid() {
        assertTrue(DeleteRules.isManaged("""{"id":"profile-2","guid":"1165127"}""", setOf("1165127", "9")))
        assertFalse(DeleteRules.isManaged("""{"id":"profile-2","guid":"5"}""", setOf("1165127")))
        assertFalse(DeleteRules.isManaged("""{"id":"profile-2"}""", setOf("1165127")))
        assertFalse(DeleteRules.isManaged(null, setOf("1165127")))
    }

    private fun person(id: String, geniId: String) = Person().also { it.id = id; GeniMapper.setGeniId(it, geniId) }

    @Test
    fun removeFromTreeDropsPersonFamiliesAndLinksWithoutUpload() = runTest {
        val host = FakeTreeHost()
        val gedcom = Gedcom().apply {
            addPerson(person("I1", "profile-1")); addPerson(person("I2", "profile-2"))
            addFamily(Family().apply { id = "F1"; addHusband(SpouseRef().apply { ref = "I2" }) })
            addFamily(Family().apply { id = "F2"; addHusband(SpouseRef().apply { ref = "I1" }); addChild(ChildRef().apply { ref = "I2" }) })
        }
        host.trees[1] = gedcom
        val store = InMemorySyncStore()
        store.saveLinks(listOf(
            GeniLink(1, "profile-1", "I1", true, null, "{}", 0), GeniLink(1, "profile-2", "I2", true, null, "{}", 0),
            GeniLink(1, "union-1", "F1", true, null, "{}", 0), GeniLink(1, "union-2", "F2", true, null, "{}", 0)
        ))
        assertTrue(PersonRemoval(store, host).removeFromTree(1, "profile-2"))
        assertEquals(listOf("I1"), gedcom.people.map { it.id })
        assertEquals(listOf("F2"), gedcom.families.map { it.id })
        assertNull(store.link(1, "profile-2"))
        assertNull(store.link(1, "union-1"))
        assertEquals("union-2", store.link(1, "union-2")?.geniId)
        assertTrue(store.jobs(1).isEmpty())
        assertEquals(listOf(FeedRecordKind.REMOVED_FROM_DEVICE to "profile-2"), store.feedMap.values.map { it.kind to it.geniId })
        assertEquals(mapOf("profile-2" to FeedRecordKind.REMOVED_FROM_DEVICE), store.droppedProfiles(1)) // Loads of relatives never bring it back
    }

    @Test
    fun removalThatStoppedIsFinishedLater() = runTest {
        var failing = true
        val host = object : FakeTreeHost() {
            override suspend fun <T> edit(treeId: Int, block: (Gedcom) -> T): T =
                if (failing) throw java.io.IOException("Tree $treeId could not be saved") else super.edit(treeId, block)

            override suspend fun editIfChanged(treeId: Int, block: (Gedcom) -> Boolean): Boolean = edit(treeId, block)
        }
        host.trees[1] = Gedcom().apply { addPerson(person("I1", "profile-1")); addPerson(person("I2", "profile-2")) }
        val store = InMemorySyncStore()
        store.saveLinks(listOf(GeniLink(1, "profile-1", "I1", true, null, "{}", 0), GeniLink(1, "profile-2", "I2", true, null, "{}", 0)))
        // Geni confirmed the delete; the local removal failed
        runCatching { PersonRemoval(store, host).removeFromTree(1, "profile-2", FeedRecordKind.DELETED_ON_GENI) }
        assertEquals("I2", store.link(1, "profile-2")?.gedcomId)
        failing = false
        PersonRemoval(store, host).finishDropped(1)
        assertEquals(listOf("I1"), host.trees.getValue(1).people.map { it.id })
        assertNull(store.link(1, "profile-2"))
        assertEquals(listOf(FeedRecordKind.DELETED_ON_GENI to "profile-2"), store.feedMap.values.map { it.kind to it.geniId })
    }

    @Test
    fun removalWithAutoSaveOffKeepsTheLinkUntilTheTreeIsSaved() = runTest {
        val host = FakeTreeHost().apply { savesEdits = false }
        val ann = person("I2", "profile-2")
        host.trees[1] = Gedcom().apply { addPerson(person("I1", "profile-1")); addPerson(ann) }
        val store = InMemorySyncStore()
        store.saveLinks(listOf(GeniLink(1, "profile-1", "I1", true, null, "{}", 0), GeniLink(1, "profile-2", "I2", true, null, "{}", 0)))
        val removal = PersonRemoval(store, host)
        assertTrue(removal.removeFromTree(1, "profile-2"))
        assertEquals("I2", store.link(1, "profile-2")?.gedcomId) // A discard would bring the person back linked
        // The user discards: the person is back, and the removal waits
        host.trees.getValue(1).addPerson(ann)
        removal.finishDropped(1)
        assertEquals(listOf("I1", "I2"), host.trees.getValue(1).people.map { it.id })
        // Done once edits are saved again
        host.savesEdits = true
        removal.finishDropped(1)
        assertEquals(listOf("I1"), host.trees.getValue(1).people.map { it.id })
        assertNull(store.link(1, "profile-2"))
    }

    @Test
    fun aRemovalThatCannotTellThePersonSavesNothing() = runTest {
        val host = FakeTreeHost()
        // Two people carry the profile, neither under the linked ID
        host.trees[1] = Gedcom().apply { addPerson(person("I1", "profile-1")); addPerson(person("I3", "profile-2")); addPerson(person("I4", "profile-2")) }
        val store = InMemorySyncStore()
        store.saveLinks(listOf(GeniLink(1, "profile-2", "I2", true, null, "{}", 0)))
        store.dropProfile(1, "profile-2", FeedRecordKind.REMOVED_FROM_DEVICE)
        PersonRemoval(store, host).finishDropped(1)
        assertEquals(0, host.saves) // A save would start this again, without end
        assertEquals(3, host.trees.getValue(1).people.size)
    }

    @Test
    fun removalWithAutoSaveOffThenSavedDropsTheLink() = runTest {
        val host = FakeTreeHost().apply { savesEdits = false }
        host.trees[1] = Gedcom().apply { addPerson(person("I1", "profile-1")); addPerson(person("I2", "profile-2")) }
        val store = InMemorySyncStore()
        store.saveLinks(listOf(GeniLink(1, "profile-1", "I1", true, null, "{}", 0), GeniLink(1, "profile-2", "I2", true, null, "{}", 0)))
        val removal = PersonRemoval(store, host)
        assertTrue(removal.removeFromTree(1, "profile-2"))
        removal.finishDropped(1) // The save hook: the saved tree lacks the person
        assertNull(store.link(1, "profile-2"))
        assertEquals("I1", store.link(1, "profile-1")?.gedcomId)
    }

    @Test
    fun removeFromTreeOfAnUnknownPersonChangesNothing() = runTest {
        val host = FakeTreeHost().apply { trees[1] = Gedcom().apply { addPerson(person("I1", "profile-1")) } }
        assertFalse(PersonRemoval(InMemorySyncStore(), host).removeFromTree(1, "profile-9"))
        assertEquals(1, host.trees.getValue(1).people.size)
    }

    @Test
    fun removeFromTreeDropsTheWaitingEditOfThePerson() = runTest {
        val host = FakeTreeHost().apply { trees[1] = Gedcom().apply { addPerson(person("I2", "profile-2")) } }
        val store = InMemorySyncStore()
        store.saveLinks(listOf(GeniLink(1, "profile-2", "I2", true, null, "{}", 0)))
        store.saveJob(UploadJob(treeId = 1, key = "profile:profile-2", kind = JobKind.UPDATE_PROFILE, geniId = "profile-2",
            params = listOf("occupation" to "Pilot"), label = "x", localHash = 1))
        PersonRemoval(store, host).removeFromTree(1, "profile-2")
        assertTrue(store.jobs(1).isEmpty())
    }

    @Test
    fun removeFromTreeFindsThePersonByGeniTagAfterAGedcomIdEdit() = runTest {
        val host = FakeTreeHost().apply { trees[1] = Gedcom().apply { addPerson(person("I9", "profile-2")); addPerson(person("I1", "profile-1")) } }
        val store = InMemorySyncStore()
        store.saveLinks(listOf(GeniLink(1, "profile-2", "I2", true, null, "{}", 0))) // The link still has the old ID
        assertTrue(PersonRemoval(store, host).removeFromTree(1, "profile-2"))
        assertEquals(listOf("I1"), host.trees.getValue(1).people.map { it.id })
        assertNull(store.link(1, "profile-2"))
    }

    @Test
    fun removeFromTreeNeverRemovesTheRoot() = runTest {
        val host = FakeTreeHost().apply { trees[1] = Gedcom().apply { addPerson(person("I1", "profile-1")) } }
        val store = InMemorySyncStore()
        store.saveTree(GeniTreeInfo(1, "profile-1"))
        store.saveLinks(listOf(GeniLink(1, "profile-1", "I1", true, null, "{}", 0)))
        assertFalse(PersonRemoval(store, host).removeFromTree(1, "profile-1"))
        assertEquals(1, host.trees.getValue(1).people.size)
    }

    @Test
    fun removeFromTreeCancelsAQueuedDeleteOnGeni() = runTest {
        val store = InMemorySyncStore()
        var jobsAtSave: List<String>? = null
        // The save of the tree starts the uploads: the delete must be gone by then
        val host = object : FakeTreeHost() {
            override suspend fun editIfChanged(treeId: Int, block: (Gedcom) -> Boolean): Boolean =
                super.editIfChanged(treeId, block).also { jobsAtSave = store.jobMap.values.map { it.key } }
        }.apply { trees[1] = Gedcom().apply { addPerson(person("I2", "profile-2")) } }
        store.saveLinks(listOf(GeniLink(1, "profile-2", "I2", true, null, "{}", 0)))
        store.saveJob(UploadJob(treeId = 1, key = "delete:profile-2", kind = JobKind.DELETE_PROFILE, geniId = "profile-2",
            params = emptyList(), label = "x", localHash = 0))
        PersonRemoval(store, host).removeFromTree(1, "profile-2")
        assertEquals(emptyList<String>(), jobsAtSave)
        assertTrue(store.jobs(1).isEmpty())
    }
}
