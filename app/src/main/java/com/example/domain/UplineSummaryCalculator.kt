package com.example.domain

import com.example.data.model.SalesTransaction
import com.example.data.model.UplineCommodityStock
import com.example.data.model.UplineDailyWeighing
import com.example.data.model.UplineSummary
import com.example.data.model.WeighingRecord
import com.example.data.model.WeighingTransaction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.round

/**
 * Pure domain calculator producing strictly PRICE-FREE warehouse stock & daily weighing
 * summaries for authorized Uplines. Zero Rupiah, cost, price, or customer identity leaks.
 */
object UplineSummaryCalculator {

    private const val DAYS_WINDOW = 14

    fun buildSummary(
        userId: String,
        businessName: String,
        purchases: List<WeighingTransaction>,
        sales: List<SalesTransaction>,
        weighingRecords: List<WeighingRecord>,
        nowMillis: Long = System.currentTimeMillis()
    ): UplineSummary {
        // 1. Per-commodity net stock (Kg & estimated remaining sacks, strictly NO Rupiah)
        val purchasedKgByCommodity = linkedMapOf<String, Double>()
        val purchasedSacksByCommodity = linkedMapOf<String, Long>()
        val soldKgByCommodity = linkedMapOf<String, Double>()
        val soldSacksByCommodity = linkedMapOf<String, Long>()

        for (tx in purchases) {
            val key = tx.commodityName.trim().ifBlank { "Lainnya" }
            purchasedKgByCommodity[key] = (purchasedKgByCommodity[key] ?: 0.0) + tx.netWeightKg.coerceAtLeast(0.0)
            purchasedSacksByCommodity[key] = (purchasedSacksByCommodity[key] ?: 0L) + tx.sackCount.coerceAtLeast(0L)
        }
        for (sale in sales) {
            val key = sale.commodityName.trim().ifBlank { "Lainnya" }
            val deductedKg = if (sale.stockSoldKg > 0.0) sale.stockSoldKg else sale.actualSoldKg
            soldKgByCommodity[key] = (soldKgByCommodity[key] ?: 0.0) + deductedKg.coerceAtLeast(0.0)
            soldSacksByCommodity[key] = (soldSacksByCommodity[key] ?: 0L) + sale.sackCount.coerceAtLeast(0L)
        }

        val allCommodities = (purchasedKgByCommodity.keys + soldKgByCommodity.keys).sorted()
        val stockList = allCommodities.mapNotNull { name ->
            val netKg = round1(((purchasedKgByCommodity[name] ?: 0.0) - (soldKgByCommodity[name] ?: 0.0)).coerceAtLeast(0.0))
            val sacks = ((purchasedSacksByCommodity[name] ?: 0L) - (soldSacksByCommodity[name] ?: 0L)).coerceAtLeast(0L)
            if (netKg > 0.0 || sacks > 0L) {
                UplineCommodityStock(
                    commodityName = name.take(80),
                    availableKg = netKg,
                    totalSacks = sacks
                )
            } else {
                null
            }
        }

        // 2. Daily weighing summary across purchases + non-ledger weighingRecords (last 14 days)
        val cutoffMillis = nowMillis - DAYS_WINDOW * 24L * 60L * 60L * 1000L
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        data class DayBucket(
            var grossKg: Double = 0.0,
            var netKg: Double = 0.0,
            var sacks: Long = 0L,
            var slips: Long = 0L
        )

        val buckets = linkedMapOf<Pair<String, String>, DayBucket>()

        for (tx in purchases) {
            if (tx.transactionDateMillis < cutoffMillis) continue
            val dayKey = fmt.format(Date(tx.transactionDateMillis))
            val commodity = tx.commodityName.trim().ifBlank { "Lainnya" }
            val bucket = buckets.getOrPut(dayKey to commodity) { DayBucket() }
            bucket.grossKg += tx.grossWeightKg.coerceAtLeast(0.0)
            bucket.netKg += tx.netWeightKg.coerceAtLeast(0.0)
            bucket.sacks += tx.sackCount.coerceAtLeast(0L)
            bucket.slips += 1L
        }

        for (rec in weighingRecords) {
            if (rec.recordDateMillis < cutoffMillis) continue
            val dayKey = fmt.format(Date(rec.recordDateMillis))
            val commodity = rec.commodityName.trim().ifBlank { "Lainnya" }
            val bucket = buckets.getOrPut(dayKey to commodity) { DayBucket() }
            bucket.grossKg += rec.grossWeightKg.coerceAtLeast(0.0)
            bucket.netKg += rec.netWeightKg.coerceAtLeast(0.0)
            bucket.sacks += rec.sackCount.coerceAtLeast(0L)
            bucket.slips += 1L
        }

        val dailyList = buckets.entries
            .sortedWith(compareByDescending<Map.Entry<Pair<String, String>, DayBucket>> { it.key.first }.thenBy { it.key.second })
            .take(120)
            .map { (key, b) ->
                UplineDailyWeighing(
                    dateKey = key.first,
                    commodityName = key.second.take(80),
                    totalGrossKg = round1(b.grossKg),
                    totalNetKg = round1(b.netKg),
                    totalSacks = b.sacks,
                    slipCount = b.slips
                )
            }

        return UplineSummary(
            id = "current",
            userId = userId,
            businessName = businessName.trim().ifBlank { "UD. Nota Timbang Hasil Bumi" }.take(80),
            commoditiesStock = stockList,
            dailyWeighings = dailyList,
            summaryUpdatedAtMillis = nowMillis
        )
    }

    private fun round1(v: Double): Double = round(v * 10.0) / 10.0
}
