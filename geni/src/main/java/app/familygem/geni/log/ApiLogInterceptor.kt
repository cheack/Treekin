package app.familygem.geni.log

import android.util.Log
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import okhttp3.Interceptor
import okhttp3.Response
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Logs each Geni call: method, path without its query, status, time and the rate limit left, plus Geni's error on a failure.
 * Request and response bodies are never logged: they hold names, dates and places of people.
 * `GET profile-36431/immediate-family 200 340 ms rate 38/40`
 */
class ApiLogInterceptor(
    private val sink: (priority: Int, line: String) -> Unit = { priority, line -> Timber.tag("GeniApi").log(priority, line) },
    private val clock: () -> Long = System::nanoTime
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val call = "${request.method} ${request.url.encodedPath.removePrefix("/").removePrefix("api/")}"
        val start = clock()
        val response = try {
            chain.proceed(request)
        } catch (e: IOException) {
            sink(Log.WARN, "$call failed: ${e.javaClass.simpleName}")
            throw e
        }
        val ms = TimeUnit.NANOSECONDS.toMillis(clock() - start)
        val remaining = response.header("X-API-Rate-Remaining")
        val limit = response.header("X-API-Rate-Limit")
        val rate = if (remaining != null && limit != null) " rate $remaining/$limit" else ""
        if (response.isSuccessful || response.isRedirect) sink(Log.INFO, "$call ${response.code} $ms ms$rate")
        else sink(Log.WARN, "$call ${response.code} $ms ms$rate${errorOf(response)}")
        return response
    }

    /** ` error <type>: <message>` from Geni's error object, or from an OAuth error; empty when the body has none. */
    private fun errorOf(response: Response): String = try {
        val body = JsonParser.parseString(response.peekBody(4096).string()).asJsonObject
        val error = body.get("error")
        val (type, message) = when {
            error == null || error.isJsonNull -> null to null
            error.isJsonObject -> error.asJsonObject.let { text(it.get("type")) to text(it.get("message")) }
            else -> text(error) to text(body.get("error_description")) // OAuth: {"error":"invalid_grant","error_description":"..."}
        }
        if (type == null && message == null) "" else Redactor.redact(" error ${type.orEmpty()}: ${message.orEmpty()}")
    } catch (_: Exception) {
        "" // Not JSON, or another shape
    }

    private fun text(element: JsonElement?): String? = element?.takeIf { it.isJsonPrimitive }?.asString
}
