package com.pointcam.core.imageprocessing

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.pointcam.core.common.OutputMode
import com.pointcam.core.database.OverlayConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SavedPhotoResult(
    val stampedUri: Uri,
    val originalUri: Uri? = null
)

class PhotoStorageManager(
    private val context: Context,
    private val overlayRenderer: OverlayRenderer
) {

    suspend fun processAndSavePhoto(
        tempCaptureFile: File,
        config: OverlayConfig,
        meta: OverlayMetadata,
        miniMapBitmap: Bitmap?,
        outputMode: OutputMode,
        jpegQuality: Int,
        preferHeic: Boolean,
        storageSubfolder: String
    ): Result<SavedPhotoResult> = withContext(Dispatchers.IO) {
        try {
            if (!tempCaptureFile.exists() || tempCaptureFile.length() == 0L) {
                return@withContext Result.failure(IllegalStateException("Captured file is missing or empty"))
            }

            val originalUri = if (outputMode == OutputMode.STAMPED_AND_ORIGINAL) {
                saveOriginalFileToMediaStore(
                    sourceFile = tempCaptureFile,
                    timestampMillis = meta.captureTimestampMillis,
                    subfolder = "$storageSubfolder/Originals"
                )
            } else null

            val orientedBitmap = decodeOrientedBitmap(tempCaptureFile)
                ?: return@withContext Result.failure(IllegalStateException("Failed to decode captured image"))

            val stampedBitmap = overlayRenderer.renderOverlayOnBitmap(
                sourceBitmap = orientedBitmap,
                config = config,
                meta = meta,
                miniMapBitmap = miniMapBitmap
            )
            if (stampedBitmap !== orientedBitmap) {
                orientedBitmap.recycle()
            }

            val useHeic = preferHeic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
            val ext = if (useHeic) "heic" else "jpg"
            val mimeType = if (useHeic) "image/heic" else "image/jpeg"
            val compressFormat = if (useHeic) {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                Bitmap.CompressFormat.JPEG
            }

            val stampedTemp = File(context.cacheDir, "stamped_${System.currentTimeMillis()}.$ext")
            try {
                stampedTemp.outputStream().use { out ->
                    val ok = stampedBitmap.compress(compressFormat, jpegQuality.coerceIn(50, 100), out)
                    if (!ok) throw IllegalStateException("Bitmap compression failed")
                    out.flush()
                }
                stampedBitmap.recycle()

                if (!useHeic) {
                    writeExifMetadata(stampedTemp, meta)
                }

                val stampedUri = insertFileIntoMediaStore(
                    sourceFile = stampedTemp,
                    displayName = buildFileName(meta.captureTimestampMillis, ext),
                    mimeType = mimeType,
                    relativePath = "${Environment.DIRECTORY_PICTURES}/$storageSubfolder"
                ) ?: return@withContext Result.failure(IllegalStateException("Failed to write photo to MediaStore"))

                Result.success(SavedPhotoResult(stampedUri = stampedUri, originalUri = originalUri))
            } finally {
                runCatching { stampedTemp.delete() }
            }
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            runCatching { tempCaptureFile.delete() }
        }
    }

    suspend fun regenerateStampedFromOriginal(
        originalUri: Uri,
        config: OverlayConfig,
        meta: OverlayMetadata,
        miniMapBitmap: Bitmap?,
        jpegQuality: Int,
        storageSubfolder: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            val tempOrig = File(context.cacheDir, "regen_orig_${System.currentTimeMillis()}.jpg")
            try {
                context.contentResolver.openInputStream(originalUri)?.use { input ->
                    tempOrig.outputStream().use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext Result.failure(IllegalStateException("Original image unavailable"))

                val oriented = decodeOrientedBitmap(tempOrig)
                    ?: return@withContext Result.failure(IllegalStateException("Failed to decode original image"))

                val stamped = overlayRenderer.renderOverlayOnBitmap(oriented, config, meta, miniMapBitmap)
                if (stamped !== oriented) oriented.recycle()

                val stampedTemp = File(context.cacheDir, "regen_stamped_${System.currentTimeMillis()}.jpg")
                try {
                    stampedTemp.outputStream().use { out ->
                        stamped.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(50, 100), out)
                    }
                    stamped.recycle()
                    writeExifMetadata(stampedTemp, meta)
                    val uri = insertFileIntoMediaStore(
                        sourceFile = stampedTemp,
                        displayName = buildFileName(System.currentTimeMillis(), "jpg"),
                        mimeType = "image/jpeg",
                        relativePath = "${Environment.DIRECTORY_PICTURES}/$storageSubfolder"
                    ) ?: return@withContext Result.failure(IllegalStateException("MediaStore insert failed"))
                    Result.success(uri)
                } finally {
                    runCatching { stampedTemp.delete() }
                }
            } finally {
                runCatching { tempOrig.delete() }
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun saveOriginalFileToMediaStore(
        sourceFile: File,
        timestampMillis: Long,
        subfolder: String
    ): Uri? {
        return insertFileIntoMediaStore(
            sourceFile = sourceFile,
            displayName = "PointCam_ORIG_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestampMillis))}.jpg",
            mimeType = "image/jpeg",
            relativePath = "${Environment.DIRECTORY_PICTURES}/$subfolder"
        )
    }

    private fun insertFileIntoMediaStore(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        relativePath: String
    ): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            }
            val done = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(uri, done, null, null)
            uri
        } catch (_: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    private fun decodeOrientedBitmap(file: File): Bitmap? {
        val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return null
        val exif = runCatching { ExifInterface(file.absolutePath) }.getOrNull() ?: return bitmap
        val orientation = exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun writeExifMetadata(file: File, meta: OverlayMetadata) {
        runCatching {
            val exif = ExifInterface(file.absolutePath)
            val exifDate = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
                .format(Date(meta.captureTimestampMillis))
            exif.setAttribute(ExifInterface.TAG_DATETIME, exifDate)
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, exifDate)
            if (meta.location.hasCoordinates) {
                exif.setLatLong(meta.location.latitude!!, meta.location.longitude!!)
            }
            meta.location.altitudeMeters?.let { alt ->
                exif.setAltitude(alt)
            }
            if (!meta.note.isNullOrBlank()) {
                exif.setAttribute(ExifInterface.TAG_USER_COMMENT, meta.note)
            }
            exif.saveAttributes()
        }
    }

    private fun buildFileName(timestampMillis: Long, ext: String): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestampMillis))
        return "PointCam_$stamp.$ext"
    }
}
