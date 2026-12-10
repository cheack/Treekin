package app.familygem.geni.log

import android.util.Log
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.IOException

class ApiLogInterceptorTest {

    private val server = MockWebServer()
    private val lines = mutableListOf<Pair<Int, String>>()
    private val http = OkHttpClient.Builder().addInterceptor(ApiLogInterceptor({ p, l -> lines += p to l })).build()

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private fun get(path: String) = http.newCall(Request.Builder().url(server.url(path)).build()).execute()

    @Test
    fun logsMethodPathStatusRate() {
        server.enqueue(MockResponse.Builder().code(200).body("{}").addHeader("X-API-Rate-Remaining", "38").addHeader("X-API-Rate-Limit", "40").build())
        get("/api/profile-1/immediate-family?access_token=x&fields=id").close()
        assertEquals(1, lines.size)
        val (priority, line) = lines[0]
        assertEquals(Log.INFO, priority)
        assertTrue(line, line.startsWith("GET profile-1/immediate-family 200 "))
        assertTrue(line, line.endsWith(" ms rate 38/40"))
        assertFalse(line, line.contains("?"))
        assertFalse(line, line.contains("access_token"))
    }

    @Test
    fun noRateWithoutHeaders() {
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())
        get("/platform/oauth/request_token").close()
        assertTrue(lines[0].second, Regex("^GET platform/oauth/request_token 200 \\d+ ms$").matches(lines[0].second))
    }

    @Test
    fun logsGeniErrorOnFailure() {
        val body = """{"error":{"type":"OAuthException","message":"Invalid token"}}"""
        server.enqueue(MockResponse.Builder().code(401).body(body).build())
        val response = get("/api/user")
        assertEquals("The caller still reads the whole body", body, response.body.string())
        val (priority, line) = lines[0]
        assertEquals(Log.WARN, priority)
        assertTrue(line, line.startsWith("GET user 401 "))
        assertTrue(line, line.endsWith(" error OAuthException: Invalid token"))
    }

    @Test
    fun logsOAuthStringError() {
        server.enqueue(MockResponse.Builder().code(400).body("""{"error":"invalid_grant","error_description":"code=abc expired"}""").build())
        get("/platform/oauth/request_token").close()
        val line = lines[0].second
        assertTrue(line, line.endsWith(" error invalid_grant: code=[removed] expired"))
    }

    @Test
    fun logsIoFailureAndRethrows() {
        val url = server.url("/api/user")
        server.close()
        try {
            http.newCall(Request.Builder().url(url).build()).execute()
            fail("No exception")
        } catch (_: IOException) {
        }
        val (priority, line) = lines.single()
        assertEquals(Log.WARN, priority)
        assertTrue(line, line.startsWith("GET user failed: "))
    }

    @Test
    fun neverLogsBodies() {
        server.enqueue(MockResponse.Builder().code(500).body("""{"first_name":"Anna"}""").build())
        val form = FormBody.Builder().add("names[en-US][first_name]", "Anna").build()
        http.newCall(Request.Builder().url(server.url("/api/profile-1/update")).post(form).build()).execute().close()
        assertTrue(lines.isNotEmpty())
        lines.forEach { assertFalse(it.second, it.second.contains("Anna")) }
    }
}
