package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class DeductionType(val label: String) {
    PERCENT("% (Persen)"),
    KG("Kg (Tetap)");

    companion object {
        fun fromRaw(raw: String?): DeductionType =
            entries.firstOrNull { it.name == raw } ?: PERCENT
    }
}

enum class CatalogType {
    SELLER,
    BUYER,
    COMMODITY,
    EXPENSE_CATEGORY;

    companion object {
        fun fromRaw(raw: String?): CatalogType =
            entries.firstOrNull { it.name == raw } ?: SELLER
    }
}

@Keep
@IgnoreExtraProperties
data class BusinessProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessName: String = "UD. Nota Timbang Hasil Bumi",
    val businessAddress: String = "",
    val businessPhone: String = "",
    val appsScriptUrl: String = "",
    val initialCashBalance: Double = 0.0,
    val initialBankBalance: Double = 0.0,
    val adminPinHash: String = "",
    val adminPinSalt: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val hasAdminPin: Boolean
        get() = adminPinHash.isNotBlank() && adminPinSalt.isNotBlank()
}

@Keep
@IgnoreExtraProperties
data class CommodityConfig(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val sackThresholdKg: Double = 90.0,
    val autoSackTareKg: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WeighingTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val transactionDateMillis: Long = System.currentTimeMillis(),
    val sellerName: String = "",
    val commodityName: String = "",
    val weights: List<Double> = emptyList(),
    val weightCellIndices: List<Long> = emptyList(),
    val grossWeightKg: Double = 0.0,
    val sackCount: Long = 0L,
    val gridCapacity: Long = 300L,
    val sackTarePerSackKg: Double = 0.0,
    val autoSackDeductionKg: Double = 0.0,
    val deductionType: String = DeductionType.PERCENT.name,
    val deductionValue: Double = 0.0,
    val deductionKg: Double = 0.0,
    val netWeightKg: Double = 0.0,
    val pricePerKg: Double = 0.0,
    val totalPrice: Double = 0.0,
    val cashPaid: Double = 0.0,
    val bankPaid: Double = 0.0,
    val unpaidAmount: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedDeductionType(): DeductionType = DeductionType.fromRaw(deductionType)
}

data class SyncedTransaction(
    val transaction: WeighingTransaction,
    val pendingSync: Boolean
)

@Keep
@IgnoreExtraProperties
data class SalesTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val saleDateMillis: Long = System.currentTimeMillis(),
    val buyerName: String = "",
    val commodityName: String = "",
    val stockSoldKg: Double = 0.0,
    val actualSoldKg: Double = 0.0,
    val varianceKg: Double = 0.0,
    val sellPricePerKg: Double = 0.0,
    val totalRevenue: Double = 0.0,
    val fifoCostTotal: Double = 0.0,
    val fifoBreakdownSummary: String = "",
    val profitAmount: Double = 0.0,
    val cashReceived: Double = 0.0,
    val bankReceived: Double = 0.0,
    val unpaidAmount: Double = 0.0,
    val weights: List<Double> = emptyList(),
    val weightCellIndices: List<Long> = emptyList(),
    val grossWeightKg: Double = 0.0,
    val sackCount: Long = 0L,
    val sackTarePerSackKg: Double = 0.0,
    val autoSackDeductionKg: Double = 0.0,
    val deductionType: String = DeductionType.PERCENT.name,
    val deductionValue: Double = 0.0,
    val deductionKg: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val hasWeighingDetails: Boolean
        get() = weights.isNotEmpty()

    fun resolvedDeductionType(): DeductionType = DeductionType.fromRaw(deductionType)
}

data class SyncedSale(
    val sale: SalesTransaction,
    val pendingSync: Boolean
)

@Keep
@IgnoreExtraProperties
data class CatalogEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val entryType: String = CatalogType.SELLER.name,
    val name: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedType(): CatalogType = CatalogType.fromRaw(entryType)
}

enum class ContactType(val label: String, val shortBadge: String) {
    SUPPLIER("Nasabah / Supplier", "Supplier"),
    BUYER("Buyer / Customer", "Buyer");

    companion object {
        fun fromRaw(raw: String?): ContactType =
            entries.firstOrNull { it.name == raw } ?: SUPPLIER
    }
}

enum class DebtEntryType(
    val title: String,
    val shortLabel: String,
    val affectsReceivable: Boolean,
    val isCashInflow: Boolean
) {
    RECEIVE_RECEIVABLE(
        title = "Terima Bayar Piutang",
        shortLabel = "Bayar Piutang",
        affectsReceivable = true,
        isCashInflow = true
    ),
    GIVE_KASBON(
        title = "Beri Kasbon / Tambah Piutang",
        shortLabel = "Kasbon",
        affectsReceivable = true,
        isCashInflow = false
    ),
    PAY_PAYABLE(
        title = "Bayar Utang Kita",
        shortLabel = "Bayar Utang",
        affectsReceivable = false,
        isCashInflow = false
    ),
    RECEIVE_LOAN(
        title = "Terima Pinjaman / Tambah Utang",
        shortLabel = "Pinjaman / DP",
        affectsReceivable = false,
        isCashInflow = true
    );

    companion object {
        fun fromRaw(raw: String?): DebtEntryType =
            entries.firstOrNull { it.name == raw } ?: RECEIVE_RECEIVABLE
    }
}

enum class PaymentMethod(val label: String) {
    CASH("Kas Tunai"),
    BANK("Kas Bank");

    companion object {
        fun fromRaw(raw: String?): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: CASH
    }
}

@Keep
@IgnoreExtraProperties
data class CustomerContact(
    @DocumentId val id: String = "",
    val userId: String = "",
    val contactType: String = ContactType.SUPPLIER.name,
    val name: String = "",
    val address: String = "",
    val phone: String = "",
    val initialReceivable: Double = 0.0,
    val initialPayable: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedContactType(): ContactType = ContactType.fromRaw(contactType)
}

@Keep
@IgnoreExtraProperties
data class DebtLedgerEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val contactType: String = ContactType.SUPPLIER.name,
    val contactName: String = "",
    val entryType: String = DebtEntryType.RECEIVE_RECEIVABLE.name,
    val paymentMethod: String = PaymentMethod.CASH.name,
    val amount: Double = 0.0,
    val entryDateMillis: Long = System.currentTimeMillis(),
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedContactType(): ContactType = ContactType.fromRaw(contactType)
    fun resolvedEntryType(): DebtEntryType = DebtEntryType.fromRaw(entryType)
    fun resolvedPaymentMethod(): PaymentMethod = PaymentMethod.fromRaw(paymentMethod)
}

/**
 * In-memory handoff draft transferring Nota Timbang 300 weighing results into the Penjualan (FIFO) screen.
 */
data class WeighingSaleDraft(
    val dateMillis: Long,
    val partyName: String,
    val commodityName: String,
    val weights: List<Double>,
    val weightCellIndices: List<Long>,
    val grossWeightKg: Double,
    val sackCount: Long,
    val sackTarePerSackKg: Double,
    val autoSackDeductionKg: Double,
    val deductionType: DeductionType,
    val deductionValue: Double,
    val deductionKg: Double,
    val netWeightKg: Double,
    val pricePerKg: Double,
    val sourceDraftId: String? = null
)

@Keep
@IgnoreExtraProperties
data class WeighingDraft(
    @DocumentId val id: String = "",
    val userId: String = "",
    val weighingDateMillis: Long = System.currentTimeMillis(),
    val partyName: String = "",
    val commodityName: String = "",
    val note: String = "",
    val weights: List<Double> = emptyList(),
    val weightCellIndices: List<Long> = emptyList(),
    val grossWeightKg: Double = 0.0,
    val sackCount: Long = 0L,
    val sackTarePerSackKg: Double = 0.0,
    val autoSackDeductionKg: Double = 0.0,
    val netAfterSackKg: Double = 0.0,
    val createdByDeviceId: String = "",
    val createdByDeviceName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toWeighingSaleDraft(): WeighingSaleDraft = WeighingSaleDraft(
        dateMillis = weighingDateMillis,
        partyName = partyName,
        commodityName = commodityName,
        weights = weights,
        weightCellIndices = weightCellIndices,
        grossWeightKg = grossWeightKg,
        sackCount = sackCount,
        sackTarePerSackKg = sackTarePerSackKg,
        autoSackDeductionKg = autoSackDeductionKg,
        deductionType = DeductionType.PERCENT,
        deductionValue = 0.0,
        deductionKg = 0.0,
        netWeightKg = netAfterSackKg,
        pricePerKg = 0.0,
        sourceDraftId = id.ifBlank { null }
    )
}

data class SyncedWeighingDraft(
    val draft: WeighingDraft,
    val pendingSync: Boolean
)

enum class DeviceRole(val label: String, val shortLabel: String) {
    ADMIN("Admin (Akses Penuh)", "Admin"),
    STAFF_NOTA_30("Karyawan (Nota 30 Saja)", "Nota 30"),
    STAFF_NOTA_30_300("Karyawan (Nota 30 + Timbang 300)", "Nota 30 + 300");

    val isStaff: Boolean
        get() = this != ADMIN

    val canAccessTimbang300: Boolean
        get() = this != STAFF_NOTA_30

    companion object {
        fun fromRaw(raw: String?): DeviceRole =
            entries.firstOrNull { it.name == raw } ?: STAFF_NOTA_30
    }
}

@Keep
@IgnoreExtraProperties
data class DeviceAccess(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceId: String = "",
    val deviceName: String = "",
    val role: String = DeviceRole.ADMIN.name,
    val lastActiveMillis: Long = System.currentTimeMillis(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedRole(): DeviceRole = DeviceRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class ExpenseEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val expenseDateMillis: Long = System.currentTimeMillis(),
    val categoryName: String = "",
    val amount: Double = 0.0,
    val paymentMethod: String = PaymentMethod.CASH.name,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedPaymentMethod(): PaymentMethod = PaymentMethod.fromRaw(paymentMethod)
}

data class SyncedExpenseEntry(
    val expense: ExpenseEntry,
    val pendingSync: Boolean
)

enum class CashJournalType(
    val title: String,
    val shortLabel: String,
    val isTransfer: Boolean
) {
    BANK_TO_CASH(
        title = "Tarik Tunai (Bank → Tunai)",
        shortLabel = "Bank → Tunai",
        isTransfer = true
    ),
    CASH_TO_BANK(
        title = "Setor ke Bank (Tunai → Bank)",
        shortLabel = "Tunai → Bank",
        isTransfer = true
    ),
    CAPITAL_IN(
        title = "Tambah Modal (+)",
        shortLabel = "Tambah Modal",
        isTransfer = false
    ),
    OWNER_DRAW(
        title = "Tarik Modal / Prive (−)",
        shortLabel = "Tarik Modal",
        isTransfer = false
    ),
    ADJUSTMENT_IN(
        title = "Koreksi Saldo Tambah (+)",
        shortLabel = "Koreksi (+)",
        isTransfer = false
    ),
    ADJUSTMENT_OUT(
        title = "Koreksi Saldo Kurang (−)",
        shortLabel = "Koreksi (−)",
        isTransfer = false
    );

    companion object {
        fun fromRaw(raw: String?): CashJournalType =
            entries.firstOrNull { it.name == raw } ?: BANK_TO_CASH
    }
}

enum class CashJournalAccount(val label: String) {
    CASH("Kas Tunai"),
    BANK("Kas Bank"),
    BOTH("Kas Tunai & Bank");

    companion object {
        fun fromRaw(raw: String?): CashJournalAccount =
            entries.firstOrNull { it.name == raw } ?: BOTH
    }
}

@Keep
@IgnoreExtraProperties
data class CashJournalEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val entryDateMillis: Long = System.currentTimeMillis(),
    val entryType: String = CashJournalType.BANK_TO_CASH.name,
    val account: String = CashJournalAccount.BOTH.name,
    val amount: Double = 0.0,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedEntryType(): CashJournalType = CashJournalType.fromRaw(entryType)

    fun resolvedAccount(): CashJournalAccount {
        val type = resolvedEntryType()
        return if (type.isTransfer) {
            CashJournalAccount.BOTH
        } else {
            val parsed = CashJournalAccount.fromRaw(account)
            if (parsed == CashJournalAccount.BOTH) CashJournalAccount.CASH else parsed
        }
    }

    fun cashDelta(): Double {
        val amt = amount.coerceAtLeast(0.0)
        return when (resolvedEntryType()) {
            CashJournalType.BANK_TO_CASH -> amt
            CashJournalType.CASH_TO_BANK -> -amt
            CashJournalType.CAPITAL_IN, CashJournalType.ADJUSTMENT_IN ->
                if (resolvedAccount() == CashJournalAccount.CASH) amt else 0.0
            CashJournalType.OWNER_DRAW, CashJournalType.ADJUSTMENT_OUT ->
                if (resolvedAccount() == CashJournalAccount.CASH) -amt else 0.0
        }
    }

    fun bankDelta(): Double {
        val amt = amount.coerceAtLeast(0.0)
        return when (resolvedEntryType()) {
            CashJournalType.BANK_TO_CASH -> -amt
            CashJournalType.CASH_TO_BANK -> amt
            CashJournalType.CAPITAL_IN, CashJournalType.ADJUSTMENT_IN ->
                if (resolvedAccount() == CashJournalAccount.BANK) amt else 0.0
            CashJournalType.OWNER_DRAW, CashJournalType.ADJUSTMENT_OUT ->
                if (resolvedAccount() == CashJournalAccount.BANK) -amt else 0.0
        }
    }
}

data class SyncedCashJournalEntry(
    val entry: CashJournalEntry,
    val pendingSync: Boolean
)




