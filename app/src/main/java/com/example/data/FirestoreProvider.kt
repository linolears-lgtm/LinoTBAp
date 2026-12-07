package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.firestoreSettings

object FirestoreProvider {
    @Volatile
    private var configuredDatabaseId: String? = null

    /**
     * Always resolves the provisioned enterprise database ID from R.string.firestore_database_id
     * and enables persistent offline cache so transactions work 100% offline-first.
     */
    fun getInstance(context: Context): FirebaseFirestore {
        val appContext = context.applicationContext
        val databaseId = appContext.getString(R.string.firestore_database_id)
        val db = FirebaseFirestore.getInstance(databaseId)
        synchronized(this) {
            if (configuredDatabaseId != databaseId) {
                try {
                    db.firestoreSettings = firestoreSettings {
                        setLocalCacheSettings(
                            PersistentCacheSettings.newBuilder()
                                .setSizeBytes(100L * 1024L * 1024L)
                                .build()
                        )
                    }
                    configuredDatabaseId = databaseId
                } catch (e: IllegalStateException) {
                    // Settings were already locked after first Firestore usage
                    Log.d("FirestoreProvider", "Firestore settings already initialized")
                    configuredDatabaseId = databaseId
                }
            }
        }
        return db
    }
}
