package app.familygem.geni.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class RedactorTest {

    @Test
    fun redactsBearer() {
        val out = Redactor.redact("Authorization: Bearer abc123XYZ")
        assertFalse(out, out.contains("abc123XYZ"))
        assertTrue(out, out.contains("[removed]"))
    }

    @Test
    fun redactsQueryAndFormParams() {
        assertEquals("GET /api/profile?access_token=[removed]&fields=id", Redactor.redact("GET /api/profile?access_token=t0k&fields=id"))
        for (name in listOf("refresh_token", "code", "code_verifier", "client_secret", "Access_Token")) {
            val out = Redactor.redact("POST x $name=s3cr3t&grant_type=y")
            assertEquals("POST x $name=[removed]&grant_type=y", out)
        }
        val photo = Redactor.redact("https://sandbox-photos.geni.com/p/a.jpg?hash=a1b2.1765000000 done")
        assertEquals("https://sandbox-photos.geni.com/p/a.jpg?hash=[removed] done", photo)
    }

    @Test
    fun redactsJsonTokens() {
        val out = Redactor.redact("""{"access_token":"t0k","refresh_token": "r3f","expires_in":86400}""")
        assertFalse(out, out.contains("t0k"))
        assertFalse(out, out.contains("r3f"))
        assertTrue(out, out.contains("86400"))
    }

    @Test
    fun redactsEmail() {
        val out = Redactor.redact("invite sent to ann.lee+x@mail.example.org today")
        assertFalse(out, out.contains("mail.example.org"))
        assertFalse(out, out.contains("ann.lee"))
        assertTrue(out, out.endsWith("today"))
    }

    @Test
    fun redactsCookieHeader() {
        val out = Redactor.redact("Cookie: _geni_session=zzz; other=1")
        assertFalse(out, out.contains("zzz"))
        val auth = Redactor.redact("Authorization: Basic dXNlcjpwYXNz")
        assertFalse(auth, auth.contains("dXNlcjpwYXNz"))
    }

    @Test
    fun keepsIds() {
        val text = "profile-36431 union-10105 I12 tree 3 2026-12-10T12:03:04.123Z 409 encoded=1 barcode=2"
        assertEquals(text, Redactor.redact(text))
    }

    @Test
    fun redactsThrowableText() {
        val out = Redactor.redact(IOException("failed https://sandbox.geni.com/api/user?access_token=SECRET"))
        assertTrue(out, out.contains("IOException"))
        assertFalse(out, out.contains("SECRET"))
    }
}
