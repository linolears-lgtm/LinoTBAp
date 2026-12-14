package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Compresses user-picked header logos and footer stamps/QR images into Firestore-safe Base64
 * strings (<= 220,000 chars) and maintains a small in-memory LRU Bitmap cache for smooth 60fps
 * preview rendering.
 */
object ReceiptImageHelper {

    private const val MAX_DIMENSION_PX = 360
    private const val MAX_BASE64_CHARS = 220_000

    private val bitmapCache = object : LruCache<Int, Bitmap>(16) {}

    suspend fun encodeUriToBase64(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            } ?: return@withContext Result.failure(IllegalStateException("File gambar tidak dapat dibuka."))

            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) {
                return@withContext Result.failure(IllegalArgumentException("Format gambar tidak valid."))
            }

            var sampleSize = 1
            while (max(srcW / sampleSize, srcH / sampleSize) > MAX_DIMENSION_PX * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext Result.failure(IllegalStateException("Gagal membaca gambar."))

            val scale = (MAX_DIMENSION_PX.toFloat() / max(rawBitmap.width, rawBitmap.height).toFloat())
                .coerceAtMost(1f)
            val scaled = if (scale < 0.99f) {
                val targetW = (rawBitmap.width * scale).roundToInt().coerceAtLeast(32)
                val targetH = (rawBitmap.height * scale).roundToInt().coerceAtLeast(32)
                Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true).also {
                    if (it !== rawBitmap) rawBitmap.recycle()
                }
            } else {
                rawBitmap
            }

            // Try lossless PNG first (preserves transparency for logos/stamps)
            val pngOut = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.PNG, 100, pngOut)
            val pngBase64 = Base64.encodeToString(pngOut.toByteArray(), Base64.NO_WRAP)
            if (pngBase64.length <= MAX_BASE64_CHARS) {
                scaled.recycle()
                return@withContext Result.success(pngBase64)
            }

            // If PNG too large, downscale slightly and retry PNG once for alpha logos
            val smallerW = (scaled.width * 0.72f).roundToInt().coerceAtLeast(32)
            val smallerH = (scaled.height * 0.72f).roundToInt().coerceAtLeast(32)
            val smaller = Bitmap.createScaledBitmap(scaled, smallerW, smallerH, true)
            val smallPngOut = ByteArrayOutputStream()
            smaller.compress(Bitmap.CompressFormat.PNG, 100, smallPngOut)
            val smallPngBase64 = Base64.encodeToString(smallPngOut.toByteArray(), Base64.NO_WRAP)
            if (smallPngBase64.length <= MAX_BASE64_CHARS) {
                smaller.recycle()
                scaled.recycle()
                return@withContext Result.success(smallPngBase64)
            }
            smaller.recycle()

            // Fallback to JPEG progressive quality reduction
            var quality = 85
            var bestBase64 = ""
            while (quality >= 40) {
                val jpgOut = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, jpgOut)
                val candidate = Base64.encodeToString(jpgOut.toByteArray(), Base64.NO_WRAP)
                bestBase64 = candidate
                if (candidate.length <= MAX_BASE64_CHARS) break
                quality -= 15
            }
            scaled.recycle()

            if (bestBase64.length > MAX_BASE64_CHARS) {
                Result.failure(IllegalArgumentException("Ukuran gambar terlalu besar setelah dikompresi."))
            } else {
                Result.success(bestBase64)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun decodeBase64Cached(base64: String?): Bitmap? {
        if (base64.isNullOrBlank()) return null
        val key = base64.hashCode() * 31 + base64.length
        bitmapCache.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            bitmapCache.put(key, bmp)
            bmp
        } catch (_: Exception) {
            null
        }
    }
}
