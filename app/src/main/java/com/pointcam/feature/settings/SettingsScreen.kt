package com.pointcam.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BrandingWatermark
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pointcam.BuildConfig
import com.pointcam.app.PointCamApplication
import com.pointcam.core.common.AppThemeMode
import com.pointcam.core.common.CoordinateFormat
import com.pointcam.core.common.Formatters
import com.pointcam.core.common.OutputMode
import com.pointcam.core.common.TemperatureUnit
import com.pointcam.core.datastore.CameraAspectRatio
import com.pointcam.core.datastore.ResolutionPreference
import com.pointcam.core.datastore.UserSettings
import com.pointcam.core.datastore.WeatherProviderType
import com.pointcam.core.update.UpdateStatus
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    autoCheckUpdatesOnOpen: Boolean = false,
    onBack: () -> Unit,
    onOpenOverlayCustomization: () -> Unit,
    onOpenNotes: () -> Unit
) {
    val context = LocalContext.current
    val container = (context.applicationContext as PointCamApplication).container
    val settings by container.settingsDataStore.settingsFlow
        .collectAsStateWithLifecycle(initialValue = UserSettings())
    val updateStatus by container.appUpdater.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    var apiKeyDraft by remember(settings.customWeatherApiKey) {
        mutableStateOf(settings.customWeatherApiKey)
    }

    LaunchedEffect(autoCheckUpdatesOnOpen) {
        if (autoCheckUpdatesOnOpen && updateStatus is UpdateStatus.Idle) {
            container.appUpdater.checkForUpdates()
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                ),
                scrollBehavior = scrollBehavior
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // 1. Software Update Hero Card
            item {
                UpdateHeroCard(
                    settings = settings,
                    updateStatus = updateStatus,
                    onToggleAutoCheck = { enabled ->
                        scope.launch { container.settingsDataStore.updateAutoCheckUpdates(enabled) }
                    },
                    onCheckNow = {
                        scope.launch { container.appUpdater.checkForUpdates() }
                    },
                    onDownloadAndInstall = { release ->
                        scope.launch { container.appUpdater.downloadAndInstall(release) }
                    },
                    onInstallReady = { file ->
                        container.appUpdater.installApk(file)
                    }
                )
            }

            // 2. Overlay & Notes
            item {
                ModernSettingsSection(
                    title = "Overlay & Notes",
                    icon = Icons.Rounded.Layers
                ) {
                    ModernNavRow(
                        icon = Icons.Rounded.Layers,
                        iconTint = Color(0xFF0381FE),
                        title = "Overlay Studio",
                        subtitle = "Fields, style, position & mini-map",
                        onClick = onOpenOverlayCustomization
                    )
                    SettingsRowDivider()
                    ModernNavRow(
                        icon = Icons.Rounded.EditNote,
                        iconTint = Color(0xFF7C4DFF),
                        title = "Field Notes & Presets",
                        subtitle = settings.activeNote.ifBlank { "Quick notes & reusable templates" },
                        onClick = onOpenNotes
                    )
                    SettingsRowDivider()
                    ModernSwitchRow(
                        icon = Icons.Rounded.Visibility,
                        iconTint = Color(0xFF00A878),
                        title = "Live Overlay Preview",
                        subtitle = "Show GPS stamp card live on viewfinder",
                        checked = settings.showLiveOverlayPreview,
                        onCheckedChange = {
                            scope.launch { container.settingsDataStore.updateLiveOverlayPreview(it) }
                        }
                    )
                    SettingsRowDivider()
                    ModernSwitchRow(
                        icon = Icons.Rounded.BrandingWatermark,
                        iconTint = Color(0xFFFF8F00),
                        title = "PointCam Footer Bar",
                        subtitle = "Show \"Captured with PointCam • Developed by Sarmad\"",
                        checked = settings.showCreditFooter,
                        onCheckedChange = {
                            scope.launch { container.settingsDataStore.updateShowCreditFooter(it) }
                        }
                    )
                    SettingsRowDivider()
                    ModernSwitchRow(
                        icon = Icons.Rounded.AccessTime,
                        iconTint = Color(0xFF5C6BC0),
                        title = "24-Hour Time",
                        subtitle = "Format overlay timestamps in 24-hour clock",
                        checked = settings.use24HourTime,
                        onCheckedChange = {
                            scope.launch { container.settingsDataStore.updateUse24HourTime(it) }
                        }
                    )
                }
            }

            // 3. Camera & Video
            item {
                ModernSettingsSection(
                    title = "Camera & Video",
                    icon = Icons.Rounded.CameraAlt
                ) {
                    ModernChipGroupRow(
                        icon = Icons.Rounded.AspectRatio,
                        iconTint = Color(0xFF0381FE),
                        title = "Aspect Ratio",
                        subtitle = "Frame proportions for photo & video"
                    ) {
                        CameraAspectRatio.entries.forEach { ratio ->
                            ModernFilterChip(
                                selected = settings.aspectRatio == ratio,
                                label = ratio.label,
                                onClick = {
                                    scope.launch { container.settingsDataStore.updateAspectRatio(ratio) }
                                }
                            )
                        }
                    }
                    SettingsRowDivider()
                    ModernChipGroupRow(
                        icon = Icons.Rounded.PhotoCamera,
                        iconTint = Color(0xFF00897B),
                        title = "Photo Resolution",
                        subtitle = "Choose quality vs. file size"
                    ) {
                        ResolutionPreference.entries.forEach { res ->
                            ModernFilterChip(
                                selected = settings.resolutionPreference == res,
                                label = res.label,
                                onClick = {
                                    scope.launch { container.settingsDataStore.updateResolutionPreference(res) }
                                }
                            )
                        }
                    }
                    SettingsRowDivider()
                    ModernSwitchRow(
                        icon = Icons.Rounded.VolumeUp,
                        iconTint = Color(0xFF5E35B1),
                        title = "Volume Button Shutter",
                        subtitle = "Capture photos or start video with volume keys",
                        checked = settings.volumeButtonShutter,
                        onCheckedChange = {
                            scope.launch { container.settingsDataStore.updateVolumeShutter(it) }
                        }
                    )
                    SettingsRowDivider()
                    ModernSwitchRow(
                        icon = Icons.Rounded.GridOn,
                        iconTint = Color(0xFF3949AB),
                        title = "Grid Lines (3×3)",
                        subtitle = "Rule-of-thirds alignment guides on preview",
                        checked = settings.gridLinesEnabled,
                        onCheckedChange = {
                            scope.launch { container.settingsDataStore.updateGridLines(it) }
                        }
                    )
                    SettingsRowDivider()
                    ModernSwitchRow(
                        icon = Icons.Rounded.Mic,
                        iconTint = Color(0xFFE53935),
                        title = "Record Audio in Video Mode",
                        subtitle = "Capture microphone audio while filming",
                        checked = settings.recordAudio,
                        onCheckedChange = {
                            scope.launch { container.settingsDataStore.updateRecordAudio(it) }
                        }
                    )
                }
            }

            // 4. Location & Coordinates
            item {
                ModernSettingsSection(
                    title = "Location & Coordinates",
                    icon = Icons.Rounded.MyLocation
                ) {
                    ModernChipGroupRow(
                        icon = Icons.Rounded.MyLocation,
                        iconTint = Color(0xFF00ACC1),
                        title = "Coordinate Format",
                        subtitle = "How latitude & longitude appear on stamps"
                    ) {
                        CoordinateFormat.entries.forEach { fmt ->
                            ModernFilterChip(
                                selected = settings.coordinateFormat == fmt,
                                label = fmt.label,
                                onClick = {
                                    scope.launch { container.settingsDataStore.updateCoordinateFormat(fmt) }
                                }
                            )
                        }
                    }
                    SettingsRowDivider()
                    ModernSwitchRow(
                        icon = Icons.Rounded.GpsFixed,
                        iconTint = Color(0xFF2E7D32),
                        title = "Show GPS Accuracy",
                        subtitle = "Display live precision indicator in meters",
                        checked = settings.showGpsAccuracy,
                        onCheckedChange = {
                            scope.launch { container.settingsDataStore.updateShowGpsAccuracy(it) }
                        }
                    )
                    SettingsRowDivider()
                    ModernSwitchRow(
                        icon = Icons.Rounded.Terrain,
                        iconTint = Color(0xFF6D4C41),
                        title = "Show Altitude",
                        subtitle = "Include elevation above sea level",
                        checked = settings.showAltitude,
                        onCheckedChange = {
                            scope.launch { container.settingsDataStore.updateShowAltitude(it) }
                        }
                    )
                    SettingsRowDivider()
                    ModernSwitchRow(
                        icon = Icons.Rounded.Explore,
                        iconTint = Color(0xFF1E88E5),
                        title = "Show Compass",
                        subtitle = "Include magnetic heading direction",
                        checked = settings.showCompass,
                        onCheckedChange = {
                            scope.launch { container.settingsDataStore.updateShowCompass(it) }
                        }
                    )
                }
            }

            // 5. Weather
            item {
                ModernSettingsSection(
                    title = "Weather",
                    icon = Icons.Rounded.WbSunny
                ) {
                    ModernSwitchRow(
                        icon = Icons.Rounded.WbSunny,
                        iconTint = Color(0xFFFB8C00),
                        title = "Weather Stamp",
                        subtitle = "Fetch local temperature & conditions",
                        checked = settings.weatherEnabled,
                        onCheckedChange = {
                            scope.launch { container.settingsDataStore.updateWeatherEnabled(it) }
                        }
                    )
                    SettingsRowDivider()
                    ModernChipGroupRow(
                        icon = Icons.Rounded.Cloud,
                        iconTint = Color(0xFF039BE5),
                        title = "Temperature Unit",
                        subtitle = "Celsius or Fahrenheit"
                    ) {
                        TemperatureUnit.entries.forEach { unit ->
                            ModernFilterChip(
                                selected = settings.temperatureUnit == unit,
                                label = unit.label,
                                onClick = {
                                    scope.launch { container.settingsDataStore.updateTemperatureUnit(unit) }
                                }
                            )
                        }
                    }
                    SettingsRowDivider()
                    ModernChipGroupRow(
                        icon = Icons.Rounded.Cloud,
                        iconTint = Color(0xFF546E7A),
                        title = "Weather Provider",
                        subtitle = "Choose data source for live weather"
                    ) {
                        WeatherProviderType.entries.forEach { prov ->
                            ModernFilterChip(
                                selected = settings.weatherProvider == prov,
                                label = prov.label,
                                onClick = {
                                    scope.launch { container.settingsDataStore.updateWeatherProvider(prov) }
                                }
                            )
                        }
                    }
                    if (settings.weatherProvider == WeatherProviderType.OPEN_WEATHER) {
                        OutlinedTextField(
                            value = apiKeyDraft,
                            onValueChange = {
                                apiKeyDraft = it
                                scope.launch { container.settingsDataStore.updateCustomWeatherApiKey(it.trim()) }
                            },
                            label = { Text("OpenWeatherMap API Key") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            // 6. Storage & Quality
            item {
                ModernSettingsSection(
                    title = "Storage & Quality",
                    icon = Icons.Rounded.FolderOpen
                ) {
                    ModernChipGroupRow(
                        icon = Icons.Rounded.Save,
                        iconTint = Color(0xFF00897B),
                        title = "Output Mode",
                        subtitle = "Save stamped only or keep clean originals too"
                    ) {
                        OutputMode.entries.forEach { mode ->
                            ModernFilterChip(
                                selected = settings.outputMode == mode,
                                label = mode.label,
                                onClick = {
                                    scope.launch { container.settingsDataStore.updateOutputMode(mode) }
                                }
                            )
                        }
                    }
                    SettingsRowDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconBadge(icon = Icons.Rounded.HighQuality, tint = Color(0xFF0381FE))
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "JPEG Quality",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Higher values preserve finer stamp detail",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "${settings.jpegQuality}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Slider(
                            value = settings.jpegQuality.toFloat(),
                            onValueChange = {
                                scope.launch { container.settingsDataStore.updateJpegQuality(it.roundToInt()) }
                            },
                            valueRange = 50f..100f
                        )
                    }
                }
            }

            // 7. Appearance
            item {
                ModernSettingsSection(
                    title = "Appearance",
                    icon = Icons.Rounded.Palette
                ) {
                    ModernChipGroupRow(
                        icon = Icons.Rounded.Palette,
                        iconTint = Color(0xFF8E24AA),
                        title = "App Theme",
                        subtitle = "Match system or lock light / dark mode"
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            ModernFilterChip(
                                selected = settings.themeMode == mode,
                                label = mode.label,
                                onClick = {
                                    scope.launch { container.settingsDataStore.updateThemeMode(mode) }
                                }
                            )
                        }
                    }
                }
            }

            // 8. About PointCam
            item {
                ModernSettingsSection(
                    title = "About",
                    icon = Icons.Rounded.Info
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "PointCam",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Field GPS & Documentation Camera",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Developed by Sarmad • v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                    SettingsRowDivider()
                    ModernNavRow(
                        icon = Icons.Rounded.Code,
                        iconTint = Color(0xFF455A64),
                        title = "GitHub Repository",
                        subtitle = "${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}",
                        onClick = {
                            val url = "https://github.com/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}"
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        }
                    )
                }
            }

            item { Spacer(Modifier.height(28.dp)) }
        }
    }
}

@Composable
private fun UpdateHeroCard(
    settings: UserSettings,
    updateStatus: UpdateStatus,
    onToggleAutoCheck: (Boolean) -> Unit,
    onCheckNow: () -> Unit,
    onDownloadAndInstall: (com.pointcam.core.update.ReleaseInfo) -> Unit,
    onInstallReady: (java.io.File) -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Check for Updates",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "GitHub • ${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (settings.lastUpdateCheckMillis > 0L) {
                        Text(
                            text = "Last checked ${Formatters.formatDate(settings.lastUpdateCheckMillis)}, ${Formatters.formatShortTime(settings.lastUpdateCheckMillis, settings.use24HourTime)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = updateStatus,
                label = "update_status"
            ) { st ->
                when (st) {
                    is UpdateStatus.Idle -> Unit
                    is UpdateStatus.Checking -> {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = "Checking GitHub releases…",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                    is UpdateStatus.UpToDate -> {
                        Surface(
                            color = Color(0xFF2E7D32).copy(alpha = 0.12f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF2E7D32),
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "You're on the latest version (v${st.currentVersion}).",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFF2E7D32)
                                )
                            }
                        }
                    }
                    is UpdateStatus.UpdateAvailable -> {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.NewReleases,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Update available: v${st.release.version}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Text(
                                    text = st.release.releaseNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                                Button(
                                    onClick = { onDownloadAndInstall(st.release) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        Icons.Rounded.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Download & Install v${st.release.version}")
                                }
                            }
                        }
                    }
                    is UpdateStatus.Downloading -> {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Downloading v${st.release.version}…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "${st.progressPercent}%",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { st.progressPercent / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape)
                                )
                            }
                        }
                    }
                    is UpdateStatus.ReadyToInstall -> {
                        Button(
                            onClick = { onInstallReady(st.apkFile) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Install v${st.release.version} APK")
                        }
                    }
                    is UpdateStatus.Error -> {
                        Surface(
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = st.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconBadge(icon = Icons.Rounded.NotificationsActive, tint = Color(0xFF0381FE))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Notify on new releases",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Alert when updates roll out on GitHub",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = settings.autoCheckUpdates,
                    onCheckedChange = onToggleAutoCheck
                )
            }

            FilledTonalButton(
                enabled = updateStatus !is UpdateStatus.Checking && updateStatus !is UpdateStatus.Downloading,
                onClick = onCheckNow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("Check for Updates")
            }
        }
    }
}

@Composable
private fun ModernSettingsSection(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                content = content
            )
        }
    }
}

@Composable
private fun IconBadge(
    icon: ImageVector,
    tint: Color
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 66.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
    )
}

@Composable
private fun ModernNavRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon = icon, tint = iconTint)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ModernSwitchRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon = icon, tint = iconTint)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ModernChipGroupRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    chips: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon = icon, tint = iconTint)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 50.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            chips()
        }
    }
}

@Composable
private fun ModernFilterChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        label = {
            Text(
                text = label,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    )
}
