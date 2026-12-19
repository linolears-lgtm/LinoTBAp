package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Local disk cache for Store product thumbnail photos (`filesDir/product_photos/{productId}.jpg`),
 * keeping Room `local_records` and Firestore `storeProducts` documents lightweight.
 */
object ProductPhotoStorageManager {
    private const val DIR_NAME = "product_photos"

    private fun photosDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun sanitizeId(productId: String): String =
        productId.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").take(120)

    private fun photoFile(context: Context, productId: String): File? {
        val clean = sanitizeId(productId)
        if (clean.isBlank()) return null
        return File(photosDir(context), "$clean.jpg")
    }

    fun exists(context: Context, productId: String): Boolean {
        val file = photoFile(context, productId) ?: return false
        return file.exists() && file.length() > 0L
    }

    suspend fun saveBase64(context: Context, productId: String, base64: String): Boolean =
        withContext(Dispatchers.IO) {
            if (productId.isBlank() || base64.isBlank()) return@withContext false
            runCatching {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                if (bytes.isEmpty()) return@runCatching false
                val target = photoFile(context, productId) ?: return@runCatching false
                val tmp = File(target.parentFile, "${target.name}.tmp")
                FileOutputStream(tmp).use { it.write(bytes) }
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                true
            }.getOrDefault(false)
        }

    suspend fun readBase64(context: Context, productId: String): String? =
        withContext(Dispatchers.IO) {
            val file = photoFile(context, productId) ?: return@withContext null
            if (!file.exists() || file.length() <= 0L) return@withContext null
            runCatching {
                val bytes = file.readBytes()
                if (bytes.isEmpty()) null else Base64.encodeToString(bytes, Base64.NO_WRAP)
            }.getOrNull()
        }

    suspend fun loadBitmap(context: Context, productId: String): Bitmap? =
        withContext(Dispatchers.IO) {
            val file = photoFile(context, productId) ?: return@withContext null
            if (!file.exists() || file.length() <= 0L) return@withContext null
            runCatching {
                BitmapFactory.decodeFile(file.absolutePath)
            }.getOrNull()
        }

    fun delete(context: Context, productId: String) {
        val file = photoFile(context, productId) ?: return
        runCatching { if (file.exists()) file.delete() }
    }
}
