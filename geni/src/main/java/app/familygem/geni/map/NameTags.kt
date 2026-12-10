package app.familygem.geni.map

import org.folg.gedcom.model.Gedcom

/** The GEDCOM tag a name's type is written under: `GedcomWriter` stops on a name with a type and no tag. */
object NameTags {
    const val TYPE = "TYPE"

    /** Gives the [TYPE] tag to every typed name without one (trees saved before Geni names had it). */
    fun repair(gedcom: Gedcom) {
        for (person in gedcom.people.orEmpty()) for (name in person.names.orEmpty())
            if (name.type != null && name.typeTag == null) name.typeTag = TYPE
    }
}
