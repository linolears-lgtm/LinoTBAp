package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

// =========================================================================
// MODULE 1: SUBSCRIPTION, 90-DAY TRIAL & READ-ONLY ACCESS GUARD
// =========================================================================

enum class SubscriptionStatus(val raw: String, val displayLabel: String) {
    TRIAL("trial", "Masa Percobaan"),
    ACTIVE("active", "Langganan Aktif"),
    EXPIRED("expired", "Masa Berlaku Habis (Read-Only)");

    companion object {
        fun fromRaw(raw: String?): SubscriptionStatus =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: TRIAL
    }
}

data class SubscriptionUiState(
    val status: SubscriptionStatus = SubscriptionStatus.TRIAL,
    val trialEndsAtMillis: Long = 0L,
    val subscriptionExpiryMillis: Long = 0L,
    val daysRemaining: Int = 90,
    val deviceAlreadyUsedByOtherUid: Boolean = false,
    val activeProductId: String = "",
    val monthlyPriceLabel: String = "Rp 49.000 / bulan",
    val yearlyPriceLabel: String = "Rp 490.000 / tahun",
    val isBillingReady: Boolean = false,
    val isValidating: Boolean = false,
    val billingMessage: String? = null
) {
    val isExpired: Boolean get() = status == SubscriptionStatus.EXPIRED
    val isActive: Boolean get() = status == SubscriptionStatus.ACTIVE
    val isTrial: Boolean get() = status == SubscriptionStatus.TRIAL

    /** Admin can write/edit/delete/approve only when status is trial or active. */
    val canAdminWrite: Boolean get() = status != SubscriptionStatus.EXPIRED

    /** Export is ALWAYS allowed for all statuses (trial, active, expired). */
    val canExport: Boolean get() = true

    /** Import / Restore is strictly locked to ACTIVE paid subscribers only. */
    val canImportRestore: Boolean get() = status == SubscriptionStatus.ACTIVE
}

// =========================================================================
// MODULE 2: NON-OPERATIONAL FINANCE (CAPEX, PRIVE & PERSONAL EXPENSES)
// =========================================================================

enum class NonOperationalType(val label: String, val shortLabel: String) {
    CAPEX("Investasi / Aset Tetap (CAPEX)", "CAPEX / Aset"),
    PRIVE("Tarik Keuntungan (Prive)", "Prive"),
    PERSONAL("Pengeluaran Pribadi", "Pribadi");

    companion object {
        fun fromRaw(raw: String?): NonOperationalType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CAPEX
    }
}

enum class NonOperationalFundingSource(val label: String) {
    CASH("Kas Tunai Usaha"),
    BANK("Saldo Bank Usaha"),
    PERSONAL_WALLET("Dompet Pribadi (Di Luar Kas Usaha)");

    val affectsBusinessCash: Boolean
        get() = this == CASH || this == BANK

    companion object {
        fun fromRaw(raw: String?): NonOperationalFundingSource =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CASH
    }
}

@Keep
@IgnoreExtraProperties
data class NonOperationalEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val entryDateMillis: Long = System.currentTimeMillis(),
    val entryType: String = NonOperationalType.CAPEX.name,
    val title: String = "",
    val assetCategory: String = "",
    val fundingSource: String = NonOperationalFundingSource.CASH.name,
    val accountId: String = "",
    val accountName: String = "",
    val amount: Double = 0.0,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedType(): NonOperationalType = NonOperationalType.fromRaw(entryType)
    fun resolvedFundingSource(): NonOperationalFundingSource = NonOperationalFundingSource.fromRaw(fundingSource)

    /** True when money leaves business Cash/Bank accounts. */
    val affectsBusinessAccounts: Boolean
        get() = resolvedFundingSource().affectsBusinessCash

    /** Personal expenses taken from business cash automatically act as Owner Draw / Prive. */
    val isEffectivePrive: Boolean
        get() = resolvedType() == NonOperationalType.PRIVE ||
            (resolvedType() == NonOperationalType.PERSONAL && affectsBusinessAccounts)
}

// =========================================================================
// MODULE 3: STORE MODE (PENJUALAN BARANG / TOKO) & DELIVERY NOTES
// =========================================================================

@Keep
@IgnoreExtraProperties
data class CustomerExtraAddress(
    val label: String = "",
    val recipientName: String = "",
    val address: String = "",
    val phone: String = ""
) {
    fun encode(): String {
        val clean = { s: String -> s.replace("|", " ").trim() }
        return listOf(clean(label), clean(recipientName), clean(address), clean(phone)).joinToString("|")
    }

    companion object {
        fun decode(raw: String): CustomerExtraAddress? {
            val parts = raw.split("|")
            if (parts.size < 3) return null
            val addr = parts[2].trim()
            if (addr.isEmpty()) return null
            return CustomerExtraAddress(
                label = parts.getOrElse(0) { "" }.trim(),
                recipientName = parts.getOrElse(1) { "" }.trim(),
                address = addr,
                phone = parts.getOrElse(3) { "" }.trim()
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class StoreProduct(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val unit: String = "pcs",
    val stockQty: Double = 0.0,
    val openingStockQty: Double = 0.0,
    val openingUnitCost: Double = 0.0,
    val openingStockDateMillis: Long = 0L,
    val referenceBuyPrice: Double = 0.0,
    val referenceSellPrice: Double = 0.0,
    val photoBase64: String = "",
    val hasPhoto: Boolean = false,
    val archived: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StorePurchaseItem(
    val productId: String = "",
    val productName: String = "",
    val unit: String = "pcs",
    val qty: Double = 0.0,
    val buyPrice: Double = 0.0,
    val subtotal: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class StorePurchase(
    @DocumentId val id: String = "",
    val userId: String = "",
    val voucherNumber: String = "",
    val purchaseDateMillis: Long = System.currentTimeMillis(),
    val supplierName: String = "",
    val items: List<StorePurchaseItem> = emptyList(),
    val totalAmount: Double = 0.0,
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
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val totalOffsetAmount: Double
        get() = noteOffsets.sumOf { it.amount.coerceAtLeast(0.0) }
}

enum class StoreApprovalStatus(val label: String) {
    APPROVED("Disetujui"),
    PENDING("Menunggu Review"),
    REJECTED("Ditolak");

    companion object {
        fun fromRaw(raw: String?): StoreApprovalStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: APPROVED
    }
}

@Keep
@IgnoreExtraProperties
data class StoreSaleItem(
    val productId: String = "",
    val productName: String = "",
    val unit: String = "pcs",
    val qty: Double = 0.0,
    val unitPrice: Double = 0.0,
    val buyPrice: Double = 0.0,
    val subtotal: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class StoreSale(
    @DocumentId val id: String = "",
    val userId: String = "",
    val saleDateMillis: Long = System.currentTimeMillis(),
    val orderNumber: String = "",
    val customerName: String = "",
    val customerAddress: String = "",
    val customerPhone: String = "",
    val quickCashSale: Boolean = false,
    val items: List<StoreSaleItem> = emptyList(),
    val subtotalBeforeRounding: Double = 0.0,
    val roundingAdjustment: Double = 0.0,
    val totalAmount: Double = 0.0,
    val fifoCostTotal: Double = 0.0,
    val cashReceived: Double = 0.0,
    val bankReceived: Double = 0.0,
    val unpaidAmount: Double = 0.0,
    val settledAmount: Double = 0.0,
    val cashTendered: Double = 0.0,
    val cashChange: Double = 0.0,
    val approvalStatus: String = StoreApprovalStatus.APPROVED.name,
    val createdByUid: String = "",
    val createdByName: String = "",
    val cashAccountId: String = "",
    val cashAccountName: String = "",
    val bankAccountId: String = "",
    val bankAccountName: String = "",
    val bankTransferDetail: String = "",
    val paymentAllocations: List<PaymentAllocation> = emptyList(),
    val noteOffsets: List<NoteOffsetRecord> = emptyList(),
    val deferredDelivery: Boolean = false,
    val documentationPhotoFileName: String = "",
    val documentationPhotoDriveFileId: String = "",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedApprovalStatus(): StoreApprovalStatus = StoreApprovalStatus.fromRaw(approvalStatus)
    val isApproved: Boolean get() = resolvedApprovalStatus() == StoreApprovalStatus.APPROVED
    val isPending: Boolean get() = resolvedApprovalStatus() == StoreApprovalStatus.PENDING
    val hasDocumentationPhoto: Boolean
        get() = documentationPhotoFileName.isNotBlank() || documentationPhotoDriveFileId.isNotBlank()
    val totalOffsetAmount: Double
        get() = noteOffsets.sumOf { it.amount.coerceAtLeast(0.0) }
    val estimatedProfit: Double
        get() = if (fifoCostTotal > 0.0) {
            totalAmount - fifoCostTotal
        } else {
            items.sumOf { (it.unitPrice - it.buyPrice) * it.qty }
        }
}

enum class StoreStockAdjustmentType(val label: String, val shortLabel: String) {
    STOCK_LOSS("Lapor Hilang / Rusak", "Hilang"),
    MANUFACTURE("Manufaktur / Rubah Satuan", "Manufaktur");

    companion object {
        fun fromRaw(raw: String?): StoreStockAdjustmentType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STOCK_LOSS
    }
}

@Keep
@IgnoreExtraProperties
data class StoreStockAdjustment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val adjustmentDateMillis: Long = System.currentTimeMillis(),
    val voucherNumber: String = "",
    val adjustmentType: String = StoreStockAdjustmentType.STOCK_LOSS.name,
    val sourceProductId: String = "",
    val sourceProductName: String = "",
    val sourceUnit: String = "pcs",
    val sourceQty: Double = 0.0,
    val sourceFifoUnitCost: Double = 0.0,
    val totalFifoCost: Double = 0.0,
    val targetProductId: String = "",
    val targetProductName: String = "",
    val targetUnit: String = "",
    val targetQty: Double = 0.0,
    val targetDerivedUnitCost: Double = 0.0,
    val linkedExpenseId: String = "",
    val reason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedType(): StoreStockAdjustmentType = StoreStockAdjustmentType.fromRaw(adjustmentType)
}

@Keep
@IgnoreExtraProperties
data class DeliveryNoteItem(
    val productId: String = "",
    val productName: String = "",
    val unit: String = "pcs",
    val orderedQty: Double = 0.0,
    val deliveredQty: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class DeliveryNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deliveryNumber: String = "",
    val saleId: String = "",
    val deliveryDateMillis: Long = System.currentTimeMillis(),
    val customerName: String = "",
    val recipientName: String = "",
    val destinationAddress: String = "",
    val recipientPhone: String = "",
    val items: List<DeliveryNoteItem> = emptyList(),
    val partialDelivery: Boolean = false,
    val deferredDeliveryOrder: Boolean = false,
    val documentationPhotoFileName: String = "",
    val documentationPhotoDriveFileId: String = "",
    val createdByName: String = "",
    val note: String = "",
    val printCount: Int = 0,
    val lastPrintedAtMillis: Long = 0L,
    val forwardedDeductionNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val hasDocumentationPhoto: Boolean
        get() = documentationPhotoFileName.isNotBlank() || documentationPhotoDriveFileId.isNotBlank()
}

// =========================================================================
// MODULE 4: HANDS-FREE VOICE COMMAND, BYOK GEMINI & LOCKOUT MODELS
// =========================================================================

data class UiActionDescriptor(
    val actionId: String,
    val moduleName: String,
    val displayTitle: String,
    val samplePhrase: String,
    val isWriteAction: Boolean = true
)

data class VoiceTeachingRule(
    val id: String,
    val triggerPhrase: String,
    val instructionAction: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class OwnerVoiceBaseline(
    val calibratedAtMillis: Long = 0L,
    val avgPitchHz: Float = 0f,
    val avgZcr: Float = 0f,
    val spectralProfile: List<Float> = emptyList(),
    val calibratedActionCount: Int = 0
) {
    val isCalibrated: Boolean
        get() = calibratedAtMillis > 0L && spectralProfile.isNotEmpty()
}
