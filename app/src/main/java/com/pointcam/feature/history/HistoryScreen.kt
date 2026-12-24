package com.pointcam.feature.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.pointcam.app.PointCamApplication
import com.pointcam.core.common.Formatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class HistoryFilterMode(val label: String) {
    ALL("All"),
    DATE("Date"),
    MONTH("Month"),
    LOCALITY("Locality"),
    CITY("City"),
    NOTE("Note"),
    TEMPLATE("Template")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onOpenPhoto: (Long) -> Unit
) {
    val container = (LocalContext.current.applicationContext as PointCamApplication).container
    val photos by container.database.photoDao().observeAll()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var filterMode by remember { mutableStateOf(HistoryFilterMode.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var showMapView by remember { mutableStateOf(false) }

    val filteredPhotos = remember(photos, filterMode, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.getDefault())
        if (q.isBlank()) return@remember photos
        photos.filter { photo ->
            val dateStr = Formatters.formatDate(photo.captureTimestamp).lowercase(Locale.getDefault())
            val monthStr = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
                .format(Date(photo.captureTimestamp)).lowercase(Locale.getDefault())
            when (filterMode) {
                HistoryFilterMode.ALL -> listOfNotNull(
                    dateStr, monthStr, photo.locality, photo.city, photo.area,
                    photo.note, photo.overlayTemplateName, photo.fullAddress
                ).any { it.lowercase(Locale.getDefault()).contains(q) }
                HistoryFilterMode.DATE -> dateStr.contains(q)
                HistoryFilterMode.MONTH -> monthStr.contains(q)
                HistoryFilterMode.LOCALITY -> (photo.locality ?: photo.area ?: "").lowercase(Locale.getDefault()).contains(q)
                HistoryFilterMode.CITY -> (photo.city ?: "").lowercase(Locale.getDefault()).contains(q)
                HistoryFilterMode.NOTE -> (photo.note ?: "").lowercase(Locale.getDefault()).contains(q)
                HistoryFilterMode.TEMPLATE -> (photo.overlayTemplateName ?: "").lowercase(Locale.getDefault()).contains(q)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (showMapView) "Photo Map" else "Photo History") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = { showMapView = !showMapView },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (showMapView) Icons.Rounded.GridView else Icons.Rounded.Map,
                            contentDescription = if (showMapView) "Grid View" else "Map View",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = if (showMapView) "Grid" else "Map",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search by ${filterMode.label.lowercase()}…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HistoryFilterMode.entries.forEach { mode ->
                    FilterChip(
                        selected = filterMode == mode,
                        onClick = { filterMode = mode },
                        label = { Text(mode.label) }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            if (showMapView) {
                HistoryMapView(
                    photos = filteredPhotos,
                    miniMapRenderer = container.miniMapRenderer,
                    onOpenPhoto = onOpenPhoto,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (filteredPhotos.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (photos.isEmpty()) "No captured photos yet." else "No photos match this filter.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 116.dp),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredPhotos, key = { it.id }) { photo ->
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { onOpenPhoto(photo.id) }
                        ) {
                            AsyncImage(
                                model = photo.imageUri,
                                contentDescription = photo.note ?: "Captured media",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (photo.mediaType == "VIDEO") {
                                Icon(
                                    imageVector = Icons.Rounded.Videocam,
                                    contentDescription = "Video",
                                    tint = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(22.dp)
                                        .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                        .padding(3.dp)
                                )
                            }
                            val caption = photo.locality ?: photo.city ?: Formatters.formatDate(photo.captureTimestamp)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = caption,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
