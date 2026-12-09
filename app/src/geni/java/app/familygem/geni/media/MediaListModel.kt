package app.familygem.geni.media

import app.familygem.U
import app.familygem.geni.profile.MediaOverviewModel
import app.familygem.geni.profile.RefCounter
import app.familygem.visitor.MediaLeaders
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Media
import org.folg.gedcom.model.Person
import org.folg.gedcom.model.Source

/** Whom a media of the Media screen belongs to: the record that holds it, or the tree itself for a shared media. */
sealed interface MediaOwner {
    data class OfPerson(val name: String) : MediaOwner
    data class OfFamily(val names: List<String>) : MediaOwner
    data class OfSource(val title: String?) : MediaOwner
    /** A shared media, used by [uses] records. */
    data class Shared(val uses: Int) : MediaOwner
    /** A note, a repository or another record: the tile shows no owner. */
    data object Other : MediaOwner
}

/** A tile of the Media screen. [caption] is the title (with the file name in Expert mode), as on a person's Photos and documents. */
class MediaEntry(val wrapper: MediaLeaders.MediaWrapper, val caption: String?, val owner: MediaOwner) {
    val media: Media get() = wrapper.media
}

object MediaEntries {

    /** Every media of [gedcom] in the order of the old Media page (shared ones first); only the shared ones for a media picker. */
    fun build(gedcom: Gedcom, sharedOnly: Boolean, unnamed: String): List<MediaEntry> {
        val wrappers = MediaLeaders(sharedOnly).also { gedcom.accept(it) }.list
        val uses = if (wrappers.any { it.media.id != null }) RefCounter().also { gedcom.accept(it) }.counts else emptyMap()
        fun name(person: Person) = U.properName(person).ifBlank { unnamed }
        return wrappers.map { wrapper ->
            val owner = when (val leader = wrapper.leader) {
                is Media -> MediaOwner.Shared(uses[leader.id] ?: 0)
                is Person -> MediaOwner.OfPerson(name(leader))
                is Family -> MediaOwner.OfFamily((leader.getHusbands(gedcom) + leader.getWives(gedcom)).map(::name))
                is Source -> MediaOwner.OfSource((leader.title ?: leader.abbreviation)?.takeIf { it.isNotBlank() })
                else -> MediaOwner.Other
            }
            MediaEntry(wrapper, MediaOverviewModel.caption(wrapper.media), owner)
        }
    }
}
