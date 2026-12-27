package dev.kityr.homeostasis.platform.ai

import dev.kityr.homeostasis.domain.ai.aiBuildTestRequest
import dev.kityr.homeostasis.domain.model.AiSettings
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

enum class AiHttpStatus { OK, ERR_CONFIG, ERR_OFFLINE, ERR_HTTP, ERR_RESPONSE }

data class AiHttpInfo(
    val statusCode: Int = 0,
    val error: String = "",
)

data class AiHttpResponse(
    val status: AiHttpStatus,
    val body: String? = null,
    val info: AiHttpInfo = AiHttpInfo(),
)

class AiHttpClient(
    private val client: OkHttpClient = defaultClient(),
) {
    fun chatCompletion(settings: AiSettings, requestJson: String): AiHttpResponse {
        if (settings.baseUrl.isEmpty() || settings.model.isEmpty()) {
            return configError("base URL and model are required")
        }
        val base = settings.baseUrl.trimEnd('/')
        val url = "$base/chat/completions"
        val request = try {
            Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .apply {
                    if (settings.apiKey.isNotEmpty()) {
                        header("Authorization", "Bearer ${settings.apiKey}")
                    }
                }
                .post(requestJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()
        } catch (_: IllegalArgumentException) {
            return configError("invalid base URL")
        }

        val response = try {
            client.newCall(request).execute()
        } catch (e: IOException) {
            val message = e.message?.takeIf { it.isNotBlank() } ?: "network error"
            return AiHttpResponse(
                status = AiHttpStatus.ERR_OFFLINE,
                info = AiHttpInfo(error = message),
            )
        }

        response.use { result ->
            val body = result.body?.string().orEmpty()
            val code = result.code
            if (!result.isSuccessful) {
                val snippet = body.take(180)
                return AiHttpResponse(
                    status = AiHttpStatus.ERR_HTTP,
                    info = AiHttpInfo(statusCode = code, error = "HTTP $code: $snippet"),
                )
            }
            return AiHttpResponse(
                status = AiHttpStatus.OK,
                body = body,
                info = AiHttpInfo(statusCode = code),
            )
        }
    }

    fun testConnection(settings: AiSettings): String {
        val request = aiBuildTestRequest(settings)
        val response = chatCompletion(settings, request)
        return when (response.status) {
            AiHttpStatus.OK -> "connection ok"
            AiHttpStatus.ERR_CONFIG -> "config: ${response.info.error}"
            AiHttpStatus.ERR_OFFLINE -> "offline: ${response.info.error}"
            AiHttpStatus.ERR_HTTP -> response.info.error
            AiHttpStatus.ERR_RESPONSE -> "unexpected response"
        }
    }

    private fun configError(message: String): AiHttpResponse = AiHttpResponse(
        status = AiHttpStatus.ERR_CONFIG,
        info = AiHttpInfo(error = message),
    )

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
