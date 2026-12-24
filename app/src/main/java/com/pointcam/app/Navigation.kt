package com.pointcam.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.pointcam.feature.camera.CameraScreen
import com.pointcam.feature.camera.CameraViewModel
import com.pointcam.feature.history.HistoryScreen
import com.pointcam.feature.history.PhotoDetailScreen
import com.pointcam.feature.notes.NotesScreen
import com.pointcam.feature.overlay.OverlayCustomizationScreen
import com.pointcam.feature.settings.SettingsScreen

object Routes {
    const val CAMERA = "camera"
    const val HISTORY = "history"
    const val PHOTO_DETAIL = "photo_detail/{photoId}"
    const val SETTINGS = "settings"
    const val NOTES = "notes"
    const val OVERLAY_CUSTOMIZATION = "overlay_customization"

    fun photoDetail(photoId: Long): String = "photo_detail/$photoId"
}

@Composable
fun PointCamNavHost(openUpdatesTrigger: Int = 0) {
    val navController = rememberNavController()

    LaunchedEffect(openUpdatesTrigger) {
        if (openUpdatesTrigger > 0) {
            navController.navigate(Routes.SETTINGS) {
                launchSingleTop = true
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = Routes.CAMERA
    ) {
        composable(Routes.CAMERA) {
            val cameraViewModel: CameraViewModel = viewModel()
            CameraScreen(
                viewModel = cameraViewModel,
                onOpenHistory = { navController.navigate(Routes.HISTORY) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenNotes = { navController.navigate(Routes.NOTES) },
                onOpenOverlayCustomization = { navController.navigate(Routes.OVERLAY_CUSTOMIZATION) }
            )
        }
        composable(Routes.HISTORY) {
            HistoryScreen(
                onBack = { navController.popBackStack() },
                onOpenPhoto = { photoId -> navController.navigate(Routes.photoDetail(photoId)) }
            )
        }
        composable(
            route = Routes.PHOTO_DETAIL,
            arguments = listOf(navArgument("photoId") { type = NavType.LongType })
        ) { backStackEntry ->
            val photoId = backStackEntry.arguments?.getLong("photoId") ?: return@composable
            PhotoDetailScreen(
                photoId = photoId,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                autoCheckUpdatesOnOpen = openUpdatesTrigger > 0,
                onBack = { navController.popBackStack() },
                onOpenOverlayCustomization = { navController.navigate(Routes.OVERLAY_CUSTOMIZATION) },
                onOpenNotes = { navController.navigate(Routes.NOTES) }
            )
        }
        composable(Routes.NOTES) {
            NotesScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.OVERLAY_CUSTOMIZATION) {
            OverlayCustomizationScreen(onBack = { navController.popBackStack() })
        }
    }
}
