package com.pointcam.feature.camera

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Range
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraEffect
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.MeteringPointFactory
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.effects.OverlayEffect
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.pointcam.core.datastore.CameraAspectRatio
import com.pointcam.core.datastore.FlashPreference
import com.pointcam.core.datastore.ResolutionPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class CaptureMode(val label: String) {
    PHOTO("Photo"),
    VIDEO("Video")
}

enum class LensCategory(val label: String) {
    REAR_MAIN("Main"),
    ULTRA_WIDE("Ultra-Wide"),
    TELEPHOTO("Telephoto"),
    MACRO("Macro"),
    FRONT("Front"),
    EXTERNAL("External")
}

data class CameraDeviceInfo(
    val cameraId: String,
    val lensFacing: Int,
    val category: LensCategory,
    val focalLengthMm: Float?,
    val displayLabel: String
)

data class CameraCapabilities(
    val minZoom: Float = 1f,
    val maxZoom: Float = 1f,
    val currentZoom: Float = 1f,
    val exposureRange: Range<Int> = Range(0, 0),
    val currentExposureIndex: Int = 0,
    val exposureStep: Float = 0f,
    val hasFlashUnit: Boolean = false,
    val isFocusLocked: Boolean = false,
    val isExposureLocked: Boolean = false
)

class CameraRepository(private val context: Context) {

    private var cameraProvider: ProcessCameraProvider? = null
    private var activeCamera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null
    private var overlayEffect: OverlayEffect? = null
    private var preview: Preview? = null

    private val isCapturing = AtomicBoolean(false)

    private val _availableCameras = MutableStateFlow<List<CameraDeviceInfo>>(emptyList())
    val availableCameras: StateFlow<List<CameraDeviceInfo>> = _availableCameras.asStateFlow()

    private val _capabilities = MutableStateFlow(CameraCapabilities())
    val capabilities: StateFlow<CameraCapabilities> = _capabilities.asStateFlow()

    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
    suspend fun enumerateCameras(): List<CameraDeviceInfo> = withContext(Dispatchers.IO) {
        val provider = getOrCreateProvider()
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        val list = mutableListOf<CameraDeviceInfo>()

        val infos = provider.availableCameraInfos
        val rearFocalLengths = infos.mapNotNull { info ->
            runCatching {
                val c2 = Camera2CameraInfo.from(info)
                val facing = c2.getCameraCharacteristic(CameraCharacteristics.LENS_FACING)
                if (facing == CameraCharacteristics.LENS_FACING_BACK) {
                    c2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
                } else null
            }.getOrNull()
        }.sorted()

        for (info in infos) {
            runCatching {
                val c2 = Camera2CameraInfo.from(info)
                val id = c2.cameraId
                val facing = c2.getCameraCharacteristic(CameraCharacteristics.LENS_FACING)
                    ?: CameraCharacteristics.LENS_FACING_BACK
                val focal = c2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                    ?.firstOrNull()
                val minFocusDist = c2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
                    ?: 0f

                val category = when (facing) {
                    CameraCharacteristics.LENS_FACING_FRONT -> LensCategory.FRONT
                    CameraCharacteristics.LENS_FACING_EXTERNAL -> LensCategory.EXTERNAL
                    else -> classifyRearLens(focal, minFocusDist, rearFocalLengths)
                }

                val focalText = focal?.let { String.format(Locale.US, "%.1fmm", it) }
                val label = when {
                    focalText != null -> "${category.label} ($focalText)"
                    else -> category.label
                }

                list.add(
                    CameraDeviceInfo(
                        cameraId = id,
                        lensFacing = facing,
                        category = category,
                        focalLengthMm = focal,
                        displayLabel = label
                    )
                )
            }
        }

        if (list.isEmpty() && cameraManager != null) {
            for (id in cameraManager.cameraIdList) {
                runCatching {
                    val chars = cameraManager.getCameraCharacteristics(id)
                    val facing = chars.get(CameraCharacteristics.LENS_FACING) ?: CameraCharacteristics.LENS_FACING_BACK
                    val cat = if (facing == CameraCharacteristics.LENS_FACING_FRONT) LensCategory.FRONT else LensCategory.REAR_MAIN
                    list.add(CameraDeviceInfo(id, facing, cat, null, cat.label))
                }
            }
        }

        val sorted = list.sortedBy {
            when (it.category) {
                LensCategory.REAR_MAIN -> 0
                LensCategory.ULTRA_WIDE -> 1
                LensCategory.TELEPHOTO -> 2
                LensCategory.MACRO -> 3
                LensCategory.FRONT -> 4
                LensCategory.EXTERNAL -> 5
            }
        }
        _availableCameras.value = sorted
        sorted
    }

    private fun classifyRearLens(
        focal: Float?,
        minFocusDist: Float,
        allRearFocals: List<Float>
    ): LensCategory {
        if (focal == null || allRearFocals.size <= 1) return LensCategory.REAR_MAIN
        val minF = allRearFocals.first()
        val maxF = allRearFocals.last()
        return when {
            focal == minF && focal < 3.0f && allRearFocals.size > 1 -> LensCategory.ULTRA_WIDE
            focal == maxF && focal > 6.0f && allRearFocals.size > 1 -> LensCategory.TELEPHOTO
            minFocusDist > 12f && focal in 2.5f..5.5f -> LensCategory.MACRO
            else -> LensCategory.REAR_MAIN
        }
    }

    @SuppressLint("UnsafeOptInUsageError")
    suspend fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        surfaceProvider: Preview.SurfaceProvider,
        cameraId: String?,
        aspectRatio: CameraAspectRatio,
        flashPreference: FlashPreference,
        resolutionPreference: ResolutionPreference,
        initialZoom: Float,
        captureMode: CaptureMode = CaptureMode.PHOTO,
        videoOverlayDrawer: ((Canvas, Int, Int) -> Unit)? = null
    ): Result<CameraDeviceInfo> {
        return try {
            val provider = getOrCreateProvider()
            val cameras = _availableCameras.value.ifEmpty { enumerateCameras() }
            val targetInfo = cameras.firstOrNull { it.cameraId == cameraId }
                ?: cameras.firstOrNull { it.category == LensCategory.REAR_MAIN }
                ?: cameras.firstOrNull()
                ?: return Result.failure(IllegalStateException("No camera available on device"))

            val selector = CameraSelector.Builder()
                .addCameraFilter { infos ->
                    val matched = infos.filter { info ->
                        runCatching { Camera2CameraInfo.from(info).cameraId == targetInfo.cameraId }
                            .getOrDefault(false)
                    }
                    matched.ifEmpty { infos.take(1) }
                }
                .build()

            val ratioConst = when (aspectRatio) {
                CameraAspectRatio.RATIO_4_3 -> AspectRatio.RATIO_4_3
                CameraAspectRatio.RATIO_16_9 -> AspectRatio.RATIO_16_9
            }

            val resolutionSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(
                    AspectRatioStrategy(ratioConst, AspectRatioStrategy.FALLBACK_RULE_AUTO)
                )
                .build()

            val newPreview = Preview.Builder()
                .setResolutionSelector(resolutionSelector)
                .build()
                .also { it.setSurfaceProvider(surfaceProvider) }

            runCatching { activeRecording?.stop() }
            activeRecording = null
            runCatching { overlayEffect?.close() }
            overlayEffect = null
            provider.unbindAll()

            val camera: Camera
            if (captureMode == CaptureMode.VIDEO) {
                val qualitySelector = QualitySelector.fromOrderedList(
                    listOf(Quality.FHD, Quality.HD, Quality.SD),
                    FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)
                )
                val recorder = Recorder.Builder()
                    .setQualitySelector(qualitySelector)
                    .build()
                val newVideoCapture = VideoCapture.withOutput(recorder)

                val useCaseGroupBuilder = UseCaseGroup.Builder()
                    .addUseCase(newPreview)
                    .addUseCase(newVideoCapture)

                if (videoOverlayDrawer != null) {
                    val effect = OverlayEffect(
                        CameraEffect.VIDEO_CAPTURE,
                        0,
                        Handler(Looper.getMainLooper())
                    ) {}
                    effect.setOnDrawListener { frame ->
                        val canvas = frame.overlayCanvas
                        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                        val rot = frame.rotationDegrees
                        val bufW = canvas.width
                        val bufH = canvas.height
                        canvas.save()
                        val logicalW: Int
                        val logicalH: Int
                        when (rot) {
                            90 -> {
                                canvas.translate(0f, bufH.toFloat())
                                canvas.rotate(-90f)
                                logicalW = bufH
                                logicalH = bufW
                            }
                            180 -> {
                                canvas.translate(bufW.toFloat(), bufH.toFloat())
                                canvas.rotate(180f)
                                logicalW = bufW
                                logicalH = bufH
                            }
                            270 -> {
                                canvas.translate(bufW.toFloat(), 0f)
                                canvas.rotate(90f)
                                logicalW = bufH
                                logicalH = bufW
                            }
                            else -> {
                                logicalW = bufW
                                logicalH = bufH
                            }
                        }
                        if (frame.isMirroring) {
                            canvas.scale(-1f, 1f, logicalW / 2f, logicalH / 2f)
                        }
                        videoOverlayDrawer(canvas, logicalW, logicalH)
                        canvas.restore()
                        true
                    }
                    overlayEffect = effect
                    useCaseGroupBuilder.addEffect(effect)
                }

                camera = provider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    useCaseGroupBuilder.build()
                )
                imageCapture = null
                videoCapture = newVideoCapture
            } else {
                val captureModeConst = when (resolutionPreference) {
                    ResolutionPreference.MAX -> ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                    ResolutionPreference.HIGH, ResolutionPreference.BALANCED -> ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                }

                val newImageCapture = ImageCapture.Builder()
                    .setCaptureMode(captureModeConst)
                    .setResolutionSelector(resolutionSelector)
                    .setFlashMode(flashPrefToMode(flashPreference))
                    .build()

                camera = provider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    newPreview,
                    newImageCapture
                )
                imageCapture = newImageCapture
                videoCapture = null
            }

            activeCamera = camera
            preview = newPreview

            val zoomState = camera.cameraInfo.zoomState.value
            val minZ = zoomState?.minZoomRatio ?: 1f
            val maxZ = zoomState?.maxZoomRatio ?: 1f
            val clampedZoom = initialZoom.coerceIn(minZ, maxZ)
            camera.cameraControl.setZoomRatio(clampedZoom)

            val expState = camera.cameraInfo.exposureState
            _capabilities.value = CameraCapabilities(
                minZoom = minZ,
                maxZoom = maxZ,
                currentZoom = clampedZoom,
                exposureRange = expState.exposureCompensationRange,
                currentExposureIndex = expState.exposureCompensationIndex,
                exposureStep = expState.exposureCompensationStep.toFloat(),
                hasFlashUnit = camera.cameraInfo.hasFlashUnit(),
                isFocusLocked = false,
                isExposureLocked = false
            )

            Result.success(targetInfo)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun updateFlashMode(flashPreference: FlashPreference) {
        imageCapture?.flashMode = flashPrefToMode(flashPreference)
    }

    fun setZoomRatio(ratio: Float) {
        val cam = activeCamera ?: return
        val caps = _capabilities.value
        val clamped = ratio.coerceIn(caps.minZoom, caps.maxZoom)
        cam.cameraControl.setZoomRatio(clamped)
        _capabilities.value = caps.copy(currentZoom = clamped)
    }

    fun setExposureCompensation(index: Int) {
        val cam = activeCamera ?: return
        val caps = _capabilities.value
        val clamped = index.coerceIn(caps.exposureRange.lower, caps.exposureRange.upper)
        cam.cameraControl.setExposureCompensationIndex(clamped)
        _capabilities.value = caps.copy(currentExposureIndex = clamped)
    }

    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
    fun setExposureLock(locked: Boolean) {
        val cam = activeCamera ?: return
        runCatching {
            val c2Control = Camera2CameraControl.from(cam.cameraControl)
            val options = CaptureRequestOptions.Builder()
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, locked)
                .build()
            c2Control.setCaptureRequestOptions(options)
            _capabilities.value = _capabilities.value.copy(isExposureLocked = locked)
        }
    }

    fun tapToFocus(
        factory: MeteringPointFactory,
        x: Float,
        y: Float,
        lockFocus: Boolean
    ) {
        val cam = activeCamera ?: return
        val point = factory.createPoint(x, y)
        val builder = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
        if (lockFocus) {
            builder.disableAutoCancel()
        } else {
            builder.setAutoCancelDuration(3, TimeUnit.SECONDS)
        }
        cam.cameraControl.startFocusAndMetering(builder.build())
        _capabilities.value = _capabilities.value.copy(isFocusLocked = lockFocus)
    }

    fun setFocusLock(locked: Boolean) {
        _capabilities.value = _capabilities.value.copy(isFocusLocked = locked)
        if (!locked) {
            activeCamera?.cameraControl?.cancelFocusAndMetering()
        }
    }

    fun setTorch(enabled: Boolean) {
        val cam = activeCamera ?: return
        if (cam.cameraInfo.hasFlashUnit()) {
            cam.cameraControl.enableTorch(enabled)
        }
    }

    suspend fun captureToTempFile(tempFile: File): Result<File> {
        val capture = imageCapture ?: return Result.failure(IllegalStateException("Camera not ready"))
        if (!isCapturing.compareAndSet(false, true)) {
            return Result.failure(IllegalStateException("Capture already in progress"))
        }

        return suspendCancellableCoroutine { cont ->
            val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()
            capture.takePicture(
                outputOptions,
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        isCapturing.set(false)
                        if (cont.isActive) cont.resume(Result.success(tempFile))
                    }

                    override fun onError(exception: ImageCaptureException) {
                        isCapturing.set(false)
                        if (cont.isActive) cont.resume(Result.failure(exception))
                    }
                }
            )
            cont.invokeOnCancellation {
                isCapturing.set(false)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startRecording(
        storageSubfolder: String,
        withAudio: Boolean,
        onStarted: () -> Unit,
        onDurationUpdate: (Long) -> Unit,
        onFinalized: (Result<Uri>) -> Unit
    ) {
        val vc = videoCapture ?: run {
            onFinalized(Result.failure(IllegalStateException("Video camera not ready")))
            return
        }
        if (activeRecording != null) return

        val tsName = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "PointCam_VID_$tsName.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$storageSubfolder")
        }
        val outputOptions = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(values).build()

        var pending = vc.output.prepareRecording(context, outputOptions)
        if (withAudio) {
            pending = pending.withAudioEnabled()
        }

        activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> onStarted()
                is VideoRecordEvent.Status -> {
                    val secs = event.recordingStats.recordedDurationNanos / 1_000_000_000L
                    onDurationUpdate(secs)
                }
                is VideoRecordEvent.Finalize -> {
                    activeRecording = null
                    if (event.hasError()) {
                        onFinalized(
                            Result.failure(
                                IllegalStateException(
                                    event.cause?.message ?: "Video recording failed (code ${event.error})"
                                )
                            )
                        )
                    } else {
                        onFinalized(Result.success(event.outputResults.outputUri))
                    }
                }
            }
        }
    }

    fun stopRecording() {
        activeRecording?.stop()
        activeRecording = null
    }

    fun release() {
        runCatching { activeRecording?.stop() }
        activeRecording = null
        runCatching { overlayEffect?.close() }
        overlayEffect = null
        runCatching { cameraProvider?.unbindAll() }
        activeCamera = null
        imageCapture = null
        videoCapture = null
        preview = null
    }

    private fun flashPrefToMode(pref: FlashPreference): Int = when (pref) {
        FlashPreference.AUTO -> ImageCapture.FLASH_MODE_AUTO
        FlashPreference.ON -> ImageCapture.FLASH_MODE_ON
        FlashPreference.OFF -> ImageCapture.FLASH_MODE_OFF
    }

    private suspend fun getOrCreateProvider(): ProcessCameraProvider {
        cameraProvider?.let { return it }
        return suspendCancellableCoroutine { cont ->
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                try {
                    val p = future.get()
                    cameraProvider = p
                    if (cont.isActive) cont.resume(p)
                } catch (e: Exception) {
                    if (cont.isActive) cont.resumeWithException(e)
                }
            }, ContextCompat.getMainExecutor(context))
        }
    }
}
