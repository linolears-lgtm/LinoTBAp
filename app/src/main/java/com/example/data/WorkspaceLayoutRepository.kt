package com.example.data

import android.content.Context
import com.example.data.model.LayoutPresetSlots
import com.example.data.model.MenuLayoutScope
import com.example.data.model.PublicLayoutPreset
import com.example.data.model.UserLayoutPreset
import com.example.data.model.WidgetHostTarget
import com.example.data.model.WorkspaceLayoutConfig
import com.example.util.AppPreferencesStore
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Process-wide reactive holder + SharedPreferences cache for the active WorkspaceLayoutConfig
 * so every screen (Dashboards, Menus, Mode Toko, Dual-View) reads live layout updates immediately
 * with zero network wait or prop-drilling overhead.
 */
object WorkspaceLayoutHolder {
    private val _activeConfig = MutableStateFlow(WorkspaceLayoutConfig.defaultConfig())
    val activeConfig: StateFlow<WorkspaceLayoutConfig> = _activeConfig.asStateFlow()

    private val _activeSlotId = MutableStateFlow(LayoutPresetSlots.DEFAULT_ID)
    val activeSlotId: StateFlow<String> = _activeSlotId.asStateFlow()

    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        initialized = true
        val prefs = AppPreferencesStore(context)
        _activeSlotId.value = prefs.getCachedActiveLayoutSlotId()
        _activeConfig.value = prefs.getCachedWorkspaceLayoutConfig()
    }

    fun current(context: Context? = null): WorkspaceLayoutConfig {
        if (context != null && !initialized) ensureInitialized(context)
        return _activeConfig.value
    }

    fun currentSlotId(context: Context? = null): String {
        if (context != null && !initialized) ensureInitialized(context)
        return _activeSlotId.value
    }

    fun updateActive(
        config: WorkspaceLayoutConfig,
        slotId: String,
        context: Context? = null
    ) {
        _activeConfig.value = config
        _activeSlotId.value = slotId.ifBlank { LayoutPresetSlots.DEFAULT_ID }
        if (context != null) {
            val prefs = AppPreferencesStore(context)
            prefs.saveCachedWorkspaceLayoutConfig(config)
            prefs.saveCachedActiveLayoutSlotId(_activeSlotId.value)
        }
    }
}

data class SaveLayoutOutcome(
    val slotId: String,
    val changeCount: Int,
    val publishedToGallery: Boolean
)

/**
 * Cloud Firestore repository for:
 * 1) /users/{workspaceUid}/layoutPresets/{slotId} (strictly slot_1 & slot_2 per user)
 * 2) /publicLayoutPresets/{uid}_{slotId} (auto-published community gallery when changeCount > 50)
 */
class WorkspaceLayoutRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(FirestoreProvider.getInstance(context))

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "Pengguna harus masuk dengan Google terlebih dahulu." }
        return uid
    }

    fun observeUserLayoutPresets(workspaceUid: String): Flow<List<UserLayoutPreset>> = flow {
        if (workspaceUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val query = db.collection("users")
            .document(workspaceUid)
            .collection("layoutPresets")
        val path = "users/$workspaceUid/layoutPresets"

        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        val parsed = doc.toObject(
                            UserLayoutPreset::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: return@mapNotNull null
                        parsed.copy(id = doc.id, slotId = parsed.slotId.ifBlank { doc.id })
                    }.sortedBy { it.slotId }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == workspaceUid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    emit(emptyList())
                }
        )
    }

    suspend fun fetchUserLayoutPresetsOnce(workspaceUid: String): List<UserLayoutPreset> {
        if (workspaceUid.isBlank()) return emptyList()
        val path = "users/$workspaceUid/layoutPresets"
        return try {
            val snapshot = db.collection("users")
                .document(workspaceUid)
                .collection("layoutPresets")
                .get()
                .await()
            snapshot.documents.mapNotNull { doc ->
                val parsed = doc.toObject(
                    UserLayoutPreset::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: return@mapNotNull null
                parsed.copy(id = doc.id, slotId = parsed.slotId.ifBlank { doc.id })
            }.sortedBy { it.slotId }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val firestoreError = generateSequence<Throwable>(e) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            val ex: Exception = firestoreError ?: e
            if (auth.currentUser?.uid == workspaceUid) {
                handleFirestoreError(ex, OperationType.LIST, path)
            }
            emptyList()
        }
    }

    fun observeCommunityGallery(limit: Long = 60L): Flow<List<PublicLayoutPreset>> = flow {
        if (auth.currentUser == null) {
            emit(emptyList())
            return@flow
        }
        val query = db.collection("publicLayoutPresets")
            .orderBy("installCount", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(10L, 100L))
        val path = "publicLayoutPresets"

        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        val parsed = doc.toObject(
                            PublicLayoutPreset::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: return@mapNotNull null
                        parsed.copy(id = doc.id)
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser != null) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    emit(emptyList())
                }
        )
    }

    suspend fun fetchCommunityGalleryOnce(limit: Long = 60L): List<PublicLayoutPreset> {
        if (auth.currentUser == null) return emptyList()
        val path = "publicLayoutPresets"
        return try {
            val snapshot = db.collection("publicLayoutPresets")
                .orderBy("installCount", Query.Direction.DESCENDING)
                .limit(limit.coerceIn(10L, 100L))
                .get()
                .await()
            snapshot.documents.mapNotNull { doc ->
                val parsed = doc.toObject(
                    PublicLayoutPreset::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: return@mapNotNull null
                parsed.copy(id = doc.id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val firestoreError = generateSequence<Throwable>(e) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            val ex: Exception = firestoreError ?: e
            if (auth.currentUser != null) {
                handleFirestoreError(ex, OperationType.LIST, path)
            }
            emptyList()
        }
    }

    suspend fun saveUserLayoutPreset(
        slotId: String,
        name: String,
        authorLabel: String,
        config: WorkspaceLayoutConfig,
        sourceGalleryId: String = "",
        existingCreatedAt: Timestamp? = null,
        isOnline: Boolean
    ): Result<SaveLayoutOutcome> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/layoutPresets/$slotId"
        return try {
            val uid = requireUserId()
            require(LayoutPresetSlots.isCustomSlot(slotId)) {
                "Hanya tersedia maksimal 2 slot kustom (slot_1 dan slot_2)."
            }
            val cleanName = name.trim().take(60).ifBlank { LayoutPresetSlots.displaySlotLabel(slotId) }
            val cleanAuthorLabel = authorLabel.trim().take(40).ifBlank { "Pengguna" }
            val cleanSourceId = sourceGalleryId.trim().take(128)
            val layoutJson = config.toJsonString()
            require(layoutJson.length in 2..28000) { "Konfigurasi tata letak melebihi batas ukuran." }

            val changeCount = config.computeChangeCount().coerceIn(0, 500)
            val shouldPublishToGallery = changeCount >= WorkspaceLayoutConfig.COMMUNITY_PUBLISH_MIN_CHANGES

            val userDocRef = db.collection("users")
                .document(uid)
                .collection("layoutPresets")
                .document(slotId)
            docPath = userDocRef.path

            val writeTask = if (existingCreatedAt != null) {
                userDocRef.update(
                    mapOf(
                        "name" to cleanName,
                        "authorLabel" to cleanAuthorLabel,
                        "layoutJson" to layoutJson,
                        "changeCount" to changeCount,
                        "publishedToGallery" to shouldPublishToGallery,
                        "sourceGalleryId" to cleanSourceId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                userDocRef.set(
                    mapOf(
                        "userId" to uid,
                        "slotId" to slotId,
                        "name" to cleanName,
                        "authorLabel" to cleanAuthorLabel,
                        "layoutJson" to layoutJson,
                        "changeCount" to changeCount,
                        "publishedToGallery" to shouldPublishToGallery,
                        "sourceGalleryId" to cleanSourceId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (isOnline) {
                writeTask.await()
            } else {
                writeTask.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.WRITE, docPath)
                }
            }

            // Automatic sanitized Community Gallery sync (zero business PII)
            val publicDocId = "${uid}_${slotId}"
            val publicRef = db.collection("publicLayoutPresets").document(publicDocId)
            if (shouldPublishToGallery) {
                val visibleWidgetCount = config.widgets.count {
                    it.visible && it.hostTarget != WidgetHostTarget.UNPLACED
                }.coerceIn(0, 100)
                val autoSummary = config.buildAutoSummary().take(180)
                runCatching {
                    val existingPublic = if (isOnline) publicRef.get().await().exists() else false
                    val pubTask = if (existingPublic) {
                        publicRef.update(
                            mapOf(
                                "name" to cleanName,
                                "authorLabel" to cleanAuthorLabel,
                                "summary" to autoSummary,
                                "layoutJson" to layoutJson,
                                "changeCount" to changeCount,
                                "widgetCount" to visibleWidgetCount,
                                "menuCount" to MenuLayoutScope.entries.size,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        publicRef.set(
                            mapOf(
                                "authorUid" to uid,
                                "slotId" to slotId,
                                "name" to cleanName,
                                "authorLabel" to cleanAuthorLabel,
                                "summary" to autoSummary,
                                "layoutJson" to layoutJson,
                                "changeCount" to changeCount,
                                "widgetCount" to visibleWidgetCount,
                                "menuCount" to MenuLayoutScope.entries.size,
                                "installCount" to 0,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    if (isOnline) pubTask.await()
                }
            } else {
                // If user reduced changes to <= 50, remove from public community gallery
                runCatching {
                    if (isOnline) {
                        val snap = publicRef.get().await()
                        if (snap.exists()) {
                            publicRef.delete().await()
                        }
                    }
                }
            }

            Result.success(
                SaveLayoutOutcome(
                    slotId = slotId,
                    changeCount = changeCount,
                    publishedToGallery = shouldPublishToGallery
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteUserLayoutPreset(
        slotId: String,
        isOnline: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/layoutPresets/$slotId"
        return try {
            val uid = requireUserId()
            require(LayoutPresetSlots.isCustomSlot(slotId)) {
                "Preset bawaan tidak dapat dihapus."
            }
            val userDocRef = db.collection("users")
                .document(uid)
                .collection("layoutPresets")
                .document(slotId)
            docPath = userDocRef.path

            val deleteTask = userDocRef.delete()
            if (isOnline) {
                deleteTask.await()
            } else {
                deleteTask.addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.DELETE, docPath)
                }
            }

            // Also remove from public gallery if it was published
            runCatching {
                val publicRef = db.collection("publicLayoutPresets").document("${uid}_${slotId}")
                if (isOnline) {
                    val snap = publicRef.get().await()
                    if (snap.exists()) publicRef.delete().await()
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

    suspend fun incrementCommunityInstallCount(
        publicId: String,
        authorUid: String,
        isOnline: Boolean
    ): Result<Unit> {
        val docPath = "publicLayoutPresets/$publicId"
        return try {
            val uid = requireUserId()
            if (publicId.isBlank() || authorUid == uid) return Result.success(Unit)
            val publicRef = db.collection("publicLayoutPresets").document(publicId)
            val task = publicRef.update(
                mapOf(
                    "installCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (isOnline) {
                task.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }
}
