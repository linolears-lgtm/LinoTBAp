package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

object LocalCollectionType {
    const val BUSINESS_PROFILE = "business_profile"
    const val COMMODITIES = "commodities"
    const val CATALOG = "catalog"
    const val CONTACTS = "contacts"
    const val TRANSACTIONS = "transactions"
    const val SALES = "sales"
    const val DEBT_ENTRIES = "debt_entries"
    const val WEIGHING_DRAFTS = "weighing_drafts"
    const val EXPENSES = "expenses"
    const val CASH_JOURNALS = "cash_journals"
    const val DEVICES = "devices"
    const val FINANCIAL_ACCOUNTS = "financial_accounts"
    const val NON_OPERATIONAL = "non_operational"
    const val WEIGHING_RECORDS = "weighing_records"
    const val STORE_PRODUCTS = "store_products"
    const val STORE_PURCHASES = "store_purchases"
    const val STORE_SALES = "store_sales"
    const val DELIVERY_NOTES = "delivery_notes"
    const val STORE_STOCK_ADJUSTMENTS = "store_stock_adjustments"
}

@Entity(
    tableName = "local_records",
    primaryKeys = ["userId", "collectionType", "recordId"],
    indices = [Index(value = ["userId", "collectionType"])]
)
data class LocalRecordEntity(
    val userId: String,
    val collectionType: String,
    val recordId: String,
    val payloadJson: String,
    val sortTimestamp: Long,
    val updatedAtMillis: Long,
    val pendingSync: Boolean = false
)

data class CollectionCountRow(
    val collectionType: String,
    val itemCount: Int
)

@Dao
interface LocalRecordDao {
    @Query(
        "SELECT * FROM local_records WHERE userId = :userId AND collectionType = :collectionType ORDER BY sortTimestamp DESC"
    )
    fun observeByCollection(userId: String, collectionType: String): Flow<List<LocalRecordEntity>>

    @Query(
        "SELECT * FROM local_records WHERE userId = :userId AND collectionType = :collectionType ORDER BY sortTimestamp DESC"
    )
    suspend fun getByCollection(userId: String, collectionType: String): List<LocalRecordEntity>

    @Query(
        "SELECT collectionType, COUNT(*) AS itemCount FROM local_records WHERE userId = :userId GROUP BY collectionType"
    )
    fun observeCollectionCounts(userId: String): Flow<List<CollectionCountRow>>

    @Query("SELECT MAX(updatedAtMillis) FROM local_records WHERE userId = :userId")
    fun observeLastUpdatedMillis(userId: String): Flow<Long?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<LocalRecordEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOne(record: LocalRecordEntity)

    @Query("DELETE FROM local_records WHERE userId = :userId AND collectionType = :collectionType")
    suspend fun deleteCollection(userId: String, collectionType: String)

    @Query("DELETE FROM local_records WHERE userId = :userId AND collectionType = :collectionType AND recordId = :recordId")
    suspend fun deleteById(userId: String, collectionType: String, recordId: String)

    @Query("DELETE FROM local_records WHERE userId = :userId AND collectionType = :collectionType AND recordId IN (:recordIds)")
    suspend fun deleteByIds(userId: String, collectionType: String, recordIds: List<String>)

    @Query("UPDATE local_records SET pendingSync = 0 WHERE userId = :userId AND collectionType = :collectionType AND recordId = :recordId")
    suspend fun markSynced(userId: String, collectionType: String, recordId: String)

    @Query("SELECT COUNT(*) FROM local_records WHERE userId = :userId AND collectionType != 'business_profile' AND collectionType != 'devices'")
    suspend fun countDataRecordsForUser(userId: String): Int

    @Transaction
    suspend fun replaceCollection(
        userId: String,
        collectionType: String,
        records: List<LocalRecordEntity>
    ) {
        deleteCollection(userId, collectionType)
        if (records.isNotEmpty()) {
            upsertAll(records)
        }
    }
}

@Database(
    entities = [LocalRecordEntity::class],
    version = 2,
    exportSchema = false
)
abstract class LocalNotaDatabase : RoomDatabase() {
    abstract fun localRecordDao(): LocalRecordDao

    companion object {
        const val DATABASE_NAME = "nota_timbang_local.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE local_records ADD COLUMN pendingSync INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var INSTANCE: LocalNotaDatabase? = null

        fun getInstance(context: Context): LocalNotaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LocalNotaDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
