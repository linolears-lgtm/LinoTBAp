package com.example.util

import android.content.Context
import android.content.SharedPreferences
import com.example.data.local.LocalCollectionType

/**
 * Canonical Firestore collection keys used for delta sync cursors and tombstones.
 */
object SyncCollectionKeys {
    const val TRANSACTIONS = "transactions"
    const val SALES = "sales"
    const val EXPENSES = "expenses"
    const val CASH_JOURNALS = "cashJournals"
    const val CONTACTS = "contacts"
    const val DEBT_ENTRIES = "debtEntries"
    const val CATALOG = "catalog"
    const val COMMODITIES = "commodities"
    const val FINANCIAL_ACCOUNTS = "financialAccounts"
    const val NON_OPERATIONAL = "nonOperationalEntries"
    const val WEIGHING_RECORDS = "weighingRecords"
    const val STORE_PRODUCTS = "storeProducts"
    const val STORE_PURCHASES = "storePurchases"
    const val STORE_SALES = "storeSales"
    const val DELIVERY_NOTES = "deliveryNotes"
    const val STORE_STOCK_ADJUSTMENTS = "storeStockAdjustments"

    val ALL_COLLECTIONS: List<String> = listOf(
        TRANSACTIONS,
        SALES,
        EXPENSES,
        CASH_JOURNALS,
        CONTACTS,
        DEBT_ENTRIES,
        CATALOG,
        COMMODITIES,
        FINANCIAL_ACCOUNTS,
        NON_OPERATIONAL,
        WEIGHING_RECORDS,
        STORE_PRODUCTS,
        STORE_PURCHASES,
        STORE_SALES,
        DELIVERY_NOTES,
        STORE_STOCK_ADJUSTMENTS
    )

    fun toLocalCollectionType(firestoreCollection: String): String? = when (firestoreCollection) {
        TRANSACTIONS -> LocalCollectionType.TRANSACTIONS
        SALES -> LocalCollectionType.SALES
        EXPENSES -> LocalCollectionType.EXPENSES
        CASH_JOURNALS -> LocalCollectionType.CASH_JOURNALS
        CONTACTS -> LocalCollectionType.CONTACTS
        DEBT_ENTRIES -> LocalCollectionType.DEBT_ENTRIES
        CATALOG -> LocalCollectionType.CATALOG
        COMMODITIES -> LocalCollectionType.COMMODITIES
        FINANCIAL_ACCOUNTS -> LocalCollectionType.FINANCIAL_ACCOUNTS
        NON_OPERATIONAL -> LocalCollectionType.NON_OPERATIONAL
        WEIGHING_RECORDS -> LocalCollectionType.WEIGHING_RECORDS
        STORE_PRODUCTS -> LocalCollectionType.STORE_PRODUCTS
        STORE_PURCHASES -> LocalCollectionType.STORE_PURCHASES
        STORE_SALES -> LocalCollectionType.STORE_SALES
        DELIVERY_NOTES -> LocalCollectionType.DELIVERY_NOTES
        STORE_STOCK_ADJUSTMENTS -> LocalCollectionType.STORE_STOCK_ADJUSTMENTS
        else -> null
    }
}

/**
 * Persists monotonic per-collection `updatedAt` cursors and Drive bootstrap state
 * per workspace UID so subsequent app starts only fetch changed Firestore documents.
 */
class SyncCursorStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getCursorMillis(workspaceUid: String, collection: String): Long {
        if (workspaceUid.isBlank() || collection.isBlank()) return 0L
        return prefs.getLong(cursorKey(workspaceUid, collection), 0L).coerceAtLeast(0L)
    }

    fun setCursorMillis(workspaceUid: String, collection: String, millis: Long) {
        if (workspaceUid.isBlank() || collection.isBlank() || millis <= 0L) return
        val key = cursorKey(workspaceUid, collection)
        val existing = prefs.getLong(key, 0L)
        if (millis > existing) {
            prefs.edit().putLong(key, millis).apply()
        }
    }

    fun setAllCursorsAtLeast(workspaceUid: String, collections: Collection<String>, millis: Long) {
        if (workspaceUid.isBlank() || millis <= 0L) return
        val editor = prefs.edit()
        collections.forEach { collection ->
            val key = cursorKey(workspaceUid, collection)
            val existing = prefs.getLong(key, 0L)
            if (millis > existing) {
                editor.putLong(key, millis)
            }
        }
        editor.apply()
    }

    fun getTombstoneCursorMillis(workspaceUid: String): Long {
        if (workspaceUid.isBlank()) return 0L
        return prefs.getLong(tombstoneKey(workspaceUid), 0L).coerceAtLeast(0L)
    }

    fun setTombstoneCursorMillis(workspaceUid: String, millis: Long) {
        if (workspaceUid.isBlank() || millis <= 0L) return
        val key = tombstoneKey(workspaceUid)
        val existing = prefs.getLong(key, 0L)
        if (millis > existing) {
            prefs.edit().putLong(key, millis).apply()
        }
    }

    fun isBootstrapCompleted(workspaceUid: String): Boolean {
        if (workspaceUid.isBlank()) return false
        return prefs.getBoolean(bootstrapKey(workspaceUid), false)
    }

    fun setBootstrapCompleted(workspaceUid: String, completed: Boolean) {
        if (workspaceUid.isBlank()) return
        prefs.edit().putBoolean(bootstrapKey(workspaceUid), completed).apply()
    }

    fun getLastDeltaSyncMillis(workspaceUid: String): Long {
        if (workspaceUid.isBlank()) return 0L
        return prefs.getLong(lastDeltaSyncKey(workspaceUid), 0L).coerceAtLeast(0L)
    }

    fun setLastDeltaSyncMillis(workspaceUid: String, millis: Long) {
        if (workspaceUid.isBlank() || millis <= 0L) return
        prefs.edit().putLong(lastDeltaSyncKey(workspaceUid), millis).apply()
    }

    fun clearWorkspace(workspaceUid: String) {
        if (workspaceUid.isBlank()) return
        val prefix = "${workspaceUid}_"
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
        editor.apply()
    }

    private fun cursorKey(workspaceUid: String, collection: String): String =
        "${workspaceUid}_cursor_$collection"

    private fun tombstoneKey(workspaceUid: String): String =
        "${workspaceUid}_tombstones_cursor"

    private fun bootstrapKey(workspaceUid: String): String =
        "${workspaceUid}_bootstrap_done"

    private fun lastDeltaSyncKey(workspaceUid: String): String =
        "${workspaceUid}_last_delta_sync"

    companion object {
        private const val PREFS_NAME = "nota_timbang_sync_cursors"
    }
}
