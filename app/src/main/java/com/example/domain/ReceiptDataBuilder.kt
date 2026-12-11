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
        val initialOffsetAmount = (transaction.settledAmount - subsequentAllocatedSum)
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
        if (transaction.cashPaid > 0.5) {
            items.add(
                ReceiptPaymentHistoryItem(
                    dateMillis = transaction.transactionDateMillis,
                    label = "Bayar Tunai",
                    amount = transaction.cashPaid,
                    isInitialNotePayment = true
                )
            )
        }
        if (transaction.bankPaid > 0.5) {
            items.add(
                ReceiptPaymentHistoryItem(
                    dateMillis = transaction.transactionDateMillis,
                    label = "Bayar Bank",
                    amount = transaction.bankPaid,
                    isInitialNotePayment = true
                )
            )
        }

        linkedEntries.forEach { entry ->
            val allocated = entry.parsedNoteAllocations()
                .filter { it.noteId == txId }
                .sumOf { it.amount }
            if (allocated > 0.5) {
                items.add(
                    ReceiptPaymentHistoryItem(
                        dateMillis = entry.entryDateMillis,
                        label = "Pelunasan (${entry.resolvedPaymentMethod().label})",
                        amount = allocated,
                        note = entry.note.trim(),
                        isInitialNotePayment = false
                    )
                )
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
        val initialOffsetAmount = (sale.settledAmount - subsequentAllocatedSum)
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
        if (sale.cashReceived > 0.5) {
            items.add(
                ReceiptPaymentHistoryItem(
                    dateMillis = sale.saleDateMillis,
                    label = "Terima Tunai",
                    amount = sale.cashReceived,
                    isInitialNotePayment = true
                )
            )
        }
        if (sale.bankReceived > 0.5) {
            items.add(
                ReceiptPaymentHistoryItem(
                    dateMillis = sale.saleDateMillis,
                    label = "Terima Bank",
                    amount = sale.bankReceived,
                    isInitialNotePayment = true
                )
            )
        }

        linkedEntries.forEach { entry ->
            val allocated = entry.parsedNoteAllocations()
                .filter { it.noteId == saleId }
                .sumOf { it.amount }
            if (allocated > 0.5) {
                items.add(
                    ReceiptPaymentHistoryItem(
                        dateMillis = entry.entryDateMillis,
                        label = "Pelunasan (${entry.resolvedPaymentMethod().label})",
                        amount = allocated,
                        note = entry.note.trim(),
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
