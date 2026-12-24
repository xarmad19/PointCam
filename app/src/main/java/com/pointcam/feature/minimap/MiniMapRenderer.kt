package com.pointcam.feature.minimap

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

class MiniMapRenderer(private val context: Context) {

    private val cacheDir: File by lazy {
        File(context.cacheDir, "minimap_tiles").apply { mkdirs() }
    }

    private data class TileCoord(
        val x: Int,
        val y: Int,
        val fracX: Double,
        val fracY: Double
    )

    suspend fun renderMiniMapBitmap(
        lat: Double,
        lon: Double,
        sizePx: Int = 420,
        zoom: Int = 15,
        label: String? = null
    ): Bitmap? = withContext(Dispatchers.IO) {
        val tile = latLonToTile(lat, lon, zoom)
        val tileBitmap = fetchOrLoadTile(zoom, tile.x, tile.y) ?: return@withContext null

        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val clipPath = Path().apply {
            addRoundRect(RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()), 20f, 20f, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

        val srcRect = Rect(0, 0, tileBitmap.width, tileBitmap.height)
        val dstRect = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
        canvas.drawBitmap(tileBitmap, srcRect, dstRect, Paint(Paint.FILTER_BITMAP_FLAG))

        val pinX = (tile.fracX * sizePx).toFloat().coerceIn(24f, sizePx - 24f)
        val pinY = (tile.fracY * sizePx).toFloat().coerceIn(24f, sizePx - 24f)

        val pulsePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, 3, 129, 254)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(pinX, pinY, 18f, pulsePaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(pinX, pinY, 10f, borderPaint)

        val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(217, 48, 37)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(pinX, pinY, 7f, pinPaint)

        if (!label.isNullOrBlank()) {
            val labelBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(180, 15, 18, 25)
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (sizePx * 0.095f).coerceAtLeast(16f)
                textAlign = Paint.Align.CENTER
            }
            val barHeight = textPaint.textSize + 12f
            canvas.drawRect(0f, sizePx - barHeight, sizePx.toFloat(), sizePx.toFloat(), labelBg)
            val truncated = if (label.length > 20) label.take(19) + "…" else label
            canvas.drawText(truncated, sizePx / 2f, sizePx - 8f, textPaint)
        }

        canvas.restore()

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(RectF(1.5f, 1.5f, sizePx - 1.5f, sizePx - 1.5f), 20f, 20f, strokePaint)

        output
    }

    suspend fun getTileBitmap(z: Int, x: Int, y: Int): Bitmap? = withContext(Dispatchers.IO) {
        val n = 1 shl z
        val wrappedX = ((x % n) + n) % n
        if (y < 0 || y >= n) return@withContext null
        fetchOrLoadTile(z, wrappedX, y)
    }

    private fun latLonToTile(lat: Double, lon: Double, zoom: Int): TileCoord {
        val n = 1 shl zoom
        val clampedLat = lat.coerceIn(-85.0511, 85.0511)
        val latRad = clampedLat * PI / 180.0
        val xFloat = (lon + 180.0) / 360.0 * n
        val yFloat = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
        val xInt = floor(xFloat).toInt().coerceIn(0, n - 1)
        val yInt = floor(yFloat).toInt().coerceIn(0, n - 1)
        return TileCoord(
            x = xInt,
            y = yInt,
            fracX = xFloat - xInt,
            fracY = yFloat - yInt
        )
    }

    private fun fetchOrLoadTile(z: Int, x: Int, y: Int): Bitmap? {
        val tileFile = File(cacheDir, "${z}_${x}_${y}.png")
        if (tileFile.exists() && tileFile.length() > 0L) {
            BitmapFactory.decodeFile(tileFile.absolutePath)?.let { return it }
        }
        return try {
            val url = URL("https://tile.openstreetmap.org/$z/$x/$y.png")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500
                readTimeout = 4500
                setRequestProperty("User-Agent", "PointCamAndroid/2.1 (field-gps-camera)")
            }
            if (conn.responseCode == 200) {
                conn.inputStream.use { input ->
                    val bytes = input.readBytes()
                    tileFile.writeBytes(bytes)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }
            } else null
        } catch (_: Exception) {
            null
        }
    }
}
