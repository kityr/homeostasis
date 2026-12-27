package dev.kityr.homeostasis.platform.ai

import dev.kityr.homeostasis.domain.model.AiSettings
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType

class AiHttpTest {
    private fun client(handler: (Request) -> Response): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                handler(request).newBuilder().request(request).build()
            }
            .build()

    private fun jsonResponse(request: Request, code: Int, body: String): Response =
        Response.Builder()
            .request(request)
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()

    @Test
    fun configErrorsWhenBaseUrlOrModelMissing() {
        val http = AiHttpClient(client { error("network should not be called") })
        val missingUrl = AiSettings(baseUrl = "", apiKey = "", model = "model")
        val r1 = http.chatCompletion(missingUrl, "{}")
        assertEquals(AiHttpStatus.ERR_CONFIG, r1.status)
        assertEquals("base URL and model are required", r1.info.error)
        assertEquals("config: base URL and model are required", http.testConnection(missingUrl))

        val missingModel = AiSettings(baseUrl = "https://example.test/v1", apiKey = "", model = "")
        val r2 = http.chatCompletion(missingModel, "{}")
        assertEquals(AiHttpStatus.ERR_CONFIG, r2.status)
    }

    @Test
    fun postsToChatCompletionsWithAuthHeader() {
        var capturedUrl = ""
        var capturedAuth: String? = null
        var capturedBody = ""
        val http = AiHttpClient(client { request ->
            capturedUrl = request.url.toString()
            capturedAuth = request.header("Authorization")
            capturedBody = request.body?.let { okio.Buffer().also { b -> it.writeTo(b) }.readUtf8() } ?: ""
            jsonResponse(request, 200, "{\"ok\":true}")
        })
        val settings = AiSettings(
            baseUrl = "https://example.test/v1///",
            apiKey = "secret",
            model = "gpt-test",
        )
        val response = http.chatCompletion(settings, "{\"hello\":1}")
        assertEquals(AiHttpStatus.OK, response.status)
        assertEquals("{\"ok\":true}", response.body)
        assertEquals("https://example.test/v1/chat/completions", capturedUrl)
        assertEquals("Bearer secret", capturedAuth)
        assertEquals("{\"hello\":1}", capturedBody)
        assertEquals("connection ok", http.testConnection(settings))
    }

    @Test
    fun omitsAuthHeaderWhenApiKeyEmpty() {
        var authPresent = true
        val http = AiHttpClient(client { request ->
            authPresent = request.header("Authorization") != null
            jsonResponse(request, 200, "{}")
        })
        val settings = AiSettings("https://example.test/v1", "", "gpt-test")
        assertEquals(AiHttpStatus.OK, http.chatCompletion(settings, "{}").status)
        assertEquals(false, authPresent)
    }

    @Test
    fun reportsHttpErrorsWithBodySnippet() {
        val http = AiHttpClient(client { request ->
            jsonResponse(request, 500, "nope")
        })
        val settings = AiSettings("https://example.test/v1", "", "gpt-test")
        val response = http.chatCompletion(settings, "{}")
        assertEquals(AiHttpStatus.ERR_HTTP, response.status)
        assertEquals(500, response.info.statusCode)
        assertEquals("HTTP 500: nope", response.info.error)
        assertEquals("HTTP 500: nope", http.testConnection(settings))
    }

    @Test
    fun reportsOfflineOnNetworkFailure() {
        val http = AiHttpClient(client { throw IOException("boom") })
        val settings = AiSettings("https://example.test/v1", "", "gpt-test")
        val response = http.chatCompletion(settings, "{}")
        assertEquals(AiHttpStatus.ERR_OFFLINE, response.status)
        assertEquals("boom", response.info.error)
        assertEquals("offline: boom", http.testConnection(settings))
    }

    @Test
    fun reportsConfigForMalformedUrl() {
        val http = AiHttpClient(client { error("network should not be called") })
        val settings = AiSettings("not a url", "", "gpt-test")
        val response = http.chatCompletion(settings, "{}")
        assertEquals(AiHttpStatus.ERR_CONFIG, response.status)
        assertNotNull(response.info.error)
        assertEquals("config: invalid base URL", http.testConnection(settings))
        assertNull(response.body)
    }
}
