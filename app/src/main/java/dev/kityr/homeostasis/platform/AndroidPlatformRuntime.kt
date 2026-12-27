package dev.kityr.homeostasis.platform

import android.content.Context
import dev.kityr.homeostasis.platform.ai.AiHttpClient
import dev.kityr.homeostasis.platform.ai.OkHttpAiEstimateService
import dev.kityr.homeostasis.platform.ai.OkHttpAiTestService
import dev.kityr.homeostasis.platform.files.AndroidDataFileGateway
import dev.kityr.homeostasis.platform.files.AndroidImagePickerGateway
import dev.kityr.homeostasis.platform.health.AndroidHealthService
import dev.kityr.homeostasis.ui.state.AiEstimateService
import dev.kityr.homeostasis.ui.state.AiTestService
import dev.kityr.homeostasis.ui.state.DataFileGateway
import dev.kityr.homeostasis.ui.state.HealthPlatformService
import dev.kityr.homeostasis.ui.state.ImagePickerGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

class AndroidPlatformRuntime(context: Context) : AutoCloseable {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val okHttpClient = AiHttpClient.defaultClient()
    private val aiHttp = AiHttpClient(okHttpClient)
    private var ui: PlatformUi? = null

    val healthService: HealthPlatformService = AndroidHealthService(
        appContext,
        scope,
    ) { ui }

    val aiTestService: AiTestService = OkHttpAiTestService(aiHttp, scope)

    val aiEstimateService: AiEstimateService = OkHttpAiEstimateService(
        appContext,
        aiHttp,
        scope,
    )

    val dataGateway: DataFileGateway = AndroidDataFileGateway(
        appContext,
        scope,
    ) { ui }

    val imagePicker: ImagePickerGateway = AndroidImagePickerGateway(
        appContext,
        scope,
    ) { ui }

    fun attach(ui: PlatformUi) {
        this.ui = ui
    }

    fun detach(ui: PlatformUi) {
        if (this.ui === ui) this.ui = null
    }

    override fun close() {
        scope.cancel()
        okHttpClient.dispatcher.executorService.shutdown()
        okHttpClient.connectionPool.evictAll()
    }
}
