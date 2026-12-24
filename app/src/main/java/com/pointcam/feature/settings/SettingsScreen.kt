package com.pointcam.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
    onBack: () -> Unit,
    onOpenOverlayCustomization: () -> Unit,
    onOpenNotes: () -> Unit
) {
    val container = (LocalContext.current.applicationContext as PointCamApplication).container
    val settings by container.settingsDataStore.settingsFlow
        .collectAsStateWithLifecycle(initialValue = UserSettings())
    val updateStatus by container.appUpdater.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var apiKeyDraft by remember(settings.customWeatherApiKey) {
        mutableStateOf(settings.customWeatherApiKey)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Check for Updates (GitHub)
            item {
                SettingsSectionCard(title = "Check for Updates") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "PointCam v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                "GitHub: ${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (settings.lastUpdateCheckMillis > 0L) {
                                Text(
                                    "Last checked: ${Formatters.formatDate(settings.lastUpdateCheckMillis)} ${Formatters.formatShortTime(settings.lastUpdateCheckMillis, settings.use24HourTime)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    SettingsSwitchRow(
                        title = "Notify on new GitHub releases",
                        checked = settings.autoCheckUpdates,
                        onCheckedChange = { enabled ->
                            scope.launch { container.settingsDataStore.updateAutoCheckUpdates(enabled) }
                        }
                    )

                    when (val st = updateStatus) {
                        is UpdateStatus.Idle -> Unit
                        is UpdateStatus.Checking -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("Checking GitHub releases…", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        is UpdateStatus.UpToDate -> {
                            Text(
                                "You're up to date (v${st.currentVersion}).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        is UpdateStatus.UpdateAvailable -> {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        "New version available: v${st.release.version}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        st.release.releaseNotes,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Button(
                                        onClick = {
                                            scope.launch { container.appUpdater.downloadAndInstall(st.release) }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(8.dp))
                                        Text("Download & Install Update")
                                    }
                                }
                            }
                        }
                        is UpdateStatus.Downloading -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "Downloading v${st.release.version}… ${st.progressPercent}%",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                LinearProgressIndicator(
                                    progress = { st.progressPercent / 100f },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        is UpdateStatus.ReadyToInstall -> {
                            Button(
                                onClick = { container.appUpdater.installApk(st.apkFile) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Install v${st.release.version} APK")
                            }
                        }
                        is UpdateStatus.Error -> {
                            Text(
                                st.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    OutlinedButton(
                        enabled = updateStatus !is UpdateStatus.Checking && updateStatus !is UpdateStatus.Downloading,
                        onClick = {
                            scope.launch { container.appUpdater.checkForUpdates() }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Check for Updates")
                    }
                }
            }

            // Overlay & Notes
            item {
                SettingsSectionCard(title = "Overlay & Notes") {
                    SettingsActionRow("Overlay Studio (Fields, Style, Map)", onOpenOverlayCustomization)
                    SettingsActionRow("Field Notes & Presets", onOpenNotes)
                    SettingsSwitchRow(
                        title = "Live Overlay Preview",
                        checked = settings.showLiveOverlayPreview,
                        onCheckedChange = { scope.launch { container.settingsDataStore.updateLiveOverlayPreview(it) } }
                    )
                    SettingsSwitchRow(
                        title = "24-Hour Time",
                        checked = settings.use24HourTime,
                        onCheckedChange = { scope.launch { container.settingsDataStore.updateUse24HourTime(it) } }
                    )
                }
            }

            // Camera & Video
            item {
                SettingsSectionCard(title = "Camera & Video") {
                    Text("Aspect Ratio", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CameraAspectRatio.entries.forEach { ratio ->
                            FilterChip(
                                selected = settings.aspectRatio == ratio,
                                onClick = { scope.launch { container.settingsDataStore.updateAspectRatio(ratio) } },
                                label = { Text(ratio.label) }
                            )
                        }
                    }

                    Text("Photo Resolution", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ResolutionPreference.entries.forEach { res ->
                            FilterChip(
                                selected = settings.resolutionPreference == res,
                                onClick = { scope.launch { container.settingsDataStore.updateResolutionPreference(res) } },
                                label = { Text(res.label) }
                            )
                        }
                    }

                    SettingsSwitchRow(
                        title = "Volume Button Shutter",
                        checked = settings.volumeButtonShutter,
                        onCheckedChange = { scope.launch { container.settingsDataStore.updateVolumeShutter(it) } }
                    )
                    SettingsSwitchRow(
                        title = "Grid Lines (3×3)",
                        checked = settings.gridLinesEnabled,
                        onCheckedChange = { scope.launch { container.settingsDataStore.updateGridLines(it) } }
                    )
                    SettingsSwitchRow(
                        title = "Record Audio in Video Mode",
                        checked = settings.recordAudio,
                        onCheckedChange = { scope.launch { container.settingsDataStore.updateRecordAudio(it) } }
                    )
                }
            }

            // Location
            item {
                SettingsSectionCard(title = "Location & Coordinates") {
                    Text("Coordinate Format", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CoordinateFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = settings.coordinateFormat == fmt,
                                onClick = { scope.launch { container.settingsDataStore.updateCoordinateFormat(fmt) } },
                                label = { Text(fmt.label) }
                            )
                        }
                    }
                    SettingsSwitchRow(
                        title = "Show GPS Accuracy",
                        checked = settings.showGpsAccuracy,
                        onCheckedChange = { scope.launch { container.settingsDataStore.updateShowGpsAccuracy(it) } }
                    )
                    SettingsSwitchRow(
                        title = "Show Altitude",
                        checked = settings.showAltitude,
                        onCheckedChange = { scope.launch { container.settingsDataStore.updateShowAltitude(it) } }
                    )
                    SettingsSwitchRow(
                        title = "Show Compass",
                        checked = settings.showCompass,
                        onCheckedChange = { scope.launch { container.settingsDataStore.updateShowCompass(it) } }
                    )
                }
            }

            // Weather
            item {
                SettingsSectionCard(title = "Weather") {
                    SettingsSwitchRow(
                        title = "Weather Enabled",
                        checked = settings.weatherEnabled,
                        onCheckedChange = { scope.launch { container.settingsDataStore.updateWeatherEnabled(it) } }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TemperatureUnit.entries.forEach { unit ->
                            FilterChip(
                                selected = settings.temperatureUnit == unit,
                                onClick = { scope.launch { container.settingsDataStore.updateTemperatureUnit(unit) } },
                                label = { Text(unit.label) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WeatherProviderType.entries.forEach { prov ->
                            FilterChip(
                                selected = settings.weatherProvider == prov,
                                onClick = { scope.launch { container.settingsDataStore.updateWeatherProvider(prov) } },
                                label = { Text(prov.label) }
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
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Storage
            item {
                SettingsSectionCard(title = "Storage") {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutputMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.outputMode == mode,
                                onClick = { scope.launch { container.settingsDataStore.updateOutputMode(mode) } },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                    Text("JPEG Quality: ${settings.jpegQuality}%", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = settings.jpegQuality.toFloat(),
                        onValueChange = { scope.launch { container.settingsDataStore.updateJpegQuality(it.roundToInt()) } },
                        valueRange = 50f..100f
                    )
                }
            }

            // Appearance
            item {
                SettingsSectionCard(title = "Appearance") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { scope.launch { container.settingsDataStore.updateThemeMode(mode) } },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                }
            }

            // About
            item {
                SettingsSectionCard(title = "About PointCam") {
                    Text(
                        "PointCam — Field GPS & Documentation Camera",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "Developed by Sarmad.Dev • Version ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text("Open", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
    }
}
