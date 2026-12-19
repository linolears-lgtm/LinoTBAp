package com.example.data

import android.content.Context
import android.util.Log
import com.example.data.model.IntercomChunk
import com.example.data.model.IntercomSession
import com.example.data.model.IntercomStatus
import com.example.data.model.StaffLink
import com.example.data.model.StaffMember
import com.example.data.model.StaffMemberStatus
import com.example.data.model.SyncedWeighingRecord
import com.example.data.model.TeamOrder
import com.example.data.model.TeamOrderImage
import com.example.data.model.TeamOrderItem
import com.example.data.model.UplineLink
import com.example.data.model.UplineSummary
import com.example.data.model.WeighingRecord
import com.example.data.model.WorkspaceDirectoryEntry
import com.example.data.model.WorkspacePublicInfo
import com.example.util.PinSecurityHelper
import com.example.util.SyncCollectionKeys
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

/**
 * Modular Firestore repository for:
 * - Personal-email Staff Pairing & Workspace Directory
 * - Non-ledger Weighing Records (Mode Timbang Saja)
 * - Price-free Team Order Forwarding & On-demand Images
 * - 2-Way ADPCM Voice Intercom Sessions & Chunks
 * - Upline–Downline Stock & Daily Weighing Monitoring
 */
class CoordinationRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(FirestoreProvider.getInstance(context))

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "Pengguna harus masuk dengan Google terlebih dahulu." }
        return uid
    }

    // ==================== WORKSPACE DIRECTORY, PUBLIC INFO & STAFF PAIRING ====================

    suspend fun publishWorkspaceDirectoryAndVerifier(
        adminEmailRaw: String,
        businessName: String,
        teamPinSalt: String,
        teamPinHash: String,
        pairingEnabled: Boolean,
        isOnline: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login."))
        val emailKey = PinSecurityHelper.normalizeEmailKey(adminEmailRaw)
        if (emailKey.length < 3) return Result.failure(IllegalArgumentException("Email Admin tidak valid."))
        return try {
            val cleanBiz = businessName.trim().take(80).ifBlank { "UD. Nota Timbang Hasil Bumi" }
            val batch = db.batch()

            val dirRef = db.collection("workspaceDirectory").document(emailKey)
            batch.set(
                dirRef,
                mapOf(
                    "adminUid" to uid,
                    "adminEmail" to emailKey,
                    "businessName" to cleanBiz,
                    "teamPinSalt" to teamPinSalt.trim().take(64),
                    "pairingEnabled" to pairingEnabled,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (teamPinHash.isNotBlank()) {
                val verifierRef = db.collection("users").document(uid)
                    .collection("security").document("pinVerifier")
                batch.set(
                    verifierRef,
                    mapOf(
                        "userId" to uid,
                        "teamPinHash" to teamPinHash.trim().take(128),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val task = batch.commit()
            if (isOnline) task.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed publishing workspace directory/verifier", e)
            Result.failure(e)
        }
    }

    suspend fun syncWorkspacePublicInfo(
        businessName: String,
        businessAddress: String,
        businessPhone: String,
        defaultStaffAllowEceran: Boolean,
        activeReceiptTemplateId: String = "",
        activeStoreReceiptTemplateId: String = "",
        activeLayoutPresetId: String = "",
        isOnline: Boolean
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
                .collection("workspacePublic").document("info")
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "businessName" to businessName.trim().take(80).ifBlank { "UD. Nota Timbang Hasil Bumi" },
                "businessAddress" to businessAddress.trim().take(160),
                "businessPhone" to businessPhone.trim().take(30),
                "defaultStaffAllowEceran" to defaultStaffAllowEceran,
                "activeReceiptTemplateId" to activeReceiptTemplateId.trim().take(128),
                "activeStoreReceiptTemplateId" to activeStoreReceiptTemplateId.trim().take(128),
                "activeLayoutPresetId" to activeLayoutPresetId.trim().take(40),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val task = ref.set(payload)
            if (isOnline) task.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed syncing workspace public info", e)
            Result.failure(e)
        }
    }

    fun observeWorkspacePublicInfo(workspaceUid: String): Flow<WorkspacePublicInfo?> = flow {
        if (workspaceUid.isBlank()) {
            emit(null)
            return@flow
        }
        val docRef = db.collection("users").document(workspaceUid)
            .collection("workspacePublic").document("info")
        emitAll(
            docRef.snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            WorkspacePublicInfo::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "observeWorkspacePublicInfo failed", err)
                    emit(null)
                }
        )
    }

    fun observeStaffLink(staffUid: String): Flow<StaffLink?> = flow {
        if (staffUid.isBlank()) {
            emit(null)
            return@flow
        }
        val docRef = db.collection("staffLinks").document(staffUid)
        emitAll(
            docRef.snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            StaffLink::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "observeStaffLink failed", err)
                    emit(null)
                }
        )
    }

    fun observeMyStaffMembership(adminUid: String, staffUid: String): Flow<StaffMember?> = flow {
        if (adminUid.isBlank() || staffUid.isBlank()) {
            emit(null)
            return@flow
        }
        val docRef = db.collection("users").document(adminUid)
            .collection("staffMembers").document(staffUid)
        emitAll(
            docRef.snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            StaffMember::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "observeMyStaffMembership failed", err)
                    emit(null)
                }
        )
    }

    fun observeStaffMembers(adminUid: String): Flow<List<StaffMember>> = flow {
        if (adminUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val colRef = db.collection("users").document(adminUid).collection("staffMembers")
        emitAll(
            colRef
                .orderBy("lastActiveMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        StaffMember::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "observeStaffMembers failed", err)
                    emit(emptyList())
                }
        )
    }

    /**
     * Zero-trust staff pairing:
     * 1) Looks up Admin's public directory entry by exact email (never lists directory)
     * 2) Computes deterministic salted SHA-256 hash of PIN
     * 3) Writes `/users/{adminUid}/staffMembers/{staffUid}` where Firestore Rules verify hash against
     *    `/users/{adminUid}/security/pinVerifier` server-side!
     * 4) Persists `/staffLinks/{staffUid}` so the staff phone auto-opens the Admin's workspace.
     */
    suspend fun pairAsStaffWithEmail(
        adminEmailRaw: String,
        teamPin: String,
        deviceId: String,
        deviceName: String
    ): Result<StaffLink> {
        return try {
            val staffUid = requireUserId()
            val staffEmail = PinSecurityHelper.normalizeEmailKey(auth.currentUser?.email.orEmpty())
            val emailKey = PinSecurityHelper.normalizeEmailKey(adminEmailRaw)
            val cleanPin = teamPin.trim()
            val cleanDeviceName = deviceName.trim().take(80).ifBlank { "HP Karyawan" }

            require(emailKey.contains("@") && emailKey.length >= 5) {
                "Masukkan alamat email Google Admin yang valid."
            }
            require(PinSecurityHelper.isValidPinFormat(cleanPin)) {
                "Masukkan PIN Tim (4–8 karakter angka/huruf) dari Admin."
            }

            val dirSnap = db.collection("workspaceDirectory").document(emailKey).get().await()
            if (!dirSnap.exists()) {
                return Result.failure(
                    IllegalStateException(
                        "Email Admin tidak ditemukan. Pastikan Admin sudah membuat PIN Admin di perangkatnya."
                    )
                )
            }
            val directory = dirSnap.toObject(WorkspaceDirectoryEntry::class.java)
                ?: return Result.failure(IllegalStateException("Data ruang kerja Admin tidak valid."))

            if (!directory.pairingEnabled || directory.teamPinSalt.isBlank() || directory.adminUid.isBlank()) {
                return Result.failure(
                    IllegalStateException("Pairing belum aktif. Minta Admin mengatur PIN Admin terlebih dahulu.")
                )
            }
            if (directory.adminUid == staffUid) {
                return Result.failure(
                    IllegalStateException("Email tersebut adalah akun Anda sendiri. Gunakan mode Admin.")
                )
            }

            val submittedHash = PinSecurityHelper.computeTeamPairingHash(directory.teamPinSalt, cleanPin)
            val memberRef = db.collection("users").document(directory.adminUid)
                .collection("staffMembers").document(staffUid)

            // If previously paired or revoked, remove own record first so create-rule verifies the fresh PIN cleanly.
            runCatching {
                val existingMember = memberRef.get().await()
                if (existingMember.exists()) {
                    memberRef.delete().await()
                }
            }

            val now = System.currentTimeMillis()
            val memberPayload = mapOf(
                "userId" to directory.adminUid,
                "staffUid" to staffUid,
                "staffEmail" to staffEmail,
                "deviceId" to deviceId.trim().take(128),
                "deviceName" to cleanDeviceName,
                "status" to StaffMemberStatus.ACTIVE.name,
                "allowEceran" to true,
                "submittedPinHash" to submittedHash,
                "lastActiveMillis" to now,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            try {
                memberRef.set(memberPayload).await()
            } catch (err: FirebaseFirestoreException) {
                if (err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    return Result.failure(
                        IllegalStateException("PIN Tim salah atau tidak cocok dengan PIN Admin.")
                    )
                }
                throw err
            }

            // Read public info to honor Admin's defaultStaffAllowEceran (if Admin updates later, rules enforce it)
            val linkRef = db.collection("staffLinks").document(staffUid)
            val linkPayload = mapOf(
                "staffUid" to staffUid,
                "adminUid" to directory.adminUid,
                "adminEmail" to directory.adminEmail,
                "businessName" to directory.businessName.take(80),
                "deviceName" to cleanDeviceName,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            linkRef.set(linkPayload).await()

            Result.success(
                StaffLink(
                    id = staffUid,
                    staffUid = staffUid,
                    adminUid = directory.adminUid,
                    adminEmail = directory.adminEmail,
                    businessName = directory.businessName,
                    deviceName = cleanDeviceName
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "pairAsStaffWithEmail failed", e)
            Result.failure(e)
        }
    }

    suspend fun unlinkStaffAccount(adminUid: String?): Result<Unit> {
        return try {
            val staffUid = requireUserId()
            db.collection("staffLinks").document(staffUid).delete().await()
            if (!adminUid.isNullOrBlank() && adminUid != staffUid) {
                runCatching {
                    db.collection("users").document(adminUid)
                        .collection("staffMembers").document(staffUid)
                        .delete()
                        .await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "unlinkStaffAccount failed", e)
            Result.failure(e)
        }
    }

    suspend fun updateStaffMemberByAdmin(
        staffUid: String,
        deviceName: String,
        status: StaffMemberStatus,
        allowEceran: Boolean,
        isOnline: Boolean
    ): Result<Unit> {
        return try {
            val adminUid = requireUserId()
            val docRef = db.collection("users").document(adminUid)
                .collection("staffMembers").document(staffUid)
            val task = docRef.update(
                mapOf(
                    "deviceName" to deviceName.trim().take(80).ifBlank { "HP Karyawan" },
                    "status" to status.name,
                    "allowEceran" to allowEceran,
                    "lastActiveMillis" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (isOnline) task.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "updateStaffMemberByAdmin failed", e)
            Result.failure(e)
        }
    }

    suspend fun deleteStaffMember(staffUid: String, isOnline: Boolean): Result<Unit> {
        return try {
            val adminUid = requireUserId()
            val task = db.collection("users").document(adminUid)
                .collection("staffMembers").document(staffUid)
                .delete()
            if (isOnline) task.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "deleteStaffMember failed", e)
            Result.failure(e)
        }
    }

    // ==================== NON-LEDGER WEIGHING RECORDS ====================

    fun observeWeighingRecords(adminUid: String): Flow<List<SyncedWeighingRecord>> = flow {
        if (adminUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val colRef = db.collection("users").document(adminUid).collection("weighingRecords")
        emitAll(
            colRef
                .orderBy("recordDateMillis", Query.Direction.DESCENDING)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        val rec = doc.toObject(
                            WeighingRecord::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: return@mapNotNull null
                        SyncedWeighingRecord(
                            record = rec,
                            pendingSync = doc.metadata.hasPendingWrites()
                        )
                    }
                }
                .catch { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "observeWeighingRecords failed", err)
                    emit(emptyList())
                }
        )
    }

    suspend fun fetchWeighingRecordsDelta(
        adminUid: String,
        sinceMillis: Long
    ): Result<DeltaFetchResult<WeighingRecord>> {
        if (adminUid.isBlank()) return Result.success(DeltaFetchResult(emptyList(), sinceMillis))
        return fetchCollectionDelta(
            colRef = db.collection("users").document(adminUid).collection(SyncCollectionKeys.WEIGHING_RECORDS),
            sinceMillis = sinceMillis
        ) { doc ->
            doc.toObject(WeighingRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
    }

    suspend fun saveWeighingRecord(
        record: WeighingRecord,
        isOnline: Boolean,
        onCloudCommitted: () -> Unit = {}
    ): Result<WeighingRecord> {
        return try {
            val uid = requireUserId()
            val capacity = if (record.gridCapacity == 30L) 30L else 300L
            val cleanParty = record.partyName.trim().take(100)
            val cleanCommodity = record.commodityName.trim().take(80)
            require(cleanParty.isNotEmpty()) { "Nama penyetor / pihak wajib diisi." }
            require(cleanCommodity.isNotEmpty()) { "Jenis barang wajib diisi." }
            require(record.weights.isNotEmpty() && record.weights.size <= capacity.toInt()) {
                "Minimal 1 kotak timbangan (maksimal $capacity) harus diisi."
            }
            require(record.weightCellIndices.size == record.weights.size) {
                "Indeks kotak tidak valid."
            }

            val docRef = db.collection("users").document(uid)
                .collection("weighingRecords").document()

            val payload = mapOf(
                "userId" to uid,
                "recordDateMillis" to record.recordDateMillis.coerceAtLeast(0L),
                "gridCapacity" to capacity,
                "partyName" to cleanParty,
                "commodityName" to cleanCommodity,
                "weights" to record.weights,
                "weightCellIndices" to record.weightCellIndices,
                "grossWeightKg" to record.grossWeightKg.coerceAtLeast(0.0),
                "sackCount" to record.sackCount.coerceIn(0L, 600L),
                "sackTarePerSackKg" to record.sackTarePerSackKg.coerceIn(0.0, 50.0),
                "autoSackDeductionKg" to record.autoSackDeductionKg.coerceAtLeast(0.0),
                "moistureDeductionKg" to record.moistureDeductionKg.coerceAtLeast(0.0),
                "dirtDeductionKg" to record.dirtDeductionKg.coerceAtLeast(0.0),
                "netWeightKg" to record.netWeightKg.coerceAtLeast(0.0),
                "note" to record.note.trim().take(160),
                "sourceDeviceName" to record.sourceDeviceName.trim().take(80),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val task = docRef.set(payload)
            if (isOnline) {
                task.await()
            } else {
                task.addOnSuccessListener { onCloudCommitted() }
            }

            Result.success(
                record.copy(
                    id = docRef.id,
                    userId = uid,
                    gridCapacity = capacity,
                    partyName = cleanParty,
                    commodityName = cleanCommodity
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "saveWeighingRecord failed", e)
            Result.failure(e)
        }
    }

    suspend fun deleteWeighingRecord(recordId: String, isOnline: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(recordId.isNotBlank())
            val task = db.collection("users").document(uid)
                .collection("weighingRecords").document(recordId)
                .delete()
            if (isOnline) task.await()
            writeTombstoneBestEffort(db, uid, SyncCollectionKeys.WEIGHING_RECORDS, recordId, isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "deleteWeighingRecord failed", e)
            Result.failure(e)
        }
    }

    // ==================== PRICE-FREE TEAM ORDERS ====================

    fun observeTeamOrders(workspaceUid: String): Flow<List<TeamOrder>> = flow {
        if (workspaceUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val colRef = db.collection("users").document(workspaceUid).collection("teamOrders")
        emitAll(
            colRef
                .orderBy("createdAtMillis", Query.Direction.DESCENDING)
                .limit(20L)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        TeamOrder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "observeTeamOrders failed", err)
                    emit(emptyList())
                }
        )
    }

    suspend fun createTeamOrder(
        orderNumber: String,
        recipientName: String,
        note: String,
        items: List<TeamOrderItem>,
        targetMemberIds: List<String>,
        createdByName: String,
        imageBase64: String?,
        isOnline: Boolean,
        sourceSaleId: String = ""
    ): Result<TeamOrder> {
        return try {
            val adminUid = requireUserId()
            val cleanItems = items
                .filter { it.name.isNotBlank() }
                .take(100)
                .mapIndexed { idx, item ->
                    item.copy(
                        id = item.id.ifBlank { "it_${idx + 1}" },
                        name = item.name.trim().take(120),
                        qtyText = item.qtyText.trim().take(60)
                    )
                }
            require(cleanItems.isNotEmpty()) { "Minimal 1 item barang harus ada pada order." }
            val targets = targetMemberIds.filter { it.isNotBlank() }.distinct().take(50).ifEmpty { listOf("ALL") }
            val hasImg = !imageBase64.isNullOrBlank() && imageBase64.length <= 650_000
            val now = System.currentTimeMillis()
            val cleanSourceSaleId = sourceSaleId.trim().take(128)

            val orderRef = db.collection("users").document(adminUid)
                .collection("teamOrders").document()
            val batch = db.batch()
            val orderPayload = linkedMapOf<String, Any>(
                "userId" to adminUid,
                "orderNumber" to orderNumber.trim().take(60),
                "recipientName" to recipientName.trim().take(100),
                "note" to note.trim().take(240),
                "items" to cleanItems.map { it.toFirestoreMap() },
                "targetMemberIds" to targets,
                "acknowledgedBy" to emptyMap<String, Long>(),
                "hasImage" to hasImg,
                "completed" to false,
                "createdByName" to createdByName.trim().take(80),
                "createdAtMillis" to now,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanSourceSaleId.isNotEmpty()) {
                orderPayload["sourceSaleId"] = cleanSourceSaleId
            }
            batch.set(orderRef, orderPayload)
            if (hasImg && imageBase64 != null) {
                val imgRef = db.collection("users").document(adminUid)
                    .collection("teamOrderImages").document(orderRef.id)
                batch.set(
                    imgRef,
                    mapOf(
                        "userId" to adminUid,
                        "orderId" to orderRef.id,
                        "imageBase64" to imageBase64,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val task = batch.commit()
            if (isOnline) task.await()

            Result.success(
                TeamOrder(
                    id = orderRef.id,
                    userId = adminUid,
                    orderNumber = orderNumber.trim().take(60),
                    sourceSaleId = cleanSourceSaleId,
                    recipientName = recipientName.trim().take(100),
                    note = note.trim().take(240),
                    items = cleanItems,
                    targetMemberIds = targets,
                    hasImage = hasImg,
                    completed = false,
                    createdByName = createdByName.trim().take(80),
                    createdAtMillis = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "createTeamOrder failed", e)
            Result.failure(e)
        }
    }

    suspend fun acknowledgeTeamOrder(
        workspaceUid: String,
        order: TeamOrder,
        memberKey: String,
        isOnline: Boolean
    ): Result<Unit> {
        return try {
            requireUserId()
            if (order.id.isBlank() || memberKey.isBlank()) return Result.success(Unit)
            val updatedAck = order.acknowledgedBy.toMutableMap().apply {
                put(memberKey, System.currentTimeMillis())
            }
            val docRef = db.collection("users").document(workspaceUid)
                .collection("teamOrders").document(order.id)
            val task = docRef.update(
                mapOf(
                    "acknowledgedBy" to updatedAck,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (isOnline) task.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "acknowledgeTeamOrder failed", e)
            Result.failure(e)
        }
    }

    suspend fun toggleTeamOrderItem(
        workspaceUid: String,
        order: TeamOrder,
        itemId: String,
        checkedByName: String,
        memberKey: String,
        isOnline: Boolean
    ): Result<Unit> {
        return try {
            requireUserId()
            if (order.id.isBlank()) return Result.failure(IllegalArgumentException("Order tidak valid"))
            val updatedItems = order.items.map { item ->
                if (item.id == itemId) {
                    val nextChecked = !item.checked
                    item.copy(
                        checked = nextChecked,
                        checkedByName = if (nextChecked) checkedByName.trim().take(80) else ""
                    )
                } else {
                    item
                }
            }
            val allDone = updatedItems.isNotEmpty() && updatedItems.all { it.checked }
            val updatedAck = order.acknowledgedBy.toMutableMap().apply {
                if (memberKey.isNotBlank() && !containsKey(memberKey)) {
                    put(memberKey, System.currentTimeMillis())
                }
            }
            val docRef = db.collection("users").document(workspaceUid)
                .collection("teamOrders").document(order.id)
            val task = docRef.update(
                mapOf(
                    "items" to updatedItems.map { it.toFirestoreMap() },
                    "acknowledgedBy" to updatedAck,
                    "completed" to allDone,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (isOnline) task.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "toggleTeamOrderItem failed", e)
            Result.failure(e)
        }
    }

    suspend fun fetchTeamOrderImage(workspaceUid: String, orderId: String): Result<String?> {
        return try {
            requireUserId()
            val snap = db.collection("users").document(workspaceUid)
                .collection("teamOrderImages").document(orderId)
                .get()
                .await()
            val img = snap.toObject(TeamOrderImage::class.java)
            Result.success(img?.imageBase64?.takeIf { it.isNotBlank() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "fetchTeamOrderImage failed", e)
            Result.failure(e)
        }
    }

    suspend fun deleteTeamOrder(orderId: String, hasImage: Boolean, isOnline: Boolean): Result<Unit> {
        return try {
            val adminUid = requireUserId()
            val batch = db.batch()
            batch.delete(
                db.collection("users").document(adminUid)
                    .collection("teamOrders").document(orderId)
            )
            if (hasImage) {
                batch.delete(
                    db.collection("users").document(adminUid)
                        .collection("teamOrderImages").document(orderId)
                )
            }
            val task = batch.commit()
            if (isOnline) task.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "deleteTeamOrder failed", e)
            Result.failure(e)
        }
    }

    // ==================== 2-WAY VOICE INTERCOM ====================

    fun observeIntercomSessions(workspaceUid: String): Flow<List<IntercomSession>> = flow {
        if (workspaceUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val colRef = db.collection("users").document(workspaceUid).collection("intercomSessions")
        emitAll(
            colRef
                .orderBy("startedAtMillis", Query.Direction.DESCENDING)
                .limit(15L)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        IntercomSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "observeIntercomSessions failed", err)
                    emit(emptyList())
                }
        )
    }

    suspend fun startIntercomSession(
        workspaceUid: String,
        initiatorDeviceId: String,
        initiatorName: String,
        callingAsStaff: Boolean,
        targetMemberIds: List<String>
    ): Result<IntercomSession> {
        return try {
            val myUid = requireUserId()
            val isWorkspaceOwner = myUid == workspaceUid
            // Firestore Rules require initiatorAdmin == isOwner(workspaceUid).
            // For PIN-locked staff on Admin's account (callingAsStaff && isWorkspaceOwner),
            // we tag targetMemberIds = ["ADMIN_ONLY"] so Admin recognizes it as a silent staff call.
            val effectiveTargets = when {
                callingAsStaff && isWorkspaceOwner -> listOf("ADMIN_ONLY")
                callingAsStaff -> listOf("ADMIN")
                else -> targetMemberIds.filter { it.isNotBlank() }.distinct().take(50).ifEmpty { listOf("ALL") }
            }
            val now = System.currentTimeMillis()
            val docRef = db.collection("users").document(workspaceUid)
                .collection("intercomSessions").document()
            val cleanName = initiatorName.trim().take(80).ifBlank { if (callingAsStaff) "Karyawan" else "Admin" }
            val payload = mapOf(
                "userId" to workspaceUid,
                "initiatorUid" to myUid,
                "initiatorDeviceId" to initiatorDeviceId.trim().take(128),
                "initiatorName" to cleanName,
                "initiatorAdmin" to isWorkspaceOwner,
                "targetMemberIds" to effectiveTargets,
                "status" to IntercomStatus.LIVE.name,
                "answeredBy" to mapOf(myUid to now),
                "startedAtMillis" to now,
                "endedAtMillis" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(
                IntercomSession(
                    id = docRef.id,
                    userId = workspaceUid,
                    initiatorUid = myUid,
                    initiatorDeviceId = initiatorDeviceId.trim().take(128),
                    initiatorName = cleanName,
                    initiatorAdmin = isWorkspaceOwner,
                    targetMemberIds = effectiveTargets,
                    status = IntercomStatus.LIVE.name,
                    answeredBy = mapOf(myUid to now),
                    startedAtMillis = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "startIntercomSession failed", e)
            Result.failure(e)
        }
    }

    suspend fun markIntercomAnswered(
        workspaceUid: String,
        session: IntercomSession,
        responderKey: String
    ): Result<Unit> {
        return try {
            requireUserId()
            if (session.id.isBlank()) return Result.success(Unit)
            val updatedMap = session.answeredBy.toMutableMap().apply {
                put(responderKey.ifBlank { requireUserId() }, System.currentTimeMillis())
            }
            db.collection("users").document(workspaceUid)
                .collection("intercomSessions").document(session.id)
                .update(
                    mapOf(
                        "answeredBy" to updatedMap,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "markIntercomAnswered failed", e)
            Result.failure(e)
        }
    }

    suspend fun endIntercomSession(workspaceUid: String, sessionId: String): Result<Unit> {
        return try {
            requireUserId()
            if (sessionId.isBlank()) return Result.success(Unit)
            db.collection("users").document(workspaceUid)
                .collection("intercomSessions").document(sessionId)
                .update(
                    mapOf(
                        "status" to IntercomStatus.ENDED.name,
                        "endedAtMillis" to System.currentTimeMillis(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "endIntercomSession failed", e)
            Result.failure(e)
        }
    }

    suspend fun sendIntercomChunk(
        workspaceUid: String,
        sessionId: String,
        senderDeviceId: String,
        senderName: String,
        seq: Long,
        sampleRate: Int,
        adpcmBase64: String,
        rmsLevel: Float
    ) {
        val myUid = auth.currentUser?.uid ?: return
        if (workspaceUid.isBlank() || sessionId.isBlank() || adpcmBase64.isBlank()) return
        runCatching {
            val chunkRef = db.collection("users").document(workspaceUid)
                .collection("intercomSessions").document(sessionId)
                .collection("chunks").document()
            chunkRef.set(
                mapOf(
                    "userId" to workspaceUid,
                    "sessionId" to sessionId,
                    "senderUid" to myUid,
                    "senderDeviceId" to senderDeviceId.trim().take(128),
                    "senderName" to senderName.trim().take(80),
                    "seq" to seq,
                    "sampleRate" to sampleRate.toLong(),
                    "adpcmBase64" to adpcmBase64.take(24000),
                    "rmsLevel" to rmsLevel.toDouble().coerceIn(0.0, 1.5),
                    "sentAtMillis" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }.onFailure { err ->
            Log.w(TAG, "sendIntercomChunk error: ${err.message}")
        }
    }

    fun observeIntercomChunks(workspaceUid: String, sessionId: String): Flow<List<IntercomChunk>> = flow {
        if (workspaceUid.isBlank() || sessionId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val colRef = db.collection("users").document(workspaceUid)
            .collection("intercomSessions").document(sessionId)
            .collection("chunks")
        emitAll(
            colRef
                .orderBy("sentAtMillis", Query.Direction.ASCENDING)
                .limitToLast(25L)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        IntercomChunk::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "observeIntercomChunks failed", err)
                    emit(emptyList())
                }
        )
    }

    // ==================== UPLINE – DOWNLINE MONITORING ====================

    fun observeMyUplineLinks(downlineUid: String): Flow<List<UplineLink>> = flow {
        if (downlineUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("uplineLinks")
                .whereEqualTo("downlineUid", downlineUid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        UplineLink::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.active }
                }
                .catch { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "observeMyUplineLinks failed", err)
                    emit(emptyList())
                }
        )
    }

    fun observeMyDownlineLinks(uplineEmailRaw: String): Flow<List<UplineLink>> = flow {
        val emailKey = PinSecurityHelper.normalizeEmailKey(uplineEmailRaw)
        if (emailKey.length < 3) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("uplineLinks")
                .whereEqualTo("uplineEmail", emailKey)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        UplineLink::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { it.active }
                }
                .catch { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "observeMyDownlineLinks failed", err)
                    emit(emptyList())
                }
        )
    }

    suspend fun appointUpline(
        downlineBusinessName: String,
        uplineEmailRaw: String
    ): Result<UplineLink> {
        return try {
            val downlineUid = requireUserId()
            val downlineEmail = PinSecurityHelper.normalizeEmailKey(auth.currentUser?.email.orEmpty())
            val uplineEmail = PinSecurityHelper.normalizeEmailKey(uplineEmailRaw)
            require(uplineEmail.contains("@") && uplineEmail.length >= 5) {
                "Masukkan alamat email Google Upline yang valid."
            }
            require(uplineEmail != downlineEmail) {
                "Tidak dapat menunjuk email sendiri sebagai Upline."
            }
            val cleanBiz = downlineBusinessName.trim().take(80).ifBlank { "UD. Nota Timbang Hasil Bumi" }
            val linkId = "${downlineUid}_${uplineEmail}"
            val docRef = db.collection("uplineLinks").document(linkId)
            val existing = runCatching { docRef.get().await() }.getOrNull()
            if (existing != null && existing.exists()) {
                docRef.update(
                    mapOf(
                        "downlineBusinessName" to cleanBiz,
                        "active" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "downlineUid" to downlineUid,
                        "downlineEmail" to downlineEmail,
                        "downlineBusinessName" to cleanBiz,
                        "uplineEmail" to uplineEmail,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(
                UplineLink(
                    id = linkId,
                    downlineUid = downlineUid,
                    downlineEmail = downlineEmail,
                    downlineBusinessName = cleanBiz,
                    uplineEmail = uplineEmail,
                    active = true
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "appointUpline failed", e)
            Result.failure(e)
        }
    }

    suspend fun revokeUplineLink(linkId: String): Result<Unit> {
        return try {
            requireUserId()
            require(linkId.isNotBlank())
            db.collection("uplineLinks").document(linkId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "revokeUplineLink failed", e)
            Result.failure(e)
        }
    }

    suspend fun publishUplineSummary(summary: UplineSummary, isOnline: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("uplineSummary").document("current")
            val payload = mapOf(
                "userId" to uid,
                "businessName" to summary.businessName.trim().take(80).ifBlank { "UD. Nota Timbang Hasil Bumi" },
                "commoditiesStock" to summary.commoditiesStock.take(200).map { it.toFirestoreMap() },
                "dailyWeighings" to summary.dailyWeighings.take(300).map { it.toFirestoreMap() },
                "summaryUpdatedAtMillis" to summary.summaryUpdatedAtMillis.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val task = docRef.set(payload)
            if (isOnline) task.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "publishUplineSummary failed", e)
            Result.failure(e)
        }
    }

    fun observeDownlineSummary(downlineUid: String): Flow<UplineSummary?> = flow {
        if (downlineUid.isBlank()) {
            emit(null)
            return@flow
        }
        val docRef = db.collection("users").document(downlineUid)
            .collection("uplineSummary").document("current")
        emitAll(
            docRef.snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            UplineSummary::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "observeDownlineSummary failed for $downlineUid", err)
                    emit(null)
                }
        )
    }

    private companion object {
        const val TAG = "CoordinationRepository"
    }
}
