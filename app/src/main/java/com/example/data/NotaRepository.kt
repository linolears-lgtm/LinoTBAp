package com.example.data

import android.content.Context
import com.example.data.model.BusinessProfile
import com.example.data.model.CashJournalAccount
import com.example.data.model.CashJournalEntry
import com.example.data.model.CashJournalType
import com.example.data.model.CatalogEntry
import com.example.data.model.CatalogType
import com.example.data.model.CommodityConfig
import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.DeviceAccess
import com.example.data.model.DeviceRole
import com.example.data.model.ExpenseEntry
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialAccountType
import com.example.data.model.NoteAllocationRecord
import com.example.data.model.SalesTransaction
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.SyncedCashJournalEntry
import com.example.data.model.SyncedExpenseEntry
import com.example.data.model.SyncedSale
import com.example.data.model.SyncedTransaction
import com.example.data.model.SyncedWeighingDraft
import com.example.data.model.WeighingDraft
import com.example.data.model.WeighingTransaction
import com.example.domain.CrossNoteOffsetPlan
import com.example.util.SyncCollectionKeys
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date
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

    private suspend fun resolveProfileExists(
        docRef: DocumentReference,
        existingProfile: BusinessProfile?,
        isOnline: Boolean
    ): Boolean {
        if (existingProfile?.createdAt != null) return true
        if (!isOnline) return false
        return runCatching { docRef.get().await().exists() }.getOrDefault(false)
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

            val exists = resolveProfileExists(docRef, existingProfile, isOnline = true)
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
                    "initialCashBalance" to (existingProfile?.initialCashBalance ?: 0.0).coerceAtLeast(0.0),
                    "initialBankBalance" to (existingProfile?.initialBankBalance ?: 0.0).coerceAtLeast(0.0),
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

    suspend fun saveInitialBalances(
        initialCashBalance: Double,
        initialBankBalance: Double,
        existingProfile: BusinessProfile?,
        isOnline: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanCash = initialCashBalance.coerceAtLeast(0.0)
            val cleanBank = initialBankBalance.coerceAtLeast(0.0)

            val docRef = db.collection("users").document(uid)
            docPath = docRef.path

            val exists = resolveProfileExists(docRef, existingProfile, isOnline)
            val task = if (exists) {
                docRef.update(
                    mapOf(
                        "initialCashBalance" to cleanCash,
                        "initialBankBalance" to cleanBank,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "businessName" to (existingProfile?.businessName?.take(80).orEmpty()
                        .ifBlank { "UD. Nota Timbang Hasil Bumi" }),
                    "businessAddress" to existingProfile?.businessAddress?.take(160).orEmpty(),
                    "businessPhone" to existingProfile?.businessPhone?.take(30).orEmpty(),
                    "appsScriptUrl" to existingProfile?.appsScriptUrl?.take(300).orEmpty(),
                    "initialCashBalance" to cleanCash,
                    "initialBankBalance" to cleanBank,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload)
            }
            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.WRITE, docPath)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveAdminPin(
        adminPinHash: String,
        adminPinSalt: String,
        existingProfile: BusinessProfile?,
        isOnline: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanHash = adminPinHash.trim().take(128)
            val cleanSalt = adminPinSalt.trim().take(64)
            require(cleanHash.isNotEmpty() && cleanSalt.isNotEmpty()) { "Hash PIN tidak valid." }

            val docRef = db.collection("users").document(uid)
            docPath = docRef.path

            val exists = resolveProfileExists(docRef, existingProfile, isOnline)
            val task = if (exists) {
                docRef.update(
                    mapOf(
                        "adminPinHash" to cleanHash,
                        "adminPinSalt" to cleanSalt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "businessName" to (existingProfile?.businessName?.take(80).orEmpty()
                            .ifBlank { "UD. Nota Timbang Hasil Bumi" }),
                        "businessAddress" to existingProfile?.businessAddress?.take(160).orEmpty(),
                        "businessPhone" to existingProfile?.businessPhone?.take(30).orEmpty(),
                        "appsScriptUrl" to existingProfile?.appsScriptUrl?.take(300).orEmpty(),
                        "initialCashBalance" to (existingProfile?.initialCashBalance ?: 0.0).coerceAtLeast(0.0),
                        "initialBankBalance" to (existingProfile?.initialBankBalance ?: 0.0).coerceAtLeast(0.0),
                        "adminPinHash" to cleanHash,
                        "adminPinSalt" to cleanSalt,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.WRITE, docPath)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveWeighingOnlyMode(
        weighingOnlyMode: Boolean,
        existingProfile: BusinessProfile?,
        isOnline: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val exists = resolveProfileExists(docRef, existingProfile, isOnline)
            val task = if (exists) {
                docRef.update(
                    mapOf(
                        "weighingOnlyMode" to weighingOnlyMode,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "businessName" to (existingProfile?.businessName?.take(80).orEmpty()
                            .ifBlank { "UD. Nota Timbang Hasil Bumi" }),
                        "businessAddress" to existingProfile?.businessAddress?.take(160).orEmpty(),
                        "businessPhone" to existingProfile?.businessPhone?.take(30).orEmpty(),
                        "appsScriptUrl" to existingProfile?.appsScriptUrl?.take(300).orEmpty(),
                        "initialCashBalance" to (existingProfile?.initialCashBalance ?: 0.0).coerceAtLeast(0.0),
                        "initialBankBalance" to (existingProfile?.initialBankBalance ?: 0.0).coerceAtLeast(0.0),
                        "weighingOnlyMode" to weighingOnlyMode,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.WRITE, docPath)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeCommodities(userId: String): Flow<List<CommodityConfig>> = flow {
        require(userId.isNotBlank()) { "User ID kosong" }
        val colRef = db.collection("users").document(userId).collection("commodities")
        val path = colRef.path
        emitAll(
            colRef
                .orderBy("name", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CommodityConfig::class.java,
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

    suspend fun saveCommodityConfig(
        config: CommodityConfig,
        seedBatchIfEmpty: List<CommodityConfig>,
        isOnline: Boolean
    ): Result<CommodityConfig> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/commodities"
        return try {
            val uid = requireUserId()
            val cleanName = config.name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Nama barang wajib diisi." }
            require(config.sackThresholdKg > 0.0 && config.sackThresholdKg <= 10000.0) {
                "Batas berat per karung harus antara 0,1 sampai 10.000 kg."
            }
            require(config.autoSackTareKg in 0.0..50.0) {
                "Potongan karung otomatis harus antara 0 sampai 50 kg."
            }

            val colRef = db.collection("users").document(uid).collection("commodities")
            val batch = db.batch()

            // When user customizes for the first time, materialize the active default items too
            for (seed in seedBatchIfEmpty) {
                val seedId = buildCommodityDocId(seed.name)
                val seedRef = colRef.document(seedId)
                batch.set(
                    seedRef,
                    mapOf(
                        "userId" to uid,
                        "name" to seed.name.trim().take(80),
                        "sackThresholdKg" to seed.sackThresholdKg,
                        "autoSackTareKg" to seed.autoSackTareKg.coerceIn(0.0, 50.0),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val isExistingDoc = config.id.isNotBlank() && !config.id.startsWith("default_") && config.createdAt != null
            val targetDocId = when {
                isExistingDoc -> config.id
                config.id.startsWith("default_") -> buildCommodityDocId(config.id.removePrefix("default_"))
                else -> colRef.document().id
            }
            val docRef = colRef.document(targetDocId)
            docPath = docRef.path

            if (isExistingDoc) {
                batch.update(
                    docRef,
                    mapOf(
                        "name" to cleanName,
                        "sackThresholdKg" to config.sackThresholdKg,
                        "autoSackTareKg" to config.autoSackTareKg,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    docRef,
                    mapOf(
                        "userId" to uid,
                        "name" to cleanName,
                        "sackThresholdKg" to config.sackThresholdKg,
                        "autoSackTareKg" to config.autoSackTareKg,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val commitTask = batch.commit()
            if (isOnline) {
                commitTask.await()
            } else {
                commitTask.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.WRITE, docPath)
                }
            }

            Result.success(
                config.copy(
                    id = targetDocId,
                    userId = uid,
                    name = cleanName
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCommodityConfig(
        commodityId: String,
        seedRemainingIfEmpty: List<CommodityConfig>,
        isOnline: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/commodities/$commodityId"
        return try {
            val uid = requireUserId()
            val colRef = db.collection("users").document(uid).collection("commodities")
            val batch = db.batch()

            if (seedRemainingIfEmpty.isNotEmpty()) {
                for (seed in seedRemainingIfEmpty) {
                    val seedId = buildCommodityDocId(seed.name)
                    batch.set(
                        colRef.document(seedId),
                        mapOf(
                            "userId" to uid,
                            "name" to seed.name.trim().take(80),
                            "sackThresholdKg" to seed.sackThresholdKg,
                            "autoSackTareKg" to seed.autoSackTareKg.coerceIn(0.0, 50.0),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            } else if (commodityId.isNotBlank() && !commodityId.startsWith("default_")) {
                val docRef = colRef.document(commodityId)
                docPath = docRef.path
                batch.delete(docRef)
            }

            val commitTask = batch.commit()
            if (isOnline) {
                commitTask.await()
            } else {
                commitTask.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.DELETE, docPath)
                }
            }
            if (seedRemainingIfEmpty.isEmpty() && commodityId.isNotBlank() && !commodityId.startsWith("default_")) {
                writeTombstoneBestEffort(db, uid, SyncCollectionKeys.COMMODITIES, commodityId, isOnline)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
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

    fun observeSales(userId: String): Flow<List<SyncedSale>> = flow {
        require(userId.isNotBlank()) { "User ID kosong" }
        val colRef = db.collection("users").document(userId).collection("sales")
        val path = colRef.path
        emitAll(
            colRef
                .orderBy("saleDateMillis", Query.Direction.DESCENDING)
                .snapshots(MetadataChanges.INCLUDE)
                .map { querySnapshot ->
                    querySnapshot.documents.mapNotNull { doc ->
                        val item = doc.toObject(
                            SalesTransaction::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: return@mapNotNull null
                        SyncedSale(
                            sale = item,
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

    suspend fun saveTransaction(
        transaction: WeighingTransaction,
        knownSellers: Set<String>,
        knownCommodities: Set<String>,
        isOnline: Boolean,
        onCloudCommitted: () -> Unit = {}
    ): Result<WeighingTransaction> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions"
        return try {
            val uid = requireUserId()
            val cleanSeller = transaction.sellerName.trim().take(100)
            val cleanCommodity = transaction.commodityName.trim().take(80)
            val capacity = when (transaction.gridCapacity) {
                1L -> 1L
                10L -> 10L
                30L -> 30L
                else -> 300L
            }
            require(cleanSeller.isNotEmpty()) { "Nama penjual wajib diisi." }
            require(cleanCommodity.isNotEmpty()) { "Jenis barang wajib diisi." }
            require(transaction.weights.isNotEmpty() && transaction.weights.size <= capacity.toInt()) {
                "Minimal 1 kotak timbangan (maksimal $capacity) harus diisi."
            }
            require(transaction.weightCellIndices.size == transaction.weights.size) {
                "Data indeks kotak tidak cocok."
            }

            val txCol = db.collection("users").document(uid).collection("transactions")
            val docRef = txCol.document()
            docPath = docRef.path

            val payload = linkedMapOf<String, Any>(
                "userId" to uid,
                "transactionDateMillis" to transaction.transactionDateMillis,
                "sellerName" to cleanSeller,
                "commodityName" to cleanCommodity,
                "weights" to transaction.weights,
                "weightCellIndices" to transaction.weightCellIndices,
                "grossWeightKg" to transaction.grossWeightKg.coerceAtLeast(0.0),
                "sackCount" to transaction.sackCount.coerceIn(0L, 600L),
                "gridCapacity" to capacity,
                "sackTarePerSackKg" to transaction.sackTarePerSackKg.coerceIn(0.0, 50.0),
                "autoSackDeductionKg" to transaction.autoSackDeductionKg.coerceAtLeast(0.0),
                "deductionType" to transaction.resolvedDeductionType().name,
                "deductionValue" to transaction.deductionValue.coerceAtLeast(0.0),
                "deductionKg" to transaction.deductionKg.coerceAtLeast(0.0),
                "netWeightKg" to transaction.netWeightKg.coerceAtLeast(0.0),
                "pricePerKg" to transaction.pricePerKg.coerceAtLeast(0.0),
                "totalPrice" to transaction.totalPrice.coerceAtLeast(0.0),
                "cashPaid" to transaction.cashPaid.coerceAtLeast(0.0),
                "bankPaid" to transaction.bankPaid.coerceAtLeast(0.0),
                "unpaidAmount" to transaction.unpaidAmount.coerceAtLeast(0.0),
                "settledAmount" to transaction.settledAmount.coerceAtLeast(0.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            transaction.cashAccountId.trim().take(128).takeIf { it.isNotEmpty() }?.let {
                payload["cashAccountId"] = it
            }
            transaction.cashAccountName.trim().take(80).takeIf { it.isNotEmpty() }?.let {
                payload["cashAccountName"] = it
            }
            transaction.bankAccountId.trim().take(128).takeIf { it.isNotEmpty() }?.let {
                payload["bankAccountId"] = it
            }
            transaction.bankAccountName.trim().take(80).takeIf { it.isNotEmpty() }?.let {
                payload["bankAccountName"] = it
            }
            transaction.bankTransferDetail.trim().take(260).takeIf { it.isNotEmpty() }?.let {
                payload["bankTransferDetail"] = it
            }
            if (transaction.paymentAllocations.isNotEmpty()) {
                payload["paymentAllocations"] = transaction.paymentAllocations
                    .filter { it.amount > 0.0 }
                    .take(20)
                    .map { it.toFirestoreMap() }
            }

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
                commitTask.addOnSuccessListener { onCloudCommitted() }
                commitTask.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.CREATE, docPath)
                }
            }

            val savedModel = transaction.copy(
                id = docRef.id,
                userId = uid,
                sellerName = cleanSeller,
                commodityName = cleanCommodity,
                gridCapacity = capacity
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
            writeTombstoneBestEffort(db, uid, SyncCollectionKeys.TRANSACTIONS, transactionId, isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveSale(
        sale: SalesTransaction,
        knownBuyers: Set<String>,
        isOnline: Boolean,
        onCloudCommitted: () -> Unit = {}
    ): Result<SalesTransaction> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sales"
        return try {
            val uid = requireUserId()
            val cleanBuyer = sale.buyerName.trim().take(100)
            val cleanCommodity = sale.commodityName.trim().take(80)
            require(cleanBuyer.isNotEmpty()) { "Nama pembeli wajib diisi." }
            require(cleanCommodity.isNotEmpty()) { "Jenis barang wajib diisi." }
            require(sale.stockSoldKg > 0.0) { "Jumlah Jual Stok harus lebih dari 0 kg." }
            require(sale.actualSoldKg > 0.0) { "Berat Jual Asli harus lebih dari 0 kg." }

            val salesCol = db.collection("users").document(uid).collection("sales")
            val docRef = salesCol.document()
            docPath = docRef.path

            val payload = linkedMapOf<String, Any>(
                "userId" to uid,
                "saleDateMillis" to sale.saleDateMillis,
                "buyerName" to cleanBuyer,
                "commodityName" to cleanCommodity,
                "stockSoldKg" to sale.stockSoldKg,
                "actualSoldKg" to sale.actualSoldKg,
                "varianceKg" to sale.varianceKg,
                "sellPricePerKg" to sale.sellPricePerKg.coerceAtLeast(0.0),
                "totalRevenue" to sale.totalRevenue.coerceAtLeast(0.0),
                "fifoCostTotal" to sale.fifoCostTotal.coerceAtLeast(0.0),
                "fifoBreakdownSummary" to sale.fifoBreakdownSummary.take(1000),
                "profitAmount" to sale.profitAmount,
                "cashReceived" to sale.cashReceived.coerceAtLeast(0.0),
                "bankReceived" to sale.bankReceived.coerceAtLeast(0.0),
                "unpaidAmount" to sale.unpaidAmount.coerceAtLeast(0.0),
                "settledAmount" to sale.settledAmount.coerceAtLeast(0.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            sale.cashAccountId.trim().take(128).takeIf { it.isNotEmpty() }?.let {
                payload["cashAccountId"] = it
            }
            sale.cashAccountName.trim().take(80).takeIf { it.isNotEmpty() }?.let {
                payload["cashAccountName"] = it
            }
            sale.bankAccountId.trim().take(128).takeIf { it.isNotEmpty() }?.let {
                payload["bankAccountId"] = it
            }
            sale.bankAccountName.trim().take(80).takeIf { it.isNotEmpty() }?.let {
                payload["bankAccountName"] = it
            }
            sale.bankTransferDetail.trim().take(260).takeIf { it.isNotEmpty() }?.let {
                payload["bankTransferDetail"] = it
            }
            if (sale.paymentAllocations.isNotEmpty()) {
                payload["paymentAllocations"] = sale.paymentAllocations
                    .filter { it.amount > 0.0 }
                    .take(20)
                    .map { it.toFirestoreMap() }
            }

            if (sale.weights.isNotEmpty()) {
                require(sale.weights.size <= 300 && sale.weightCellIndices.size == sale.weights.size) {
                    "Data rincian timbangan penjualan tidak valid."
                }
                payload["weights"] = sale.weights
                payload["weightCellIndices"] = sale.weightCellIndices
                payload["grossWeightKg"] = sale.grossWeightKg.coerceAtLeast(0.0)
                payload["sackCount"] = sale.sackCount.coerceIn(0L, 600L)
                payload["sackTarePerSackKg"] = sale.sackTarePerSackKg.coerceIn(0.0, 50.0)
                payload["autoSackDeductionKg"] = sale.autoSackDeductionKg.coerceAtLeast(0.0)
                payload["deductionType"] = sale.resolvedDeductionType().name
                payload["deductionValue"] = sale.deductionValue.coerceAtLeast(0.0)
                payload["deductionKg"] = sale.deductionKg.coerceAtLeast(0.0)
            }

            val batch = db.batch()
            batch.set(docRef, payload)

            val buyerKey = cleanBuyer.lowercase(Locale("id", "ID"))
            if (buyerKey !in knownBuyers) {
                val buyerDocId = buildCatalogDocId(CatalogType.BUYER, cleanBuyer)
                val buyerRef = db.collection("users").document(uid)
                    .collection("catalog").document(buyerDocId)
                batch.set(
                    buyerRef,
                    mapOf(
                        "userId" to uid,
                        "entryType" to CatalogType.BUYER.name,
                        "name" to cleanBuyer,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val commitTask = batch.commit()
            if (isOnline) {
                commitTask.await()
            } else {
                commitTask.addOnSuccessListener { onCloudCommitted() }
                commitTask.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.CREATE, docPath)
                }
            }

            Result.success(
                sale.copy(
                    id = docRef.id,
                    userId = uid,
                    buyerName = cleanBuyer,
                    commodityName = cleanCommodity
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSale(saleId: String, isOnline: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sales/$saleId"
        return try {
            val uid = requireUserId()
            require(saleId.isNotBlank()) { "ID penjualan tidak valid." }
            val docRef = db.collection("users").document(uid)
                .collection("sales").document(saleId)
            docPath = docRef.path
            val deleteTask = docRef.delete()
            if (isOnline) {
                deleteTask.await()
            } else {
                deleteTask.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.DELETE, docPath)
                }
            }
            writeTombstoneBestEffort(db, uid, SyncCollectionKeys.SALES, saleId, isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeContacts(userId: String): Flow<List<CustomerContact>> = flow {
        require(userId.isNotBlank()) { "User ID kosong" }
        val colRef = db.collection("users").document(userId).collection("contacts")
        val path = colRef.path
        emitAll(
            colRef
                .orderBy("name", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CustomerContact::class.java,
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

    suspend fun saveContact(
        contact: CustomerContact,
        isOnline: Boolean
    ): Result<CustomerContact> = saveContactForWorkspace(
        ownerUid = auth.currentUser?.uid.orEmpty(),
        contact = contact,
        isOnline = isOnline
    )

    suspend fun saveContactForWorkspace(
        ownerUid: String,
        contact: CustomerContact,
        isOnline: Boolean
    ): Result<CustomerContact> {
        var docPath = "users/${ownerUid.ifBlank { "unauthenticated" }}/contacts"
        return try {
            requireUserId()
            val targetOwner = ownerUid.trim().ifBlank { requireUserId() }
            val cleanName = contact.name.trim().take(100)
            val cleanAddress = contact.address.trim().take(160)
            val cleanPhone = contact.phone.trim().take(30)
            val cleanReceivable = contact.initialReceivable.coerceAtLeast(0.0)
            val cleanPayable = contact.initialPayable.coerceAtLeast(0.0)
            val type = contact.resolvedContactType()
            val cleanStoreContactType = contact.explicitStoreContactType()?.name.orEmpty()
            require(cleanName.isNotEmpty()) { "Nama langganan wajib diisi." }

            val colRef = db.collection("users").document(targetOwner).collection("contacts")
            val isExisting = contact.id.isNotBlank()
            val docRef = if (isExisting) colRef.document(contact.id) else colRef.document()
            docPath = docRef.path

            val cleanBankName = contact.bankName.trim().take(60)
            val cleanBankAccountNumber = contact.bankAccountNumber.trim().take(40)
            val cleanBankAccountHolder = contact.bankAccountHolder.trim().take(100)
            val cleanExtraAddresses = contact.extraAddresses
                .map { it.trim().take(320) }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(20)
            val cleanVoiceAlias = contact.voiceAlias.trim().take(100)
            val cleanVoiceSignature = contact.voiceSignature.trim().take(600)

            val task = if (isExisting) {
                docRef.update(
                    mapOf(
                        "contactType" to type.name,
                        "storeContactType" to cleanStoreContactType,
                        "name" to cleanName,
                        "address" to cleanAddress,
                        "phone" to cleanPhone,
                        "initialReceivable" to cleanReceivable,
                        "initialPayable" to cleanPayable,
                        "bankName" to cleanBankName,
                        "bankAccountNumber" to cleanBankAccountNumber,
                        "bankAccountHolder" to cleanBankAccountHolder,
                        "extraAddresses" to cleanExtraAddresses,
                        "voiceAlias" to cleanVoiceAlias,
                        "voiceSignature" to cleanVoiceSignature,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                docRef.set(
                    mapOf(
                        "userId" to targetOwner,
                        "contactType" to type.name,
                        "storeContactType" to cleanStoreContactType,
                        "name" to cleanName,
                        "address" to cleanAddress,
                        "phone" to cleanPhone,
                        "initialReceivable" to cleanReceivable,
                        "initialPayable" to cleanPayable,
                        "bankName" to cleanBankName,
                        "bankAccountNumber" to cleanBankAccountNumber,
                        "bankAccountHolder" to cleanBankAccountHolder,
                        "extraAddresses" to cleanExtraAddresses,
                        "voiceAlias" to cleanVoiceAlias,
                        "voiceSignature" to cleanVoiceSignature,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.WRITE, docPath)
                }
            }
            Result.success(
                contact.copy(
                    id = docRef.id,
                    userId = targetOwner,
                    contactType = type.name,
                    storeContactType = cleanStoreContactType,
                    name = cleanName,
                    address = cleanAddress,
                    phone = cleanPhone,
                    initialReceivable = cleanReceivable,
                    initialPayable = cleanPayable,
                    bankName = cleanBankName,
                    bankAccountNumber = cleanBankAccountNumber,
                    bankAccountHolder = cleanBankAccountHolder,
                    extraAddresses = cleanExtraAddresses,
                    voiceAlias = cleanVoiceAlias,
                    voiceSignature = cleanVoiceSignature
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun appendCustomerExtraAddress(
        ownerUid: String,
        contact: CustomerContact,
        newExtraAddress: com.example.data.model.CustomerExtraAddress,
        isOnline: Boolean
    ): Result<CustomerContact> {
        var docPath = "users/$ownerUid/contacts/${contact.id}"
        return try {
            requireUserId()
            require(ownerUid.isNotBlank() && contact.id.isNotBlank()) { "Data pelanggan tidak valid." }
            val encoded = newExtraAddress.encode()
            require(encoded.isNotBlank() && newExtraAddress.address.isNotBlank()) { "Alamat pengiriman wajib diisi." }
            val updatedList = (contact.extraAddresses + encoded)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(20)
            val docRef = db.collection("users").document(ownerUid)
                .collection("contacts").document(contact.id)
            docPath = docRef.path
            val task = docRef.update(
                mapOf(
                    "extraAddresses" to updatedList,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.WRITE, docPath)
                }
            }
            Result.success(contact.copy(extraAddresses = updatedList))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteContact(contactId: String, isOnline: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/contacts/$contactId"
        return try {
            val uid = requireUserId()
            require(contactId.isNotBlank()) { "ID kontak tidak valid." }
            val docRef = db.collection("users").document(uid)
                .collection("contacts").document(contactId)
            docPath = docRef.path
            val task = docRef.delete()
            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.DELETE, docPath)
                }
            }
            writeTombstoneBestEffort(db, uid, SyncCollectionKeys.CONTACTS, contactId, isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeDebtEntries(userId: String): Flow<List<DebtLedgerEntry>> = flow {
        require(userId.isNotBlank()) { "User ID kosong" }
        val colRef = db.collection("users").document(userId).collection("debtEntries")
        val path = colRef.path
        emitAll(
            colRef
                .orderBy("entryDateMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DebtLedgerEntry::class.java,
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

    suspend fun saveDebtEntry(
        entry: DebtLedgerEntry,
        allocations: List<com.example.domain.PlannedNoteAllocation> = emptyList(),
        isOnline: Boolean
    ): Result<DebtLedgerEntry> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/debtEntries"
        return try {
            val uid = requireUserId()
            val cleanName = entry.contactName.trim().take(100)
            val cleanNote = entry.note.trim().take(160)
            val contactType = entry.resolvedContactType()
            val entryType = entry.resolvedEntryType()
            val paymentMethod = entry.resolvedPaymentMethod()
            require(cleanName.isNotEmpty()) { "Nama nasabah/buyer wajib diisi." }
            require(entry.amount > 0.0) { "Nominal pembayaran/penerimaan harus lebih dari Rp 0." }

            val userRef = db.collection("users").document(uid)
            val colRef = userRef.collection("debtEntries")
            val docRef = colRef.document()
            docPath = docRef.path

            val validAllocations = allocations.filter { it.note.noteId.isNotBlank() && it.allocatedAmount > 0.5 }
            val encodedAllocations = validAllocations.map {
                NoteAllocationRecord(it.note.noteId, it.allocatedAmount).encode()
            }

            val payload = linkedMapOf<String, Any>(
                "userId" to uid,
                "contactType" to contactType.name,
                "contactName" to cleanName,
                "entryType" to entryType.name,
                "paymentMethod" to paymentMethod.name,
                "amount" to entry.amount,
                "entryDateMillis" to entry.entryDateMillis.coerceAtLeast(0L),
                "note" to cleanNote,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (encodedAllocations.isNotEmpty()) {
                payload["noteAllocations"] = encodedAllocations
            }
            entry.accountId.trim().take(128).takeIf { it.isNotEmpty() }?.let {
                payload["accountId"] = it
            }
            entry.accountName.trim().take(80).takeIf { it.isNotEmpty() }?.let {
                payload["accountName"] = it
            }
            entry.bankTransferDetail.trim().take(260).takeIf { it.isNotEmpty() }?.let {
                payload["bankTransferDetail"] = it
            }
            val cleanSourceModule = entry.sourceModule.trim().uppercase(Locale.US)
                .takeIf { it == "HASIL_BUMI" || it == "TOKO_BARANG" } ?: "HASIL_BUMI"
            payload["sourceModule"] = cleanSourceModule
            entry.relatedOrderId.trim().take(128).takeIf { it.isNotEmpty() }?.let {
                payload["relatedOrderId"] = it
            }

            val batch = db.batch()
            batch.set(docRef, payload)

            validAllocations.forEach { alloc ->
                val noteCol = alloc.note.collectionName.ifBlank {
                    if (alloc.note.isPurchase) "transactions" else "sales"
                }
                val noteRef = userRef.collection(noteCol).document(alloc.note.noteId)
                val nextUnpaid = alloc.remainingAfter.coerceAtLeast(0.0)
                val nextSettled = (alloc.note.currentSettled + alloc.allocatedAmount).coerceAtLeast(0.0)
                batch.update(
                    noteRef,
                    mapOf(
                        "unpaidAmount" to nextUnpaid,
                        "settledAmount" to nextSettled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val task = batch.commit()
            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.CREATE, docPath)
                }
            }
            Result.success(
                entry.copy(
                    id = docRef.id,
                    userId = uid,
                    contactType = contactType.name,
                    contactName = cleanName,
                    entryType = entryType.name,
                    paymentMethod = paymentMethod.name,
                    note = cleanNote,
                    noteAllocations = encodedAllocations
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun applyCrossNoteOffset(
        plan: CrossNoteOffsetPlan,
        isOnline: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/crossNoteOffset"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            val payableRef = userRef.collection(plan.payableNote.kind.collectionName)
                .document(plan.payableNote.id)
            val receivableRef = userRef.collection(plan.receivableNote.kind.collectionName)
                .document(plan.receivableNote.id)
            docPath = "${payableRef.path} <-> ${receivableRef.path}"

            val batch = db.batch()
            batch.update(
                payableRef,
                mapOf(
                    "unpaidAmount" to plan.payableNextUnpaid.coerceAtLeast(0.0),
                    "settledAmount" to plan.payableNextSettled.coerceAtLeast(0.0),
                    "noteOffsets" to plan.payableNextOffsets.take(30).map { it.toFirestoreMap() },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                receivableRef,
                mapOf(
                    "unpaidAmount" to plan.receivableNextUnpaid.coerceAtLeast(0.0),
                    "settledAmount" to plan.receivableNextSettled.coerceAtLeast(0.0),
                    "noteOffsets" to plan.receivableNextOffsets.take(30).map { it.toFirestoreMap() },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val task = batch.commit()
            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.UPDATE, docPath)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteDebtEntry(
        entry: DebtLedgerEntry,
        purchases: List<WeighingTransaction>,
        sales: List<SalesTransaction>,
        isOnline: Boolean,
        storePurchases: List<StorePurchase> = emptyList(),
        storeSales: List<StoreSale> = emptyList()
    ): Result<Unit> {
        val entryId = entry.id
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/debtEntries/$entryId"
        return try {
            val uid = requireUserId()
            require(entryId.isNotBlank()) { "ID mutasi tidak valid." }
            val userRef = db.collection("users").document(uid)
            val docRef = userRef.collection("debtEntries").document(entryId)
            docPath = docRef.path

            val parsedAllocations = entry.parsedNoteAllocations()
            val batch = db.batch()
            batch.delete(docRef)

            if (parsedAllocations.isNotEmpty()) {
                val purchaseById = purchases.associateBy { it.id }
                val saleById = sales.associateBy { it.id }
                val storePurchaseById = storePurchases.associateBy { it.id }
                val storeSaleById = storeSales.associateBy { it.id }

                parsedAllocations.forEach { alloc ->
                    val tx = purchaseById[alloc.noteId]
                    val sale = saleById[alloc.noteId]
                    val sp = storePurchaseById[alloc.noteId]
                    val ss = storeSaleById[alloc.noteId]

                    when {
                        tx != null -> {
                            val maxObligation = (tx.totalPrice - tx.cashPaid - tx.bankPaid - tx.totalOffsetAmount).coerceAtLeast(0.0)
                            val revert = minOf(alloc.amount, (tx.settledAmount - tx.totalOffsetAmount).coerceAtLeast(0.0))
                            if (revert > 0.005) {
                                val nextSettled = (tx.settledAmount - revert).coerceAtLeast(0.0)
                                val nextUnpaid = (tx.unpaidAmount + revert).coerceIn(0.0, maxObligation)
                                batch.update(
                                    userRef.collection("transactions").document(tx.id),
                                    mapOf(
                                        "unpaidAmount" to nextUnpaid,
                                        "settledAmount" to nextSettled,
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                        }

                        sale != null -> {
                            val maxObligation = (sale.totalRevenue - sale.cashReceived - sale.bankReceived - sale.totalOffsetAmount).coerceAtLeast(0.0)
                            val revert = minOf(alloc.amount, (sale.settledAmount - sale.totalOffsetAmount).coerceAtLeast(0.0))
                            if (revert > 0.005) {
                                val nextSettled = (sale.settledAmount - revert).coerceAtLeast(0.0)
                                val nextUnpaid = (sale.unpaidAmount + revert).coerceIn(0.0, maxObligation)
                                batch.update(
                                    userRef.collection("sales").document(sale.id),
                                    mapOf(
                                        "unpaidAmount" to nextUnpaid,
                                        "settledAmount" to nextSettled,
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                        }

                        sp != null -> {
                            val maxObligation = (sp.totalAmount - sp.cashPaid - sp.bankPaid - sp.totalOffsetAmount).coerceAtLeast(0.0)
                            val revert = minOf(alloc.amount, (sp.settledAmount - sp.totalOffsetAmount).coerceAtLeast(0.0))
                            if (revert > 0.005) {
                                val nextSettled = (sp.settledAmount - revert).coerceAtLeast(0.0)
                                val nextUnpaid = (sp.unpaidAmount + revert).coerceIn(0.0, maxObligation)
                                batch.update(
                                    userRef.collection("storePurchases").document(sp.id),
                                    mapOf(
                                        "unpaidAmount" to nextUnpaid,
                                        "settledAmount" to nextSettled,
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                        }

                        ss != null -> {
                            val maxObligation = (ss.totalAmount - ss.cashReceived - ss.bankReceived - ss.totalOffsetAmount).coerceAtLeast(0.0)
                            val revert = minOf(alloc.amount, (ss.settledAmount - ss.totalOffsetAmount).coerceAtLeast(0.0))
                            if (revert > 0.005) {
                                val nextSettled = (ss.settledAmount - revert).coerceAtLeast(0.0)
                                val nextUnpaid = (ss.unpaidAmount + revert).coerceIn(0.0, maxObligation)
                                batch.update(
                                    userRef.collection("storeSales").document(ss.id),
                                    mapOf(
                                        "unpaidAmount" to nextUnpaid,
                                        "settledAmount" to nextSettled,
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                        }
                    }
                }
            }

            val task = batch.commit()
            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.DELETE, docPath)
                }
            }
            writeTombstoneBestEffort(db, uid, SyncCollectionKeys.DEBT_ENTRIES, entryId, isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeDevices(userId: String): Flow<List<DeviceAccess>> = flow {
        require(userId.isNotBlank()) { "User ID kosong" }
        val colRef = db.collection("users").document(userId).collection("devices")
        val path = colRef.path
        emitAll(
            colRef
                .orderBy("lastActiveMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DeviceAccess::class.java,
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

    suspend fun upsertDeviceAccess(
        deviceId: String,
        deviceName: String,
        role: DeviceRole,
        existsInCloud: Boolean,
        isOnline: Boolean,
        allowEceran: Boolean = true
    ): Result<DeviceAccess> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/devices/$deviceId"
        return try {
            val uid = requireUserId()
            val cleanId = deviceId.trim().take(64)
            val cleanName = deviceName.trim().take(80).ifBlank { "Perangkat Android" }
            require(cleanId.isNotEmpty()) { "ID perangkat tidak valid." }

            val now = System.currentTimeMillis()
            val docRef = db.collection("users").document(uid)
                .collection("devices").document(cleanId)
            docPath = docRef.path

            val task = if (existsInCloud) {
                docRef.update(
                    mapOf(
                        "deviceName" to cleanName,
                        "role" to role.name,
                        "allowEceran" to allowEceran,
                        "lastActiveMillis" to now,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "deviceId" to cleanId,
                        "deviceName" to cleanName,
                        "role" to role.name,
                        "allowEceran" to allowEceran,
                        "lastActiveMillis" to now,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.WRITE, docPath)
                }
            }
            Result.success(
                DeviceAccess(
                    id = cleanId,
                    userId = uid,
                    deviceId = cleanId,
                    deviceName = cleanName,
                    role = role.name,
                    allowEceran = allowEceran,
                    lastActiveMillis = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteDeviceAccess(deviceId: String, isOnline: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/devices/$deviceId"
        return try {
            val uid = requireUserId()
            require(deviceId.isNotBlank()) { "ID perangkat tidak valid." }
            val docRef = db.collection("users").document(uid)
                .collection("devices").document(deviceId)
            docPath = docRef.path
            val task = docRef.delete()
            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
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

    fun observeWeighingDrafts(userId: String): Flow<List<SyncedWeighingDraft>> = flow {
        require(userId.isNotBlank()) { "User ID kosong" }
        val colRef = db.collection("users").document(userId).collection("weighingDrafts")
        val path = colRef.path
        emitAll(
            colRef
                .orderBy("weighingDateMillis", Query.Direction.DESCENDING)
                .snapshots(MetadataChanges.INCLUDE)
                .map { querySnapshot ->
                    querySnapshot.documents.mapNotNull { doc ->
                        val item = doc.toObject(
                            WeighingDraft::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: return@mapNotNull null
                        SyncedWeighingDraft(
                            draft = item,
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

    suspend fun saveWeighingDraft(
        draft: WeighingDraft,
        isOnline: Boolean,
        workspaceUid: String = ""
    ): Result<WeighingDraft> {
        var docPath = "users/${workspaceUid.ifBlank { auth.currentUser?.uid ?: "unauthenticated" }}/weighingDrafts"
        return try {
            val authUid = requireUserId()
            val uid = workspaceUid.ifBlank { authUid }
            val kind = draft.resolvedDraftKind()
            val capacity = kind.defaultGridCapacity
            val cleanParty = draft.partyName.trim().take(100)
            val cleanCommodity = draft.commodityName.trim().take(80)
            val cleanNote = draft.note.trim().take(160)
            val cleanDeviceId = draft.createdByDeviceId.trim().take(128)
            val cleanDeviceName = draft.createdByDeviceName.trim().take(80)
            require(cleanParty.isNotEmpty()) { "Nama orang / pihak wajib diisi." }
            require(cleanCommodity.isNotEmpty()) { "Jenis barang wajib diisi." }
            val maxWeights = when (kind) {
                com.example.data.model.StaffDraftKind.ECERAN -> 1
                com.example.data.model.StaffDraftKind.NOTA_30 -> 30
                com.example.data.model.StaffDraftKind.NOTA_300 -> 300
            }
            require(draft.weights.isNotEmpty() && draft.weights.size <= maxWeights) {
                "Minimal 1 kotak timbangan (maksimal $maxWeights) harus diisi."
            }
            require(draft.weightCellIndices.size == draft.weights.size) {
                "Data indeks kotak tidak cocok."
            }

            val colRef = db.collection("users").document(uid).collection("weighingDrafts")
            val docRef = colRef.document()
            docPath = docRef.path

            val payload = linkedMapOf<String, Any>(
                "userId" to uid,
                "draftKind" to kind.name,
                "gridCapacity" to capacity,
                "weighingDateMillis" to draft.weighingDateMillis.coerceAtLeast(0L),
                "partyName" to cleanParty,
                "commodityName" to cleanCommodity,
                "note" to cleanNote,
                "weights" to draft.weights,
                "weightCellIndices" to draft.weightCellIndices,
                "grossWeightKg" to draft.grossWeightKg.coerceAtLeast(0.0),
                "sackCount" to draft.sackCount.coerceIn(0L, 600L),
                "sackTarePerSackKg" to draft.sackTarePerSackKg.coerceIn(0.0, 50.0),
                "autoSackDeductionKg" to draft.autoSackDeductionKg.coerceAtLeast(0.0),
                "netAfterSackKg" to draft.netAfterSackKg.coerceAtLeast(0.0),
                "createdByDeviceId" to cleanDeviceId,
                "createdByDeviceName" to cleanDeviceName,
                "staffEditCount" to 0L,
                "editedAtMillis" to 0L,
                "editedByDeviceName" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (kind == com.example.data.model.StaffDraftKind.ECERAN) {
                payload["deductionType"] = draft.resolvedDeductionType().name
                payload["deductionValue"] = draft.deductionValue.coerceAtLeast(0.0)
                payload["deductionKg"] = draft.deductionKg.coerceAtLeast(0.0)
                payload["netWeightKg"] = draft.effectiveNetWeightKg().coerceAtLeast(0.0)
                payload["pricePerKg"] = draft.pricePerKg.coerceAtLeast(0.0)
                payload["totalPrice"] = draft.totalPrice.coerceAtLeast(0.0)
                payload["cashPaid"] = draft.cashPaid.coerceAtLeast(0.0)
                payload["bankPaid"] = draft.bankPaid.coerceAtLeast(0.0)
                payload["unpaidAmount"] = draft.unpaidAmount.coerceAtLeast(0.0)
                payload["settledAmount"] = draft.settledAmount.coerceAtLeast(0.0)
            }

            val task = docRef.set(payload)
            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.CREATE, docPath)
                }
            }

            Result.success(
                draft.copy(
                    id = docRef.id,
                    userId = uid,
                    draftKind = kind.name,
                    gridCapacity = capacity,
                    partyName = cleanParty,
                    commodityName = cleanCommodity,
                    note = cleanNote,
                    createdByDeviceId = cleanDeviceId,
                    createdByDeviceName = cleanDeviceName,
                    staffEditCount = 0L,
                    editedAtMillis = 0L,
                    editedByDeviceName = "",
                    originalSnapshot = null
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateWeighingDraftWithStaffEdit(
        originalDraft: WeighingDraft,
        editedDraft: WeighingDraft,
        editedByDeviceName: String,
        isOnline: Boolean,
        workspaceUid: String = ""
    ): Result<WeighingDraft> {
        val draftId = originalDraft.id
        var docPath = "users/${workspaceUid.ifBlank { auth.currentUser?.uid ?: "unauthenticated" }}/weighingDrafts/$draftId"
        return try {
            val authUid = requireUserId()
            val uid = workspaceUid.ifBlank { authUid }
            require(draftId.isNotBlank()) { "ID draf tidak valid." }
            require(originalDraft.canBeEditedByStaff()) {
                "Nota ini sudah tidak dapat diubah."
            }
            val kind = originalDraft.resolvedDraftKind()
            val cleanParty = editedDraft.partyName.trim().take(100)
            val cleanCommodity = editedDraft.commodityName.trim().take(80)
            val cleanNote = editedDraft.note.trim().take(160)
            val cleanEditorName = editedByDeviceName.trim().take(80)
            require(cleanParty.isNotEmpty()) { "Nama orang / pihak wajib diisi." }
            require(cleanCommodity.isNotEmpty()) { "Jenis barang wajib diisi." }
            val maxWeights = when (kind) {
                com.example.data.model.StaffDraftKind.ECERAN -> 1
                com.example.data.model.StaffDraftKind.NOTA_30 -> 30
                com.example.data.model.StaffDraftKind.NOTA_300 -> 300
            }
            require(editedDraft.weights.isNotEmpty() && editedDraft.weights.size <= maxWeights) {
                "Minimal 1 kotak timbangan (maksimal $maxWeights) harus diisi."
            }
            require(editedDraft.weightCellIndices.size == editedDraft.weights.size) {
                "Data indeks kotak tidak cocok."
            }

            val snapshot = originalDraft.captureOriginalSnapshot()
            val nowMillis = System.currentTimeMillis()
            val docRef = db.collection("users").document(uid)
                .collection("weighingDrafts").document(draftId)
            docPath = docRef.path

            val updates = linkedMapOf<String, Any>(
                "weighingDateMillis" to editedDraft.weighingDateMillis.coerceAtLeast(0L),
                "partyName" to cleanParty,
                "commodityName" to cleanCommodity,
                "note" to cleanNote,
                "weights" to editedDraft.weights,
                "weightCellIndices" to editedDraft.weightCellIndices,
                "grossWeightKg" to editedDraft.grossWeightKg.coerceAtLeast(0.0),
                "sackCount" to editedDraft.sackCount.coerceIn(0L, 600L),
                "sackTarePerSackKg" to editedDraft.sackTarePerSackKg.coerceIn(0.0, 50.0),
                "autoSackDeductionKg" to editedDraft.autoSackDeductionKg.coerceAtLeast(0.0),
                "netAfterSackKg" to editedDraft.netAfterSackKg.coerceAtLeast(0.0),
                "staffEditCount" to 1L,
                "editedAtMillis" to nowMillis,
                "editedByDeviceName" to cleanEditorName,
                "originalSnapshot" to snapshot.toFirestoreMap(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (kind == com.example.data.model.StaffDraftKind.ECERAN) {
                updates["deductionType"] = editedDraft.resolvedDeductionType().name
                updates["deductionValue"] = editedDraft.deductionValue.coerceAtLeast(0.0)
                updates["deductionKg"] = editedDraft.deductionKg.coerceAtLeast(0.0)
                updates["netWeightKg"] = editedDraft.effectiveNetWeightKg().coerceAtLeast(0.0)
                updates["pricePerKg"] = editedDraft.pricePerKg.coerceAtLeast(0.0)
                updates["totalPrice"] = editedDraft.totalPrice.coerceAtLeast(0.0)
                updates["cashPaid"] = editedDraft.cashPaid.coerceAtLeast(0.0)
                updates["bankPaid"] = editedDraft.bankPaid.coerceAtLeast(0.0)
                updates["unpaidAmount"] = editedDraft.unpaidAmount.coerceAtLeast(0.0)
                updates["settledAmount"] = editedDraft.settledAmount.coerceAtLeast(0.0)
            }

            val task = docRef.update(updates)
            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.UPDATE, docPath)
                }
            }

            Result.success(
                editedDraft.copy(
                    id = draftId,
                    userId = uid,
                    draftKind = kind.name,
                    gridCapacity = kind.defaultGridCapacity,
                    partyName = cleanParty,
                    commodityName = cleanCommodity,
                    note = cleanNote,
                    createdByDeviceId = originalDraft.createdByDeviceId,
                    createdByDeviceName = originalDraft.createdByDeviceName,
                    staffEditCount = 1L,
                    editedAtMillis = nowMillis,
                    editedByDeviceName = cleanEditorName,
                    originalSnapshot = snapshot
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteWeighingDraft(draftId: String, isOnline: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/weighingDrafts/$draftId"
        return try {
            val uid = requireUserId()
            require(draftId.isNotBlank()) { "ID draf timbangan tidak valid." }
            val docRef = db.collection("users").document(uid)
                .collection("weighingDrafts").document(draftId)
            docPath = docRef.path
            val task = docRef.delete()
            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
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

    fun observeExpenses(userId: String): Flow<List<SyncedExpenseEntry>> = flow {
        require(userId.isNotBlank()) { "User ID kosong" }
        val colRef = db.collection("users").document(userId).collection("expenses")
        val path = colRef.path
        emitAll(
            colRef
                .orderBy("expenseDateMillis", Query.Direction.DESCENDING)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        val item = doc.toObject(
                            ExpenseEntry::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: return@mapNotNull null
                        SyncedExpenseEntry(
                            expense = item,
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

    suspend fun saveExpense(
        entry: ExpenseEntry,
        knownCategories: Set<String>,
        isOnline: Boolean,
        onCloudCommitted: () -> Unit = {}
    ): Result<ExpenseEntry> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/expenses"
        return try {
            val uid = requireUserId()
            val cleanCategory = entry.categoryName.trim().take(80)
            val cleanNote = entry.note.trim().take(160)
            val cleanMethod = entry.resolvedPaymentMethod().name
            require(cleanCategory.isNotEmpty()) { "Peruntukan pengeluaran wajib diisi." }
            require(entry.amount > 0.0) { "Nominal pengeluaran harus lebih dari 0." }

            val colRef = db.collection("users").document(uid).collection("expenses")
            val docRef = colRef.document()
            docPath = docRef.path

            val payload = linkedMapOf<String, Any>(
                "userId" to uid,
                "expenseDateMillis" to entry.expenseDateMillis.coerceAtLeast(0L),
                "categoryName" to cleanCategory,
                "amount" to entry.amount,
                "paymentMethod" to cleanMethod,
                "note" to cleanNote,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val cleanAccountId = entry.accountId.trim().take(128)
            val cleanAccountName = entry.accountName.trim().take(80)
            if (cleanAccountId.isNotEmpty()) payload["accountId"] = cleanAccountId
            if (cleanAccountName.isNotEmpty()) payload["accountName"] = cleanAccountName

            val batch = db.batch()
            batch.set(docRef, payload)

            val catKey = cleanCategory.lowercase(Locale("id", "ID"))
            if (catKey !in knownCategories) {
                val catDocId = buildCatalogDocId(CatalogType.EXPENSE_CATEGORY, cleanCategory)
                val catRef = db.collection("users").document(uid)
                    .collection("catalog").document(catDocId)
                batch.set(
                    catRef,
                    mapOf(
                        "userId" to uid,
                        "entryType" to CatalogType.EXPENSE_CATEGORY.name,
                        "name" to cleanCategory,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val commitTask = batch.commit()
            if (isOnline) {
                commitTask.await()
            } else {
                commitTask.addOnSuccessListener { onCloudCommitted() }
                commitTask.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.CREATE, docPath)
                }
            }

            Result.success(
                entry.copy(
                    id = docRef.id,
                    userId = uid,
                    categoryName = cleanCategory,
                    paymentMethod = cleanMethod,
                    note = cleanNote,
                    accountId = cleanAccountId,
                    accountName = cleanAccountName
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateExpense(
        entry: ExpenseEntry,
        knownCategories: Set<String>,
        isOnline: Boolean,
        onCloudCommitted: () -> Unit = {}
    ): Result<ExpenseEntry> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/expenses/${entry.id}"
        return try {
            val uid = requireUserId()
            require(entry.id.isNotBlank()) { "ID pengeluaran tidak valid." }
            val cleanCategory = entry.categoryName.trim().take(80)
            val cleanNote = entry.note.trim().take(160)
            val cleanMethod = entry.resolvedPaymentMethod().name
            val cleanAccountId = entry.accountId.trim().take(128)
            val cleanAccountName = entry.accountName.trim().take(80)
            require(cleanCategory.isNotEmpty()) { "Peruntukan pengeluaran wajib diisi." }
            require(entry.amount > 0.0) { "Nominal pengeluaran harus lebih dari 0." }

            val docRef = db.collection("users").document(uid)
                .collection("expenses").document(entry.id)
            docPath = docRef.path

            val updates = linkedMapOf<String, Any>(
                "expenseDateMillis" to entry.expenseDateMillis.coerceAtLeast(0L),
                "categoryName" to cleanCategory,
                "amount" to entry.amount,
                "paymentMethod" to cleanMethod,
                "note" to cleanNote,
                "accountId" to cleanAccountId,
                "accountName" to cleanAccountName,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.update(docRef, updates)

            val catKey = cleanCategory.lowercase(Locale("id", "ID"))
            if (catKey !in knownCategories) {
                val catDocId = buildCatalogDocId(CatalogType.EXPENSE_CATEGORY, cleanCategory)
                val catRef = db.collection("users").document(uid)
                    .collection("catalog").document(catDocId)
                batch.set(
                    catRef,
                    mapOf(
                        "userId" to uid,
                        "entryType" to CatalogType.EXPENSE_CATEGORY.name,
                        "name" to cleanCategory,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val commitTask = batch.commit()
            if (isOnline) {
                commitTask.await()
            } else {
                commitTask.addOnSuccessListener { onCloudCommitted() }
                commitTask.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.UPDATE, docPath)
                }
            }

            Result.success(
                entry.copy(
                    userId = uid,
                    categoryName = cleanCategory,
                    paymentMethod = cleanMethod,
                    note = cleanNote
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(expenseId: String, isOnline: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/expenses/$expenseId"
        return try {
            val uid = requireUserId()
            require(expenseId.isNotBlank()) { "ID pengeluaran tidak valid." }
            val docRef = db.collection("users").document(uid)
                .collection("expenses").document(expenseId)
            docPath = docRef.path
            val task = docRef.delete()
            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.DELETE, docPath)
                }
            }
            writeTombstoneBestEffort(db, uid, SyncCollectionKeys.EXPENSES, expenseId, isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeCashJournals(userId: String): Flow<List<SyncedCashJournalEntry>> = flow {
        require(userId.isNotBlank()) { "User ID kosong" }
        val colRef = db.collection("users").document(userId).collection("cashJournals")
        val path = colRef.path
        emitAll(
            colRef.orderBy("entryDateMillis", Query.Direction.DESCENDING)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        val parsed = runCatching {
                            doc.toObject(
                                CashJournalEntry::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        }.getOrNull() ?: return@mapNotNull null
                        SyncedCashJournalEntry(
                            entry = parsed.copy(id = doc.id),
                            pendingSync = doc.metadata.hasPendingWrites()
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    throw (firestoreError ?: error)
                }
        )
    }

    suspend fun saveCashJournal(
        entry: CashJournalEntry,
        isOnline: Boolean,
        onCloudCommitted: () -> Unit = {}
    ): Result<CashJournalEntry> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cashJournals"
        return try {
            val uid = requireUserId()
            require(entry.amount.isFinite() && entry.amount > 0.0) { "Nominal jurnal harus lebih dari 0." }
            val resolvedType = entry.resolvedEntryType()
            val resolvedAccount = if (resolvedType.isTransfer) {
                CashJournalAccount.BOTH
            } else {
                val parsed = entry.resolvedAccount()
                if (parsed == CashJournalAccount.BOTH) CashJournalAccount.CASH else parsed
            }
            val cleanNote = entry.note.trim().take(160)
            val dateMillis = entry.entryDateMillis.coerceAtLeast(0L)
            val cleanFromId = entry.fromAccountId.trim().take(128)
            val cleanFromName = entry.fromAccountName.trim().take(80)
            val cleanToId = entry.toAccountId.trim().take(128)
            val cleanToName = entry.toAccountName.trim().take(80)
            val cleanIncomeCategory = entry.incomeCategory.trim().take(80)

            if (resolvedType == CashJournalType.ACCOUNT_TRANSFER) {
                require(cleanFromId.isNotEmpty() && cleanToId.isNotEmpty() && cleanFromId != cleanToId) {
                    "Akun asal dan akun tujuan pindah saldo harus dipilih dan tidak boleh sama."
                }
            }

            val docRef = db.collection("users").document(uid)
                .collection("cashJournals").document()
            docPath = docRef.path

            val payload = linkedMapOf<String, Any>(
                "userId" to uid,
                "entryDateMillis" to dateMillis,
                "entryType" to resolvedType.name,
                "account" to resolvedAccount.name,
                "amount" to entry.amount,
                "note" to cleanNote,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanFromId.isNotEmpty()) payload["fromAccountId"] = cleanFromId
            if (cleanFromName.isNotEmpty()) payload["fromAccountName"] = cleanFromName
            if (cleanToId.isNotEmpty()) payload["toAccountId"] = cleanToId
            if (cleanToName.isNotEmpty()) payload["toAccountName"] = cleanToName
            if (cleanIncomeCategory.isNotEmpty()) payload["incomeCategory"] = cleanIncomeCategory

            val task = docRef.set(payload)
            if (isOnline) {
                task.await()
            } else {
                task.addOnSuccessListener { onCloudCommitted() }
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.CREATE, docPath)
                }
            }

            Result.success(
                entry.copy(
                    id = docRef.id,
                    userId = uid,
                    entryDateMillis = dateMillis,
                    entryType = resolvedType.name,
                    account = resolvedAccount.name,
                    note = cleanNote,
                    fromAccountId = cleanFromId,
                    fromAccountName = cleanFromName,
                    toAccountId = cleanToId,
                    toAccountName = cleanToName,
                    incomeCategory = cleanIncomeCategory
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCashJournal(
        entry: CashJournalEntry,
        isOnline: Boolean,
        onCloudCommitted: () -> Unit = {}
    ): Result<CashJournalEntry> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cashJournals/${entry.id}"
        return try {
            val uid = requireUserId()
            require(entry.id.isNotBlank()) { "ID jurnal kas tidak valid." }
            require(entry.amount.isFinite() && entry.amount > 0.0) { "Nominal jurnal harus lebih dari 0." }
            val resolvedType = entry.resolvedEntryType()
            val resolvedAccount = if (resolvedType.isTransfer) {
                CashJournalAccount.BOTH
            } else {
                val parsed = entry.resolvedAccount()
                if (parsed == CashJournalAccount.BOTH) CashJournalAccount.CASH else parsed
            }
            val cleanNote = entry.note.trim().take(160)
            val dateMillis = entry.entryDateMillis.coerceAtLeast(0L)
            val cleanFromId = entry.fromAccountId.trim().take(128)
            val cleanFromName = entry.fromAccountName.trim().take(80)
            val cleanToId = entry.toAccountId.trim().take(128)
            val cleanToName = entry.toAccountName.trim().take(80)
            val cleanIncomeCategory = entry.incomeCategory.trim().take(80)

            if (resolvedType == CashJournalType.ACCOUNT_TRANSFER) {
                require(cleanFromId.isNotEmpty() && cleanToId.isNotEmpty() && cleanFromId != cleanToId) {
                    "Akun asal dan akun tujuan pindah saldo harus dipilih dan tidak boleh sama."
                }
            }

            val docRef = db.collection("users").document(uid)
                .collection("cashJournals").document(entry.id)
            docPath = docRef.path

            val updates = linkedMapOf<String, Any>(
                "entryDateMillis" to dateMillis,
                "entryType" to resolvedType.name,
                "account" to resolvedAccount.name,
                "amount" to entry.amount,
                "note" to cleanNote,
                "fromAccountId" to cleanFromId,
                "fromAccountName" to cleanFromName,
                "toAccountId" to cleanToId,
                "toAccountName" to cleanToName,
                "incomeCategory" to cleanIncomeCategory,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val task = docRef.update(updates)
            if (isOnline) {
                task.await()
            } else {
                task.addOnSuccessListener { onCloudCommitted() }
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.UPDATE, docPath)
                }
            }

            Result.success(
                entry.copy(
                    userId = uid,
                    entryDateMillis = dateMillis,
                    entryType = resolvedType.name,
                    account = resolvedAccount.name,
                    note = cleanNote,
                    fromAccountId = cleanFromId,
                    fromAccountName = cleanFromName,
                    toAccountId = cleanToId,
                    toAccountName = cleanToName,
                    incomeCategory = cleanIncomeCategory
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCashJournal(entryId: String, isOnline: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cashJournals/$entryId"
        return try {
            val uid = requireUserId()
            require(entryId.isNotBlank()) { "ID jurnal kas tidak valid." }
            val docRef = db.collection("users").document(uid)
                .collection("cashJournals").document(entryId)
            docPath = docRef.path
            val task = docRef.delete()
            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.DELETE, docPath)
                }
            }
            writeTombstoneBestEffort(db, uid, SyncCollectionKeys.CASH_JOURNALS, entryId, isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Multi-Account Financial Accounts (Cash, Bank, Optional Staff Eceran)
    // -------------------------------------------------------------------------

    fun observeFinancialAccounts(userId: String): Flow<List<FinancialAccount>> = flow {
        require(userId.isNotBlank()) { "User ID kosong" }
        val colRef = db.collection("users").document(userId).collection("financialAccounts")
        val path = colRef.path
        emitAll(
            colRef.orderBy("sortOrder", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(
                                FinancialAccount::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )?.copy(id = doc.id)
                        }.getOrNull()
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

    suspend fun saveFinancialAccount(
        account: FinancialAccount,
        existingAccounts: List<FinancialAccount>,
        existingProfile: BusinessProfile?,
        isOnline: Boolean
    ): Result<FinancialAccount> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/financialAccounts"
        return try {
            val uid = requireUserId()
            val cleanName = account.name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Nama akun wajib diisi." }
            val resolvedType = account.resolvedType()
            val cleanBankName = account.bankName.trim().take(60)
            val cleanAccountNumber = account.accountNumber.trim().take(40)
            val cleanHolder = account.accountHolderName.trim().take(100)
            val cleanInitial = account.initialBalance.coerceAtLeast(0.0)
            val cleanLinkedStaffId = account.linkedStaffId.trim().take(128)
            val cleanLinkedStaffName = account.linkedStaffName.trim().take(80)
            val cleanSortOrder = account.sortOrder.coerceIn(0L, 10000L)

            val colRef = db.collection("users").document(uid).collection("financialAccounts")
            val isExistingStored = account.id.isNotBlank() &&
                existingAccounts.any { it.id == account.id }

            // If user is creating a brand-new Cash/Bank account while none exist yet in Firestore,
            // preserve legacy profile initialCash/initialBank by seeding the primary default account first
            // (unless this very account IS default_cash_main / default_bank_main being persisted).
            val batch = db.batch()
            val hasStoredSameType = existingAccounts.any { it.resolvedType() == resolvedType }
            val isVirtualDefaultId = account.id == com.example.domain.AccountBalanceCalculator.DEFAULT_CASH_ACCOUNT_ID ||
                account.id == com.example.domain.AccountBalanceCalculator.DEFAULT_BANK_ACCOUNT_ID

            if (!hasStoredSameType && !isVirtualDefaultId &&
                (resolvedType == FinancialAccountType.CASH || resolvedType == FinancialAccountType.BANK)
            ) {
                val legacyId = if (resolvedType == FinancialAccountType.CASH) {
                    com.example.domain.AccountBalanceCalculator.DEFAULT_CASH_ACCOUNT_ID
                } else {
                    com.example.domain.AccountBalanceCalculator.DEFAULT_BANK_ACCOUNT_ID
                }
                val legacyName = if (resolvedType == FinancialAccountType.CASH) "Kas Tunai Utama" else "Kas Bank Utama"
                val legacyInitial = if (resolvedType == FinancialAccountType.CASH) {
                    existingProfile?.initialCashBalance?.coerceAtLeast(0.0) ?: 0.0
                } else {
                    existingProfile?.initialBankBalance?.coerceAtLeast(0.0) ?: 0.0
                }
                val legacyRef = colRef.document(legacyId)
                batch.set(
                    legacyRef,
                    linkedMapOf<String, Any>(
                        "userId" to uid,
                        "name" to legacyName,
                        "accountType" to resolvedType.name,
                        "bankName" to if (resolvedType == FinancialAccountType.BANK) legacyName else "",
                        "accountNumber" to "",
                        "accountHolderName" to "",
                        "initialBalance" to legacyInitial,
                        "defaultQuickPay" to !account.defaultQuickPay,
                        "archived" to false,
                        "linkedStaffId" to "",
                        "linkedStaffName" to "",
                        "sortOrder" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val docRef = when {
                isExistingStored -> colRef.document(account.id)
                isVirtualDefaultId -> colRef.document(account.id)
                else -> colRef.document()
            }
            docPath = docRef.path

            val effectiveDefault = if (resolvedType == FinancialAccountType.STAFF_ECERAN) {
                false
            } else {
                account.defaultQuickPay || (!hasStoredSameType && isVirtualDefaultId)
            }

            // If this account is marked defaultQuickPay, clear defaultQuickPay on sibling accounts of same type
            if (effectiveDefault && resolvedType != FinancialAccountType.STAFF_ECERAN) {
                existingAccounts
                    .filter { it.resolvedType() == resolvedType && it.id != docRef.id && it.defaultQuickPay }
                    .forEach { sibling ->
                        batch.update(
                            colRef.document(sibling.id),
                            mapOf(
                                "defaultQuickPay" to false,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
            }

            if (isExistingStored) {
                batch.update(
                    docRef,
                    mapOf(
                        "name" to cleanName,
                        "accountType" to resolvedType.name,
                        "bankName" to cleanBankName,
                        "accountNumber" to cleanAccountNumber,
                        "accountHolderName" to cleanHolder,
                        "initialBalance" to cleanInitial,
                        "defaultQuickPay" to effectiveDefault,
                        "archived" to account.archived,
                        "linkedStaffId" to cleanLinkedStaffId,
                        "linkedStaffName" to cleanLinkedStaffName,
                        "sortOrder" to cleanSortOrder,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                val nextSortOrder = if (cleanSortOrder > 0L) {
                    cleanSortOrder
                } else {
                    ((existingAccounts.maxOfOrNull { it.sortOrder } ?: 0L) + 1L).coerceAtMost(10000L)
                }
                batch.set(
                    docRef,
                    linkedMapOf<String, Any>(
                        "userId" to uid,
                        "name" to cleanName,
                        "accountType" to resolvedType.name,
                        "bankName" to cleanBankName,
                        "accountNumber" to cleanAccountNumber,
                        "accountHolderName" to cleanHolder,
                        "initialBalance" to cleanInitial,
                        "defaultQuickPay" to effectiveDefault,
                        "archived" to account.archived,
                        "linkedStaffId" to cleanLinkedStaffId,
                        "linkedStaffName" to cleanLinkedStaffName,
                        "sortOrder" to nextSortOrder,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val task = batch.commit()
            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.WRITE, docPath)
                }
            }

            Result.success(
                account.copy(
                    id = docRef.id,
                    userId = uid,
                    name = cleanName,
                    accountType = resolvedType.name,
                    bankName = cleanBankName,
                    accountNumber = cleanAccountNumber,
                    accountHolderName = cleanHolder,
                    initialBalance = cleanInitial,
                    defaultQuickPay = effectiveDefault,
                    linkedStaffId = cleanLinkedStaffId,
                    linkedStaffName = cleanLinkedStaffName
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setDefaultQuickPayAccount(
        account: FinancialAccount,
        existingAccounts: List<FinancialAccount>,
        existingProfile: BusinessProfile?,
        isOnline: Boolean
    ): Result<Unit> {
        return saveFinancialAccount(
            account = account.copy(defaultQuickPay = true, archived = false),
            existingAccounts = existingAccounts,
            existingProfile = existingProfile,
            isOnline = isOnline
        ).map { Unit }
    }

    suspend fun toggleStaffEceranAccount(
        staffId: String,
        staffName: String,
        enabled: Boolean,
        existingAccounts: List<FinancialAccount>,
        isOnline: Boolean
    ): Result<FinancialAccount?> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/financialAccounts"
        return try {
            val uid = requireUserId()
            val cleanStaffId = staffId.trim().take(128)
            val cleanStaffName = staffName.trim().take(80).ifBlank { "Karyawan" }
            require(cleanStaffId.isNotEmpty()) { "ID karyawan tidak valid." }

            val colRef = db.collection("users").document(uid).collection("financialAccounts")
            val existingWallet = existingAccounts.firstOrNull {
                it.resolvedType() == FinancialAccountType.STAFF_ECERAN &&
                    it.linkedStaffId.equals(cleanStaffId, ignoreCase = true)
            }

            if (existingWallet != null) {
                val docRef = colRef.document(existingWallet.id)
                docPath = docRef.path
                val task = docRef.update(
                    mapOf(
                        "archived" to !enabled,
                        "linkedStaffName" to cleanStaffName,
                        "name" to "Kas Eceran • $cleanStaffName".take(80),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (isOnline) task.await() else task.addOnFailureListener {
                    handleFirestoreError(it, OperationType.UPDATE, docPath)
                }
                Result.success(existingWallet.copy(archived = !enabled, linkedStaffName = cleanStaffName))
            } else if (enabled) {
                val safeSlug = cleanStaffId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64)
                val docId = "staff_eceran_$safeSlug".take(120)
                val docRef = colRef.document(docId)
                docPath = docRef.path
                val nextSort = ((existingAccounts.maxOfOrNull { it.sortOrder } ?: 10L) + 1L).coerceAtMost(10000L)
                val walletName = "Kas Eceran • $cleanStaffName".take(80)
                val payload = linkedMapOf<String, Any>(
                    "userId" to uid,
                    "name" to walletName,
                    "accountType" to FinancialAccountType.STAFF_ECERAN.name,
                    "bankName" to "",
                    "accountNumber" to "",
                    "accountHolderName" to "",
                    "initialBalance" to 0.0,
                    "defaultQuickPay" to false,
                    "archived" to false,
                    "linkedStaffId" to cleanStaffId,
                    "linkedStaffName" to cleanStaffName,
                    "sortOrder" to nextSort,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val task = docRef.set(payload)
                if (isOnline) task.await() else task.addOnFailureListener {
                    handleFirestoreError(it, OperationType.CREATE, docPath)
                }
                Result.success(
                    FinancialAccount(
                        id = docId,
                        userId = uid,
                        name = walletName,
                        accountType = FinancialAccountType.STAFF_ECERAN.name,
                        linkedStaffId = cleanStaffId,
                        linkedStaffName = cleanStaffName,
                        sortOrder = nextSort
                    )
                )
            } else {
                Result.success(null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteFinancialAccount(accountId: String, isOnline: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/financialAccounts/$accountId"
        return try {
            val uid = requireUserId()
            require(accountId.isNotBlank()) { "ID akun tidak valid." }
            val docRef = db.collection("users").document(uid)
                .collection("financialAccounts").document(accountId)
            docPath = docRef.path
            val task = docRef.delete()
            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.DELETE, docPath)
                }
            }
            writeTombstoneBestEffort(db, uid, SyncCollectionKeys.FINANCIAL_ACCOUNTS, accountId, isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ==================== MODULE 2: NON-OPERATIONAL FINANCE (CAPEX, PRIVE, PERSONAL) ====================

    fun observeNonOperationalEntries(userId: String): Flow<List<com.example.data.model.NonOperationalEntry>> = flow {
        require(userId.isNotBlank()) { "User ID kosong" }
        val colRef = db.collection("users").document(userId).collection("nonOperationalEntries")
        val path = colRef.path
        emitAll(
            colRef
                .orderBy("entryDateMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        com.example.data.model.NonOperationalEntry::class.java,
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

    suspend fun saveNonOperationalEntry(
        entry: com.example.data.model.NonOperationalEntry,
        isOnline: Boolean
    ): Result<com.example.data.model.NonOperationalEntry> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/nonOperationalEntries"
        return try {
            val uid = requireUserId()
            val cleanTitle = entry.title.trim().take(120)
            require(cleanTitle.isNotEmpty()) { "Nama aset / keterangan wajib diisi." }
            require(entry.amount > 0.0) { "Nominal harus lebih dari Rp 0." }
            val resolvedType = entry.resolvedType()
            val resolvedSource = entry.resolvedFundingSource()
            val colRef = db.collection("users").document(uid).collection("nonOperationalEntries")
            val docRef = if (entry.id.isNotBlank()) colRef.document(entry.id) else colRef.document()
            docPath = docRef.path

            val payload = linkedMapOf<String, Any>(
                "userId" to uid,
                "entryDateMillis" to entry.entryDateMillis.coerceAtLeast(0L),
                "entryType" to resolvedType.name,
                "title" to cleanTitle,
                "assetCategory" to entry.assetCategory.trim().take(60),
                "fundingSource" to resolvedSource.name,
                "accountId" to if (resolvedSource.affectsBusinessCash) entry.accountId.trim().take(128) else "",
                "accountName" to if (resolvedSource.affectsBusinessCash) entry.accountName.trim().take(80) else "Dompet Pribadi",
                "amount" to entry.amount,
                "note" to entry.note.trim().take(240),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (entry.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
            }
            val task = if (entry.id.isBlank()) docRef.set(payload) else docRef.set(payload, com.google.firebase.firestore.SetOptions.merge())
            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.WRITE, docPath)
                }
            }
            Result.success(
                entry.copy(
                    id = docRef.id,
                    userId = uid,
                    title = cleanTitle,
                    entryType = resolvedType.name,
                    fundingSource = resolvedSource.name
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteNonOperationalEntry(entryId: String, isOnline: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/nonOperationalEntries/$entryId"
        return try {
            val uid = requireUserId()
            require(entryId.isNotBlank()) { "ID jurnal tidak valid." }
            val docRef = db.collection("users").document(uid)
                .collection("nonOperationalEntries").document(entryId)
            docPath = docRef.path
            val task = docRef.delete()
            if (isOnline) {
                task.await()
            } else {
                task.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.DELETE, docPath)
                }
            }
            writeTombstoneBestEffort(db, uid, SyncCollectionKeys.NON_OPERATIONAL, entryId, isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveStoreUnit(
        ownerUid: String,
        unitName: String,
        existingUnitCatalogEntries: List<CatalogEntry>,
        seedUnitsIfEmpty: List<String>,
        isOnline: Boolean
    ): Result<String> {
        val cleanUnit = unitName.trim().take(30)
        if (cleanUnit.isEmpty()) return Result.failure(IllegalArgumentException("Nama satuan wajib diisi."))
        var docPath = "users/$ownerUid/catalog"
        return try {
            val uid = requireUserId()
            require(uid == ownerUid) { "Hanya Admin yang dapat mengelola satuan Toko." }
            val colRef = db.collection("users").document(ownerUid).collection("catalog")
            val batch = db.batch()

            if (existingUnitCatalogEntries.isEmpty()) {
                seedUnitsIfEmpty
                    .map { it.trim().take(30) }
                    .filter { it.isNotEmpty() }
                    .distinctBy { it.lowercase(Locale("id", "ID")) }
                    .forEach { seed ->
                        val docId = buildCatalogDocId(CatalogType.STORE_UNIT, seed)
                        batch.set(
                            colRef.document(docId),
                            mapOf(
                                "userId" to ownerUid,
                                "entryType" to CatalogType.STORE_UNIT.name,
                                "name" to seed,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
            }

            val newDocId = buildCatalogDocId(CatalogType.STORE_UNIT, cleanUnit)
            docPath = "users/$ownerUid/catalog/$newDocId"
            batch.set(
                colRef.document(newDocId),
                mapOf(
                    "userId" to ownerUid,
                    "entryType" to CatalogType.STORE_UNIT.name,
                    "name" to cleanUnit,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val task = batch.commit()
            if (isOnline) task.await()
            Result.success(cleanUnit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun renameStoreUnitCatalog(
        ownerUid: String,
        oldUnit: String,
        newUnit: String,
        existingUnitCatalogEntries: List<CatalogEntry>,
        currentEffectiveUnits: List<String>,
        isOnline: Boolean
    ): Result<String> {
        val cleanOld = oldUnit.trim()
        val cleanNew = newUnit.trim().take(30)
        if (cleanNew.isEmpty()) return Result.failure(IllegalArgumentException("Nama satuan baru wajib diisi."))
        var docPath = "users/$ownerUid/catalog"
        return try {
            val uid = requireUserId()
            require(uid == ownerUid) { "Hanya Admin yang dapat mengubah nama satuan Toko." }
            val colRef = db.collection("users").document(ownerUid).collection("catalog")
            val batch = db.batch()
            val idLocale = Locale("id", "ID")

            val deletedOldIds = mutableListOf<String>()
            if (existingUnitCatalogEntries.isEmpty()) {
                val replacedList = currentEffectiveUnits
                    .map { unit ->
                        if (unit.trim().equals(cleanOld, ignoreCase = true)) cleanNew else unit.trim()
                    }
                    .filter { it.isNotEmpty() }
                    .distinctBy { it.lowercase(idLocale) }
                replacedList.forEach { u ->
                    val docId = buildCatalogDocId(CatalogType.STORE_UNIT, u)
                    batch.set(
                        colRef.document(docId),
                        mapOf(
                            "userId" to ownerUid,
                            "entryType" to CatalogType.STORE_UNIT.name,
                            "name" to u,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            } else {
                existingUnitCatalogEntries
                    .filter { it.name.trim().equals(cleanOld, ignoreCase = true) && it.id.isNotBlank() }
                    .forEach { oldEntry ->
                        batch.delete(colRef.document(oldEntry.id))
                        deletedOldIds += oldEntry.id
                    }
                val newDocId = buildCatalogDocId(CatalogType.STORE_UNIT, cleanNew)
                docPath = "users/$ownerUid/catalog/$newDocId"
                batch.set(
                    colRef.document(newDocId),
                    mapOf(
                        "userId" to ownerUid,
                        "entryType" to CatalogType.STORE_UNIT.name,
                        "name" to cleanNew,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val task = batch.commit()
            if (isOnline) task.await()
            deletedOldIds.forEach { oldId ->
                writeTombstoneBestEffort(db, ownerUid, SyncCollectionKeys.CATALOG, oldId, isOnline)
            }
            Result.success(cleanNew)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // ==================== DELTA SYNC QUERIES (ROOM-FIRST) ====================

    suspend fun fetchCommoditiesDelta(
        userId: String,
        sinceMillis: Long
    ): Result<DeltaFetchResult<CommodityConfig>> = fetchCollectionDelta(
        colRef = db.collection("users").document(userId).collection(SyncCollectionKeys.COMMODITIES),
        sinceMillis = sinceMillis
    ) { doc ->
        doc.toObject(CommodityConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    suspend fun fetchTransactionsDelta(
        userId: String,
        sinceMillis: Long
    ): Result<DeltaFetchResult<WeighingTransaction>> = fetchCollectionDelta(
        colRef = db.collection("users").document(userId).collection(SyncCollectionKeys.TRANSACTIONS),
        sinceMillis = sinceMillis
    ) { doc ->
        doc.toObject(WeighingTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    suspend fun fetchSalesDelta(
        userId: String,
        sinceMillis: Long
    ): Result<DeltaFetchResult<SalesTransaction>> = fetchCollectionDelta(
        colRef = db.collection("users").document(userId).collection(SyncCollectionKeys.SALES),
        sinceMillis = sinceMillis
    ) { doc ->
        doc.toObject(SalesTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    suspend fun fetchCatalogDelta(
        userId: String,
        sinceMillis: Long
    ): Result<DeltaFetchResult<CatalogEntry>> = fetchCollectionDelta(
        colRef = db.collection("users").document(userId).collection(SyncCollectionKeys.CATALOG),
        sinceMillis = sinceMillis
    ) { doc ->
        doc.toObject(CatalogEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    suspend fun fetchContactsDelta(
        userId: String,
        sinceMillis: Long
    ): Result<DeltaFetchResult<CustomerContact>> = fetchCollectionDelta(
        colRef = db.collection("users").document(userId).collection(SyncCollectionKeys.CONTACTS),
        sinceMillis = sinceMillis
    ) { doc ->
        doc.toObject(CustomerContact::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    suspend fun fetchDebtEntriesDelta(
        userId: String,
        sinceMillis: Long
    ): Result<DeltaFetchResult<DebtLedgerEntry>> = fetchCollectionDelta(
        colRef = db.collection("users").document(userId).collection(SyncCollectionKeys.DEBT_ENTRIES),
        sinceMillis = sinceMillis
    ) { doc ->
        doc.toObject(DebtLedgerEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    suspend fun fetchExpensesDelta(
        userId: String,
        sinceMillis: Long
    ): Result<DeltaFetchResult<ExpenseEntry>> = fetchCollectionDelta(
        colRef = db.collection("users").document(userId).collection(SyncCollectionKeys.EXPENSES),
        sinceMillis = sinceMillis
    ) { doc ->
        doc.toObject(ExpenseEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    suspend fun fetchCashJournalsDelta(
        userId: String,
        sinceMillis: Long
    ): Result<DeltaFetchResult<CashJournalEntry>> = fetchCollectionDelta(
        colRef = db.collection("users").document(userId).collection(SyncCollectionKeys.CASH_JOURNALS),
        sinceMillis = sinceMillis
    ) { doc ->
        runCatching {
            doc.toObject(CashJournalEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.copy(id = doc.id)
        }.getOrNull()
    }

    suspend fun fetchFinancialAccountsDelta(
        userId: String,
        sinceMillis: Long
    ): Result<DeltaFetchResult<FinancialAccount>> = fetchCollectionDelta(
        colRef = db.collection("users").document(userId).collection(SyncCollectionKeys.FINANCIAL_ACCOUNTS),
        sinceMillis = sinceMillis
    ) { doc ->
        doc.toObject(FinancialAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    suspend fun fetchNonOperationalDelta(
        userId: String,
        sinceMillis: Long
    ): Result<DeltaFetchResult<com.example.data.model.NonOperationalEntry>> = fetchCollectionDelta(
        colRef = db.collection("users").document(userId).collection(SyncCollectionKeys.NON_OPERATIONAL),
        sinceMillis = sinceMillis
    ) { doc ->
        doc.toObject(com.example.data.model.NonOperationalEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    suspend fun fetchTombstonesDelta(
        workspaceUid: String,
        sinceMillis: Long
    ): Result<DeltaFetchResult<TombstoneRecord>> {
        if (workspaceUid.isBlank()) {
            return Result.success(DeltaFetchResult(emptyList(), 0L))
        }
        if (sinceMillis <= 0L) {
            return Result.success(DeltaFetchResult(emptyList(), System.currentTimeMillis()))
        }
        return try {
            val colRef = db.collection("users").document(workspaceUid).collection("tombstones")
            val safeSince = Timestamp(Date((sinceMillis - 2_000L).coerceAtLeast(0L)))
            val snap = colRef.whereGreaterThan("deletedAt", safeSince).get().await()
            var maxTs = sinceMillis
            val items = snap.documents.mapNotNull { doc ->
                val collection = doc.getString("collection").orEmpty().trim()
                val recordId = doc.getString("recordId").orEmpty().trim()
                if (collection.isEmpty() || recordId.isEmpty()) return@mapNotNull null
                val ts = doc.getTimestamp("deletedAt")?.toDate()?.time ?: System.currentTimeMillis()
                if (ts > maxTs) maxTs = ts
                TombstoneRecord(
                    id = doc.id,
                    collection = collection,
                    recordId = recordId,
                    deletedAtMillis = ts
                )
            }
            if (snap.documents.isNotEmpty() && maxTs <= sinceMillis) {
                maxTs = System.currentTimeMillis()
            }
            Result.success(DeltaFetchResult(items = items, maxUpdatedAtMillis = maxTs))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val fsEx = generateSequence<Throwable>(e) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsEx?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                Result.success(DeltaFetchResult(emptyList(), sinceMillis))
            } else {
                Result.failure(e)
            }
        }
    }

    internal companion object {
        internal fun buildCatalogDocId(type: CatalogType, rawName: String): String {
            val prefix = when (type) {
                CatalogType.SELLER -> "seller_"
                CatalogType.BUYER -> "buyer_"
                CatalogType.COMMODITY -> "commodity_"
                CatalogType.EXPENSE_CATEGORY -> "expense_cat_"
                CatalogType.STORE_UNIT -> "store_unit_"
            }
            val slug = rawName.trim()
                .lowercase(Locale("id", "ID"))
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(64)
                .ifEmpty { "item" }
            val hash = rawName.trim().lowercase(Locale("id", "ID")).hashCode().toUInt().toString(16)
            return "${prefix}${slug}_${hash}".take(120)
        }

        internal fun buildCommodityDocId(rawName: String): String {
            val slug = rawName.trim()
                .lowercase(Locale("id", "ID"))
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(64)
                .ifEmpty { "barang" }
            val hash = rawName.trim().lowercase(Locale("id", "ID")).hashCode().toUInt().toString(16)
            return "cmd_${slug}_${hash}".take(120)
        }
    }
}
