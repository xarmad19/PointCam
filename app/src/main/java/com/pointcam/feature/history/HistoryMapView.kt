package com.pointcam.feature.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pointcam.core.common.CoordinateFormat
import com.pointcam.core.common.Formatters
import com.pointcam.core.database.PhotoEntity
import com.pointcam.feature.minimap.MiniMapRenderer
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.tan

private data class TileKey(val z: Int, val x: Int, val y: Int)

private fun latLonToWorldPixel(lat: Double, lon: Double, zoom: Int, tileSizePx: Double): Pair<Double, Double> {
    val n = (1 shl zoom).toDouble() * tileSizePx
    val clampedLat = lat.coerceIn(-85.0511, 85.0511)
    val latRad = clampedLat * PI / 180.0
    val x = (lon + 180.0) / 360.0 * n
    val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
    return x to y
}

private fun worldPixelToLatLon(wx: Double, wy: Double, zoom: Int, tileSizePx: Double): Pair<Double, Double> {
    val n = (1 shl zoom).toDouble() * tileSizePx
    val lon = wx / n * 360.0 - 180.0
    val latRad = kotlin.math.atan(sinh(PI * (1.0 - 2.0 * wy / n)))
    val lat = latRad * 180.0 / PI
    return lat.coerceIn(-85.0511, 85.0511) to lon.coerceIn(-180.0, 180.0)
}

@Composable
fun HistoryMapView(
    photos: List<PhotoEntity>,
    miniMapRenderer: MiniMapRenderer,
    onOpenPhoto: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val geotagged = remember(photos) {
        photos.filter { it.latitude != null && it.longitude != null }
    }

    if (geotagged.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No geotagged photos or videos to show on the map yet.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp)
            )
        }
        return
    }

    val initialLat = remember(geotagged) {
        geotagged.mapNotNull { it.latitude }.average()
    }
    val initialLon = remember(geotagged) {
        geotagged.mapNotNull { it.longitude }.average()
    }
    val initialZoom = remember(geotagged) {
        val lats = geotagged.mapNotNull { it.latitude }
        val lons = geotagged.mapNotNull { it.longitude }
        val span = maxOf(
            (lats.maxOrNull() ?: 0.0) - (lats.minOrNull() ?: 0.0),
            (lons.maxOrNull() ?: 0.0) - (lons.minOrNull() ?: 0.0)
        )
        when {
            span < 0.005 -> 15
            span < 0.02 -> 13
            span < 0.1 -> 11
            span < 0.5 -> 9
            span < 2.0 -> 7
            else -> 5
        }
    }

    var centerLat by remember { mutableDoubleStateOf(initialLat) }
    var centerLon by remember { mutableDoubleStateOf(initialLon) }
    var zoom by remember { mutableIntStateOf(initialZoom) }
    var selectedPhoto by remember { mutableStateOf<PhotoEntity?>(geotagged.firstOrNull()) }

    val tileCache = remember { mutableStateMapOf<TileKey, ImageBitmap?>() }
    val density = LocalDensity.current
    val tileSizePx = with(density) { 256.dp.toPx().toDouble() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(Color(0xFFE5E9EC))
    ) {
        val viewWidthPx = with(density) { maxWidth.toPx().toDouble() }
        val viewHeightPx = with(density) { maxHeight.toPx().toDouble() }

        val (centerWx, centerWy) = latLonToWorldPixel(centerLat, centerLon, zoom, tileSizePx)
        val topLeftWx = centerWx - viewWidthPx / 2.0
        val topLeftWy = centerWy - viewHeightPx / 2.0

        val minTileX = floor(topLeftWx / tileSizePx).toInt()
        val maxTileX = floor((topLeftWx + viewWidthPx) / tileSizePx).toInt()
        val minTileY = floor(topLeftWy / tileSizePx).toInt()
        val maxTileY = floor((topLeftWy + viewHeightPx) / tileSizePx).toInt()
        val maxValidTile = (1 shl zoom) - 1

        LaunchedEffect(zoom, minTileX, maxTileX, minTileY, maxTileY) {
            for (tx in minTileX..maxTileX) {
                for (ty in minTileY.coerceAtLeast(0)..maxTileY.coerceAtMost(maxValidTile)) {
                    val n = 1 shl zoom
                    val wrappedX = ((tx % n) + n) % n
                    val key = TileKey(zoom, wrappedX, ty)
                    if (!tileCache.containsKey(key)) {
                        tileCache[key] = null
                        launch {
                            val bmp = miniMapRenderer.getTileBitmap(zoom, wrappedX, ty)
                            tileCache[key] = bmp?.asImageBitmap()
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(zoom) {
                    var accumZoom = 1f
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        val (curWx, curWy) = latLonToWorldPixel(centerLat, centerLon, zoom, tileSizePx)
                        val (newLat, newLon) = worldPixelToLatLon(
                            curWx - pan.x,
                            curWy - pan.y,
                            zoom,
                            tileSizePx
                        )
                        centerLat = newLat
                        centerLon = newLon

                        accumZoom *= zoomChange
                        if (accumZoom > 1.35f && zoom < 18) {
                            zoom += 1
                            accumZoom = 1f
                        } else if (accumZoom < 0.72f && zoom > 3) {
                            zoom -= 1
                            accumZoom = 1f
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val n = 1 shl zoom
                val tilePxInt = tileSizePx.roundToInt() + 1
                for (tx in minTileX..maxTileX) {
                    for (ty in minTileY.coerceAtLeast(0)..maxTileY.coerceAtMost(maxValidTile)) {
                        val wrappedX = ((tx % n) + n) % n
                        val img = tileCache[TileKey(zoom, wrappedX, ty)] ?: continue
                        val drawX = (tx * tileSizePx - topLeftWx).roundToInt()
                        val drawY = (ty * tileSizePx - topLeftWy).roundToInt()
                        drawImage(
                            image = img,
                            dstOffset = IntOffset(drawX, drawY),
                            dstSize = IntSize(tilePxInt, tilePxInt)
                        )
                    }
                }
            }

            // Photo / Video Pins
            val pinSizePx = with(density) { 46.dp.toPx() }
            val pinTotalHeightPx = with(density) { 54.dp.toPx() }
            geotagged.forEach { photo ->
                val lat = photo.latitude ?: return@forEach
                val lon = photo.longitude ?: return@forEach
                val (px, py) = latLonToWorldPixel(lat, lon, zoom, tileSizePx)
                val sx = px - topLeftWx
                val sy = py - topLeftWy
                if (sx >= -pinSizePx && sx <= viewWidthPx + pinSizePx && sy >= -pinTotalHeightPx && sy <= viewHeightPx + pinTotalHeightPx) {
                    val isSelected = selectedPhoto?.id == photo.id
                    val pinColor = if (isSelected) MaterialTheme.colorScheme.primary else Color(0xFF0381FE)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (sx - pinSizePx / 2.0).roundToInt(),
                                    (sy - pinTotalHeightPx).roundToInt()
                                )
                            }
                            .clickable {
                                selectedPhoto = photo
                                centerLat = lat
                                centerLon = lon
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) pinColor else Color.White)
                                .border(
                                    width = if (isSelected) 3.dp else 2.5.dp,
                                    color = if (isSelected) Color.White else pinColor,
                                    shape = CircleShape
                                )
                                .padding(3.dp)
                                .clip(CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = photo.imageUri,
                                contentDescription = photo.locality ?: photo.city ?: "Pinned media",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Canvas(modifier = Modifier.size(width = 12.dp, height = 8.dp)) {
                            val triangle = Path().apply {
                                moveTo(0f, 0f)
                                lineTo(size.width, 0f)
                                lineTo(size.width / 2f, size.height)
                                close()
                            }
                            drawPath(triangle, color = pinColor)
                        }
                    }
                }
            }
        }

        // Top badge showing pinned count
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 4.dp,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
        ) {
            Text(
                text = "${geotagged.size} pinned on map • Zoom $zoom",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        // Map Zoom / Fit Controls
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalIconButton(
                onClick = { if (zoom < 18) zoom += 1 },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Zoom In")
            }
            FilledTonalIconButton(
                onClick = { if (zoom > 3) zoom -= 1 },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Zoom Out")
            }
            FilledTonalIconButton(
                onClick = {
                    val lats = geotagged.mapNotNull { it.latitude }
                    val lons = geotagged.mapNotNull { it.longitude }
                    centerLat = lats.average()
                    centerLon = lons.average()
                    val span = maxOf(
                        (lats.maxOrNull() ?: centerLat) - (lats.minOrNull() ?: centerLat),
                        (lons.maxOrNull() ?: centerLon) - (lons.minOrNull() ?: centerLon)
                    )
                    zoom = when {
                        span < 0.005 -> 15
                        span < 0.02 -> 13
                        span < 0.1 -> 11
                        span < 0.5 -> 9
                        span < 2.0 -> 7
                        else -> 5
                    }
                },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(Icons.Rounded.MyLocation, contentDescription = "Fit All Pins")
            }
        }

        // Selected Pin Preview Card
        selectedPhoto?.let { photo ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = photo.imageUri,
                            contentDescription = "Selected photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (photo.mediaType == "VIDEO") {
                            Icon(
                                imageVector = Icons.Rounded.Videocam,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier
                                    .size(22.dp)
                                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                    .padding(3.dp)
                            )
                        }
                    }

                    Spacer(Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        val title = listOfNotNull(photo.locality, photo.city)
                            .distinct()
                            .joinToString(", ")
                            .ifBlank { "Captured Location" }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${Formatters.formatDate(photo.captureTimestamp)} · ${Formatters.formatShortTime(photo.captureTimestamp, true)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (photo.latitude != null && photo.longitude != null) {
                            Text(
                                text = Formatters.formatCombinedCoordinates(
                                    photo.latitude,
                                    photo.longitude,
                                    CoordinateFormat.DECIMAL
                                ),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!photo.note.isNullOrBlank()) {
                            Text(
                                text = photo.note,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        IconButton(
                            onClick = { selectedPhoto = null },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                        Button(onClick = { onOpenPhoto(photo.id) }) {
                            Text("Open")
                        }
                    }
                }
            }
        }
    }
}
