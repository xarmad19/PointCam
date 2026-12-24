package com.pointcam.feature.history

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.pointcam.app.PointCamApplication
import com.pointcam.core.common.CoordinateFormat
import com.pointcam.core.common.Formatters
import com.pointcam.core.database.OverlayConfig
import com.pointcam.core.database.OverlayField
import com.pointcam.core.datastore.UserSettings
import com.pointcam.core.imageprocessing.OverlayMetadata
import com.pointcam.core.location.CompassSnapshot
import com.pointcam.core.location.GpsFixState
import com.pointcam.core.location.LocationSnapshot
import com.pointcam.core.location.ResolvedAddress
import com.pointcam.feature.weather.WeatherSnapshot
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoDetailScreen(
    photoId: Long,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val container = (context.applicationContext as PointCamApplication).container
    val photo by container.database.photoDao().observeById(photoId)
        .collectAsStateWithLifecycle(initialValue = null)
    val settings by container.settingsDataStore.settingsFlow
        .collectAsStateWithLifecycle(initialValue = UserSettings())
    val scope = rememberCoroutineScope()
    var isRegenerating by remember { mutableStateOf(false) }
    var showFullscreenPhoto by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (photo?.mediaType == "VIDEO") "Video Details" else "Photo Details") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    photo?.let { item ->
                        IconButton(onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = if (item.mediaType == "VIDEO") "video/mp4" else "image/jpeg"
                                putExtra(Intent.EXTRA_STREAM, Uri.parse(item.imageUri))
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share via"))
                        }) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share")
                        }
                        IconButton(onClick = {
                            scope.launch {
                                runCatching { context.contentResolver.delete(Uri.parse(item.imageUri), null, null) }
                                container.database.photoDao().delete(item)
                                onBack()
                            }
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val item = photo
        if (item == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("Media not found")
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black)
                    .clickable {
                        if (item.mediaType == "VIDEO") {
                            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(Uri.parse(item.imageUri), "video/*")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            runCatching { context.startActivity(viewIntent) }
                        } else {
                            showFullscreenPhoto = true
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = item.imageUri,
                    contentDescription = "Captured media",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                if (item.mediaType == "VIDEO") {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play Video",
                        tint = Color.White,
                        modifier = Modifier
                            .size(64.dp)
                            .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                            .padding(12.dp)
                    )
                }
            }

            if (item.latitude != null && item.longitude != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val coords = "${item.latitude}, ${item.longitude}"
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("GPS", coords))
                            Toast.makeText(context, "Copied: $coords", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Copy GPS")
                    }
                    Button(
                        onClick = {
                            val geoUri = Uri.parse("geo:${item.latitude},${item.longitude}?q=${item.latitude},${item.longitude}")
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, geoUri)) }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Open Maps")
                    }
                }
            }

            if (item.originalImageUri != null && item.mediaType == "PHOTO") {
                OutlinedButton(
                    enabled = !isRegenerating,
                    onClick = {
                        scope.launch {
                            isRegenerating = true
                            try {
                                val config = OverlayConfig.fromJson(item.overlayConfigJson)
                                val loc = LocationSnapshot(
                                    latitude = item.latitude,
                                    longitude = item.longitude,
                                    accuracyMeters = item.accuracy,
                                    altitudeMeters = item.altitude,
                                    speedMs = item.speed,
                                    bearingDeg = item.bearing,
                                    timestampMillis = item.locationTimestamp,
                                    provider = item.locationProvider,
                                    fixState = if (item.latitude != null) GpsFixState.LOCKED else GpsFixState.UNAVAILABLE,
                                    address = ResolvedAddress(
                                        area = item.area,
                                        locality = item.locality,
                                        city = item.city,
                                        district = item.district,
                                        province = item.province,
                                        country = item.country,
                                        fullAddress = item.fullAddress
                                    )
                                )
                                val miniMap = if (
                                    config.selectedFields.contains(OverlayField.MINI_MAP) &&
                                    item.latitude != null && item.longitude != null
                                ) {
                                    container.miniMapRenderer.renderMiniMapBitmap(
                                        item.latitude,
                                        item.longitude,
                                        label = item.locality ?: item.city
                                    )
                                } else null
                                val meta = OverlayMetadata(
                                    captureTimestampMillis = item.captureTimestamp,
                                    location = loc,
                                    compass = CompassSnapshot(
                                        isAvailable = item.compassBearing != null,
                                        isReliable = true,
                                        bearingDegrees = item.compassBearing
                                    ),
                                    weather = WeatherSnapshot(
                                        condition = item.weatherCondition,
                                        temperatureCelsius = item.temperatureCelsius,
                                        feelsLikeCelsius = item.feelsLikeCelsius,
                                        humidityPercent = item.humidity,
                                        windSpeedMs = item.windSpeedMs,
                                        observationTimeMillis = item.weatherObservationTime,
                                        isCached = item.weatherIsCached,
                                        isAvailable = item.weatherCondition != null || item.temperatureCelsius != null
                                    ),
                                    note = item.note,
                                    coordinateFormat = settings.coordinateFormat,
                                    temperatureUnit = settings.temperatureUnit,
                                    use24HourTime = settings.use24HourTime,
                                    showCreditFooter = settings.showCreditFooter
                                )
                                val res = container.photoStorageManager.regenerateStampedFromOriginal(
                                    originalUri = Uri.parse(item.originalImageUri),
                                    config = config,
                                    meta = meta,
                                    miniMapBitmap = miniMap,
                                    jpegQuality = settings.jpegQuality,
                                    storageSubfolder = settings.storageSubfolder
                                )
                                miniMap?.recycle()
                                res.onSuccess { newUri ->
                                    container.database.photoDao().update(item.copy(imageUri = newUri.toString()))
                                    Toast.makeText(context, "Stamp regenerated", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, "Failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                }
                            } finally {
                                isRegenerating = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(if (isRegenerating) "Regenerating…" else "Regenerate Stamp from Original")
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "${Formatters.formatDay(item.captureTimestamp)}, ${Formatters.formatDate(item.captureTimestamp)} · ${Formatters.formatTime(item.captureTimestamp, settings.use24HourTime)}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (item.latitude != null && item.longitude != null) {
                        Text(
                            Formatters.formatCombinedCoordinates(item.latitude, item.longitude, CoordinateFormat.DECIMAL),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    val addr = listOfNotNull(item.locality, item.city, item.country).distinct().joinToString(", ")
                    if (addr.isNotBlank()) {
                        Text(addr, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (!item.weatherCondition.isNullOrBlank() || item.temperatureCelsius != null) {
                        val temp = item.temperatureCelsius?.let { Formatters.formatTemperature(it, settings.temperatureUnit) } ?: ""
                        Text(
                            listOfNotNull(item.weatherCondition, temp.takeIf { it.isNotBlank() }).joinToString(" | "),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (!item.note.isNullOrBlank()) {
                        Text("Note: ${item.note}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        if (showFullscreenPhoto && item.mediaType != "VIDEO") {
            FullscreenPhotoDialog(
                imageUri = item.imageUri,
                onDismiss = { showFullscreenPhoto = false }
            )
        }
    }
}

@Composable
private fun FullscreenPhotoDialog(
    imageUri: String,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.2f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.5f
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(1f, 5f)
                        scale = newScale
                        offset = if (newScale > 1.02f) {
                            Offset(offset.x + pan.x, offset.y + pan.y)
                        } else {
                            Offset.Zero
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = imageUri,
                contentDescription = "Fullscreen photo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.6f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close fullscreen",
                    tint = Color.White
                )
            }
        }
    }
}
