package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Manages local compressed JPEG storage for Tunda Antar (D/O) and Nota Antaran D/O documentation photos.
 *
 * Photos are stored in private app storage (`filesDir/do_photos/{fileName}`) for instant offline viewing
 * and bundled into ZIP backups / synced to the user's own Google Drive subfolder ("Foto Dokumentasi D-O")
 * so Firestore documents stay lightweight and never store raw image blobs.
 */
object DoPhotoStorageManager {
    private const val DIR_NAME = "do_photos"
    private const val MAX_LONG_EDGE_PX = 1280
    private const val JPEG_QUALITY = 80

    fun photosDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun resolvePhotoFile(context: Context, fileName: String): File? {
        val clean = sanitizeFileName(fileName)
        if (clean.isBlank()) return null
        return File(photosDir(context), clean)
    }

    fun existsLocally(context: Context, fileName: String): Boolean {
        val file = resolvePhotoFile(context, fileName) ?: return false
        return file.exists() && file.length() > 0L
    }

    fun generateFileName(prefix: String): String {
        val cleanPrefix = prefix.lowercase().replace(Regex("[^a-z0-9_]"), "_").take(24).ifBlank { "do" }
        val shortUid = UUID.randomUUID().toString().replace("-", "").take(10)
        return "${cleanPrefix}_${System.currentTimeMillis()}_${shortUid}.jpg"
    }

    fun sanitizeFileName(raw: String): String {
        val base = raw.trim().substringAfterLast('/').substringAfterLast('\\')
        return base.replace(Regex("[^a-zA-Z0-9._-]"), "").take(110)
    }

    suspend fun saveFromUri(
        context: Context,
        sourceUri: Uri,
        prefix: String = "do"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                ?: error("Gagal membaca gambar dari galeri/kamera.")
            val compressed = compressJpegBytes(bytes)
            val fileName = generateFileName(prefix)
            saveCompressedBytes(context, fileName, compressed)
            fileName
        }
    }

    suspend fun saveFromTempFile(
        context: Context,
        tempFile: File,
        prefix: String = "do"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = tempFile.readBytes()
            val compressed = compressJpegBytes(bytes)
            val fileName = generateFileName(prefix)
            saveCompressedBytes(context, fileName, compressed)
            runCatching { tempFile.delete() }
            fileName
        }
    }

    fun saveCompressedBytes(context: Context, fileName: String, jpegBytes: ByteArray): File {
        val clean = sanitizeFileName(fileName).ifBlank { generateFileName("do") }
        val outFile = File(photosDir(context), clean)
        FileOutputStream(outFile).use { it.write(jpegBytes) }
        return outFile
    }

    fun readPhotoBytes(context: Context, fileName: String): ByteArray? {
        val file = resolvePhotoFile(context, fileName) ?: return null
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching { file.readBytes() }.getOrNull()
    }

    suspend fun loadBitmap(context: Context, fileName: String, maxEdge: Int = 1280): Bitmap? =
        withContext(Dispatchers.IO) {
            val file = resolvePhotoFile(context, fileName) ?: return@withContext null
            if (!file.exists() || file.length() <= 0L) return@withContext null
            runCatching { decodeSampledBitmap(file.readBytes(), maxEdge) }.getOrNull()
        }

    fun deletePhoto(context: Context, fileName: String) {
        val file = resolvePhotoFile(context, fileName) ?: return
        runCatching { if (file.exists()) file.delete() }
    }

    fun listAllLocalPhotos(context: Context): List<File> {
        val dir = photosDir(context)
        return dir.listFiles()
            ?.filter { it.isFile && it.length() > 0L && it.name.endsWith(".jpg", ignoreCase = true) }
            ?.sortedBy { it.name }
            .orEmpty()
    }

    fun compressJpegBytes(rawBytes: ByteArray): ByteArray {
        val decoded = decodeSampledBitmap(rawBytes, MAX_LONG_EDGE_PX)
            ?: error("Format gambar tidak dapat dibaca.")
        val oriented = applyExifOrientation(rawBytes, decoded)
        val scaled = scaleDownIfNeeded(oriented, MAX_LONG_EDGE_PX)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        if (scaled !== oriented) scaled.recycle()
        if (oriented !== decoded) oriented.recycle()
        decoded.recycle()
        return out.toByteArray()
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var inSampleSize = 1
        val longEdge = maxOf(rawW, rawH)
        while (longEdge / (inSampleSize * 2) >= maxEdge) {
            inSampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun applyExifOrientation(bytes: ByteArray, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(bytes.inputStream()).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longEdge = maxOf(bitmap.width, bitmap.height)
        if (longEdge <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / longEdge.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
