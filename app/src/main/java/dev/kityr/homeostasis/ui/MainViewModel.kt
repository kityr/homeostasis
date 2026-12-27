package dev.kityr.homeostasis.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.kityr.homeostasis.data.store.Store
import dev.kityr.homeostasis.ui.state.MainState
import dev.kityr.homeostasis.ui.state.currentTimestamp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val store = Store.open(File(application.filesDir, "homeostasis.db").absolutePath)
    val mainState = MainState(store, { currentTimestamp() })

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
        store.close()
        super.onCleared()
    }
}
