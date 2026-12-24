package com.pointcam.feature.history

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

private data class TileKey(val z: Int, val x: Int, val y: Int)

private const val MIN_ZOOM = 3.0
private const val MAX_ZOOM = 18.5

private fun latLonToWorldPixel(lat: Double, lon: Double, zoom: Double, tileSizePx: Double): Pair<Double, Double> {
    val worldSize = 2.0.pow(zoom) * tileSizePx
    val clampedLat = lat.coerceIn(-85.0511, 85.0511)
    val latRad = clampedLat * PI / 180.0
    val x = (lon + 180.0) / 360.0 * worldSize
    val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * worldSize
    return x to y
}

private fun worldPixelToLatLon(wx: Double, wy: Double, zoom: Double, tileSizePx: Double): Pair<Double, Double> {
    val worldSize = 2.0.pow(zoom) * tileSizePx
    val lon = ((wx / worldSize * 360.0 - 180.0 + 540.0) % 360.0) - 180.0
    val clampedY = wy.coerceIn(0.0, worldSize)
    val latRad = atan(sinh(PI * (1.0 - 2.0 * clampedY / worldSize)))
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
            span < 0.005 -> 15.0
            span < 0.02 -> 13.0
            span < 0.1 -> 11.0
            span < 0.5 -> 9.0
            span < 2.0 -> 7.0
            else -> 5.0
        }
    }

    var centerLat by remember { mutableDoubleStateOf(initialLat) }
    var centerLon by remember { mutableDoubleStateOf(initialLon) }
    var zoomFloat by remember { mutableDoubleStateOf(initialZoom) }
    var selectedPhoto by remember { mutableStateOf<PhotoEntity?>(geotagged.firstOrNull()) }

    val scope = rememberCoroutineScope()
    val zoomAnim = remember { Animatable(initialZoom.toFloat()) }
    val latAnim = remember { Animatable(initialLat.toFloat()) }
    val lonAnim = remember { Animatable(initialLon.toFloat()) }

    fun animateZoomTo(targetZoom: Double, targetLat: Double = centerLat, targetLon: Double = centerLon) {
        val clampedZoom = targetZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        scope.launch {
            zoomAnim.snapTo(zoomFloat.toFloat())
            latAnim.snapTo(centerLat.toFloat())
            lonAnim.snapTo(centerLon.toFloat())
            val zJob = launch {
                zoomAnim.animateTo(
                    targetValue = clampedZoom.toFloat(),
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                ) {
                    zoomFloat = value.toDouble()
                }
            }
            val latJob = launch {
                if (targetLat != centerLat) {
                    latAnim.animateTo(
                        targetValue = targetLat.toFloat(),
                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                    ) {
                        centerLat = value.toDouble()
                    }
                }
            }
            val lonJob = launch {
                if (targetLon != centerLon) {
                    lonAnim.animateTo(
                        targetValue = targetLon.toFloat(),
                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                    ) {
                        centerLon = value.toDouble()
                    }
                }
            }
            zJob.join()
            latJob.join()
            lonJob.join()
        }
    }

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
        val currentViewWidth by rememberUpdatedState(viewWidthPx)
        val currentViewHeight by rememberUpdatedState(viewHeightPx)

        val tileZoom = floor(zoomFloat).toInt().coerceIn(3, 18)
        val tileScale = 2.0.pow(zoomFloat - tileZoom)
        val scaledTilePx = tileSizePx * tileScale

        val (centerWx, centerWy) = latLonToWorldPixel(centerLat, centerLon, zoomFloat, tileSizePx)
        val topLeftWx = centerWx - viewWidthPx / 2.0
        val topLeftWy = centerWy - viewHeightPx / 2.0

        val minTileX = floor(topLeftWx / scaledTilePx).toInt()
        val maxTileX = floor((topLeftWx + viewWidthPx) / scaledTilePx).toInt()
        val minTileY = floor(topLeftWy / scaledTilePx).toInt()
        val maxTileY = floor((topLeftWy + viewHeightPx) / scaledTilePx).toInt()
        val maxValidTile = (1 shl tileZoom) - 1

        LaunchedEffect(tileZoom, minTileX, maxTileX, minTileY, maxTileY) {
            val n = 1 shl tileZoom
            for (tx in minTileX..maxTileX) {
                for (ty in minTileY.coerceAtLeast(0)..maxTileY.coerceAtMost(maxValidTile)) {
                    val wrappedX = ((tx % n) + n) % n
                    val key = TileKey(tileZoom, wrappedX, ty)
                    if (!tileCache.containsKey(key)) {
                        tileCache[key] = null
                        launch {
                            val bmp = miniMapRenderer.getTileBitmap(tileZoom, wrappedX, ty)
                            if (bmp != null) {
                                tileCache[key] = bmp.asImageBitmap()
                            } else {
                                tileCache.remove(key)
                            }
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { tapOffset ->
                            val curZoom = zoomFloat
                            val nextZoom = (curZoom + 1.25).coerceIn(MIN_ZOOM, MAX_ZOOM)
                            val (cWx, cWy) = latLonToWorldPixel(centerLat, centerLon, curZoom, tileSizePx)
                            val tapWx = cWx - currentViewWidth / 2.0 + tapOffset.x
                            val tapWy = cWy - currentViewHeight / 2.0 + tapOffset.y
                            val (tLat, tLon) = worldPixelToLatLon(tapWx, tapWy, curZoom, tileSizePx)
                            animateZoomTo(nextZoom, tLat, tLon)
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoomChange, _ ->
                        val oldZoom = zoomFloat
                        val newZoom = if (zoomChange != 1f && zoomChange > 0f) {
                            (oldZoom + log2(zoomChange.toDouble())).coerceIn(MIN_ZOOM, MAX_ZOOM)
                        } else {
                            oldZoom
                        }

                        val (oldCenterWx, oldCenterWy) = latLonToWorldPixel(centerLat, centerLon, oldZoom, tileSizePx)
                        // Anchor the world point under the pinch centroid, then apply pan
                        val worldAtCentroidX = oldCenterWx - currentViewWidth / 2.0 + centroid.x - pan.x
                        val worldAtCentroidY = oldCenterWy - currentViewHeight / 2.0 + centroid.y - pan.y
                        val scaleFactor = 2.0.pow(newZoom - oldZoom)
                        val newCenterWx = worldAtCentroidX * scaleFactor - (centroid.x - currentViewWidth / 2.0)
                        val newCenterWy = worldAtCentroidY * scaleFactor - (centroid.y - currentViewHeight / 2.0)

                        val (newLat, newLon) = worldPixelToLatLon(newCenterWx, newCenterWy, newZoom, tileSizePx)
                        zoomFloat = newZoom
                        centerLat = newLat
                        centerLon = newLon
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val n = 1 shl tileZoom
                val tilePxInt = scaledTilePx.roundToInt() + 1
                for (tx in minTileX..maxTileX) {
                    for (ty in minTileY.coerceAtLeast(0)..maxTileY.coerceAtMost(maxValidTile)) {
                        val wrappedX = ((tx % n) + n) % n
                        val drawX = (tx * scaledTilePx - topLeftWx).roundToInt()
                        val drawY = (ty * scaledTilePx - topLeftWy).roundToInt()

                        val exactImg = tileCache[TileKey(tileZoom, wrappedX, ty)]
                        if (exactImg != null) {
                            drawImage(
                                image = exactImg,
                                dstOffset = IntOffset(drawX, drawY),
                                dstSize = IntSize(tilePxInt, tilePxInt)
                            )
                        } else {
                            // Draw cached parent tile quadrant as seamless fallback while loading
                            var drawnFallback = false
                            for (delta in 1..3) {
                                val pz = tileZoom - delta
                                if (pz < 3) break
                                val shift = 1 shl delta
                                val px = wrappedX / shift
                                val py = ty / shift
                                val parentImg = tileCache[TileKey(pz, px, py)]
                                if (parentImg != null) {
                                    val subW = parentImg.width / shift
                                    val subH = parentImg.height / shift
                                    val srcX = (wrappedX % shift) * subW
                                    val srcY = (ty % shift) * subH
                                    drawImage(
                                        image = parentImg,
                                        srcOffset = IntOffset(srcX, srcY),
                                        srcSize = IntSize(subW.coerceAtLeast(1), subH.coerceAtLeast(1)),
                                        dstOffset = IntOffset(drawX, drawY),
                                        dstSize = IntSize(tilePxInt, tilePxInt)
                                    )
                                    drawnFallback = true
                                    break
                                }
                            }
                            if (!drawnFallback && tileZoom < 18) {
                                // Check cached child tiles (when zooming out)
                                val cz = tileZoom + 1
                                val halfDst = (tilePxInt + 1) / 2
                                for (dx in 0..1) {
                                    for (dy in 0..1) {
                                        val childImg = tileCache[TileKey(cz, wrappedX * 2 + dx, ty * 2 + dy)]
                                        if (childImg != null) {
                                            drawImage(
                                                image = childImg,
                                                dstOffset = IntOffset(drawX + dx * halfDst, drawY + dy * halfDst),
                                                dstSize = IntSize(halfDst, halfDst)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Photo / Video Pins
            val pinSizePx = with(density) { 46.dp.toPx() }
            val pinTotalHeightPx = with(density) { 54.dp.toPx() }
            geotagged.forEach { photo ->
                val lat = photo.latitude ?: return@forEach
                val lon = photo.longitude ?: return@forEach
                val (px, py) = latLonToWorldPixel(lat, lon, zoomFloat, tileSizePx)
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
                                animateZoomTo(zoomFloat.coerceAtLeast(14.0), lat, lon)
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
                text = "${geotagged.size} pinned on map • Zoom ${zoomFloat.roundToInt()}",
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
                onClick = { animateZoomTo(zoomFloat + 1.0) },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Zoom In")
            }
            FilledTonalIconButton(
                onClick = { animateZoomTo(zoomFloat - 1.0) },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Zoom Out")
            }
            FilledTonalIconButton(
                onClick = {
                    val lats = geotagged.mapNotNull { it.latitude }
                    val lons = geotagged.mapNotNull { it.longitude }
                    val avgLat = lats.average()
                    val avgLon = lons.average()
                    val span = maxOf(
                        (lats.maxOrNull() ?: avgLat) - (lats.minOrNull() ?: avgLat),
                        (lons.maxOrNull() ?: avgLon) - (lons.minOrNull() ?: avgLon)
                    )
                    val fitZoom = when {
                        span < 0.005 -> 15.0
                        span < 0.02 -> 13.0
                        span < 0.1 -> 11.0
                        span < 0.5 -> 9.0
                        span < 2.0 -> 7.0
                        else -> 5.0
                    }
                    animateZoomTo(fitZoom, avgLat, avgLon)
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
