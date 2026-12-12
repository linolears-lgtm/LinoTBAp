package com.example.data.local

import android.content.Context
import com.example.data.model.BusinessProfile
import com.example.data.model.CashJournalEntry
import com.example.data.model.CatalogEntry
import com.example.data.model.CommodityConfig
import com.example.data.model.CustomerContact
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.DeviceAccess
import com.example.data.model.ExpenseEntry
import com.example.data.model.SalesTransaction
import com.example.data.model.WeighingDraft
import com.example.data.model.WeighingTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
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
                    totalRecords = tx + sales + expenses + cashJournals + contacts + debts + drafts + commodities,
                    databaseSizeBytes = sizeBytes,
                    lastMirrorMillis = lastUpdated ?: 0L
                )
            }
        )
    }.flowOn(Dispatchers.IO)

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
            cashJournals = cashJournals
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
    }
}
