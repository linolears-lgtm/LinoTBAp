package com.example.domain

import com.example.data.model.DeliveryNote
import com.example.data.model.StoreSale
import com.example.data.model.StoreSaleItem
import com.example.data.model.TeamOrder

data class SaleItemDeliveryBreakdown(
    val productId: String,
    val productName: String,
    val unit: String,
    val orderedQty: Double,
    val alreadyDeliveredQty: Double,
    val forwardedToStaffQty: Double,
    val checkedByStaffQty: Double
) {
    /**
     * Remaining quantity after immediately deducting both prior Delivery Notes
     * and items already forwarded to Staff checklists.
     */
    val remainingForDeliveryQty: Double
        get() = (orderedQty - alreadyDeliveredQty - forwardedToStaffQty).coerceAtLeast(0.0)
}

data class SaleDeliveryStatusSummary(
    val matchingDeliveryNotes: List<DeliveryNote>,
    val matchingForwardedOrders: List<TeamOrder>,
    val itemBreakdowns: List<SaleItemDeliveryBreakdown>
) {
    val deliveryNoteCount: Int get() = matchingDeliveryNotes.size
    val totalPrintCount: Int get() = matchingDeliveryNotes.sumOf { it.printCount.coerceAtLeast(0) }
    val hasDeliveryNote: Boolean get() = matchingDeliveryNotes.isNotEmpty()
    val hasBeenPrinted: Boolean get() = totalPrintCount > 0
    val hasForwardedStaffOrders: Boolean get() = matchingForwardedOrders.isNotEmpty()
    val totalForwardedItemQty: Double get() = itemBreakdowns.sumOf { it.forwardedToStaffQty }
    val totalCheckedByStaffQty: Double get() = itemBreakdowns.sumOf { it.checkedByStaffQty }

    val deliveryStatusBadge: String
        get() = when {
            !hasDeliveryNote -> "SJ: Belum Dibuat"
            totalPrintCount <= 0 -> "SJ Dibuat • Belum Dicetak"
            else -> "SJ Dicetak ${totalPrintCount}x"
        }

    fun buildForwardReminderText(): String {
        if (!hasForwardedStaffOrders) return ""
        val lines = itemBreakdowns
            .filter { it.forwardedToStaffQty > 0.0001 }
            .map { b ->
                val fwdStr = Formatters.formatWeightPlain(b.forwardedToStaffQty)
                val chkStr = if (b.checkedByStaffQty > 0.0001) {
                    " (sudah dicek ${Formatters.formatWeightPlain(b.checkedByStaffQty)})"
                } else ""
                "• ${b.productName}: $fwdStr ${b.unit}$chkStr"
            }
        return if (lines.isEmpty()) {
            "Nota ini sudah diteruskan ke checklist Karyawan (${matchingForwardedOrders.size} tugas)."
        } else {
            "Barang sudah diteruskan ke Karyawan & otomatis dipotong dari sisa Surat Jalan:\n" +
                lines.joinToString("\n")
        }
    }
}

object DeliveryNoteDeductionHelper {

    private fun itemKey(productId: String, name: String): String {
        val pid = productId.trim()
        return if (pid.isNotEmpty()) "id:$pid" else "name:${name.trim().lowercase()}"
    }

    fun summarizeForSale(
        sale: StoreSale,
        allDeliveryNotes: List<DeliveryNote>,
        allTeamOrders: List<TeamOrder>
    ): SaleDeliveryStatusSummary {
        val saleKeyIds = setOf(sale.id.trim(), sale.orderNumber.trim()).filter { it.isNotEmpty() }.toSet()

        val matchingNotes = allDeliveryNotes.filter { dn ->
            dn.saleId.trim().isNotEmpty() && dn.saleId.trim() in saleKeyIds
        }.sortedByDescending { it.deliveryDateMillis }

        val matchingOrders = allTeamOrders.filter { order ->
            order.sourceSaleId.trim().isNotEmpty() && order.sourceSaleId.trim() in saleKeyIds
        }.sortedByDescending { it.createdAtMillis }

        val deliveredByKey = mutableMapOf<String, Double>()
        matchingNotes.forEach { dn ->
            dn.items.forEach { item ->
                val key = itemKey(item.productId, item.productName)
                deliveredByKey[key] = (deliveredByKey[key] ?: 0.0) + item.deliveredQty.coerceAtLeast(0.0)
            }
        }

        val forwardedByKey = mutableMapOf<String, Double>()
        val checkedByKey = mutableMapOf<String, Double>()
        matchingOrders.forEach { order ->
            order.items.forEach { item ->
                val key = itemKey(item.productId, item.name)
                val qty = item.qtyNumeric.takeIf { it > 0.0 } ?: parseLeadingQty(item.qtyText)
                if (qty > 0.0) {
                    forwardedByKey[key] = (forwardedByKey[key] ?: 0.0) + qty
                    if (item.checked) {
                        checkedByKey[key] = (checkedByKey[key] ?: 0.0) + qty
                    }
                }
            }
        }

        val breakdowns = sale.items.map { saleItem: StoreSaleItem ->
            val key = itemKey(saleItem.productId, saleItem.productName)
            val fallbackNameKey = "name:${saleItem.productName.trim().lowercase()}"
            val deliv = (deliveredByKey[key] ?: 0.0) +
                if (key != fallbackNameKey) (deliveredByKey[fallbackNameKey] ?: 0.0) else 0.0
            val fwd = (forwardedByKey[key] ?: 0.0) +
                if (key != fallbackNameKey) (forwardedByKey[fallbackNameKey] ?: 0.0) else 0.0
            val chk = (checkedByKey[key] ?: 0.0) +
                if (key != fallbackNameKey) (checkedByKey[fallbackNameKey] ?: 0.0) else 0.0

            SaleItemDeliveryBreakdown(
                productId = saleItem.productId,
                productName = saleItem.productName,
                unit = saleItem.unit,
                orderedQty = saleItem.qty.coerceAtLeast(0.0),
                alreadyDeliveredQty = deliv.coerceAtLeast(0.0),
                forwardedToStaffQty = fwd.coerceAtLeast(0.0),
                checkedByStaffQty = chk.coerceAtLeast(0.0)
            )
        }

        return SaleDeliveryStatusSummary(
            matchingDeliveryNotes = matchingNotes,
            matchingForwardedOrders = matchingOrders,
            itemBreakdowns = breakdowns
        )
    }

    internal fun parseLeadingQty(qtyText: String): Double {
        val trimmed = qtyText.trim()
        if (trimmed.isEmpty()) return 0.0
        val match = Regex("^([0-9]+(?:[.,][0-9]+)?)").find(trimmed) ?: return 0.0
        return match.groupValues[1].replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    }
}
