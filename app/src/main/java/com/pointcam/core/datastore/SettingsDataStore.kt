package com.pointcam.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pointcam.core.common.AppThemeMode
import com.pointcam.core.common.CoordinateFormat
import com.pointcam.core.common.OutputMode
import com.pointcam.core.common.TemperatureUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "pointcam_settings")

enum class CameraAspectRatio(val label: String) {
    RATIO_4_3("4:3"),
    RATIO_16_9("16:9")
}

enum class FlashPreference(val label: String) {
    AUTO("Auto"),
    ON("On"),
    OFF("Off")
}

enum class ResolutionPreference(val label: String) {
    MAX("Maximum"),
    HIGH("High (12 MP)"),
    BALANCED("Balanced (8 MP)")
}

enum class WeatherProviderType(val label: String) {
    OPEN_METEO("Open-Meteo (No Key Required)"),
    OPEN_WEATHER("OpenWeatherMap (API Key)")
}

data class UserSettings(
    // Camera
    val defaultCameraId: String = "",
    val aspectRatio: CameraAspectRatio = CameraAspectRatio.RATIO_16_9,
    val flashPreference: FlashPreference = FlashPreference.AUTO,
    val gridLinesEnabled: Boolean = false,
    val volumeButtonShutter: Boolean = true,
    val defaultZoomRatio: Float = 1.0f,
    val timerSeconds: Int = 0,
    val resolutionPreference: ResolutionPreference = ResolutionPreference.MAX,

    // Overlay
    val activeTemplateId: Long = 1L,
    val showLiveOverlayPreview: Boolean = true,
    val use24HourTime: Boolean = true,
    val showCreditFooter: Boolean = true,

    // Location
    val showGpsAccuracy: Boolean = true,
    val coordinateFormat: CoordinateFormat = CoordinateFormat.DECIMAL,
    val showAltitude: Boolean = true,
    val showCompass: Boolean = true,
    val locationIntervalMs: Long = 3000L,

    // Weather
    val weatherEnabled: Boolean = true,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val weatherProvider: WeatherProviderType = WeatherProviderType.OPEN_METEO,
    val customWeatherApiKey: String = "",

    // Notes
    val activeNote: String = "",
    val defaultNote: String = "",

    // Storage
    val outputMode: OutputMode = OutputMode.STAMPED_ONLY,
    val jpegQuality: Int = 95,
    val preferHeic: Boolean = false,
    val storageSubfolder: String = "GPS Camera",

    // Appearance
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,

    // Video
    val recordAudio: Boolean = true,

    // Updates
    val autoCheckUpdates: Boolean = true,
    val lastUpdateCheckMillis: Long = 0L
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val DEFAULT_CAMERA_ID = stringPreferencesKey("default_camera_id")
        val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        val FLASH_PREF = stringPreferencesKey("flash_pref")
        val GRID_LINES = booleanPreferencesKey("grid_lines")
        val VOLUME_SHUTTER = booleanPreferencesKey("volume_shutter")
        val DEFAULT_ZOOM = floatPreferencesKey("default_zoom")
        val TIMER_SECONDS = intPreferencesKey("timer_seconds")
        val RESOLUTION_PREF = stringPreferencesKey("resolution_pref")

        val ACTIVE_TEMPLATE_ID = longPreferencesKey("active_template_id")
        val LIVE_OVERLAY_PREVIEW = booleanPreferencesKey("live_overlay_preview")
        val USE_24_HOUR = booleanPreferencesKey("use_24_hour")
        val SHOW_CREDIT_FOOTER = booleanPreferencesKey("show_credit_footer")

        val SHOW_GPS_ACCURACY = booleanPreferencesKey("show_gps_accuracy")
        val COORDINATE_FORMAT = stringPreferencesKey("coordinate_format")
        val SHOW_ALTITUDE = booleanPreferencesKey("show_altitude")
        val SHOW_COMPASS = booleanPreferencesKey("show_compass")
        val LOCATION_INTERVAL_MS = longPreferencesKey("location_interval_ms")

        val WEATHER_ENABLED = booleanPreferencesKey("weather_enabled")
        val TEMPERATURE_UNIT = stringPreferencesKey("temperature_unit")
        val WEATHER_PROVIDER = stringPreferencesKey("weather_provider")
        val CUSTOM_WEATHER_API_KEY = stringPreferencesKey("custom_weather_api_key")

        val ACTIVE_NOTE = stringPreferencesKey("active_note")
        val DEFAULT_NOTE = stringPreferencesKey("default_note")

        val OUTPUT_MODE = stringPreferencesKey("output_mode")
        val JPEG_QUALITY = intPreferencesKey("jpeg_quality")
        val PREFER_HEIC = booleanPreferencesKey("prefer_heic")
        val STORAGE_SUBFOLDER = stringPreferencesKey("storage_subfolder")

        val THEME_MODE = stringPreferencesKey("theme_mode")
        val RECORD_AUDIO = booleanPreferencesKey("record_audio")

        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val LAST_UPDATE_CHECK_MILLIS = longPreferencesKey("last_update_check_millis")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            defaultCameraId = prefs[Keys.DEFAULT_CAMERA_ID] ?: "",
            aspectRatio = enumOrDefault(prefs[Keys.ASPECT_RATIO], CameraAspectRatio.RATIO_16_9),
            flashPreference = enumOrDefault(prefs[Keys.FLASH_PREF], FlashPreference.AUTO),
            gridLinesEnabled = prefs[Keys.GRID_LINES] ?: false,
            volumeButtonShutter = prefs[Keys.VOLUME_SHUTTER] ?: true,
            defaultZoomRatio = prefs[Keys.DEFAULT_ZOOM] ?: 1.0f,
            timerSeconds = prefs[Keys.TIMER_SECONDS] ?: 0,
            resolutionPreference = enumOrDefault(prefs[Keys.RESOLUTION_PREF], ResolutionPreference.MAX),

            activeTemplateId = prefs[Keys.ACTIVE_TEMPLATE_ID] ?: 1L,
            showLiveOverlayPreview = prefs[Keys.LIVE_OVERLAY_PREVIEW] ?: true,
            use24HourTime = prefs[Keys.USE_24_HOUR] ?: true,
            showCreditFooter = prefs[Keys.SHOW_CREDIT_FOOTER] ?: true,

            showGpsAccuracy = prefs[Keys.SHOW_GPS_ACCURACY] ?: true,
            coordinateFormat = enumOrDefault(prefs[Keys.COORDINATE_FORMAT], CoordinateFormat.DECIMAL),
            showAltitude = prefs[Keys.SHOW_ALTITUDE] ?: true,
            showCompass = prefs[Keys.SHOW_COMPASS] ?: true,
            locationIntervalMs = prefs[Keys.LOCATION_INTERVAL_MS] ?: 3000L,

            weatherEnabled = prefs[Keys.WEATHER_ENABLED] ?: true,
            temperatureUnit = enumOrDefault(prefs[Keys.TEMPERATURE_UNIT], TemperatureUnit.CELSIUS),
            weatherProvider = enumOrDefault(prefs[Keys.WEATHER_PROVIDER], WeatherProviderType.OPEN_METEO),
            customWeatherApiKey = prefs[Keys.CUSTOM_WEATHER_API_KEY] ?: "",

            activeNote = prefs[Keys.ACTIVE_NOTE] ?: "",
            defaultNote = prefs[Keys.DEFAULT_NOTE] ?: "",

            outputMode = enumOrDefault(prefs[Keys.OUTPUT_MODE], OutputMode.STAMPED_ONLY),
            jpegQuality = (prefs[Keys.JPEG_QUALITY] ?: 95).coerceIn(50, 100),
            preferHeic = prefs[Keys.PREFER_HEIC] ?: false,
            storageSubfolder = prefs[Keys.STORAGE_SUBFOLDER] ?: "GPS Camera",

            themeMode = enumOrDefault(prefs[Keys.THEME_MODE], AppThemeMode.SYSTEM),
            recordAudio = prefs[Keys.RECORD_AUDIO] ?: true,

            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            lastUpdateCheckMillis = prefs[Keys.LAST_UPDATE_CHECK_MILLIS] ?: 0L
        )
    }

    suspend fun updateDefaultCameraId(id: String) = edit { it[Keys.DEFAULT_CAMERA_ID] = id }
    suspend fun updateAspectRatio(ratio: CameraAspectRatio) = edit { it[Keys.ASPECT_RATIO] = ratio.name }
    suspend fun updateFlashPreference(flash: FlashPreference) = edit { it[Keys.FLASH_PREF] = flash.name }
    suspend fun updateGridLines(enabled: Boolean) = edit { it[Keys.GRID_LINES] = enabled }
    suspend fun updateVolumeShutter(enabled: Boolean) = edit { it[Keys.VOLUME_SHUTTER] = enabled }
    suspend fun updateDefaultZoom(zoom: Float) = edit { it[Keys.DEFAULT_ZOOM] = zoom }
    suspend fun updateTimerSeconds(seconds: Int) = edit { it[Keys.TIMER_SECONDS] = seconds }
    suspend fun updateResolutionPreference(pref: ResolutionPreference) = edit { it[Keys.RESOLUTION_PREF] = pref.name }

    suspend fun updateActiveTemplateId(id: Long) = edit { it[Keys.ACTIVE_TEMPLATE_ID] = id }
    suspend fun updateLiveOverlayPreview(enabled: Boolean) = edit { it[Keys.LIVE_OVERLAY_PREVIEW] = enabled }
    suspend fun updateUse24HourTime(use24: Boolean) = edit { it[Keys.USE_24_HOUR] = use24 }
    suspend fun updateShowCreditFooter(enabled: Boolean) = edit { it[Keys.SHOW_CREDIT_FOOTER] = enabled }

    suspend fun updateShowGpsAccuracy(show: Boolean) = edit { it[Keys.SHOW_GPS_ACCURACY] = show }
    suspend fun updateCoordinateFormat(format: CoordinateFormat) = edit { it[Keys.COORDINATE_FORMAT] = format.name }
    suspend fun updateShowAltitude(show: Boolean) = edit { it[Keys.SHOW_ALTITUDE] = show }
    suspend fun updateShowCompass(show: Boolean) = edit { it[Keys.SHOW_COMPASS] = show }
    suspend fun updateLocationIntervalMs(ms: Long) = edit { it[Keys.LOCATION_INTERVAL_MS] = ms }

    suspend fun updateWeatherEnabled(enabled: Boolean) = edit { it[Keys.WEATHER_ENABLED] = enabled }
    suspend fun updateTemperatureUnit(unit: TemperatureUnit) = edit { it[Keys.TEMPERATURE_UNIT] = unit.name }
    suspend fun updateWeatherProvider(provider: WeatherProviderType) = edit { it[Keys.WEATHER_PROVIDER] = provider.name }
    suspend fun updateCustomWeatherApiKey(key: String) = edit { it[Keys.CUSTOM_WEATHER_API_KEY] = key }

    suspend fun updateActiveNote(note: String) = edit { it[Keys.ACTIVE_NOTE] = note }
    suspend fun updateDefaultNote(note: String) = edit { it[Keys.DEFAULT_NOTE] = note }

    suspend fun updateOutputMode(mode: OutputMode) = edit { it[Keys.OUTPUT_MODE] = mode.name }
    suspend fun updateJpegQuality(quality: Int) = edit { it[Keys.JPEG_QUALITY] = quality.coerceIn(50, 100) }
    suspend fun updatePreferHeic(prefer: Boolean) = edit { it[Keys.PREFER_HEIC] = prefer }
    suspend fun updateStorageSubfolder(folder: String) = edit { it[Keys.STORAGE_SUBFOLDER] = folder }

    suspend fun updateThemeMode(mode: AppThemeMode) = edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun updateRecordAudio(enabled: Boolean) = edit { it[Keys.RECORD_AUDIO] = enabled }

    suspend fun updateAutoCheckUpdates(enabled: Boolean) = edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    suspend fun updateLastUpdateCheckMillis(ts: Long) = edit { it[Keys.LAST_UPDATE_CHECK_MILLIS] = ts }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        context.dataStore.edit(block)
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T {
        if (name == null) return default
        return runCatching { enumValueOf<T>(name) }.getOrDefault(default)
    }
}
