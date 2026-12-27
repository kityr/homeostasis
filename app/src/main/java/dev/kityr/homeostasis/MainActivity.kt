package dev.kityr.homeostasis

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import dev.kityr.homeostasis.platform.AndroidPlatformUi
import dev.kityr.homeostasis.ui.HomeostasisApp
import dev.kityr.homeostasis.ui.MainViewModel
import dev.kityr.homeostasis.ui.theme.HomeostasisTheme

class MainActivity : ComponentActivity() {
    private lateinit var viewModel: MainViewModel
    private var platformUi: AndroidPlatformUi? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(R.color.background)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val ui = AndroidPlatformUi(this)
        platformUi = ui
        viewModel = ViewModelProvider(
            this,
            MainViewModel.factory(application),
        )[MainViewModel::class.java]
        viewModel.runtime.attach(ui)
        setContent {
            HomeostasisTheme {
                HomeostasisApp(viewModel.mainState)
            }
        }
    }

    override fun onDestroy() {
        platformUi?.let { viewModel.runtime.detach(it) }
        platformUi = null
        super.onDestroy()
    }
}
