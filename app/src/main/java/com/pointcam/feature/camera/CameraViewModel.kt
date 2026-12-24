package com.pointcam.feature.camera

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.camera.core.MeteringPointFactory
import androidx.camera.core.Preview
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.pointcam.app.PointCamApplication
import com.pointcam.core.database.OverlayConfig
import com.pointcam.core.database.OverlayField
import com.pointcam.core.database.OverlayTemplateEntity
import com.pointcam.core.database.PhotoEntity
import com.pointcam.core.datastore.CameraAspectRatio
import com.pointcam.core.datastore.FlashPreference
import com.pointcam.core.datastore.UserSettings
import com.pointcam.core.imageprocessing.OverlayMetadata
import com.pointcam.core.location.CompassSnapshot
import com.pointcam.core.location.LocationSnapshot
import com.pointcam.feature.weather.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

data class CameraUiState(
    val settings: UserSettings = UserSettings(),
    val activeTemplate: OverlayTemplateEntity? = null,
    val activeConfig: OverlayConfig = OverlayConfig(),
    val location: LocationSnapshot = LocationSnapshot(),
    val compass: CompassSnapshot = CompassSnapshot(),
    val weather: WeatherSnapshot = WeatherSnapshot(),
    val availableCameras: List<CameraDeviceInfo> = emptyList(),
    val activeCamera: CameraDeviceInfo? = null,
    val capabilities: CameraCapabilities = CameraCapabilities(),
    val latestPhoto: PhotoEntity? = null,
    val isCapturing: Boolean = false,
    val countdownSeconds: Int = 0,
    val isTorchOn: Boolean = false,
    val cameraError: String? = null,
    val captureMode: CaptureMode = CaptureMode.PHOTO,
    val isRecording: Boolean = false,
    val recordingSeconds: Long = 0L,
    val miniMapBitmap: Bitmap? = null
)

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as PointCamApplication).container
    private val settingsStore = container.settingsDataStore
    private val locationRepo = container.locationRepository
    private val compassMgr = container.compassManager
    private val weatherRepo = container.weatherRepository
    private val cameraRepo = container.cameraRepository
    private val miniMapRenderer = container.miniMapRenderer
    private val overlayRenderer = container.overlayRenderer
    private val photoStorage = container.photoStorageManager
    private val db = container.database

    private val _activeCamera = MutableStateFlow<CameraDeviceInfo?>(null)
    private val _isCapturing = MutableStateFlow(false)
    private val _countdownSeconds = MutableStateFlow(0)
    private val _isTorchOn = MutableStateFlow(false)
    private val _cameraError = MutableStateFlow<String?>(null)
    private val _captureMode = MutableStateFlow(CaptureMode.PHOTO)
    private val _isRecording = MutableStateFlow(false)
    private val _recordingSeconds = MutableStateFlow(0L)
    private val _miniMapBitmap = MutableStateFlow<Bitmap?>(null)

    @Volatile
    private var lastMiniMapLat: Double? = null
    @Volatile
    private var lastMiniMapLon: Double? = null
    @Volatile
    private var cachedVideoOverlayBitmap: Bitmap? = null
    @Volatile
    private var lastVideoOverlayKey: String = ""

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var timerJob: Job? = null

    val uiState: StateFlow<CameraUiState> = combine(
        settingsStore.settingsFlow,
        db.overlayTemplateDao().observeAll(),
        locationRepo.locationState,
        compassMgr.compassState,
        weatherRepo.weatherState,
        cameraRepo.availableCameras,
        cameraRepo.capabilities,
        db.photoDao().observeLatest(),
        _activeCamera,
        _isCapturing,
        _countdownSeconds,
        _isTorchOn,
        _cameraError,
        _captureMode,
        _isRecording,
        _recordingSeconds,
        _miniMapBitmap
    ) { values ->
        val settings = values[0] as UserSettings
        @Suppress("UNCHECKED_CAST")
        val templates = values[1] as List<OverlayTemplateEntity>
        val location = values[2] as LocationSnapshot
        val compass = values[3] as CompassSnapshot
        val weather = values[4] as WeatherSnapshot
        @Suppress("UNCHECKED_CAST")
        val cameras = values[5] as List<CameraDeviceInfo>
        val caps = values[6] as CameraCapabilities
        val latestPhoto = values[7] as PhotoEntity?
        val activeCam = values[8] as CameraDeviceInfo?
        val capturing = values[9] as Boolean
        val countdown = values[10] as Int
        val torch = values[11] as Boolean
        val camErr = values[12] as String?
        val capMode = values[13] as CaptureMode
        val recording = values[14] as Boolean
        val recSec = values[15] as Long
        val miniMap = values[16] as Bitmap?

        val activeTemplate = templates.firstOrNull { it.id == settings.activeTemplateId }
            ?: templates.firstOrNull()
        val activeConfig = activeTemplate?.toConfig() ?: OverlayConfig()

        CameraUiState(
            settings = settings,
            activeTemplate = activeTemplate,
            activeConfig = activeConfig,
            location = location,
            compass = compass,
            weather = weather,
            availableCameras = cameras,
            activeCamera = activeCam,
            capabilities = caps,
            latestPhoto = latestPhoto,
            isCapturing = capturing,
            countdownSeconds = countdown,
            isTorchOn = torch,
            cameraError = camErr,
            captureMode = capMode,
            isRecording = recording,
            recordingSeconds = recSec,
            miniMapBitmap = miniMap
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CameraUiState()
    )

    init {
        viewModelScope.launch {
            cameraRepo.enumerateCameras()
        }
        viewModelScope.launch {
            locationRepo.locationState.collect { loc ->
                val settings = uiState.value.settings
                if (loc.latitude != null && loc.longitude != null) {
                    if (settings.weatherEnabled) {
                        weatherRepo.refreshWeatherIfNeeded(
                            lat = loc.latitude,
                            lon = loc.longitude,
                            providerType = settings.weatherProvider,
                            customApiKey = settings.customWeatherApiKey
                        )
                    }
                    refreshMiniMapIfNeeded(loc)
                }
            }
        }
    }

    private suspend fun refreshMiniMapIfNeeded(loc: LocationSnapshot) {
        val lat = loc.latitude ?: return
        val lon = loc.longitude ?: return
        val prevLat = lastMiniMapLat
        val prevLon = lastMiniMapLon
        val movedEnough = prevLat == null || prevLon == null ||
            abs(lat - prevLat) > 0.0003 || abs(lon - prevLon) > 0.0003
        if (!movedEnough && _miniMapBitmap.value != null) return

        val bmp = miniMapRenderer.renderMiniMapBitmap(
            lat = lat,
            lon = lon,
            sizePx = 280,
            label = loc.address.locality ?: loc.address.city
        )
        if (bmp != null) {
            lastMiniMapLat = lat
            lastMiniMapLon = lon
            _miniMapBitmap.value = bmp
        }
    }

    fun onCameraScreenActive(intervalMs: Long) {
        locationRepo.startTracking(intervalMs)
        compassMgr.start()
    }

    fun onCameraScreenInactive() {
        locationRepo.stopTracking()
        compassMgr.stop()
        timerJob?.cancel()
        _countdownSeconds.value = 0
    }

    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        surfaceProvider: Preview.SurfaceProvider,
        cameraIdOverride: String? = null
    ) {
        viewModelScope.launch {
            val s = uiState.value.settings
            val targetId = cameraIdOverride ?: _activeCamera.value?.cameraId ?: s.defaultCameraId.ifBlank { null }
            val mode = _captureMode.value
            val result = cameraRepo.bindCamera(
                lifecycleOwner = lifecycleOwner,
                surfaceProvider = surfaceProvider,
                cameraId = targetId,
                aspectRatio = s.aspectRatio,
                flashPreference = s.flashPreference,
                resolutionPreference = s.resolutionPreference,
                initialZoom = s.defaultZoomRatio,
                captureMode = mode,
                videoOverlayDrawer = if (mode == CaptureMode.VIDEO) { canvas, w, h ->
                    drawLiveVideoOverlay(canvas, w, h)
                } else null
            )
            result.onSuccess { info ->
                _activeCamera.value = info
                _cameraError.value = null
            }.onFailure { err ->
                _cameraError.value = err.message ?: "Unable to start camera"
            }
        }
    }

    private fun drawLiveVideoOverlay(canvas: Canvas, w: Int, h: Int) {
        val state = uiState.value
        if (!state.settings.showLiveOverlayPreview) return
        val secBucket = System.currentTimeMillis() / 1000L
        val key = "$w:$h:$secBucket:${state.location.latitude}:${state.location.longitude}:${state.weather.temperatureCelsius}:${state.settings.activeNote}:${state.settings.showCreditFooter}:${state.activeConfig.hashCode()}:${state.miniMapBitmap != null}"
        var bmp = cachedVideoOverlayBitmap
        if (bmp == null || key != lastVideoOverlayKey || bmp.width != w || bmp.height != h) {
            val activeNote = state.settings.activeNote.ifBlank { state.settings.defaultNote }.ifBlank { null }
            val meta = OverlayMetadata(
                captureTimestampMillis = System.currentTimeMillis(),
                location = state.location,
                compass = state.compass,
                weather = if (state.settings.weatherEnabled) state.weather else WeatherSnapshot(isAvailable = false),
                note = activeNote,
                coordinateFormat = state.settings.coordinateFormat,
                temperatureUnit = state.settings.temperatureUnit,
                use24HourTime = state.settings.use24HourTime,
                showCreditFooter = state.settings.showCreditFooter
            )
            bmp = overlayRenderer.renderOverlayCardBitmap(w, h, state.activeConfig, meta, state.miniMapBitmap)
            cachedVideoOverlayBitmap = bmp
            lastVideoOverlayKey = key
        }
        canvas.drawBitmap(bmp, 0f, 0f, null)
    }

    fun setCaptureMode(
        mode: CaptureMode,
        lifecycleOwner: LifecycleOwner,
        surfaceProvider: Preview.SurfaceProvider
    ) {
        if (_isRecording.value || _captureMode.value == mode) return
        _captureMode.value = mode
        bindCamera(lifecycleOwner, surfaceProvider)
    }

    fun toggleAudioRecording() {
        viewModelScope.launch {
            settingsStore.updateRecordAudio(!uiState.value.settings.recordAudio)
        }
    }

    fun switchFrontRear(lifecycleOwner: LifecycleOwner, surfaceProvider: Preview.SurfaceProvider) {
        val cameras = uiState.value.availableCameras
        if (cameras.isEmpty()) return
        val current = _activeCamera.value
        val next = if (current?.category == LensCategory.FRONT) {
            cameras.firstOrNull { it.category == LensCategory.REAR_MAIN } ?: cameras.first()
        } else {
            cameras.firstOrNull { it.category == LensCategory.FRONT }
                ?: cameras.firstOrNull { it.cameraId != current?.cameraId }
                ?: current
        }
        if (next != null && next.cameraId != current?.cameraId) {
            bindCamera(lifecycleOwner, surfaceProvider, next.cameraId)
        }
    }

    fun selectCamera(
        cameraInfo: CameraDeviceInfo,
        lifecycleOwner: LifecycleOwner,
        surfaceProvider: Preview.SurfaceProvider
    ) {
        bindCamera(lifecycleOwner, surfaceProvider, cameraInfo.cameraId)
    }

    fun cycleFlash() {
        viewModelScope.launch {
            val current = uiState.value.settings.flashPreference
            val next = when (current) {
                FlashPreference.AUTO -> FlashPreference.ON
                FlashPreference.ON -> FlashPreference.OFF
                FlashPreference.OFF -> FlashPreference.AUTO
            }
            settingsStore.updateFlashPreference(next)
            cameraRepo.updateFlashMode(next)
        }
    }

    fun toggleTorch() {
        val next = !_isTorchOn.value
        _isTorchOn.value = next
        cameraRepo.setTorch(next)
    }

    fun setZoom(ratio: Float) {
        cameraRepo.setZoomRatio(ratio)
    }

    fun setExposure(index: Int) {
        cameraRepo.setExposureCompensation(index)
    }

    fun toggleExposureLock() {
        val next = !uiState.value.capabilities.isExposureLocked
        cameraRepo.setExposureLock(next)
    }

    fun toggleFocusLock() {
        val next = !uiState.value.capabilities.isFocusLocked
        cameraRepo.setFocusLock(next)
    }

    fun tapToFocus(factory: MeteringPointFactory, x: Float, y: Float) {
        cameraRepo.tapToFocus(factory, x, y, uiState.value.capabilities.isFocusLocked)
    }

    fun toggleGridLines() {
        viewModelScope.launch {
            settingsStore.updateGridLines(!uiState.value.settings.gridLinesEnabled)
        }
    }

    fun cycleTimer() {
        viewModelScope.launch {
            val next = when (uiState.value.settings.timerSeconds) {
                0 -> 3
                3 -> 5
                5 -> 10
                else -> 0
            }
            settingsStore.updateTimerSeconds(next)
        }
    }

    fun cycleAspectRatio(lifecycleOwner: LifecycleOwner, surfaceProvider: Preview.SurfaceProvider) {
        viewModelScope.launch {
            val next = if (uiState.value.settings.aspectRatio == CameraAspectRatio.RATIO_4_3) {
                CameraAspectRatio.RATIO_16_9
            } else {
                CameraAspectRatio.RATIO_4_3
            }
            settingsStore.updateAspectRatio(next)
            bindCamera(lifecycleOwner, surfaceProvider)
        }
    }

    fun onShutterPressed(hasAudioPermission: Boolean = false) {
        if (_captureMode.value == CaptureMode.VIDEO) {
            if (_isRecording.value) {
                cameraRepo.stopRecording()
                _isRecording.value = false
                _recordingSeconds.value = 0L
            } else {
                startVideoRecording(hasAudioPermission)
            }
            return
        }
        if (_isCapturing.value || _countdownSeconds.value > 0) return
        val timerSec = uiState.value.settings.timerSeconds
        if (timerSec > 0) {
            timerJob?.cancel()
            timerJob = viewModelScope.launch {
                for (s in timerSec downTo 1) {
                    _countdownSeconds.value = s
                    delay(1000L)
                }
                _countdownSeconds.value = 0
                executeCapture()
            }
        } else {
            viewModelScope.launch {
                executeCapture()
            }
        }
    }

    private fun startVideoRecording(hasAudioPermission: Boolean) {
        val snapshotState = uiState.value
        val settings = snapshotState.settings
        val config = snapshotState.activeConfig
        val template = snapshotState.activeTemplate
        val captureTimestamp = System.currentTimeMillis()
        val withAudio = settings.recordAudio && hasAudioPermission

        _recordingSeconds.value = 0L
        cameraRepo.startRecording(
            storageSubfolder = settings.storageSubfolder,
            withAudio = withAudio,
            onStarted = {
                _isRecording.value = true
            },
            onDurationUpdate = { secs ->
                _recordingSeconds.value = secs
            },
            onFinalized = { result ->
                _isRecording.value = false
                _recordingSeconds.value = 0L
                result.onSuccess { uri ->
                    viewModelScope.launch(Dispatchers.IO) {
                        val loc = locationRepo.locationState.value
                        val compass = compassMgr.compassState.value
                        val weather = if (settings.weatherEnabled) {
                            weatherRepo.weatherState.value
                        } else {
                            WeatherSnapshot(isAvailable = false)
                        }
                        val activeNote = settings.activeNote.ifBlank { settings.defaultNote }.ifBlank { null }
                        db.photoDao().insert(
                            PhotoEntity(
                                imageUri = uri.toString(),
                                captureTimestamp = captureTimestamp,
                                latitude = loc.latitude,
                                longitude = loc.longitude,
                                accuracy = loc.accuracyMeters,
                                altitude = loc.altitudeMeters,
                                speed = loc.speedMs,
                                bearing = loc.bearingDeg,
                                compassBearing = if (compass.isAvailable) compass.bearingDegrees else null,
                                locationProvider = loc.provider,
                                locationTimestamp = loc.timestampMillis,
                                area = loc.address.area,
                                locality = loc.address.locality,
                                city = loc.address.city,
                                district = loc.address.district,
                                province = loc.address.province,
                                country = loc.address.country,
                                fullAddress = loc.address.fullAddress,
                                weatherCondition = weather.condition,
                                temperatureCelsius = weather.temperatureCelsius,
                                feelsLikeCelsius = weather.feelsLikeCelsius,
                                humidity = weather.humidityPercent,
                                windSpeedMs = weather.windSpeedMs,
                                weatherObservationTime = weather.observationTimeMillis,
                                weatherIsCached = weather.isCached,
                                note = activeNote,
                                overlayTemplateId = template?.id,
                                overlayTemplateName = template?.name,
                                overlayConfigJson = config.toJson(),
                                mediaType = "VIDEO"
                            )
                        )
                    }
                    _events.tryEmit("Video saved")
                }.onFailure { err ->
                    _events.tryEmit("Video failed: ${err.message ?: "Recording error"}")
                }
            }
        )
    }

    private suspend fun executeCapture() {
        if (_isCapturing.value) return
        _isCapturing.value = true
        try {
            val captureTimestamp = System.currentTimeMillis()
            val tempFile = File(getApplication<Application>().cacheDir, "raw_${captureTimestamp}.jpg")
            val captureResult = cameraRepo.captureToTempFile(tempFile)
            if (captureResult.isFailure) {
                _events.tryEmit("Capture failed: ${captureResult.exceptionOrNull()?.message ?: "Unknown error"}")
                return
            }

            val snapshotState = uiState.value
            val settings = snapshotState.settings
            val config = snapshotState.activeConfig
            val template = snapshotState.activeTemplate

            val saveResult = withContext(Dispatchers.IO) {
                val bestLocation = locationRepo.getBestLocationForCapture(timeoutMs = 1500L)
                val compass = compassMgr.compassState.value
                val weather = if (settings.weatherEnabled) {
                    weatherRepo.weatherState.value
                } else {
                    WeatherSnapshot(isAvailable = false)
                }

                val activeNote = settings.activeNote.ifBlank { settings.defaultNote }.ifBlank { null }

                val miniMapBitmap = if (
                    config.selectedFields.contains(OverlayField.MINI_MAP) &&
                    bestLocation.latitude != null &&
                    bestLocation.longitude != null
                ) {
                    miniMapRenderer.renderMiniMapBitmap(
                        lat = bestLocation.latitude,
                        lon = bestLocation.longitude,
                        label = bestLocation.address.locality ?: bestLocation.address.city
                    )
                } else null

                val meta = OverlayMetadata(
                    captureTimestampMillis = captureTimestamp,
                    location = bestLocation,
                    compass = compass,
                    weather = weather,
                    note = activeNote,
                    coordinateFormat = settings.coordinateFormat,
                    temperatureUnit = settings.temperatureUnit,
                    use24HourTime = settings.use24HourTime,
                    showCreditFooter = settings.showCreditFooter
                )

                val saved = photoStorage.processAndSavePhoto(
                    tempCaptureFile = tempFile,
                    config = config,
                    meta = meta,
                    miniMapBitmap = miniMapBitmap,
                    outputMode = settings.outputMode,
                    jpegQuality = settings.jpegQuality,
                    preferHeic = settings.preferHeic,
                    storageSubfolder = settings.storageSubfolder
                )
                miniMapBitmap?.recycle()

                saved.onSuccess { res ->
                    db.photoDao().insert(
                        PhotoEntity(
                            imageUri = res.stampedUri.toString(),
                            originalImageUri = res.originalUri?.toString(),
                            captureTimestamp = captureTimestamp,
                            latitude = bestLocation.latitude,
                            longitude = bestLocation.longitude,
                            accuracy = bestLocation.accuracyMeters,
                            altitude = bestLocation.altitudeMeters,
                            speed = bestLocation.speedMs,
                            bearing = bestLocation.bearingDeg,
                            compassBearing = if (compass.isAvailable) compass.bearingDegrees else null,
                            locationProvider = bestLocation.provider,
                            locationTimestamp = bestLocation.timestampMillis,
                            area = bestLocation.address.area,
                            locality = bestLocation.address.locality,
                            city = bestLocation.address.city,
                            district = bestLocation.address.district,
                            province = bestLocation.address.province,
                            country = bestLocation.address.country,
                            fullAddress = bestLocation.address.fullAddress,
                            weatherCondition = weather.condition,
                            temperatureCelsius = weather.temperatureCelsius,
                            feelsLikeCelsius = weather.feelsLikeCelsius,
                            humidity = weather.humidityPercent,
                            windSpeedMs = weather.windSpeedMs,
                            weatherObservationTime = weather.observationTimeMillis,
                            weatherIsCached = weather.isCached,
                            note = activeNote,
                            overlayTemplateId = template?.id,
                            overlayTemplateName = template?.name,
                            overlayConfigJson = config.toJson(),
                            mediaType = "PHOTO"
                        )
                    )
                }
                saved
            }

            saveResult.onSuccess {
                _events.tryEmit("Photo saved")
            }.onFailure { err ->
                _events.tryEmit("Save failed: ${err.message ?: "Storage error"}")
            }
        } finally {
            _isCapturing.value = false
        }
    }

    override fun onCleared() {
        super.onCleared()
        locationRepo.stopTracking()
        compassMgr.stop()
        cameraRepo.release()
    }
}
