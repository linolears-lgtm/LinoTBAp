package com.example.domain

import com.example.data.model.CustomerContact
import com.example.data.model.UiActionDescriptor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class SimilarityMatchWarning(
    val existingCustomerName: String,
    val existingVoiceAlias: String,
    val similarityScore: Double,
    val message: String
)

/**
 * Auto-Scan UI Action Registry for Module 4 (Voice Assistant Lockout & Guided Calibration)
 * plus Levenshtein + Indonesian Phonetic Soundex + Acoustic Similarity Guard for customer names.
 */
object VoiceActionRegistry {

    /**
     * Auto-scanned catalog of all actionable menus across JuBe HasBum (Hasil Bumi, Non-Operasional, Mode Toko).
     */
    val allActions: List<UiActionDescriptor> = listOf(
        // Modul Hasil Bumi (Existing)
        UiActionDescriptor(
            actionId = "hb_nota_eceran",
            moduleName = "Hasil Bumi",
            displayTitle = "Buat Nota Beli Eceran",
            samplePhrase = "Beli Cengkeh 15 kilo 145000 tunai print",
            isWriteAction = true
        ),
        UiActionDescriptor(
            actionId = "hb_nota_30",
            moduleName = "Hasil Bumi",
            displayTitle = "Buat Nota Timbang 30 Karung",
            samplePhrase = "Buka nota 30 karung untuk Pak Arman",
            isWriteAction = true
        ),
        UiActionDescriptor(
            actionId = "hb_nota_300",
            moduleName = "Hasil Bumi",
            displayTitle = "Buat Nota Timbang 300 Karung",
            samplePhrase = "Buka nota 300 karung borongan",
            isWriteAction = true
        ),
        UiActionDescriptor(
            actionId = "hb_penjualan_fifo",
            moduleName = "Hasil Bumi",
            displayTitle = "Catat Penjualan Hasil Bumi (FIFO)",
            samplePhrase = "Jual stok cengkeh 200 kilo ke PT Sumber",
            isWriteAction = true
        ),
        UiActionDescriptor(
            actionId = "hb_kasbon_utang",
            moduleName = "Hasil Bumi",
            displayTitle = "Catat Kasbon / Pelunasan Utang Piutang",
            samplePhrase = "Catat kasbon Pak Budi 500 ribu tunai",
            isWriteAction = true
        ),
        UiActionDescriptor(
            actionId = "hb_pengeluaran",
            moduleName = "Hasil Bumi",
            displayTitle = "Catat Pengeluaran Operasional",
            samplePhrase = "Catat pengeluaran bensin truk 250 ribu dari kas tunai",
            isWriteAction = true
        ),
        UiActionDescriptor(
            actionId = "hb_pemasukan_lain",
            moduleName = "Hasil Bumi",
            displayTitle = "Catat Pemasukan Lain / Pindah Saldo",
            samplePhrase = "Catat pemasukan bunga bank 100 ribu ke BRI",
            isWriteAction = true
        ),
        UiActionDescriptor(
            actionId = "hb_laporan_neraca",
            moduleName = "Hasil Bumi",
            displayTitle = "Buka Laporan Keuangan & Neraca",
            samplePhrase = "Buka laporan laba rugi dan neraca bulan ini",
            isWriteAction = false
        ),
        UiActionDescriptor(
            actionId = "hb_print_nota",
            moduleName = "Hasil Bumi",
            displayTitle = "Cetak / Print Nota Terakhir",
            samplePhrase = "Tunai print nota sekarang",
            isWriteAction = false
        ),

        // Modul 2: Keuangan Non-Operasional
        UiActionDescriptor(
            actionId = "nonops_capex",
            moduleName = "Non-Operasional",
            displayTitle = "Catat Investasi / Pembelian Aset (CAPEX)",
            samplePhrase = "Catat beli aset timbangan digital 2 juta dari bank",
            isWriteAction = true
        ),
        UiActionDescriptor(
            actionId = "nonops_prive",
            moduleName = "Non-Operasional",
            displayTitle = "Tarik Keuntungan Usaha (Prive)",
            samplePhrase = "Catat tarik prive 3 juta dari kas tunai",
            isWriteAction = true
        ),
        UiActionDescriptor(
            actionId = "nonops_pribadi",
            moduleName = "Non-Operasional",
            displayTitle = "Catat Pengeluaran Pribadi",
            samplePhrase = "Catat pengeluaran pribadi belanja rumah 300 ribu dompet pribadi",
            isWriteAction = true
        ),

        // Modul 3: Mode Toko (Penjualan Barang)
        UiActionDescriptor(
            actionId = "toko_pos_jual",
            moduleName = "Mode Toko",
            displayTitle = "Kasir Penjualan Barang (POS Toko)",
            samplePhrase = "Pak Budi beli semen 2 zak dan paku 1 kilo",
            isWriteAction = true
        ),
        UiActionDescriptor(
            actionId = "toko_cek_stok",
            moduleName = "Mode Toko",
            displayTitle = "Cek Stok Barang Toko",
            samplePhrase = "Cek sisa stok semen di toko",
            isWriteAction = false
        ),
        UiActionDescriptor(
            actionId = "toko_beli_stok",
            moduleName = "Mode Toko",
            displayTitle = "Catat Pembelian Stok Supplier",
            samplePhrase = "Buka menu pembelian stok supplier toko",
            isWriteAction = true
        ),
        UiActionDescriptor(
            actionId = "toko_surat_jalan",
            moduleName = "Mode Toko",
            displayTitle = "Buat & Print Surat Jalan",
            samplePhrase = "Buat surat jalan untuk pesanan Pak Budi",
            isWriteAction = true
        ),
        UiActionDescriptor(
            actionId = "toko_review_massal",
            moduleName = "Mode Toko",
            displayTitle = "Review & Approve Massal Karyawan",
            samplePhrase = "Buka daftar review penjualan karyawan toko",
            isWriteAction = true
        )
    )

    fun activeActionsForCalibration(lockedActionIds: Set<String>): List<UiActionDescriptor> =
        allActions.filterNot { lockedActionIds.contains(it.actionId) }

    fun findById(actionId: String): UiActionDescriptor? =
        allActions.firstOrNull { it.actionId == actionId }
}

/**
 * Similarity Guard detecting overly similar customer names, phonetic aliases, or voice signatures
 * so Hands-Free Voice Commands never confuse two customers (e.g. "Pak Budi" vs "Pak Budy" / "Pak Bodi").
 */
object CustomerSimilarityGuard {

    fun checkSimilarity(
        candidateName: String,
        candidateVoiceAlias: String,
        candidateAcousticVector: List<Float> = emptyList(),
        existingContacts: List<CustomerContact>,
        excludeContactId: String = ""
    ): SimilarityMatchWarning? {
        val cleanName = normalizeName(candidateName)
        val cleanAlias = normalizeName(candidateVoiceAlias.ifBlank { candidateName })
        if (cleanName.isEmpty()) return null

        var bestMatch: SimilarityMatchWarning? = null

        for (existing in existingContacts) {
            if (excludeContactId.isNotBlank() && existing.id == excludeContactId) continue
            val exName = normalizeName(existing.name)
            val exAlias = normalizeName(existing.voiceAlias.ifBlank { existing.name })
            if (exName.isEmpty()) continue

            val nameSim = combinedTextPhoneticSimilarity(cleanName, exName)
            val aliasSim = combinedTextPhoneticSimilarity(cleanAlias, exAlias)
            val crossSim = max(
                combinedTextPhoneticSimilarity(cleanAlias, exName),
                combinedTextPhoneticSimilarity(cleanName, exAlias)
            )

            val existingVec = parseAcousticSignature(existing.voiceSignature)
            val acousticSim = if (candidateAcousticVector.isNotEmpty() && existingVec.isNotEmpty()) {
                cosineSimilarity(candidateAcousticVector, existingVec)
            } else 0.0

            val maxScore = maxOf(nameSim, aliasSim, crossSim, acousticSim * 0.90)
            if (maxScore >= 0.78) {
                if (bestMatch == null || maxScore > bestMatch.similarityScore) {
                    bestMatch = SimilarityMatchWarning(
                        existingCustomerName = existing.name,
                        existingVoiceAlias = existing.voiceAlias,
                        similarityScore = maxScore,
                        message = "Nama atau pelafalan terlalu mirip dengan ${existing.name}. " +
                            "Harap gunakan nama panggilan pembeda agar tidak salah rekam saat perintah suara."
                    )
                }
            }
        }
        return bestMatch
    }

    fun combinedTextPhoneticSimilarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0

        val levSim = levenshteinSimilarity(a, b)
        val soundexA = indonesianSoundex(a)
        val soundexB = indonesianSoundex(b)
        val phoneticSim = if (soundexA == soundexB && soundexA.length >= 3) {
            1.0
        } else {
            levenshteinSimilarity(soundexA, soundexB)
        }
        return max(levSim, (levSim * 0.45) + (phoneticSim * 0.55))
    }

    fun levenshteinDistance(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        if (m == 0) return n
        if (n == 0) return m
        val dp = IntArray(n + 1) { it }
        for (i in 1..m) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..n) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[n]
    }

    fun levenshteinSimilarity(a: String, b: String): Double {
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 1.0
        return 1.0 - (levenshteinDistance(a, b).toDouble() / maxLen.toDouble())
    }

    /**
     * Indonesian-tuned phonetic normalization (merges y/i, f/p/v, c/k/q, j/z, u/o, removes duplicate letters).
     */
    fun indonesianSoundex(input: String): String {
        val cleaned = normalizeName(input)
            .replace("pak ", "")
            .replace("bu ", "")
            .replace("ibu ", "")
            .replace("bapak ", "")
            .replace("haji ", "")
            .replace("toko ", "")
            .replace("ud ", "")
            .replace(" ", "")
        if (cleaned.isEmpty()) return ""

        val mapped = buildString {
            for (ch in cleaned) {
                val c = when (ch) {
                    'a', 'e' -> 'A'
                    'i', 'y' -> 'I'
                    'o', 'u' -> 'U'
                    'p', 'f', 'v', 'b' -> 'B'
                    'c', 'k', 'q', 'g', 'x' -> 'K'
                    'd', 't' -> 'T'
                    's', 'z' -> 'S'
                    'j' -> 'J'
                    'm', 'n' -> 'N'
                    'l', 'r' -> 'R'
                    'h', 'w' -> continue
                    else -> ch.uppercaseChar()
                }
                if (isEmpty() || last() != c) append(c)
            }
        }
        return mapped
    }

    fun normalizeName(raw: String): String =
        raw.trim().lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()

    fun encodeAcousticSignature(vec: List<Float>): String =
        vec.joinToString(",") { String.format(java.util.Locale.US, "%.4f", it) }

    fun parseAcousticSignature(raw: String): List<Float> {
        if (raw.isBlank()) return emptyList()
        return raw.split(",").mapNotNull { it.trim().toFloatOrNull() }
    }

    fun cosineSimilarity(a: List<Float>, b: List<Float>): Double {
        val len = min(a.size, b.size)
        if (len == 0) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in 0 until len) {
            val av = a[i].toDouble()
            val bv = b[i].toDouble()
            dot += av * bv
            normA += av * av
            normB += bv * bv
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom <= 1e-9) 0.0 else (dot / denom).coerceIn(0.0, 1.0)
    }
}
