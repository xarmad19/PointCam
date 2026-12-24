package com.pointcam.feature.weather

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.pointcam.BuildConfig
import com.pointcam.core.datastore.WeatherProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class WeatherSnapshot(
    val condition: String? = null,
    val temperatureCelsius: Double? = null,
    val feelsLikeCelsius: Double? = null,
    val humidityPercent: Int? = null,
    val windSpeedMs: Double? = null,
    val observationTimeMillis: Long? = null,
    val isCached: Boolean = false,
    val isAvailable: Boolean = false,
    val errorMessage: String? = null
)

interface WeatherProvider {
    suspend fun fetchWeather(lat: Double, lon: Double): WeatherSnapshot?
}

class OpenMeteoWeatherProvider : WeatherProvider {
    override suspend fun fetchWeather(lat: Double, lon: Double): WeatherSnapshot? = withContext(Dispatchers.IO) {
        try {
            val urlStr = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m" +
                "&wind_speed_unit=ms"
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "PointCamAndroid/2.1")
            }
            if (conn.responseCode != 200) return@withContext null
            val jsonText = conn.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(jsonText)
            val current = root.optJSONObject("current") ?: return@withContext null
            val temp = current.optDouble("temperature_2m", Double.NaN)
            val feels = current.optDouble("apparent_temperature", Double.NaN)
            val humidity = current.optInt("relative_humidity_2m", -1)
            val wind = current.optDouble("wind_speed_10m", Double.NaN)
            val code = current.optInt("weather_code", -1)

            WeatherSnapshot(
                condition = weatherCodeToLabel(code),
                temperatureCelsius = if (temp.isNaN()) null else temp,
                feelsLikeCelsius = if (feels.isNaN()) null else feels,
                humidityPercent = if (humidity < 0) null else humidity,
                windSpeedMs = if (wind.isNaN()) null else wind,
                observationTimeMillis = System.currentTimeMillis(),
                isCached = false,
                isAvailable = true
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun weatherCodeToLabel(code: Int): String = when (code) {
        0 -> "Clear Sky"
        1, 2 -> "Partly Cloudy"
        3 -> "Overcast"
        45, 48 -> "Fog"
        51, 53, 55 -> "Drizzle"
        61, 63, 65 -> "Rain"
        66, 67 -> "Freezing Rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Rain Showers"
        85, 86 -> "Snow Showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Fair"
    }
}

class OpenWeatherMapProvider(private val apiKey: String) : WeatherProvider {
    override suspend fun fetchWeather(lat: Double, lon: Double): WeatherSnapshot? = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext null
        try {
            val urlStr = "https://api.openweathermap.org/data/2.5/weather?lat=$lat&lon=$lon&units=metric&appid=$apiKey"
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
            }
            if (conn.responseCode != 200) return@withContext null
            val jsonText = conn.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(jsonText)
            val main = root.optJSONObject("main")
            val wind = root.optJSONObject("wind")
            val weatherArr = root.optJSONArray("weather")
            val condition = weatherArr?.optJSONObject(0)?.optString("main")?.takeIf { it.isNotBlank() }

            val temp = main?.optDouble("temp", Double.NaN) ?: Double.NaN
            val feels = main?.optDouble("feels_like", Double.NaN) ?: Double.NaN
            val humidity = main?.optInt("humidity", -1) ?: -1
            val windSpeed = wind?.optDouble("speed", Double.NaN) ?: Double.NaN

            WeatherSnapshot(
                condition = condition,
                temperatureCelsius = if (temp.isNaN()) null else temp,
                feelsLikeCelsius = if (feels.isNaN()) null else feels,
                humidityPercent = if (humidity < 0) null else humidity,
                windSpeedMs = if (windSpeed.isNaN()) null else windSpeed,
                observationTimeMillis = System.currentTimeMillis(),
                isCached = false,
                isAvailable = true
            )
        } catch (_: Exception) {
            null
        }
    }
}

class WeatherRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("pointcam_weather_cache", Context.MODE_PRIVATE)
    private val _weatherState = MutableStateFlow(loadCachedWeather() ?: WeatherSnapshot())
    val weatherState: StateFlow<WeatherSnapshot> = _weatherState.asStateFlow()

    private var lastFetchTimeMillis: Long = 0L

    suspend fun refreshWeatherIfNeeded(
        lat: Double,
        lon: Double,
        providerType: WeatherProviderType,
        customApiKey: String,
        force: Boolean = false
    ): WeatherSnapshot {
        val now = System.currentTimeMillis()
        if (!force && now - lastFetchTimeMillis < 10 * 60 * 1000L && _weatherState.value.isAvailable && !_weatherState.value.isCached) {
            return _weatherState.value
        }

        if (!isNetworkAvailable()) {
            val cached = loadCachedWeather()?.copy(
                isCached = true,
                errorMessage = "Offline — showing cached weather"
            ) ?: WeatherSnapshot(isAvailable = false, errorMessage = "Offline")
            _weatherState.value = cached
            return cached
        }

        val effectiveKey = customApiKey.ifBlank { BuildConfig.OPENWEATHER_API_KEY }
        val provider: WeatherProvider = when (providerType) {
            WeatherProviderType.OPEN_METEO -> OpenMeteoWeatherProvider()
            WeatherProviderType.OPEN_WEATHER -> {
                if (effectiveKey.isNotBlank()) OpenWeatherMapProvider(effectiveKey)
                else OpenMeteoWeatherProvider()
            }
        }

        val fetched = provider.fetchWeather(lat, lon)
        if (fetched != null && fetched.isAvailable) {
            lastFetchTimeMillis = now
            saveCachedWeather(fetched)
            _weatherState.value = fetched
            return fetched
        }

        val fallback = loadCachedWeather()?.copy(isCached = true) ?: WeatherSnapshot(isAvailable = false)
        _weatherState.value = fallback
        return fallback
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun saveCachedWeather(snapshot: WeatherSnapshot) {
        val obj = JSONObject().apply {
            put("condition", snapshot.condition ?: "")
            put("temp", snapshot.temperatureCelsius ?: Double.NaN)
            put("feelsLike", snapshot.feelsLikeCelsius ?: Double.NaN)
            put("humidity", snapshot.humidityPercent ?: -1)
            put("wind", snapshot.windSpeedMs ?: Double.NaN)
            put("obsTime", snapshot.observationTimeMillis ?: System.currentTimeMillis())
        }
        prefs.edit().putString("latest_weather", obj.toString()).apply()
    }

    private fun loadCachedWeather(): WeatherSnapshot? {
        val raw = prefs.getString("latest_weather", null) ?: return null
        return try {
            val obj = JSONObject(raw)
            val obs = obj.optLong("obsTime", 0L)
            if (obs <= 0L || System.currentTimeMillis() - obs > 86_400_000L) return null
            val temp = obj.optDouble("temp", Double.NaN)
            val feels = obj.optDouble("feelsLike", Double.NaN)
            val hum = obj.optInt("humidity", -1)
            val wind = obj.optDouble("wind", Double.NaN)
            val cond = obj.optString("condition").takeIf { it.isNotBlank() }
            WeatherSnapshot(
                condition = cond,
                temperatureCelsius = if (temp.isNaN()) null else temp,
                feelsLikeCelsius = if (feels.isNaN()) null else feels,
                humidityPercent = if (hum < 0) null else hum,
                windSpeedMs = if (wind.isNaN()) null else wind,
                observationTimeMillis = obs,
                isCached = true,
                isAvailable = true
            )
        } catch (_: Exception) {
            null
        }
    }
}
