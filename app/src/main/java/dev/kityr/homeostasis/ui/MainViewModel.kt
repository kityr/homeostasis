package dev.kityr.homeostasis.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.kityr.homeostasis.data.store.Store
import dev.kityr.homeostasis.platform.AndroidPlatformRuntime
import dev.kityr.homeostasis.ui.state.MainState
import dev.kityr.homeostasis.ui.state.currentTimestamp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

class MainViewModel(
    application: Application,
    val runtime: AndroidPlatformRuntime,
) : AndroidViewModel(application) {
    private val store = Store.open(File(application.filesDir, "homeostasis.db").absolutePath)
    val mainState = MainState(
        store = store,
        nowProvider = { currentTimestamp() },
        aiService = runtime.aiEstimateService,
        aiTestService = runtime.aiTestService,
        healthService = runtime.healthService,
        dataGateway = runtime.dataGateway,
        imagePicker = runtime.imagePicker,
    )

    init {
        mainState.load()
        viewModelScope.launch {
            while (isActive) {
                delay(1000)
                mainState.tick()
            }
        }
    }

    fun onResume() {
        mainState.tick()
    }

    override fun onCleared() {
        runtime.healthService.setOnChanged(null)
        runtime.close()
        store.close()
        super.onCleared()
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MainViewModel(application, AndroidPlatformRuntime(application)) as T
                }
            }
    }
}
