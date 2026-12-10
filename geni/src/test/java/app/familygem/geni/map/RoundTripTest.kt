package app.familygem.geni.map

import app.familygem.geni.api.GeniProfile
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Name
import org.folg.gedcom.model.Person
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Upload params → a profile as Geni would store them → the snapshot read back: the planner must find nothing more to send,
 * or the same profile would upload again and again.
 */
class RoundTripTest {

    /**
     * Applies `profile-X/update` form params the way the sandbox showed Geni does: a field is set, an empty value clears it, a date
     * is replaced as a whole by its parts, location parts change one by one, death is kept only for a deceased profile.
     */
    private fun geniStores(profile: JsonObject, params: List<Pair<String, String>>): JsonObject {
        val json = profile.deepCopy()
        val dates = mutableMapOf<String, JsonObject>()
        var alive = json.get("is_alive")?.takeIf { it.isJsonPrimitive }?.asBoolean ?: true
        for ((key, value) in params) {
            val event = Regex("""^(\w+)\[date]\[(\w+)]$""").find(key)
            val location = Regex("""^(\w+)\[location]\[(\w+)]$""").find(key)
            when {
                event != null -> {
                    val (name, part) = event.destructured
                    val date = dates.getOrPut(name) { JsonObject() } // Replaced as a whole: starts empty
                    when {
                        value.isEmpty() -> Unit
                        part == "circa" || part == "end_circa" -> if (value == "true") date.addProperty(part, true)
                        part == "range" -> date.addProperty(part, value)
                        else -> date.addProperty(part, value.toInt())
                    }
                }
                location != null -> {
                    val (name, part) = location.destructured
                    val holder = json.getAsJsonObject(name) ?: JsonObject().also { json.add(name, it) }
                    val place = holder.getAsJsonObject("location") ?: JsonObject().also { holder.add("location", it) }
                    if (value.isEmpty()) place.remove(part)
                    else if (part == "latitude" || part == "longitude") place.addProperty(part, value.toDouble())
                    else place.addProperty(part, value)
                }
                key == "is_alive" -> {
                    alive = value == "true"
                    json.addProperty("is_alive", alive)
                }
                key == "public" -> json.addProperty("public", value == "true")
                key == "gender" -> if (value == "unknown") json.remove("gender") else json.addProperty("gender", value)
                key == "nicknames" -> if (value.isEmpty()) json.remove("nicknames") else json.add("nicknames", JsonArray().apply {
                    value.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(it) }
                })
                key.startsWith("names[") -> Unit // Other languages are not part of these cases
                value.isEmpty() -> json.remove(key)
                else -> json.addProperty(key, value)
            }
        }
        for ((name, date) in dates) {
            val holder = json.getAsJsonObject(name) ?: JsonObject().also { json.add(name, it) }
            if (date.size() == 0) holder.remove("date") else holder.add("date", date)
        }
        if (alive) { // Geni ignores death while the profile is alive
            json.remove("death")
            json.remove("cause_of_death")
        }
        listOf("birth", "baptism", "death", "burial").forEach { name ->
            json.getAsJsonObject(name)?.let { event ->
                if (event.getAsJsonObject("location")?.size() == 0) event.remove("location")
                if (event.size() == 0) json.remove(name)
            }
        }
        return json
    }

    private val start = JsonParser.parseString(
        """{"id":"profile-1","first_name":"Ivan","last_name":"Petrov","gender":"male","is_alive":true,
           "birth":{"date":{"year":1950,"month":3,"day":12},"location":{"place_name":"Tula","country":"Russia"}}}"""
    ).asJsonObject

    /** The person as the loader maps [start], edited by [edit], round-tripped through Geni; returns what a second plan would send. */
    private fun secondPlan(edit: (Person) -> Unit): List<Pair<String, String>> {
        val person = Person().apply { id = "I1" }
        GeniMapper.applyProfile(Gedcom(), person, Gson().fromJson(start, GeniProfile::class.java))
        edit(person)
        val local = ProfileFields.of(person)
        val sent = GeniParams.profile(ProfileFields.ofSnapshot(start.toString())!!, local)
        val stored = geniStores(start, sent)
        return GeniParams.profile(ProfileFields.ofSnapshot(stored.toString())!!, local)
    }

    private fun Person.fact(tag: String) = eventsFacts.orEmpty().firstOrNull { it.tag == tag }
        ?: EventFact().apply { this.tag = tag }.also { addEventFact(it) }

    private fun assertSettles(what: String, edit: (Person) -> Unit) =
        assertEquals("$what: a second upload", emptyList<Pair<String, String>>(), secondPlan(edit))

    @Test
    fun editsSettleAfterOneUpload() {
        assertSettles("given name with a middle name") { it.names[0].value = "Ivan Sergeevich /Petrov/" }
        assertSettles("surname") { it.names[0].value = "Ivan /Sidorov/" }
        assertSettles("suffix") { it.names[0].suffix = "Jr" }
        assertSettles("suffix after the surname") { it.names[0].value = "Ivan /Petrov/ Jr" }
        assertSettles("nicknames") { it.names[0].nickname = "Vanya,  Vanechka" }
        assertSettles("maiden name") { p -> p.addName(Name().apply { value = "Ivan /Orlov/"; type = "birth"; typeTag = NameTags.TYPE }) }
        assertSettles("sex") { p -> p.fact("SEX").value = "F" }
        assertSettles("birth date") { p -> p.fact("BIRT").date = "ABT 1951" }
        assertSettles("birth range") { p -> p.fact("BIRT").date = "BET 1950 AND 1952" }
        assertSettles("birth date cleared") { p -> p.fact("BIRT").date = null }
        assertSettles("birth place") { p -> p.fact("BIRT").place = "Moscow" }
        assertSettles("baptism") { p -> p.fact("BAPM").apply { date = "20 MAR 1950"; place = "Tula" } }
        assertSettles("death with a cause") { p -> p.fact("DEAT").apply { date = "1990"; place = "Kaluga"; cause = "Illness" } }
        assertSettles("death without a date") { p -> p.fact("DEAT").value = "Y" }
        assertSettles("burial") { p -> p.fact("BURI").date = "5 JAN 1991" }
        assertSettles("occupation") { p -> p.fact("OCCU").value = "Teacher" }
        assertSettles("about") { p -> GeniMapper.setTag(p, GeniMapper.ABOUT_TAG, "Line one\n\nLine two") }
    }
}
