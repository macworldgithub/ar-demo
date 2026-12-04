package com.arfood.demo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.arfood.demo.model.DishConfig
import com.arfood.demo.model.DishRepository
import com.arfood.demo.ui.ARPermissionAndInstallGate
import com.arfood.demo.ui.AccentOrange
import com.arfood.demo.ui.Fallback3DScreen
import com.arfood.demo.ui.MenuScreen
import com.arfood.demo.ui.SurfaceDark

private sealed interface AppScreen {
    data object Menu : AppScreen
    data class ARView(val dish: DishConfig) : AppScreen
    data class Fallback3D(val dish: DishConfig, val reason: String?) : AppScreen
}

/**
 * Entry point hosting the restaurant digital menu, AR table-placement viewer,
 * and non-AR 3D fallback viewer.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashReporter.install(applicationContext)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = AccentOrange,
                    surface = Color(0xFF14171F),
                    background = SurfaceDark
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ARFoodApp()
                }
            }
        }
    }
}

@Composable
private fun ARFoodApp() {
    val context = LocalContext.current
    val dishes = remember(context) { DishRepository.loadDishes(context) }
    var lastCrashReport by remember(context) { mutableStateOf(CrashReporter.readLastCrash(context)) }
    var currentScreen by remember { mutableStateOf<AppScreen>(AppScreen.Menu) }

    BackHandler(enabled = currentScreen !is AppScreen.Menu) {
        currentScreen = AppScreen.Menu
    }

    when (val screen = currentScreen) {
        AppScreen.Menu -> {
            MenuScreen(
                dishes = dishes,
                lastCrashReport = lastCrashReport,
                onDismissCrashReport = {
                    CrashReporter.clearLastCrash(context)
                    lastCrashReport = null
                },
                onViewInAR = { dish -> currentScreen = AppScreen.ARView(dish) },
                onViewIn3D = { dish -> currentScreen = AppScreen.Fallback3D(dish, reason = null) }
            )
        }
        is AppScreen.ARView -> {
            ARPermissionAndInstallGate(
                dish = screen.dish,
                onBack = { currentScreen = AppScreen.Menu },
                onFallbackTo3D = { reason ->
                    currentScreen = AppScreen.Fallback3D(screen.dish, reason = reason)
                }
            )
        }
        is AppScreen.Fallback3D -> {
            Fallback3DScreen(
                dish = screen.dish,
                fallbackBanner = screen.reason,
                onBack = { currentScreen = AppScreen.Menu }
            )
        }
    }
}
