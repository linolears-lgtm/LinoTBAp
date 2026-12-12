package com.example.domain

import com.example.data.model.SalesTransaction
import com.example.data.model.WeighingTransaction
import kotlin.math.abs

enum class CommodityHistoryTypeFilter(val label: String) {
    ALL("Semua"),
    PURCHASE("Beli (Masuk)"),
    SALE("Jual (Keluar)"),
    VARIANCE_ONLY("Ada Selisih")
}

data class CommodityStockLedgerRow(
    val stableKey: String,
    val dateMillis: Long,
    val isPurchase: Boolean,
    val partyName: String,
    val inKg: Double,
    val outStockKg: Double,
    val actualSoldKg: Double,
    val varianceKg: Double,
    val pricePerKg: Double,
    val totalRp: Double,
    val fifoCostRp: Double,
    val runningStockKg: Double,
    val sackCount: Long = 0L,
    val sourcePurchase: WeighingTransaction? = null,
    val sourceSale: SalesTransaction? = null
) {
    val hasVariance: Boolean get() = abs(varianceKg) > 0.0001
}

data class CommodityStockLedgerSummary(
    val commodityName: String,
    val rows: List<CommodityStockLedgerRow>,
    val totalInKg: Double,
    val totalOutStockKg: Double,
    val totalActualSoldKg: Double,
    val totalVarianceKg: Double,
    val closingStockKg: Double,
    val closingInventoryValueRp: Double,
    val weightedAvgCostPerKg: Double
)

/**
 * Pure domain engine building a chronological stock ledger for a single Hasil Bumi commodity
 * (Purchases in Kg, Sales stock out Kg, actual sold Kg, shrinkage/surplus variance, running stock,
 * and exact FIFO closing valuation).
 */
object CommodityStockHistoryEngine {

    private data class ChronEvent(
        val timestampMillis: Long,
        val sortPriority: Int,
        val purchase: WeighingTransaction? = null,
        val sale: SalesTransaction? = null
    )

    private fun normalizeKey(name: String): String = name.trim().lowercase(java.util.Locale("id", "ID"))

    fun buildLedger(
        commodityName: String,
        purchases: List<WeighingTransaction>,
        sales: List<SalesTransaction>
    ): CommodityStockLedgerSummary {
        val cleanKey = normalizeKey(commodityName)
        val matchingPurchases = purchases.filter {
            normalizeKey(it.commodityName) == cleanKey
        }
        val matchingSales = sales.filter {
            normalizeKey(it.commodityName) == cleanKey
        }

        val events = mutableListOf<ChronEvent>()
        matchingPurchases.forEach { tx ->
            events += ChronEvent(
                timestampMillis = tx.transactionDateMillis,
                sortPriority = 0, // purchases before sales at identical timestamp
                purchase = tx
            )
        }
        matchingSales.forEach { s ->
            events += ChronEvent(
                timestampMillis = s.saleDateMillis,
                sortPriority = 1,
                sale = s
            )
        }
        events.sortWith(compareBy<ChronEvent> { it.timestampMillis }.thenBy { it.sortPriority })

        var runningStock = 0.0
        val rows = mutableListOf<CommodityStockLedgerRow>()
        events.forEachIndexed { idx, ev ->
            val tx = ev.purchase
            val sale = ev.sale
            if (tx != null) {
                val inKg = tx.netWeightKg.coerceAtLeast(0.0)
                runningStock += inKg
                rows += CommodityStockLedgerRow(
                    stableKey = "hb_buy_${tx.id.ifBlank { idx.toString() }}_${tx.transactionDateMillis}",
                    dateMillis = tx.transactionDateMillis,
                    isPurchase = true,
                    partyName = tx.sellerName.ifBlank { "-" },
                    inKg = inKg,
                    outStockKg = 0.0,
                    actualSoldKg = 0.0,
                    varianceKg = 0.0,
                    pricePerKg = tx.pricePerKg,
                    totalRp = tx.totalPrice,
                    fifoCostRp = tx.totalPrice,
                    runningStockKg = runningStock,
                    sackCount = tx.sackCount,
                    sourcePurchase = tx
                )
            } else if (sale != null) {
                val outKg = sale.stockSoldKg.coerceAtLeast(0.0)
                runningStock -= outKg
                rows += CommodityStockLedgerRow(
                    stableKey = "hb_sell_${sale.id.ifBlank { idx.toString() }}_${sale.saleDateMillis}",
                    dateMillis = sale.saleDateMillis,
                    isPurchase = false,
                    partyName = sale.buyerName.ifBlank { "-" },
                    inKg = 0.0,
                    outStockKg = outKg,
                    actualSoldKg = sale.actualSoldKg.coerceAtLeast(0.0),
                    varianceKg = sale.varianceKg,
                    pricePerKg = sale.sellPricePerKg,
                    totalRp = sale.totalRevenue,
                    fifoCostRp = sale.fifoCostTotal,
                    runningStockKg = runningStock,
                    sackCount = sale.sackCount,
                    sourceSale = sale
                )
            }
        }

        // Reuse exact FifoCalculator valuation so numbers always match Buku Besar & Neraca 100%
        val fifoSummary = FifoCalculator
            .computeAllCommodityStocks(matchingPurchases, matchingSales)
            .firstOrNull()

        val totalIn = matchingPurchases.sumOf { it.netWeightKg.coerceAtLeast(0.0) }
        val totalOut = matchingSales.sumOf { it.stockSoldKg.coerceAtLeast(0.0) }
        val totalActual = matchingSales.sumOf { it.actualSoldKg.coerceAtLeast(0.0) }
        val totalVar = matchingSales.sumOf { it.varianceKg }
        val closingStock = fifoSummary?.remainingStockKg ?: (totalIn - totalOut).coerceAtLeast(0.0)
        val closingVal = fifoSummary?.inventoryValueRp ?: 0.0
        val avgCost = if (closingStock > 0.0001) closingVal / closingStock else 0.0

        return CommodityStockLedgerSummary(
            commodityName = commodityName.trim(),
            rows = rows,
            totalInKg = totalIn,
            totalOutStockKg = totalOut,
            totalActualSoldKg = totalActual,
            totalVarianceKg = totalVar,
            closingStockKg = closingStock,
            closingInventoryValueRp = closingVal,
            weightedAvgCostPerKg = avgCost
        )
    }

    fun filterRows(
        rows: List<CommodityStockLedgerRow>,
        startDateMillis: Long? = null,
        endDateMillis: Long? = null,
        partyQuery: String = "",
        typeFilter: CommodityHistoryTypeFilter = CommodityHistoryTypeFilter.ALL
    ): List<CommodityStockLedgerRow> {
        val cleanQ = partyQuery.trim().lowercase()
        return rows.filter { row ->
            val dateOk = (startDateMillis == null || row.dateMillis >= startDateMillis) &&
                (endDateMillis == null || row.dateMillis <= endDateMillis)
            val partyOk = cleanQ.isEmpty() || row.partyName.lowercase().contains(cleanQ)
            val typeOk = when (typeFilter) {
                CommodityHistoryTypeFilter.ALL -> true
                CommodityHistoryTypeFilter.PURCHASE -> row.isPurchase
                CommodityHistoryTypeFilter.SALE -> !row.isPurchase
                CommodityHistoryTypeFilter.VARIANCE_ONLY -> row.hasVariance
            }
            dateOk && partyOk && typeOk
        }
    }
}
