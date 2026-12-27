package dev.kityr.homeostasis.platform.ai

import android.content.Context
import dev.kityr.homeostasis.domain.ai.aiBuildChatRequest
import dev.kityr.homeostasis.domain.ai.aiParseEstimate
import dev.kityr.homeostasis.domain.model.AiSettings
import dev.kityr.homeostasis.ui.state.AiEstimateOutcome
import dev.kityr.homeostasis.ui.state.AiEstimateService
import dev.kityr.homeostasis.ui.state.AiTestService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun httpFailureMessage(response: AiHttpResponse): String = when (response.status) {
    AiHttpStatus.ERR_CONFIG -> "config: ${response.info.error}"
    AiHttpStatus.ERR_OFFLINE -> "offline: ${response.info.error}"
    AiHttpStatus.ERR_HTTP -> response.info.error
    AiHttpStatus.ERR_RESPONSE -> "unexpected response"
    AiHttpStatus.OK -> ""
}

class OkHttpAiTestService(
    private val http: AiHttpClient,
    private val scope: CoroutineScope,
) : AiTestService {
    override fun test(settings: AiSettings): String = http.testConnection(settings)

    override fun testAsync(settings: AiSettings, onResult: (String) -> Unit) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                http.testConnection(settings)
            }
            onResult(result)
        }
    }
}

class OkHttpAiEstimateService(
    private val context: Context,
    private val http: AiHttpClient,
    private val scope: CoroutineScope,
) : AiEstimateService {
    override fun estimate(
        settings: AiSettings,
        description: String,
        imagePath: String,
    ): AiEstimateOutcome = estimateBlocking(settings, description, imagePath)

    override fun estimateAsync(
        settings: AiSettings,
        description: String,
        imagePath: String,
        onResult: (AiEstimateOutcome) -> Unit,
    ) {
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                estimateBlocking(settings, description, imagePath)
            }
            onResult(outcome)
        }
    }

    private fun estimateBlocking(
        settings: AiSettings,
        description: String,
        imagePath: String,
    ): AiEstimateOutcome {
        val imageDataUrl = if (imagePath.isNotEmpty()) {
            AiImage.inputToDataUrl(context, imagePath)
                ?: return AiEstimateOutcome.Failure("could not read image")
        } else {
            null
        }
        val request = aiBuildChatRequest(
            settings,
            description.ifEmpty { null },
            imageDataUrl,
        )
        val response = http.chatCompletion(settings, request)
        if (response.status != AiHttpStatus.OK) {
            return AiEstimateOutcome.Failure(httpFailureMessage(response))
        }
        val estimate = aiParseEstimate(response.body)
            ?: return AiEstimateOutcome.Failure("VLM returned invalid estimate")
        return AiEstimateOutcome.Success(estimate)
    }
}
