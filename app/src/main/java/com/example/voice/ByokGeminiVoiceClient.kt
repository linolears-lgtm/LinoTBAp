package com.example.voice

import com.example.data.model.UiActionDescriptor
import com.example.data.model.VoiceTeachingRule
import com.example.domain.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.TimeUnit

enum class VoiceCommandStage {
    PARTIAL_FILL,
    COMMIT_AND_PRINT,
    NAVIGATE,
    CANCEL,
    LOCKED,
    UNKNOWN
}

data class ParsedVoiceItem(
    val productName: String,
    val qty: Double,
    val unit: String = "",
    val unitPriceOverride: Double? = null
)

data class ParsedVoiceCommand(
    val actionId: String = "",
    val stage: VoiceCommandStage = VoiceCommandStage.UNKNOWN,
    val customerName: String = "",
    val items: List<ParsedVoiceItem> = emptyList(),
    val paymentMethod: String = "", // "CASH", "BANK", "CREDIT"
    val amount: Double = 0.0,
    val note: String = "",
    val spokenReply: String = "",
    val quotaExceeded: Boolean = false,
    val errorMessage: String? = null
)

data class ByokModelDiscoveryResult(
    val success: Boolean,
    val httpCode: Int = 0,
    val bestModel: String = "",
    val availableModels: List<String> = emptyList(),
    val errorMessage: String? = null
)

data class ByokKeyTestResult(
    val valid: Boolean,
    val quotaExceeded: Boolean = false,
    val message: String,
    val detectedModel: String = "",
    val availableModels: List<String> = emptyList()
)

/**
 * BYOK (Bring Your Own Key) REST client for Google Gemini using Auto-Discovery
 * (`GET /v1beta/models`) with zero hardcoded model names and automatic HTTP 404
 * self-recovery if Google deprecates a previously saved model in the future.
 */
object ByokGeminiVoiceClient {

    private const val API_BASE = "https://generativelanguage.googleapis.com/v1beta"
    internal const val API_KEY_HEADER = "x-goog-api-key"
    private const val NETWORK_TIMEOUT_SECONDS = 45L
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val EXCLUDED_MODEL_TOKENS = listOf(
        "embedding",
        "imagen",
        "veo",
        "tts",
        "aqa",
        "bisection",
        "robotics"
    )

    internal fun prioritizeIpv4Addresses(addresses: List<InetAddress>): List<InetAddress> {
        val (ipv4, other) = addresses.partition { it is Inet4Address }
        return ipv4 + other
    }

    private val ipv4PreferredDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            return prioritizeIpv4Addresses(Dns.SYSTEM.lookup(hostname))
        }
    }

    internal val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .dns(ipv4PreferredDns)
            .retryOnConnectionFailure(true)
            .build()
    }

    /**
     * Accepts both new Google AI Studio keys ("AQ.") and legacy keys ("AIza")
     * without any prefix restriction.
     */
    internal fun isAcceptableApiKeyFormat(apiKey: String): Boolean {
        val clean = apiKey.trim()
        return clean.length >= 10 && clean.none { it.isWhitespace() }
    }

    internal fun buildModelsUrl(): String = "$API_BASE/models"

    internal fun buildGenerateContentUrl(modelName: String): String {
        val normalized = modelName.trim().removePrefix("models/")
        return "$API_BASE/models/$normalized:generateContent"
    }

    internal fun buildGetRequest(url: String, apiKey: String): Request {
        return Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .header(API_KEY_HEADER, apiKey.trim())
            .build()
    }

    internal fun buildPostRequest(url: String, apiKey: String, jsonBody: String): Request {
        return Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
            .header(API_KEY_HEADER, apiKey.trim())
            .build()
    }

    /**
     * Calls `GET https://generativelanguage.googleapis.com/v1beta/models` with
     * header `x-goog-api-key`, filters models supporting `generateContent`,
     * excludes non-text/specialized models, and selects the optimal fast/free-tier
     * `flash` model automatically.
     */
    suspend fun discoverActiveModels(apiKey: String): ByokModelDiscoveryResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (!isAcceptableApiKeyFormat(cleanKey)) {
            return@withContext ByokModelDiscoveryResult(
                success = false,
                errorMessage = "Format API Key tidak valid (kosong, terlalu pendek, atau mengandung spasi)."
            )
        }
        try {
            val (code, body) = getJson(buildModelsUrl(), cleanKey)
            when (code) {
                in 200..299 -> {
                    val eligible = parseEligibleModelsJson(body)
                    val best = selectBestModel(eligible)
                    if (eligible.isEmpty() || best.isNullOrBlank()) {
                        ByokModelDiscoveryResult(
                            success = false,
                            httpCode = code,
                            errorMessage = "Tidak ada model Gemini yang mendukung generateContent untuk API Key ini."
                        )
                    } else {
                        ByokModelDiscoveryResult(
                            success = true,
                            httpCode = code,
                            bestModel = best,
                            availableModels = eligible
                        )
                    }
                }
                429 -> ByokModelDiscoveryResult(
                    success = false,
                    httpCode = 429,
                    errorMessage = "Kuota Gemini API harian habis (HTTP 429). Silakan ganti API Key."
                )
                400, 401, 403 -> ByokModelDiscoveryResult(
                    success = false,
                    httpCode = code,
                    errorMessage = "API Key ditolak oleh Google AI Studio (HTTP $code). Periksa kembali key Anda."
                )
                else -> ByokModelDiscoveryResult(
                    success = false,
                    httpCode = code,
                    errorMessage = "Gagal memuat daftar model Gemini (HTTP $code): ${body.take(120)}"
                )
            }
        } catch (e: Exception) {
            ByokModelDiscoveryResult(
                success = false,
                errorMessage = "Tidak dapat menghubungi server Gemini: ${e.message ?: "Periksa koneksi internet"}"
            )
        }
    }

    /**
     * 1. Auto-discovers active models for [apiKey].
     * 2. Sends a lightweight ping ("tes") to the auto-selected (or [preferredModelOverride]) model.
     * 3. Returns the verified model name + full discovered dropdown list for persistence.
     */
    suspend fun testApiKey(
        apiKey: String,
        preferredModelOverride: String? = null
    ): ByokKeyTestResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (!isAcceptableApiKeyFormat(cleanKey)) {
            return@withContext ByokKeyTestResult(
                valid = false,
                message = "Format API Key tidak valid (kosong, terlalu pendek, atau mengandung spasi)."
            )
        }

        val discovery = discoverActiveModels(cleanKey)
        if (!discovery.success) {
            return@withContext ByokKeyTestResult(
                valid = false,
                quotaExceeded = discovery.httpCode == 429,
                message = discovery.errorMessage ?: "Gagal mendeteksi model Gemini aktif."
            )
        }

        val cleanOverride = preferredModelOverride?.trim()?.removePrefix("models/")?.takeIf { it.isNotEmpty() }
        val targetModel = if (cleanOverride != null && cleanOverride in discovery.availableModels) {
            cleanOverride
        } else {
            discovery.bestModel
        }

        try {
            val payload = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", "tes"))
                        )
                    )
                )
            }
            val (code, body) = postJson(buildGenerateContentUrl(targetModel), cleanKey, payload.toString())
            when (code) {
                in 200..299 -> ByokKeyTestResult(
                    valid = true,
                    message = "Status: Terhubung | Model Otomatis: $targetModel",
                    detectedModel = targetModel,
                    availableModels = discovery.availableModels
                )
                429 -> ByokKeyTestResult(
                    valid = false,
                    quotaExceeded = true,
                    message = "Kuota Gemini API harian habis (HTTP 429) pada model $targetModel. Coba model lain atau ganti API Key.",
                    detectedModel = targetModel,
                    availableModels = discovery.availableModels
                )
                400, 401, 403 -> ByokKeyTestResult(
                    valid = false,
                    message = "API Key ditolak oleh Google AI Studio (HTTP $code). Periksa kembali key Anda."
                )
                else -> ByokKeyTestResult(
                    valid = false,
                    message = "Ping ke model $targetModel gagal (HTTP $code): ${body.take(120)}",
                    detectedModel = targetModel,
                    availableModels = discovery.availableModels
                )
            }
        } catch (e: Exception) {
            ByokKeyTestResult(
                valid = false,
                message = "Tidak dapat menghubungi server Gemini: ${e.message ?: "Periksa koneksi internet"}"
            )
        }
    }

    suspend fun parseVoiceCommand(
        apiKey: String,
        transcript: String,
        allActions: List<UiActionDescriptor>,
        lockedActionIds: Set<String>,
        teachingRules: List<VoiceTeachingRule>,
        knownCustomers: List<String>,
        knownStoreProducts: List<String>,
        selectedModel: String = "",
        onModelRecovered: ((newModel: String, availableModels: List<String>) -> Unit)? = null
    ): ParsedVoiceCommand = withContext(Dispatchers.IO) {
        val cleanText = transcript.trim()
        if (cleanText.isEmpty()) {
            return@withContext ParsedVoiceCommand(stage = VoiceCommandStage.UNKNOWN)
        }

        // Fast local intercept for universal cancel/reset commands
        val lower = cleanText.lowercase()
        if (lower == "batal" || lower.contains("reset form") || lower.contains("batalkan")) {
            return@withContext ParsedVoiceCommand(
                stage = VoiceCommandStage.CANCEL,
                spokenReply = "Formulir dibatalkan dan direset."
            )
        }

        // Fast local intercept for Nota Beli Eceran pattern:
        // e.g. "Beli Cengkeh 15 kilo 145000 tunai print" or "Beli kakao 12.5 kg 85000 tunai"
        val eceranParsed = tryParseNotaEceranLocally(cleanText, knownCustomers)
        if (eceranParsed != null) {
            if (lockedActionIds.contains("hb_nota_eceran")) {
                return@withContext ParsedVoiceCommand(
                    actionId = "hb_nota_eceran",
                    stage = VoiceCommandStage.LOCKED,
                    spokenReply = "Fitur Nota Beli Eceran sedang dikunci di pengaturan suara."
                )
            }
            return@withContext eceranParsed
        }

        // Fast local intercept for standalone short commit/print continuation ("Tunai print", "Transfer print")
        val wordCount = lower.split(Regex("\\s+")).filter { it.isNotBlank() }.size
        if (wordCount <= 4 &&
            !lower.contains("beli ") &&
            (lower.contains("tunai") || lower.contains("cash") || lower.contains("transfer")) &&
            (lower.contains("print") || lower.contains("cetak") || lower.contains("simpan"))
        ) {
            val method = if (lower.contains("transfer") || lower.contains("bank")) "BANK" else "CASH"
            return@withContext ParsedVoiceCommand(
                actionId = "toko_pos_jual",
                stage = VoiceCommandStage.COMMIT_AND_PRINT,
                paymentMethod = method,
                spokenReply = "Transaksi disimpan dan dicetak."
            )
        }

        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext ParsedVoiceCommand(
                stage = VoiceCommandStage.UNKNOWN,
                errorMessage = "API Key Gemini belum diatur di Pengaturan Asisten AI & Suara."
            )
        }

        var activeModel = selectedModel.trim().removePrefix("models/")
        if (activeModel.isBlank()) {
            val discovery = discoverActiveModels(cleanKey)
            if (!discovery.success || discovery.bestModel.isBlank()) {
                return@withContext ParsedVoiceCommand(
                    stage = VoiceCommandStage.UNKNOWN,
                    quotaExceeded = discovery.httpCode == 429,
                    errorMessage = discovery.errorMessage ?: "Gagal mendeteksi model Gemini aktif."
                )
            }
            activeModel = discovery.bestModel
            onModelRecovered?.invoke(activeModel, discovery.availableModels)
        }

        val actionsSummary = allActions.joinToString("\n") { act ->
            val lockFlag = if (lockedActionIds.contains(act.actionId)) "[DIKUNCI]" else "[AKTIF]"
            "- ${act.actionId} $lockFlag (${act.moduleName}): ${act.displayTitle}"
        }
        val teachingSummary = if (teachingRules.isEmpty()) {
            "Tidak ada aturan tambahan."
        } else {
            teachingRules.joinToString("\n") { "- Jika user menyebut '${it.triggerPhrase}' -> ${it.instructionAction}" }
        }

        val prompt = """
            Kamu adalah parser perintah suara Bahasa Indonesia untuk aplikasi pembukuan JuBe HasBum (Hasil Bumi, Keuangan Non-Operasional, dan Mode Toko).
            Balas HANYA JSON murni tanpa markdown code fence.

            Daftar fitur yang tersedia:
            $actionsSummary

            Aturan kustom dari Mode Mengajar:
            $teachingSummary

            Daftar nama pelanggan dikenal (ambil nama paling cocok jika disebut):
            ${knownCustomers.take(80).joinToString(", ")}

            Daftar barang toko dikenal:
            ${knownStoreProducts.take(80).joinToString(", ")}

            Transkrip suara pengguna:
            "$cleanText"

            Kembalikan JSON persis dengan struktur:
            {
              "actionId": "salah satu actionId di atas atau string kosong",
              "stage": "PARTIAL_FILL | COMMIT_AND_PRINT | NAVIGATE | CANCEL | LOCKED | UNKNOWN",
              "customerName": "nama pelanggan atau kosong",
              "items": [
                {"productName": "nama barang", "qty": 1.0, "unit": "zak/pcs/kg", "unitPriceOverride": null}
              ],
              "paymentMethod": "CASH | BANK | CREDIT | ",
              "amount": 0.0,
              "note": "catatan opsional",
              "spokenReply": "jawaban singkat ramah dalam Bahasa Indonesia (maks 2 kalimat)"
            }

            Aturan penting:
            - Jika fitur yang diminta bertanda [DIKUNCI], set stage="LOCKED" dan spokenReply="Fitur tersebut sedang dikunci di pengaturan suara."
            - Contoh Nota Beli Eceran (actionId="hb_nota_eceran"): "Beli Cengkeh 15 kilo 145000 tunai print" -> items=[{"productName":"Cengkeh","qty":15.0,"unit":"kg","unitPriceOverride":145000.0}], paymentMethod="CASH", stage="COMMIT_AND_PRINT", customerName="" (kosong berarti Cash Non-Langganan).
            - Jika user mendiktekan nama pelanggan dan barang tanpa kata print/simpan/lunas, set stage="PARTIAL_FILL".
            - Jika user menyebut print/cetak sekaligus bayar tunai/transfer, set stage="COMMIT_AND_PRINT".
        """.trimIndent()

        return@withContext try {
            val payload = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", prompt))
                        )
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("temperature", 0.1)
                        put("responseMimeType", "application/json")
                    }
                )
            }
            val payloadJson = payload.toString()
            var (code, body) = postJson(buildGenerateContentUrl(activeModel), cleanKey, payloadJson)

            // Automatic 404 Self-Recovery: if Google deprecated the saved model,
            // re-run Auto-Discovery transparently and retry the voice command once!
            if (code == 404) {
                val recovered = discoverActiveModels(cleanKey)
                if (recovered.success && recovered.bestModel.isNotBlank()) {
                    activeModel = recovered.bestModel
                    onModelRecovered?.invoke(activeModel, recovered.availableModels)
                    val retry = postJson(buildGenerateContentUrl(activeModel), cleanKey, payloadJson)
                    code = retry.first
                    body = retry.second
                }
            }

            if (code == 429) {
                return@withContext ParsedVoiceCommand(
                    stage = VoiceCommandStage.UNKNOWN,
                    quotaExceeded = true,
                    spokenReply = "Kuota Gemini API harian habis, silakan ganti API Key atau gunakan input manual.",
                    errorMessage = "HTTP 429 Quota Exceeded"
                )
            }
            if (code !in 200..299) {
                return@withContext ParsedVoiceCommand(
                    stage = VoiceCommandStage.UNKNOWN,
                    errorMessage = "Gemini API error HTTP $code ($activeModel)"
                )
            }
            parseGeminiJsonResponse(body)
        } catch (e: Exception) {
            ParsedVoiceCommand(
                stage = VoiceCommandStage.UNKNOWN,
                errorMessage = e.message ?: "Gagal memproses perintah suara."
            )
        }
    }

    /**
     * Pure parser for `GET /v1beta/models` response JSON.
     * Filters to models supporting `generateContent` and excludes embedding/imagen/veo/tts/etc.
     * Returns models sorted by priority (best free-tier flash models first).
     */
    internal fun parseEligibleModelsJson(rawJson: String): List<String> {
        val eligible = mutableListOf<String>()
        val parsedWithOrgJson = try {
            val root = JSONObject(rawJson)
            val arr = root.optJSONArray("models")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val rawName = item.optString("name", "").trim()
                    if (rawName.isEmpty()) continue
                    val cleanName = rawName.removePrefix("models/")
                    val lower = cleanName.lowercase()
                    if (EXCLUDED_MODEL_TOKENS.any { lower.contains(it) }) continue

                    val methods = item.optJSONArray("supportedGenerationMethods") ?: continue
                    var supportsGenerateContent = false
                    for (j in 0 until methods.length()) {
                        if (methods.optString(j) == "generateContent") {
                            supportsGenerateContent = true
                            break
                        }
                    }
                    if (supportsGenerateContent) {
                        eligible += cleanName
                    }
                }
            }
            true
        } catch (e: RuntimeException) {
            // Plain JVM unit tests stub org.json.JSONObject with "Method ... not mocked"
            if (e.message?.contains("not mocked", ignoreCase = true) == true) {
                false
            } else {
                return emptyList()
            }
        } catch (_: Exception) {
            return emptyList()
        }

        if (!parsedWithOrgJson) {
            val blockRegex = Regex("""\{[^{}]*"name"\s*:\s*"([^"]+)"[^{}]*\}""")
            val methodRegex = Regex(""""supportedGenerationMethods"\s*:\s*\[([^\]]*)]""")
            blockRegex.findAll(rawJson).forEach { match ->
                val objText = match.value
                val rawName = match.groupValues[1].trim()
                if (rawName.isEmpty()) return@forEach
                val cleanName = rawName.removePrefix("models/")
                val lower = cleanName.lowercase()
                if (EXCLUDED_MODEL_TOKENS.any { lower.contains(it) }) return@forEach
                val methodsBody = methodRegex.find(objText)?.groupValues?.getOrNull(1).orEmpty()
                if (methodsBody.contains("\"generateContent\"")) {
                    eligible += cleanName
                }
            }
        }
        return sortModelsByPriority(eligible.distinct())
    }

    /**
     * Selects the single best model from an already-filtered eligible list:
     * 1. Prioritizes `flash` variants (highest numeric version, preferring fast/economical
     *    `flash-lite` or latest stable `flash` over preview/exp).
     * 2. Falls back to first general `gemini` model if no `flash` variant exists.
     * 3. Falls back to first eligible model otherwise.
     */
    internal fun selectBestModel(eligibleModels: List<String>): String? {
        if (eligibleModels.isEmpty()) return null
        val sorted = sortModelsByPriority(eligibleModels)
        return sorted.firstOrNull()
    }

    internal fun sortModelsByPriority(models: List<String>): List<String> {
        return models.sortedWith(
            compareByDescending<String> { modelPriorityScore(it) }
                .thenBy { it }
        )
    }

    private fun modelPriorityScore(modelName: String): Int {
        val lower = modelName.lowercase()
        if (EXCLUDED_MODEL_TOKENS.any { lower.contains(it) }) return -10_000

        var score = 0
        val isGemini = lower.contains("gemini")
        val isFlash = lower.contains("flash")
        val isFlashLite = isFlash && lower.contains("lite")
        val isPreviewOrExp = lower.contains("exp") || lower.contains("preview") || lower.contains("thinking")
        val isLatestAlias = lower.endsWith("-latest")

        if (isGemini) score += 1_000
        if (isFlash) score += 5_000

        // Extract numeric version e.g. gemini-2.5-flash -> 250, gemini-2.0-flash -> 200, gemini-1.5-flash -> 150
        val verMatch = Regex("""gemini-(\d+)(?:\.(\d+))?""").find(lower)
        val major = verMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val minor = verMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
        val versionScore = major * 100 + minor * 10
        score += versionScore * 3

        // Prefer flash-lite slightly for free-tier speed & quota within the same major.minor version
        if (isFlashLite) score += 25
        // Prefer stable GA models over preview/experimental builds of the same version
        if (!isPreviewOrExp) score += 80
        // Slight preference for canonical non-dated version over dated snapshots (-001, -04-17)
        if (!Regex("""-\d{2,4}$""").containsMatchIn(lower) && !isLatestAlias) score += 10
        // Penalize "-8b" legacy tiny models below standard flash
        if (lower.contains("-8b")) score -= 40

        return score
    }

    private fun parseGeminiJsonResponse(rawBody: String): ParsedVoiceCommand {
        val root = JSONObject(rawBody)
        val candidates = root.optJSONArray("candidates") ?: return ParsedVoiceCommand()
        if (candidates.length() == 0) return ParsedVoiceCommand()
        val parts = candidates.getJSONObject(0)
            .optJSONObject("content")
            ?.optJSONArray("parts")
            ?: return ParsedVoiceCommand()
        val rawText = parts.optJSONObject(0)?.optString("text").orEmpty()
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val obj = JSONObject(rawText)
        val stageStr = obj.optString("stage", "UNKNOWN").uppercase()
        val stage = runCatching { VoiceCommandStage.valueOf(stageStr) }.getOrDefault(VoiceCommandStage.UNKNOWN)

        val itemsList = mutableListOf<ParsedVoiceItem>()
        val itemsArr = obj.optJSONArray("items")
        if (itemsArr != null) {
            for (i in 0 until itemsArr.length()) {
                val itObj = itemsArr.optJSONObject(i) ?: continue
                val prodName = itObj.optString("productName").trim()
                val qty = itObj.optDouble("qty", 1.0).coerceAtLeast(0.0)
                if (prodName.isNotEmpty() && qty > 0.0) {
                    val priceOverride = if (itObj.isNull("unitPriceOverride")) null else itObj.optDouble("unitPriceOverride")
                    itemsList += ParsedVoiceItem(
                        productName = prodName,
                        qty = qty,
                        unit = itObj.optString("unit", ""),
                        unitPriceOverride = priceOverride?.takeIf { it > 0.0 }
                    )
                }
            }
        }

        return ParsedVoiceCommand(
            actionId = obj.optString("actionId", "").trim(),
            stage = stage,
            customerName = obj.optString("customerName", "").trim(),
            items = itemsList,
            paymentMethod = obj.optString("paymentMethod", "").trim().uppercase(),
            amount = obj.optDouble("amount", 0.0).coerceAtLeast(0.0),
            note = obj.optString("note", "").trim(),
            spokenReply = obj.optString("spokenReply", "").trim()
        )
    }

    internal fun tryParseNotaEceranLocally(
        transcript: String,
        knownCustomers: List<String> = emptyList()
    ): ParsedVoiceCommand? {
        val cleaned = transcript.trim().replace(Regex("\\s+"), " ")
        val lower = cleaned.lowercase()
        // Must start with "beli" (optional "eceran") and contain weight in kg/kilo + NOT "stok" (supplier)
        if (!lower.startsWith("beli ") || lower.contains("stok")) return null
        val regex = Regex(
            pattern = """^beli(?:\s+eceran)?\s+([a-zA-Z\s]{2,32}?)\s+(\d+(?:[.,]\d+)?)\s*(?:kilo(?:gram)?|kg)\b(.*)$""",
            option = RegexOption.IGNORE_CASE
        )
        val match = regex.find(cleaned) ?: return null
        val rawCommodity = match.groupValues[1].trim()
        val weightKg = match.groupValues[2].replace(',', '.').toDoubleOrNull() ?: return null
        if (rawCommodity.isBlank() || weightKg <= 0.0) return null

        val remainder = match.groupValues[3].trim()
        val remLower = remainder.lowercase()

        // Extract optional price per kg (e.g. "145000", "145.000", "harga 145000", "145 ribu")
        val ribuMatch = Regex("""(?:harga\s+|rp\.?\s*)?(\d+(?:[.,]\d+)?)\s*ribu\b""", RegexOption.IGNORE_CASE).find(remainder)
        val directPriceMatch = Regex("""(?:harga\s+|rp\.?\s*)?(\d{4,9}(?:[.,]\d{3})*)\b""", RegexOption.IGNORE_CASE).find(remainder)
        val unitPrice: Double? = when {
            ribuMatch != null -> ribuMatch.groupValues[1].replace(',', '.').toDoubleOrNull()?.times(1000.0)
            directPriceMatch != null -> directPriceMatch.groupValues[1].replace(".", "").replace(",", "").toDoubleOrNull()
            else -> null
        }

        // Extract optional customer name after "dari ..."
        val fromMatch = Regex("""\bdari\s+([a-zA-Z\s]{2,35}?)(?:\s+(?:tunai|cash|transfer|bank|utang|tempo|print|cetak|simpan)\b|$)""", RegexOption.IGNORE_CASE)
            .find(remainder)
        val spokenSeller = fromMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val resolvedSeller = if (spokenSeller.isNotBlank()) {
            knownCustomers.firstOrNull { it.equals(spokenSeller, ignoreCase = true) } ?: spokenSeller
        } else {
            ""
        }

        val paymentMethod = when {
            remLower.contains("transfer") || remLower.contains("bank") -> "BANK"
            remLower.contains("utang") || remLower.contains("tempo") -> "CREDIT"
            remLower.contains("tunai") || remLower.contains("cash") -> "CASH"
            else -> "CASH"
        }
        val shouldCommitPrint = remLower.contains("print") || remLower.contains("cetak") || remLower.contains("simpan")
        val normalizedCommodity = rawCommodity.split(" ").joinToString(" ") { word ->
            word.replaceFirstChar { ch -> ch.uppercaseChar() }
        }

        return ParsedVoiceCommand(
            actionId = "hb_nota_eceran",
            stage = if (shouldCommitPrint) VoiceCommandStage.COMMIT_AND_PRINT else VoiceCommandStage.PARTIAL_FILL,
            customerName = resolvedSeller,
            items = listOf(
                ParsedVoiceItem(
                    productName = normalizedCommodity,
                    qty = weightKg,
                    unit = "kg",
                    unitPriceOverride = unitPrice
                )
            ),
            paymentMethod = paymentMethod,
            spokenReply = if (shouldCommitPrint) {
                "Nota Beli Eceran $normalizedCommodity ${Formatters.formatWeightPlain(weightKg)} kilo disimpan dan dicetak."
            } else {
                "Nota Beli Eceran $normalizedCommodity ${Formatters.formatWeightPlain(weightKg)} kilo diisi. Silakan periksa."
            }
        )
    }

    private suspend fun getJson(urlStr: String, apiKey: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        val request = buildGetRequest(urlStr, apiKey)
        httpClient.newCall(request).execute().use { response ->
            response.code to (response.body?.string().orEmpty())
        }
    }

    private suspend fun postJson(urlStr: String, apiKey: String, jsonBody: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        val request = buildPostRequest(urlStr, apiKey, jsonBody)
        httpClient.newCall(request).execute().use { response ->
            response.code to (response.body?.string().orEmpty())
        }
    }
}
