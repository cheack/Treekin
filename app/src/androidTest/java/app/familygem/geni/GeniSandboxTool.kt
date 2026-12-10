package app.familygem.geni

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Developer tool, not a test: calls the Geni sandbox API with the login stored by the installed app,
 * to set up and inspect cases (conflicts, merged and deleted profiles) for checks on a device.
 * Skipped unless started with arguments, and only against sandbox.geni.com. Responses go to logcat (tag GeniTool).
 *
 * Run without uninstalling the app (connectedAndroidTest would remove it and its login):
 * `gradle :app:installDebug :app:installDebugAndroidTest`, then
 * `adb shell am instrument -w -e class app.familygem.geni.GeniSandboxTool -e geniGet "profile-1"
 *  net.cheack.treekin.test/androidx.test.runner.AndroidJUnitRunner`;
 * `-e geniPost "profile-1/update" -e geniParams "occupation=Pilot"` posts form parameters (pairs joined by `&`, `\n` in a value is a line break).
 * `-e geniFile /sdcard/Android/data/net.cheack.treekin/files/x.pdf` adds the file's bytes, base64, as the `file` parameter
 * (`-e geniFileParam name` changes the key), for the document and video upload probes.
 * `-e geniTokenShape 1` logs the stored tokens' length, punctuation and expiry, never their characters otherwise.
 * `-e geniBadToken 1` sends `user` once with the stored access token altered, outside the client (the login is left alone), and logs the HTTP code;
 * `-e geniBadToken same` sends it unaltered (a token revoked on Geni).
 */
@RunWith(AndroidJUnit4::class)
class GeniSandboxTool {

    @Test
    fun call() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val get = args.getString("geniGet")
        val post = args.getString("geniPost")
        val shape = args.getString("geniTokenShape") != null
        val badToken = args.getString("geniBadToken") != null
        assumeTrue("no geniGet, geniPost, geniTokenShape or geniBadToken argument", get != null || post != null || shape || badToken)
        check(Geni.config.host == "sandbox.geni.com") { "the tool only talks to the sandbox" }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        if (shape || badToken) {
            val stored = app.familygem.geni.auth.EncryptedTokenStore(context).get()
            if (stored == null) { Log.i("GeniTool", "no stored login"); return@runBlocking }
            if (shape) {
                fun describe(token: String?) = token?.let { "length ${it.length}, punctuation [${it.filterNot(Char::isLetterOrDigit).toSet().sorted().joinToString("")}]" } ?: "none"
                Log.i("GeniTool", "access: ${describe(stored.token)}; refresh: ${describe(stored.refreshToken)}; expires in ${(stored.expiresAtMillis - System.currentTimeMillis()) / 60000} min")
            }
            if (badToken) {
                val altered = if (args.getString("geniBadToken") == "same") stored.token else stored.token.dropLast(1) + if (stored.token.last() == 'A') 'B' else 'A'
                val request = okhttp3.Request.Builder().url("https://${Geni.config.host}/api/user").header("Authorization", "Bearer $altered").build()
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    okhttp3.OkHttpClient().newCall(request).execute().use {
                        Log.i("GeniTool", "${args.getString("geniBadToken")} token: HTTP ${it.code}, WWW-Authenticate ${it.header("WWW-Authenticate")}, body ${it.body?.string()?.take(300)}")
                    }
                }
            }
            return@runBlocking
        }
        val client = Geni.client(context)
        val response = if (get != null) client.getJson(get) else {
            val params = args.getString("geniParams").orEmpty().split('&').filter { it.isNotEmpty() }
                .map { it.substringBefore('=') to it.substringAfter('=', "").replace("\\n", "\n") }
            val file = args.getString("geniFile")?.let { java.io.File(it).readBytes() }
            val withFile = if (file == null) params else
                params + ((args.getString("geniFileParam") ?: "file") to android.util.Base64.encodeToString(file, android.util.Base64.NO_WRAP))
            client.post(post!!, withFile, 120)
        }
        response.chunked(3000).forEach { Log.i("GeniTool", it) }
    }
}
