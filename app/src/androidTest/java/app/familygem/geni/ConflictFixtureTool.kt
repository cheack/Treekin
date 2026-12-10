package app.familygem.geni

import android.content.Intent
import androidx.appcompat.app.AppCompatDelegate
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.geni.api.GeniClient
import app.familygem.geni.api.RateLimiter
import app.familygem.geni.auth.AuthResult
import app.familygem.geni.auth.TokenStore
import app.familygem.geni.map.GeniMapper
import app.familygem.geni.map.GivenNameParts
import app.familygem.geni.sync.GeniLink
import app.familygem.geni.sync.JobKind
import app.familygem.geni.sync.JobState
import app.familygem.geni.sync.LocalPerson
import app.familygem.geni.sync.LocalTree
import app.familygem.geni.sync.UploadJob
import app.familygem.geni.ui.GeniConflictActivity
import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Gedcom
import org.folg.gedcom.model.Person
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/**
 * Not a test: opens the Conflict screen on the two fields of the Conflict artboard (Death and Name) against a fake Geni
 * (an OkHttp interceptor), and keeps it open for `-e conflictHold <seconds>`, so that it can be driven and captured with adb. Skipped without the argument.
 * The job and links live in a throwaway tree 9999 of the Geni store; the app's own tree is not touched.
 * `-e conflictMode`: `offlineAfterLoad` (the network fails after the values are loaded), `stale` (Geni changes after the first read),
 * `gone` (the profile is deleted), `resolved` (the job is no longer in conflict), `offline` (no network at all),
 * `long` (a third group with long values). `-e conflictDark 1` uses the Geni Dark appearance, `-e conflictUnion 1` is not supported.
 */
@RunWith(AndroidJUnit4::class)
class ConflictFixtureTool {

    private val treeId = 9999
    private val snapshot = """{"id":"profile-1","first_name":"Nikolai","last_name":"Petrov","is_alive":false,"death":{"date":{"year":2000},"location":{"place_name":"Kaluga"}},"occupation":"Clerk"}"""
    private fun geni(version: Int) = """{"id":"profile-1","first_name":"${if (version == 1) "Nikolai Ivanovich" else "Nikolai"}","last_name":"Petrov","is_alive":false,""" +
        """"death":{"date":{"year":2001,"month":3,"day":12},"location":{"place_name":"Moscow"}},"occupation":"Clerk"}"""

    @Test
    fun hold() {
        val args = InstrumentationRegistry.getArguments()
        val seconds = args.getString("conflictHold")?.toLongOrNull()
        assumeTrue("not requested", seconds != null)
        val mode = args.getString("conflictMode") ?: "normal"
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        GeniGlue.install()
        val realHost = Geni.host!!
        val store = Geni.store(context)
        val person = Person().apply {
            id = "I1"
            GeniMapper.applyProfile(Gedcom(), this, Gson().fromJson(snapshot, app.familygem.geni.api.GeniProfile::class.java))
            GeniMapper.setGeniId(this, "profile-1")
            names.single().value = "Nikolai Ivanovich /Petrov/"
            GeniMapper.setGivenNameParts(this, GivenNameParts("Nikolai", "Ivanovich"))
            eventsFacts.single { it.tag == "DEAT" }.apply {
                date = "BET 2000 AND 2001"
                place = "Tula"
            }
            if (mode == "long") eventsFacts.single { it.tag == "OCCU" }.value = "Chief of the long distance railway station with a very long job title that must wrap"
        }
        val tree = Gedcom().apply { addPerson(person) }
        // The real host for everything but the fixture tree
        Geni.host = object : TreeHost by realHost {
            // Members with a default body are not delegated by `by`: forwarded by hand
            override fun dateText(gedcom: String) = realHost.dateText(gedcom)
            override suspend fun <T> edit(treeId: Int, block: (Gedcom) -> T): T = if (treeId == this@ConflictFixtureTool.treeId) block(tree) else realHost.edit(treeId, block)
            override suspend fun savedTree(treeId: Int): LocalTree = if (treeId == this@ConflictFixtureTool.treeId) LocalTree.capture(tree) else realHost.savedTree(treeId)
            override suspend fun savedPerson(treeId: Int, gedcomId: String): LocalPerson? =
                if (treeId == this@ConflictFixtureTool.treeId) LocalTree.capture(tree).people.firstOrNull { it.gedcomId == gedcomId } else realHost.savedPerson(treeId, gedcomId)
            override fun treeExists(treeId: Int) = treeId == this@ConflictFixtureTool.treeId || realHost.treeExists(treeId)
        }
        var requests = 0
        // Geni's answers come from an interceptor: no socket, so no cleartext rule applies and offline is an IOException
        val fake = Interceptor { chain ->
            val url = chain.request().url.toString()
            requests++
            if (mode == "offline" || (mode == "offlineAfterLoad" && requests >= 2)) throw IOException("fixture offline")
            val body = when {
                !url.contains("/profile?ids=") -> "{}"
                mode == "gone" -> """{"id":"profile-1","deleted":true}"""
                mode == "stale" && requests >= 2 -> geni(2)
                else -> geni(1)
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }
        val tokens = object : TokenStore {
            override fun get() = AuthResult.Success("abc", Long.MAX_VALUE)
            override fun save(token: AuthResult.Success) {}
            override fun clear() {}
            override fun replace(expected: AuthResult.Success, token: AuthResult.Success) = false
            override fun clearIf(expected: AuthResult.Success) = false
            override val sessionEnded = false
            override var pendingState: String? = null
            override var pendingVerifier: String? = null
        }
        val field = Geni::class.java.getDeclaredField("client").apply { isAccessible = true }
        val realClient = field.get(Geni)
        field.set(Geni, GeniClient("https://fixture.invalid/api/".toHttpUrl(), tokens, RateLimiter { System.currentTimeMillis() }, OkHttpClient.Builder().addInterceptor(fake).build()))
        val appearance = GeniSettings.appearance(context)
        fun choose(mode: AppearanceMode) {
            GeniSettings.setAppearance(context, mode)
            InstrumentationRegistry.getInstrumentation().runOnMainSync { AppCompatDelegate.setDefaultNightMode(mode.nightMode) }
        }
        try {
            runBlocking {
                store.deleteTree(treeId)
                store.saveLinks(listOf(GeniLink(treeId, "profile-1", "I1", true, null, snapshot, 0)))
                val job = UploadJob(treeId = treeId, key = "fixture:conflict", kind = JobKind.UPDATE_PROFILE, geniId = "profile-1", personGedcomId = "I1",
                    params = emptyList(), label = "Nikolai Petrov", localHash = 0, state = if (mode == "resolved") JobState.PENDING else JobState.CONFLICT)
                val id = store.saveJob(job)
                if (args.getString("conflictDark") != null) choose(AppearanceMode.GENI_DARK)
                ActivityScenario.launch<GeniConflictActivity>(GeniConflictActivity.intent(context, treeId, id, "Nikolai Petrov").setClassName(context, GeniConflictActivity::class.java.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)).use { Thread.sleep(seconds!! * 1000) }
            }
        } finally {
            choose(appearance)
            field.set(Geni, realClient)
            Geni.host = realHost
            runBlocking { store.deleteTree(treeId) }
        }
    }
}
