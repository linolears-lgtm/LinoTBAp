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
    EXPENSE_CATEGORY,
    STORE_UNIT;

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
    val weighingOnlyMode: Boolean = false,
    val defaultStaffAllowEceran: Boolean = true,
    val deviceId: String = "",
    val subscriptionStatus: String = "trial",
    val trialEndsAt: Timestamp? = null,
    val subscriptionExpiryDate: Timestamp? = null,
    val activeProductId: String = "",
    val purchaseTokenHash: String = "",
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
    val settledAmount: Double = 0.0,
    val cashAccountId: String = "",
    val cashAccountName: String = "",
    val bankAccountId: String = "",
    val bankAccountName: String = "",
    val bankTransferDetail: String = "",
    val paymentAllocations: List<PaymentAllocation> = emptyList(),
    val noteOffsets: List<NoteOffsetRecord> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedDeductionType(): DeductionType = DeductionType.fromRaw(deductionType)
    val totalOffsetAmount: Double
        get() = noteOffsets.sumOf { it.amount.coerceAtLeast(0.0) }
    val totalNonCashObligation: Double
        get() = (unpaidAmount.coerceAtLeast(0.0) + settledAmount.coerceAtLeast(0.0) - totalOffsetAmount)
            .coerceAtLeast(0.0)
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
    val settledAmount: Double = 0.0,
    val weights: List<Double> = emptyList(),
    val weightCellIndices: List<Long> = emptyList(),
    val grossWeightKg: Double = 0.0,
    val sackCount: Long = 0L,
    val sackTarePerSackKg: Double = 0.0,
    val autoSackDeductionKg: Double = 0.0,
    val deductionType: String = DeductionType.PERCENT.name,
    val deductionValue: Double = 0.0,
    val deductionKg: Double = 0.0,
    val cashAccountId: String = "",
    val cashAccountName: String = "",
    val bankAccountId: String = "",
    val bankAccountName: String = "",
    val bankTransferDetail: String = "",
    val paymentAllocations: List<PaymentAllocation> = emptyList(),
    val noteOffsets: List<NoteOffsetRecord> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val hasWeighingDetails: Boolean
        get() = weights.isNotEmpty()

    val totalOffsetAmount: Double
        get() = noteOffsets.sumOf { it.amount.coerceAtLeast(0.0) }

    val totalNonCashObligation: Double
        get() = (unpaidAmount.coerceAtLeast(0.0) + settledAmount.coerceAtLeast(0.0) - totalOffsetAmount)
            .coerceAtLeast(0.0)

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

    val isBayar: Boolean
        get() = !isCashInflow

    val isTerima: Boolean
        get() = isCashInflow

    val simplifiedActionLabel: String
        get() = if (isBayar) "Bayar" else "Terima"

    val simplifiedDetailLabel: String
        get() = if (isBayar) "Bayar (Uang Keluar)" else "Terima (Uang Masuk)"

    companion object {
        fun fromRaw(raw: String?): DebtEntryType =
            entries.firstOrNull { it.name == raw } ?: RECEIVE_RECEIVABLE
    }
}

enum class DebtActionMode(val label: String, val subtitle: String, val isBayar: Boolean) {
    BAYAR("Bayar", "Uang keluar • Saldo naik (+)", true),
    TERIMA("Terima", "Uang masuk • Saldo turun (−)", false)
}

data class NoteAllocationRecord(
    val noteId: String,
    val amount: Double
) {
    fun encode(): String {
        val rounded = kotlin.math.round(amount * 100.0) / 100.0
        val numStr = if (kotlin.math.abs(rounded - rounded.toLong()) < 0.005) {
            rounded.toLong().toString()
        } else {
            String.format(java.util.Locale.US, "%.2f", rounded)
        }
        return "${noteId.trim()}|$numStr"
    }

    companion object {
        fun decode(raw: String): NoteAllocationRecord? {
            val idx = raw.lastIndexOf('|')
            if (idx <= 0 || idx >= raw.lastIndex) return null
            val id = raw.substring(0, idx).trim()
            val amt = raw.substring(idx + 1).trim().toDoubleOrNull() ?: return null
            if (id.isEmpty() || amt <= 0.0) return null
            return NoteAllocationRecord(noteId = id, amount = amt)
        }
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
data class PaymentAllocation(
    val accountId: String = "",
    val accountName: String = "",
    val accountType: String = FinancialAccountType.CASH.name,
    val amount: Double = 0.0,
    val bankTransferDetail: String = ""
) {
    fun resolvedAccountType(): FinancialAccountType = FinancialAccountType.fromRaw(accountType)
    val isBank: Boolean
        get() = resolvedAccountType() == FinancialAccountType.BANK

    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "accountId" to accountId.trim().take(128),
        "accountName" to accountName.trim().take(80),
        "accountType" to resolvedAccountType().name,
        "amount" to amount.coerceAtLeast(0.0),
        "bankTransferDetail" to bankTransferDetail.trim().take(260)
    )
}

/**
 * Bidirectional non-cash cross-note offset ("Potong Nota") record stored on both participating notes
 * so printed receipts and ledgers show exact counterpart references without mutating Cash/Bank.
 */
@Keep
@IgnoreExtraProperties
data class NoteOffsetRecord(
    val offsetId: String = "",
    val dateMillis: Long = 0L,
    val amount: Double = 0.0,
    val counterpartModule: String = "",
    val counterpartType: String = "",
    val counterpartNoteId: String = "",
    val counterpartLabel: String = "",
    val note: String = ""
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "offsetId" to offsetId.trim().take(64),
        "dateMillis" to dateMillis.coerceAtLeast(0L),
        "amount" to amount.coerceAtLeast(0.0),
        "counterpartModule" to counterpartModule.trim().take(32),
        "counterpartType" to counterpartType.trim().take(32),
        "counterpartNoteId" to counterpartNoteId.trim().take(128),
        "counterpartLabel" to counterpartLabel.trim().take(140),
        "note" to note.trim().take(160)
    )
}

@Keep
@IgnoreExtraProperties
data class CustomerContact(
    @DocumentId val id: String = "",
    val userId: String = "",
    val contactType: String = ContactType.SUPPLIER.name,
    val storeContactType: String = "",
    val name: String = "",
    val address: String = "",
    val phone: String = "",
    val initialReceivable: Double = 0.0,
    val initialPayable: Double = 0.0,
    val bankName: String = "",
    val bankAccountNumber: String = "",
    val bankAccountHolder: String = "",
    val extraAddresses: List<String> = emptyList(),
    val voiceAlias: String = "",
    val voiceSignature: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedContactType(): ContactType = ContactType.fromRaw(contactType)

    fun explicitStoreContactType(): ContactType? = when (storeContactType.trim().uppercase()) {
        ContactType.SUPPLIER.name -> ContactType.SUPPLIER
        ContactType.BUYER.name -> ContactType.BUYER
        else -> null
    }

    /**
     * Resolves this contact's categorization specifically for Mode Toko without disturbing Hasil Bumi's [contactType].
     * Priority:
     * 1. Explicit [storeContactType] saved in Mode Toko.
     * 2. Legacy fallback: infer from Mode Toko transaction history (sale = BUYER, purchase = SUPPLIER; latest wins if both).
     * 3. Final fallback: initial [contactType].
     */
    fun resolvedStoreContactType(
        latestStoreSaleMillis: Long? = null,
        latestStorePurchaseMillis: Long? = null
    ): ContactType {
        explicitStoreContactType()?.let { return it }
        val hasSale = latestStoreSaleMillis != null
        val hasPurchase = latestStorePurchaseMillis != null
        return when {
            hasSale && !hasPurchase -> ContactType.BUYER
            hasPurchase && !hasSale -> ContactType.SUPPLIER
            hasSale && hasPurchase -> {
                if (latestStorePurchaseMillis > latestStoreSaleMillis) {
                    ContactType.SUPPLIER
                } else {
                    ContactType.BUYER
                }
            }
            else -> resolvedContactType()
        }
    }

    fun hasBankInfo(): Boolean =
        bankName.isNotBlank() || bankAccountNumber.isNotBlank() || bankAccountHolder.isNotBlank()

    fun parsedExtraAddresses(): List<CustomerExtraAddress> =
        extraAddresses.mapNotNull { CustomerExtraAddress.decode(it) }

    fun formattedBankIdentity(): String = buildString {
        if (bankName.isNotBlank()) append(bankName.trim())
        if (bankAccountNumber.isNotBlank()) {
            if (isNotEmpty()) append(" ")
            append("NoRek ${bankAccountNumber.trim()}")
        }
        val holder = bankAccountHolder.trim().ifBlank { name.trim() }
        if (holder.isNotBlank() && isNotEmpty()) {
            append(" Atas Nama $holder")
        }
    }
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
    val noteAllocations: List<String> = emptyList(),
    val accountId: String = "",
    val accountName: String = "",
    val bankTransferDetail: String = "",
    val sourceModule: String = "HASIL_BUMI",
    val relatedOrderId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedContactType(): ContactType = ContactType.fromRaw(contactType)
    fun resolvedEntryType(): DebtEntryType = DebtEntryType.fromRaw(entryType)
    fun resolvedPaymentMethod(): PaymentMethod = PaymentMethod.fromRaw(paymentMethod)
    fun parsedNoteAllocations(): List<NoteAllocationRecord> =
        noteAllocations.mapNotNull { NoteAllocationRecord.decode(it) }
    val isStoreModule: Boolean
        get() = sourceModule.equals("TOKO_BARANG", ignoreCase = true)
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

enum class StaffDraftKind(
    val label: String,
    val shortLabel: String,
    val defaultGridCapacity: Long
) {
    ECERAN("Nota Eceran", "Eceran", 1L),
    NOTA_30("Draf Nota 30", "Nota 30", 30L),
    NOTA_300("Draf Nota 300", "Nota 300", 300L);

    val isEceran: Boolean
        get() = this == ECERAN

    companion object {
        fun fromRaw(raw: String?): StaffDraftKind =
            entries.firstOrNull { it.name == raw } ?: NOTA_300
    }
}

@Keep
@IgnoreExtraProperties
data class WeighingDraftOriginalSnapshot(
    val weighingDateMillis: Long = 0L,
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
    val deductionType: String = DeductionType.PERCENT.name,
    val deductionValue: Double = 0.0,
    val deductionKg: Double = 0.0,
    val netWeightKg: Double = 0.0,
    val pricePerKg: Double = 0.0,
    val totalPrice: Double = 0.0,
    val cashPaid: Double = 0.0,
    val bankPaid: Double = 0.0,
    val unpaidAmount: Double = 0.0,
    val settledAmount: Double = 0.0
) {
    fun resolvedDeductionType(): DeductionType = DeductionType.fromRaw(deductionType)

    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "weighingDateMillis" to weighingDateMillis.coerceAtLeast(0L),
        "partyName" to partyName.trim().take(100),
        "commodityName" to commodityName.trim().take(80),
        "note" to note.trim().take(160),
        "weights" to weights,
        "weightCellIndices" to weightCellIndices,
        "grossWeightKg" to grossWeightKg.coerceAtLeast(0.0),
        "sackCount" to sackCount.coerceIn(0L, 600L),
        "sackTarePerSackKg" to sackTarePerSackKg.coerceIn(0.0, 50.0),
        "autoSackDeductionKg" to autoSackDeductionKg.coerceAtLeast(0.0),
        "netAfterSackKg" to netAfterSackKg.coerceAtLeast(0.0),
        "deductionType" to resolvedDeductionType().name,
        "deductionValue" to deductionValue.coerceAtLeast(0.0),
        "deductionKg" to deductionKg.coerceAtLeast(0.0),
        "netWeightKg" to netWeightKg.coerceAtLeast(0.0),
        "pricePerKg" to pricePerKg.coerceAtLeast(0.0),
        "totalPrice" to totalPrice.coerceAtLeast(0.0),
        "cashPaid" to cashPaid.coerceAtLeast(0.0),
        "bankPaid" to bankPaid.coerceAtLeast(0.0),
        "unpaidAmount" to unpaidAmount.coerceAtLeast(0.0),
        "settledAmount" to settledAmount.coerceAtLeast(0.0)
    )
}

@Keep
@IgnoreExtraProperties
data class WeighingDraft(
    @DocumentId val id: String = "",
    val userId: String = "",
    val draftKind: String = StaffDraftKind.NOTA_300.name,
    val gridCapacity: Long = 300L,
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
    val deductionType: String = DeductionType.PERCENT.name,
    val deductionValue: Double = 0.0,
    val deductionKg: Double = 0.0,
    val netWeightKg: Double = 0.0,
    val pricePerKg: Double = 0.0,
    val totalPrice: Double = 0.0,
    val cashPaid: Double = 0.0,
    val bankPaid: Double = 0.0,
    val unpaidAmount: Double = 0.0,
    val settledAmount: Double = 0.0,
    val createdByDeviceId: String = "",
    val createdByDeviceName: String = "",
    val staffEditCount: Long = 0L,
    val editedAtMillis: Long = 0L,
    val editedByDeviceName: String = "",
    val originalSnapshot: WeighingDraftOriginalSnapshot? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedDraftKind(): StaffDraftKind = StaffDraftKind.fromRaw(draftKind)

    fun resolvedDeductionType(): DeductionType = DeductionType.fromRaw(deductionType)

    fun effectiveGridCapacity(): Long = when (resolvedDraftKind()) {
        StaffDraftKind.ECERAN -> 1L
        StaffDraftKind.NOTA_30 -> 30L
        StaffDraftKind.NOTA_300 -> 300L
    }

    fun effectiveNetWeightKg(): Double =
        if (resolvedDraftKind() == StaffDraftKind.ECERAN && netWeightKg > 0.0) netWeightKg else netAfterSackKg

    fun canBeEditedByStaff(): Boolean = staffEditCount < 1L

    fun wasEditedByStaff(): Boolean = staffEditCount > 0L

    fun captureOriginalSnapshot(): WeighingDraftOriginalSnapshot = WeighingDraftOriginalSnapshot(
        weighingDateMillis = weighingDateMillis,
        partyName = partyName,
        commodityName = commodityName,
        note = note,
        weights = weights,
        weightCellIndices = weightCellIndices,
        grossWeightKg = grossWeightKg,
        sackCount = sackCount,
        sackTarePerSackKg = sackTarePerSackKg,
        autoSackDeductionKg = autoSackDeductionKg,
        netAfterSackKg = netAfterSackKg,
        deductionType = resolvedDeductionType().name,
        deductionValue = deductionValue,
        deductionKg = deductionKg,
        netWeightKg = effectiveNetWeightKg(),
        pricePerKg = pricePerKg,
        totalPrice = totalPrice,
        cashPaid = cashPaid,
        bankPaid = bankPaid,
        unpaidAmount = unpaidAmount,
        settledAmount = settledAmount
    )

    fun toPreviewPurchaseTransaction(): WeighingTransaction = WeighingTransaction(
        id = id,
        userId = userId,
        transactionDateMillis = weighingDateMillis,
        sellerName = partyName,
        commodityName = commodityName,
        weights = weights,
        weightCellIndices = weightCellIndices,
        grossWeightKg = grossWeightKg,
        sackCount = sackCount,
        gridCapacity = effectiveGridCapacity(),
        sackTarePerSackKg = sackTarePerSackKg,
        autoSackDeductionKg = autoSackDeductionKg,
        deductionType = resolvedDeductionType().name,
        deductionValue = deductionValue,
        deductionKg = deductionKg,
        netWeightKg = effectiveNetWeightKg(),
        pricePerKg = pricePerKg,
        totalPrice = totalPrice,
        cashPaid = cashPaid,
        bankPaid = bankPaid,
        unpaidAmount = unpaidAmount,
        settledAmount = settledAmount
    )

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
    STAFF_NOTA_30("Karyawan (Eceran, Nota 30 & 300)", "Karyawan"),
    STAFF_NOTA_30_300("Karyawan (Eceran, Nota 30 & 300)", "Karyawan");

    val isStaff: Boolean
        get() = this != ADMIN

    val canAccessTimbang300: Boolean
        get() = true

    companion object {
        fun fromRaw(raw: String?): DeviceRole =
            entries.firstOrNull { it.name == raw } ?: STAFF_NOTA_30_300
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
    val allowEceran: Boolean = true,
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
    val accountId: String = "",
    val accountName: String = "",
    val nonCashAdjustment: Boolean = false,
    val sourceModule: String = "HASIL_BUMI",
    val linkedAdjustmentId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedPaymentMethod(): PaymentMethod = PaymentMethod.fromRaw(paymentMethod)

    /** True for non-cash inventory loss expenses so Laba Rugi deducts loss without reducing Cash/Bank. */
    val isNonCashExpense: Boolean
        get() = nonCashAdjustment || paymentMethod.equals("INVENTORY_LOSS", ignoreCase = true)
}

data class SyncedExpenseEntry(
    val expense: ExpenseEntry,
    val pendingSync: Boolean
)

enum class FinancialAccountType(val label: String, val shortLabel: String) {
    CASH("Kas Tunai", "Tunai"),
    BANK("Kas Bank", "Bank"),
    STAFF_ECERAN("Kas Eceran Karyawan", "Kas Eceran");

    companion object {
        fun fromRaw(raw: String?): FinancialAccountType =
            entries.firstOrNull { it.name == raw } ?: CASH
    }
}

@Keep
@IgnoreExtraProperties
data class FinancialAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val accountType: String = FinancialAccountType.CASH.name,
    val bankName: String = "",
    val accountNumber: String = "",
    val accountHolderName: String = "",
    val initialBalance: Double = 0.0,
    val defaultQuickPay: Boolean = false,
    val archived: Boolean = false,
    val linkedStaffId: String = "",
    val linkedStaffName: String = "",
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedType(): FinancialAccountType = FinancialAccountType.fromRaw(accountType)

    fun formattedBankIdentity(): String = buildString {
        val label = bankName.trim().ifBlank { name.trim() }
        if (label.isNotBlank()) append(label)
        if (accountNumber.isNotBlank()) {
            if (isNotEmpty()) append(" ")
            append("NoRek ${accountNumber.trim()}")
        }
        if (accountHolderName.isNotBlank()) {
            if (isNotEmpty()) append(" ")
            append("Atas Nama ${accountHolderName.trim()}")
        }
    }

    fun displayTitle(): String =
        name.trim().ifBlank { bankName.trim().ifBlank { resolvedType().label } }

    fun displaySubtitle(): String = when (resolvedType()) {
        FinancialAccountType.BANK -> formattedBankIdentity()
        FinancialAccountType.STAFF_ECERAN -> linkedStaffName.trim().let { if (it.isNotEmpty()) "Pegangan: $it" else "" }
        FinancialAccountType.CASH -> ""
    }

    fun shortDisplayLabel(): String {
        val cleanName = name.trim().ifBlank { resolvedType().label }
        return if (resolvedType() == FinancialAccountType.BANK && accountNumber.isNotBlank()) {
            val tail = accountNumber.trim().takeLast(4)
            "$cleanName (••$tail)"
        } else {
            cleanName
        }
    }
}

data class AccountBalanceSummary(
    val account: FinancialAccount,
    val initialBalance: Double = 0.0,
    val totalIn: Double = 0.0,
    val totalOut: Double = 0.0,
    val currentBalance: Double = 0.0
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
    ACCOUNT_TRANSFER(
        title = "Pindah Saldo Antar Akun",
        shortLabel = "Pindah Saldo",
        isTransfer = true
    ),
    INCOME_OTHER(
        title = "Pemasukan Lain (Bonus/Bunga/dll)",
        shortLabel = "Pemasukan Lain",
        isTransfer = false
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
    STAFF_ECERAN("Kas Eceran Karyawan"),
    BOTH("Pindah Antar Akun");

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
    val fromAccountId: String = "",
    val fromAccountName: String = "",
    val toAccountId: String = "",
    val toAccountName: String = "",
    val incomeCategory: String = "",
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
            CashJournalType.ACCOUNT_TRANSFER -> 0.0
            CashJournalType.INCOME_OTHER,
            CashJournalType.CAPITAL_IN,
            CashJournalType.ADJUSTMENT_IN ->
                if (resolvedAccount() == CashJournalAccount.CASH) amt else 0.0
            CashJournalType.OWNER_DRAW,
            CashJournalType.ADJUSTMENT_OUT ->
                if (resolvedAccount() == CashJournalAccount.CASH) -amt else 0.0
        }
    }

    fun bankDelta(): Double {
        val amt = amount.coerceAtLeast(0.0)
        return when (resolvedEntryType()) {
            CashJournalType.BANK_TO_CASH -> -amt
            CashJournalType.CASH_TO_BANK -> amt
            CashJournalType.ACCOUNT_TRANSFER -> 0.0
            CashJournalType.INCOME_OTHER,
            CashJournalType.CAPITAL_IN,
            CashJournalType.ADJUSTMENT_IN ->
                if (resolvedAccount() == CashJournalAccount.BANK) amt else 0.0
            CashJournalType.OWNER_DRAW,
            CashJournalType.ADJUSTMENT_OUT ->
                if (resolvedAccount() == CashJournalAccount.BANK) -amt else 0.0
        }
    }
}

data class SyncedCashJournalEntry(
    val entry: CashJournalEntry,
    val pendingSync: Boolean
)




