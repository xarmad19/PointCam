package com.pointcam.app

import android.app.Application
import com.pointcam.core.database.PointCamDatabase
import com.pointcam.core.datastore.SettingsDataStore
import com.pointcam.core.imageprocessing.OverlayRenderer
import com.pointcam.core.imageprocessing.PhotoStorageManager
import com.pointcam.core.location.CompassManager
import com.pointcam.core.location.LocationRepository
import com.pointcam.core.update.AppUpdater
import com.pointcam.core.update.UpdateCheckWorker
import com.pointcam.feature.camera.CameraRepository
import com.pointcam.feature.minimap.MiniMapRenderer
import com.pointcam.feature.weather.WeatherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    val database: PointCamDatabase by lazy { PointCamDatabase.getInstance(application) }
    val settingsDataStore: SettingsDataStore by lazy { SettingsDataStore(application) }
    val locationRepository: LocationRepository by lazy { LocationRepository(application) }
    val compassManager: CompassManager by lazy { CompassManager(application) }
    val weatherRepository: WeatherRepository by lazy { WeatherRepository(application) }
    val miniMapRenderer: MiniMapRenderer by lazy { MiniMapRenderer(application) }
    val overlayRenderer: OverlayRenderer by lazy { OverlayRenderer(application) }
    val photoStorageManager: PhotoStorageManager by lazy {
        PhotoStorageManager(application, overlayRenderer)
    }
    val cameraRepository: CameraRepository by lazy { CameraRepository(application) }
    val appUpdater: AppUpdater by lazy { AppUpdater(application, settingsDataStore) }
}

class PointCamApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        UpdateCheckWorker.schedulePeriodic(this)
        appScope.launch {
            PointCamDatabase.ensureSeeded(container.database)
            val settings = container.settingsDataStore.settingsFlow.first()
            val sixHoursMs = 6 * 60 * 60 * 1000L
            if (settings.autoCheckUpdates &&
                System.currentTimeMillis() - settings.lastUpdateCheckMillis > sixHoursMs
            ) {
                val release = container.appUpdater.checkForUpdates().getOrNull()
                if (release != null) {
                    UpdateCheckWorker.showUpdateNotification(this@PointCamApplication, release)
                }
            }
        }
    }
}
