package com.example.data

import android.content.Context
import com.example.data.model.BusinessProfile
import com.example.data.model.CatalogEntry
import com.example.data.model.CatalogType
import com.example.data.model.SyncedTransaction
import com.example.data.model.WeighingTransaction
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

class NotaRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(FirestoreProvider.getInstance(context))

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) {
            "Pengguna harus masuk dengan Google terlebih dahulu."
        }
        return uid
    }

    fun observeBusinessProfile(userId: String): Flow<BusinessProfile> = flow {
        require(userId.isNotBlank()) { "User ID kosong" }
        val docRef = db.collection("users").document(userId)
        val path = docRef.path
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            BusinessProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: BusinessProfile(id = userId, userId = userId)
                    } else {
                        BusinessProfile(id = userId, userId = userId)
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveBusinessProfile(
        businessName: String,
        businessAddress: String,
        businessPhone: String,
        appsScriptUrl: String,
        existingProfile: BusinessProfile?
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanName = businessName.trim().take(80)
            val cleanAddress = businessAddress.trim().take(160)
            val cleanPhone = businessPhone.trim().take(30)
            val cleanUrl = appsScriptUrl.trim().take(300)

            val docRef = db.collection("users").document(uid)
            docPath = docRef.path

            val exists = existingProfile?.createdAt != null
            if (exists) {
                docRef.update(
                    mapOf(
                        "businessName" to cleanName,
                        "businessAddress" to cleanAddress,
                        "businessPhone" to cleanPhone,
                        "appsScriptUrl" to cleanUrl,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "businessName" to cleanName,
                    "businessAddress" to cleanAddress,
                    "businessPhone" to cleanPhone,
                    "appsScriptUrl" to cleanUrl,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Observes all user weighing transactions with MetadataChanges.INCLUDE so that
     * `hasPendingWrites()` updates immediately when offline entries finish syncing to cloud.
     */
    fun observeTransactions(userId: String): Flow<List<SyncedTransaction>> = flow {
        require(userId.isNotBlank()) { "User ID kosong" }
        val colRef = db.collection("users").document(userId).collection("transactions")
        val path = colRef.path
        emitAll(
            colRef
                .orderBy("transactionDateMillis", Query.Direction.DESCENDING)
                .snapshots(MetadataChanges.INCLUDE)
                .map { querySnapshot ->
                    querySnapshot.documents.mapNotNull { doc ->
                        val item = doc.toObject(
                            WeighingTransaction::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: return@mapNotNull null
                        SyncedTransaction(
                            transaction = item,
                            pendingSync = doc.metadata.hasPendingWrites()
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCatalog(userId: String): Flow<List<CatalogEntry>> = flow {
        require(userId.isNotBlank()) { "User ID kosong" }
        val colRef = db.collection("users").document(userId).collection("catalog")
        val path = colRef.path
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CatalogEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Saves a weighing transaction into Firestore.
     * Note: Writes return immediately to local cache offline; to avoid blocking UI when offline,
     * callers can commit synchronously via Firestore local cache listener and receive the created
     * transaction model immediately.
     */
    suspend fun saveTransaction(
        transaction: WeighingTransaction,
        knownSellers: Set<String>,
        knownCommodities: Set<String>,
        isOnline: Boolean
    ): Result<WeighingTransaction> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions"
        return try {
            val uid = requireUserId()
            val cleanSeller = transaction.sellerName.trim().take(100)
            val cleanCommodity = transaction.commodityName.trim().take(80)
            require(cleanSeller.isNotEmpty()) { "Nama penjual wajib diisi." }
            require(cleanCommodity.isNotEmpty()) { "Jenis barang wajib diisi." }
            require(transaction.weights.isNotEmpty() && transaction.weights.size <= 300) {
                "Minimal 1 kotak timbangan (maksimal 300) harus diisi."
            }
            require(transaction.weightCellIndices.size == transaction.weights.size) {
                "Data indeks kotak tidak cocok."
            }

            val txCol = db.collection("users").document(uid).collection("transactions")
            val docRef = txCol.document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "transactionDateMillis" to transaction.transactionDateMillis,
                "sellerName" to cleanSeller,
                "commodityName" to cleanCommodity,
                "weights" to transaction.weights,
                "weightCellIndices" to transaction.weightCellIndices,
                "grossWeightKg" to transaction.grossWeightKg,
                "sackCount" to transaction.sackCount,
                "deductionType" to transaction.resolvedDeductionType().name,
                "deductionValue" to transaction.deductionValue,
                "deductionKg" to transaction.deductionKg,
                "netWeightKg" to transaction.netWeightKg,
                "pricePerKg" to transaction.pricePerKg,
                "totalPrice" to transaction.totalPrice,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            // Queue catalog additions for new seller / custom commodity
            val batch = db.batch()
            batch.set(docRef, payload)

            val sellerKey = cleanSeller.lowercase(Locale("id", "ID"))
            if (sellerKey !in knownSellers) {
                val sellerDocId = buildCatalogDocId(CatalogType.SELLER, cleanSeller)
                val sellerRef = db.collection("users").document(uid)
                    .collection("catalog").document(sellerDocId)
                batch.set(
                    sellerRef,
                    mapOf(
                        "userId" to uid,
                        "entryType" to CatalogType.SELLER.name,
                        "name" to cleanSeller,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val commodityKey = cleanCommodity.lowercase(Locale("id", "ID"))
            if (commodityKey !in knownCommodities) {
                val commodityDocId = buildCatalogDocId(CatalogType.COMMODITY, cleanCommodity)
                val commodityRef = db.collection("users").document(uid)
                    .collection("catalog").document(commodityDocId)
                batch.set(
                    commodityRef,
                    mapOf(
                        "userId" to uid,
                        "entryType" to CatalogType.COMMODITY.name,
                        "name" to cleanCommodity,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val commitTask = batch.commit()
            if (isOnline) {
                commitTask.await()
            } else {
                // Offline-first: Firestore commits to local persistent cache immediately
                // while server ACK completes automatically once connectivity returns.
                commitTask.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.CREATE, docPath)
                }
            }

            val savedModel = transaction.copy(
                id = docRef.id,
                userId = uid,
                sellerName = cleanSeller,
                commodityName = cleanCommodity
            )
            Result.success(savedModel)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(transactionId: String, isOnline: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions/$transactionId"
        return try {
            val uid = requireUserId()
            require(transactionId.isNotBlank()) { "ID transaksi tidak valid." }
            val docRef = db.collection("users").document(uid)
                .collection("transactions").document(transactionId)
            docPath = docRef.path
            val deleteTask = docRef.delete()
            if (isOnline) {
                deleteTask.await()
            } else {
                deleteTask.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.DELETE, docPath)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun buildCatalogDocId(type: CatalogType, rawName: String): String {
        val prefix = if (type == CatalogType.SELLER) "seller_" else "commodity_"
        val slug = rawName.trim()
            .lowercase(Locale("id", "ID"))
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(64)
            .ifEmpty { "item" }
        val hash = rawName.trim().lowercase(Locale("id", "ID")).hashCode().toUInt().toString(16)
        return "${prefix}${slug}_${hash}".take(120)
    }
}
