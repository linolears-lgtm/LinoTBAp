package com.example.domain

import com.example.data.model.SalesTransaction
import com.example.data.model.WeighingTransaction
import java.util.Locale
import kotlin.math.min

data class FifoLayer(
    val purchaseId: String,
    val dateMillis: Long,
    val remainingKg: Double,
    val pricePerKg: Double
)

data class FifoConsumption(
    val usedKg: Double,
    val pricePerKg: Double,
    val cost: Double
)

data class FifoCalculationResult(
    val totalCost: Double,
    val consumedLayers: List<FifoConsumption>,
    val breakdownSummary: String,
    val availableBeforeSaleKg: Double,
    val availableBeforeSaleValueRp: Double = 0.0,
    val shortageKg: Double
) {
    val consumedKg: Double
        get() = consumedLayers.sumOf { it.usedKg }

    val averageSelectedCostPerKg: Double
        get() = if (consumedKg > 0.00001) totalCost / consumedKg else 0.0

    val availableAverageCostPerKg: Double
        get() = if (availableBeforeSaleKg > 0.00001) availableBeforeSaleValueRp / availableBeforeSaleKg else 0.0
}

data class CommodityStockSummary(
    val commodityName: String,
    val totalPurchasedKg: Double,
    val totalStockSoldKg: Double,
    val remainingStockKg: Double,
    val inventoryValueRp: Double,
    val totalVarianceKg: Double,
    val remainingLayers: List<FifoLayer>
)

object FifoCalculator {

    private val idLocale = Locale("id", "ID")

    private fun normalize(name: String): String = name.trim().lowercase(idLocale)

    /**
     * Computes remaining FIFO purchase layers for a single commodity by ordering all
     * purchases chronologically (oldest first) and consuming each historical sale's
     * `stockSoldKg` (never `varianceKg`) in chronological order.
     */
    fun computeRemainingLayers(
        commodityName: String,
        purchases: List<WeighingTransaction>,
        sales: List<SalesTransaction>
    ): List<FifoLayer> {
        val target = normalize(commodityName)
        if (target.isEmpty()) return emptyList()

        val sortedPurchases = purchases
            .filter { normalize(it.commodityName) == target && it.netWeightKg > 0.0 }
            .sortedWith(compareBy<WeighingTransaction> { it.transactionDateMillis }.thenBy { it.id })

        val layers = sortedPurchases.map { tx ->
            MutableLayer(
                purchaseId = tx.id,
                dateMillis = tx.transactionDateMillis,
                remainingKg = tx.netWeightKg,
                pricePerKg = tx.pricePerKg
            )
        }.toMutableList()

        val sortedSales = sales
            .filter { normalize(it.commodityName) == target && it.stockSoldKg > 0.0 }
            .sortedWith(compareBy<SalesTransaction> { it.saleDateMillis }.thenBy { it.id })

        for (sale in sortedSales) {
            var toConsume = sale.stockSoldKg
            for (layer in layers) {
                if (toConsume <= EPSILON) break
                if (layer.remainingKg <= EPSILON) continue
                val take = min(layer.remainingKg, toConsume)
                layer.remainingKg -= take
                toConsume -= take
            }
        }

        return layers
            .filter { it.remainingKg > EPSILON }
            .map {
                FifoLayer(
                    purchaseId = it.purchaseId,
                    dateMillis = it.dateMillis,
                    remainingKg = it.remainingKg,
                    pricePerKg = it.pricePerKg
                )
            }
    }

    /**
     * Calculates FIFO COGS for a prospective sale of `stockSoldKg` against remaining layers.
     * Note: `stockSoldKg` (Jual Stok) is the sole deduction basis for inventory & FIFO cost;
     * shrinkage/surplus (`actualSoldKg - stockSoldKg`) does not modify stock layers.
     */
    fun calculateFifoForSale(
        commodityName: String,
        stockSoldKg: Double,
        purchases: List<WeighingTransaction>,
        existingSales: List<SalesTransaction>
    ): FifoCalculationResult {
        val layers = computeRemainingLayers(commodityName, purchases, existingSales)
        val availableBefore = layers.sumOf { it.remainingKg }
        val availableBeforeValue = layers.sumOf { it.remainingKg * it.pricePerKg }

        if (stockSoldKg <= EPSILON) {
            return FifoCalculationResult(
                totalCost = 0.0,
                consumedLayers = emptyList(),
                breakdownSummary = "",
                availableBeforeSaleKg = availableBefore,
                availableBeforeSaleValueRp = availableBeforeValue,
                shortageKg = 0.0
            )
        }

        val consumed = mutableListOf<FifoConsumption>()
        var remainingToAllocate = stockSoldKg

        for (layer in layers) {
            if (remainingToAllocate <= EPSILON) break
            val take = min(layer.remainingKg, remainingToAllocate)
            if (take > EPSILON) {
                consumed += FifoConsumption(
                    usedKg = take,
                    pricePerKg = layer.pricePerKg,
                    cost = take * layer.pricePerKg
                )
                remainingToAllocate -= take
            }
        }

        val shortage = if (remainingToAllocate > EPSILON) remainingToAllocate else 0.0
        val totalCost = consumed.sumOf { it.cost }

        // Group adjacent/identical price tiers cleanly while preserving chronological order
        val mergedLines = mutableListOf<FifoConsumption>()
        for (item in consumed) {
            val last = mergedLines.lastOrNull()
            if (last != null && kotlin.math.abs(last.pricePerKg - item.pricePerKg) < 0.01) {
                val combinedKg = last.usedKg + item.usedKg
                mergedLines[mergedLines.lastIndex] = last.copy(
                    usedKg = combinedKg,
                    cost = combinedKg * last.pricePerKg
                )
            } else {
                mergedLines += item
            }
        }

        val summaryParts = mergedLines.map { tier ->
            "${Formatters.formatWeightPlain(tier.usedKg)} kg @ ${Formatters.formatRupiah(tier.pricePerKg)}"
        }.toMutableList()
        if (shortage > EPSILON) {
            summaryParts += "${Formatters.formatWeightPlain(shortage)} kg (melebihi stok tercatat)"
        }
        val summary = summaryParts.joinToString(" + ").take(980)

        return FifoCalculationResult(
            totalCost = totalCost,
            consumedLayers = mergedLines,
            breakdownSummary = summary,
            availableBeforeSaleKg = availableBefore,
            availableBeforeSaleValueRp = availableBeforeValue,
            shortageKg = shortage
        )
    }

    /**
     * Summarizes FIFO remaining stock, valuation, and accumulated variance per commodity.
     */
    fun computeAllCommodityStocks(
        purchases: List<WeighingTransaction>,
        sales: List<SalesTransaction>
    ): List<CommodityStockSummary> {
        val displayNames = linkedMapOf<String, String>()
        purchases.forEach { tx ->
            val key = normalize(tx.commodityName)
            if (key.isNotEmpty() && key !in displayNames) {
                displayNames[key] = tx.commodityName.trim()
            }
        }
        sales.forEach { sale ->
            val key = normalize(sale.commodityName)
            if (key.isNotEmpty() && key !in displayNames) {
                displayNames[key] = sale.commodityName.trim()
            }
        }

        return displayNames.map { (key, displayName) ->
            val commodityPurchases = purchases.filter { normalize(it.commodityName) == key }
            val commoditySales = sales.filter { normalize(it.commodityName) == key }
            val layers = computeRemainingLayers(displayName, commodityPurchases, commoditySales)
            val totalPurchased = commodityPurchases.sumOf { it.netWeightKg }
            val totalSoldStock = commoditySales.sumOf { it.stockSoldKg }
            val remainingKg = layers.sumOf { it.remainingKg }
            val inventoryVal = layers.sumOf { it.remainingKg * it.pricePerKg }
            val totalVariance = commoditySales.sumOf { it.varianceKg }

            CommodityStockSummary(
                commodityName = displayName,
                totalPurchasedKg = totalPurchased,
                totalStockSoldKg = totalSoldStock,
                remainingStockKg = remainingKg,
                inventoryValueRp = inventoryVal,
                totalVarianceKg = totalVariance,
                remainingLayers = layers
            )
        }.sortedByDescending { it.remainingStockKg }
    }

    private data class MutableLayer(
        val purchaseId: String,
        val dateMillis: Long,
        var remainingKg: Double,
        val pricePerKg: Double
    )

    private const val EPSILON = 0.00001
}
