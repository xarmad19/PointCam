package com.pointcam.core.common

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class CoordinateFormat(val label: String) {
    DECIMAL("Decimal (DD.DDDDDD)"),
    DMS("DMS (D° M' S\")"),
    DDM("DDM (D° M.MMM')")
}

enum class TemperatureUnit(val label: String, val symbol: String) {
    CELSIUS("Celsius (°C)", "°C"),
    FAHRENHEIT("Fahrenheit (°F)", "°F")
}

enum class OutputMode(val label: String) {
    STAMPED_ONLY("Stamped Photograph Only"),
    STAMPED_AND_ORIGINAL("Stamped + Original (Editable)")
}

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

object Formatters {

    fun formatCoordinate(value: Double, isLat: Boolean, format: CoordinateFormat): String {
        val dir = if (isLat) {
            if (value >= 0.0) "N" else "S"
        } else {
            if (value >= 0.0) "E" else "W"
        }
        val absVal = abs(value)
        return when (format) {
            CoordinateFormat.DECIMAL -> String.format(Locale.US, "%.6f° %s", absVal, dir)
            CoordinateFormat.DMS -> {
                val deg = absVal.toInt()
                val minFull = (absVal - deg) * 60.0
                val min = minFull.toInt()
                val sec = (minFull - min) * 60.0
                String.format(Locale.US, "%d°%02d'%05.2f\"%s", deg, min, sec, dir)
            }
            CoordinateFormat.DDM -> {
                val deg = absVal.toInt()
                val min = (absVal - deg) * 60.0
                String.format(Locale.US, "%d°%06.3f'%s", deg, min, dir)
            }
        }
    }

    fun formatCombinedCoordinates(lat: Double, lon: Double, format: CoordinateFormat): String {
        return "${formatCoordinate(lat, true, format)}, ${formatCoordinate(lon, false, format)}"
    }

    fun formatAccuracy(accuracyMeters: Float?): String {
        if (accuracyMeters == null || accuracyMeters <= 0f) return "Accuracy unavailable"
        return "±${accuracyMeters.toInt()} m"
    }

    fun formatTemperature(tempCelsius: Double, unit: TemperatureUnit): String {
        val value = when (unit) {
            TemperatureUnit.CELSIUS -> tempCelsius
            TemperatureUnit.FAHRENHEIT -> (tempCelsius * 9.0 / 5.0) + 32.0
        }
        return String.format(Locale.US, "%.0f%s", value, unit.symbol)
    }

    fun formatWindSpeed(speedMs: Double): String {
        return String.format(Locale.US, "%.1f km/h", speedMs * 3.6)
    }

    fun formatDay(timestampMillis: Long): String {
        return SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(timestampMillis))
    }

    fun formatDate(timestampMillis: Long): String {
        return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(timestampMillis))
    }

    fun formatTime(timestampMillis: Long, use24Hour: Boolean): String {
        val pattern = if (use24Hour) "HH:mm:ss" else "hh:mm:ss a"
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestampMillis))
    }

    fun formatShortTime(timestampMillis: Long, use24Hour: Boolean): String {
        val pattern = if (use24Hour) "HH:mm" else "hh:mm a"
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestampMillis))
    }

    fun bearingToCardinal(bearingDeg: Float): String {
        val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val normalized = ((bearingDeg % 360f) + 360f) % 360f
        return dirs[((normalized + 22.5f) / 45f).toInt() % 8]
    }

    fun formatCompass(bearingDeg: Float?): String {
        if (bearingDeg == null) return "Compass unavailable"
        val normalized = (((bearingDeg % 360f) + 360f) % 360f).toInt()
        return "$normalized° ${bearingToCardinal(bearingDeg)}"
    }
}
