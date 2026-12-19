package com.example.data.local

import android.content.Context
import com.example.data.model.BusinessProfile
import com.example.data.model.CashJournalEntry
import com.example.data.model.CatalogEntry
import com.example.data.model.CommodityConfig
import com.example.data.model.CustomerContact
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.DeliveryNote
import com.example.data.model.DeviceAccess
import com.example.data.model.ExpenseEntry
import com.example.data.model.FinancialAccount
import com.example.data.model.NonOperationalEntry
import com.example.data.model.SalesTransaction
import com.example.data.model.StoreProduct
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.StoreStockAdjustment
import com.example.data.model.SyncedCashJournalEntry
import com.example.data.model.SyncedExpenseEntry
import com.example.data.model.SyncedSale
import com.example.data.model.SyncedTransaction
import com.example.data.model.SyncedWeighingRecord
import com.example.data.model.WeighingDraft
import com.example.data.model.WeighingRecord
import com.example.data.model.WeighingTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

data class LocalStorageStats(
    val transactionsCount: Int = 0,
    val salesCount: Int = 0,
    val expensesCount: Int = 0,
    val cashJournalsCount: Int = 0,
    val contactsCount: Int = 0,
    val debtEntriesCount: Int = 0,
    val draftsCount: Int = 0,
    val commoditiesCount: Int = 0,
    val totalRecords: Int = 0,
    val databaseSizeBytes: Long = 0L,
    val lastMirrorMillis: Long = 0L
)

class LocalMirrorRepository(
    context: Context,
    daoProvider: () -> LocalRecordDao = {
        LocalNotaDatabase.getInstance(context.applicationContext).localRecordDao()
    }
) {
    private val appContext = context.applicationContext
    private val dao: LocalRecordDao by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { daoProvider() }

    fun observeStorageStats(userId: String): Flow<LocalStorageStats> = flow {
        emitAll(
            combine(
                dao.observeCollectionCounts(userId),
                dao.observeLastUpdatedMillis(userId)
            ) { rows, lastUpdated ->
                val map = rows.associate { it.collectionType to it.itemCount }
                val tx = map[LocalCollectionType.TRANSACTIONS] ?: 0
                val sales = map[LocalCollectionType.SALES] ?: 0
                val expenses = map[LocalCollectionType.EXPENSES] ?: 0
                val cashJournals = map[LocalCollectionType.CASH_JOURNALS] ?: 0
                val contacts = map[LocalCollectionType.CONTACTS] ?: 0
                val debts = map[LocalCollectionType.DEBT_ENTRIES] ?: 0
                val drafts = map[LocalCollectionType.WEIGHING_DRAFTS] ?: 0
                val commodities = map[LocalCollectionType.COMMODITIES] ?: 0
                val storeCount = (map[LocalCollectionType.STORE_PRODUCTS] ?: 0) +
                    (map[LocalCollectionType.STORE_PURCHASES] ?: 0) +
                    (map[LocalCollectionType.STORE_SALES] ?: 0) +
                    (map[LocalCollectionType.DELIVERY_NOTES] ?: 0) +
                    (map[LocalCollectionType.STORE_STOCK_ADJUSTMENTS] ?: 0)
                val extraCount = (map[LocalCollectionType.FINANCIAL_ACCOUNTS] ?: 0) +
                    (map[LocalCollectionType.NON_OPERATIONAL] ?: 0) +
                    (map[LocalCollectionType.WEIGHING_RECORDS] ?: 0)
                val dbFile: File = appContext.getDatabasePath(LocalNotaDatabase.DATABASE_NAME)
                val walFile = File(dbFile.path + "-wal")
                val sizeBytes = (if (dbFile.exists()) dbFile.length() else 0L) +
                    (if (walFile.exists()) walFile.length() else 0L)

                LocalStorageStats(
                    transactionsCount = tx,
                    salesCount = sales,
                    expensesCount = expenses,
                    cashJournalsCount = cashJournals,
                    contactsCount = contacts,
                    debtEntriesCount = debts,
                    draftsCount = drafts,
                    commoditiesCount = commodities,
                    totalRecords = tx + sales + expenses + cashJournals + contacts + debts + drafts + commodities + storeCount + extraCount,
                    databaseSizeBytes = sizeBytes,
                    lastMirrorMillis = lastUpdated ?: 0L
                )
            }
        )
    }.flowOn(Dispatchers.IO)

    // ==================== REACTIVE ROOM-FIRST OBSERVERS ====================

    fun observeTransactions(userId: String): Flow<List<SyncedTransaction>> =
        dao.observeByCollection(userId, LocalCollectionType.TRANSACTIONS)
            .map { rows ->
                rows.mapNotNull { row ->
                    val model = runCatching {
                        BackupJsonCodec.transactionAdapter.fromJson(row.payloadJson)?.toModel(userId)
                    }.getOrNull() ?: return@mapNotNull null
                    SyncedTransaction(transaction = model, pendingSync = row.pendingSync)
                }.sortedByDescending { it.transaction.transactionDateMillis }
            }
            .flowOn(Dispatchers.IO)

    fun observeSales(userId: String): Flow<List<SyncedSale>> =
        dao.observeByCollection(userId, LocalCollectionType.SALES)
            .map { rows ->
                rows.mapNotNull { row ->
                    val model = runCatching {
                        BackupJsonCodec.saleAdapter.fromJson(row.payloadJson)?.toModel(userId)
                    }.getOrNull() ?: return@mapNotNull null
                    SyncedSale(sale = model, pendingSync = row.pendingSync)
                }.sortedByDescending { it.sale.saleDateMillis }
            }
            .flowOn(Dispatchers.IO)

    fun observeExpenses(userId: String): Flow<List<SyncedExpenseEntry>> =
        dao.observeByCollection(userId, LocalCollectionType.EXPENSES)
            .map { rows ->
                rows.mapNotNull { row ->
                    val model = runCatching {
                        BackupJsonCodec.expenseAdapter.fromJson(row.payloadJson)?.toModel(userId)
                    }.getOrNull() ?: return@mapNotNull null
                    SyncedExpenseEntry(expense = model, pendingSync = row.pendingSync)
                }.sortedByDescending { it.expense.expenseDateMillis }
            }
            .flowOn(Dispatchers.IO)

    fun observeCashJournals(userId: String): Flow<List<SyncedCashJournalEntry>> =
        dao.observeByCollection(userId, LocalCollectionType.CASH_JOURNALS)
            .map { rows ->
                rows.mapNotNull { row ->
                    val model = runCatching {
                        BackupJsonCodec.cashJournalAdapter.fromJson(row.payloadJson)?.toModel(userId)
                    }.getOrNull() ?: return@mapNotNull null
                    SyncedCashJournalEntry(entry = model, pendingSync = row.pendingSync)
                }.sortedByDescending { it.entry.entryDateMillis }
            }
            .flowOn(Dispatchers.IO)

    fun observeWeighingRecords(userId: String): Flow<List<SyncedWeighingRecord>> =
        dao.observeByCollection(userId, LocalCollectionType.WEIGHING_RECORDS)
            .map { rows ->
                rows.mapNotNull { row ->
                    val model = runCatching {
                        BackupJsonCodec.weighingRecordAdapter.fromJson(row.payloadJson)?.toModel(userId)
                    }.getOrNull() ?: return@mapNotNull null
                    SyncedWeighingRecord(record = model, pendingSync = row.pendingSync)
                }.sortedByDescending { it.record.recordDateMillis }
            }
            .flowOn(Dispatchers.IO)

    fun observeCommodities(userId: String): Flow<List<CommodityConfig>> =
        dao.observeByCollection(userId, LocalCollectionType.COMMODITIES)
            .map { rows ->
                rows.mapNotNull { row ->
                    runCatching {
                        BackupJsonCodec.commodityAdapter.fromJson(row.payloadJson)?.toModel(userId)
                    }.getOrNull()
                }.sortedBy { it.name.lowercase() }
            }
            .flowOn(Dispatchers.IO)

    fun observeCatalog(userId: String): Flow<List<CatalogEntry>> =
        dao.observeByCollection(userId, LocalCollectionType.CATALOG)
            .map { rows ->
                rows.mapNotNull { row ->
                    runCatching {
                        BackupJsonCodec.catalogAdapter.fromJson(row.payloadJson)?.toModel(userId)
                    }.getOrNull()
                }
            }
            .flowOn(Dispatchers.IO)

    fun observeContacts(userId: String): Flow<List<CustomerContact>> =
        dao.observeByCollection(userId, LocalCollectionType.CONTACTS)
            .map { rows ->
                rows.mapNotNull { row ->
                    runCatching {
                        BackupJsonCodec.contactAdapter.fromJson(row.payloadJson)?.toModel(userId)
                    }.getOrNull()
                }.sortedBy { it.name.lowercase() }
            }
            .flowOn(Dispatchers.IO)

    fun observeDebtEntries(userId: String): Flow<List<DebtLedgerEntry>> =
        dao.observeByCollection(userId, LocalCollectionType.DEBT_ENTRIES)
            .map { rows ->
                rows.mapNotNull { row ->
                    runCatching {
                        BackupJsonCodec.debtAdapter.fromJson(row.payloadJson)?.toModel(userId)
                    }.getOrNull()
                }.sortedByDescending { it.entryDateMillis }
            }
            .flowOn(Dispatchers.IO)

    fun observeFinancialAccounts(userId: String): Flow<List<FinancialAccount>> =
        dao.observeByCollection(userId, LocalCollectionType.FINANCIAL_ACCOUNTS)
            .map { rows ->
                rows.mapNotNull { row ->
                    runCatching {
                        BackupJsonCodec.financialAccountAdapter.fromJson(row.payloadJson)?.toModel(userId)
                    }.getOrNull()
                }.sortedWith(compareBy<FinancialAccount> { it.sortOrder }.thenBy { it.name.lowercase() })
            }
            .flowOn(Dispatchers.IO)

    fun observeNonOperationalEntries(userId: String): Flow<List<NonOperationalEntry>> =
        dao.observeByCollection(userId, LocalCollectionType.NON_OPERATIONAL)
            .map { rows ->
                rows.mapNotNull { row ->
                    runCatching {
                        BackupJsonCodec.nonOperationalAdapter.fromJson(row.payloadJson)?.toModel(userId)
                    }.getOrNull()
                }.sortedByDescending { it.entryDateMillis }
            }
            .flowOn(Dispatchers.IO)

    fun observeStoreProducts(ownerUid: String): Flow<List<StoreProduct>> =
        dao.observeByCollection(ownerUid, LocalCollectionType.STORE_PRODUCTS)
            .map { rows ->
                rows.mapNotNull { row ->
                    runCatching {
                        BackupJsonCodec.storeProductAdapter.fromJson(row.payloadJson)?.toModel(ownerUid)
                    }.getOrNull()
                }.filterNot { it.archived }.sortedBy { it.name.lowercase() }
            }
            .flowOn(Dispatchers.IO)

    fun observeStorePurchases(ownerUid: String): Flow<List<StorePurchase>> =
        dao.observeByCollection(ownerUid, LocalCollectionType.STORE_PURCHASES)
            .map { rows ->
                rows.mapNotNull { row ->
                    runCatching {
                        BackupJsonCodec.storePurchaseAdapter.fromJson(row.payloadJson)?.toModel(ownerUid)
                    }.getOrNull()
                }.sortedByDescending { it.purchaseDateMillis }
            }
            .flowOn(Dispatchers.IO)

    fun observeStoreSales(ownerUid: String): Flow<List<StoreSale>> =
        dao.observeByCollection(ownerUid, LocalCollectionType.STORE_SALES)
            .map { rows ->
                rows.mapNotNull { row ->
                    runCatching {
                        BackupJsonCodec.storeSaleAdapter.fromJson(row.payloadJson)?.toModel(ownerUid)
                    }.getOrNull()
                }.sortedByDescending { it.saleDateMillis }
            }
            .flowOn(Dispatchers.IO)

    fun observeDeliveryNotes(ownerUid: String): Flow<List<DeliveryNote>> =
        dao.observeByCollection(ownerUid, LocalCollectionType.DELIVERY_NOTES)
            .map { rows ->
                rows.mapNotNull { row ->
                    runCatching {
                        BackupJsonCodec.deliveryNoteAdapter.fromJson(row.payloadJson)?.toModel(ownerUid)
                    }.getOrNull()
                }.sortedByDescending { it.deliveryDateMillis }
            }
            .flowOn(Dispatchers.IO)

    fun observeStoreStockAdjustments(ownerUid: String): Flow<List<StoreStockAdjustment>> =
        dao.observeByCollection(ownerUid, LocalCollectionType.STORE_STOCK_ADJUSTMENTS)
            .map { rows ->
                rows.mapNotNull { row ->
                    runCatching {
                        BackupJsonCodec.storeAdjustmentAdapter.fromJson(row.payloadJson)?.toModel(ownerUid)
                    }.getOrNull()
                }.sortedByDescending { it.adjustmentDateMillis }
            }
            .flowOn(Dispatchers.IO)

    // ==================== INCREMENTAL DELTA UPSERTS & DELETES ====================

    suspend fun hasAnyDataRecords(userId: String): Boolean = withContext(Dispatchers.IO) {
        if (userId.isBlank()) return@withContext false
        dao.countDataRecordsForUser(userId) > 0
    }

    suspend fun deleteRecord(userId: String, localCollectionType: String, recordId: String) =
        withContext(Dispatchers.IO) {
            if (userId.isBlank() || localCollectionType.isBlank() || recordId.isBlank()) return@withContext
            dao.deleteById(userId, localCollectionType, recordId)
        }

    suspend fun deleteRecords(userId: String, localCollectionType: String, recordIds: List<String>) =
        withContext(Dispatchers.IO) {
            if (userId.isBlank() || localCollectionType.isBlank() || recordIds.isEmpty()) return@withContext
            recordIds.distinct().chunked(400).forEach { chunk ->
                dao.deleteByIds(userId, localCollectionType, chunk)
            }
        }

    suspend fun markRecordSynced(userId: String, localCollectionType: String, recordId: String) =
        withContext(Dispatchers.IO) {
            if (userId.isBlank() || localCollectionType.isBlank() || recordId.isBlank()) return@withContext
            dao.markSynced(userId, localCollectionType, recordId)
        }

    suspend fun upsertTransactions(
        userId: String,
        items: List<WeighingTransaction>,
        pendingSync: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        dao.upsertAll(
            items.mapNotNull { item ->
                val rid = item.id.ifBlank { return@mapNotNull null }
                LocalRecordEntity(
                    userId = userId,
                    collectionType = LocalCollectionType.TRANSACTIONS,
                    recordId = rid,
                    payloadJson = BackupJsonCodec.transactionAdapter.toJson(item.toDto()),
                    sortTimestamp = item.transactionDateMillis,
                    updatedAtMillis = now,
                    pendingSync = pendingSync
                )
            }
        )
    }

    suspend fun upsertSales(
        userId: String,
        items: List<SalesTransaction>,
        pendingSync: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        dao.upsertAll(
            items.mapNotNull { item ->
                val rid = item.id.ifBlank { return@mapNotNull null }
                LocalRecordEntity(
                    userId = userId,
                    collectionType = LocalCollectionType.SALES,
                    recordId = rid,
                    payloadJson = BackupJsonCodec.saleAdapter.toJson(item.toDto()),
                    sortTimestamp = item.saleDateMillis,
                    updatedAtMillis = now,
                    pendingSync = pendingSync
                )
            }
        )
    }

    suspend fun upsertExpenses(
        userId: String,
        items: List<ExpenseEntry>,
        pendingSync: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        dao.upsertAll(
            items.mapNotNull { item ->
                val rid = item.id.ifBlank { return@mapNotNull null }
                LocalRecordEntity(
                    userId = userId,
                    collectionType = LocalCollectionType.EXPENSES,
                    recordId = rid,
                    payloadJson = BackupJsonCodec.expenseAdapter.toJson(item.toDto()),
                    sortTimestamp = item.expenseDateMillis,
                    updatedAtMillis = now,
                    pendingSync = pendingSync
                )
            }
        )
    }

    suspend fun upsertCashJournals(
        userId: String,
        items: List<CashJournalEntry>,
        pendingSync: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        dao.upsertAll(
            items.mapNotNull { item ->
                val rid = item.id.ifBlank { return@mapNotNull null }
                LocalRecordEntity(
                    userId = userId,
                    collectionType = LocalCollectionType.CASH_JOURNALS,
                    recordId = rid,
                    payloadJson = BackupJsonCodec.cashJournalAdapter.toJson(item.toDto()),
                    sortTimestamp = item.entryDateMillis,
                    updatedAtMillis = now,
                    pendingSync = pendingSync
                )
            }
        )
    }

    suspend fun upsertWeighingRecords(
        userId: String,
        items: List<WeighingRecord>,
        pendingSync: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        dao.upsertAll(
            items.mapNotNull { item ->
                val rid = item.id.ifBlank { return@mapNotNull null }
                LocalRecordEntity(
                    userId = userId,
                    collectionType = LocalCollectionType.WEIGHING_RECORDS,
                    recordId = rid,
                    payloadJson = BackupJsonCodec.weighingRecordAdapter.toJson(item.toDto()),
                    sortTimestamp = item.recordDateMillis,
                    updatedAtMillis = now,
                    pendingSync = pendingSync
                )
            }
        )
    }

    suspend fun upsertCommodities(
        userId: String,
        items: List<CommodityConfig>,
        pendingSync: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        dao.upsertAll(
            items.mapIndexedNotNull { idx, item ->
                val rid = item.id.ifBlank { return@mapIndexedNotNull null }
                LocalRecordEntity(
                    userId = userId,
                    collectionType = LocalCollectionType.COMMODITIES,
                    recordId = rid,
                    payloadJson = BackupJsonCodec.commodityAdapter.toJson(item.toDto()),
                    sortTimestamp = now - idx,
                    updatedAtMillis = now,
                    pendingSync = pendingSync
                )
            }
        )
    }

    suspend fun upsertCatalog(
        userId: String,
        items: List<CatalogEntry>,
        pendingSync: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        dao.upsertAll(
            items.mapIndexedNotNull { idx, item ->
                val rid = item.id.ifBlank { return@mapIndexedNotNull null }
                LocalRecordEntity(
                    userId = userId,
                    collectionType = LocalCollectionType.CATALOG,
                    recordId = rid,
                    payloadJson = BackupJsonCodec.catalogAdapter.toJson(item.toDto()),
                    sortTimestamp = now - idx,
                    updatedAtMillis = now,
                    pendingSync = pendingSync
                )
            }
        )
    }

    suspend fun upsertContacts(
        userId: String,
        items: List<CustomerContact>,
        pendingSync: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        dao.upsertAll(
            items.mapIndexedNotNull { idx, item ->
                val rid = item.id.ifBlank { return@mapIndexedNotNull null }
                LocalRecordEntity(
                    userId = userId,
                    collectionType = LocalCollectionType.CONTACTS,
                    recordId = rid,
                    payloadJson = BackupJsonCodec.contactAdapter.toJson(item.toDto()),
                    sortTimestamp = now - idx,
                    updatedAtMillis = now,
                    pendingSync = pendingSync
                )
            }
        )
    }

    suspend fun upsertDebtEntries(
        userId: String,
        items: List<DebtLedgerEntry>,
        pendingSync: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        dao.upsertAll(
            items.mapNotNull { item ->
                val rid = item.id.ifBlank { return@mapNotNull null }
                LocalRecordEntity(
                    userId = userId,
                    collectionType = LocalCollectionType.DEBT_ENTRIES,
                    recordId = rid,
                    payloadJson = BackupJsonCodec.debtAdapter.toJson(item.toDto()),
                    sortTimestamp = item.entryDateMillis,
                    updatedAtMillis = now,
                    pendingSync = pendingSync
                )
            }
        )
    }

    suspend fun upsertFinancialAccounts(
        userId: String,
        items: List<FinancialAccount>,
        pendingSync: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        dao.upsertAll(
            items.mapNotNull { item ->
                val rid = item.id.ifBlank { return@mapNotNull null }
                LocalRecordEntity(
                    userId = userId,
                    collectionType = LocalCollectionType.FINANCIAL_ACCOUNTS,
                    recordId = rid,
                    payloadJson = BackupJsonCodec.financialAccountAdapter.toJson(item.toDto()),
                    sortTimestamp = item.sortOrder,
                    updatedAtMillis = now,
                    pendingSync = pendingSync
                )
            }
        )
    }

    suspend fun upsertNonOperationalEntries(
        userId: String,
        items: List<NonOperationalEntry>,
        pendingSync: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        dao.upsertAll(
            items.mapNotNull { item ->
                val rid = item.id.ifBlank { return@mapNotNull null }
                LocalRecordEntity(
                    userId = userId,
                    collectionType = LocalCollectionType.NON_OPERATIONAL,
                    recordId = rid,
                    payloadJson = BackupJsonCodec.nonOperationalAdapter.toJson(item.toDto()),
                    sortTimestamp = item.entryDateMillis,
                    updatedAtMillis = now,
                    pendingSync = pendingSync
                )
            }
        )
    }

    suspend fun upsertStoreProducts(
        ownerUid: String,
        items: List<StoreProduct>,
        pendingSync: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        dao.upsertAll(
            items.mapIndexedNotNull { idx, item ->
                val rid = item.id.ifBlank { return@mapIndexedNotNull null }
                LocalRecordEntity(
                    userId = ownerUid,
                    collectionType = LocalCollectionType.STORE_PRODUCTS,
                    recordId = rid,
                    payloadJson = BackupJsonCodec.storeProductAdapter.toJson(item.toDto()),
                    sortTimestamp = now - idx,
                    updatedAtMillis = now,
                    pendingSync = pendingSync
                )
            }
        )
    }

    suspend fun upsertStorePurchases(
        ownerUid: String,
        items: List<StorePurchase>,
        pendingSync: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        dao.upsertAll(
            items.mapNotNull { item ->
                val rid = item.id.ifBlank { return@mapNotNull null }
                LocalRecordEntity(
                    userId = ownerUid,
                    collectionType = LocalCollectionType.STORE_PURCHASES,
                    recordId = rid,
                    payloadJson = BackupJsonCodec.storePurchaseAdapter.toJson(item.toDto()),
                    sortTimestamp = item.purchaseDateMillis,
                    updatedAtMillis = now,
                    pendingSync = pendingSync
                )
            }
        )
    }

    suspend fun upsertStoreSales(
        ownerUid: String,
        items: List<StoreSale>,
        pendingSync: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        dao.upsertAll(
            items.mapNotNull { item ->
                val rid = item.id.ifBlank { return@mapNotNull null }
                LocalRecordEntity(
                    userId = ownerUid,
                    collectionType = LocalCollectionType.STORE_SALES,
                    recordId = rid,
                    payloadJson = BackupJsonCodec.storeSaleAdapter.toJson(item.toDto()),
                    sortTimestamp = item.saleDateMillis,
                    updatedAtMillis = now,
                    pendingSync = pendingSync
                )
            }
        )
    }

    suspend fun upsertDeliveryNotes(
        ownerUid: String,
        items: List<DeliveryNote>,
        pendingSync: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        dao.upsertAll(
            items.mapNotNull { item ->
                val rid = item.id.ifBlank { return@mapNotNull null }
                LocalRecordEntity(
                    userId = ownerUid,
                    collectionType = LocalCollectionType.DELIVERY_NOTES,
                    recordId = rid,
                    payloadJson = BackupJsonCodec.deliveryNoteAdapter.toJson(item.toDto()),
                    sortTimestamp = item.deliveryDateMillis,
                    updatedAtMillis = now,
                    pendingSync = pendingSync
                )
            }
        )
    }

    suspend fun upsertStoreStockAdjustments(
        ownerUid: String,
        items: List<StoreStockAdjustment>,
        pendingSync: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        dao.upsertAll(
            items.mapNotNull { item ->
                val rid = item.id.ifBlank { return@mapNotNull null }
                LocalRecordEntity(
                    userId = ownerUid,
                    collectionType = LocalCollectionType.STORE_STOCK_ADJUSTMENTS,
                    recordId = rid,
                    payloadJson = BackupJsonCodec.storeAdjustmentAdapter.toJson(item.toDto()),
                    sortTimestamp = item.adjustmentDateMillis,
                    updatedAtMillis = now,
                    pendingSync = pendingSync
                )
            }
        )
    }

    suspend fun mirrorBusinessProfile(userId: String, profile: BusinessProfile) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val json = BackupJsonCodec.profileAdapter.toJson(profile.toDto())
        dao.upsertOne(
            LocalRecordEntity(
                userId = userId,
                collectionType = LocalCollectionType.BUSINESS_PROFILE,
                recordId = userId,
                payloadJson = json,
                sortTimestamp = now,
                updatedAtMillis = now
            )
        )
    }

    suspend fun loadMirroredBusinessProfile(userId: String): BusinessProfile? = withContext(Dispatchers.IO) {
        val row = dao.getByCollection(userId, LocalCollectionType.BUSINESS_PROFILE).firstOrNull()
            ?: return@withContext null
        runCatching {
            BackupJsonCodec.profileAdapter.fromJson(row.payloadJson)?.toModel(userId)
        }.getOrNull()
    }

    suspend fun mirrorCommodities(userId: String, items: List<CommodityConfig>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val entities = items.mapIndexed { idx, item ->
            LocalRecordEntity(
                userId = userId,
                collectionType = LocalCollectionType.COMMODITIES,
                recordId = item.id.ifBlank { "commodity_$idx" },
                payloadJson = BackupJsonCodec.commodityAdapter.toJson(item.toDto()),
                sortTimestamp = now - idx,
                updatedAtMillis = now
            )
        }
        dao.replaceCollection(userId, LocalCollectionType.COMMODITIES, entities)
    }

    suspend fun mirrorCatalog(userId: String, items: List<CatalogEntry>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val entities = items.mapIndexed { idx, item ->
            LocalRecordEntity(
                userId = userId,
                collectionType = LocalCollectionType.CATALOG,
                recordId = item.id.ifBlank { "cat_$idx" },
                payloadJson = BackupJsonCodec.catalogAdapter.toJson(item.toDto()),
                sortTimestamp = now - idx,
                updatedAtMillis = now
            )
        }
        dao.replaceCollection(userId, LocalCollectionType.CATALOG, entities)
    }

    suspend fun mirrorContacts(userId: String, items: List<CustomerContact>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val entities = items.mapIndexed { idx, item ->
            LocalRecordEntity(
                userId = userId,
                collectionType = LocalCollectionType.CONTACTS,
                recordId = item.id.ifBlank { "contact_$idx" },
                payloadJson = BackupJsonCodec.contactAdapter.toJson(item.toDto()),
                sortTimestamp = now - idx,
                updatedAtMillis = now
            )
        }
        dao.replaceCollection(userId, LocalCollectionType.CONTACTS, entities)
    }

    suspend fun mirrorTransactions(userId: String, items: List<WeighingTransaction>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val entities = items.mapIndexed { idx, item ->
            LocalRecordEntity(
                userId = userId,
                collectionType = LocalCollectionType.TRANSACTIONS,
                recordId = item.id.ifBlank { "tx_${item.transactionDateMillis}_$idx" },
                payloadJson = BackupJsonCodec.transactionAdapter.toJson(item.toDto()),
                sortTimestamp = item.transactionDateMillis,
                updatedAtMillis = now
            )
        }
        dao.replaceCollection(userId, LocalCollectionType.TRANSACTIONS, entities)
    }

    suspend fun mirrorSales(userId: String, items: List<SalesTransaction>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val entities = items.mapIndexed { idx, item ->
            LocalRecordEntity(
                userId = userId,
                collectionType = LocalCollectionType.SALES,
                recordId = item.id.ifBlank { "sale_${item.saleDateMillis}_$idx" },
                payloadJson = BackupJsonCodec.saleAdapter.toJson(item.toDto()),
                sortTimestamp = item.saleDateMillis,
                updatedAtMillis = now
            )
        }
        dao.replaceCollection(userId, LocalCollectionType.SALES, entities)
    }

    suspend fun mirrorDebtEntries(userId: String, items: List<DebtLedgerEntry>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val entities = items.mapIndexed { idx, item ->
            LocalRecordEntity(
                userId = userId,
                collectionType = LocalCollectionType.DEBT_ENTRIES,
                recordId = item.id.ifBlank { "debt_${item.entryDateMillis}_$idx" },
                payloadJson = BackupJsonCodec.debtAdapter.toJson(item.toDto()),
                sortTimestamp = item.entryDateMillis,
                updatedAtMillis = now
            )
        }
        dao.replaceCollection(userId, LocalCollectionType.DEBT_ENTRIES, entities)
    }

    suspend fun mirrorWeighingDrafts(userId: String, items: List<WeighingDraft>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val entities = items.mapIndexed { idx, item ->
            LocalRecordEntity(
                userId = userId,
                collectionType = LocalCollectionType.WEIGHING_DRAFTS,
                recordId = item.id.ifBlank { "draft_${item.weighingDateMillis}_$idx" },
                payloadJson = BackupJsonCodec.draftAdapter.toJson(item.toDto()),
                sortTimestamp = item.weighingDateMillis,
                updatedAtMillis = now
            )
        }
        dao.replaceCollection(userId, LocalCollectionType.WEIGHING_DRAFTS, entities)
    }

    suspend fun mirrorExpenses(userId: String, items: List<ExpenseEntry>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val entities = items.mapIndexed { idx, item ->
            LocalRecordEntity(
                userId = userId,
                collectionType = LocalCollectionType.EXPENSES,
                recordId = item.id.ifBlank { "exp_${item.expenseDateMillis}_$idx" },
                payloadJson = BackupJsonCodec.expenseAdapter.toJson(item.toDto()),
                sortTimestamp = item.expenseDateMillis,
                updatedAtMillis = now
            )
        }
        dao.replaceCollection(userId, LocalCollectionType.EXPENSES, entities)
    }

    suspend fun mirrorCashJournals(userId: String, items: List<CashJournalEntry>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val entities = items.mapIndexed { idx, item ->
            LocalRecordEntity(
                userId = userId,
                collectionType = LocalCollectionType.CASH_JOURNALS,
                recordId = item.id.ifBlank { "cj_${item.entryDateMillis}_$idx" },
                payloadJson = BackupJsonCodec.cashJournalAdapter.toJson(item.toDto()),
                sortTimestamp = item.entryDateMillis,
                updatedAtMillis = now
            )
        }
        dao.replaceCollection(userId, LocalCollectionType.CASH_JOURNALS, entities)
    }

    suspend fun mirrorDevices(userId: String, items: List<DeviceAccess>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val entities = items.mapIndexed { idx, item ->
            LocalRecordEntity(
                userId = userId,
                collectionType = LocalCollectionType.DEVICES,
                recordId = item.deviceId.ifBlank { item.id.ifBlank { "dev_$idx" } },
                payloadJson = BackupJsonCodec.deviceAdapter.toJson(item.toDto()),
                sortTimestamp = item.lastActiveMillis,
                updatedAtMillis = now
            )
        }
        dao.replaceCollection(userId, LocalCollectionType.DEVICES, entities)
    }

    suspend fun buildArchiveFromLocal(userId: String): FullBackupArchive = withContext(Dispatchers.IO) {
        val profile = dao.getByCollection(userId, LocalCollectionType.BUSINESS_PROFILE)
            .firstOrNull()
            ?.let { runCatching { BackupJsonCodec.profileAdapter.fromJson(it.payloadJson) }.getOrNull() }

        val commodities = dao.getByCollection(userId, LocalCollectionType.COMMODITIES)
            .mapNotNull { runCatching { BackupJsonCodec.commodityAdapter.fromJson(it.payloadJson) }.getOrNull() }

        val catalog = dao.getByCollection(userId, LocalCollectionType.CATALOG)
            .mapNotNull { runCatching { BackupJsonCodec.catalogAdapter.fromJson(it.payloadJson) }.getOrNull() }

        val contacts = dao.getByCollection(userId, LocalCollectionType.CONTACTS)
            .mapNotNull { runCatching { BackupJsonCodec.contactAdapter.fromJson(it.payloadJson) }.getOrNull() }

        val transactions = dao.getByCollection(userId, LocalCollectionType.TRANSACTIONS)
            .mapNotNull { runCatching { BackupJsonCodec.transactionAdapter.fromJson(it.payloadJson) }.getOrNull() }

        val sales = dao.getByCollection(userId, LocalCollectionType.SALES)
            .mapNotNull { runCatching { BackupJsonCodec.saleAdapter.fromJson(it.payloadJson) }.getOrNull() }

        val debtEntries = dao.getByCollection(userId, LocalCollectionType.DEBT_ENTRIES)
            .mapNotNull { runCatching { BackupJsonCodec.debtAdapter.fromJson(it.payloadJson) }.getOrNull() }

        val weighingDrafts = dao.getByCollection(userId, LocalCollectionType.WEIGHING_DRAFTS)
            .mapNotNull { runCatching { BackupJsonCodec.draftAdapter.fromJson(it.payloadJson) }.getOrNull() }

        val expenses = dao.getByCollection(userId, LocalCollectionType.EXPENSES)
            .mapNotNull { runCatching { BackupJsonCodec.expenseAdapter.fromJson(it.payloadJson) }.getOrNull() }

        val cashJournals = dao.getByCollection(userId, LocalCollectionType.CASH_JOURNALS)
            .mapNotNull { runCatching { BackupJsonCodec.cashJournalAdapter.fromJson(it.payloadJson) }.getOrNull() }

        val financialAccounts = dao.getByCollection(userId, LocalCollectionType.FINANCIAL_ACCOUNTS)
            .mapNotNull { runCatching { BackupJsonCodec.financialAccountAdapter.fromJson(it.payloadJson) }.getOrNull() }

        val nonOperationalEntries = dao.getByCollection(userId, LocalCollectionType.NON_OPERATIONAL)
            .mapNotNull { runCatching { BackupJsonCodec.nonOperationalAdapter.fromJson(it.payloadJson) }.getOrNull() }

        val weighingRecords = dao.getByCollection(userId, LocalCollectionType.WEIGHING_RECORDS)
            .mapNotNull { runCatching { BackupJsonCodec.weighingRecordAdapter.fromJson(it.payloadJson) }.getOrNull() }

        val storeProducts = dao.getByCollection(userId, LocalCollectionType.STORE_PRODUCTS)
            .mapNotNull { runCatching { BackupJsonCodec.storeProductAdapter.fromJson(it.payloadJson) }.getOrNull() }

        val storePurchases = dao.getByCollection(userId, LocalCollectionType.STORE_PURCHASES)
            .mapNotNull { runCatching { BackupJsonCodec.storePurchaseAdapter.fromJson(it.payloadJson) }.getOrNull() }

        val storeSales = dao.getByCollection(userId, LocalCollectionType.STORE_SALES)
            .mapNotNull { runCatching { BackupJsonCodec.storeSaleAdapter.fromJson(it.payloadJson) }.getOrNull() }

        val storeDeliveryNotes = dao.getByCollection(userId, LocalCollectionType.DELIVERY_NOTES)
            .mapNotNull { runCatching { BackupJsonCodec.deliveryNoteAdapter.fromJson(it.payloadJson) }.getOrNull() }

        val storeStockAdjustments = dao.getByCollection(userId, LocalCollectionType.STORE_STOCK_ADJUSTMENTS)
            .mapNotNull { runCatching { BackupJsonCodec.storeAdjustmentAdapter.fromJson(it.payloadJson) }.getOrNull() }

        FullBackupArchive(
            schemaVersion = FullBackupArchive.CURRENT_SCHEMA_VERSION,
            exportedAtMillis = System.currentTimeMillis(),
            businessName = profile?.businessName.orEmpty().ifBlank { "UD. Nota Timbang Hasil Bumi" },
            profile = profile,
            commodities = commodities,
            catalog = catalog,
            contacts = contacts,
            transactions = transactions,
            sales = sales,
            debtEntries = debtEntries,
            weighingDrafts = weighingDrafts,
            expenses = expenses,
            cashJournals = cashJournals,
            storeProducts = storeProducts,
            storePurchases = storePurchases,
            storeSales = storeSales,
            storeDeliveryNotes = storeDeliveryNotes,
            storeStockAdjustments = storeStockAdjustments,
            financialAccounts = financialAccounts,
            nonOperationalEntries = nonOperationalEntries,
            weighingRecords = weighingRecords
        )
    }

    suspend fun upsertArchiveLocally(userId: String, archive: FullBackupArchive) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        archive.profile?.let { p ->
            dao.upsertOne(
                LocalRecordEntity(
                    userId = userId,
                    collectionType = LocalCollectionType.BUSINESS_PROFILE,
                    recordId = userId,
                    payloadJson = BackupJsonCodec.profileAdapter.toJson(p),
                    sortTimestamp = now,
                    updatedAtMillis = now
                )
            )
        }
        if (archive.commodities.isNotEmpty()) {
            dao.upsertAll(
                archive.commodities.mapIndexed { i, item ->
                    LocalRecordEntity(
                        userId = userId,
                        collectionType = LocalCollectionType.COMMODITIES,
                        recordId = item.id.ifBlank { "restored_comm_$i" },
                        payloadJson = BackupJsonCodec.commodityAdapter.toJson(item),
                        sortTimestamp = now - i,
                        updatedAtMillis = now
                    )
                }
            )
        }
        if (archive.catalog.isNotEmpty()) {
            dao.upsertAll(
                archive.catalog.mapIndexed { i, item ->
                    LocalRecordEntity(
                        userId = userId,
                        collectionType = LocalCollectionType.CATALOG,
                        recordId = item.id.ifBlank { "restored_cat_$i" },
                        payloadJson = BackupJsonCodec.catalogAdapter.toJson(item),
                        sortTimestamp = now - i,
                        updatedAtMillis = now
                    )
                }
            )
        }
        if (archive.contacts.isNotEmpty()) {
            dao.upsertAll(
                archive.contacts.mapIndexed { i, item ->
                    LocalRecordEntity(
                        userId = userId,
                        collectionType = LocalCollectionType.CONTACTS,
                        recordId = item.id.ifBlank { "restored_contact_$i" },
                        payloadJson = BackupJsonCodec.contactAdapter.toJson(item),
                        sortTimestamp = now - i,
                        updatedAtMillis = now
                    )
                }
            )
        }
        if (archive.transactions.isNotEmpty()) {
            dao.upsertAll(
                archive.transactions.mapIndexed { i, item ->
                    LocalRecordEntity(
                        userId = userId,
                        collectionType = LocalCollectionType.TRANSACTIONS,
                        recordId = item.id.ifBlank { "restored_tx_${item.transactionDateMillis}_$i" },
                        payloadJson = BackupJsonCodec.transactionAdapter.toJson(item),
                        sortTimestamp = item.transactionDateMillis,
                        updatedAtMillis = now
                    )
                }
            )
        }
        if (archive.sales.isNotEmpty()) {
            dao.upsertAll(
                archive.sales.mapIndexed { i, item ->
                    LocalRecordEntity(
                        userId = userId,
                        collectionType = LocalCollectionType.SALES,
                        recordId = item.id.ifBlank { "restored_sale_${item.saleDateMillis}_$i" },
                        payloadJson = BackupJsonCodec.saleAdapter.toJson(item),
                        sortTimestamp = item.saleDateMillis,
                        updatedAtMillis = now
                    )
                }
            )
        }
        if (archive.debtEntries.isNotEmpty()) {
            dao.upsertAll(
                archive.debtEntries.mapIndexed { i, item ->
                    LocalRecordEntity(
                        userId = userId,
                        collectionType = LocalCollectionType.DEBT_ENTRIES,
                        recordId = item.id.ifBlank { "restored_debt_${item.entryDateMillis}_$i" },
                        payloadJson = BackupJsonCodec.debtAdapter.toJson(item),
                        sortTimestamp = item.entryDateMillis,
                        updatedAtMillis = now
                    )
                }
            )
        }
        if (archive.weighingDrafts.isNotEmpty()) {
            dao.upsertAll(
                archive.weighingDrafts.mapIndexed { i, item ->
                    LocalRecordEntity(
                        userId = userId,
                        collectionType = LocalCollectionType.WEIGHING_DRAFTS,
                        recordId = item.id.ifBlank { "restored_draft_${item.weighingDateMillis}_$i" },
                        payloadJson = BackupJsonCodec.draftAdapter.toJson(item),
                        sortTimestamp = item.weighingDateMillis,
                        updatedAtMillis = now
                    )
                }
            )
        }
        if (archive.expenses.isNotEmpty()) {
            dao.upsertAll(
                archive.expenses.mapIndexed { i, item ->
                    LocalRecordEntity(
                        userId = userId,
                        collectionType = LocalCollectionType.EXPENSES,
                        recordId = item.id.ifBlank { "restored_exp_${item.expenseDateMillis}_$i" },
                        payloadJson = BackupJsonCodec.expenseAdapter.toJson(item),
                        sortTimestamp = item.expenseDateMillis,
                        updatedAtMillis = now
                    )
                }
            )
        }
        if (archive.cashJournals.isNotEmpty()) {
            dao.upsertAll(
                archive.cashJournals.mapIndexed { i, item ->
                    LocalRecordEntity(
                        userId = userId,
                        collectionType = LocalCollectionType.CASH_JOURNALS,
                        recordId = item.id.ifBlank { "restored_cj_${item.entryDateMillis}_$i" },
                        payloadJson = BackupJsonCodec.cashJournalAdapter.toJson(item),
                        sortTimestamp = item.entryDateMillis,
                        updatedAtMillis = now
                    )
                }
            )
        }
        if (archive.financialAccounts.isNotEmpty()) {
            dao.upsertAll(
                archive.financialAccounts.mapIndexed { i, item ->
                    LocalRecordEntity(
                        userId = userId,
                        collectionType = LocalCollectionType.FINANCIAL_ACCOUNTS,
                        recordId = item.id.ifBlank { "restored_fa_$i" },
                        payloadJson = BackupJsonCodec.financialAccountAdapter.toJson(item),
                        sortTimestamp = item.sortOrder,
                        updatedAtMillis = now
                    )
                }
            )
        }
        if (archive.nonOperationalEntries.isNotEmpty()) {
            dao.upsertAll(
                archive.nonOperationalEntries.mapIndexed { i, item ->
                    LocalRecordEntity(
                        userId = userId,
                        collectionType = LocalCollectionType.NON_OPERATIONAL,
                        recordId = item.id.ifBlank { "restored_nonop_${item.entryDateMillis}_$i" },
                        payloadJson = BackupJsonCodec.nonOperationalAdapter.toJson(item),
                        sortTimestamp = item.entryDateMillis,
                        updatedAtMillis = now
                    )
                }
            )
        }
        if (archive.weighingRecords.isNotEmpty()) {
            dao.upsertAll(
                archive.weighingRecords.mapIndexed { i, item ->
                    LocalRecordEntity(
                        userId = userId,
                        collectionType = LocalCollectionType.WEIGHING_RECORDS,
                        recordId = item.id.ifBlank { "restored_wr_${item.recordDateMillis}_$i" },
                        payloadJson = BackupJsonCodec.weighingRecordAdapter.toJson(item),
                        sortTimestamp = item.recordDateMillis,
                        updatedAtMillis = now
                    )
                }
            )
        }
        if (archive.storeProducts.isNotEmpty()) {
            dao.upsertAll(
                archive.storeProducts.mapIndexed { i, item ->
                    LocalRecordEntity(
                        userId = userId,
                        collectionType = LocalCollectionType.STORE_PRODUCTS,
                        recordId = item.id.ifBlank { "restored_sp_$i" },
                        payloadJson = BackupJsonCodec.storeProductAdapter.toJson(item),
                        sortTimestamp = now - i,
                        updatedAtMillis = now
                    )
                }
            )
        }
        if (archive.storePurchases.isNotEmpty()) {
            dao.upsertAll(
                archive.storePurchases.mapIndexed { i, item ->
                    LocalRecordEntity(
                        userId = userId,
                        collectionType = LocalCollectionType.STORE_PURCHASES,
                        recordId = item.id.ifBlank { "restored_spurch_${item.purchaseDateMillis}_$i" },
                        payloadJson = BackupJsonCodec.storePurchaseAdapter.toJson(item),
                        sortTimestamp = item.purchaseDateMillis,
                        updatedAtMillis = now
                    )
                }
            )
        }
        if (archive.storeSales.isNotEmpty()) {
            dao.upsertAll(
                archive.storeSales.mapIndexed { i, item ->
                    LocalRecordEntity(
                        userId = userId,
                        collectionType = LocalCollectionType.STORE_SALES,
                        recordId = item.id.ifBlank { "restored_ssale_${item.saleDateMillis}_$i" },
                        payloadJson = BackupJsonCodec.storeSaleAdapter.toJson(item),
                        sortTimestamp = item.saleDateMillis,
                        updatedAtMillis = now
                    )
                }
            )
        }
        if (archive.storeDeliveryNotes.isNotEmpty()) {
            dao.upsertAll(
                archive.storeDeliveryNotes.mapIndexed { i, item ->
                    LocalRecordEntity(
                        userId = userId,
                        collectionType = LocalCollectionType.DELIVERY_NOTES,
                        recordId = item.id.ifBlank { "restored_dn_${item.deliveryDateMillis}_$i" },
                        payloadJson = BackupJsonCodec.deliveryNoteAdapter.toJson(item),
                        sortTimestamp = item.deliveryDateMillis,
                        updatedAtMillis = now
                    )
                }
            )
        }
        if (archive.storeStockAdjustments.isNotEmpty()) {
            dao.upsertAll(
                archive.storeStockAdjustments.mapIndexed { i, item ->
                    LocalRecordEntity(
                        userId = userId,
                        collectionType = LocalCollectionType.STORE_STOCK_ADJUSTMENTS,
                        recordId = item.id.ifBlank { "restored_sadj_${item.adjustmentDateMillis}_$i" },
                        payloadJson = BackupJsonCodec.storeAdjustmentAdapter.toJson(item),
                        sortTimestamp = item.adjustmentDateMillis,
                        updatedAtMillis = now
                    )
                }
            )
        }
    }
}
