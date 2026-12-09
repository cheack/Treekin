package app.familygem.geni.profile

import app.familygem.U
import app.familygem.visitor.MediaContainerList
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.MediaContainer
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.Person
import org.folg.gedcom.model.Source
import org.folg.gedcom.model.SourceCitation
import org.folg.gedcom.model.Visitor
import app.familygem.Global

/** A photo or document of the person. [caption] is its title (with the file name in Expert mode), [references] counts the records using a shared media. */
class MediaItem(val wrapper: MediaContainerList.MediaWrapper, val caption: String?, val references: Int?)

/** Everything the Photos and documents screen shows for [person]; [items] come in the order of the old Media page. */
class MediaOverview(val person: Person, val name: String, val items: List<MediaItem>)

object MediaOverviewModel {

    fun build(gedcom: Gedcom, person: Person): MediaOverview {
        val list = MediaContainerList(gedcom, true).also { person.accept(it) }.list
        val references = if (list.any { it.media.id != null }) RefCounter().also { gedcom.accept(it) }.counts else emptyMap()
        val items = list.map { wrapper ->
            val media = wrapper.media
            var caption = media.title.orEmpty()
            if (Global.settings.expert && media.file != null) {
                val file = media.file.replace('\\', '/').trimEnd('/').substringAfterLast('/')
                caption += "\n$file"
            }
            MediaItem(wrapper, caption.trim('\n', ' ').ifEmpty { null }, media.id?.let { references[it] ?: 0 })
        }
        return MediaOverview(person, U.properName(person), items)
    }
}

/**
 * Counts the references to every shared media in one walk of the tree, over the same containers as the old Media page's
 * per-media count (MediaReferences).
 */
private class RefCounter : Visitor() {
    val counts = HashMap<String, Int>()

    private fun count(container: MediaContainer): Boolean {
        container.mediaRefs?.forEach { ref -> ref.ref?.let { counts[it] = (counts[it] ?: 0) + 1 } }
        return true
    }

    override fun visit(person: Person) = count(person)
    override fun visit(family: Family) = count(family)
    override fun visit(eventFact: EventFact) = count(eventFact)
    override fun visit(name: Name) = count(name)
    override fun visit(sourceCitation: SourceCitation) = count(sourceCitation)
    override fun visit(source: Source) = count(source)
}
