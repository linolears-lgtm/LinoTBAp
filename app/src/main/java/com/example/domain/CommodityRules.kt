package com.example.domain

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

object CommodityRules {
    val defaultCommodities: List<String> = listOf(
        "Cengkeh",
        "Tangkai Cengkeh",
        "Kopra",
        "Coklat",
        "Pala",
        "Bunga Pala",
        "Daging Pala",
        "Kupas Botak",
        "Kupas Babi",
        "Arang",
        "Merica",
        "Kopi",
        "Lainnya"
    )

    /**
     * Batas berat per 1 karung sesuai ketentuan komoditas:
     * - Bunga Pala: 30 kg
     * - Daging Pala, Kupas Botak, Kupas Babi: 40 kg
     * - Tangkai Cengkeh: 50 kg
     * - Arang: 60 kg
     * - Cengkeh, Pala, Kopi: 80 kg
     * - Kopra, Coklat, Merica, dan barang lainnya: 90 kg
     */
    fun sackThresholdKg(commodityName: String): Double {
        return when (commodityName.trim().lowercase(Locale("id", "ID"))) {
            "bunga pala" -> 30.0
            "daging pala", "kupas botak", "kupas babi" -> 40.0
            "tangkai cengkeh" -> 50.0
            "arang" -> 60.0
            "cengkeh", "pala", "kopi" -> 80.0
            "kopra", "coklat", "merica" -> 90.0
            else -> 90.0
        }
    }

    /**
     * Menghitung jumlah karung dari satu kotak timbangan:
     * - <= 0.0 -> 0 karung
     * - > 0.0 s.d. <= batas -> 1 karung
     * - > batas -> 2 karung
     */
    fun sacksForSingleWeight(weightKg: Double, commodityName: String): Int {
        if (weightKg <= 0.0) return 0
        val limit = sackThresholdKg(commodityName)
        return if (weightKg > limit) 2 else 1
    }

    fun calculateTotalSacks(weights: List<Double>, commodityName: String): Int {
        return weights.sumOf { sacksForSingleWeight(it, commodityName) }
    }

    fun parseDecimalInput(raw: String): Double {
        val cleaned = raw.trim().replace(',', '.')
        if (cleaned.isEmpty() || cleaned == ".") return 0.0
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    }

    fun sanitizeDecimalString(raw: String): String {
        val normalized = raw.replace(',', '.')
        val sb = StringBuilder()
        var hasDot = false
        for (ch in normalized) {
            when {
                ch.isDigit() -> sb.append(ch)
                ch == '.' && !hasDot -> {
                    if (sb.isEmpty()) sb.append('0')
                    sb.append('.')
                    hasDot = true
                }
            }
        }
        return sb.toString().take(8)
    }
}

object Formatters {
    private val indonesianLocale = Locale("id", "ID")
    private val symbols = DecimalFormatSymbols(indonesianLocale).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }
    private val weightFormat = DecimalFormat("#,##0.##", symbols)
    private val rupiahFormat = DecimalFormat("#,##0", symbols)

    fun formatKg(value: Double): String = "${weightFormat.format(value)} kg"

    fun formatWeightPlain(value: Double): String = weightFormat.format(value)

    fun formatRupiah(value: Double): String = "Rp ${rupiahFormat.format(value.roundToLong())}"

    fun formatDateTime(epochMillis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm", indonesianLocale)
        return sdf.format(Date(epochMillis))
    }

    fun formatDateShort(epochMillis: Long): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy", indonesianLocale)
        return sdf.format(Date(epochMillis))
    }

    fun formatDateLong(epochMillis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy", indonesianLocale)
        return sdf.format(Date(epochMillis))
    }
}
