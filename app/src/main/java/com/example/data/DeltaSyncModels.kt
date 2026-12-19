package com.example.data

import android.util.Log
import com.google.firebase.Timestamp
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.Date

data class DeltaFetchResult<T>(
    val items: List<T>,
    val maxUpdatedAtMillis: Long
)

data class TombstoneRecord(
    val id: String,
    val collection: String,
    val recordId: String,
    val deletedAtMillis: Long
)

/**
 * Fetches documents from [colRef] incrementally using a single-field `updatedAt` query
 * (`sinceMillis - 2000ms` overlap window to absorb clock skew / pending server timestamps).
 * Uses Firestore's automatic single-field index only — no composite index required.
 */
internal suspend fun <T> fetchCollectionDelta(
    colRef: CollectionReference,
    sinceMillis: Long,
    mapper: (DocumentSnapshot) -> T?
): Result<DeltaFetchResult<T>> {
    return try {
        val snap = if (sinceMillis <= 0L) {
            colRef.get().await()
        } else {
            val safeSince = Timestamp(Date((sinceMillis - 2_000L).coerceAtLeast(0L)))
            colRef.whereGreaterThan("updatedAt", safeSince).get().await()
        }
        var maxTs = sinceMillis.coerceAtLeast(0L)
        val items = snap.documents.mapNotNull { doc ->
            val docTs = doc.getTimestamp("updatedAt")?.toDate()?.time
            if (docTs != null && docTs > maxTs) {
                maxTs = docTs
            }
            mapper(doc)
        }
        if (snap.documents.isNotEmpty() && maxTs <= sinceMillis) {
            maxTs = System.currentTimeMillis()
        }
        Result.success(DeltaFetchResult(items = items, maxUpdatedAtMillis = maxTs))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

/**
 * Records a lightweight tombstone document so other devices / delta sync cursors remove
 * hard-deleted records from local Room cache. Best-effort: never fails the primary delete
 * if Firestore rules have not been deployed yet.
 */
internal suspend fun writeTombstoneBestEffort(
    db: FirebaseFirestore,
    ownerUid: String,
    collection: String,
    recordId: String,
    isOnline: Boolean
) {
    if (ownerUid.isBlank() || collection.isBlank() || recordId.isBlank()) return
    val tombstoneId = "${collection}_${recordId}"
        .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        .take(120)
    if (tombstoneId.isBlank()) return
    val ref = db.collection("users").document(ownerUid)
        .collection("tombstones").document(tombstoneId)
    val payload = mapOf(
        "userId" to ownerUid,
        "collection" to collection,
        "recordId" to recordId.take(128),
        "deletedAt" to FieldValue.serverTimestamp()
    )
    runCatching {
        val task = ref.set(payload)
        if (isOnline) {
            task.await()
        } else {
            task.addOnFailureListener { err ->
                Log.w("DeltaSync", "Tombstone write skipped/failed ($collection/$recordId): ${err.message}")
            }
        }
    }.onFailure { err ->
        if (err is CancellationException) throw err
        Log.w("DeltaSync", "Tombstone write skipped/failed ($collection/$recordId): ${err.message}")
    }
}
