package com.example.data

import android.content.Context
import com.example.data.model.ReceiptBuiltInPresets
import com.example.data.model.ReceiptDesignPreset
import com.example.data.model.ReceiptTemplateDocument
import com.example.util.AppPreferencesStore
import com.google.firebase.Firebase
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
import java.util.UUID

/**
 * Thread-safe process-wide holder + SharedPreferences cache for the currently active
 * ReceiptDesignPreset so all PNG exporters and preview dialogs seamlessly share the active
 * cloud-synced design even offline or across utility entry points.
 */
object ReceiptActiveThemeHolder {
    private val _activePreset = MutableStateFlow(ReceiptBuiltInPresets.defaultPreset)
    val activePreset: StateFlow<ReceiptDesignPreset> = _activePreset.asStateFlow()

    private val _activeStorePreset = MutableStateFlow(ReceiptBuiltInPresets.defaultStorePreset)
    val activeStorePreset: StateFlow<ReceiptDesignPreset> = _activeStorePreset.asStateFlow()

    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        initialized = true
        val prefs = AppPreferencesStore(context)
        prefs.getCachedActiveReceiptPreset()?.let { _activePreset.value = it }
        prefs.getCachedActiveStoreReceiptPreset()?.let { _activeStorePreset.value = it }
    }

    fun current(context: Context? = null): ReceiptDesignPreset {
        if (context != null && !initialized) {
            ensureInitialized(context)
        }
        return _activePreset.value
    }

    fun currentStore(context: Context? = null): ReceiptDesignPreset {
        if (context != null && !initialized) {
            ensureInitialized(context)
        }
        return _activeStorePreset.value
    }

    fun currentForMode(mode: com.example.data.model.ReceiptThemeMode, context: Context? = null): ReceiptDesignPreset =
        when (mode) {
            com.example.data.model.ReceiptThemeMode.HASIL_BUMI -> current(context)
            com.example.data.model.ReceiptThemeMode.STORE -> currentStore(context)
        }

    fun updateActive(preset: ReceiptDesignPreset, context: Context? = null) {
        _activePreset.value = preset
        if (context != null) {
            AppPreferencesStore(context).saveCachedActiveReceiptPreset(preset)
        }
    }

    fun updateActiveStore(preset: ReceiptDesignPreset, context: Context? = null) {
        _activeStorePreset.value = preset
        if (context != null) {
            AppPreferencesStore(context).saveCachedActiveStoreReceiptPreset(preset)
        }
    }
}

/**
 * Cloud Firestore repository for /users/{workspaceUid}/receiptTemplates/{templateId}.
 * Owner has full CRUD; active paired staff has read-only access for synced PNG exports.
 */
class ReceiptTemplateRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(FirestoreProvider.getInstance(context))

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "Pengguna harus masuk dengan Google terlebih dahulu." }
        return uid
    }

    fun observeTemplates(workspaceUid: String): Flow<List<ReceiptDesignPreset>> = flow {
        if (workspaceUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val query = db.collection("users")
            .document(workspaceUid)
            .collection("receiptTemplates")
            .orderBy("sortOrder", Query.Direction.ASCENDING)
        val path = "users/$workspaceUid/receiptTemplates"

        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        val parsed = doc.toObject(
                            ReceiptTemplateDocument::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: return@mapNotNull null
                        ReceiptDesignPreset.fromDocument(parsed.copy(id = doc.id))
                    }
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

    suspend fun fetchTemplatesOnce(workspaceUid: String): List<ReceiptDesignPreset> {
        if (workspaceUid.isBlank()) return emptyList()
        val path = "users/$workspaceUid/receiptTemplates"
        return try {
            val snapshot = db.collection("users")
                .document(workspaceUid)
                .collection("receiptTemplates")
                .orderBy("sortOrder", Query.Direction.ASCENDING)
                .get()
                .await()
            snapshot.documents.mapNotNull { doc ->
                val parsed = doc.toObject(
                    ReceiptTemplateDocument::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: return@mapNotNull null
                ReceiptDesignPreset.fromDocument(parsed.copy(id = doc.id))
            }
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

    suspend fun saveTemplate(
        preset: ReceiptDesignPreset,
        isOnline: Boolean
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/receiptTemplates"
        return try {
            val uid = requireUserId()
            val cleanName = preset.name.trim().take(60).ifBlank { "Tema Nota Kustom" }
            val cleanBuiltInKey = preset.builtInKey.trim().take(40)
            val cleanConfigJson = preset.config.toJsonString()
            require(cleanConfigJson.length in 2..40000) { "Konfigurasi desain nota terlalu besar." }

            val cleanLogo = preset.headerLogoBase64.trim()
            val cleanFooterImg = preset.footerImageBase64.trim()
            require(cleanLogo.length <= 240000) { "Ukuran gambar logo header melebihi batas 240 KB." }
            require(cleanFooterImg.length <= 240000) { "Ukuran gambar footer melebihi batas 240 KB." }

            val isExistingCloudDoc = preset.cloudSaved &&
                preset.id.isNotBlank() &&
                !preset.id.startsWith("builtin_") &&
                preset.createdAt != null

            val targetId = if (isExistingCloudDoc) {
                preset.id
            } else if (preset.id.isNotBlank() && !preset.id.startsWith("builtin_") && preset.id.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) {
                preset.id
            } else {
                "tpl_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            }

            val docRef = db.collection("users")
                .document(uid)
                .collection("receiptTemplates")
                .document(targetId)
            docPath = docRef.path

            val cleanSortOrder = preset.sortOrder.coerceIn(0, 1000)
            val task = if (isExistingCloudDoc) {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "builtInKey" to cleanBuiltInKey,
                        "configJson" to cleanConfigJson,
                        "headerLogoBase64" to cleanLogo,
                        "footerImageBase64" to cleanFooterImg,
                        "sortOrder" to cleanSortOrder,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to cleanName,
                        "builtInKey" to cleanBuiltInKey,
                        "configJson" to cleanConfigJson,
                        "headerLogoBase64" to cleanLogo,
                        "footerImageBase64" to cleanFooterImg,
                        "sortOrder" to cleanSortOrder,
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
            Result.success(targetId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTemplate(
        templateId: String,
        isOnline: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/receiptTemplates/$templateId"
        return try {
            val uid = requireUserId()
            require(templateId.isNotBlank() && !templateId.startsWith("builtin_")) {
                "Preset bawaan tidak dapat dihapus."
            }
            val docRef = db.collection("users")
                .document(uid)
                .collection("receiptTemplates")
                .document(templateId)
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
}
