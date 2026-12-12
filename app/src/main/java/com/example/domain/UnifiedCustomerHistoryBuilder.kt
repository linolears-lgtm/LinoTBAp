package com.example.domain

import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.data.model.DebtEntryType
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.SalesTransaction
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.SyncedSale
import com.example.data.model.SyncedTransaction
import com.example.data.model.WeighingTransaction

enum class UnifiedHistoryFilter(val label: String) {
    ALL("Semua"),
    HASIL_BUMI("Hasil Bumi"),
    TOKO_POS("Toko / POS"),
    FINANCE("Keuangan")
}

sealed class UnifiedCustomerHistoryEntry {
    abstract val stableKey: String
    abstract val timestampMillis: Long
    abstract val isStoreModule: Boolean
    abstract val isFinanceMutation: Boolean

    data class HasilBumiPurchase(val synced: SyncedTransaction) : UnifiedCustomerHistoryEntry() {
        override val stableKey: String get() = "hb_p_${synced.transaction.id}_${synced.transaction.transactionDateMillis}"
        override val timestampMillis: Long get() = synced.transaction.transactionDateMillis
        override val isStoreModule: Boolean get() = false
        override val isFinanceMutation: Boolean get() = false
    }

    data class HasilBumiSale(val synced: SyncedSale) : UnifiedCustomerHistoryEntry() {
        override val stableKey: String get() = "hb_s_${synced.sale.id}_${synced.sale.saleDateMillis}"
        override val timestampMillis: Long get() = synced.sale.saleDateMillis
        override val isStoreModule: Boolean get() = false
        override val isFinanceMutation: Boolean get() = false
    }

    data class StoreSaleEntry(val sale: StoreSale) : UnifiedCustomerHistoryEntry() {
        override val stableKey: String get() = "pos_s_${sale.id}_${sale.saleDateMillis}"
        override val timestampMillis: Long get() = sale.saleDateMillis
        override val isStoreModule: Boolean get() = true
        override val isFinanceMutation: Boolean get() = false
    }

    data class StorePurchaseEntry(val purchase: StorePurchase) : UnifiedCustomerHistoryEntry() {
        override val stableKey: String get() = "pos_p_${purchase.id}_${purchase.purchaseDateMillis}"
        override val timestampMillis: Long get() = purchase.purchaseDateMillis
        override val isStoreModule: Boolean get() = true
        override val isFinanceMutation: Boolean get() = false
    }

    data class DebtMutation(val entry: DebtLedgerEntry) : UnifiedCustomerHistoryEntry() {
        override val stableKey: String get() = "debt_${entry.id}_${entry.entryDateMillis}"
        override val timestampMillis: Long get() = entry.entryDateMillis
        override val isStoreModule: Boolean get() = entry.isStoreModule
        override val isFinanceMutation: Boolean get() = true
    }
}

data class CombinedCustomerBalance(
    val hasilBumiNet: Double,
    val storeNet: Double,
    val totalNet: Double,
    val totalEntryCount: Int
)

object UnifiedCustomerHistoryBuilder {

    fun buildUnifiedHistory(
        partyName: String,
        hasilBumiPurchases: List<SyncedTransaction>,
        hasilBumiSales: List<SyncedSale>,
        storeSales: List<StoreSale>,
        storePurchases: List<StorePurchase>,
        debtEntries: List<DebtLedgerEntry>
    ): List<UnifiedCustomerHistoryEntry> {
        val norm = PartyBalanceCalculator.normalizeName(partyName)
        if (norm.isEmpty()) return emptyList()

        val combined = mutableListOf<UnifiedCustomerHistoryEntry>()

        hasilBumiPurchases
            .filter { PartyBalanceCalculator.normalizeName(it.transaction.sellerName) == norm }
            .forEach { combined.add(UnifiedCustomerHistoryEntry.HasilBumiPurchase(it)) }

        hasilBumiSales
            .filter { PartyBalanceCalculator.normalizeName(it.sale.buyerName) == norm }
            .forEach { combined.add(UnifiedCustomerHistoryEntry.HasilBumiSale(it)) }

        storeSales
            .filter { !it.quickCashSale && PartyBalanceCalculator.normalizeName(it.customerName) == norm }
            .forEach { combined.add(UnifiedCustomerHistoryEntry.StoreSaleEntry(it)) }

        storePurchases
            .filter { PartyBalanceCalculator.normalizeName(it.supplierName) == norm }
            .forEach { combined.add(UnifiedCustomerHistoryEntry.StorePurchaseEntry(it)) }

        debtEntries
            .filter { PartyBalanceCalculator.normalizeName(it.contactName) == norm }
            .forEach { combined.add(UnifiedCustomerHistoryEntry.DebtMutation(it)) }

        return combined.sortedByDescending { it.timestampMillis }
    }

    fun filterHistory(
        entries: List<UnifiedCustomerHistoryEntry>,
        filter: UnifiedHistoryFilter
    ): List<UnifiedCustomerHistoryEntry> {
        return when (filter) {
            UnifiedHistoryFilter.ALL -> entries
            UnifiedHistoryFilter.HASIL_BUMI -> entries.filter { !it.isStoreModule && !it.isFinanceMutation }
            UnifiedHistoryFilter.TOKO_POS -> entries.filter { it.isStoreModule && !it.isFinanceMutation }
            UnifiedHistoryFilter.FINANCE -> entries.filter { it.isFinanceMutation }
        }
    }

    /**
     * Computes combined net balance for a customer/supplier across BOTH Hasil Bumi and Toko POS.
     * Positive (+) = Piutang (they owe us); Negative (-) = Utang Kita (we owe them).
     */
    fun computeCombinedBalance(
        partyName: String,
        contactType: ContactType?,
        contacts: List<CustomerContact>,
        hasilBumiPurchases: List<WeighingTransaction>,
        hasilBumiSales: List<SalesTransaction>,
        storeSales: List<StoreSale>,
        storePurchases: List<StorePurchase>,
        debtEntries: List<DebtLedgerEntry>
    ): CombinedCustomerBalance {
        val norm = PartyBalanceCalculator.normalizeName(partyName)
        if (norm.isEmpty()) return CombinedCustomerBalance(0.0, 0.0, 0.0, 0)

        val hbSummaries = PartyBalanceCalculator.computePartySummaries(
            contacts = contacts,
            purchases = hasilBumiPurchases,
            sales = hasilBumiSales,
            debtEntries = debtEntries.filter { !it.isStoreModule }
        )
        val hbNet = hbSummaries
            .filter {
                PartyBalanceCalculator.normalizeName(it.name) == norm &&
                    (contactType == null || it.contactType == contactType)
            }
            .sumOf { it.netBalance }

        val matchingStoreSales = storeSales.filter {
            it.isApproved && !it.quickCashSale && PartyBalanceCalculator.normalizeName(it.customerName) == norm
        }
        val matchingStorePurchases = storePurchases.filter {
            PartyBalanceCalculator.normalizeName(it.supplierName) == norm
        }
        val storeDebts = debtEntries.filter {
            it.isStoreModule && PartyBalanceCalculator.normalizeName(it.contactName) == norm
        }

        val storeReceivableObligation = matchingStoreSales.sumOf {
            (it.unpaidAmount.coerceAtLeast(0.0) + it.settledAmount.coerceAtLeast(0.0) - it.totalOffsetAmount)
                .coerceAtLeast(0.0)
        }
        val storeReceivableSettled = storeDebts
            .filter { it.resolvedEntryType() == DebtEntryType.RECEIVE_RECEIVABLE }
            .sumOf { it.amount }
        val storeReceivableNet = (storeReceivableObligation - storeReceivableSettled).coerceAtLeast(0.0)

        val storePayableObligation = matchingStorePurchases.sumOf {
            (it.unpaidAmount.coerceAtLeast(0.0) + it.settledAmount.coerceAtLeast(0.0) - it.totalOffsetAmount)
                .coerceAtLeast(0.0)
        }
        val storePayableSettled = storeDebts
            .filter { it.resolvedEntryType() == DebtEntryType.PAY_PAYABLE }
            .sumOf { it.amount }
        val storePayableNet = (storePayableObligation - storePayableSettled).coerceAtLeast(0.0)

        val storeNet = storeReceivableNet - storePayableNet

        val hbCount = hasilBumiPurchases.count { PartyBalanceCalculator.normalizeName(it.sellerName) == norm } +
            hasilBumiSales.count { PartyBalanceCalculator.normalizeName(it.buyerName) == norm }
        val posCount = storeSales.count { !it.quickCashSale && PartyBalanceCalculator.normalizeName(it.customerName) == norm } +
            matchingStorePurchases.size
        val debtCount = debtEntries.count { PartyBalanceCalculator.normalizeName(it.contactName) == norm }

        return CombinedCustomerBalance(
            hasilBumiNet = hbNet,
            storeNet = storeNet,
            totalNet = hbNet + storeNet,
            totalEntryCount = hbCount + posCount + debtCount
        )
    }
}
