package com.example.domain

import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.data.model.DebtEntryType
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.SalesTransaction
import com.example.data.model.StoreProduct
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.WeighingTransaction
import kotlin.math.abs

enum class StockSortOption(val label: String) {
    NAME_ASC("Nama A - Z"),
    NAME_DESC("Nama Z - A"),
    STOCK_DESC("Stok Terbanyak"),
    STOCK_ASC("Stok Tersedikit")
}

enum class StockAvailabilityFilter(val label: String) {
    ALL("Semua"),
    IN_STOCK("Tersedia (> 0)"),
    OUT_OF_STOCK("Habis (0)")
}

enum class StockNumericFilterMode(val label: String) {
    NONE("Tanpa Batas"),
    GREATER_THAN("Stok > N"),
    LESS_THAN("Stok < N")
}

data class StockFilterState(
    val searchQuery: String = "",
    val sortOption: StockSortOption = StockSortOption.NAME_ASC,
    val availability: StockAvailabilityFilter = StockAvailabilityFilter.ALL,
    val numericMode: StockNumericFilterMode = StockNumericFilterMode.NONE,
    val numericThreshold: String = ""
) {
    val activeExtraFilterCount: Int
        get() {
            var count = 0
            if (sortOption != StockSortOption.NAME_ASC) count++
            if (availability != StockAvailabilityFilter.ALL) count++
            if (numericMode != StockNumericFilterMode.NONE && numericThreshold.trim().toDoubleOrNull() != null) count++
            return count
        }

    fun reset(): StockFilterState = StockFilterState()
}

enum class UnifiedDebtTypeFilter(val label: String) {
    ALL("Semua"),
    RECEIVABLE("Piutang Pelanggan"),
    PAYABLE("Utang Supplier")
}

enum class UnifiedDebtStatusFilter(val label: String) {
    ALL("Semua Status"),
    UNPAID("Belum Lunas"),
    PAID("Lunas")
}

enum class UnifiedDebtModuleFilter(val label: String) {
    ALL("Semua Modul"),
    TOKO_BARANG("Toko Barang"),
    HASIL_BUMI("Hasil Bumi")
}

enum class UnifiedDebtSortOption(val label: String) {
    AMOUNT_DESC("Nominal Terbesar"),
    AMOUNT_ASC("Nominal Terkecil"),
    DATE_DESC("Transaksi Terbaru"),
    NAME_ASC("Nama A - Z")
}

data class UnifiedDebtFilterState(
    val searchQuery: String = "",
    val typeFilter: UnifiedDebtTypeFilter = UnifiedDebtTypeFilter.ALL,
    val statusFilter: UnifiedDebtStatusFilter = UnifiedDebtStatusFilter.UNPAID,
    val moduleFilter: UnifiedDebtModuleFilter = UnifiedDebtModuleFilter.ALL,
    val sortOption: UnifiedDebtSortOption = UnifiedDebtSortOption.AMOUNT_DESC
) {
    val activeExtraFilterCount: Int
        get() {
            var c = 0
            if (typeFilter != UnifiedDebtTypeFilter.ALL) c++
            if (statusFilter != UnifiedDebtStatusFilter.UNPAID) c++
            if (moduleFilter != UnifiedDebtModuleFilter.ALL) c++
            if (sortOption != UnifiedDebtSortOption.AMOUNT_DESC) c++
            return c
        }

    fun reset(): UnifiedDebtFilterState = UnifiedDebtFilterState()
}

data class UnifiedDebtItem(
    val contactName: String,
    val contactType: ContactType,
    val sourceModule: String, // "HASIL_BUMI" or "TOKO_BARANG"
    val isReceivable: Boolean, // true = customer owes us; false = we owe supplier
    val originalAmount: Double,
    val settledAmount: Double,
    val outstandingAmount: Double,
    val latestActivityMillis: Long,
    val address: String = "",
    val phone: String = ""
) {
    val isPaid: Boolean get() = outstandingAmount <= 1.0
    val moduleLabel: String get() = if (sourceModule == "TOKO_BARANG") "Toko Barang" else "Hasil Bumi"
}

object StoreFilterEngine {

    fun filterAndSortProducts(
        products: List<StoreProduct>,
        filter: StockFilterState
    ): List<StoreProduct> {
        val query = filter.searchQuery.trim().lowercase()
        val threshold = filter.numericThreshold.trim().replace(',', '.').toDoubleOrNull()

        val filtered = products.filter { product ->
            val matchesName = query.isEmpty() ||
                product.name.lowercase().contains(query) ||
                product.unit.lowercase().contains(query)

            val matchesAvailability = when (filter.availability) {
                StockAvailabilityFilter.ALL -> true
                StockAvailabilityFilter.IN_STOCK -> product.stockQty > 0.0001
                StockAvailabilityFilter.OUT_OF_STOCK -> product.stockQty <= 0.0001
            }

            val matchesNumeric = when {
                threshold == null || filter.numericMode == StockNumericFilterMode.NONE -> true
                filter.numericMode == StockNumericFilterMode.GREATER_THAN -> product.stockQty > threshold
                filter.numericMode == StockNumericFilterMode.LESS_THAN -> product.stockQty < threshold
                else -> true
            }

            matchesName && matchesAvailability && matchesNumeric
        }

        return when (filter.sortOption) {
            StockSortOption.NAME_ASC -> filtered.sortedBy { it.name.lowercase() }
            StockSortOption.NAME_DESC -> filtered.sortedByDescending { it.name.lowercase() }
            StockSortOption.STOCK_DESC -> filtered.sortedWith(
                compareByDescending<StoreProduct> { it.stockQty }.thenBy { it.name.lowercase() }
            )
            StockSortOption.STOCK_ASC -> filtered.sortedWith(
                compareBy<StoreProduct> { it.stockQty }.thenBy { it.name.lowercase() }
            )
        }
    }

    /**
     * Customer-Specific Last Price Lookup:
     * Searches approved/pending store sales history for [customerName] (excluding quick cash sales)
     * and returns the most recent unitPrice charged to this customer for [productId], or null if none.
     */
    fun findCustomerLastPrice(
        sales: List<StoreSale>,
        customerName: String,
        productId: String
    ): Double? {
        val cleanCustomer = customerName.trim()
        if (cleanCustomer.isEmpty() || productId.isBlank()) return null

        val matchingSales = sales
            .asSequence()
            .filter { !it.quickCashSale && it.customerName.trim().equals(cleanCustomer, ignoreCase = true) }
            .sortedByDescending { it.saleDateMillis }

        for (sale in matchingSales) {
            val line = sale.items.firstOrNull { it.productId == productId && it.unitPrice > 0.0 }
            if (line != null) return line.unitPrice
        }
        return null
    }

    /**
     * Builds the unified receivable/payable list combining BOTH [Hasil Bumi] and [Toko Barang]
     * from the shared single source of truth (contacts, purchases, sales, storeSales, storePurchases, debtEntries).
     */
    fun buildUnifiedDebtList(
        contacts: List<CustomerContact>,
        hasilBumiPurchases: List<WeighingTransaction>,
        hasilBumiSales: List<SalesTransaction>,
        storeSales: List<StoreSale>,
        storePurchases: List<StorePurchase>,
        debtEntries: List<DebtLedgerEntry>,
        filter: UnifiedDebtFilterState
    ): List<UnifiedDebtItem> {
        val contactByKey = contacts.associateBy { "${it.resolvedContactType().name}|${it.name.trim().lowercase()}" }
        val result = mutableListOf<UnifiedDebtItem>()

        // 1) HASIL BUMI balances (via existing PartyBalanceCalculator)
        val hasilBumiDebtEntries = debtEntries.filter { !it.isStoreModule }
        val hasilBumiSummaries = PartyBalanceCalculator.computePartySummaries(
            contacts = contacts,
            purchases = hasilBumiPurchases,
            sales = hasilBumiSales,
            debtEntries = hasilBumiDebtEntries
        )
        hasilBumiSummaries.forEach { summary ->
            val net = summary.netBalance
            val totalActivities = summary.transactionCount + summary.debtEntryCount
            if (abs(net) < 0.5 && totalActivities == 0) return@forEach
            val isReceivable = net > 0.0 || (abs(net) <= 0.5 && summary.contactType == ContactType.BUYER)
            val outstanding = abs(net)
            val original = if (isReceivable) {
                summary.initialReceivable + summary.transactionReceivable + summary.totalKasbonGiven
            } else {
                summary.initialPayable + summary.transactionPayable + summary.totalLoanReceived
            }
            val settled = (original - outstanding).coerceAtLeast(0.0)
            val normName = summary.name.trim().lowercase()
            val latestPurchase = hasilBumiPurchases
                .filter { it.sellerName.trim().lowercase() == normName }
                .maxOfOrNull { it.transactionDateMillis } ?: 0L
            val latestSale = hasilBumiSales
                .filter { it.buyerName.trim().lowercase() == normName }
                .maxOfOrNull { it.saleDateMillis } ?: 0L
            val latestDebt = hasilBumiDebtEntries
                .filter { it.contactName.trim().lowercase() == normName }
                .maxOfOrNull { it.entryDateMillis } ?: 0L
            val latestMillis = maxOf(latestPurchase, latestSale, latestDebt)
            result.add(
                UnifiedDebtItem(
                    contactName = summary.name,
                    contactType = summary.contactType,
                    sourceModule = "HASIL_BUMI",
                    isReceivable = isReceivable,
                    originalAmount = original,
                    settledAmount = settled,
                    outstandingAmount = outstanding,
                    latestActivityMillis = latestMillis,
                    address = summary.address,
                    phone = summary.phone
                )
            )
        }

        // 2) TOKO BARANG — Customer Receivables (Piutang Pelanggan Toko)
        val storeDebtEntries = debtEntries.filter { it.isStoreModule }
        val storeReceivablesByCustomer = linkedMapOf<String, MutableList<StoreSale>>()
        storeSales
            .filter { it.isApproved && !it.quickCashSale && (it.unpaidAmount > 0.0 || it.settledAmount > 0.0) }
            .forEach { sale ->
                val key = sale.customerName.trim().lowercase()
                storeReceivablesByCustomer.getOrPut(key) { mutableListOf() }.add(sale)
            }
        val storeReceivablePaymentsByCustomer = storeDebtEntries
            .filter { it.resolvedEntryType() == DebtEntryType.RECEIVE_RECEIVABLE }
            .groupBy { it.contactName.trim().lowercase() }

        val allStoreReceivableKeys = (storeReceivablesByCustomer.keys + storeReceivablePaymentsByCustomer.keys).distinct()
        allStoreReceivableKeys.forEach { key ->
            val salesForCust = storeReceivablesByCustomer[key].orEmpty()
            val paymentsForCust = storeReceivablePaymentsByCustomer[key].orEmpty()
            val displayName = salesForCust.firstOrNull()?.customerName
                ?: paymentsForCust.firstOrNull()?.contactName
                ?: return@forEach
            val legacyUnallocatedPaid = paymentsForCust
                .filter { it.noteAllocations.isEmpty() }
                .sumOf { it.amount }
            val currentNoteUnpaid = salesForCust.sumOf { it.unpaidAmount }
            val noteSettledTotal = salesForCust.sumOf { it.settledAmount }
            val totalCredit = (currentNoteUnpaid + noteSettledTotal).coerceAtLeast(0.0)
            val totalPaid = (noteSettledTotal + legacyUnallocatedPaid).coerceAtLeast(0.0)
            val outstanding = (currentNoteUnpaid - legacyUnallocatedPaid).coerceAtLeast(0.0)
            val latestMillis = maxOf(
                salesForCust.maxOfOrNull { it.saleDateMillis } ?: 0L,
                paymentsForCust.maxOfOrNull { it.entryDateMillis } ?: 0L
            )
            val contact = contactByKey["${ContactType.BUYER.name}|$key"]
                ?: contactByKey["${ContactType.SUPPLIER.name}|$key"]
            result.add(
                UnifiedDebtItem(
                    contactName = displayName,
                    contactType = ContactType.BUYER,
                    sourceModule = "TOKO_BARANG",
                    isReceivable = true,
                    originalAmount = totalCredit,
                    settledAmount = totalPaid,
                    outstandingAmount = outstanding,
                    latestActivityMillis = latestMillis,
                    address = contact?.address ?: salesForCust.firstOrNull()?.customerAddress.orEmpty(),
                    phone = contact?.phone ?: salesForCust.firstOrNull()?.customerPhone.orEmpty()
                )
            )
        }

        // 3) TOKO BARANG — Supplier Payables (Hutang Dagang ke Supplier Toko)
        val storePayablesBySupplier = linkedMapOf<String, MutableList<StorePurchase>>()
        storePurchases
            .filter { it.unpaidAmount > 0.0 || it.settledAmount > 0.0 }
            .forEach { purchase ->
                val key = purchase.supplierName.trim().lowercase()
                storePayablesBySupplier.getOrPut(key) { mutableListOf() }.add(purchase)
            }
        val storePayablePaymentsBySupplier = storeDebtEntries
            .filter { it.resolvedEntryType() == DebtEntryType.PAY_PAYABLE }
            .groupBy { it.contactName.trim().lowercase() }

        val allStorePayableKeys = (storePayablesBySupplier.keys + storePayablePaymentsBySupplier.keys).distinct()
        allStorePayableKeys.forEach { key ->
            val purchasesForSup = storePayablesBySupplier[key].orEmpty()
            val paymentsForSup = storePayablePaymentsBySupplier[key].orEmpty()
            val displayName = purchasesForSup.firstOrNull()?.supplierName
                ?: paymentsForSup.firstOrNull()?.contactName
                ?: return@forEach
            val legacyUnallocatedPaid = paymentsForSup
                .filter { it.noteAllocations.isEmpty() }
                .sumOf { it.amount }
            val currentNoteUnpaid = purchasesForSup.sumOf { it.unpaidAmount }
            val noteSettledTotal = purchasesForSup.sumOf { it.settledAmount }
            val totalDebt = (currentNoteUnpaid + noteSettledTotal).coerceAtLeast(0.0)
            val totalPaid = (noteSettledTotal + legacyUnallocatedPaid).coerceAtLeast(0.0)
            val outstanding = (currentNoteUnpaid - legacyUnallocatedPaid).coerceAtLeast(0.0)
            val latestMillis = maxOf(
                purchasesForSup.maxOfOrNull { it.purchaseDateMillis } ?: 0L,
                paymentsForSup.maxOfOrNull { it.entryDateMillis } ?: 0L
            )
            val contact = contactByKey["${ContactType.SUPPLIER.name}|$key"]
                ?: contactByKey["${ContactType.BUYER.name}|$key"]
            result.add(
                UnifiedDebtItem(
                    contactName = displayName,
                    contactType = ContactType.SUPPLIER,
                    sourceModule = "TOKO_BARANG",
                    isReceivable = false,
                    originalAmount = totalDebt,
                    settledAmount = totalPaid,
                    outstandingAmount = outstanding,
                    latestActivityMillis = latestMillis,
                    address = contact?.address.orEmpty(),
                    phone = contact?.phone.orEmpty()
                )
            )
        }

        // Apply Compact Multi-Filter & Sort
        val q = filter.searchQuery.trim().lowercase()
        val filtered = result.filter { item ->
            val matchesQuery = q.isEmpty() ||
                item.contactName.lowercase().contains(q) ||
                item.address.lowercase().contains(q)

            val matchesType = when (filter.typeFilter) {
                UnifiedDebtTypeFilter.ALL -> true
                UnifiedDebtTypeFilter.RECEIVABLE -> item.isReceivable
                UnifiedDebtTypeFilter.PAYABLE -> !item.isReceivable
            }

            val matchesStatus = when (filter.statusFilter) {
                UnifiedDebtStatusFilter.ALL -> true
                UnifiedDebtStatusFilter.UNPAID -> !item.isPaid
                UnifiedDebtStatusFilter.PAID -> item.isPaid
            }

            val matchesModule = when (filter.moduleFilter) {
                UnifiedDebtModuleFilter.ALL -> true
                UnifiedDebtModuleFilter.TOKO_BARANG -> item.sourceModule == "TOKO_BARANG"
                UnifiedDebtModuleFilter.HASIL_BUMI -> item.sourceModule == "HASIL_BUMI"
            }

            matchesQuery && matchesType && matchesStatus && matchesModule
        }

        return when (filter.sortOption) {
            UnifiedDebtSortOption.AMOUNT_DESC -> filtered.sortedWith(
                compareByDescending<UnifiedDebtItem> { it.outstandingAmount }.thenBy { it.contactName.lowercase() }
            )
            UnifiedDebtSortOption.AMOUNT_ASC -> filtered.sortedWith(
                compareBy<UnifiedDebtItem> { it.outstandingAmount }.thenBy { it.contactName.lowercase() }
            )
            UnifiedDebtSortOption.DATE_DESC -> filtered.sortedWith(
                compareByDescending<UnifiedDebtItem> { it.latestActivityMillis }.thenBy { it.contactName.lowercase() }
            )
            UnifiedDebtSortOption.NAME_ASC -> filtered.sortedBy { it.contactName.lowercase() }
        }
    }
}
