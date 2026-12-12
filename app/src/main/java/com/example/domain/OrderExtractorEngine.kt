package com.example.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.data.model.TeamOrderItem
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class ExtractedOrderDraft(
    val orderNumber: String = "",
    val recipientName: String = "",
    val items: List<TeamOrderItem> = emptyList(),
    val sourceLabel: String = "Gemini AI"
)

/**
 * Pure Kotlin price/currency sanitizer acting as a guaranteed client-side second barrier
 * so NO Rupiah price, total, balance, terbilang, or bank account number ever reaches Staff.
 */
object OrderPriceSanitizer {

    private val forbiddenLineKeywords = listOf(
        "rp.", "rp ", "idr", "harga", "total", "sub total", "subtotal", "grand total",
        "jumlah bayar", "dibayar", "tunai", "transfer", "saldo", "balance", "terbilang",
        "rekening", "no rek", "no. rek", "bca", "bri", "bni", "mandiri", "bsi",
        "hutang", "utang", "piutang", "dp ", "uang muka", "kembalian", "sisa bayar",
        "diskon", "ppn", "pajak", "biaya", "ongkir", "lunas", "belum lunas"
    )

    private val currencyTokenRegex = Regex(
        "(?i)(?:rp\\.?|idr)\\s*[0-9.,]+(?:\\s*/\\s*\\w+)?"
    )
    private val atPriceRegex = Regex(
        "(?i)(?:@|x\\s*rp|harga)\\s*(?:rp\\.?\\s*)?[0-9.,]+"
    )
    private val largeThousandMoneyRegex = Regex(
        "\\b\\d{1,3}(?:[.,]\\d{3}){1,3}\\b"
    )
    private val multiSpaceRegex = Regex("\\s{2,}")

    fun containsForbiddenFinancialKeyword(text: String): Boolean {
        val lower = text.trim().lowercase()
        if (lower.isEmpty()) return false
        return forbiddenLineKeywords.any { lower.contains(it) }
    }

    fun stripPricesFromText(raw: String): String {
        val cleaned = raw
            .replace(currencyTokenRegex, " ")
            .replace(atPriceRegex, " ")
            .replace(largeThousandMoneyRegex, " ")
            .replace("=", " ")
            .replace(multiSpaceRegex, " ")
            .trim()
            .trim('-', ':', '|', ',', '.')
        return cleaned
    }

    fun sanitizeItems(rawItems: List<TeamOrderItem>): List<TeamOrderItem> {
        return rawItems.mapNotNull { item ->
            if (containsForbiddenFinancialKeyword(item.name) && item.qtyText.isBlank()) {
                return@mapNotNull null
            }
            val cleanName = stripPricesFromText(item.name)
            val cleanQty = stripPricesFromText(item.qtyText)
            if (cleanName.isBlank() || containsForbiddenFinancialKeyword(cleanName)) {
                null
            } else {
                item.copy(
                    id = item.id.ifBlank { UUID.randomUUID().toString().take(8) },
                    name = cleanName.take(120),
                    qtyText = cleanQty.take(60),
                    checked = false,
                    checkedByName = ""
                )
            }
        }
    }

    /**
     * Parses raw OCR text lines from ML Kit into a price-free ExtractedOrderDraft.
     */
    fun parseOfflineOcrText(rawText: String): ExtractedOrderDraft {
        val lines = rawText.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }

        var orderNo = ""
        var recipient = ""
        val extracted = mutableListOf<TeamOrderItem>()

        val orderNoRegex = Regex("(?i)(?:no\\.?\\s*nota|nota|invoice|order|no\\.)\\s*[:#]?\\s*([a-z0-9\\-/]{2,25})")
        val recipientRegex = Regex("(?i)(?:kepada|yth\\.?|tujuan|pelanggan|nama|toko)\\s*[:\\-]?\\s*(.+)")
        val qtyRegex = Regex("(?i)(\\d+(?:[.,]\\d+)?\\s*(?:kg|karung|krg|sak|zak|dus|box|pcs|ball|bal|ikat|koli|kw|ton|pack|bks|bh|buah))")

        for (line in lines) {
            if (orderNo.isBlank()) {
                val m = orderNoRegex.find(line)
                if (m != null) {
                    orderNo = m.groupValues[1].trim().take(40)
                    continue
                }
            }
            if (recipient.isBlank()) {
                val m = recipientRegex.find(line)
                if (m != null) {
                    val candidate = stripPricesFromText(m.groupValues[1])
                    if (candidate.length >= 2) {
                        recipient = candidate.take(80)
                        continue
                    }
                }
            }
            if (containsForbiddenFinancialKeyword(line)) continue

            val stripped = stripPricesFromText(line)
            if (stripped.length < 2) continue
            // Skip lines that are only digits/dates
            if (stripped.matches(Regex("^[0-9\\-/.,:\\s]+$"))) continue

            val qtyMatch = qtyRegex.find(stripped)
            val qty = qtyMatch?.value?.trim().orEmpty()
            val itemName = if (qtyMatch != null) {
                stripped.removeRange(qtyMatch.range).replace(multiSpaceRegex, " ").trim('-', ':', ',', ' ')
            } else {
                stripped
            }

            if (itemName.length >= 2 && !containsForbiddenFinancialKeyword(itemName)) {
                extracted.add(
                    TeamOrderItem(
                        id = UUID.randomUUID().toString().take(8),
                        name = itemName.take(120),
                        qtyText = qty.ifBlank { "1" }.take(60)
                    )
                )
            }
        }

        return ExtractedOrderDraft(
            orderNumber = orderNo,
            recipientName = recipient,
            items = sanitizeItems(extracted),
            sourceLabel = "OCR Offline (HP)"
        )
    }
}

/**
 * Dual-engine order extractor:
 * 1) Primary: Firebase AI Logic Gemini multimodal structured JSON (`gemini-4-hydrogen` LOW
 *    with automatic failover to `gemini-3.5-flash-lite` MINIMAL).
 * 2) Offline Fallback: Play Services ML Kit Text Recognition (`extractOfflineWithMlKit`).
 */
object OrderExtractorEngine {

    private const val TAG = "OrderExtractor"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L

    private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
    private val TRANSIENT_PHRASES = listOf(
        "unavailable", "overloaded", "high demand", "resource exhausted",
        "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
    )

    private val orderSchema = Schema.obj(
        properties = mapOf(
            "orderNumber" to Schema.string(description = "Nomor nota atau order bila ada, kosongkan jika tidak terlihat"),
            "recipientName" to Schema.string(description = "Nama tujuan / kepada / pembeli bila ada, tanpa harga"),
            "items" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Nama barang atau komoditas TANPA harga atau Rupiah"),
                        "qtyText" to Schema.string(description = "Jumlah dan satuan barang, misal '5 karung' atau '120 kg', TANPA harga")
                    )
                ),
                description = "Daftar barang yang harus disiapkan gudang tanpa harga, total, saldo, atau rekening"
            )
        ),
        optionalProperties = listOf("orderNumber", "recipientName")
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = orderSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini model timed out; falling back to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary Gemini model transient failure; falling back to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun extractWithGeminiAi(bitmap: Bitmap): Result<ExtractedOrderDraft> {
        return try {
            val prompt = content {
                image(bitmap)
                text(
                    "Ekstrak daftar barang dari gambar nota/order gudang ini untuk checklist karyawan. " +
                        "ATURAN WAJIB: BUANG SEMUA harga satuan, subtotal, total, angka Rupiah (Rp), saldo/balance, " +
                        "terbilang, status bayar, dan nomor rekening bank. Hanya ambil nomor nota (jika ada), " +
                        "nama penerima/kepada (jika ada), serta nama barang dan jumlah/satuannya."
                )
            }
            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Respons AI kosong."))
            }
            val root = JSONObject(jsonString)
            val orderNo = OrderPriceSanitizer.stripPricesFromText(root.optString("orderNumber", "")).take(40)
            val recipient = OrderPriceSanitizer.stripPricesFromText(root.optString("recipientName", "")).take(80)
            val rawItems = mutableListOf<TeamOrderItem>()
            val arr = root.optJSONArray("items")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    rawItems.add(
                        TeamOrderItem(
                            id = UUID.randomUUID().toString().take(8),
                            name = obj.optString("name", ""),
                            qtyText = obj.optString("qtyText", "")
                        )
                    )
                }
            }
            Result.success(
                ExtractedOrderDraft(
                    orderNumber = orderNo,
                    recipientName = recipient,
                    items = OrderPriceSanitizer.sanitizeItems(rawItems),
                    sourceLabel = "Gemini AI (Tanpa Harga)"
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini extraction timed out", e)
            Result.failure(IllegalStateException("Ekstraksi AI habis waktu. Coba tombol Baca Cepat Offline."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini extraction failed", e)
            Result.failure(e)
        }
    }

    suspend fun extractOfflineWithMlKit(bitmap: Bitmap): Result<ExtractedOrderDraft> {
        return try {
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val visionText = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
            val draft = OrderPriceSanitizer.parseOfflineOcrText(visionText.text)
            Result.success(draft)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "ML Kit offline OCR failed", e)
            Result.failure(e)
        }
    }

    suspend fun decodeScaledBitmap(context: Context, uri: Uri, maxEdgePx: Int = 1080): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }
                val longest = max(boundsOpts.outWidth, boundsOpts.outHeight)
                var sampleSize = 1
                while (longest / (sampleSize * 2) >= maxEdgePx) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return@withContext null

                val w = decoded.width
                val h = decoded.height
                val curMax = max(w, h)
                if (curMax <= maxEdgePx) return@withContext decoded
                val scale = maxEdgePx.toFloat() / curMax.toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    decoded,
                    (w * scale).roundToInt().coerceAtLeast(1),
                    (h * scale).roundToInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== decoded) decoded.recycle()
                scaled
            } catch (e: Exception) {
                Log.e(TAG, "Failed to decode order image bitmap", e)
                null
            }
        }

    suspend fun compressBitmapToBase64(bitmap: Bitmap, maxBytes: Int = 260_000): String =
        withContext(Dispatchers.IO) {
            var quality = 72
            var bytes: ByteArray
            do {
                val out = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                bytes = out.toByteArray()
                quality -= 12
            } while (bytes.size > maxBytes && quality >= 30)
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        }

    fun decodeBase64Bitmap(base64: String): Bitmap? {
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }
}
