package com.pointcam.feature.camera

import android.Manifest
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.pointcam.app.MainActivity
import com.pointcam.core.common.Formatters
import com.pointcam.core.common.TemperatureUnit
import com.pointcam.core.database.FontFamilyType
import com.pointcam.core.database.OverlayField
import com.pointcam.core.database.OverlayPosition
import com.pointcam.core.datastore.FlashPreference
import com.pointcam.core.imageprocessing.OverlayMetadata
import com.pointcam.core.imageprocessing.OverlayTextBuilder
import com.pointcam.core.location.GpsFixState
import com.pointcam.core.permissions.PermissionHelper
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenOverlayCustomization: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var permissionStatus by remember {
        mutableStateOf(PermissionHelper.checkPermissions(context))
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionStatus = PermissionHelper.checkPermissions(context)
        if (permissionStatus.hasAnyLocation) {
            viewModel.onCameraScreenActive(uiState.settings.locationIntervalMs)
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        permissionStatus = PermissionHelper.checkPermissions(context)
    }

    var clockMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            clockMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    LaunchedEffect(Unit) {
        if (!permissionStatus.hasCamera || !permissionStatus.hasAnyLocation) {
            permissionLauncher.launch(PermissionHelper.REQUIRED_PERMISSIONS)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    DisposableEffect(context, uiState.settings.volumeButtonShutter, permissionStatus.hasCamera, permissionStatus.hasRecordAudio) {
        val activity = context as? MainActivity
        if (activity != null) {
            activity.onVolumeShutterPressed = {
                if (uiState.settings.volumeButtonShutter && permissionStatus.hasCamera) {
                    viewModel.onShutterPressed(hasAudioPermission = permissionStatus.hasRecordAudio)
                    true
                } else {
                    false
                }
            }
        }
        onDispose {
            if (activity != null) {
                activity.onVolumeShutterPressed = null
            }
        }
    }

    DisposableEffect(lifecycleOwner, permissionStatus.hasAnyLocation) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    permissionStatus = PermissionHelper.checkPermissions(context)
                    viewModel.onCameraScreenActive(uiState.settings.locationIntervalMs)
                }
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.onCameraScreenInactive()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var showAdvancedSheet by remember { mutableStateOf(false) }

    LaunchedEffect(focusPoint) {
        if (focusPoint != null) {
            delay(1600L)
            focusPoint = null
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color.Black
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (permissionStatus.hasCamera) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            setOnTouchListener { v, event ->
                                if (event.action == MotionEvent.ACTION_UP) {
                                    focusPoint = Offset(event.x, event.y)
                                    viewModel.tapToFocus(meteringPointFactory, event.x, event.y)
                                    v.performClick()
                                }
                                true
                            }
                        }.also { pv ->
                            previewViewRef = pv
                            viewModel.bindCamera(lifecycleOwner, pv.surfaceProvider)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Camera Permission Required",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "PointCam needs camera access to capture field photos & videos and location access to stamp GPS coordinates.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(onClick = {
                        permissionLauncher.launch(PermissionHelper.REQUIRED_PERMISSIONS)
                    }) {
                        Text("Grant Permissions")
                    }
                }
            }

            if (uiState.settings.gridLinesEnabled && permissionStatus.hasCamera) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 1.dp.toPx()
                    val color = Color.White.copy(alpha = 0.35f)
                    val w = size.width
                    val h = size.height
                    drawLine(color, Offset(w / 3f, 0f), Offset(w / 3f, h), stroke)
                    drawLine(color, Offset(2f * w / 3f, 0f), Offset(2f * w / 3f, h), stroke)
                    drawLine(color, Offset(0f, h / 3f), Offset(w, h / 3f), stroke)
                    drawLine(color, Offset(0f, 2f * h / 3f), Offset(w, 2f * h / 3f), stroke)
                }
            }

            focusPoint?.let { pt ->
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = Color(0xFFFFD60A),
                        radius = 28.dp.toPx(),
                        center = pt,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }

            // TOP BAR
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        GpsStatusPill(
                            fixState = uiState.location.fixState,
                            accuracyMeters = uiState.location.accuracyMeters,
                            isApproximate = uiState.location.isApproximateOnly,
                            showAccuracy = uiState.settings.showGpsAccuracy,
                            onClick = {
                                if (!permissionStatus.hasAnyLocation) {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                }
                            }
                        )

                        if (uiState.settings.weatherEnabled && uiState.weather.isAvailable) {
                            WeatherStatusPill(
                                tempCelsius = uiState.weather.temperatureCelsius,
                                condition = uiState.weather.condition,
                                isCached = uiState.weather.isCached,
                                unit = uiState.settings.temperatureUnit
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            tint = Color.White
                        )
                    }
                }

                // Active Note quick chip (always 1-tap accessible)
                val activeNote = uiState.settings.activeNote.ifBlank { uiState.settings.defaultNote }
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.clickable { onOpenNotes() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EditNote,
                                contentDescription = null,
                                tint = Color(0xFF60A5FA),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = activeNote.ifBlank { "Add Note" },
                                color = if (activeNote.isBlank()) Color.White.copy(alpha = 0.78f) else Color.White,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 220.dp)
                            )
                        }
                    }

                    if (uiState.isRecording) {
                        val mins = uiState.recordingSeconds / 60
                        val secs = uiState.recordingSeconds % 60
                        Surface(
                            color = Color(0xFFD93025).copy(alpha = 0.9f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                                Text(
                                    text = String.format(Locale.US, "%02d:%02d", mins, secs),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // LIVE OVERLAY PREVIEW
            if (uiState.settings.showLiveOverlayPreview && permissionStatus.hasCamera) {
                LiveOverlayPreviewBox(
                    uiState = uiState,
                    clockMillis = clockMillis,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = 100.dp,
                            bottom = 195.dp,
                            start = 12.dp,
                            end = 12.dp
                        )
                )
            }

            // Timer Countdown
            AnimatedVisibility(
                visible = uiState.countdownSeconds > 0,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    text = "${uiState.countdownSeconds}",
                    color = Color.White,
                    fontSize = 84.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            uiState.cameraError?.let { err ->
                Surface(
                    color = Color(0xFFD93025).copy(alpha = 0.9f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                ) {
                    Text(
                        text = err,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }

            // BOTTOM SECTION
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ZoomSelectorRow(
                    minZoom = uiState.capabilities.minZoom,
                    maxZoom = uiState.capabilities.maxZoom,
                    currentZoom = uiState.capabilities.currentZoom,
                    onSelectZoom = { viewModel.setZoom(it) }
                )

                Spacer(Modifier.height(10.dp))

                Surface(
                    color = Color.Black.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        CaptureMode.entries.forEach { mode ->
                            val selected = uiState.captureMode == mode
                            Surface(
                                color = if (selected) Color.White else Color.Transparent,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.clickable(enabled = !uiState.isRecording) {
                                    if (mode == CaptureMode.VIDEO && !permissionStatus.hasRecordAudio) {
                                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                    previewViewRef?.let { pv ->
                                        viewModel.setCaptureMode(mode, lifecycleOwner, pv.surfaceProvider)
                                    }
                                }
                            ) {
                                Text(
                                    text = mode.label,
                                    color = if (selected) Color.Black else Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .border(1.5.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .clickable { onOpenHistory() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (uiState.latestPhoto != null) {
                            val latest = uiState.latestPhoto!!
                            AsyncImage(
                                model = latest.imageUri,
                                contentDescription = "Photo History",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (latest.mediaType == "VIDEO") {
                                Icon(
                                    imageVector = Icons.Rounded.Videocam,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                                        .padding(2.dp)
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = "Photo History",
                                tint = Color.White
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            previewViewRef?.let { pv ->
                                viewModel.switchFrontRear(lifecycleOwner, pv.surfaceProvider)
                            }
                        },
                        enabled = !uiState.isRecording,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cameraswitch,
                            contentDescription = "Switch Camera",
                            tint = Color.White
                        )
                    }

                    val isVideo = uiState.captureMode == CaptureMode.VIDEO
                    Box(
                        modifier = Modifier
                            .size(78.dp)
                            .clip(CircleShape)
                            .border(4.dp, Color.White, CircleShape)
                            .padding(if (uiState.isRecording) 18.dp else 6.dp)
                            .clip(if (uiState.isRecording) RoundedCornerShape(8.dp) else CircleShape)
                            .background(
                                when {
                                    isVideo -> Color(0xFFEA4335)
                                    uiState.isCapturing -> Color.Gray
                                    else -> Color.White
                                }
                            )
                            .clickable(enabled = !uiState.isCapturing && permissionStatus.hasCamera) {
                                if (isVideo && uiState.settings.recordAudio && !permissionStatus.hasRecordAudio) {
                                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                                viewModel.onShutterPressed(hasAudioPermission = permissionStatus.hasRecordAudio)
                            }
                    )

                    if (uiState.captureMode == CaptureMode.VIDEO) {
                        IconButton(
                            onClick = {
                                if (!uiState.settings.recordAudio && !permissionStatus.hasRecordAudio) {
                                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                                viewModel.toggleAudioRecording()
                            },
                            enabled = !uiState.isRecording,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                        ) {
                            Icon(
                                imageVector = if (uiState.settings.recordAudio) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                                contentDescription = if (uiState.settings.recordAudio) "Mute Mic" else "Unmute Mic",
                                tint = if (uiState.settings.recordAudio) Color.White else Color(0xFFEA4335)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = { viewModel.cycleFlash() },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                        ) {
                            val flashIcon = when (uiState.settings.flashPreference) {
                                FlashPreference.AUTO -> Icons.Rounded.FlashAuto
                                FlashPreference.ON -> Icons.Rounded.FlashOn
                                FlashPreference.OFF -> Icons.Rounded.FlashOff
                            }
                            Icon(
                                imageVector = flashIcon,
                                contentDescription = "Flash",
                                tint = if (uiState.settings.flashPreference == FlashPreference.ON) Color(0xFFFFD60A) else Color.White
                            )
                        }
                    }

                    IconButton(
                        onClick = { showAdvancedSheet = true },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Camera Controls",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }

    if (showAdvancedSheet) {
        ModalBottomSheet(onDismissRequest = { showAdvancedSheet = false }) {
            AdvancedCameraSheetContent(
                uiState = uiState,
                onSelectCamera = { cam ->
                    previewViewRef?.let { pv ->
                        viewModel.selectCamera(cam, lifecycleOwner, pv.surfaceProvider)
                    }
                },
                onExposureChange = { viewModel.setExposure(it) },
                onToggleFocusLock = { viewModel.toggleFocusLock() },
                onToggleExposureLock = { viewModel.toggleExposureLock() },
                onToggleGrid = { viewModel.toggleGridLines() },
                onCycleTimer = { viewModel.cycleTimer() },
                onCycleAspectRatio = {
                    previewViewRef?.let { pv ->
                        viewModel.cycleAspectRatio(lifecycleOwner, pv.surfaceProvider)
                    }
                },
                onToggleTorch = { viewModel.toggleTorch() },
                onOpenNotes = {
                    showAdvancedSheet = false
                    onOpenNotes()
                },
                onOpenOverlay = {
                    showAdvancedSheet = false
                    onOpenOverlayCustomization()
                }
            )
        }
    }
}

@Composable
private fun GpsStatusPill(
    fixState: GpsFixState,
    accuracyMeters: Float?,
    isApproximate: Boolean,
    showAccuracy: Boolean,
    onClick: () -> Unit
) {
    val dotColor = when (fixState) {
        GpsFixState.LOCKED -> Color(0xFF34A853)
        GpsFixState.ACQUIRING -> Color(0xFFFBBC04)
        GpsFixState.NO_PERMISSION, GpsFixState.UNAVAILABLE -> Color(0xFFEA4335)
    }
    val label = when (fixState) {
        GpsFixState.LOCKED -> {
            if (showAccuracy && accuracyMeters != null) {
                val approx = if (isApproximate) " ~" else ""
                "GPS ${Formatters.formatAccuracy(accuracyMeters)}$approx"
            } else "GPS Ready"
        }
        GpsFixState.ACQUIRING -> "Acquiring GPS…"
        GpsFixState.NO_PERMISSION -> "Grant GPS"
        GpsFixState.UNAVAILABLE -> "GPS Off"
    }
    Surface(
        color = Color.Black.copy(alpha = 0.5f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WeatherStatusPill(
    tempCelsius: Double?,
    condition: String?,
    isCached: Boolean,
    unit: TemperatureUnit
) {
    val tempStr = tempCelsius?.let { Formatters.formatTemperature(it, unit) } ?: ""
    val condStr = condition ?: ""
    val text = listOf(tempStr, condStr).filter { it.isNotBlank() }.joinToString(" ") +
        if (isCached) " •" else ""
    if (text.isBlank()) return
    Surface(
        color = Color.Black.copy(alpha = 0.5f),
        shape = RoundedCornerShape(16.dp)
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = 150.dp)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun ZoomSelectorRow(
    minZoom: Float,
    maxZoom: Float,
    currentZoom: Float,
    onSelectZoom: (Float) -> Unit
) {
    val presets = remember(minZoom, maxZoom) {
        buildList {
            if (minZoom < 0.8f) add(minZoom)
            add(1.0f)
            if (maxZoom >= 2.0f) add(2.0f)
            if (maxZoom >= 5.0f) add(5.0f)
        }.distinct()
    }
    if (presets.size <= 1) return

    Surface(
        color = Color.Black.copy(alpha = 0.45f),
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            presets.forEach { z ->
                val isSelected = kotlin.math.abs(currentZoom - z) < 0.15f
                val label = if (z < 1f) String.format(Locale.US, "%.1fx", z) else "${z.roundToInt()}x"
                Surface(
                    color = if (isSelected) Color.White else Color.Transparent,
                    shape = CircleShape,
                    modifier = Modifier.clickable { onSelectZoom(z) }
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) Color.Black else Color.White,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveOverlayPreviewBox(
    uiState: CameraUiState,
    clockMillis: Long,
    modifier: Modifier = Modifier
) {
    val config = uiState.activeConfig
    val activeNote = uiState.settings.activeNote.ifBlank { uiState.settings.defaultNote }.ifBlank { null }
    val meta = remember(
        clockMillis,
        uiState.location,
        uiState.compass,
        uiState.weather,
        activeNote,
        uiState.settings.coordinateFormat,
        uiState.settings.temperatureUnit,
        uiState.settings.use24HourTime
    ) {
        OverlayMetadata(
            captureTimestampMillis = clockMillis,
            location = uiState.location,
            compass = uiState.compass,
            weather = uiState.weather,
            note = activeNote,
            coordinateFormat = uiState.settings.coordinateFormat,
            temperatureUnit = uiState.settings.temperatureUnit,
            use24HourTime = uiState.settings.use24HourTime
        )
    }
    val lines = remember(config, meta) { OverlayTextBuilder.buildLines(config, meta) }
    val showMiniMap = config.selectedFields.contains(OverlayField.MINI_MAP) && uiState.miniMapBitmap != null
    if (lines.isEmpty() && !showMiniMap) return

    val alignment = when (config.position) {
        OverlayPosition.TOP_LEFT -> Alignment.TopStart
        OverlayPosition.TOP_CENTER -> Alignment.TopCenter
        OverlayPosition.TOP_RIGHT -> Alignment.TopEnd
        OverlayPosition.BOTTOM_LEFT -> Alignment.BottomStart
        OverlayPosition.BOTTOM_CENTER -> Alignment.BottomCenter
        OverlayPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
    }

    val bgAlpha = (config.transparencyPercent / 100f).coerceIn(0f, 1f)
    val bgColor = Color(config.backgroundColorHex).copy(alpha = bgAlpha)
    val textColor = Color(config.textColorHex)
    val fontFamily = when (config.fontFamily) {
        FontFamilyType.SANS_SERIF -> FontFamily.SansSerif
        FontFamilyType.MONOSPACE -> FontFamily.Monospace
        FontFamilyType.SERIF -> FontFamily.Serif
    }

    val s = config.overlayScale.coerceIn(0.6f, 1.5f)
    val maxCardWidth = if (showMiniMap) (345f * s).dp else (290f * s).dp

    Box(modifier = modifier) {
        Surface(
            color = bgColor,
            shape = RoundedCornerShape((config.cornerRadiusDp * s).dp),
            modifier = Modifier
                .align(alignment)
                .widthIn(max = maxCardWidth)
        ) {
            Column(
                modifier = Modifier.padding((config.paddingDp * s).dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((10f * s).dp)
                ) {
                    if (showMiniMap && uiState.miniMapBitmap != null) {
                        Image(
                            bitmap = uiState.miniMapBitmap.asImageBitmap(),
                            contentDescription = "Location Mini Map",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size((76f * s).dp)
                                .clip(RoundedCornerShape((10f * s).dp))
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy((2f * s).dp)
                    ) {
                        lines.forEach { line ->
                            val lineFontSp = when {
                                line.isCoordinate -> config.fontSizeSp * 0.88f * s * config.coordinatesScale.coerceIn(0.8f, 1.8f)
                                line.isProminent -> config.fontSizeSp * 0.88f * s * 1.15f
                                else -> config.fontSizeSp * 0.88f * s
                            }
                            val weight = when {
                                line.isCoordinate -> if (config.coordinatesBold) FontWeight.Bold else FontWeight.Normal
                                line.isHeader || line.isProminent -> FontWeight.Bold
                                config.textBold -> FontWeight.Bold
                                else -> FontWeight.Normal
                            }
                            Text(
                                text = "${line.icon}${line.text}",
                                color = textColor,
                                fontSize = lineFontSp.sp,
                                fontFamily = fontFamily,
                                fontWeight = weight,
                                maxLines = if (line.isCoordinate) 1 else Int.MAX_VALUE,
                                overflow = if (line.isCoordinate) TextOverflow.Ellipsis else TextOverflow.Clip,
                                lineHeight = (lineFontSp * config.lineSpacingMultiplier).sp,
                                modifier = if (line.isCoordinate) Modifier.fillMaxWidth() else Modifier
                            )
                        }
                    }
                }

                if (uiState.settings.showCreditFooter) {
                    val footerFontSp = (config.fontSizeSp * 0.78f * s).coerceIn(8.5f, 13f)
                    Spacer(Modifier.height((5f * s).dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.8.dp)
                            .background(Color(0x30FFFFFF))
                    )
                    Spacer(Modifier.height((4f * s).dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = Color(0xE6FFFFFF), fontWeight = FontWeight.Normal)) {
                                    append("Captured with ")
                                }
                                withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) {
                                    append("PointCam")
                                }
                            },
                            fontSize = footerFontSp.sp,
                            fontFamily = fontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width((8f * s).dp))
                        Text(
                            text = "Developed by Sarmad",
                            color = Color(0xE6FFFFFF),
                            fontSize = footerFontSp.sp,
                            fontFamily = fontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdvancedCameraSheetContent(
    uiState: CameraUiState,
    onSelectCamera: (CameraDeviceInfo) -> Unit,
    onExposureChange: (Int) -> Unit,
    onToggleFocusLock: () -> Unit,
    onToggleExposureLock: () -> Unit,
    onToggleGrid: () -> Unit,
    onCycleTimer: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onToggleTorch: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenOverlay: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Camera Controls", style = MaterialTheme.typography.titleLarge)

        if (uiState.availableCameras.size > 1) {
            Text("Lens", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uiState.availableCameras.forEach { cam ->
                    FilterChip(
                        selected = cam.cameraId == uiState.activeCamera?.cameraId,
                        onClick = { onSelectCamera(cam) },
                        label = { Text(cam.displayLabel) }
                    )
                }
            }
        }

        val expRange = uiState.capabilities.exposureRange
        if (expRange.upper > expRange.lower) {
            Text(
                text = "Exposure (${uiState.capabilities.currentExposureIndex})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = uiState.capabilities.currentExposureIndex.toFloat(),
                onValueChange = { onExposureChange(it.roundToInt()) },
                valueRange = expRange.lower.toFloat()..expRange.upper.toFloat()
            )
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = uiState.capabilities.isFocusLocked,
                onClick = onToggleFocusLock,
                leadingIcon = {
                    Icon(
                        if (uiState.capabilities.isFocusLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text("AF Lock") }
            )
            FilterChip(
                selected = uiState.capabilities.isExposureLocked,
                onClick = onToggleExposureLock,
                leadingIcon = {
                    Icon(
                        if (uiState.capabilities.isExposureLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text("AE Lock") }
            )
            FilterChip(
                selected = uiState.settings.gridLinesEnabled,
                onClick = onToggleGrid,
                leadingIcon = { Icon(Icons.Rounded.GridOn, null, modifier = Modifier.size(16.dp)) },
                label = { Text("Grid") }
            )
            FilterChip(
                selected = uiState.settings.timerSeconds > 0,
                onClick = onCycleTimer,
                leadingIcon = { Icon(Icons.Rounded.Timer, null, modifier = Modifier.size(16.dp)) },
                label = { Text(if (uiState.settings.timerSeconds > 0) "${uiState.settings.timerSeconds}s" else "Timer") }
            )
            FilterChip(
                selected = false,
                onClick = onCycleAspectRatio,
                label = { Text(uiState.settings.aspectRatio.label) }
            )
            if (uiState.capabilities.hasFlashUnit) {
                FilterChip(
                    selected = uiState.isTorchOn,
                    onClick = onToggleTorch,
                    leadingIcon = { Icon(Icons.Rounded.FlashlightOn, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Torch") }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(onClick = onOpenNotes, modifier = Modifier.weight(1f)) {
                Text("Edit Field Note")
            }
            TextButton(onClick = onOpenOverlay, modifier = Modifier.weight(1f)) {
                Text("Overlay Studio")
            }
        }
    }
}
