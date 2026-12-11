package com.example.domain

import com.example.data.model.CommodityConfig
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round

enum class ThousandRoundingMode(
    val shortLabel: String,
    val description: String
) {
    NONE("Asli", "Tanpa pembulatan"),
    DOWN("Bulat Bawah", "Bulatkan turun ke ribuan terdekat"),
    UP("Bulat Atas", "Bulatkan naik ke ribuan terdekat")
}

enum class PaymentFlowSelection {
    UNSELECTED,
    FULL_CASH,
    FULL_BANK,
    NOT_FULLY_PAID
}

data class RoundingBreakdown(
    val rawSubtotal: Double,
    val roundingAdjustment: Double,
    val finalTotal: Double
) {
    val hasRounding: Boolean
        get() = abs(roundingAdjustment) >= 0.5
}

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

    fun applyThousandRounding(amount: Double, mode: ThousandRoundingMode): Double {
        if (!amount.isFinite() || amount <= 0.0) return 0.0
        val normalized = round(amount * 100.0) / 100.0
        return when (mode) {
            ThousandRoundingMode.NONE -> normalized
            ThousandRoundingMode.DOWN -> floor(normalized / 1000.0) * 1000.0
            ThousandRoundingMode.UP -> ceil(normalized / 1000.0) * 1000.0
        }
    }

    /**
     * Returns true when [amount] has sub-thousand digits (hundreds/tens/units/cents),
     * e.g., 129,210 or 50,050, meaning thousand rounding may be helpful.
     */
    fun needsThousandRounding(amount: Double): Boolean {
        if (!amount.isFinite() || amount <= 0.0) return false
        val normalized = round(amount * 100.0) / 100.0
        val remainder = normalized % 1000.0
        return remainder >= 0.5 && (1000.0 - remainder) >= 0.5
    }

    fun resolveRoundingBreakdown(rawSubtotal: Double, finalTotal: Double): RoundingBreakdown {
        val normalizedSub = if (rawSubtotal.isFinite() && rawSubtotal > 0.0) {
            round(rawSubtotal * 100.0) / 100.0
        } else {
            0.0
        }
        val normalizedFinal = if (finalTotal.isFinite() && finalTotal > 0.0) {
            round(finalTotal * 100.0) / 100.0
        } else {
            0.0
        }
        val diff = round((normalizedFinal - normalizedSub) * 100.0) / 100.0
        return RoundingBreakdown(
            rawSubtotal = normalizedSub,
            roundingAdjustment = if (abs(diff) >= 0.5) diff else 0.0,
            finalTotal = normalizedFinal
        )
    }

    fun parseDecimalInput(raw: String): Double {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return 0.0
        // If input contains both ',' and '.', treat ',' as thousand separator and '.' as decimal
        val cleaned = when {
            trimmed.contains(',') && trimmed.contains('.') -> trimmed.replace(",", "")
            // Multiple commas (e.g. 1,000,000) are thousand separators
            trimmed.count { it == ',' } > 1 -> trimmed.replace(",", "")
            else -> trimmed.replace(',', '.')
        }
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

    /**
     * Sanitizes currency input where commas are visual thousand separators (stripped)
     * and a single '.' introduces up to 2 decimal digits.
     */
    fun sanitizeCurrencyInput(raw: String, maxLength: Int = 15): String {
        val sb = StringBuilder()
        var hasDot = false
        var decimalDigits = 0
        for (ch in raw) {
            when {
                ch.isDigit() -> {
                    if (hasDot) {
                        if (decimalDigits < 2) {
                            sb.append(ch)
                            decimalDigits++
                        }
                    } else {
                        sb.append(ch)
                    }
                }
                ch == '.' && !hasDot -> {
                    if (sb.isEmpty()) sb.append('0')
                    sb.append('.')
                    hasDot = true
                }
                ch == ',' -> Unit // Ignore visual grouping commas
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

    private val commaGroupingSymbols: DecimalFormatSymbols
        get() = DecimalFormatSymbols(Locale.US).apply {
            groupingSeparator = ','
            decimalSeparator = '.'
        }

    private val weightFormat = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat =
            DecimalFormat("#,##0.##", commaGroupingSymbols)
    }

    private val inputDecimalFormat = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat =
            DecimalFormat("0.##", commaGroupingSymbols).apply {
                isGroupingUsed = false
            }
    }

    private val rupiahFormat = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat =
            DecimalFormat("#,##0.00", commaGroupingSymbols)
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

    fun formatInputDecimal(value: Double): String {
        if (!value.isFinite() || value <= 0.0) return ""
        return inputDecimalFormat.get()!!.format(value)
    }

    fun formatCurrencyForInput(value: Double): String {
        if (!value.isFinite() || value <= 0.0) return ""
        val normalized = round(value * 100.0) / 100.0
        val whole = normalized.toLong()
        return if (abs(normalized - whole.toDouble()) < 0.005) {
            whole.toString()
        } else {
            String.format(Locale.US, "%.2f", normalized)
        }
    }

    fun formatRupiah(value: Double): String {
        val normalized = if (value.isFinite()) round(value * 100.0) / 100.0 else 0.0
        if (abs(normalized) < 0.005) {
            return "Rp 0.00"
        }
        val formatted = rupiahFormat.get()!!.format(abs(normalized))
        return if (normalized < 0.0) "-Rp $formatted" else "Rp $formatted"
    }

    fun formatSignedRupiah(value: Double): String {
        val normalized = if (value.isFinite()) round(value * 100.0) / 100.0 else 0.0
        if (abs(normalized) < 0.005) {
            return "Rp 0.00"
        }
        val formatted = rupiahFormat.get()!!.format(abs(normalized))
        return if (normalized > 0.0) "+Rp $formatted" else "-Rp $formatted"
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
