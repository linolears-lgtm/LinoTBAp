package com.example.domain

import com.example.data.model.DeliveryNote
import com.example.data.model.StoreProduct
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.StoreStockAdjustment
import com.example.data.model.StoreStockAdjustmentType
import kotlin.math.abs

enum class StoreLedgerTxType(val label: String, val shortLabel: String) {
    OPENING("Stok Awal", "Awal"),
    PURCHASE("Pembelian", "Beli"),
    SALE("Penjualan", "Jual"),
    STOCK_LOSS("Lapor Hilang", "Hilang"),
    MANUFACTURE_OUT("Manufaktur (Keluar)", "Manufaktur"),
    MANUFACTURE_IN("Manufaktur (Masuk)", "Manufaktur");

    val isManufacture: Boolean
        get() = this == MANUFACTURE_OUT || this == MANUFACTURE_IN
}

enum class StoreHistoryTypeFilter(val label: String) {
    ALL("Semua Tipe"),
    SALE("Jual"),
    PURCHASE("Beli"),
    STOCK_LOSS("Lapor Hilang"),
    MANUFACTURE("Manufaktur")
}

data class StoreStockHistoryFilter(
    val startDateMillis: Long? = null,
    val endDateMillis: Long? = null,
    val partyQuery: String = "",
    val typeFilter: StoreHistoryTypeFilter = StoreHistoryTypeFilter.ALL
) {
    val activeFilterCount: Int
        get() {
            var count = 0
            if (startDateMillis != null || endDateMillis != null) count++
            if (partyQuery.isNotBlank()) count++
            if (typeFilter != StoreHistoryTypeFilter.ALL) count++
            return count
        }

    fun reset(): StoreStockHistoryFilter = StoreStockHistoryFilter()
}

data class StoreFifoLot(
    val unitCost: Double,
    var remainingQty: Double
)

data class StoreStockLedgerRow(
    val rowId: String,
    val dateMillis: Long,
    val txType: StoreLedgerTxType,
    val particulars: String,
    val voucherNo: String,
    val referenceId: String, // StoreSale.id, StorePurchase.id, or StoreStockAdjustment.id
    val productId: String,
    val unit: String,
    val rate: Double, // Sale price for SALE, buy price for PURCHASE, FIFO unit cost for LOSS/MFG
    val fifoCostRate: Double,
    val inQty: Double,
    val inValue: Double,
    val outQty: Double,
    val outValue: Double, // Sale revenue for SALE or FIFO cost for LOSS/MFG
    val outFifoCost: Double,
    val closingQty: Double,
    val closingAvgCost: Double,
    val note: String = ""
)

data class StoreProductStockSummary(
    val productId: String,
    val productName: String,
    val unit: String,
    val openingQty: Double,
    val openingUnitCost: Double,
    val closingQty: Double,
    val weightedAvgUnitCost: Double,
    val closingInventoryValue: Double,
    val totalInQty: Double,
    val totalInValue: Double,
    val totalOutQty: Double,
    val totalOutValue: Double,
    val remainingLots: List<StoreFifoLot>,
    val rows: List<StoreStockLedgerRow>,
    val pendingDeferredDeliveryQty: Double = 0.0
) {
    val weightedAverageUnitCost: Double get() = weightedAvgUnitCost
    val physicalStockQty: Double get() = closingQty + pendingDeferredDeliveryQty
}

typealias StoreProductLedgerSummary = StoreProductStockSummary

data class FifoOutflowEstimate(
    val requestedQty: Double,
    val totalFifoCost: Double,
    val averageFifoUnitCost: Double
)

/**
 * Dedicated Mode Toko FIFO Stock Ledger Engine (strictly separate from Hasil Bumi's commodity FIFO recap).
 *
 * Rules:
 * 1. Every outflow (Sale, Stock Loss, Manufacture Out) consumes FIFO lots chronologically for exact HPP/COGS.
 * 2. Product "Modal" display always shows the weighted average unit cost of currently remaining FIFO lots.
 * 3. Live stock quantity follows transaction history: Opening + Purchases + Manufacture In - Sales - Loss - Manufacture Out.
 */
object StoreStockLedgerEngine {

    private sealed class LedgerEvent(
        val timestamp: Long,
        val sortPriority: Int // 0 = opening, 1 = purchase, 2 = manufacture, 3 = sale, 4 = loss
    ) {
        class Opening(
            timestamp: Long,
            val product: StoreProduct,
            val qty: Double,
            val unitCost: Double
        ) : LedgerEvent(timestamp, 0)

        class Purchase(
            val purchase: StorePurchase
        ) : LedgerEvent(purchase.purchaseDateMillis, 1)

        class Manufacture(
            val adjustment: StoreStockAdjustment
        ) : LedgerEvent(adjustment.adjustmentDateMillis, 2)

        class Sale(
            val sale: StoreSale
        ) : LedgerEvent(sale.saleDateMillis, 3)

        class StockLoss(
            val adjustment: StoreStockAdjustment
        ) : LedgerEvent(adjustment.adjustmentDateMillis, 4)
    }

    private class ProductLedgerState(
        val product: StoreProduct,
        val lots: ArrayDeque<StoreFifoLot> = ArrayDeque(),
        val rows: MutableList<StoreStockLedgerRow> = mutableListOf(),
        var runningQty: Double = 0.0,
        var totalInQty: Double = 0.0,
        var totalInValue: Double = 0.0,
        var totalOutQty: Double = 0.0,
        var totalOutValue: Double = 0.0,
        var lastKnownUnitCost: Double = product.openingUnitCost.takeIf { it > 0.0 }
            ?: product.referenceBuyPrice.coerceAtLeast(0.0)
    ) {
        fun weightedAverageCost(): Double {
            var totalQty = 0.0
            var totalVal = 0.0
            for (lot in lots) {
                if (lot.remainingQty > 0.00001) {
                    totalQty += lot.remainingQty
                    totalVal += lot.remainingQty * lot.unitCost
                }
            }
            return if (totalQty > 0.00001) totalVal / totalQty else lastKnownUnitCost
        }

        fun remainingInventoryValue(): Double {
            var totalVal = 0.0
            for (lot in lots) {
                if (lot.remainingQty > 0.00001) {
                    totalVal += lot.remainingQty * lot.unitCost
                }
            }
            return totalVal
        }

        fun addInflowLot(qty: Double, unitCost: Double) {
            if (qty <= 0.00001) return
            val safeCost = unitCost.coerceAtLeast(0.0)
            if (safeCost > 0.0) lastKnownUnitCost = safeCost
            lots.addLast(StoreFifoLot(unitCost = safeCost, remainingQty = qty))
            runningQty += qty
        }

        fun consumeFifo(qty: Double, fallbackUnitCost: Double): Double {
            if (qty <= 0.00001) return 0.0
            var remainingToTake = qty
            var totalCost = 0.0
            while (remainingToTake > 0.00001 && lots.isNotEmpty()) {
                val head = lots.first()
                if (head.remainingQty <= remainingToTake + 0.00001) {
                    totalCost += head.remainingQty * head.unitCost
                    remainingToTake -= head.remainingQty
                    lots.removeFirst()
                } else {
                    totalCost += remainingToTake * head.unitCost
                    head.remainingQty -= remainingToTake
                    remainingToTake = 0.0
                }
            }
            if (remainingToTake > 0.00001) {
                val fb = fallbackUnitCost.takeIf { it > 0.0 } ?: lastKnownUnitCost
                totalCost += remainingToTake * fb
            }
            runningQty -= qty
            return totalCost
        }
    }

    fun computeAll(
        products: List<StoreProduct>,
        purchases: List<StorePurchase>,
        sales: List<StoreSale>,
        adjustments: List<StoreStockAdjustment> = emptyList(),
        asOfMillis: Long? = null,
        deliveryNotes: List<DeliveryNote> = emptyList()
    ): Map<String, StoreProductStockSummary> {
        val activeProducts = products.filterNot { it.archived }
        val filteredPurchases = if (asOfMillis != null) {
            purchases.filter { it.purchaseDateMillis <= asOfMillis }
        } else purchases
        val filteredSales = sales.filter { sale ->
            sale.isApproved && (asOfMillis == null || sale.saleDateMillis <= asOfMillis)
        }
        val filteredAdjustments = if (asOfMillis != null) {
            adjustments.filter { it.adjustmentDateMillis <= asOfMillis }
        } else adjustments

        // Determine products that have any historical movement (for legacy fallback check)
        val productsWithHistory = mutableSetOf<String>()
        filteredPurchases.forEach { p -> p.items.forEach { if (it.productId.isNotBlank()) productsWithHistory.add(it.productId) } }
        filteredSales.forEach { s -> s.items.forEach { if (it.productId.isNotBlank()) productsWithHistory.add(it.productId) } }
        filteredAdjustments.forEach { a ->
            if (a.sourceProductId.isNotBlank()) productsWithHistory.add(a.sourceProductId)
            if (a.targetProductId.isNotBlank()) productsWithHistory.add(a.targetProductId)
        }

        val stateById = linkedMapOf<String, ProductLedgerState>()
        val events = mutableListOf<LedgerEvent>()

        activeProducts.forEach { product ->
            val st = ProductLedgerState(product)
            stateById[product.id] = st

            val effectiveOpeningQty = when {
                product.openingStockDateMillis > 0L -> product.openingStockQty
                abs(product.openingStockQty) > 0.00001 -> product.openingStockQty
                product.id !in productsWithHistory && abs(product.stockQty) > 0.00001 -> product.stockQty
                else -> 0.0
            }
            val effectiveOpeningCost = product.openingUnitCost.takeIf { it > 0.0 }
                ?: product.referenceBuyPrice.coerceAtLeast(0.0)
            val openingTime = product.openingStockDateMillis.takeIf { it > 0L }
                ?: product.createdAt?.toDate()?.time
                ?: 0L

            if (abs(effectiveOpeningQty) > 0.00001) {
                events.add(LedgerEvent.Opening(openingTime, product, effectiveOpeningQty, effectiveOpeningCost))
            }
        }

        filteredPurchases.forEach { events.add(LedgerEvent.Purchase(it)) }
        filteredSales.forEach { events.add(LedgerEvent.Sale(it)) }
        filteredAdjustments.forEach { adj ->
            when (adj.resolvedType()) {
                StoreStockAdjustmentType.MANUFACTURE -> events.add(LedgerEvent.Manufacture(adj))
                StoreStockAdjustmentType.STOCK_LOSS -> events.add(LedgerEvent.StockLoss(adj))
            }
        }

        events.sortWith(compareBy<LedgerEvent> { it.timestamp }.thenBy { it.sortPriority })

        for (event in events) {
            when (event) {
                is LedgerEvent.Opening -> {
                    val st = stateById[event.product.id] ?: continue
                    if (event.qty > 0.0) {
                        st.addInflowLot(event.qty, event.unitCost)
                        val value = event.qty * event.unitCost
                        st.totalInQty += event.qty
                        st.totalInValue += value
                        st.rows.add(
                            StoreStockLedgerRow(
                                rowId = "open_${event.product.id}",
                                dateMillis = event.timestamp,
                                txType = StoreLedgerTxType.OPENING,
                                particulars = "Stok Awal",
                                voucherNo = "AWAL",
                                referenceId = event.product.id,
                                productId = event.product.id,
                                unit = event.product.unit,
                                rate = event.unitCost,
                                fifoCostRate = event.unitCost,
                                inQty = event.qty,
                                inValue = value,
                                outQty = 0.0,
                                outValue = 0.0,
                                outFifoCost = 0.0,
                                closingQty = st.runningQty,
                                closingAvgCost = st.weightedAverageCost()
                            )
                        )
                    } else {
                        val absQty = abs(event.qty)
                        st.runningQty -= absQty
                        st.totalOutQty += absQty
                        st.rows.add(
                            StoreStockLedgerRow(
                                rowId = "open_${event.product.id}",
                                dateMillis = event.timestamp,
                                txType = StoreLedgerTxType.OPENING,
                                particulars = "Stok Awal (Minus)",
                                voucherNo = "AWAL",
                                referenceId = event.product.id,
                                productId = event.product.id,
                                unit = event.product.unit,
                                rate = event.unitCost,
                                fifoCostRate = event.unitCost,
                                inQty = 0.0,
                                inValue = 0.0,
                                outQty = absQty,
                                outValue = absQty * event.unitCost,
                                outFifoCost = absQty * event.unitCost,
                                closingQty = st.runningQty,
                                closingAvgCost = st.weightedAverageCost()
                            )
                        )
                    }
                }

                is LedgerEvent.Purchase -> {
                    val purchase = event.purchase
                    val vch = purchase.voucherNumber.ifBlank {
                        "BL-${purchase.id.take(6).uppercase()}"
                    }
                    purchase.items.forEachIndexed { idx, item ->
                        val st = stateById[item.productId] ?: return@forEachIndexed
                        val qty = item.qty.coerceAtLeast(0.0)
                        if (qty <= 0.00001) return@forEachIndexed
                        val unitCost = item.buyPrice.coerceAtLeast(0.0)
                        val value = if (item.subtotal > 0.0) item.subtotal else qty * unitCost
                        st.addInflowLot(qty, unitCost)
                        st.totalInQty += qty
                        st.totalInValue += value
                        st.rows.add(
                            StoreStockLedgerRow(
                                rowId = "pur_${purchase.id}_$idx",
                                dateMillis = purchase.purchaseDateMillis,
                                txType = StoreLedgerTxType.PURCHASE,
                                particulars = purchase.supplierName.ifBlank { "Supplier" },
                                voucherNo = vch,
                                referenceId = purchase.id,
                                productId = item.productId,
                                unit = item.unit.ifBlank { st.product.unit },
                                rate = unitCost,
                                fifoCostRate = unitCost,
                                inQty = qty,
                                inValue = value,
                                outQty = 0.0,
                                outValue = 0.0,
                                outFifoCost = 0.0,
                                closingQty = st.runningQty,
                                closingAvgCost = st.weightedAverageCost(),
                                note = purchase.note
                            )
                        )
                    }
                }

                is LedgerEvent.Manufacture -> {
                    val adj = event.adjustment
                    val vch = adj.voucherNumber.ifBlank { "MFG-${adj.id.take(6).uppercase()}" }
                    val srcState = stateById[adj.sourceProductId]
                    val dstState = stateById[adj.targetProductId]

                    val consumedCost = if (srcState != null && adj.sourceQty > 0.00001) {
                        val fallback = adj.sourceFifoUnitCost.takeIf { it > 0.0 } ?: srcState.lastKnownUnitCost
                        val cost = srcState.consumeFifo(adj.sourceQty, fallback)
                        val fifoRate = if (adj.sourceQty > 0.0) cost / adj.sourceQty else fallback
                        srcState.totalOutQty += adj.sourceQty
                        srcState.totalOutValue += cost
                        srcState.rows.add(
                            StoreStockLedgerRow(
                                rowId = "mfg_out_${adj.id}",
                                dateMillis = adj.adjustmentDateMillis,
                                txType = StoreLedgerTxType.MANUFACTURE_OUT,
                                particulars = "Rubah ke ${adj.targetProductName} (${Formatters.formatWeightPlain(adj.targetQty)} ${adj.targetUnit})",
                                voucherNo = vch,
                                referenceId = adj.id,
                                productId = adj.sourceProductId,
                                unit = adj.sourceUnit.ifBlank { srcState.product.unit },
                                rate = fifoRate,
                                fifoCostRate = fifoRate,
                                inQty = 0.0,
                                inValue = 0.0,
                                outQty = adj.sourceQty,
                                outValue = cost,
                                outFifoCost = cost,
                                closingQty = srcState.runningQty,
                                closingAvgCost = srcState.weightedAverageCost(),
                                note = adj.reason
                            )
                        )
                        cost
                    } else {
                        adj.totalFifoCost.coerceAtLeast(0.0)
                    }

                    if (dstState != null && adj.targetQty > 0.00001) {
                        val derivedUnitCost = if (consumedCost > 0.0) {
                            consumedCost / adj.targetQty
                        } else {
                            adj.targetDerivedUnitCost.coerceAtLeast(0.0)
                        }
                        val totalInVal = derivedUnitCost * adj.targetQty
                        dstState.addInflowLot(adj.targetQty, derivedUnitCost)
                        dstState.totalInQty += adj.targetQty
                        dstState.totalInValue += totalInVal
                        dstState.rows.add(
                            StoreStockLedgerRow(
                                rowId = "mfg_in_${adj.id}",
                                dateMillis = adj.adjustmentDateMillis,
                                txType = StoreLedgerTxType.MANUFACTURE_IN,
                                particulars = "Dari ${adj.sourceProductName} (${Formatters.formatWeightPlain(adj.sourceQty)} ${adj.sourceUnit})",
                                voucherNo = vch,
                                referenceId = adj.id,
                                productId = adj.targetProductId,
                                unit = adj.targetUnit.ifBlank { dstState.product.unit },
                                rate = derivedUnitCost,
                                fifoCostRate = derivedUnitCost,
                                inQty = adj.targetQty,
                                inValue = totalInVal,
                                outQty = 0.0,
                                outValue = 0.0,
                                outFifoCost = 0.0,
                                closingQty = dstState.runningQty,
                                closingAvgCost = dstState.weightedAverageCost(),
                                note = adj.reason
                            )
                        )
                    }
                }

                is LedgerEvent.Sale -> {
                    val sale = event.sale
                    val vch = sale.orderNumber.ifBlank { "TK-${sale.id.take(6).uppercase()}" }
                    sale.items.forEachIndexed { idx, item ->
                        val st = stateById[item.productId] ?: return@forEachIndexed
                        val qty = item.qty.coerceAtLeast(0.0)
                        if (qty <= 0.00001) return@forEachIndexed
                        val fallbackCost = item.buyPrice.takeIf { it > 0.0 } ?: st.lastKnownUnitCost
                        val fifoCost = st.consumeFifo(qty, fallbackCost)
                        val fifoRate = if (qty > 0.0) fifoCost / qty else fallbackCost
                        val sellVal = if (item.subtotal > 0.0) item.subtotal else qty * item.unitPrice
                        st.totalOutQty += qty
                        st.totalOutValue += sellVal
                        st.rows.add(
                            StoreStockLedgerRow(
                                rowId = "sale_${sale.id}_$idx",
                                dateMillis = sale.saleDateMillis,
                                txType = StoreLedgerTxType.SALE,
                                particulars = sale.customerName.ifBlank { "Pendatang / Tunai" },
                                voucherNo = vch,
                                referenceId = sale.id,
                                productId = item.productId,
                                unit = item.unit.ifBlank { st.product.unit },
                                rate = item.unitPrice,
                                fifoCostRate = fifoRate,
                                inQty = 0.0,
                                inValue = 0.0,
                                outQty = qty,
                                outValue = sellVal,
                                outFifoCost = fifoCost,
                                closingQty = st.runningQty,
                                closingAvgCost = st.weightedAverageCost(),
                                note = sale.note
                            )
                        )
                    }
                }

                is LedgerEvent.StockLoss -> {
                    val adj = event.adjustment
                    val vch = adj.voucherNumber.ifBlank { "HLG-${adj.id.take(6).uppercase()}" }
                    val st = stateById[adj.sourceProductId] ?: continue
                    val qty = adj.sourceQty.coerceAtLeast(0.0)
                    if (qty <= 0.00001) continue
                    val fallbackCost = adj.sourceFifoUnitCost.takeIf { it > 0.0 } ?: st.lastKnownUnitCost
                    val fifoCost = st.consumeFifo(qty, fallbackCost)
                    val fifoRate = if (qty > 0.0) fifoCost / qty else fallbackCost
                    st.totalOutQty += qty
                    st.totalOutValue += fifoCost
                    st.rows.add(
                        StoreStockLedgerRow(
                            rowId = "loss_${adj.id}",
                            dateMillis = adj.adjustmentDateMillis,
                            txType = StoreLedgerTxType.STOCK_LOSS,
                            particulars = adj.reason.ifBlank { "Stok Hilang / Rusak" },
                            voucherNo = vch,
                            referenceId = adj.id,
                            productId = adj.sourceProductId,
                            unit = adj.sourceUnit.ifBlank { st.product.unit },
                            rate = fifoRate,
                            fifoCostRate = fifoRate,
                            inQty = 0.0,
                            inValue = 0.0,
                            outQty = qty,
                            outValue = fifoCost,
                            outFifoCost = fifoCost,
                            closingQty = st.runningQty,
                            closingAvgCost = st.weightedAverageCost(),
                            note = adj.reason
                        )
                    )
                }
            }
        }

        // Compute undelivered Tunda Antar (D/O) quantities per product for Physical Warehouse reconciliation
        // without altering FIFO accounting stock or COGS.
        val filteredDeliveryNotes = if (asOfMillis != null) {
            deliveryNotes.filter { it.deliveryDateMillis <= asOfMillis }
        } else {
            deliveryNotes
        }
        val pendingDoByProductId = mutableMapOf<String, Double>()
        filteredSales.filter { it.deferredDelivery }.forEach { sale ->
            val matchingNotes = filteredDeliveryNotes.filter { dn ->
                (sale.id.isNotBlank() && dn.saleId == sale.id) ||
                    (sale.orderNumber.isNotBlank() && dn.saleId == sale.orderNumber)
            }
            // Aggregate sold qty per product inside this sale
            val soldByProd = linkedMapOf<String, Double>()
            val nameByProd = mutableMapOf<String, String>()
            sale.items.forEach { item ->
                val pid = item.productId
                if (pid.isNotBlank()) {
                    soldByProd[pid] = (soldByProd[pid] ?: 0.0) + item.qty.coerceAtLeast(0.0)
                    nameByProd[pid] = item.productName
                }
            }
            soldByProd.forEach { (pid, soldQty) ->
                val pName = nameByProd[pid].orEmpty()
                val deliveredQty = matchingNotes.sumOf { dn ->
                    dn.items
                        .filter { it.productId == pid || (it.productId.isBlank() && it.productName.equals(pName, ignoreCase = true)) }
                        .sumOf { it.deliveredQty.coerceAtLeast(0.0) }
                }
                val undelivered = (soldQty - deliveredQty).coerceAtLeast(0.0)
                if (undelivered > 0.00001) {
                    pendingDoByProductId[pid] = (pendingDoByProductId[pid] ?: 0.0) + undelivered
                }
            }
        }

        return stateById.mapValues { (_, st) ->
            StoreProductStockSummary(
                productId = st.product.id,
                productName = st.product.name,
                unit = st.product.unit,
                openingQty = st.product.openingStockQty,
                openingUnitCost = st.product.openingUnitCost,
                closingQty = st.runningQty,
                weightedAvgUnitCost = st.weightedAverageCost(),
                closingInventoryValue = st.remainingInventoryValue(),
                totalInQty = st.totalInQty,
                totalInValue = st.totalInValue,
                totalOutQty = st.totalOutQty,
                totalOutValue = st.totalOutValue,
                remainingLots = st.lots.map { it.copy() },
                rows = st.rows.toList(),
                pendingDeferredDeliveryQty = pendingDoByProductId[st.product.id] ?: 0.0
            )
        }
    }

    /**
     * Simulates consuming [qty] from the product's current FIFO lot queue without mutating state.
     * Used for live cost previews during Sale, Stock Loss, and Manufacture / Unit Conversion.
     */
    fun estimateFifoOutflow(
        summary: StoreProductStockSummary?,
        fallbackUnitCost: Double,
        qty: Double
    ): FifoOutflowEstimate {
        if (qty <= 0.00001) return FifoOutflowEstimate(0.0, 0.0, fallbackUnitCost.coerceAtLeast(0.0))
        if (summary == null) {
            val cost = qty * fallbackUnitCost.coerceAtLeast(0.0)
            return FifoOutflowEstimate(qty, cost, fallbackUnitCost.coerceAtLeast(0.0))
        }
        var remaining = qty
        var totalCost = 0.0
        for (lot in summary.remainingLots) {
            if (remaining <= 0.00001) break
            val take = minOf(remaining, lot.remainingQty.coerceAtLeast(0.0))
            totalCost += take * lot.unitCost
            remaining -= take
        }
        if (remaining > 0.00001) {
            val fb = summary.weightedAvgUnitCost.takeIf { it > 0.0 } ?: fallbackUnitCost.coerceAtLeast(0.0)
            totalCost += remaining * fb
        }
        val avg = if (qty > 0.0) totalCost / qty else 0.0
        return FifoOutflowEstimate(qty, totalCost, avg)
    }

    fun filterRows(
        rows: List<StoreStockLedgerRow>,
        filter: StoreStockHistoryFilter
    ): List<StoreStockLedgerRow> {
        val partyQ = filter.partyQuery.trim().lowercase()
        return rows.filter { row ->
            val matchStart = filter.startDateMillis == null || row.dateMillis >= filter.startDateMillis
            val matchEnd = filter.endDateMillis == null || row.dateMillis <= filter.endDateMillis
            val matchParty = partyQ.isEmpty() ||
                row.particulars.lowercase().contains(partyQ) ||
                row.voucherNo.lowercase().contains(partyQ) ||
                row.note.lowercase().contains(partyQ)
            val matchType = when (filter.typeFilter) {
                StoreHistoryTypeFilter.ALL -> true
                StoreHistoryTypeFilter.SALE -> row.txType == StoreLedgerTxType.SALE
                StoreHistoryTypeFilter.PURCHASE -> row.txType == StoreLedgerTxType.PURCHASE
                StoreHistoryTypeFilter.STOCK_LOSS -> row.txType == StoreLedgerTxType.STOCK_LOSS
                StoreHistoryTypeFilter.MANUFACTURE -> row.txType.isManufacture
            }
            matchStart && matchEnd && matchParty && matchType
        }
    }
}
