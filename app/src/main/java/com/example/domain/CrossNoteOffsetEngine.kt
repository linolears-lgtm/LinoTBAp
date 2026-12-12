package com.example.domain

import com.example.data.model.NoteOffsetRecord
import com.example.data.model.SalesTransaction
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.WeighingTransaction
import java.util.UUID

enum class OffsetNoteKind(
    val moduleCode: String,
    val collectionName: String,
    val isPayable: Boolean,
    val badgeLabel: String
) {
    HASIL_BUMI_PURCHASE(
        moduleCode = "HASIL_BUMI",
        collectionName = "transactions",
        isPayable = true,
        badgeLabel = "Hasil Bumi • Beli"
    ),
    STORE_PURCHASE(
        moduleCode = "TOKO_BARANG",
        collectionName = "storePurchases",
        isPayable = true,
        badgeLabel = "Toko • Beli Stok"
    ),
    HASIL_BUMI_SALE(
        moduleCode = "HASIL_BUMI",
        collectionName = "sales",
        isPayable = false,
        badgeLabel = "Hasil Bumi • Jual"
    ),
    STORE_SALE(
        moduleCode = "TOKO_BARANG",
        collectionName = "storeSales",
        isPayable = false,
        badgeLabel = "Toko • Belanja"
    )
}

data class OffsettableNote(
    val id: String,
    val kind: OffsetNoteKind,
    val dateMillis: Long,
    val partyName: String,
    val title: String,
    val subtitle: String,
    val printLabel: String,
    val totalAmount: Double,
    val currentUnpaid: Double,
    val currentSettled: Double,
    val existingOffsets: List<NoteOffsetRecord>
)

data class CrossNoteOffsetPlan(
    val offsetId: String,
    val dateMillis: Long,
    val amount: Double,
    val note: String,
    val payableNote: OffsettableNote,
    val receivableNote: OffsettableNote,
    val payableNextUnpaid: Double,
    val payableNextSettled: Double,
    val payableNextOffsets: List<NoteOffsetRecord>,
    val receivableNextUnpaid: Double,
    val receivableNextSettled: Double,
    val receivableNextOffsets: List<NoteOffsetRecord>
)

/**
 * Pure domain engine for bidirectional non-cash cross-note offsetting ("Potong Nota").
 * Matches a customer's unpaid Payable note (we owe them, e.g. Clove weighing note) against their
 * unpaid Receivable note (they owe us, e.g. Store Cement purchase) for partial or full settlement.
 */
object CrossNoteOffsetEngine {

    fun buildPayableCandidates(
        partyName: String,
        hasilBumiPurchases: List<WeighingTransaction>,
        storePurchases: List<StorePurchase>
    ): List<OffsettableNote> {
        val norm = PartyBalanceCalculator.normalizeName(partyName)
        if (norm.isEmpty()) return emptyList()

        val result = mutableListOf<OffsettableNote>()
        hasilBumiPurchases
            .filter {
                it.id.isNotBlank() &&
                    it.unpaidAmount > 0.5 &&
                    PartyBalanceCalculator.normalizeName(it.sellerName) == norm
            }
            .forEach { tx ->
                val shortDate = Formatters.formatDateShort(tx.transactionDateMillis)
                val label = "Nota ${tx.commodityName} ($shortDate)".take(130)
                result.add(
                    OffsettableNote(
                        id = tx.id,
                        kind = OffsetNoteKind.HASIL_BUMI_PURCHASE,
                        dateMillis = tx.transactionDateMillis,
                        partyName = tx.sellerName,
                        title = "Beli ${tx.commodityName}",
                        subtitle = "${Formatters.formatKg(tx.netWeightKg)} • $shortDate",
                        printLabel = label,
                        totalAmount = tx.totalPrice,
                        currentUnpaid = tx.unpaidAmount.coerceAtLeast(0.0),
                        currentSettled = tx.settledAmount.coerceAtLeast(0.0),
                        existingOffsets = tx.noteOffsets
                    )
                )
            }

        storePurchases
            .filter {
                it.id.isNotBlank() &&
                    it.unpaidAmount > 0.5 &&
                    PartyBalanceCalculator.normalizeName(it.supplierName) == norm
            }
            .forEach { purchase ->
                val shortDate = Formatters.formatDateShort(purchase.purchaseDateMillis)
                val firstItem = purchase.items.firstOrNull()?.productName.orEmpty().ifBlank { "Stok Toko" }
                val refNo = purchase.voucherNumber.ifBlank { shortDate }
                val label = "Beli Toko $refNo ($firstItem)".take(130)
                result.add(
                    OffsettableNote(
                        id = purchase.id,
                        kind = OffsetNoteKind.STORE_PURCHASE,
                        dateMillis = purchase.purchaseDateMillis,
                        partyName = purchase.supplierName,
                        title = "Beli Stok ${purchase.voucherNumber.ifBlank { firstItem }}",
                        subtitle = "${purchase.items.size} item • $shortDate",
                        printLabel = label,
                        totalAmount = purchase.totalAmount,
                        currentUnpaid = purchase.unpaidAmount.coerceAtLeast(0.0),
                        currentSettled = purchase.settledAmount.coerceAtLeast(0.0),
                        existingOffsets = purchase.noteOffsets
                    )
                )
            }

        return result.sortedBy { it.dateMillis }
    }

    fun buildReceivableCandidates(
        partyName: String,
        hasilBumiSales: List<SalesTransaction>,
        storeSales: List<StoreSale>
    ): List<OffsettableNote> {
        val norm = PartyBalanceCalculator.normalizeName(partyName)
        if (norm.isEmpty()) return emptyList()

        val result = mutableListOf<OffsettableNote>()
        hasilBumiSales
            .filter {
                it.id.isNotBlank() &&
                    it.unpaidAmount > 0.5 &&
                    PartyBalanceCalculator.normalizeName(it.buyerName) == norm
            }
            .forEach { sale ->
                val shortDate = Formatters.formatDateShort(sale.saleDateMillis)
                val label = "Jual ${sale.commodityName} ($shortDate)".take(130)
                result.add(
                    OffsettableNote(
                        id = sale.id,
                        kind = OffsetNoteKind.HASIL_BUMI_SALE,
                        dateMillis = sale.saleDateMillis,
                        partyName = sale.buyerName,
                        title = "Jual ${sale.commodityName}",
                        subtitle = "${Formatters.formatKg(sale.actualSoldKg)} • $shortDate",
                        printLabel = label,
                        totalAmount = sale.totalRevenue,
                        currentUnpaid = sale.unpaidAmount.coerceAtLeast(0.0),
                        currentSettled = sale.settledAmount.coerceAtLeast(0.0),
                        existingOffsets = sale.noteOffsets
                    )
                )
            }

        storeSales
            .filter {
                it.id.isNotBlank() &&
                    it.isApproved &&
                    !it.quickCashSale &&
                    it.unpaidAmount > 0.5 &&
                    PartyBalanceCalculator.normalizeName(it.customerName) == norm
            }
            .forEach { sale ->
                val shortDate = Formatters.formatDateShort(sale.saleDateMillis)
                val firstItem = sale.items.firstOrNull()?.productName.orEmpty().ifBlank { "Belanja" }
                val extraCount = (sale.items.size - 1).coerceAtLeast(0)
                val itemSummary = if (extraCount > 0) "$firstItem +$extraCount" else firstItem
                val refNo = sale.orderNumber.ifBlank { shortDate }
                val label = "Belanja $refNo ($itemSummary)".take(130)
                result.add(
                    OffsettableNote(
                        id = sale.id,
                        kind = OffsetNoteKind.STORE_SALE,
                        dateMillis = sale.saleDateMillis,
                        partyName = sale.customerName,
                        title = "Belanja ${sale.orderNumber.ifBlank { itemSummary }}",
                        subtitle = "$itemSummary • $shortDate",
                        printLabel = label,
                        totalAmount = sale.totalAmount,
                        currentUnpaid = sale.unpaidAmount.coerceAtLeast(0.0),
                        currentSettled = sale.settledAmount.coerceAtLeast(0.0),
                        existingOffsets = sale.noteOffsets
                    )
                )
            }

        return result.sortedBy { it.dateMillis }
    }

    fun maxOffsetAmount(payable: OffsettableNote, receivable: OffsettableNote): Double =
        minOf(payable.currentUnpaid.coerceAtLeast(0.0), receivable.currentUnpaid.coerceAtLeast(0.0))

    fun createPlan(
        payable: OffsettableNote,
        receivable: OffsettableNote,
        requestedAmount: Double,
        dateMillis: Long = System.currentTimeMillis(),
        note: String = ""
    ): Result<CrossNoteOffsetPlan> {
        if (payable.id.isBlank() || receivable.id.isBlank()) {
            return Result.failure(IllegalArgumentException("Nota belum memiliki ID yang valid."))
        }
        val maxAllowed = maxOffsetAmount(payable, receivable)
        if (maxAllowed <= 0.5) {
            return Result.failure(IllegalArgumentException("Salah satu nota sudah lunas."))
        }
        if (requestedAmount <= 0.5) {
            return Result.failure(IllegalArgumentException("Nominal potong nota harus lebih dari Rp 0."))
        }
        if (requestedAmount > maxAllowed + 0.5) {
            return Result.failure(
                IllegalArgumentException(
                    "Nominal melebihi batas potong maksimal (${Formatters.formatRupiah(maxAllowed)})."
                )
            )
        }
        if (payable.existingOffsets.size >= 30 || receivable.existingOffsets.size >= 30) {
            return Result.failure(IllegalArgumentException("Batas maksimal 30 potongan per nota tercapai."))
        }

        val applied = requestedAmount.coerceAtMost(maxAllowed)
        val offsetId = "off_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val cleanNote = note.trim().take(160)

        val payableRemainingRaw = (payable.currentUnpaid - applied).coerceAtLeast(0.0)
        val payableNextUnpaid = if (payableRemainingRaw <= 0.5) 0.0 else payableRemainingRaw
        val payableNextSettled = (payable.currentSettled + applied).coerceAtLeast(0.0)

        val receivableRemainingRaw = (receivable.currentUnpaid - applied).coerceAtLeast(0.0)
        val receivableNextUnpaid = if (receivableRemainingRaw <= 0.5) 0.0 else receivableRemainingRaw
        val receivableNextSettled = (receivable.currentSettled + applied).coerceAtLeast(0.0)

        val recordOnPayable = NoteOffsetRecord(
            offsetId = offsetId,
            dateMillis = dateMillis,
            amount = applied,
            counterpartModule = receivable.kind.moduleCode,
            counterpartType = receivable.kind.name,
            counterpartNoteId = receivable.id,
            counterpartLabel = receivable.printLabel,
            note = cleanNote
        )
        val recordOnReceivable = NoteOffsetRecord(
            offsetId = offsetId,
            dateMillis = dateMillis,
            amount = applied,
            counterpartModule = payable.kind.moduleCode,
            counterpartType = payable.kind.name,
            counterpartNoteId = payable.id,
            counterpartLabel = payable.printLabel,
            note = cleanNote
        )

        return Result.success(
            CrossNoteOffsetPlan(
                offsetId = offsetId,
                dateMillis = dateMillis,
                amount = applied,
                note = cleanNote,
                payableNote = payable,
                receivableNote = receivable,
                payableNextUnpaid = payableNextUnpaid,
                payableNextSettled = payableNextSettled,
                payableNextOffsets = payable.existingOffsets + recordOnPayable,
                receivableNextUnpaid = receivableNextUnpaid,
                receivableNextSettled = receivableNextSettled,
                receivableNextOffsets = receivable.existingOffsets + recordOnReceivable
            )
        )
    }
}
