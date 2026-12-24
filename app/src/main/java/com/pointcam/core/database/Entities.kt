package com.pointcam.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject

enum class OverlayField(val label: String, val category: String) {
    DAY("Day", "Date & Time"),
    DATE("Date", "Date & Time"),
    TIME("Time", "Date & Time"),

    AREA("Area", "Location"),
    LOCALITY("Locality", "Location"),
    CITY("City", "Location"),
    DISTRICT("District", "Location"),
    PROVINCE("Province / State", "Location"),
    COUNTRY("Country", "Location"),
    FULL_ADDRESS("Full Address", "Location"),

    LATITUDE("Latitude", "GPS"),
    LONGITUDE("Longitude", "GPS"),
    COMBINED_COORDINATES("Combined Coordinates", "GPS"),
    ACCURACY("Accuracy (m)", "GPS"),
    ALTITUDE("Altitude", "GPS"),

    WEATHER_CONDITION("Weather Condition", "Weather"),
    TEMPERATURE("Temperature", "Weather"),
    FEELS_LIKE("Feels Like", "Weather"),
    HUMIDITY("Humidity", "Weather"),
    WIND_SPEED("Wind Speed", "Weather"),

    USER_NOTE("User Note", "Additional"),
    COMPASS_DIRECTION("Compass Direction", "Additional"),
    BEARING("Bearing", "Additional"),
    MINI_MAP("Mini Location Map", "Additional"),
    CUSTOM_WATERMARK("Custom Watermark", "Additional"),
    COMPANY_NAME_LOGO("Company Name / Logo", "Additional");

    companion object {
        val defaultFieldSet: Set<OverlayField> = setOf(
            MINI_MAP,
            DAY, DATE, TIME,
            WEATHER_CONDITION, TEMPERATURE,
            LOCALITY, CITY,
            COMBINED_COORDINATES,
            USER_NOTE
        )
    }
}

enum class OverlayPosition(val label: String) {
    BOTTOM_LEFT("Bottom Left"),
    BOTTOM_CENTER("Bottom Center"),
    BOTTOM_RIGHT("Bottom Right"),
    TOP_LEFT("Top Left"),
    TOP_CENTER("Top Center"),
    TOP_RIGHT("Top Right")
}

enum class BackgroundStyle(val label: String) {
    DARK("Professional Dark"),
    LIGHT("Clean Light"),
    GLASS("Glass")
}

enum class FontFamilyType(val label: String) {
    SANS_SERIF("Sans Serif"),
    MONOSPACE("Monospace"),
    SERIF("Serif")
}

enum class OverlayAlignment(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

data class OverlayConfig(
    val selectedFields: Set<OverlayField> = OverlayField.defaultFieldSet,
    val backgroundStyle: BackgroundStyle = BackgroundStyle.DARK,
    val backgroundColorHex: Long = 0xFF12151C,
    val textColorHex: Long = 0xFFFFFFFF,
    val transparencyPercent: Int = 72,
    val fontSizeSp: Float = 13f,
    val fontFamily: FontFamilyType = FontFamilyType.SANS_SERIF,
    val textBold: Boolean = false,
    val coordinatesBold: Boolean = true,
    val coordinatesScale: Float = 1.35f,
    val cornerRadiusDp: Float = 16f,
    val paddingDp: Float = 14f,
    val alignment: OverlayAlignment = OverlayAlignment.LEFT,
    val position: OverlayPosition = OverlayPosition.BOTTOM_CENTER,
    val lineSpacingMultiplier: Float = 1.25f,
    val overlayScale: Float = 1.0f,
    val showIcons: Boolean = true,
    val showLogo: Boolean = false,
    val companyName: String = "",
    val customWatermark: String = "PointCam",
    val logoUri: String? = null
) {
    fun toJson(): String {
        val obj = JSONObject()
        val fieldsArr = JSONArray()
        selectedFields.forEach { fieldsArr.put(it.name) }
        obj.put("selectedFields", fieldsArr)
        obj.put("backgroundStyle", backgroundStyle.name)
        obj.put("backgroundColorHex", backgroundColorHex)
        obj.put("textColorHex", textColorHex)
        obj.put("transparencyPercent", transparencyPercent)
        obj.put("fontSizeSp", fontSizeSp.toDouble())
        obj.put("fontFamily", fontFamily.name)
        obj.put("textBold", textBold)
        obj.put("coordinatesBold", coordinatesBold)
        obj.put("coordinatesScale", coordinatesScale.toDouble())
        obj.put("cornerRadiusDp", cornerRadiusDp.toDouble())
        obj.put("paddingDp", paddingDp.toDouble())
        obj.put("alignment", alignment.name)
        obj.put("position", position.name)
        obj.put("lineSpacingMultiplier", lineSpacingMultiplier.toDouble())
        obj.put("overlayScale", overlayScale.toDouble())
        obj.put("showIcons", showIcons)
        obj.put("showLogo", showLogo)
        obj.put("companyName", companyName)
        obj.put("customWatermark", customWatermark)
        if (logoUri != null) obj.put("logoUri", logoUri)
        return obj.toString()
    }

    companion object {
        fun fromJson(json: String?): OverlayConfig {
            if (json.isNullOrBlank()) return OverlayConfig()
            return try {
                val obj = JSONObject(json)
                val fields = mutableSetOf<OverlayField>()
                val arr = obj.optJSONArray("selectedFields")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        runCatching { OverlayField.valueOf(arr.getString(i)) }
                            .getOrNull()?.let { fields.add(it) }
                    }
                }
                OverlayConfig(
                    selectedFields = if (fields.isEmpty()) OverlayField.defaultFieldSet else fields,
                    backgroundStyle = runCatching {
                        BackgroundStyle.valueOf(obj.optString("backgroundStyle", BackgroundStyle.DARK.name))
                    }.getOrDefault(BackgroundStyle.DARK),
                    backgroundColorHex = obj.optLong("backgroundColorHex", 0xFF12151C),
                    textColorHex = obj.optLong("textColorHex", 0xFFFFFFFF),
                    transparencyPercent = obj.optInt("transparencyPercent", 72).coerceIn(0, 100),
                    fontSizeSp = obj.optDouble("fontSizeSp", 13.0).toFloat(),
                    fontFamily = runCatching {
                        FontFamilyType.valueOf(obj.optString("fontFamily", FontFamilyType.SANS_SERIF.name))
                    }.getOrDefault(FontFamilyType.SANS_SERIF),
                    textBold = obj.optBoolean("textBold", false),
                    coordinatesBold = obj.optBoolean("coordinatesBold", true),
                    coordinatesScale = obj.optDouble("coordinatesScale", 1.35).toFloat().coerceIn(0.8f, 1.8f),
                    cornerRadiusDp = obj.optDouble("cornerRadiusDp", 16.0).toFloat(),
                    paddingDp = obj.optDouble("paddingDp", 14.0).toFloat(),
                    alignment = runCatching {
                        OverlayAlignment.valueOf(obj.optString("alignment", OverlayAlignment.LEFT.name))
                    }.getOrDefault(OverlayAlignment.LEFT),
                    position = runCatching {
                        OverlayPosition.valueOf(obj.optString("position", OverlayPosition.BOTTOM_CENTER.name))
                    }.getOrDefault(OverlayPosition.BOTTOM_CENTER),
                    lineSpacingMultiplier = obj.optDouble("lineSpacingMultiplier", 1.25).toFloat(),
                    overlayScale = obj.optDouble("overlayScale", 1.0).toFloat().coerceIn(0.6f, 1.5f),
                    showIcons = obj.optBoolean("showIcons", true),
                    showLogo = obj.optBoolean("showLogo", false),
                    companyName = obj.optString("companyName", ""),
                    customWatermark = obj.optString("customWatermark", "PointCam"),
                    logoUri = if (obj.has("logoUri")) obj.optString("logoUri") else null
                )
            } catch (_: Exception) {
                OverlayConfig()
            }
        }
    }
}

@Entity(tableName = "photos")
data class PhotoEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val imageUri: String,
    val originalImageUri: String? = null,
    val captureTimestamp: Long,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracy: Float? = null,
    val altitude: Double? = null,
    val speed: Float? = null,
    val bearing: Float? = null,
    val compassBearing: Float? = null,
    val locationProvider: String? = null,
    val locationTimestamp: Long? = null,
    val area: String? = null,
    val locality: String? = null,
    val city: String? = null,
    val district: String? = null,
    val province: String? = null,
    val country: String? = null,
    val fullAddress: String? = null,
    val weatherCondition: String? = null,
    val temperatureCelsius: Double? = null,
    val feelsLikeCelsius: Double? = null,
    val humidity: Int? = null,
    val windSpeedMs: Double? = null,
    val weatherObservationTime: Long? = null,
    val weatherIsCached: Boolean = false,
    val note: String? = null,
    val overlayTemplateId: Long? = null,
    val overlayTemplateName: String? = null,
    val overlayConfigJson: String? = null,
    val mediaType: String = "PHOTO"
)

@Entity(tableName = "overlay_templates")
data class OverlayTemplateEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val isBuiltIn: Boolean = false,
    val configJson: String,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toConfig(): OverlayConfig = OverlayConfig.fromJson(configJson)
}

@Entity(tableName = "note_presets")
data class NotePresetEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val noteText: String,
    val createdTimestamp: Long = System.currentTimeMillis()
)
