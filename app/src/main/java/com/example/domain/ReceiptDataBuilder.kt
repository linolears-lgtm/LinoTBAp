package com.example.domain

import com.example.data.model.ContactType
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.SalesTransaction
import com.example.data.model.WeighingTransaction
import kotlin.math.abs

data class ReceiptPaymentHistoryItem(
    val dateMillis: Long,
    val label: String,
    val amount: Double,
    val note: String = "",
    val detail: String = "",
    val isInitialNotePayment: Boolean = false
)

data class PartyBalanceFooter(
    val label: String,
    val amount: Double,
    val isCustomerDebt: Boolean
)

data class LinkedNoteMiniSummary(
    val noteId: String,
    val isPurchase: Boolean,
    val dateMillis: Long,
    val partyName: String,
    val commodityName: String,
    val netWeightKg: Double,
    val pricePerKg: Double,
    val totalAmount: Double,
    val unpaidAmount: Double
) {
    val isPaidOff: Boolean
        get() = unpaidAmount <= 0.5

    val statusLabel: String
        get() = if (isPaidOff) "LUNAS" else "Sisa ${Formatters.formatRupiah(unpaidAmount)}"
}

data class LinkedNoteAllocationDetail(
    val summary: LinkedNoteMiniSummary,
    val allocatedAmount: Double
)

object ReceiptDataBuilder {

    fun buildPartyBalanceFooter(netBalance: Double?): PartyBalanceFooter? {
        if (netBalance == null || abs(netBalance) <= 0.5) return null
        return if (netBalance > 0.5) {
            PartyBalanceFooter(
                label = "Sisa Utang",
                amount = netBalance,
                isCustomerDebt = true
            )
        } else {
            PartyBalanceFooter(
                label = "Sisa Simpanan",
                amount = abs(netBalance),
                isCustomerDebt = false
            )
        }
    }

    fun resolvePartyNetBalance(
        contactType: ContactType,
        partyName: String,
        partySummaries: List<PartyLedgerSummary>
    ): Double? {
        val clean = partyName.trim()
        if (clean.isEmpty()) return null
        val key = PartyBalanceCalculator.partyKey(contactType, clean)
        return partySummaries.firstOrNull { it.key == key }?.netBalance
    }

    fun buildPurchasePaymentHistory(
        transaction: WeighingTransaction,
        debtEntries: List<DebtLedgerEntry>
    ): List<ReceiptPaymentHistoryItem> {
        val txId = transaction.id.trim()
        val linkedEntries = if (txId.isEmpty()) {
            emptyList()
        } else {
            debtEntries
                .filter { entry -> entry.parsedNoteAllocations().any { it.noteId == txId } }
                .sortedBy { it.entryDateMillis }
        }

        val subsequentAllocatedSum = linkedEntries.sumOf { entry ->
            entry.parsedNoteAllocations()
                .filter { it.noteId == txId }
                .sumOf { it.amount }
        }
        val crossNoteOffsetSum = transaction.totalOffsetAmount
        val initialOffsetAmount = (transaction.settledAmount - subsequentAllocatedSum - crossNoteOffsetSum)
            .let { if (it <= 0.5) 0.0 else it }

        val items = mutableListOf<ReceiptPaymentHistoryItem>()
        if (initialOffsetAmount > 0.5) {
            items.add(
                ReceiptPaymentHistoryItem(
                    dateMillis = transaction.transactionDateMillis,
                    label = "Potong Saldo (Awal)",
                    amount = initialOffsetAmount,
                    isInitialNotePayment = true
                )
            )
        }
        transaction.noteOffsets.forEach { offset ->
            if (offset.amount > 0.5) {
                val ref = offset.counterpartLabel.ifBlank { "Nota Lain" }
                items.add(
                    ReceiptPaymentHistoryItem(
                        dateMillis = offset.dateMillis.takeIf { it > 0L } ?: transaction.transactionDateMillis,
                        label = "Potong Nota ($ref)",
                        amount = offset.amount,
                        note = offset.note.trim(),
                        isInitialNotePayment = false
                    )
                )
            }
        }
        if (transaction.cashPaid > 0.5) {
            val cashLabel = if (transaction.cashAccountName.isNotBlank()) {
                "Bayar Tunai (${transaction.cashAccountName})"
            } else {
                "Bayar Tunai"
            }
            items.add(
                ReceiptPaymentHistoryItem(
                    dateMillis = transaction.transactionDateMillis,
                    label = cashLabel,
                    amount = transaction.cashPaid,
                    isInitialNotePayment = true
                )
            )
        }
        if (transaction.bankPaid > 0.5) {
            val bankLabel = if (transaction.bankAccountName.isNotBlank()) {
                "Bayar Bank (${transaction.bankAccountName})"
            } else {
                "Bayar Bank"
            }
            items.add(
                ReceiptPaymentHistoryItem(
                    dateMillis = transaction.transactionDateMillis,
                    label = bankLabel,
                    amount = transaction.bankPaid,
                    detail = transaction.bankTransferDetail.trim(),
                    isInitialNotePayment = true
                )
            )
        }

        linkedEntries.forEach { entry ->
            val allocated = entry.parsedNoteAllocations()
                .filter { it.noteId == txId }
                .sumOf { it.amount }
            if (allocated > 0.5) {
                val methodOrAccount = entry.accountName.ifBlank { entry.resolvedPaymentMethod().label }
                items.add(
                    ReceiptPaymentHistoryItem(
                        dateMillis = entry.entryDateMillis,
                        label = "Pelunasan ($methodOrAccount)",
                        amount = allocated,
                        note = entry.note.trim(),
                        detail = entry.bankTransferDetail.trim(),
                        isInitialNotePayment = false
                    )
                )
            }
        }

        return items.sortedBy { it.dateMillis }
    }

    /**
     * Aggregates payment history across multiple merged purchase weighing notes:
     * - Initial offsets, cross-note offsets, initial cash and bank payments per note
     * - Subsequent debt ledger settlements allocated to any note in the merged group (deduplicated per ledger entry)
     */
    fun buildMergedPurchasePaymentHistory(
        transactions: List<WeighingTransaction>,
        debtEntries: List<DebtLedgerEntry>
    ): List<ReceiptPaymentHistoryItem> {
        if (transactions.isEmpty()) return emptyList()
        val ordered = transactions.sortedBy { it.transactionDateMillis }
        val txIds = ordered.mapNotNull { it.id.trim().takeIf { id -> id.isNotEmpty() } }.toSet()
        val items = mutableListOf<ReceiptPaymentHistoryItem>()

        ordered.forEach { tx ->
            val txId = tx.id.trim()
            val subsequentAllocatedSum = if (txId.isEmpty()) {
                0.0
            } else {
                debtEntries.sumOf { entry ->
                    entry.parsedNoteAllocations()
                        .filter { it.noteId == txId }
                        .sumOf { it.amount }
                }
            }
            val crossNoteOffsetSum = tx.totalOffsetAmount
            val initialOffsetAmount = (tx.settledAmount - subsequentAllocatedSum - crossNoteOffsetSum)
                .let { if (it <= 0.5) 0.0 else it }

            if (initialOffsetAmount > 0.5) {
                items.add(
                    ReceiptPaymentHistoryItem(
                        dateMillis = tx.transactionDateMillis,
                        label = "Potong Saldo (Awal)",
                        amount = initialOffsetAmount,
                        isInitialNotePayment = true
                    )
                )
            }
            tx.noteOffsets.forEach { offset ->
                if (offset.amount > 0.5) {
                    val ref = offset.counterpartLabel.ifBlank { "Nota Lain" }
                    items.add(
                        ReceiptPaymentHistoryItem(
                            dateMillis = offset.dateMillis.takeIf { it > 0L } ?: tx.transactionDateMillis,
                            label = "Potong Nota ($ref)",
                            amount = offset.amount,
                            note = offset.note.trim(),
                            isInitialNotePayment = false
                        )
                    )
                }
            }
            if (tx.cashPaid > 0.5) {
                val cashLabel = if (tx.cashAccountName.isNotBlank()) {
                    "Bayar Tunai (${tx.cashAccountName})"
                } else {
                    "Bayar Tunai"
                }
                items.add(
                    ReceiptPaymentHistoryItem(
                        dateMillis = tx.transactionDateMillis,
                        label = cashLabel,
                        amount = tx.cashPaid,
                        isInitialNotePayment = true
                    )
                )
            }
            if (tx.bankPaid > 0.5) {
                val bankLabel = if (tx.bankAccountName.isNotBlank()) {
                    "Bayar Bank (${tx.bankAccountName})"
                } else {
                    "Bayar Bank"
                }
                items.add(
                    ReceiptPaymentHistoryItem(
                        dateMillis = tx.transactionDateMillis,
                        label = bankLabel,
                        amount = tx.bankPaid,
                        detail = tx.bankTransferDetail.trim(),
                        isInitialNotePayment = true
                    )
                )
            }
        }

        if (txIds.isNotEmpty()) {
            debtEntries
                .sortedBy { it.entryDateMillis }
                .forEach { entry ->
                    val allocated = entry.parsedNoteAllocations()
                        .filter { it.noteId in txIds }
                        .sumOf { it.amount }
                    if (allocated > 0.5) {
                        val methodOrAccount = entry.accountName.ifBlank { entry.resolvedPaymentMethod().label }
                        items.add(
                            ReceiptPaymentHistoryItem(
                                dateMillis = entry.entryDateMillis,
                                label = "Pelunasan ($methodOrAccount)",
                                amount = allocated,
                                note = entry.note.trim(),
                                detail = entry.bankTransferDetail.trim(),
                                isInitialNotePayment = false
                            )
                        )
                    }
                }
        }

        return items.sortedBy { it.dateMillis }
    }

    fun buildSalePaymentHistory(
        sale: SalesTransaction,
        debtEntries: List<DebtLedgerEntry>
    ): List<ReceiptPaymentHistoryItem> {
        val saleId = sale.id.trim()
        val linkedEntries = if (saleId.isEmpty()) {
            emptyList()
        } else {
            debtEntries
                .filter { entry -> entry.parsedNoteAllocations().any { it.noteId == saleId } }
                .sortedBy { it.entryDateMillis }
        }

        val subsequentAllocatedSum = linkedEntries.sumOf { entry ->
            entry.parsedNoteAllocations()
                .filter { it.noteId == saleId }
                .sumOf { it.amount }
        }
        val crossNoteOffsetSum = sale.totalOffsetAmount
        val initialOffsetAmount = (sale.settledAmount - subsequentAllocatedSum - crossNoteOffsetSum)
            .let { if (it <= 0.5) 0.0 else it }

        val items = mutableListOf<ReceiptPaymentHistoryItem>()
        if (initialOffsetAmount > 0.5) {
            items.add(
                ReceiptPaymentHistoryItem(
                    dateMillis = sale.saleDateMillis,
                    label = "Potong Saldo (Awal)",
                    amount = initialOffsetAmount,
                    isInitialNotePayment = true
                )
            )
        }
        sale.noteOffsets.forEach { offset ->
            if (offset.amount > 0.5) {
                val ref = offset.counterpartLabel.ifBlank { "Nota Lain" }
                items.add(
                    ReceiptPaymentHistoryItem(
                        dateMillis = offset.dateMillis.takeIf { it > 0L } ?: sale.saleDateMillis,
                        label = "Potong Nota ($ref)",
                        amount = offset.amount,
                        note = offset.note.trim(),
                        isInitialNotePayment = false
                    )
                )
            }
        }
        if (sale.cashReceived > 0.5) {
            val cashLabel = if (sale.cashAccountName.isNotBlank()) {
                "Terima Tunai (${sale.cashAccountName})"
            } else {
                "Terima Tunai"
            }
            items.add(
                ReceiptPaymentHistoryItem(
                    dateMillis = sale.saleDateMillis,
                    label = cashLabel,
                    amount = sale.cashReceived,
                    isInitialNotePayment = true
                )
            )
        }
        if (sale.bankReceived > 0.5) {
            val bankLabel = if (sale.bankAccountName.isNotBlank()) {
                "Terima Bank (${sale.bankAccountName})"
            } else {
                "Terima Bank"
            }
            items.add(
                ReceiptPaymentHistoryItem(
                    dateMillis = sale.saleDateMillis,
                    label = bankLabel,
                    amount = sale.bankReceived,
                    detail = sale.bankTransferDetail.trim(),
                    isInitialNotePayment = true
                )
            )
        }

        linkedEntries.forEach { entry ->
            val allocated = entry.parsedNoteAllocations()
                .filter { it.noteId == saleId }
                .sumOf { it.amount }
            if (allocated > 0.5) {
                val methodOrAccount = entry.accountName.ifBlank { entry.resolvedPaymentMethod().label }
                items.add(
                    ReceiptPaymentHistoryItem(
                        dateMillis = entry.entryDateMillis,
                        label = "Pelunasan ($methodOrAccount)",
                        amount = allocated,
                        note = entry.note.trim(),
                        detail = entry.bankTransferDetail.trim(),
                        isInitialNotePayment = false
                    )
                )
            }
        }

        return items.sortedBy { it.dateMillis }
    }

    fun buildLinkedNoteSummaries(
        entry: DebtLedgerEntry,
        purchases: List<WeighingTransaction>,
        sales: List<SalesTransaction>
    ): List<LinkedNoteAllocationDetail> {
        val allocations = entry.parsedNoteAllocations()
        if (allocations.isEmpty()) return emptyList()

        val purchaseMap = purchases.associateBy { it.id }
        val saleMap = sales.associateBy { it.id }

        return allocations.mapNotNull { alloc ->
            val purchase = purchaseMap[alloc.noteId]
            if (purchase != null) {
                LinkedNoteAllocationDetail(
                    summary = LinkedNoteMiniSummary(
                        noteId = purchase.id,
                        isPurchase = true,
                        dateMillis = purchase.transactionDateMillis,
                        partyName = purchase.sellerName,
                        commodityName = purchase.commodityName,
                        netWeightKg = purchase.netWeightKg,
                        pricePerKg = purchase.pricePerKg,
                        totalAmount = purchase.totalPrice,
                        unpaidAmount = purchase.unpaidAmount
                    ),
                    allocatedAmount = alloc.amount
                )
            } else {
                val sale = saleMap[alloc.noteId]
                sale?.let {
                    LinkedNoteAllocationDetail(
                        summary = LinkedNoteMiniSummary(
                            noteId = it.id,
                            isPurchase = false,
                            dateMillis = it.saleDateMillis,
                            partyName = it.buyerName,
                            commodityName = it.commodityName,
                            netWeightKg = it.actualSoldKg,
                            pricePerKg = it.sellPricePerKg,
                            totalAmount = it.totalRevenue,
                            unpaidAmount = it.unpaidAmount
                        ),
                        allocatedAmount = alloc.amount
                    )
                }
            }
        }
    }
}
