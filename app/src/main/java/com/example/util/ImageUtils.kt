package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.R
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

object ImageUtils {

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
                    val stream = context.contentResolver.openInputStream(uri)
                    val bmp = BitmapFactory.decodeStream(stream)
                    stream?.close()
                    bmp
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
