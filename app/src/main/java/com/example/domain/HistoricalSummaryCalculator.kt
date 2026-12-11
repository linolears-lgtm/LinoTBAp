package com.example.domain

import com.example.data.model.SyncedSale
import com.example.data.model.SyncedTransaction
import java.util.Calendar
import java.util.Locale

enum class HistoricalTimePreset(val label: String, val monthsBack: Int?) {
    ONE_MONTH("1 Bln", 1),
    THREE_MONTHS("3 Bln", 3),
    SIX_MONTHS("6 Bln", 6),
    TWELVE_MONTHS("12 Bln", 12),
    ALL("Semua", null),
    CUSTOM("Custom", null)
}

enum class HistoricalTxScope(val label: String) {
    PURCHASE("Pembelian"),
    SALE("Penjualan"),
    ALL("Semua")
}

data class HistoricalRecordItem(
    val id: String,
    val isPurchase: Boolean,
    val dateMillis: Long,
    val partyName: String,
    val commodityName: String,
    val weightKg: Double,
    val pricePerKg: Double,
    val totalAmount: Double,
    val paymentSummary: String,
    val purchase: SyncedTransaction? = null,
    val sale: SyncedSale? = null
)

data class HistoricalSummaryResult(
    val totalWeightKg: Double = 0.0,
    val totalAmount: Double = 0.0,
    val transactionCount: Int = 0,
    val avgPricePerKg: Double = 0.0,
    val startMillis: Long? = null,
    val endMillis: Long? = null,
    val items: List<HistoricalRecordItem> = emptyList()
)

object HistoricalSummaryCalculator {
    private val idLocale = Locale("id", "ID")

    /**
     * Resolves inclusive [startMillis, endMillis] range for a given preset or custom dates.
     */
    fun resolveDateRange(
        preset: HistoricalTimePreset,
        customStartMillis: Long?,
        customEndMillis: Long?,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<Long?, Long?> {
        return when (preset) {
            HistoricalTimePreset.ALL -> null to null
            HistoricalTimePreset.CUSTOM -> {
                val start = customStartMillis?.let { startOfDayMillis(it) }
                val end = customEndMillis?.let { endOfDayMillis(it) }
                if (start != null && end != null && start > end) {
                    startOfDayMillis(customEndMillis) to endOfDayMillis(customStartMillis)
                } else {
                    start to end
                }
            }
            else -> {
                val months = preset.monthsBack ?: return null to null
                val end = endOfDayMillis(nowMillis)
                val cal = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    add(Calendar.MONTH, -months)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                cal.timeInMillis to end
            }
        }
    }

    fun startOfDayMillis(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun endOfDayMillis(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    fun compute(
        purchases: List<SyncedTransaction>,
        sales: List<SyncedSale>,
        scope: HistoricalTxScope,
        selectedCommodity: String?,
        selectedParty: String?,
        preset: HistoricalTimePreset,
        customStartMillis: Long? = null,
        customEndMillis: Long? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): HistoricalSummaryResult {
        val (startMillis, endMillis) = resolveDateRange(
            preset = preset,
            customStartMillis = customStartMillis,
            customEndMillis = customEndMillis,
            nowMillis = nowMillis
        )
        val commodityFilter = selectedCommodity?.trim()?.lowercase(idLocale).orEmpty()
        val partyFilter = selectedParty?.trim()?.lowercase(idLocale).orEmpty()

        val unified = mutableListOf<HistoricalRecordItem>()

        if (scope == HistoricalTxScope.PURCHASE || scope == HistoricalTxScope.ALL) {
            purchases.forEach { synced ->
                val tx = synced.transaction
                val millis = tx.transactionDateMillis
                if (startMillis != null && millis < startMillis) return@forEach
                if (endMillis != null && millis > endMillis) return@forEach
                if (commodityFilter.isNotEmpty() &&
                    tx.commodityName.trim().lowercase(idLocale) != commodityFilter
                ) return@forEach
                if (partyFilter.isNotEmpty() &&
                    tx.sellerName.trim().lowercase(idLocale) != partyFilter
                ) return@forEach

                val payParts = buildList {
                    if (tx.cashPaid > 0.5) add("Tunai")
                    if (tx.bankPaid > 0.5) add("Bank")
                    if (tx.settledAmount > 0.5) add("Potong Saldo")
                    if (tx.unpaidAmount > 0.5) add("Belum Lunas")
                }

                unified += HistoricalRecordItem(
                    id = "buy_${tx.id.ifBlank { millis.toString() }}",
                    isPurchase = true,
                    dateMillis = millis,
                    partyName = tx.sellerName.ifBlank { "Tanpa Nama" },
                    commodityName = tx.commodityName.ifBlank { "-" },
                    weightKg = tx.netWeightKg.coerceAtLeast(0.0),
                    pricePerKg = tx.pricePerKg.coerceAtLeast(0.0),
                    totalAmount = tx.totalPrice.coerceAtLeast(0.0),
                    paymentSummary = payParts.joinToString(" + ").ifBlank { "Lunas" },
                    purchase = synced
                )
            }
        }

        if (scope == HistoricalTxScope.SALE || scope == HistoricalTxScope.ALL) {
            sales.forEach { synced ->
                val sale = synced.sale
                val millis = sale.saleDateMillis
                if (startMillis != null && millis < startMillis) return@forEach
                if (endMillis != null && millis > endMillis) return@forEach
                if (commodityFilter.isNotEmpty() &&
                    sale.commodityName.trim().lowercase(idLocale) != commodityFilter
                ) return@forEach
                if (partyFilter.isNotEmpty() &&
                    sale.buyerName.trim().lowercase(idLocale) != partyFilter
                ) return@forEach

                val payParts = buildList {
                    if (sale.cashReceived > 0.5) add("Tunai")
                    if (sale.bankReceived > 0.5) add("Bank")
                    if (sale.settledAmount > 0.5) add("Potong Saldo")
                    if (sale.unpaidAmount > 0.5) add("Piutang")
                }

                unified += HistoricalRecordItem(
                    id = "sell_${sale.id.ifBlank { millis.toString() }}",
                    isPurchase = false,
                    dateMillis = millis,
                    partyName = sale.buyerName.ifBlank { "Tanpa Nama" },
                    commodityName = sale.commodityName.ifBlank { "-" },
                    weightKg = sale.actualSoldKg.coerceAtLeast(0.0),
                    pricePerKg = sale.sellPricePerKg.coerceAtLeast(0.0),
                    totalAmount = sale.totalRevenue.coerceAtLeast(0.0),
                    paymentSummary = payParts.joinToString(" + ").ifBlank { "Lunas" },
                    sale = synced
                )
            }
        }

        val sorted = unified.sortedByDescending { it.dateMillis }
        val totalWeight = sorted.sumOf { it.weightKg }
        val totalAmount = sorted.sumOf { it.totalAmount }
        val avgPrice = if (totalWeight > 0.0001) totalAmount / totalWeight else 0.0

        return HistoricalSummaryResult(
            totalWeightKg = totalWeight,
            totalAmount = totalAmount,
            transactionCount = sorted.size,
            avgPricePerKg = avgPrice,
            startMillis = startMillis,
            endMillis = endMillis,
            items = sorted
        )
    }
}

/**
 * Determines whether the user should be reminded & guided to sync data to Google Sheets
 * once total transaction volume exceeds 100 records.
 */
fun shouldTriggerSheetsSyncReminder(
    totalTransactionCount: Int,
    isDriveConnected: Boolean,
    lastSyncMillis: Long,
    nowMillis: Long = System.currentTimeMillis(),
    staleWindowMillis: Long = 7L * 24L * 60L * 60L * 1000L
): Boolean {
    if (totalTransactionCount <= 100) return false
    if (!isDriveConnected || lastSyncMillis <= 0L) return true
    return (nowMillis - lastSyncMillis) > staleWindowMillis
}
