package com.pointcam.core.imageprocessing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.pointcam.core.common.CoordinateFormat
import com.pointcam.core.common.Formatters
import com.pointcam.core.common.TemperatureUnit
import com.pointcam.core.database.BackgroundStyle
import com.pointcam.core.database.FontFamilyType
import com.pointcam.core.database.OverlayAlignment
import com.pointcam.core.database.OverlayConfig
import com.pointcam.core.database.OverlayField
import com.pointcam.core.database.OverlayPosition
import com.pointcam.core.location.CompassSnapshot
import com.pointcam.core.location.LocationSnapshot
import com.pointcam.feature.weather.WeatherSnapshot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class OverlayMetadata(
    val captureTimestampMillis: Long,
    val location: LocationSnapshot,
    val compass: CompassSnapshot,
    val weather: WeatherSnapshot,
    val note: String? = null,
    val coordinateFormat: CoordinateFormat = CoordinateFormat.DECIMAL,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val use24HourTime: Boolean = true,
    val showCreditFooter: Boolean = true
)

data class OverlayLine(
    val icon: String,
    val text: String,
    val isHeader: Boolean = false,
    val isProminent: Boolean = false,
    val isCoordinate: Boolean = false
)

object OverlayTextBuilder {

    fun buildLines(config: OverlayConfig, meta: OverlayMetadata): List<OverlayLine> {
        val fields = config.selectedFields
        val lines = mutableListOf<OverlayLine>()
        val prefix = { icon: String -> if (config.showIcons) "$icon " else "" }

        if (fields.contains(OverlayField.COMPANY_NAME_LOGO) && config.companyName.isNotBlank()) {
            lines.add(OverlayLine(prefix("🏢"), config.companyName.trim(), isHeader = true))
        }

        val dtParts = mutableListOf<String>()
        if (fields.contains(OverlayField.DAY)) dtParts.add(Formatters.formatDay(meta.captureTimestampMillis))
        if (fields.contains(OverlayField.DATE)) dtParts.add(Formatters.formatDate(meta.captureTimestampMillis))
        if (fields.contains(OverlayField.TIME)) dtParts.add(Formatters.formatTime(meta.captureTimestampMillis, meta.use24HourTime))
        if (dtParts.isNotEmpty()) {
            lines.add(OverlayLine(prefix("🕒"), dtParts.joinToString(" · ")))
        }

        val addr = meta.location.address
        if (fields.contains(OverlayField.FULL_ADDRESS) && !addr.fullAddress.isNullOrBlank()) {
            lines.add(OverlayLine(prefix("📍"), addr.fullAddress))
        } else {
            val locParts = mutableListOf<String>()
            if (fields.contains(OverlayField.AREA) && !addr.area.isNullOrBlank()) locParts.add(addr.area)
            if (fields.contains(OverlayField.LOCALITY) && !addr.locality.isNullOrBlank() && addr.locality != addr.area) {
                locParts.add(addr.locality)
            }
            if (fields.contains(OverlayField.CITY) && !addr.city.isNullOrBlank() && addr.city != addr.locality) {
                locParts.add(addr.city)
            }
            if (fields.contains(OverlayField.DISTRICT) && !addr.district.isNullOrBlank()) locParts.add(addr.district)
            if (fields.contains(OverlayField.PROVINCE) && !addr.province.isNullOrBlank()) locParts.add(addr.province)
            if (fields.contains(OverlayField.COUNTRY) && !addr.country.isNullOrBlank()) locParts.add(addr.country)
            if (locParts.isNotEmpty()) {
                lines.add(OverlayLine(prefix("📍"), locParts.joinToString(", ")))
            }
        }

        val gpsMetaParts = mutableListOf<String>()
        if (fields.contains(OverlayField.ACCURACY)) {
            val accText = if (meta.location.accuracyMeters != null) {
                val approx = if (meta.location.isApproximateOnly) " (Approx)" else ""
                "Acc: ${Formatters.formatAccuracy(meta.location.accuracyMeters)}$approx"
            } else {
                "GPS unavailable"
            }
            gpsMetaParts.add(accText)
        }
        if (fields.contains(OverlayField.ALTITUDE) && meta.location.altitudeMeters != null) {
            gpsMetaParts.add("Alt: ${meta.location.altitudeMeters.roundToInt()} m")
        }
        if (gpsMetaParts.isNotEmpty()) {
            lines.add(OverlayLine(prefix("🎯"), gpsMetaParts.joinToString(" · ")))
        }

        val compassParts = mutableListOf<String>()
        if (fields.contains(OverlayField.COMPASS_DIRECTION) && meta.compass.isAvailable && meta.compass.bearingDegrees != null) {
            val suffix = if (!meta.compass.isReliable) " (Low cal)" else ""
            compassParts.add("${Formatters.formatCompass(meta.compass.bearingDegrees)}$suffix")
        }
        if (fields.contains(OverlayField.BEARING) && meta.location.bearingDeg != null && meta.location.bearingDeg > 0f) {
            compassParts.add("Track ${meta.location.bearingDeg.roundToInt()}°")
        }
        if (compassParts.isNotEmpty()) {
            lines.add(OverlayLine(prefix("🧭"), compassParts.joinToString(" · ")))
        }

        if (meta.weather.isAvailable) {
            val wParts = mutableListOf<String>()
            if (fields.contains(OverlayField.WEATHER_CONDITION) && !meta.weather.condition.isNullOrBlank()) {
                wParts.add(meta.weather.condition)
            }
            if (fields.contains(OverlayField.TEMPERATURE) && meta.weather.temperatureCelsius != null) {
                wParts.add(Formatters.formatTemperature(meta.weather.temperatureCelsius, meta.temperatureUnit))
            }
            if (fields.contains(OverlayField.FEELS_LIKE) && meta.weather.feelsLikeCelsius != null) {
                wParts.add("Feels ${Formatters.formatTemperature(meta.weather.feelsLikeCelsius, meta.temperatureUnit)}")
            }
            if (fields.contains(OverlayField.HUMIDITY) && meta.weather.humidityPercent != null) {
                wParts.add("Humidity ${meta.weather.humidityPercent}%")
            }
            if (fields.contains(OverlayField.WIND_SPEED) && meta.weather.windSpeedMs != null) {
                wParts.add("Wind ${Formatters.formatWindSpeed(meta.weather.windSpeedMs)}")
            }
            if (wParts.isNotEmpty()) {
                val cachedNote = if (meta.weather.isCached && meta.weather.observationTimeMillis != null) {
                    " (Cached ${Formatters.formatShortTime(meta.weather.observationTimeMillis, meta.use24HourTime)})"
                } else ""
                lines.add(OverlayLine(prefix("☁"), wParts.joinToString(" | ") + cachedNote))
            }
        }

        if (fields.contains(OverlayField.USER_NOTE) && !meta.note.isNullOrBlank()) {
            lines.add(OverlayLine(prefix("📝"), meta.note.trim(), isProminent = true))
        }

        if (meta.location.hasCoordinates) {
            val lat = meta.location.latitude!!
            val lon = meta.location.longitude!!
            if (fields.contains(OverlayField.COMBINED_COORDINATES)) {
                lines.add(
                    OverlayLine(
                        prefix("🌐"),
                        Formatters.formatCombinedCoordinates(lat, lon, meta.coordinateFormat),
                        isCoordinate = true
                    )
                )
            } else {
                val coordParts = mutableListOf<String>()
                if (fields.contains(OverlayField.LATITUDE)) {
                    coordParts.add("Lat ${Formatters.formatCoordinate(lat, true, meta.coordinateFormat)}")
                }
                if (fields.contains(OverlayField.LONGITUDE)) {
                    coordParts.add("Lon ${Formatters.formatCoordinate(lon, false, meta.coordinateFormat)}")
                }
                if (coordParts.isNotEmpty()) {
                    lines.add(OverlayLine(prefix("🌐"), coordParts.joinToString(" · "), isCoordinate = true))
                }
            }
        }

        if (fields.contains(OverlayField.CUSTOM_WATERMARK) && config.customWatermark.isNotBlank()) {
            lines.add(OverlayLine("", config.customWatermark.trim()))
        }

        return lines
    }
}

class OverlayRenderer(private val context: Context) {

    fun renderOverlayOnBitmap(
        sourceBitmap: Bitmap,
        config: OverlayConfig,
        meta: OverlayMetadata,
        miniMapBitmap: Bitmap? = null
    ): Bitmap {
        val output = sourceBitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        drawOverlayOnCanvas(canvas, output.width.toFloat(), output.height.toFloat(), config, meta, miniMapBitmap)
        return output
    }

    fun renderOverlayCardBitmap(
        width: Int,
        height: Int,
        config: OverlayConfig,
        meta: OverlayMetadata,
        miniMapBitmap: Bitmap? = null
    ): Bitmap {
        val output = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        drawOverlayOnCanvas(canvas, output.width.toFloat(), output.height.toFloat(), config, meta, miniMapBitmap)
        return output
    }

    fun drawOverlayOnCanvas(
        canvas: Canvas,
        width: Float,
        height: Float,
        config: OverlayConfig,
        meta: OverlayMetadata,
        miniMapBitmap: Bitmap? = null
    ) {
        val lines = OverlayTextBuilder.buildLines(config, meta)
        if (lines.isEmpty() && miniMapBitmap == null) return

        val baseScale = min(width, height) / 1080f
        val effectiveScale = baseScale * config.overlayScale.coerceIn(0.6f, 1.5f)

        val outerMargin = 28f * baseScale
        val internalPadding = config.paddingDp * 2.2f * effectiveScale
        val cornerRadius = config.cornerRadiusDp * 2.2f * effectiveScale
        val fontSizePx = config.fontSizeSp * 2.35f * effectiveScale

        val typeface = when (config.fontFamily) {
            FontFamilyType.SANS_SERIF -> Typeface.SANS_SERIF
            FontFamilyType.MONOSPACE -> Typeface.MONOSPACE
            FontFamilyType.SERIF -> Typeface.SERIF
        }

        val textColor = config.textColorHex.toInt()
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = textColor
            textSize = fontSizePx
            this.typeface = if (config.textBold) Typeface.create(typeface, Typeface.BOLD) else typeface
            setShadowLayer(2.5f * effectiveScale, 0f, 1.2f * effectiveScale, Color.argb(120, 0, 0, 0))
        }

        val headerPaint = TextPaint(textPaint).apply {
            textSize = fontSizePx * 1.12f
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
        }

        val prominentPaint = TextPaint(textPaint).apply {
            textSize = fontSizePx * 1.15f
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
        }

        val coordScale = config.coordinatesScale.coerceIn(0.8f, 1.8f)
        val coordBasePaint = TextPaint(textPaint).apply {
            textSize = fontSizePx * coordScale
            this.typeface = if (config.coordinatesBold) {
                Typeface.create(typeface, Typeface.BOLD)
            } else {
                Typeface.create(typeface, Typeface.NORMAL)
            }
        }

        val layoutAlign = when (config.alignment) {
            OverlayAlignment.LEFT -> Layout.Alignment.ALIGN_NORMAL
            OverlayAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
            OverlayAlignment.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }

        val showMiniMap = miniMapBitmap != null && config.selectedFields.contains(OverlayField.MINI_MAP)
        val maxCardWidth = width - (outerMargin * 2f)
        val maxMapSize = width * 0.36f
        val mapGap = if (showMiniMap) 18f * effectiveScale else 0f

        fun buildTextLayouts(textWidth: Int): List<StaticLayout> {
            return lines.map { line ->
                val fullText = "${line.icon}${line.text}"
                val p = when {
                    line.isCoordinate -> {
                        val cp = TextPaint(coordBasePaint)
                        val targetW = textWidth * 0.96f
                        val measured = cp.measureText(fullText)
                        if (measured > 0f) {
                            if (measured > targetW) {
                                // Keep coordinates on a single crisp line up to the edge
                                cp.textSize = (cp.textSize * (targetW / measured)).coerceAtLeast(fontSizePx * 0.78f)
                            } else if (coordScale >= 1.2f && measured < textWidth * 0.90f) {
                                // Occupy almost to the end of the overlay by default
                                val boosted = (cp.textSize * (targetW / measured))
                                    .coerceAtMost(fontSizePx * (coordScale * 1.35f).coerceAtMost(2.1f))
                                cp.textSize = boosted
                            }
                        }
                        cp
                    }
                    line.isHeader -> headerPaint
                    line.isProminent -> prominentPaint
                    else -> textPaint
                }
                StaticLayout.Builder.obtain(fullText, 0, fullText.length, p, textWidth)
                    .setAlignment(layoutAlign)
                    .setLineSpacing(0f, config.lineSpacingMultiplier)
                    .setIncludePad(false)
                    .build()
            }
        }

        val lineGap = 6f * effectiveScale
        val initialMaxTextWidth = (maxCardWidth - internalPadding * 2f - (if (showMiniMap) maxMapSize * 0.7f + mapGap else 0f))
            .coerceAtLeast(160f * effectiveScale).toInt()
        var layouts = buildTextLayouts(initialMaxTextWidth)
        var totalTextHeight = layouts.sumOf { it.height.toDouble() }.toFloat() +
            max(0, layouts.size - 1) * lineGap

        val mapSize = if (showMiniMap) {
            totalTextHeight.coerceIn(140f * effectiveScale, maxMapSize)
        } else 0f

        if (showMiniMap) {
            val exactMaxTextWidth = (maxCardWidth - internalPadding * 2f - mapSize - mapGap)
                .coerceAtLeast(160f * effectiveScale).toInt()
            if (exactMaxTextWidth != initialMaxTextWidth) {
                layouts = buildTextLayouts(exactMaxTextWidth)
                totalTextHeight = layouts.sumOf { it.height.toDouble() }.toFloat() +
                    max(0, layouts.size - 1) * lineGap
            }
        }

        val actualTextWidth = layouts.maxOfOrNull { layout ->
            var maxLineW = 0f
            for (i in 0 until layout.lineCount) {
                maxLineW = max(maxLineW, layout.getLineWidth(i))
            }
            maxLineW
        } ?: 0f

        val logoBitmap = if (config.showLogo && !config.logoUri.isNullOrBlank()) {
            loadLogoBitmap(config.logoUri, (48f * effectiveScale).roundToInt())
        } else null

        val contentHeight = max(totalTextHeight, mapSize)
        val footerHeight = if (meta.showCreditFooter) fontSizePx + (20f * effectiveScale) else 0f
        val minFooterWidth = if (meta.showCreditFooter) {
            val fReg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.NORMAL)
                textSize = fontSizePx
            }
            val fBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                textSize = fontSizePx
            }
            fReg.measureText("Captured with ") + fBold.measureText("PointCam") +
                fReg.measureText("Developed by Sarmad") + (20f * effectiveScale) + (internalPadding * 2f)
        } else 0f
        val naturalCardWidth = actualTextWidth + internalPadding * 2f + mapSize + mapGap
        val cardWidth = min(maxCardWidth, max(naturalCardWidth, minFooterWidth))
        val cardHeight = contentHeight + internalPadding * 2f + footerHeight

        val cardLeft = when (config.position) {
            OverlayPosition.BOTTOM_LEFT, OverlayPosition.TOP_LEFT -> outerMargin
            OverlayPosition.BOTTOM_CENTER, OverlayPosition.TOP_CENTER -> (width - cardWidth) / 2f
            OverlayPosition.BOTTOM_RIGHT, OverlayPosition.TOP_RIGHT -> width - outerMargin - cardWidth
        }

        val cardTop = when (config.position) {
            OverlayPosition.TOP_LEFT, OverlayPosition.TOP_CENTER, OverlayPosition.TOP_RIGHT -> outerMargin
            OverlayPosition.BOTTOM_LEFT, OverlayPosition.BOTTOM_CENTER, OverlayPosition.BOTTOM_RIGHT ->
                height - outerMargin - cardHeight
        }

        val cardRect = RectF(cardLeft, cardTop, cardLeft + cardWidth, cardTop + cardHeight)

        val alpha = ((config.transparencyPercent / 100f) * 255f).roundToInt().coerceIn(0, 255)
        val baseColor = config.backgroundColorHex.toInt()
        val bgColor = Color.argb(alpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            if (config.backgroundStyle == BackgroundStyle.GLASS) {
                shader = LinearGradient(
                    cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                    Color.argb((alpha * 0.95f).roundToInt(), Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor)),
                    Color.argb((alpha * 0.65f).roundToInt(), Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor)),
                    Shader.TileMode.CLAMP
                )
            } else {
                color = bgColor
            }
        }
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, bgPaint)

        if (config.backgroundStyle == BackgroundStyle.GLASS && alpha > 10) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f * effectiveScale
                color = Color.argb(90, 255, 255, 255)
            }
            canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, borderPaint)
        }

        if (showMiniMap && miniMapBitmap != null) {
            val mapTop = cardRect.top + internalPadding + (contentHeight - mapSize) / 2f
            val mapRect = RectF(
                cardRect.left + internalPadding,
                mapTop,
                cardRect.left + internalPadding + mapSize,
                mapTop + mapSize
            )
            canvas.drawBitmap(miniMapBitmap, null, mapRect, Paint(Paint.FILTER_BITMAP_FLAG))
        }

        val textStartX = cardRect.left + internalPadding + (if (showMiniMap) mapSize + mapGap else 0f)
        var currentY = cardRect.top + internalPadding + (contentHeight - totalTextHeight) / 2f
        layouts.forEach { layout ->
            canvas.save()
            canvas.translate(textStartX, currentY)
            layout.draw(canvas)
            canvas.restore()
            currentY += layout.height + lineGap
        }

        if (logoBitmap != null) {
            val logoSize = 44f * effectiveScale
            val dst = RectF(
                cardRect.right - internalPadding - logoSize,
                cardRect.top + internalPadding,
                cardRect.right - internalPadding,
                cardRect.top + internalPadding + logoSize
            )
            canvas.drawBitmap(logoBitmap, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            logoBitmap.recycle()
        }

        if (meta.showCreditFooter) {
            drawCreditFooterRow(canvas, cardRect, internalPadding, effectiveScale, textPaint)
        }
    }

    private fun drawCreditFooterRow(
        canvas: Canvas,
        cardRect: RectF,
        pad: Float,
        scale: Float,
        baseTextPaint: TextPaint
    ) {
        val fontPx = if (baseTextPaint.textSize > 0f) baseTextPaint.textSize else (18f * scale)
        val footerTotalH = fontPx + (20f * scale)
        val lineY = cardRect.bottom - pad - footerTotalH + (8f * scale)

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x30FFFFFF
            strokeWidth = max(1f, 0.9f * scale)
        }
        canvas.drawLine(cardRect.left + pad, lineY, cardRect.right - pad, lineY, linePaint)

        val baseTf = baseTextPaint.typeface ?: Typeface.SANS_SERIF
        val regularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xE6FFFFFF.toInt()
            typeface = Typeface.create(baseTf, Typeface.NORMAL)
            textSize = fontPx
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(baseTf, Typeface.BOLD)
            textSize = fontPx
        }

        val leftPrefix = "Captured with "
        val leftBold = "PointCam"
        val rightText = "Developed by Sarmad"

        val availW = cardRect.width() - (pad * 2f)
        val leftW = regularPaint.measureText(leftPrefix) + boldPaint.measureText(leftBold)
        val rightW = regularPaint.measureText(rightText)
        val gap = 16f * scale
        val neededW = leftW + rightW + gap
        if (availW > 0f && neededW > availW) {
            val adjusted = max(10f, fontPx * (availW / neededW))
            regularPaint.textSize = adjusted
            boldPaint.textSize = adjusted
        }

        val textY = cardRect.bottom - pad - (2f * scale)
        val startX = cardRect.left + pad
        regularPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(leftPrefix, startX, textY, regularPaint)

        val boldX = startX + regularPaint.measureText(leftPrefix)
        boldPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(leftBold, boldX, textY, boldPaint)

        regularPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(rightText, cardRect.right - pad, textY, regularPaint)
    }

    private fun loadLogoBitmap(uriStr: String, targetPx: Int): Bitmap? {
        return try {
            val uri = Uri.parse(uriStr)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream) ?: return null
                Bitmap.createScaledBitmap(bmp, targetPx.coerceAtLeast(24), targetPx.coerceAtLeast(24), true)
            }
        } catch (_: Exception) {
            null
        }
    }
}
