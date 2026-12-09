package app.familygem.geni.api

import app.familygem.geni.auth.AuthResult
import app.familygem.geni.auth.InMemoryTokenStore
import app.familygem.geni.auth.TokenEndpoint
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicInteger

/** The code exchange and the renewal of a login from its refresh token, against one server for the API and the token endpoint. */
class TokenRenewalTest {

    private val server = MockWebServer()
    private val tokens = InMemoryTokenStore()
    private val profileJson = """{"id":"profile-1","first_name":"Ann","updated_at":"1700000000"}"""
    private var now = 1_000_000L

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.close()

    private fun endpoint() = TokenEndpoint(server.url("/"), "72", "app://authorize", now = { now })

    private fun TestScope.client() = GeniClient(
        baseUrl = server.url("/api/"),
        tokens = tokens,
        limiter = RateLimiter { testScheduler.currentTime },
        now = { now },
        refresher = endpoint()
    )

    private fun ok(body: String) = MockResponse.Builder().code(200).body(body).build()

    private fun tokenJson(access: String, refresh: String?) =
        """{"access_token":"$access",${refresh?.let { "\"refresh_token\":\"$it\"," } ?: ""}"scope":"basic","expires_in":86400}"""

    private fun form(body: String) = body.split('&').associate { URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8") }

    private fun RecordedRequest.isToken() = url.encodedPath == "/platform/oauth/request_token"

    @Test
    fun exchangeSendsCodeAndVerifierWithoutSecret() = runTest {
        server.enqueue(ok(tokenJson("a1", "r1")))
        val login = endpoint().exchange("c1", "v1")
        assertEquals(AuthResult.Success("a1", now + 86_400_000L, "r1", login.loginId), login)
        assertTrue(!login.loginId.isNullOrBlank())
        val request = server.takeRequest()
        assertTrue(request.isToken())
        assertEquals(mapOf("client_id" to "72", "grant_type" to "authorization_code", "code" to "c1", "code_verifier" to "v1",
            "redirect_uri" to "app://authorize"), form(request.body!!.utf8()))
    }

    @Test
    fun refusedCodeAsksForLogin() = runTest {
        server.enqueue(MockResponse.Builder().code(400).body("""{"error":"invalid_grant"}""").build())
        assertTrue(runCatching { endpoint().exchange("c1", "wrong") }.exceptionOrNull() is GeniAuthRequiredException)
    }

    @Test
    fun loginNearItsEndIsRenewedBeforeTheRequest() = runTest {
        tokens.save(AuthResult.Success("old", now + 60_000L, "r1", "L1"))
        server.enqueue(ok(tokenJson("new", "r2")))
        server.enqueue(ok(profileJson))
        assertEquals("profile-1", client().currentProfile().id)
        val refresh = server.takeRequest()
        assertEquals(mapOf("client_id" to "72", "grant_type" to "refresh_token", "refresh_token" to "r1"), form(refresh.body!!.utf8()))
        assertEquals("Bearer new", server.takeRequest().headers["Authorization"])
        assertEquals(AuthResult.Success("new", now + 86_400_000L, "r2", "L1"), tokens.get())
    }

    @Test
    fun expiredLoginIsRenewed() = runTest {
        tokens.save(AuthResult.Success("old", now - 1, "r1", "L1"))
        server.enqueue(ok(tokenJson("new", "r2")))
        server.enqueue(ok(profileJson))
        client().currentProfile()
        assertEquals("new", tokens.get()?.token)
    }

    @Test
    fun answerWithoutRefreshTokenKeepsTheOldOne() = runTest {
        tokens.save(AuthResult.Success("old", now - 1, "r1", "L1"))
        server.enqueue(ok(tokenJson("new", null)))
        server.enqueue(ok(profileJson))
        client().currentProfile()
        assertEquals("r1", tokens.get()?.refreshToken)
    }

    @Test
    fun a401RenewsOnceAndSendsAgain() = runTest {
        tokens.save(AuthResult.Success("old", now + 86_400_000L, "r1", "L1"))
        server.enqueue(MockResponse.Builder().code(401).build())
        server.enqueue(ok(tokenJson("new", "r2")))
        server.enqueue(ok("""{"result":"ok"}"""))
        client().post("profile-1/update", listOf("title" to "Dr"))
        assertEquals("Bearer old", server.takeRequest().headers["Authorization"])
        assertTrue(server.takeRequest().isToken())
        val again = server.takeRequest()
        assertEquals("Bearer new", again.headers["Authorization"])
        assertEquals("title=Dr", again.body!!.utf8())
    }

    @Test
    fun a401AfterRenewalAsksForLogin() = runTest {
        tokens.save(AuthResult.Success("old", now + 86_400_000L, "r1", "L1"))
        server.enqueue(MockResponse.Builder().code(401).build())
        server.enqueue(ok(tokenJson("new", "r2")))
        server.enqueue(MockResponse.Builder().code(401).build())
        assertTrue(runCatching { client().currentProfile() }.exceptionOrNull() is GeniAuthRequiredException)
        assertEquals(3, server.requestCount)
        assertNull(tokens.get())
    }

    @Test
    fun refusedRefreshTokenClearsTheLogin() = runTest {
        tokens.save(AuthResult.Success("old", now - 1, "r1", "L1"))
        server.enqueue(MockResponse.Builder().code(400).body("""{"error":"invalid_grant"}""").build())
        assertTrue(runCatching { client().currentProfile() }.exceptionOrNull() is GeniAuthRequiredException)
        assertNull(tokens.get())
    }

    @Test
    fun failedRenewalOfflineKeepsTheLogin() = runTest {
        val login = AuthResult.Success("old", now - 1, "r1", "L1")
        tokens.save(login)
        server.close() // Nothing answers
        assertTrue(runCatching { client().currentProfile() }.exceptionOrNull() is java.io.IOException)
        assertEquals(login, tokens.get())
    }

    @Test
    fun loginWithoutRefreshTokenEndsAsBefore() = runTest {
        tokens.save(AuthResult.Success("old", now - 1))
        assertTrue(runCatching { client().currentProfile() }.exceptionOrNull() is GeniAuthRequiredException)
        assertEquals(0, server.requestCount)
    }

    /** Geni replaces the refresh token on every use: requests that find the login expired together renew it once. */
    @Test
    fun concurrentRequestsRenewOnce() = runTest {
        tokens.save(AuthResult.Success("old", now - 1, "r1", "L1"))
        val renewals = AtomicInteger()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.isToken()) ok(tokenJson("new${renewals.incrementAndGet()}", "r2")) else ok(profileJson)
        }
        val client = client()
        val a = async { client.currentProfile() }
        val b = async { client.currentProfile() }
        a.await(); b.await()
        assertEquals(1, renewals.get())
        assertEquals("new1", tokens.get()?.token)
    }

    /** Answers the token request with [answer] after [during] ran, as if the user acted while the refresh was on its way. */
    private fun renewalWith(during: () -> Unit, answer: String = tokenJson("new", "r2"), api: () -> MockResponse = { ok(profileJson) }) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = if (request.isToken()) {
                during()
                ok(answer)
            } else api()
        }
    }

    @Test
    fun signOutDuringRenewalStaysSignedOut() = runTest {
        tokens.save(AuthResult.Success("old", now - 1, "r1", "L1"))
        renewalWith(during = { tokens.clear() })
        assertTrue(runCatching { client().currentProfile() }.exceptionOrNull() is GeniAuthRequiredException)
        assertNull(tokens.get())
    }

    @Test
    fun newLoginDuringRenewalIsKept() = runTest {
        val other = AuthResult.Success("other", now + 86_400_000L, "rX", "L2")
        tokens.save(AuthResult.Success("old", now - 1, "r1", "L1"))
        renewalWith(during = { tokens.save(other) })
        assertTrue(runCatching { client().currentProfile() }.exceptionOrNull() is GeniSessionChangedException)
        assertEquals(other, tokens.get())
    }

    /** A write refused with 401 is not sent again under the account that signed in meanwhile. */
    @Test
    fun a401IsNotReplayedUnderAnotherAccount() = runTest {
        tokens.save(AuthResult.Success("old", now + 86_400_000L, "r1", "L1"))
        val other = AuthResult.Success("other", now + 86_400_000L, "rX", "L2")
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                tokens.save(other) // Another account signs in while the write is refused
                return MockResponse.Builder().code(401).build()
            }
        }
        assertTrue(runCatching { client().post("profile-1/update", listOf("title" to "Dr")) }.exceptionOrNull() is GeniSessionChangedException)
        assertEquals(1, server.requestCount)
        assertEquals(other, tokens.get())
    }

    /** Geni has replaced the refresh token once the request went out: a cancelled caller must still store the new one. */
    @Test
    fun cancelledRenewalStillStoresTheNewRefreshToken() = runTest {
        tokens.save(AuthResult.Success("old", now - 1, "r1", "L1"))
        val requested = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        renewalWith(during = { requested.countDown(); release.await(5, java.util.concurrent.TimeUnit.SECONDS) })
        val client = client()
        val job = launch(kotlinx.coroutines.Dispatchers.IO) { client.currentProfile() }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { requested.await(5, java.util.concurrent.TimeUnit.SECONDS) }
        job.cancel()
        release.countDown()
        job.join()
        assertEquals("r2", tokens.get()?.refreshToken)
    }
}
