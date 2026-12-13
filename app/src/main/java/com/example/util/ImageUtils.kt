package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.R
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.roundToInt

data class CropBox(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
)

data class ImagePlacement(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

object ImageUtils {

    const val PRODUCT_CARD_ASPECT_RATIO = 1.0f
    const val MIN_PHOTO_ZOOM = 0.25f
    const val MAX_PHOTO_ZOOM = 3.0f
    const val PHOTO_ZOOM_STEP = 0.25f

    /**
     * Resolves a stored image reference (internal file path, content URI string, or bundled
     * resource key such as "res:img_cafe_kopi_susu") into a Coil-compatible image model.
     * Directly referencing R.drawable.* also guarantees R8 Resource Shrinker retains these assets.
     */
    fun resolveImageModel(imageUri: String?): Any? {
        if (imageUri.isNullOrBlank()) return null
        return when (imageUri) {
            "res:img_cafe_kopi_susu" -> R.drawable.img_cafe_kopi_susu
            "res:img_cafe_matcha_latte" -> R.drawable.img_cafe_matcha_latte
            "res:img_cafe_croissant" -> R.drawable.img_cafe_croissant
            "res:img_cafe_carbonara" -> R.drawable.img_cafe_carbonara
            else -> {
                val file = File(imageUri)
                when {
                    file.exists() -> file
                    imageUri.startsWith("/") -> null
                    else -> imageUri
                }
            }
        }
    }

    /**
     * Creates a temporary JPEG file in cacheDir/receipts and returns its FileProvider URI and File
     * for launching ActivityResultContracts.TakePicture().
     */
    fun createTempCameraImageUri(context: Context, prefix: String = "cam_proof"): Pair<Uri, File>? {
        return try {
            val cacheDir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val tempFile = File(cacheDir, "${prefix}_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                tempFile
            )
            uri to tempFile
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun computeMaxOffsets(
        bitmapWidth: Int,
        bitmapHeight: Int,
        viewportWidth: Float,
        viewportHeight: Float,
        zoom: Float
    ): Pair<Float, Float> {
        if (bitmapWidth <= 0 || bitmapHeight <= 0 || viewportWidth <= 0f || viewportHeight <= 0f) {
            return 0f to 0f
        }
        val safeZoom = zoom.coerceAtLeast(MIN_PHOTO_ZOOM)
        val baseScale = maxOf(viewportWidth / bitmapWidth.toFloat(), viewportHeight / bitmapHeight.toFloat())
        val effectiveScale = baseScale * safeZoom
        val renderedW = bitmapWidth.toFloat() * effectiveScale
        val renderedH = bitmapHeight.toFloat() * effectiveScale
        val maxX = abs(renderedW - viewportWidth) / 2f
        val maxY = abs(renderedH - viewportHeight) / 2f
        return maxX to maxY
    }

    fun computeImagePlacement(
        bitmapWidth: Int,
        bitmapHeight: Int,
        viewportWidth: Float,
        viewportHeight: Float,
        zoom: Float,
        offsetX: Float,
        offsetY: Float,
        outputWidth: Int,
        outputHeight: Int
    ): ImagePlacement {
        if (bitmapWidth <= 0 || bitmapHeight <= 0 || viewportWidth <= 0f || viewportHeight <= 0f) {
            return ImagePlacement(0f, 0f, outputWidth.toFloat(), outputHeight.toFloat())
        }
        val safeZoom = zoom.coerceIn(MIN_PHOTO_ZOOM, MAX_PHOTO_ZOOM)
        val baseScale = maxOf(viewportWidth / bitmapWidth.toFloat(), viewportHeight / bitmapHeight.toFloat())
        val effectiveScale = baseScale * safeZoom
        val renderedW = bitmapWidth.toFloat() * effectiveScale
        val renderedH = bitmapHeight.toFloat() * effectiveScale
        val (maxX, maxY) = computeMaxOffsets(bitmapWidth, bitmapHeight, viewportWidth, viewportHeight, safeZoom)
        val clampedX = offsetX.coerceIn(-maxX, maxX)
        val clampedY = offsetY.coerceIn(-maxY, maxY)

        val leftInVp = (viewportWidth - renderedW) / 2f + clampedX
        val topInVp = (viewportHeight - renderedH) / 2f + clampedY
        val scaleXToOut = outputWidth.toFloat() / viewportWidth
        val scaleYToOut = outputHeight.toFloat() / viewportHeight

        return ImagePlacement(
            left = leftInVp * scaleXToOut,
            top = topInVp * scaleYToOut,
            right = (leftInVp + renderedW) * scaleXToOut,
            bottom = (topInVp + renderedH) * scaleYToOut
        )
    }

    fun computeCropBox(
        bitmapWidth: Int,
        bitmapHeight: Int,
        viewportWidth: Float,
        viewportHeight: Float,
        zoom: Float,
        offsetX: Float,
        offsetY: Float
    ): CropBox {
        if (bitmapWidth <= 1 || bitmapHeight <= 1 || viewportWidth <= 0f || viewportHeight <= 0f) {
            return CropBox(0, 0, maxOf(1, bitmapWidth), maxOf(1, bitmapHeight))
        }
        val safeZoom = zoom.coerceAtLeast(1f)
        val baseScale = maxOf(viewportWidth / bitmapWidth.toFloat(), viewportHeight / bitmapHeight.toFloat())
        val effectiveScale = baseScale * safeZoom
        val (maxX, maxY) = computeMaxOffsets(bitmapWidth, bitmapHeight, viewportWidth, viewportHeight, safeZoom)
        val clampedX = offsetX.coerceIn(-maxX, maxX)
        val clampedY = offsetY.coerceIn(-maxY, maxY)

        val centerX = bitmapWidth / 2f - clampedX / effectiveScale
        val centerY = bitmapHeight / 2f - clampedY / effectiveScale
        val cropW = (viewportWidth / effectiveScale).coerceIn(1f, bitmapWidth.toFloat())
        val cropH = (viewportHeight / effectiveScale).coerceIn(1f, bitmapHeight.toFloat())

        val widthPx = cropW.roundToInt().coerceIn(1, bitmapWidth)
        val heightPx = cropH.roundToInt().coerceIn(1, bitmapHeight)
        val leftPx = (centerX - widthPx / 2f).roundToInt().coerceIn(0, bitmapWidth - widthPx)
        val topPx = (centerY - heightPx / 2f).roundToInt().coerceIn(0, bitmapHeight - heightPx)

        return CropBox(left = leftPx, top = topPx, width = widthPx, height = heightPx)
    }

    /**
     * Loads a Bitmap from a Uri with EXIF orientation applied and safe downsampling.
     */
    fun loadOrientedBitmap(
        context: Context,
        sourceUri: Uri,
        maxDimension: Int = 1800
    ): Bitmap? {
        return try {
            val orientation = context.contentResolver.openInputStream(sourceUri)?.use { exifStream ->
                ExifInterface(exifStream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            var inSample = 1
            val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxSide / inSample > maxDimension * 2) {
                inSample *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = inSample }
            val decoded = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.postRotate(90f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.postRotate(270f)
                    matrix.postScale(-1f, 1f)
                }
            }

            val oriented = if (!matrix.isIdentity) {
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            if (oriented.width > maxDimension || oriented.height > maxDimension) {
                val ratio = minOf(maxDimension.toFloat() / oriented.width, maxDimension.toFloat() / oriented.height)
                Bitmap.createScaledBitmap(
                    oriented,
                    maxOf(1, (oriented.width * ratio).roundToInt()),
                    maxOf(1, (oriented.height * ratio).roundToInt()),
                    true
                ).also {
                    if (it !== oriented) oriented.recycle()
                }
            } else {
                oriented
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Crops a bitmap to the user's selected framing box and saves it into app's internal storage.
     */
    fun saveCroppedBitmapToInternalStorage(
        context: Context,
        sourceBitmap: Bitmap,
        cropBox: CropBox,
        filenamePrefix: String = "prod",
        maxOutputWidth: Int = 1000,
        quality: Int = 88
    ): String? {
        return try {
            val imagesDir = File(context.filesDir, "app_images").apply { mkdirs() }
            val destFile = File(imagesDir, "${filenamePrefix}_${System.currentTimeMillis()}.jpg")

            val safeLeft = cropBox.left.coerceIn(0, (sourceBitmap.width - 1).coerceAtLeast(0))
            val safeTop = cropBox.top.coerceIn(0, (sourceBitmap.height - 1).coerceAtLeast(0))
            val safeW = cropBox.width.coerceIn(1, sourceBitmap.width - safeLeft)
            val safeH = cropBox.height.coerceIn(1, sourceBitmap.height - safeTop)

            val cropped = Bitmap.createBitmap(sourceBitmap, safeLeft, safeTop, safeW, safeH)
            val finalBitmap = if (cropped.width > maxOutputWidth) {
                val scale = maxOutputWidth.toFloat() / cropped.width.toFloat()
                Bitmap.createScaledBitmap(
                    cropped,
                    maxOutputWidth,
                    maxOf(1, (cropped.height * scale).roundToInt()),
                    true
                ).also {
                    if (it !== cropped) cropped.recycle()
                }
            } else {
                cropped
            }

            FileOutputStream(destFile).use { fos ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(50, 95), fos)
                fos.flush()
            }
            if (finalBitmap !== sourceBitmap) {
                finalBitmap.recycle()
            }
            destFile.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Saves the framed product bitmap supporting both zoom >= 1f (crop) and zoom < 1f (shrunk
     * inside a clean white square canvas matching the dialog preview).
     */
    fun savePositionedBitmapToInternalStorage(
        context: Context,
        sourceBitmap: Bitmap,
        viewportWidth: Float,
        viewportHeight: Float,
        zoom: Float,
        offsetX: Float,
        offsetY: Float,
        filenamePrefix: String = "prod",
        maxOutputWidth: Int = 1000,
        backgroundColor: Int = Color.WHITE,
        quality: Int = 88
    ): String? {
        if (zoom >= 0.999f) {
            val cropBox = computeCropBox(
                bitmapWidth = sourceBitmap.width,
                bitmapHeight = sourceBitmap.height,
                viewportWidth = viewportWidth,
                viewportHeight = viewportHeight,
                zoom = zoom,
                offsetX = offsetX,
                offsetY = offsetY
            )
            return saveCroppedBitmapToInternalStorage(
                context = context,
                sourceBitmap = sourceBitmap,
                cropBox = cropBox,
                filenamePrefix = filenamePrefix,
                maxOutputWidth = maxOutputWidth,
                quality = quality
            )
        }

        return try {
            val imagesDir = File(context.filesDir, "app_images").apply { mkdirs() }
            val destFile = File(imagesDir, "${filenamePrefix}_${System.currentTimeMillis()}.jpg")

            val safeVpW = viewportWidth.coerceAtLeast(1f)
            val safeVpH = viewportHeight.coerceAtLeast(1f)
            val outW = maxOutputWidth.coerceAtLeast(1)
            val outH = maxOf(1, (outW * (safeVpH / safeVpW)).roundToInt())

            val placement = computeImagePlacement(
                bitmapWidth = sourceBitmap.width,
                bitmapHeight = sourceBitmap.height,
                viewportWidth = safeVpW,
                viewportHeight = safeVpH,
                zoom = zoom,
                offsetX = offsetX,
                offsetY = offsetY,
                outputWidth = outW,
                outputHeight = outH
            )

            val outputBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(outputBitmap)
            canvas.drawColor(backgroundColor)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(
                sourceBitmap,
                null,
                RectF(placement.left, placement.top, placement.right, placement.bottom),
                paint
            )

            FileOutputStream(destFile).use { fos ->
                outputBitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(50, 95), fos)
                fos.flush()
            }
            outputBitmap.recycle()
            destFile.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Copies and compresses an image from a content URI into app's private internal storage
     * so it never expires when the app is closed or restarted.
     * Returns the absolute file path.
     */
    fun saveImageToInternalStorage(
        context: Context,
        sourceUri: Uri,
        filenamePrefix: String,
        quality: Int = 85
    ): String? {
        return try {
            val imagesDir = File(context.filesDir, "app_images").apply { mkdirs() }
            val destFile = File(imagesDir, "${filenamePrefix}_${System.currentTimeMillis()}.jpg")

            val inputStream: InputStream? = context.contentResolver.openInputStream(sourceUri)
            if (inputStream != null) {
                val bitmap = BitmapFactory.decodeStream(inputStream)
                inputStream.close()

                if (bitmap != null) {
                    val fos = FileOutputStream(destFile)
                    // Scale down if large to preserve memory, storage & fast loading
                    val scaled = if (bitmap.width > 1200 || bitmap.height > 1200) {
                        val ratio = minOf(1200f / bitmap.width, 1200f / bitmap.height)
                        Bitmap.createScaledBitmap(
                            bitmap,
                            maxOf(1, (bitmap.width * ratio).toInt()),
                            maxOf(1, (bitmap.height * ratio).toInt()),
                            true
                        )
                    } else {
                        bitmap
                    }
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(50, 95), fos)
                    fos.flush()
                    fos.close()
                    if (scaled !== bitmap) {
                        bitmap.recycle()
                    }
                    scaled.recycle()
                    destFile.absolutePath
                } else {
                    null
                }
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun deleteInternalImage(path: String?) {
        if (path.isNullOrBlank()) return
        try {
            val file = File(path)
            if (file.exists() && file.absolutePath.contains("app_images")) {
                file.delete()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Loads a Bitmap from an absolute file path, bundled resource key, or Uri string safely
     */
    fun loadBitmap(context: Context, pathOrUri: String?): Bitmap? {
        if (pathOrUri.isNullOrBlank()) return null
        return try {
            val resolved = resolveImageModel(pathOrUri)
            if (resolved is Int) {
                BitmapFactory.decodeResource(context.resources, resolved)
            } else {
                val file = File(pathOrUri)
                if (file.exists()) {
                    BitmapFactory.decodeFile(file.absolutePath)
                } else {
                    val uri = Uri.parse(pathOrUri)
                    loadOrientedBitmap(context, uri) ?: run {
                        val stream = context.contentResolver.openInputStream(uri)
                        val bmp = BitmapFactory.decodeStream(stream)
                        stream?.close()
                        bmp
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun cloudImageDigest(imageKey: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(imageKey.toByteArray(Charsets.UTF_8))
        return bytes.take(6).joinToString("") { "%02x".format(it) }
    }

    fun extractBase64Payload(imageKey: String): String? {
        if (!imageKey.startsWith("data:image/", ignoreCase = true)) return null
        val commaIdx = imageKey.indexOf(',')
        if (commaIdx < 0 || commaIdx >= imageKey.lastIndex) return null
        return imageKey.substring(commaIdx + 1).trim().takeIf { it.isNotEmpty() }
    }

    /**
     * Compresses a local product image file into a compact JPEG data URL for Firestore product sync
     * so Kasir devices automatically receive user-uploaded product photos.
     */
    fun encodeProductImageForCloudSync(imageUri: String?, maxDimension: Int = 360): String {
        if (imageUri.isNullOrBlank()) return ""
        if (imageUri.startsWith("res:")) return imageUri.take(150)
        if (imageUri.startsWith("data:image/", ignoreCase = true)) {
            return if (imageUri.length <= 240_000) imageUri else ""
        }
        if (!imageUri.startsWith("/")) return ""

        val file = File(imageUri)
        if (!file.exists() || !file.isFile) return ""

        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return ""

            var inSample = 1
            val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxSide / inSample > maxDimension * 2) {
                inSample *= 2
            }

            val opts = BitmapFactory.Options().apply { inSampleSize = inSample }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return ""

            val ratio = minOf(maxDimension.toFloat() / decoded.width, maxDimension.toFloat() / decoded.height, 1f)
            val targetW = maxOf(1, (decoded.width * ratio).roundToInt())
            val targetH = maxOf(1, (decoded.height * ratio).roundToInt())
            val scaled = if (targetW != decoded.width || targetH != decoded.height) {
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            var result = ""
            for (quality in intArrayOf(74, 58, 45)) {
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                val encoded = "data:image/jpeg;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                if (encoded.length <= 220_000) {
                    result = encoded
                    break
                }
            }
            scaled.recycle()
            result
        } catch (e: Exception) {
            e.printStackTrace()
            ""
        }
    }

    /**
     * Decodes a synced cloud product image ("data:image/...;base64,..." or "res:...") into a local
     * file in app_images so Cashier devices render every Owner-uploaded product photo smoothly.
     */
    fun materializeCloudImageIfNeeded(
        context: Context?,
        syncId: String,
        imageKey: String,
        existingImageUri: String?,
        existingUpdatedAt: Long = 0L,
        cloudUpdatedAt: Long = 0L
    ): String? {
        if (imageKey.isBlank()) {
            val isExistingCloudCopy = existingImageUri?.substringAfterLast('/')?.startsWith("cloud_") == true
            if (isExistingCloudCopy) {
                deleteInternalImage(existingImageUri)
                return null
            }
            return existingImageUri?.takeIf { it.startsWith("/") && File(it).exists() }
        }
        if (imageKey.startsWith("res:")) {
            return imageKey
        }

        val base64Payload = extractBase64Payload(imageKey) ?: return existingImageUri
        val safeId = syncId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "prod" }.take(64)
        val digest = cloudImageDigest(imageKey)
        val existingExists = !existingImageUri.isNullOrBlank() &&
            existingImageUri.startsWith("/") &&
            File(existingImageUri).exists()

        val expectedFileName = "cloud_${safeId}_${digest}.jpg"
        if (existingExists && existingImageUri!!.endsWith("/$expectedFileName")) {
            return existingImageUri
        }
        // Keep the uploader's higher-resolution local file if this device created/updated it more recently or at same revision
        val isExistingCloudCopy = existingImageUri?.substringAfterLast('/')?.startsWith("cloud_") == true
        if (existingExists && !isExistingCloudCopy && existingUpdatedAt >= cloudUpdatedAt && cloudUpdatedAt > 0L) {
            return existingImageUri
        }

        if (context == null) {
            return if (existingExists) existingImageUri else imageKey
        }

        return try {
            val bytes = Base64.decode(base64Payload, Base64.DEFAULT)
            if (bytes.isEmpty()) return existingImageUri
            val imagesDir = File(context.filesDir, "app_images").apply { mkdirs() }
            val destFile = File(imagesDir, expectedFileName)
            if (!destFile.exists()) {
                // Clean up older cloud cache versions for the same syncId
                imagesDir.listFiles()?.forEach { f ->
                    if (f.name.startsWith("cloud_${safeId}_") && f.name != expectedFileName) {
                        f.delete()
                    }
                }
                FileOutputStream(destFile).use { fos ->
                    fos.write(bytes)
                    fos.flush()
                }
            }
            destFile.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            existingImageUri
        }
    }
}
