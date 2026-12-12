package com.example

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.CameraScreen
import com.example.ui.screens.EnhanceFilterScreen
import com.example.ui.screens.ProFeaturesHubScreen
import com.example.ui.screens.StudioGalleryScreen
import com.example.ui.theme.LuminaProTheme
import com.example.viewmodel.CameraViewModel

const val ROUTE_CAMERA = "camera"
const val ROUTE_STUDIO = "studio"
const val ROUTE_FEATURES = "features"
const val ROUTE_ENHANCE = "enhance"

class MainActivity : ComponentActivity() {

    private val cameraViewModel: CameraViewModel by viewModels()
    private var currentRoute: String = ROUTE_CAMERA

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LuminaProTheme {
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                currentRoute = backStackEntry?.destination?.route ?: ROUTE_CAMERA

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_CAMERA
                ) {
                    composable(ROUTE_CAMERA) {
                        CameraScreen(
                            viewModel = cameraViewModel,
                            onOpenStudio = { navController.navigate(ROUTE_STUDIO) },
                            onOpenFeaturesHub = { navController.navigate(ROUTE_FEATURES) },
                            onOpenEnhance = { navController.navigate(ROUTE_ENHANCE) }
                        )
                    }
                    composable(ROUTE_ENHANCE) {
                        EnhanceFilterScreen(
                            viewModel = cameraViewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(ROUTE_STUDIO) {
                        StudioGalleryScreen(
                            viewModel = cameraViewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(ROUTE_FEATURES) {
                        ProFeaturesHubScreen(
                            viewModel = cameraViewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (currentRoute == ROUTE_CAMERA &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            if (event?.repeatCount == 0) {
                cameraViewModel.onVolumeShutterPressed()
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
