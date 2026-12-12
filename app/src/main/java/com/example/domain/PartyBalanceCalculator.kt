package com.example.domain

import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.data.model.DebtActionMode
import com.example.data.model.DebtEntryType
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.PaymentMethod
import com.example.data.model.SalesTransaction
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.WeighingTransaction
import java.util.Locale
import kotlin.math.abs

enum class NoteAllocationMode(val label: String) {
    AUTO_OLDEST("Otomatis (Tertua)"),
    MANUAL("Pilih Manual")
}

data class UnpaidNoteCandidate(
    val noteId: String,
    val isPurchase: Boolean,
    val dateMillis: Long,
    val commodityName: String,
    val totalValue: Double,
    val currentUnpaid: Double,
    val currentSettled: Double,
    val collectionName: String = if (isPurchase) "transactions" else "sales",
    val isStoreModule: Boolean = false
)

data class PlannedNoteAllocation(
    val note: UnpaidNoteCandidate,
    val allocatedAmount: Double,
    val remainingAfter: Double
) {
    val willBecomePaid: Boolean
        get() = allocatedAmount > 0.5 && remainingAfter <= 0.5
}

data class NoteAllocationPlan(
    val allocations: List<PlannedNoteAllocation>,
    val totalAllocatedToNotes: Double,
    val excessAmount: Double,
    val balanceBefore: Double,
    val balanceAfter: Double
)

data class PartyLedgerSummary(
    val key: String,
    val contactType: ContactType,
    val name: String,
    val address: String,
    val phone: String,
    val savedContact: CustomerContact?,
    val initialReceivable: Double,
    val initialPayable: Double,
    val transactionReceivable: Double,
    val transactionPayable: Double,
    val totalKasbonGiven: Double,
    val totalReceivablePaid: Double,
    val totalLoanReceived: Double,
    val totalPayablePaid: Double,
    val currentReceivable: Double,
    val currentPayable: Double,
    val netBalance: Double,
    val unpaidNoteCount: Int,
    val openUnpaidNoteTotal: Double,
    val totalBayarOut: Double,
    val totalTerimaIn: Double,
    val transactionCount: Int,
    val totalTransactionValue: Double,
    val cashFlowTotal: Double,
    val bankFlowTotal: Double,
    val debtEntryCount: Int
) {
    val isReceivable: Boolean
        get() = netBalance > 0.5

    val isPayable: Boolean
        get() = netBalance < -0.5

    val isSettled: Boolean
        get() = abs(netBalance) <= 0.5
}

data class DebtCashImpact(
    val cashIn: Double = 0.0,
    val cashOut: Double = 0.0,
    val bankIn: Double = 0.0,
    val bankOut: Double = 0.0
)

object PartyBalanceCalculator {

    private val idLocale = Locale("id", "ID")

    fun normalizeName(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase(idLocale)

    fun partyKey(contactType: ContactType, name: String): String =
        "${contactType.name}::${normalizeName(name)}"

    fun computePartySummaries(
        contacts: List<CustomerContact>,
        purchases: List<WeighingTransaction>,
        sales: List<SalesTransaction>,
        debtEntries: List<DebtLedgerEntry>
    ): List<PartyLedgerSummary> {
        val contactMap = linkedMapOf<String, CustomerContact>()
        contacts.forEach { contact ->
            val cleanName = contact.name.trim()
            if (cleanName.isNotEmpty()) {
                val key = partyKey(contact.resolvedContactType(), cleanName)
                if (key !in contactMap) {
                    contactMap[key] = contact
                }
            }
        }

        val purchasesByKey = purchases
            .filter { it.sellerName.trim().isNotEmpty() }
            .groupBy { partyKey(ContactType.SUPPLIER, it.sellerName) }

        val salesByKey = sales
            .filter { it.buyerName.trim().isNotEmpty() }
            .groupBy { partyKey(ContactType.BUYER, it.buyerName) }

        val debtByKey = debtEntries
            .filter { it.contactName.trim().isNotEmpty() }
            .groupBy { partyKey(it.resolvedContactType(), it.contactName) }

        val allKeys = linkedSetOf<String>()
        allKeys.addAll(contactMap.keys)
        allKeys.addAll(purchasesByKey.keys)
        allKeys.addAll(salesByKey.keys)
        allKeys.addAll(debtByKey.keys)

        return allKeys.mapNotNull { key ->
            val saved = contactMap[key]
            val partyPurchases = purchasesByKey[key].orEmpty()
            val partySales = salesByKey[key].orEmpty()
            val partyDebts = debtByKey[key].orEmpty()

            val contactType = saved?.resolvedContactType()
                ?: partyDebts.firstOrNull()?.resolvedContactType()
                ?: if (partySales.isNotEmpty()) ContactType.BUYER else ContactType.SUPPLIER

            val displayName = saved?.name?.trim()?.takeIf { it.isNotEmpty() }
                ?: partyPurchases.firstOrNull()?.sellerName?.trim()?.takeIf { it.isNotEmpty() }
                ?: partySales.firstOrNull()?.buyerName?.trim()?.takeIf { it.isNotEmpty() }
                ?: partyDebts.firstOrNull()?.contactName?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@mapNotNull null

            val initialReceivable = (saved?.initialReceivable ?: 0.0).coerceAtLeast(0.0)
            val initialPayable = (saved?.initialPayable ?: 0.0).coerceAtLeast(0.0)

            // Non-cash obligation of notes = unpaidAmount + settledAmount (= total - cash - bank).
            // Keeping settledAmount separate from cashPaid/cashReceived preserves exact historical
            // cash dates & balance sheets while letting unpaidAmount drop to 0 when settled.
            val txReceivableObligation = if (contactType == ContactType.BUYER) {
                partySales.sumOf { it.totalNonCashObligation }
            } else {
                0.0
            }
            val txPayableObligation = if (contactType == ContactType.SUPPLIER) {
                partyPurchases.sumOf { it.totalNonCashObligation }
            } else {
                0.0
            }

            val openUnpaidNotesCount = if (contactType == ContactType.SUPPLIER) {
                partyPurchases.count { it.unpaidAmount > 0.5 }
            } else {
                partySales.count { it.unpaidAmount > 0.5 }
            }
            val openUnpaidNoteTotal = if (contactType == ContactType.SUPPLIER) {
                partyPurchases.sumOf { it.unpaidAmount.coerceAtLeast(0.0) }
            } else {
                partySales.sumOf { it.unpaidAmount.coerceAtLeast(0.0) }
            }

            var kasbonGiven = 0.0
            var receivablePaid = 0.0
            var loanReceived = 0.0
            var payablePaid = 0.0

            partyDebts.forEach { entry ->
                val amt = entry.amount.coerceAtLeast(0.0)
                when (entry.resolvedEntryType()) {
                    DebtEntryType.GIVE_KASBON -> kasbonGiven += amt
                    DebtEntryType.RECEIVE_RECEIVABLE -> receivablePaid += amt
                    DebtEntryType.RECEIVE_LOAN -> loanReceived += amt
                    DebtEntryType.PAY_PAYABLE -> payablePaid += amt
                }
            }

            val totalBayarOut = kasbonGiven + payablePaid
            val totalTerimaIn = receivablePaid + loanReceived

            // Single unified running balance (Rekening Koran):
            //   (+) Positive = Piutang (party owes us: kasbon nasabah / piutang buyer)
            //   (-) Negative = Utang Kita (we owe party: unpaid purchase notes / titipan & pinjaman bos)
            //   (0) Zero     = Lunas / Impas
            val rawNetBalance = (initialReceivable - initialPayable) +
                (txReceivableObligation - txPayableObligation) +
                (totalBayarOut - totalTerimaIn)
            val netBalance = if (abs(rawNetBalance) <= 0.5) 0.0 else rawNetBalance
            val currentReceivable = netBalance.coerceAtLeast(0.0)
            val currentPayable = (-netBalance).coerceAtLeast(0.0)

            val txCount = if (contactType == ContactType.SUPPLIER) partyPurchases.size else partySales.size
            val totalTxValue = if (contactType == ContactType.SUPPLIER) {
                partyPurchases.sumOf { it.totalPrice }
            } else {
                partySales.sumOf { it.totalRevenue }
            }
            val cashFlow = if (contactType == ContactType.SUPPLIER) {
                partyPurchases.sumOf { it.cashPaid }
            } else {
                partySales.sumOf { it.cashReceived }
            }
            val bankFlow = if (contactType == ContactType.SUPPLIER) {
                partyPurchases.sumOf { it.bankPaid }
            } else {
                partySales.sumOf { it.bankReceived }
            }

            PartyLedgerSummary(
                key = key,
                contactType = contactType,
                name = displayName,
                address = saved?.address?.trim().orEmpty(),
                phone = saved?.phone?.trim().orEmpty(),
                savedContact = saved,
                initialReceivable = initialReceivable,
                initialPayable = initialPayable,
                transactionReceivable = txReceivableObligation,
                transactionPayable = txPayableObligation,
                totalKasbonGiven = kasbonGiven,
                totalReceivablePaid = receivablePaid,
                totalLoanReceived = loanReceived,
                totalPayablePaid = payablePaid,
                currentReceivable = currentReceivable,
                currentPayable = currentPayable,
                netBalance = netBalance,
                unpaidNoteCount = openUnpaidNotesCount,
                openUnpaidNoteTotal = openUnpaidNoteTotal,
                totalBayarOut = totalBayarOut,
                totalTerimaIn = totalTerimaIn,
                transactionCount = txCount,
                totalTransactionValue = totalTxValue,
                cashFlowTotal = cashFlow,
                bankFlowTotal = bankFlow,
                debtEntryCount = partyDebts.size
            )
        }.sortedBy { it.name.lowercase(idLocale) }
    }

    fun buildUnpaidNoteCandidates(
        party: PartyLedgerSummary,
        actionMode: DebtActionMode,
        purchases: List<WeighingTransaction>,
        sales: List<SalesTransaction>,
        storePurchases: List<StorePurchase> = emptyList(),
        storeSales: List<StoreSale> = emptyList()
    ): List<UnpaidNoteCandidate> {
        val normName = normalizeName(party.name)
        val result = mutableListOf<UnpaidNoteCandidate>()

        when (actionMode) {
            DebtActionMode.BAYAR -> {
                purchases
                    .filter {
                        it.id.isNotBlank() &&
                            it.unpaidAmount > 0.5 &&
                            normalizeName(it.sellerName) == normName
                    }
                    .forEach { tx ->
                        result.add(
                            UnpaidNoteCandidate(
                                noteId = tx.id,
                                isPurchase = true,
                                dateMillis = tx.transactionDateMillis,
                                commodityName = tx.commodityName,
                                totalValue = tx.totalPrice,
                                currentUnpaid = tx.unpaidAmount.coerceAtLeast(0.0),
                                currentSettled = tx.settledAmount.coerceAtLeast(0.0),
                                collectionName = "transactions",
                                isStoreModule = false
                            )
                        )
                    }
                storePurchases
                    .filter {
                        it.id.isNotBlank() &&
                            it.unpaidAmount > 0.5 &&
                            normalizeName(it.supplierName) == normName
                    }
                    .forEach { sp ->
                        val itemSummary = sp.items.firstOrNull()?.productName.orEmpty().ifBlank { "Stok Toko" }
                        val ref = sp.voucherNumber.ifBlank { itemSummary }
                        result.add(
                            UnpaidNoteCandidate(
                                noteId = sp.id,
                                isPurchase = true,
                                dateMillis = sp.purchaseDateMillis,
                                commodityName = "[Toko] Beli $ref",
                                totalValue = sp.totalAmount,
                                currentUnpaid = sp.unpaidAmount.coerceAtLeast(0.0),
                                currentSettled = sp.settledAmount.coerceAtLeast(0.0),
                                collectionName = "storePurchases",
                                isStoreModule = true
                            )
                        )
                    }
            }

            DebtActionMode.TERIMA -> {
                sales
                    .filter {
                        it.id.isNotBlank() &&
                            it.unpaidAmount > 0.5 &&
                            normalizeName(it.buyerName) == normName
                    }
                    .forEach { sale ->
                        result.add(
                            UnpaidNoteCandidate(
                                noteId = sale.id,
                                isPurchase = false,
                                dateMillis = sale.saleDateMillis,
                                commodityName = sale.commodityName,
                                totalValue = sale.totalRevenue,
                                currentUnpaid = sale.unpaidAmount.coerceAtLeast(0.0),
                                currentSettled = sale.settledAmount.coerceAtLeast(0.0),
                                collectionName = "sales",
                                isStoreModule = false
                            )
                        )
                    }
                storeSales
                    .filter {
                        it.id.isNotBlank() &&
                            it.isApproved &&
                            !it.quickCashSale &&
                            it.unpaidAmount > 0.5 &&
                            normalizeName(it.customerName) == normName
                    }
                    .forEach { ss ->
                        val firstItem = ss.items.firstOrNull()?.productName.orEmpty().ifBlank { "Belanja" }
                        val ref = ss.orderNumber.ifBlank { firstItem }
                        result.add(
                            UnpaidNoteCandidate(
                                noteId = ss.id,
                                isPurchase = false,
                                dateMillis = ss.saleDateMillis,
                                commodityName = "[Toko] $ref ($firstItem)",
                                totalValue = ss.totalAmount,
                                currentUnpaid = ss.unpaidAmount.coerceAtLeast(0.0),
                                currentSettled = ss.settledAmount.coerceAtLeast(0.0),
                                collectionName = "storeSales",
                                isStoreModule = true
                            )
                        )
                    }
            }
        }
        return result.sortedBy { it.dateMillis }
    }

    fun computeNoteAllocationPlan(
        actionMode: DebtActionMode,
        amount: Double,
        currentNetBalance: Double,
        candidates: List<UnpaidNoteCandidate>,
        allocationMode: NoteAllocationMode,
        selectedManualIds: Set<String>
    ): NoteAllocationPlan {
        val cleanAmount = amount.coerceAtLeast(0.0)
        val ordered = when (allocationMode) {
            NoteAllocationMode.AUTO_OLDEST -> candidates.sortedBy { it.dateMillis }
            NoteAllocationMode.MANUAL -> candidates
                .filter { it.noteId in selectedManualIds }
                .sortedBy { it.dateMillis }
        }

        var remaining = cleanAmount
        val allocations = mutableListOf<PlannedNoteAllocation>()
        for (note in ordered) {
            if (remaining <= 0.005) break
            val unpaid = note.currentUnpaid.coerceAtLeast(0.0)
            if (unpaid <= 0.5) continue
            val applied = minOf(remaining, unpaid)
            remaining = (remaining - applied).coerceAtLeast(0.0)
            val remAfterRaw = (unpaid - applied).coerceAtLeast(0.0)
            val remAfter = if (remAfterRaw <= 0.5) 0.0 else remAfterRaw
            allocations.add(
                PlannedNoteAllocation(
                    note = note,
                    allocatedAmount = applied,
                    remainingAfter = remAfter
                )
            )
        }

        val totalAllocated = allocations.sumOf { it.allocatedAmount }
        val rawExcess = (cleanAmount - totalAllocated).coerceAtLeast(0.0)
        val excess = if (rawExcess <= 0.5) 0.0 else rawExcess

        val rawAfter = when (actionMode) {
            DebtActionMode.BAYAR -> currentNetBalance + cleanAmount
            DebtActionMode.TERIMA -> currentNetBalance - cleanAmount
        }
        val balanceAfter = if (abs(rawAfter) <= 0.5) 0.0 else rawAfter

        return NoteAllocationPlan(
            allocations = allocations,
            totalAllocatedToNotes = totalAllocated,
            excessAmount = excess,
            balanceBefore = if (abs(currentNetBalance) <= 0.5) 0.0 else currentNetBalance,
            balanceAfter = balanceAfter
        )
    }

    fun resolveStoredEntryType(
        actionMode: DebtActionMode,
        currentNetBalance: Double,
        allocatedToNotesTotal: Double
    ): DebtEntryType {
        return when (actionMode) {
            DebtActionMode.BAYAR -> {
                if (allocatedToNotesTotal > 0.5 || currentNetBalance < -0.5) {
                    DebtEntryType.PAY_PAYABLE
                } else {
                    DebtEntryType.GIVE_KASBON
                }
            }

            DebtActionMode.TERIMA -> {
                if (allocatedToNotesTotal > 0.5 || currentNetBalance > 0.5) {
                    DebtEntryType.RECEIVE_RECEIVABLE
                } else {
                    DebtEntryType.RECEIVE_LOAN
                }
            }
        }
    }

    fun computeDebtCashImpact(debtEntries: List<DebtLedgerEntry>): DebtCashImpact {
        var cashIn = 0.0
        var cashOut = 0.0
        var bankIn = 0.0
        var bankOut = 0.0

        debtEntries.forEach { entry ->
            val amt = entry.amount.coerceAtLeast(0.0)
            val isInflow = entry.resolvedEntryType().isCashInflow
            when (entry.resolvedPaymentMethod()) {
                PaymentMethod.CASH -> if (isInflow) cashIn += amt else cashOut += amt
                PaymentMethod.BANK -> if (isInflow) bankIn += amt else bankOut += amt
            }
        }
        return DebtCashImpact(
            cashIn = cashIn,
            cashOut = cashOut,
            bankIn = bankIn,
            bankOut = bankOut
        )
    }
}
