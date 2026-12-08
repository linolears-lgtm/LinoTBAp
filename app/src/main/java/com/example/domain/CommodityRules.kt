package com.example.domain

import com.example.data.model.CommodityConfig
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object CommodityRules {
    val defaultCommodityConfigs: List<CommodityConfig> = listOf(
        CommodityConfig(id = "default_cengkeh", name = "Cengkeh", sackThresholdKg = 80.0, autoSackTareKg = 0.0),
        CommodityConfig(id = "default_tangkai_cengkeh", name = "Tangkai Cengkeh", sackThresholdKg = 50.0, autoSackTareKg = 0.0),
        CommodityConfig(id = "default_kopra", name = "Kopra", sackThresholdKg = 90.0, autoSackTareKg = 0.0),
        CommodityConfig(id = "default_coklat", name = "Coklat", sackThresholdKg = 90.0, autoSackTareKg = 0.0),
        CommodityConfig(id = "default_pala", name = "Pala", sackThresholdKg = 80.0, autoSackTareKg = 0.0),
        CommodityConfig(id = "default_bunga_pala", name = "Bunga Pala", sackThresholdKg = 30.0, autoSackTareKg = 0.0),
        CommodityConfig(id = "default_daging_pala", name = "Daging Pala", sackThresholdKg = 40.0, autoSackTareKg = 0.0),
        CommodityConfig(id = "default_kupas_botak", name = "Kupas Botak", sackThresholdKg = 40.0, autoSackTareKg = 0.0),
        CommodityConfig(id = "default_kupas_babi", name = "Kupas Babi", sackThresholdKg = 40.0, autoSackTareKg = 0.0),
        CommodityConfig(id = "default_arang", name = "Arang", sackThresholdKg = 60.0, autoSackTareKg = 0.0),
        CommodityConfig(id = "default_merica", name = "Merica", sackThresholdKg = 90.0, autoSackTareKg = 0.0),
        CommodityConfig(id = "default_kopi", name = "Kopi", sackThresholdKg = 80.0, autoSackTareKg = 0.0),
        CommodityConfig(id = "default_lainnya", name = "Lainnya", sackThresholdKg = 90.0, autoSackTareKg = 0.0)
    )

    val defaultCommodities: List<String> = defaultCommodityConfigs.map { it.name }

    fun resolveConfig(
        commodityName: String,
        configs: List<CommodityConfig>
    ): CommodityConfig? {
        val target = commodityName.trim().lowercase(Locale("id", "ID"))
        if (target.isEmpty()) return null
        return configs.firstOrNull { it.name.trim().lowercase(Locale("id", "ID")) == target }
    }

    fun sackThresholdKg(
        commodityName: String,
        configs: List<CommodityConfig> = defaultCommodityConfigs
    ): Double {
        val configured = resolveConfig(commodityName, configs)
        if (configured != null && configured.sackThresholdKg > 0.0) {
            return configured.sackThresholdKg
        }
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

    fun autoSackTareKg(
        commodityName: String,
        configs: List<CommodityConfig> = emptyList()
    ): Double {
        return resolveConfig(commodityName, configs)?.autoSackTareKg?.coerceAtLeast(0.0) ?: 0.0
    }

    fun sacksForSingleWeight(weightKg: Double, thresholdKg: Double): Int {
        if (weightKg <= 0.0) return 0
        val limit = if (thresholdKg > 0.0) thresholdKg else 90.0
        return if (weightKg > limit) 2 else 1
    }

    fun calculateTotalSacks(weights: List<Double>, thresholdKg: Double): Int {
        return weights.sumOf { sacksForSingleWeight(it, thresholdKg) }
    }

    fun parseDecimalInput(raw: String): Double {
        val cleaned = raw.trim().replace(',', '.')
        if (cleaned.isEmpty() || cleaned == ".") return 0.0
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    }

    fun sanitizeDecimalString(raw: String, maxLength: Int = 12): String {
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
        return sb.toString().take(maxLength)
    }
}

object Formatters {
    private val indonesianLocale = Locale("id", "ID")
    private val monthShortNames = listOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
    )

    private val weightFormat = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat {
            val symbols = DecimalFormatSymbols(indonesianLocale).apply {
                groupingSeparator = '.'
                decimalSeparator = ','
            }
            return DecimalFormat("#,##0.##", symbols)
        }
    }

    private val rupiahFormat = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat {
            val symbols = DecimalFormatSymbols(indonesianLocale).apply {
                groupingSeparator = '.'
                decimalSeparator = ','
            }
            return DecimalFormat("#,##0", symbols)
        }
    }

    private val dateTimeFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("dd MMM yyyy, HH:mm", indonesianLocale)
    }

    private val dateShortFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("dd/MM/yyyy", indonesianLocale)
    }

    fun formatKg(value: Double): String = "${weightFormat.get()!!.format(value)} kg"

    fun formatSignedKg(value: Double): String {
        val prefix = when {
            value > 0.0001 -> "+"
            value < -0.0001 -> "-"
            else -> ""
        }
        return "$prefix${weightFormat.get()!!.format(abs(value))} kg"
    }

    fun formatWeightPlain(value: Double): String = weightFormat.get()!!.format(value)

    fun formatRupiah(value: Double): String {
        val rounded = value.roundToLong()
        val formatted = rupiahFormat.get()!!.format(abs(rounded))
        return if (rounded < 0L) "-Rp $formatted" else "Rp $formatted"
    }

    fun formatDateTime(epochMillis: Long): String =
        dateTimeFormat.get()!!.format(Date(epochMillis))

    fun formatDateShort(epochMillis: Long): String =
        dateShortFormat.get()!!.format(Date(epochMillis))

    fun formatMonthYear(monthZeroBased: Int, year: Int): String {
        val label = monthShortNames.getOrElse(monthZeroBased.coerceIn(0, 11)) { "Jan" }
        return "$label $year"
    }
}
