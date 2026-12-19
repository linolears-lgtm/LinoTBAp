package com.example.data.local

import com.example.data.model.BusinessProfile
import com.example.data.model.CashJournalEntry
import com.example.data.model.CatalogEntry
import com.example.data.model.CommodityConfig
import com.example.data.model.CustomerContact
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.DeliveryNote
import com.example.data.model.DeliveryNoteItem
import com.example.data.model.DeviceAccess
import com.example.data.model.ExpenseEntry
import com.example.data.model.FinancialAccount
import com.example.data.model.NonOperationalEntry
import com.example.data.model.NoteOffsetRecord
import com.example.data.model.PaymentAllocation
import com.example.data.model.SalesTransaction
import com.example.data.model.StoreProduct
import com.example.data.model.StorePurchase
import com.example.data.model.StorePurchaseItem
import com.example.data.model.StoreSale
import com.example.data.model.StoreSaleItem
import com.example.data.model.StoreStockAdjustment
import com.example.data.model.WeighingDraft
import com.example.data.model.WeighingRecord
import com.example.data.model.WeighingTransaction
import com.google.firebase.Timestamp
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.util.Date

@JsonClass(generateAdapter = true)
data class BusinessProfileDto(
    val id: String = "",
    val businessName: String = "UD. Nota Timbang Hasil Bumi",
    val businessAddress: String = "",
    val businessPhone: String = "",
    val appsScriptUrl: String = "",
    val initialCashBalance: Double = 0.0,
    val initialBankBalance: Double = 0.0,
    val latestAppVersionCode: Long = 0L,
    val latestAppVersionName: String = "",
    val appUpdateUrl: String = "",
    val appUpdateNotes: String = "",
    val adminPinHash: String = "",
    val adminPinSalt: String = "",
    val weighingOnlyMode: Boolean = false,
    val defaultStaffAllowEceran: Boolean = true,
    val createdAtMillis: Long? = null
)

@JsonClass(generateAdapter = true)
data class CommodityConfigDto(
    val id: String = "",
    val name: String = "",
    val sackThresholdKg: Double = 90.0,
    val autoSackTareKg: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class NoteOffsetRecordDto(
    val offsetId: String = "",
    val dateMillis: Long = 0L,
    val amount: Double = 0.0,
    val counterpartModule: String = "",
    val counterpartType: String = "",
    val counterpartNoteId: String = "",
    val counterpartLabel: String = "",
    val note: String = ""
)

@JsonClass(generateAdapter = true)
data class PaymentAllocationDto(
    val accountId: String = "",
    val accountName: String = "",
    val accountType: String = "CASH",
    val amount: Double = 0.0,
    val bankTransferDetail: String = ""
)

@JsonClass(generateAdapter = true)
data class WeighingTransactionDto(
    val id: String = "",
    val transactionDateMillis: Long = 0L,
    val sellerName: String = "",
    val commodityName: String = "",
    val weights: List<Double> = emptyList(),
    val weightCellIndices: List<Long> = emptyList(),
    val grossWeightKg: Double = 0.0,
    val sackCount: Long = 0L,
    val gridCapacity: Long = 300L,
    val sackTarePerSackKg: Double = 0.0,
    val autoSackDeductionKg: Double = 0.0,
    val deductionType: String = "PERCENT",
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
    val paymentAllocations: List<PaymentAllocationDto> = emptyList(),
    val noteOffsets: List<NoteOffsetRecordDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class SalesTransactionDto(
    val id: String = "",
    val saleDateMillis: Long = 0L,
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
    val cashAccountId: String = "",
    val cashAccountName: String = "",
    val bankAccountId: String = "",
    val bankAccountName: String = "",
    val bankTransferDetail: String = "",
    val paymentAllocations: List<PaymentAllocationDto> = emptyList(),
    val noteOffsets: List<NoteOffsetRecordDto> = emptyList(),
    val weights: List<Double> = emptyList(),
    val weightCellIndices: List<Long> = emptyList(),
    val grossWeightKg: Double = 0.0,
    val sackCount: Long = 0L,
    val sackTarePerSackKg: Double = 0.0,
    val autoSackDeductionKg: Double = 0.0,
    val deductionType: String = "PERCENT",
    val deductionValue: Double = 0.0,
    val deductionKg: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class CatalogEntryDto(
    val id: String = "",
    val entryType: String = "SELLER",
    val name: String = ""
)

@JsonClass(generateAdapter = true)
data class CustomerContactDto(
    val id: String = "",
    val contactType: String = "SUPPLIER",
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
    val voiceSignature: String = ""
)

@JsonClass(generateAdapter = true)
data class DebtLedgerEntryDto(
    val id: String = "",
    val contactType: String = "SUPPLIER",
    val contactName: String = "",
    val entryType: String = "RECEIVE_RECEIVABLE",
    val paymentMethod: String = "CASH",
    val amount: Double = 0.0,
    val entryDateMillis: Long = 0L,
    val note: String = "",
    val noteAllocations: List<String> = emptyList(),
    val accountId: String = "",
    val accountName: String = "",
    val bankTransferDetail: String = "",
    val sourceModule: String = "HASIL_BUMI",
    val relatedOrderId: String = ""
)

@JsonClass(generateAdapter = true)
data class WeighingDraftOriginalSnapshotDto(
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
    val deductionType: String = "PERCENT",
    val deductionValue: Double = 0.0,
    val deductionKg: Double = 0.0,
    val netWeightKg: Double = 0.0,
    val pricePerKg: Double = 0.0,
    val totalPrice: Double = 0.0,
    val cashPaid: Double = 0.0,
    val bankPaid: Double = 0.0,
    val unpaidAmount: Double = 0.0,
    val settledAmount: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class WeighingDraftDto(
    val id: String = "",
    val draftKind: String = "NOTA_300",
    val gridCapacity: Long = 300L,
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
    val deductionType: String = "PERCENT",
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
    val originalSnapshot: WeighingDraftOriginalSnapshotDto? = null
)

@JsonClass(generateAdapter = true)
data class ExpenseEntryDto(
    val id: String = "",
    val expenseDateMillis: Long = 0L,
    val categoryName: String = "",
    val amount: Double = 0.0,
    val paymentMethod: String = "CASH",
    val note: String = "",
    val accountId: String = "",
    val accountName: String = "",
    val nonCashAdjustment: Boolean = false,
    val sourceModule: String = "HASIL_BUMI",
    val linkedAdjustmentId: String = ""
)

@JsonClass(generateAdapter = true)
data class CashJournalEntryDto(
    val id: String = "",
    val entryDateMillis: Long = 0L,
    val entryType: String = "BANK_TO_CASH",
    val account: String = "BOTH",
    val amount: Double = 0.0,
    val note: String = "",
    val fromAccountId: String = "",
    val fromAccountName: String = "",
    val toAccountId: String = "",
    val toAccountName: String = "",
    val incomeCategory: String = ""
)

@JsonClass(generateAdapter = true)
data class FinancialAccountDto(
    val id: String = "",
    val name: String = "",
    val accountType: String = "CASH",
    val bankName: String = "",
    val accountNumber: String = "",
    val accountHolderName: String = "",
    val initialBalance: Double = 0.0,
    val defaultQuickPay: Boolean = false,
    val archived: Boolean = false,
    val linkedStaffId: String = "",
    val linkedStaffName: String = "",
    val sortOrder: Long = 0L
)

@JsonClass(generateAdapter = true)
data class NonOperationalEntryDto(
    val id: String = "",
    val entryDateMillis: Long = 0L,
    val entryType: String = "CAPEX",
    val title: String = "",
    val assetCategory: String = "",
    val fundingSource: String = "CASH",
    val accountId: String = "",
    val accountName: String = "",
    val amount: Double = 0.0,
    val note: String = ""
)

@JsonClass(generateAdapter = true)
data class WeighingRecordDto(
    val id: String = "",
    val recordDateMillis: Long = 0L,
    val gridCapacity: Long = 300L,
    val partyName: String = "",
    val commodityName: String = "",
    val weights: List<Double> = emptyList(),
    val weightCellIndices: List<Long> = emptyList(),
    val grossWeightKg: Double = 0.0,
    val sackCount: Long = 0L,
    val sackTarePerSackKg: Double = 0.0,
    val autoSackDeductionKg: Double = 0.0,
    val moistureDeductionKg: Double = 0.0,
    val dirtDeductionKg: Double = 0.0,
    val netWeightKg: Double = 0.0,
    val note: String = "",
    val sourceDeviceName: String = ""
)

@JsonClass(generateAdapter = true)
data class DeviceAccessDto(
    val id: String = "",
    val deviceId: String = "",
    val deviceName: String = "",
    val role: String = "ADMIN",
    val lastActiveMillis: Long = 0L
)

@JsonClass(generateAdapter = true)
data class StoreProductDto(
    val id: String = "",
    val name: String = "",
    val unit: String = "pcs",
    val stockQty: Double = 0.0,
    val openingStockQty: Double = 0.0,
    val openingUnitCost: Double = 0.0,
    val openingStockDateMillis: Long = 0L,
    val referenceBuyPrice: Double = 0.0,
    val referenceSellPrice: Double = 0.0,
    val hasPhoto: Boolean = false,
    val archived: Boolean = false
)

@JsonClass(generateAdapter = true)
data class StorePurchaseItemDto(
    val productId: String = "",
    val productName: String = "",
    val unit: String = "pcs",
    val qty: Double = 0.0,
    val buyPrice: Double = 0.0,
    val subtotal: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class StorePurchaseDto(
    val id: String = "",
    val purchaseDateMillis: Long = 0L,
    val voucherNumber: String = "",
    val supplierName: String = "",
    val items: List<StorePurchaseItemDto> = emptyList(),
    val totalAmount: Double = 0.0,
    val cashPaid: Double = 0.0,
    val bankPaid: Double = 0.0,
    val unpaidAmount: Double = 0.0,
    val settledAmount: Double = 0.0,
    val noteOffsets: List<NoteOffsetRecordDto> = emptyList(),
    val cashAccountId: String = "",
    val cashAccountName: String = "",
    val bankAccountId: String = "",
    val bankAccountName: String = "",
    val bankTransferDetail: String = "",
    val paymentAllocations: List<PaymentAllocationDto> = emptyList(),
    val note: String = ""
)

@JsonClass(generateAdapter = true)
data class StoreSaleItemDto(
    val productId: String = "",
    val productName: String = "",
    val unit: String = "pcs",
    val qty: Double = 0.0,
    val unitPrice: Double = 0.0,
    val buyPrice: Double = 0.0,
    val subtotal: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class StoreSaleDto(
    val id: String = "",
    val saleDateMillis: Long = 0L,
    val orderNumber: String = "",
    val customerName: String = "",
    val customerAddress: String = "",
    val customerPhone: String = "",
    val quickCashSale: Boolean = false,
    val items: List<StoreSaleItemDto> = emptyList(),
    val subtotalBeforeRounding: Double = 0.0,
    val roundingAdjustment: Double = 0.0,
    val totalAmount: Double = 0.0,
    val cashReceived: Double = 0.0,
    val bankReceived: Double = 0.0,
    val cashTendered: Double = 0.0,
    val cashChange: Double = 0.0,
    val unpaidAmount: Double = 0.0,
    val settledAmount: Double = 0.0,
    val noteOffsets: List<NoteOffsetRecordDto> = emptyList(),
    val fifoCostTotal: Double = 0.0,
    val approvalStatus: String = "APPROVED",
    val createdByUid: String = "",
    val createdByName: String = "",
    val cashAccountId: String = "",
    val cashAccountName: String = "",
    val bankAccountId: String = "",
    val bankAccountName: String = "",
    val bankTransferDetail: String = "",
    val paymentAllocations: List<PaymentAllocationDto> = emptyList(),
    val note: String = "",
    val deferredDelivery: Boolean = false,
    val documentationPhotoFileName: String = "",
    val documentationPhotoDriveFileId: String = ""
)

@JsonClass(generateAdapter = true)
data class DeliveryNoteItemDto(
    val productId: String = "",
    val productName: String = "",
    val unit: String = "pcs",
    val orderedQty: Double = 0.0,
    val deliveredQty: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class DeliveryNoteDto(
    val id: String = "",
    val deliveryNumber: String = "",
    val saleId: String = "",
    val deliveryDateMillis: Long = 0L,
    val customerName: String = "",
    val recipientName: String = "",
    val destinationAddress: String = "",
    val recipientPhone: String = "",
    val items: List<DeliveryNoteItemDto> = emptyList(),
    val partialDelivery: Boolean = false,
    val deferredDeliveryOrder: Boolean = false,
    val documentationPhotoFileName: String = "",
    val documentationPhotoDriveFileId: String = "",
    val createdByName: String = "",
    val note: String = "",
    val printCount: Long = 0L,
    val lastPrintedAtMillis: Long = 0L,
    val forwardedDeductionNote: String = ""
)

@JsonClass(generateAdapter = true)
data class StoreStockAdjustmentDto(
    val id: String = "",
    val adjustmentDateMillis: Long = 0L,
    val voucherNumber: String = "",
    val adjustmentType: String = "STOCK_LOSS",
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
    val reason: String = ""
)

@JsonClass(generateAdapter = true)
data class FullBackupArchive(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val appName: String = "Nota Timbang & Buku Besar",
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val businessName: String = "",
    val profile: BusinessProfileDto? = null,
    val commodities: List<CommodityConfigDto> = emptyList(),
    val catalog: List<CatalogEntryDto> = emptyList(),
    val contacts: List<CustomerContactDto> = emptyList(),
    val transactions: List<WeighingTransactionDto> = emptyList(),
    val sales: List<SalesTransactionDto> = emptyList(),
    val debtEntries: List<DebtLedgerEntryDto> = emptyList(),
    val weighingDrafts: List<WeighingDraftDto> = emptyList(),
    val expenses: List<ExpenseEntryDto> = emptyList(),
    val cashJournals: List<CashJournalEntryDto> = emptyList(),
    val storeProducts: List<StoreProductDto> = emptyList(),
    val storePurchases: List<StorePurchaseDto> = emptyList(),
    val storeSales: List<StoreSaleDto> = emptyList(),
    val storeDeliveryNotes: List<DeliveryNoteDto> = emptyList(),
    val storeStockAdjustments: List<StoreStockAdjustmentDto> = emptyList(),
    val financialAccounts: List<FinancialAccountDto> = emptyList(),
    val nonOperationalEntries: List<NonOperationalEntryDto> = emptyList(),
    val weighingRecords: List<WeighingRecordDto> = emptyList()
) {
    val totalRecords: Int
        get() = commodities.size + contacts.size + transactions.size + sales.size +
            debtEntries.size + weighingDrafts.size + expenses.size + cashJournals.size +
            storeProducts.size + storePurchases.size + storeSales.size +
            storeDeliveryNotes.size + storeStockAdjustments.size +
            financialAccounts.size + nonOperationalEntries.size + weighingRecords.size

    companion object {
        const val CURRENT_SCHEMA_VERSION = 3
    }
}

object BackupJsonCodec {
    private val moshi: Moshi by lazy { Moshi.Builder().build() }

    val profileAdapter by lazy { moshi.adapter(BusinessProfileDto::class.java) }
    val commodityAdapter by lazy { moshi.adapter(CommodityConfigDto::class.java) }
    val transactionAdapter by lazy { moshi.adapter(WeighingTransactionDto::class.java) }
    val saleAdapter by lazy { moshi.adapter(SalesTransactionDto::class.java) }
    val catalogAdapter by lazy { moshi.adapter(CatalogEntryDto::class.java) }
    val contactAdapter by lazy { moshi.adapter(CustomerContactDto::class.java) }
    val debtAdapter by lazy { moshi.adapter(DebtLedgerEntryDto::class.java) }
    val draftAdapter by lazy { moshi.adapter(WeighingDraftDto::class.java) }
    val expenseAdapter by lazy { moshi.adapter(ExpenseEntryDto::class.java) }
    val cashJournalAdapter by lazy { moshi.adapter(CashJournalEntryDto::class.java) }
    val financialAccountAdapter by lazy { moshi.adapter(FinancialAccountDto::class.java) }
    val nonOperationalAdapter by lazy { moshi.adapter(NonOperationalEntryDto::class.java) }
    val weighingRecordAdapter by lazy { moshi.adapter(WeighingRecordDto::class.java) }
    val deviceAdapter by lazy { moshi.adapter(DeviceAccessDto::class.java) }
    val storeProductAdapter by lazy { moshi.adapter(StoreProductDto::class.java) }
    val storePurchaseAdapter by lazy { moshi.adapter(StorePurchaseDto::class.java) }
    val storeSaleAdapter by lazy { moshi.adapter(StoreSaleDto::class.java) }
    val deliveryNoteAdapter by lazy { moshi.adapter(DeliveryNoteDto::class.java) }
    val storeAdjustmentAdapter by lazy { moshi.adapter(StoreStockAdjustmentDto::class.java) }
    val archiveAdapter by lazy { moshi.adapter(FullBackupArchive::class.java).indent("  ") }
    val archiveCompactAdapter by lazy { moshi.adapter(FullBackupArchive::class.java) }

    fun encodeArchivePretty(archive: FullBackupArchive): String = archiveAdapter.toJson(archive)

    fun decodeArchive(json: String): FullBackupArchive? = runCatching {
        archiveCompactAdapter.fromJson(json)
    }.getOrNull()
}

// ==================== MODEL <-> DTO MAPPERS ====================

fun BusinessProfile.toDto(): BusinessProfileDto = BusinessProfileDto(
    id = id,
    businessName = businessName,
    businessAddress = businessAddress,
    businessPhone = businessPhone,
    appsScriptUrl = appsScriptUrl,
    initialCashBalance = initialCashBalance,
    initialBankBalance = initialBankBalance,
    adminPinHash = adminPinHash,
    adminPinSalt = adminPinSalt,
    weighingOnlyMode = weighingOnlyMode,
    defaultStaffAllowEceran = defaultStaffAllowEceran,
    createdAtMillis = createdAt?.toDate()?.time
)

fun BusinessProfileDto.toModel(userId: String): BusinessProfile = BusinessProfile(
    id = id.ifBlank { userId },
    userId = userId,
    businessName = businessName,
    businessAddress = businessAddress,
    businessPhone = businessPhone,
    appsScriptUrl = appsScriptUrl,
    initialCashBalance = initialCashBalance,
    initialBankBalance = initialBankBalance,
    adminPinHash = adminPinHash,
    adminPinSalt = adminPinSalt,
    weighingOnlyMode = weighingOnlyMode,
    defaultStaffAllowEceran = defaultStaffAllowEceran,
    createdAt = createdAtMillis?.let { Timestamp(Date(it)) }
)

fun CommodityConfig.toDto(): CommodityConfigDto = CommodityConfigDto(
    id = id,
    name = name,
    sackThresholdKg = sackThresholdKg,
    autoSackTareKg = autoSackTareKg
)

fun CommodityConfigDto.toModel(userId: String): CommodityConfig = CommodityConfig(
    id = id,
    userId = userId,
    name = name,
    sackThresholdKg = sackThresholdKg,
    autoSackTareKg = autoSackTareKg
)

fun NoteOffsetRecord.toDto(): NoteOffsetRecordDto = NoteOffsetRecordDto(
    offsetId = offsetId,
    dateMillis = dateMillis,
    amount = amount,
    counterpartModule = counterpartModule,
    counterpartType = counterpartType,
    counterpartNoteId = counterpartNoteId,
    counterpartLabel = counterpartLabel,
    note = note
)

fun NoteOffsetRecordDto.toModel(): NoteOffsetRecord = NoteOffsetRecord(
    offsetId = offsetId,
    dateMillis = dateMillis,
    amount = amount,
    counterpartModule = counterpartModule,
    counterpartType = counterpartType,
    counterpartNoteId = counterpartNoteId,
    counterpartLabel = counterpartLabel,
    note = note
)

fun PaymentAllocation.toDto(): PaymentAllocationDto = PaymentAllocationDto(
    accountId = accountId,
    accountName = accountName,
    accountType = accountType,
    amount = amount,
    bankTransferDetail = bankTransferDetail
)

fun PaymentAllocationDto.toModel(): PaymentAllocation = PaymentAllocation(
    accountId = accountId,
    accountName = accountName,
    accountType = accountType,
    amount = amount,
    bankTransferDetail = bankTransferDetail
)

fun WeighingTransaction.toDto(): WeighingTransactionDto = WeighingTransactionDto(
    id = id,
    transactionDateMillis = transactionDateMillis,
    sellerName = sellerName,
    commodityName = commodityName,
    weights = weights,
    weightCellIndices = weightCellIndices,
    grossWeightKg = grossWeightKg,
    sackCount = sackCount,
    gridCapacity = gridCapacity,
    sackTarePerSackKg = sackTarePerSackKg,
    autoSackDeductionKg = autoSackDeductionKg,
    deductionType = deductionType,
    deductionValue = deductionValue,
    deductionKg = deductionKg,
    netWeightKg = netWeightKg,
    pricePerKg = pricePerKg,
    totalPrice = totalPrice,
    cashPaid = cashPaid,
    bankPaid = bankPaid,
    unpaidAmount = unpaidAmount,
    settledAmount = settledAmount,
    cashAccountId = cashAccountId,
    cashAccountName = cashAccountName,
    bankAccountId = bankAccountId,
    bankAccountName = bankAccountName,
    bankTransferDetail = bankTransferDetail,
    paymentAllocations = paymentAllocations.map { it.toDto() },
    noteOffsets = noteOffsets.map { it.toDto() }
)

fun WeighingTransactionDto.toModel(userId: String): WeighingTransaction = WeighingTransaction(
    id = id,
    userId = userId,
    transactionDateMillis = transactionDateMillis,
    sellerName = sellerName,
    commodityName = commodityName,
    weights = weights,
    weightCellIndices = weightCellIndices,
    grossWeightKg = grossWeightKg,
    sackCount = sackCount,
    gridCapacity = gridCapacity,
    sackTarePerSackKg = sackTarePerSackKg,
    autoSackDeductionKg = autoSackDeductionKg,
    deductionType = deductionType,
    deductionValue = deductionValue,
    deductionKg = deductionKg,
    netWeightKg = netWeightKg,
    pricePerKg = pricePerKg,
    totalPrice = totalPrice,
    cashPaid = cashPaid,
    bankPaid = bankPaid,
    unpaidAmount = unpaidAmount,
    settledAmount = settledAmount,
    cashAccountId = cashAccountId,
    cashAccountName = cashAccountName,
    bankAccountId = bankAccountId,
    bankAccountName = bankAccountName,
    bankTransferDetail = bankTransferDetail,
    paymentAllocations = paymentAllocations.map { it.toModel() },
    noteOffsets = noteOffsets.map { it.toModel() }
)

fun SalesTransaction.toDto(): SalesTransactionDto = SalesTransactionDto(
    id = id,
    saleDateMillis = saleDateMillis,
    buyerName = buyerName,
    commodityName = commodityName,
    stockSoldKg = stockSoldKg,
    actualSoldKg = actualSoldKg,
    varianceKg = varianceKg,
    sellPricePerKg = sellPricePerKg,
    totalRevenue = totalRevenue,
    fifoCostTotal = fifoCostTotal,
    fifoBreakdownSummary = fifoBreakdownSummary,
    profitAmount = profitAmount,
    cashReceived = cashReceived,
    bankReceived = bankReceived,
    unpaidAmount = unpaidAmount,
    settledAmount = settledAmount,
    cashAccountId = cashAccountId,
    cashAccountName = cashAccountName,
    bankAccountId = bankAccountId,
    bankAccountName = bankAccountName,
    bankTransferDetail = bankTransferDetail,
    paymentAllocations = paymentAllocations.map { it.toDto() },
    noteOffsets = noteOffsets.map { it.toDto() },
    weights = weights,
    weightCellIndices = weightCellIndices,
    grossWeightKg = grossWeightKg,
    sackCount = sackCount,
    sackTarePerSackKg = sackTarePerSackKg,
    autoSackDeductionKg = autoSackDeductionKg,
    deductionType = deductionType,
    deductionValue = deductionValue,
    deductionKg = deductionKg
)

fun SalesTransactionDto.toModel(userId: String): SalesTransaction = SalesTransaction(
    id = id,
    userId = userId,
    saleDateMillis = saleDateMillis,
    buyerName = buyerName,
    commodityName = commodityName,
    stockSoldKg = stockSoldKg,
    actualSoldKg = actualSoldKg,
    varianceKg = varianceKg,
    sellPricePerKg = sellPricePerKg,
    totalRevenue = totalRevenue,
    fifoCostTotal = fifoCostTotal,
    fifoBreakdownSummary = fifoBreakdownSummary,
    profitAmount = profitAmount,
    cashReceived = cashReceived,
    bankReceived = bankReceived,
    unpaidAmount = unpaidAmount,
    settledAmount = settledAmount,
    cashAccountId = cashAccountId,
    cashAccountName = cashAccountName,
    bankAccountId = bankAccountId,
    bankAccountName = bankAccountName,
    bankTransferDetail = bankTransferDetail,
    paymentAllocations = paymentAllocations.map { it.toModel() },
    noteOffsets = noteOffsets.map { it.toModel() },
    weights = weights,
    weightCellIndices = weightCellIndices,
    grossWeightKg = grossWeightKg,
    sackCount = sackCount,
    sackTarePerSackKg = sackTarePerSackKg,
    autoSackDeductionKg = autoSackDeductionKg,
    deductionType = deductionType,
    deductionValue = deductionValue,
    deductionKg = deductionKg
)

fun CatalogEntry.toDto(): CatalogEntryDto = CatalogEntryDto(
    id = id,
    entryType = entryType,
    name = name
)

fun CatalogEntryDto.toModel(userId: String): CatalogEntry = CatalogEntry(
    id = id,
    userId = userId,
    entryType = entryType,
    name = name
)

fun CustomerContact.toDto(): CustomerContactDto = CustomerContactDto(
    id = id,
    contactType = contactType,
    storeContactType = storeContactType,
    name = name,
    address = address,
    phone = phone,
    initialReceivable = initialReceivable,
    initialPayable = initialPayable,
    bankName = bankName,
    bankAccountNumber = bankAccountNumber,
    bankAccountHolder = bankAccountHolder,
    extraAddresses = extraAddresses,
    voiceAlias = voiceAlias,
    voiceSignature = voiceSignature
)

fun CustomerContactDto.toModel(userId: String): CustomerContact = CustomerContact(
    id = id,
    userId = userId,
    contactType = contactType,
    storeContactType = storeContactType,
    name = name,
    address = address,
    phone = phone,
    initialReceivable = initialReceivable,
    initialPayable = initialPayable,
    bankName = bankName,
    bankAccountNumber = bankAccountNumber,
    bankAccountHolder = bankAccountHolder,
    extraAddresses = extraAddresses,
    voiceAlias = voiceAlias,
    voiceSignature = voiceSignature
)

fun DebtLedgerEntry.toDto(): DebtLedgerEntryDto = DebtLedgerEntryDto(
    id = id,
    contactType = contactType,
    contactName = contactName,
    entryType = entryType,
    paymentMethod = paymentMethod,
    amount = amount,
    entryDateMillis = entryDateMillis,
    note = note,
    noteAllocations = noteAllocations,
    accountId = accountId,
    accountName = accountName,
    bankTransferDetail = bankTransferDetail,
    sourceModule = sourceModule,
    relatedOrderId = relatedOrderId
)

fun DebtLedgerEntryDto.toModel(userId: String): DebtLedgerEntry = DebtLedgerEntry(
    id = id,
    userId = userId,
    contactType = contactType,
    contactName = contactName,
    entryType = entryType,
    paymentMethod = paymentMethod,
    amount = amount,
    entryDateMillis = entryDateMillis,
    note = note,
    noteAllocations = noteAllocations,
    accountId = accountId,
    accountName = accountName,
    bankTransferDetail = bankTransferDetail,
    sourceModule = sourceModule,
    relatedOrderId = relatedOrderId
)

fun com.example.data.model.WeighingDraftOriginalSnapshot.toDto(): WeighingDraftOriginalSnapshotDto =
    WeighingDraftOriginalSnapshotDto(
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
        deductionType = deductionType,
        deductionValue = deductionValue,
        deductionKg = deductionKg,
        netWeightKg = netWeightKg,
        pricePerKg = pricePerKg,
        totalPrice = totalPrice,
        cashPaid = cashPaid,
        bankPaid = bankPaid,
        unpaidAmount = unpaidAmount,
        settledAmount = settledAmount
    )

fun WeighingDraftOriginalSnapshotDto.toModel(): com.example.data.model.WeighingDraftOriginalSnapshot =
    com.example.data.model.WeighingDraftOriginalSnapshot(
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
        deductionType = deductionType,
        deductionValue = deductionValue,
        deductionKg = deductionKg,
        netWeightKg = netWeightKg,
        pricePerKg = pricePerKg,
        totalPrice = totalPrice,
        cashPaid = cashPaid,
        bankPaid = bankPaid,
        unpaidAmount = unpaidAmount,
        settledAmount = settledAmount
    )

fun WeighingDraft.toDto(): WeighingDraftDto = WeighingDraftDto(
    id = id,
    draftKind = draftKind,
    gridCapacity = gridCapacity,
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
    deductionType = deductionType,
    deductionValue = deductionValue,
    deductionKg = deductionKg,
    netWeightKg = netWeightKg,
    pricePerKg = pricePerKg,
    totalPrice = totalPrice,
    cashPaid = cashPaid,
    bankPaid = bankPaid,
    unpaidAmount = unpaidAmount,
    settledAmount = settledAmount,
    createdByDeviceId = createdByDeviceId,
    createdByDeviceName = createdByDeviceName,
    staffEditCount = staffEditCount,
    editedAtMillis = editedAtMillis,
    editedByDeviceName = editedByDeviceName,
    originalSnapshot = originalSnapshot?.toDto()
)

fun WeighingDraftDto.toModel(userId: String): WeighingDraft = WeighingDraft(
    id = id,
    userId = userId,
    draftKind = draftKind,
    gridCapacity = gridCapacity,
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
    deductionType = deductionType,
    deductionValue = deductionValue,
    deductionKg = deductionKg,
    netWeightKg = netWeightKg,
    pricePerKg = pricePerKg,
    totalPrice = totalPrice,
    cashPaid = cashPaid,
    bankPaid = bankPaid,
    unpaidAmount = unpaidAmount,
    settledAmount = settledAmount,
    createdByDeviceId = createdByDeviceId,
    createdByDeviceName = createdByDeviceName,
    staffEditCount = staffEditCount,
    editedAtMillis = editedAtMillis,
    editedByDeviceName = editedByDeviceName,
    originalSnapshot = originalSnapshot?.toModel()
)

fun ExpenseEntry.toDto(): ExpenseEntryDto = ExpenseEntryDto(
    id = id,
    expenseDateMillis = expenseDateMillis,
    categoryName = categoryName,
    amount = amount,
    paymentMethod = paymentMethod,
    note = note,
    accountId = accountId,
    accountName = accountName,
    nonCashAdjustment = nonCashAdjustment,
    sourceModule = sourceModule,
    linkedAdjustmentId = linkedAdjustmentId
)

fun ExpenseEntryDto.toModel(userId: String): ExpenseEntry = ExpenseEntry(
    id = id,
    userId = userId,
    expenseDateMillis = expenseDateMillis,
    categoryName = categoryName,
    amount = amount,
    paymentMethod = paymentMethod,
    note = note,
    accountId = accountId,
    accountName = accountName,
    nonCashAdjustment = nonCashAdjustment,
    sourceModule = sourceModule,
    linkedAdjustmentId = linkedAdjustmentId
)

fun DeviceAccess.toDto(): DeviceAccessDto = DeviceAccessDto(
    id = id,
    deviceId = deviceId,
    deviceName = deviceName,
    role = role,
    lastActiveMillis = lastActiveMillis
)

fun DeviceAccessDto.toModel(userId: String): DeviceAccess = DeviceAccess(
    id = id,
    userId = userId,
    deviceId = deviceId,
    deviceName = deviceName,
    role = role,
    lastActiveMillis = lastActiveMillis
)

fun CashJournalEntry.toDto(): CashJournalEntryDto = CashJournalEntryDto(
    id = id,
    entryDateMillis = entryDateMillis,
    entryType = entryType,
    account = account,
    amount = amount,
    note = note,
    fromAccountId = fromAccountId,
    fromAccountName = fromAccountName,
    toAccountId = toAccountId,
    toAccountName = toAccountName,
    incomeCategory = incomeCategory
)

fun CashJournalEntryDto.toModel(userId: String): CashJournalEntry = CashJournalEntry(
    id = id,
    userId = userId,
    entryDateMillis = entryDateMillis,
    entryType = entryType,
    account = account,
    amount = amount,
    note = note,
    fromAccountId = fromAccountId,
    fromAccountName = fromAccountName,
    toAccountId = toAccountId,
    toAccountName = toAccountName,
    incomeCategory = incomeCategory
)

fun FinancialAccount.toDto(): FinancialAccountDto = FinancialAccountDto(
    id = id,
    name = name,
    accountType = accountType,
    bankName = bankName,
    accountNumber = accountNumber,
    accountHolderName = accountHolderName,
    initialBalance = initialBalance,
    defaultQuickPay = defaultQuickPay,
    archived = archived,
    linkedStaffId = linkedStaffId,
    linkedStaffName = linkedStaffName,
    sortOrder = sortOrder
)

fun FinancialAccountDto.toModel(userId: String): FinancialAccount = FinancialAccount(
    id = id,
    userId = userId,
    name = name,
    accountType = accountType,
    bankName = bankName,
    accountNumber = accountNumber,
    accountHolderName = accountHolderName,
    initialBalance = initialBalance,
    defaultQuickPay = defaultQuickPay,
    archived = archived,
    linkedStaffId = linkedStaffId,
    linkedStaffName = linkedStaffName,
    sortOrder = sortOrder
)

fun NonOperationalEntry.toDto(): NonOperationalEntryDto = NonOperationalEntryDto(
    id = id,
    entryDateMillis = entryDateMillis,
    entryType = entryType,
    title = title,
    assetCategory = assetCategory,
    fundingSource = fundingSource,
    accountId = accountId,
    accountName = accountName,
    amount = amount,
    note = note
)

fun NonOperationalEntryDto.toModel(userId: String): NonOperationalEntry = NonOperationalEntry(
    id = id,
    userId = userId,
    entryDateMillis = entryDateMillis,
    entryType = entryType,
    title = title,
    assetCategory = assetCategory,
    fundingSource = fundingSource,
    accountId = accountId,
    accountName = accountName,
    amount = amount,
    note = note
)

fun WeighingRecord.toDto(): WeighingRecordDto = WeighingRecordDto(
    id = id,
    recordDateMillis = recordDateMillis,
    gridCapacity = gridCapacity,
    partyName = partyName,
    commodityName = commodityName,
    weights = weights,
    weightCellIndices = weightCellIndices,
    grossWeightKg = grossWeightKg,
    sackCount = sackCount,
    sackTarePerSackKg = sackTarePerSackKg,
    autoSackDeductionKg = autoSackDeductionKg,
    moistureDeductionKg = moistureDeductionKg,
    dirtDeductionKg = dirtDeductionKg,
    netWeightKg = netWeightKg,
    note = note,
    sourceDeviceName = sourceDeviceName
)

fun WeighingRecordDto.toModel(userId: String): WeighingRecord = WeighingRecord(
    id = id,
    userId = userId,
    recordDateMillis = recordDateMillis,
    gridCapacity = gridCapacity,
    partyName = partyName,
    commodityName = commodityName,
    weights = weights,
    weightCellIndices = weightCellIndices,
    grossWeightKg = grossWeightKg,
    sackCount = sackCount,
    sackTarePerSackKg = sackTarePerSackKg,
    autoSackDeductionKg = autoSackDeductionKg,
    moistureDeductionKg = moistureDeductionKg,
    dirtDeductionKg = dirtDeductionKg,
    netWeightKg = netWeightKg,
    note = note,
    sourceDeviceName = sourceDeviceName
)

fun StoreProduct.toDto(): StoreProductDto = StoreProductDto(
    id = id,
    name = name,
    unit = unit,
    stockQty = stockQty,
    openingStockQty = openingStockQty,
    openingUnitCost = openingUnitCost,
    openingStockDateMillis = openingStockDateMillis,
    referenceBuyPrice = referenceBuyPrice,
    referenceSellPrice = referenceSellPrice,
    hasPhoto = hasPhoto || photoBase64.isNotBlank(),
    archived = archived
)

fun StoreProductDto.toModel(userId: String): StoreProduct = StoreProduct(
    id = id,
    userId = userId,
    name = name,
    unit = unit,
    stockQty = stockQty,
    openingStockQty = openingStockQty,
    openingUnitCost = openingUnitCost,
    openingStockDateMillis = openingStockDateMillis,
    referenceBuyPrice = referenceBuyPrice,
    referenceSellPrice = referenceSellPrice,
    photoBase64 = "",
    hasPhoto = hasPhoto,
    archived = archived
)

fun StorePurchase.toDto(): StorePurchaseDto = StorePurchaseDto(
    id = id,
    purchaseDateMillis = purchaseDateMillis,
    voucherNumber = voucherNumber,
    supplierName = supplierName,
    items = items.map {
        StorePurchaseItemDto(it.productId, it.productName, it.unit, it.qty, it.buyPrice, it.subtotal)
    },
    totalAmount = totalAmount,
    cashPaid = cashPaid,
    bankPaid = bankPaid,
    unpaidAmount = unpaidAmount,
    settledAmount = settledAmount,
    noteOffsets = noteOffsets.map { it.toDto() },
    cashAccountId = cashAccountId,
    cashAccountName = cashAccountName,
    bankAccountId = bankAccountId,
    bankAccountName = bankAccountName,
    bankTransferDetail = bankTransferDetail,
    paymentAllocations = paymentAllocations.map { it.toDto() },
    note = note
)

fun StorePurchaseDto.toModel(userId: String): StorePurchase = StorePurchase(
    id = id,
    userId = userId,
    voucherNumber = voucherNumber,
    purchaseDateMillis = purchaseDateMillis,
    supplierName = supplierName,
    items = items.map {
        StorePurchaseItem(it.productId, it.productName, it.unit, it.qty, it.buyPrice, it.subtotal)
    },
    totalAmount = totalAmount,
    cashPaid = cashPaid,
    bankPaid = bankPaid,
    unpaidAmount = unpaidAmount,
    settledAmount = settledAmount,
    cashAccountId = cashAccountId,
    cashAccountName = cashAccountName,
    bankAccountId = bankAccountId,
    bankAccountName = bankAccountName,
    bankTransferDetail = bankTransferDetail,
    paymentAllocations = paymentAllocations.map { it.toModel() },
    noteOffsets = noteOffsets.map { it.toModel() },
    note = note
)

fun StoreSale.toDto(): StoreSaleDto = StoreSaleDto(
    id = id,
    saleDateMillis = saleDateMillis,
    orderNumber = orderNumber,
    customerName = customerName,
    customerAddress = customerAddress,
    customerPhone = customerPhone,
    quickCashSale = quickCashSale,
    items = items.map {
        StoreSaleItemDto(it.productId, it.productName, it.unit, it.qty, it.unitPrice, it.buyPrice, it.subtotal)
    },
    subtotalBeforeRounding = subtotalBeforeRounding,
    roundingAdjustment = roundingAdjustment,
    totalAmount = totalAmount,
    cashReceived = cashReceived,
    bankReceived = bankReceived,
    cashTendered = cashTendered,
    cashChange = cashChange,
    unpaidAmount = unpaidAmount,
    settledAmount = settledAmount,
    noteOffsets = noteOffsets.map { it.toDto() },
    fifoCostTotal = fifoCostTotal,
    approvalStatus = approvalStatus,
    createdByUid = createdByUid,
    createdByName = createdByName,
    cashAccountId = cashAccountId,
    cashAccountName = cashAccountName,
    bankAccountId = bankAccountId,
    bankAccountName = bankAccountName,
    bankTransferDetail = bankTransferDetail,
    paymentAllocations = paymentAllocations.map { it.toDto() },
    note = note,
    deferredDelivery = deferredDelivery,
    documentationPhotoFileName = documentationPhotoFileName,
    documentationPhotoDriveFileId = documentationPhotoDriveFileId
)

fun StoreSaleDto.toModel(userId: String): StoreSale = StoreSale(
    id = id,
    userId = userId,
    saleDateMillis = saleDateMillis,
    orderNumber = orderNumber,
    customerName = customerName,
    customerAddress = customerAddress,
    customerPhone = customerPhone,
    quickCashSale = quickCashSale,
    items = items.map {
        StoreSaleItem(it.productId, it.productName, it.unit, it.qty, it.unitPrice, it.buyPrice, it.subtotal)
    },
    subtotalBeforeRounding = subtotalBeforeRounding,
    roundingAdjustment = roundingAdjustment,
    totalAmount = totalAmount,
    fifoCostTotal = fifoCostTotal,
    cashReceived = cashReceived,
    bankReceived = bankReceived,
    unpaidAmount = unpaidAmount,
    settledAmount = settledAmount,
    cashTendered = cashTendered,
    cashChange = cashChange,
    approvalStatus = approvalStatus,
    createdByUid = createdByUid,
    createdByName = createdByName,
    cashAccountId = cashAccountId,
    cashAccountName = cashAccountName,
    bankAccountId = bankAccountId,
    bankAccountName = bankAccountName,
    bankTransferDetail = bankTransferDetail,
    paymentAllocations = paymentAllocations.map { it.toModel() },
    noteOffsets = noteOffsets.map { it.toModel() },
    deferredDelivery = deferredDelivery,
    documentationPhotoFileName = documentationPhotoFileName,
    documentationPhotoDriveFileId = documentationPhotoDriveFileId,
    note = note
)

fun DeliveryNote.toDto(): DeliveryNoteDto = DeliveryNoteDto(
    id = id,
    deliveryNumber = deliveryNumber,
    saleId = saleId,
    deliveryDateMillis = deliveryDateMillis,
    customerName = customerName,
    recipientName = recipientName,
    destinationAddress = destinationAddress,
    recipientPhone = recipientPhone,
    items = items.map {
        DeliveryNoteItemDto(it.productId, it.productName, it.unit, it.orderedQty, it.deliveredQty)
    },
    partialDelivery = partialDelivery,
    deferredDeliveryOrder = deferredDeliveryOrder,
    documentationPhotoFileName = documentationPhotoFileName,
    documentationPhotoDriveFileId = documentationPhotoDriveFileId,
    createdByName = createdByName,
    note = note,
    printCount = printCount.toLong(),
    lastPrintedAtMillis = lastPrintedAtMillis,
    forwardedDeductionNote = forwardedDeductionNote
)

fun DeliveryNoteDto.toModel(userId: String): DeliveryNote = DeliveryNote(
    id = id,
    userId = userId,
    deliveryNumber = deliveryNumber,
    saleId = saleId,
    deliveryDateMillis = deliveryDateMillis,
    customerName = customerName,
    recipientName = recipientName,
    destinationAddress = destinationAddress,
    recipientPhone = recipientPhone,
    items = items.map {
        DeliveryNoteItem(it.productId, it.productName, it.unit, it.orderedQty, it.deliveredQty)
    },
    partialDelivery = partialDelivery,
    deferredDeliveryOrder = deferredDeliveryOrder,
    documentationPhotoFileName = documentationPhotoFileName,
    documentationPhotoDriveFileId = documentationPhotoDriveFileId,
    createdByName = createdByName,
    note = note,
    printCount = printCount.toInt(),
    lastPrintedAtMillis = lastPrintedAtMillis,
    forwardedDeductionNote = forwardedDeductionNote
)

fun StoreStockAdjustment.toDto(): StoreStockAdjustmentDto = StoreStockAdjustmentDto(
    id = id,
    adjustmentDateMillis = adjustmentDateMillis,
    voucherNumber = voucherNumber,
    adjustmentType = adjustmentType,
    sourceProductId = sourceProductId,
    sourceProductName = sourceProductName,
    sourceUnit = sourceUnit,
    sourceQty = sourceQty,
    sourceFifoUnitCost = sourceFifoUnitCost,
    totalFifoCost = totalFifoCost,
    targetProductId = targetProductId,
    targetProductName = targetProductName,
    targetUnit = targetUnit,
    targetQty = targetQty,
    targetDerivedUnitCost = targetDerivedUnitCost,
    linkedExpenseId = linkedExpenseId,
    reason = reason
)

fun StoreStockAdjustmentDto.toModel(userId: String): StoreStockAdjustment = StoreStockAdjustment(
    id = id,
    userId = userId,
    adjustmentDateMillis = adjustmentDateMillis,
    voucherNumber = voucherNumber,
    adjustmentType = adjustmentType,
    sourceProductId = sourceProductId,
    sourceProductName = sourceProductName,
    sourceUnit = sourceUnit,
    sourceQty = sourceQty,
    sourceFifoUnitCost = sourceFifoUnitCost,
    totalFifoCost = totalFifoCost,
    targetProductId = targetProductId,
    targetProductName = targetProductName,
    targetUnit = targetUnit,
    targetQty = targetQty,
    targetDerivedUnitCost = targetDerivedUnitCost,
    linkedExpenseId = linkedExpenseId,
    reason = reason
)
