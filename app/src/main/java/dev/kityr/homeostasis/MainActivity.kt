package dev.kityr.homeostasis

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.kityr.homeostasis.ui.HomeostasisApp
import dev.kityr.homeostasis.ui.MainViewModel
import dev.kityr.homeostasis.ui.theme.HomeostasisTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            val vm: MainViewModel = viewModel()
            HomeostasisTheme {
                HomeostasisApp(vm.mainState)
            }
        }
    }
}
