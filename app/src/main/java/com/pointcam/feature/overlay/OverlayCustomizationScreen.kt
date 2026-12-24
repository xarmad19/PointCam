package com.pointcam.feature.overlay

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pointcam.app.PointCamApplication
import com.pointcam.core.database.BackgroundStyle
import com.pointcam.core.database.FontFamilyType
import com.pointcam.core.database.OverlayAlignment
import com.pointcam.core.database.OverlayConfig
import com.pointcam.core.database.OverlayField
import com.pointcam.core.database.OverlayPosition
import com.pointcam.core.datastore.UserSettings
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OverlayCustomizationScreen(onBack: () -> Unit) {
    val container = (LocalContext.current.applicationContext as PointCamApplication).container
    val settings by container.settingsDataStore.settingsFlow.collectAsStateWithLifecycle(initialValue = UserSettings())
    val templates by container.database.overlayTemplateDao().observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()

    val activeTemplate = templates.firstOrNull { it.id == settings.activeTemplateId } ?: templates.firstOrNull()
    var config by remember(activeTemplate?.id) {
        mutableStateOf(activeTemplate?.toConfig() ?: OverlayConfig())
    }

    LaunchedEffect(activeTemplate?.id) {
        if (activeTemplate != null) {
            config = activeTemplate.toConfig()
        }
    }

    fun saveConfig(updated: OverlayConfig) {
        config = updated
        val tpl = activeTemplate ?: return
        scope.launch {
            container.database.overlayTemplateDao().update(
                tpl.copy(configJson = updated.toJson(), updatedAt = System.currentTimeMillis())
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Overlay Studio") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.Check, contentDescription = "Done")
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
            item {
                Text("Template", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    templates.forEach { tpl ->
                        FilterChip(
                            selected = tpl.id == activeTemplate?.id,
                            onClick = {
                                scope.launch {
                                    container.settingsDataStore.updateActiveTemplateId(tpl.id)
                                }
                            },
                            label = { Text(tpl.name) }
                        )
                    }
                }
            }

            item {
                Text("Position", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OverlayPosition.entries.forEach { pos ->
                        FilterChip(
                            selected = config.position == pos,
                            onClick = { saveConfig(config.copy(position = pos)) },
                            label = { Text(pos.label) }
                        )
                    }
                }
            }

            item {
                Text("Style & Alignment", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BackgroundStyle.entries.forEach { st ->
                        FilterChip(
                            selected = config.backgroundStyle == st,
                            onClick = { saveConfig(config.copy(backgroundStyle = st)) },
                            label = { Text(st.label) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OverlayAlignment.entries.forEach { al ->
                        FilterChip(
                            selected = config.alignment == al,
                            onClick = { saveConfig(config.copy(alignment = al)) },
                            label = { Text(al.label) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FontFamilyType.entries.forEach { ff ->
                        FilterChip(
                            selected = config.fontFamily == ff,
                            onClick = { saveConfig(config.copy(fontFamily = ff)) },
                            label = { Text(ff.label) }
                        )
                    }
                }
            }

            item {
                Text("Background Opacity: ${config.transparencyPercent}%", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = config.transparencyPercent.toFloat(),
                    onValueChange = { saveConfig(config.copy(transparencyPercent = it.roundToInt())) },
                    valueRange = 0f..100f
                )

                Text("Overlay Scale: ${String.format("%.1fx", config.overlayScale)}", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = config.overlayScale,
                    onValueChange = { saveConfig(config.copy(overlayScale = it)) },
                    valueRange = 0.6f..1.5f
                )

                Text("Overlay Text Size: ${config.fontSizeSp.roundToInt()} sp", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = config.fontSizeSp,
                    onValueChange = { saveConfig(config.copy(fontSizeSp = it)) },
                    valueRange = 9f..20f
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Bold Overlay Text", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = config.textBold,
                        onCheckedChange = { saveConfig(config.copy(textBold = it)) }
                    )
                }

                Spacer(Modifier.height(6.dp))

                Text(
                    "Coordinates Size: ${String.format("%.2fx", config.coordinatesScale)}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = config.coordinatesScale,
                    onValueChange = { saveConfig(config.copy(coordinatesScale = it)) },
                    valueRange = 0.8f..1.8f
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Bold Coordinates", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = config.coordinatesBold,
                        onCheckedChange = { saveConfig(config.copy(coordinatesBold = it)) }
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Show Field Icons")
                    Switch(
                        checked = config.showIcons,
                        onCheckedChange = { saveConfig(config.copy(showIcons = it)) }
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = config.companyName,
                    onValueChange = { saveConfig(config.copy(companyName = it)) },
                    label = { Text("Company / Organization Header") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = config.customWatermark,
                    onValueChange = { saveConfig(config.copy(customWatermark = it)) },
                    label = { Text("Custom Watermark") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                val grouped = OverlayField.entries.groupBy { it.category }
                grouped.forEach { (category, fields) ->
                    Text(
                        text = category,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        fields.forEach { field ->
                            val selected = config.selectedFields.contains(field)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = config.selectedFields.toMutableSet()
                                    if (selected) next.remove(field) else next.add(field)
                                    saveConfig(config.copy(selectedFields = next))
                                },
                                label = { Text(field.label) }
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
