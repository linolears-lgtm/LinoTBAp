package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import android.util.LruCache
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.NotaRepository
import com.example.data.StoreRepository
import com.example.data.local.LocalCollectionType
import com.example.data.local.LocalMirrorRepository
import com.example.data.model.CatalogEntry
import com.example.data.model.CatalogType
import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.data.model.CustomerExtraAddress
import com.example.data.model.DebtEntryType
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.DeliveryNote
import com.example.data.model.ExpenseEntry
import com.example.data.model.PaymentMethod
import com.example.data.model.StoreApprovalStatus
import com.example.data.model.StoreProduct
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.StoreStockAdjustment
import com.example.domain.StoreProductStockSummary
import com.example.domain.StoreStockLedgerEngine
import com.example.util.ProductPhotoStorageManager
import com.example.util.SyncCollectionKeys
import com.example.util.SyncCursorStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class StoreViewModel(
    private val appContext: Context,
    private val notaRepository: NotaRepository,
    private val appViewModel: AppViewModel,
    private val localMirrorRepository: LocalMirrorRepository = LocalMirrorRepository(appContext),
    private val syncCursorStore: SyncCursorStore = SyncCursorStore(appContext)
) : ViewModel() {

    private val storeRepository = StoreRepository(appContext)
    private val storeSyncMutex = Mutex()
    private val productPhotoCache = LruCache<String, Bitmap>(48)

    private val _workspaceOwnerUid = MutableStateFlow("")
    private val _isStaffMode = MutableStateFlow(false)

    val workspaceOwnerUid: StateFlow<String> = _workspaceOwnerUid.asStateFlow()
    val isStaffMode: StateFlow<Boolean> = _isStaffMode.asStateFlow()

    fun bindWorkspace(ownerUid: String, isStaff: Boolean) {
        _isStaffMode.value = isStaff
        if (_workspaceOwnerUid.value != ownerUid) {
            _workspaceOwnerUid.value = ownerUid
        }
    }

    val products: StateFlow<List<StoreProduct>> = _workspaceOwnerUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList()) else localMirrorRepository.observeStoreProducts(uid)
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val purchases: StateFlow<List<StorePurchase>> = combine(_workspaceOwnerUid, _isStaffMode) { uid, isStaff ->
        if (uid.isBlank() || isStaff) "" else uid
    }
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList()) else localMirrorRepository.observeStorePurchases(uid)
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val sales: StateFlow<List<StoreSale>> = _workspaceOwnerUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList()) else localMirrorRepository.observeStoreSales(uid)
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val deliveryNotes: StateFlow<List<DeliveryNote>> = _workspaceOwnerUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList()) else localMirrorRepository.observeDeliveryNotes(uid)
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val stockAdjustments: StateFlow<List<StoreStockAdjustment>> = _workspaceOwnerUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList()) else localMirrorRepository.observeStoreStockAdjustments(uid)
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    /**
     * Reactive Mode Toko FIFO Stock Ledger map (productId -> full history rows, FIFO closing qty & weighted-average modal).
     */
    val stockSummaries: StateFlow<Map<String, StoreProductStockSummary>> = combine(
        products,
        purchases,
        sales,
        stockAdjustments,
        deliveryNotes
    ) { prods, purch, sls, adjs, dns ->
        StoreStockLedgerEngine.computeAll(
            products = prods,
            purchases = purch,
            sales = sls,
            adjustments = adjs,
            deliveryNotes = dns
        )
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyMap())

    /** Shared Room-backed contacts readable by both Admin and active Staff (no duplicate listener). */
    val sharedContacts: StateFlow<List<CustomerContact>> = appViewModel.sharedWorkspaceContacts

    val pendingSales: StateFlow<List<StoreSale>> = sales
        .map { list -> list.filter { it.isPending } }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val pendingSalesCount: StateFlow<Int> = pendingSales
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.Lazily, 0)

    /**
     * Managed Store units (satuan barang Toko).
     * Starts with default units until the admin adds or renames a unit; afterwards
     * Firestore catalog STORE_UNIT entries act as the authoritative list merged with
     * any unit currently in use by existing products.
     */
    val storeUnits: StateFlow<List<String>> = combine(
        appViewModel.storeUnitCatalogEntries,
        products
    ) { catalogUnits, prods ->
        val locale = java.util.Locale("id", "ID")
        val ordered = linkedMapOf<String, String>()
        val base = if (catalogUnits.isNotEmpty()) {
            catalogUnits.map { it.name.trim() }.filter { it.isNotEmpty() }
        } else {
            DEFAULT_STORE_UNITS
        }
        base.forEach { unit ->
            val key = unit.lowercase(locale)
            if (key !in ordered) ordered[key] = unit
        }
        prods.forEach { prod ->
            val u = prod.unit.trim()
            val key = u.lowercase(locale)
            if (key.isNotEmpty() && key !in ordered) ordered[key] = u
        }
        ordered.values.toList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), DEFAULT_STORE_UNITS)

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private data class StoreFinancialMirrorBundle(
        val products: List<StoreProduct>,
        val sales: List<StoreSale>,
        val purchases: List<StorePurchase>,
        val adjustments: List<StoreStockAdjustment>,
        val deliveryNotes: List<DeliveryNote>
    )

    init {
        // Real-time financial sync: mirror Store products/sales/purchases/adjustments/deliveryNotes into AppViewModel (Admin only)
        viewModelScope.launch {
            combine(_workspaceOwnerUid, _isStaffMode) { uid, isStaff ->
                uid.isNotBlank() && !isStaff
            }
                .distinctUntilChanged()
                .flatMapLatest { shouldSync ->
                    if (!shouldSync) {
                        emptyFlow()
                    } else {
                        combine(products, sales, purchases, stockAdjustments, deliveryNotes) { prods, sls, purch, adjs, dns ->
                            StoreFinancialMirrorBundle(prods, sls, purch, adjs, dns)
                        }
                    }
                }
                .collect { bundle ->
                    appViewModel.syncStoreFinancialsMirror(
                        products = bundle.products,
                        sales = bundle.sales,
                        purchases = bundle.purchases,
                        adjustments = bundle.adjustments,
                        deliveryNotes = bundle.deliveryNotes
                    )
                }
        }

        // Bounded realtime listener ONLY for PENDING staff orders (instead of listening to all historical sales)
        viewModelScope.launch {
            _workspaceOwnerUid
                .flatMapLatest { uid ->
                    if (uid.isBlank()) emptyFlow()
                    else storeRepository.observePendingSales(uid)
                        .map { uid to it }
                        .catch { err ->
                            if (err is CancellationException) throw err
                            Log.w(TAG, "observePendingSales error", err)
                        }
                }
                .collect { (uid, pendingList) ->
                    if (pendingList.isNotEmpty()) {
                        runCatching { localMirrorRepository.upsertStoreSales(uid, pendingList) }
                    }
                }
        }

        // Trigger incremental Store delta sync when workspace binds or device returns online
        viewModelScope.launch {
            combine(_workspaceOwnerUid, _isStaffMode, appViewModel.isOnline) { uid, isStaff, online ->
                Triple(uid, isStaff, online)
            }
                .distinctUntilChanged()
                .collect { (uid, isStaff, online) ->
                    if (uid.isNotBlank() && online) {
                        syncStoreDeltaInternal(uid, isStaff, force = false)
                    }
                }
        }
    }

    fun syncStoreDelta(force: Boolean = true) {
        val uid = _workspaceOwnerUid.value
        if (uid.isBlank() || !appViewModel.isOnline.value) return
        viewModelScope.launch {
            syncStoreDeltaInternal(uid, _isStaffMode.value, force = force)
        }
    }

    private suspend fun syncStoreDeltaInternal(
        ownerUid: String,
        isStaff: Boolean,
        force: Boolean
    ) {
        if (ownerUid.isBlank() || !appViewModel.isOnline.value) return
        val lastSyncKey = "store_meta_last_delta"
        val now = System.currentTimeMillis()
        if (!force &&
            syncCursorStore.getCursorMillis(ownerUid, lastSyncKey) > 0L &&
            now - syncCursorStore.getCursorMillis(ownerUid, lastSyncKey) < STORE_DELTA_THROTTLE_MILLIS
        ) {
            return
        }

        storeSyncMutex.withLock {
            val recheckNow = System.currentTimeMillis()
            if (!force &&
                syncCursorStore.getCursorMillis(ownerUid, lastSyncKey) > 0L &&
                recheckNow - syncCursorStore.getCursorMillis(ownerUid, lastSyncKey) < STORE_DELTA_THROTTLE_MILLIS
            ) {
                return
            }

            coroutineScope {
                val prodCursor = syncCursorStore.getCursorMillis(ownerUid, SyncCollectionKeys.STORE_PRODUCTS)
                val saleCursor = syncCursorStore.getCursorMillis(ownerUid, SyncCollectionKeys.STORE_SALES)
                val dnCursor = syncCursorStore.getCursorMillis(ownerUid, SyncCollectionKeys.DELIVERY_NOTES)
                val adjCursor = syncCursorStore.getCursorMillis(ownerUid, SyncCollectionKeys.STORE_STOCK_ADJUSTMENTS)
                val purchCursor = syncCursorStore.getCursorMillis(ownerUid, SyncCollectionKeys.STORE_PURCHASES)

                val prodDef = async { storeRepository.fetchProductsDelta(ownerUid, prodCursor) }
                val saleDef = async { storeRepository.fetchSalesDelta(ownerUid, saleCursor) }
                val dnDef = async { storeRepository.fetchDeliveryNotesDelta(ownerUid, dnCursor) }
                val adjDef = async { storeRepository.fetchStockAdjustmentsDelta(ownerUid, adjCursor) }
                val purchDef = if (!isStaff) async { storeRepository.fetchPurchasesDelta(ownerUid, purchCursor) } else null

                prodDef.await().onSuccess { delta ->
                    if (delta.items.isNotEmpty()) {
                        localMirrorRepository.upsertStoreProducts(ownerUid, delta.items)
                        delta.items.forEach { productPhotoCache.remove(it.id) }
                    }
                    syncCursorStore.setCursorMillis(
                        ownerUid,
                        SyncCollectionKeys.STORE_PRODUCTS,
                        maxOf(delta.maxUpdatedAtMillis, if (prodCursor == 0L) System.currentTimeMillis() else prodCursor)
                    )
                }.onFailure { Log.w(TAG, "Delta storeProducts failed: ${it.message}") }

                saleDef.await().onSuccess { delta ->
                    if (delta.items.isNotEmpty()) localMirrorRepository.upsertStoreSales(ownerUid, delta.items)
                    syncCursorStore.setCursorMillis(
                        ownerUid,
                        SyncCollectionKeys.STORE_SALES,
                        maxOf(delta.maxUpdatedAtMillis, if (saleCursor == 0L) System.currentTimeMillis() else saleCursor)
                    )
                }.onFailure { Log.w(TAG, "Delta storeSales failed: ${it.message}") }

                dnDef.await().onSuccess { delta ->
                    if (delta.items.isNotEmpty()) localMirrorRepository.upsertDeliveryNotes(ownerUid, delta.items)
                    syncCursorStore.setCursorMillis(
                        ownerUid,
                        SyncCollectionKeys.DELIVERY_NOTES,
                        maxOf(delta.maxUpdatedAtMillis, if (dnCursor == 0L) System.currentTimeMillis() else dnCursor)
                    )
                }.onFailure { Log.w(TAG, "Delta deliveryNotes failed: ${it.message}") }

                adjDef.await().onSuccess { delta ->
                    if (delta.items.isNotEmpty()) localMirrorRepository.upsertStoreStockAdjustments(ownerUid, delta.items)
                    syncCursorStore.setCursorMillis(
                        ownerUid,
                        SyncCollectionKeys.STORE_STOCK_ADJUSTMENTS,
                        maxOf(delta.maxUpdatedAtMillis, if (adjCursor == 0L) System.currentTimeMillis() else adjCursor)
                    )
                }.onFailure { Log.w(TAG, "Delta storeStockAdjustments failed: ${it.message}") }

                purchDef?.await()?.onSuccess { delta ->
                    if (delta.items.isNotEmpty()) localMirrorRepository.upsertStorePurchases(ownerUid, delta.items)
                    syncCursorStore.setCursorMillis(
                        ownerUid,
                        SyncCollectionKeys.STORE_PURCHASES,
                        maxOf(delta.maxUpdatedAtMillis, if (purchCursor == 0L) System.currentTimeMillis() else purchCursor)
                    )
                }?.onFailure { Log.w(TAG, "Delta storePurchases failed: ${it.message}") }

                syncCursorStore.setCursorMillis(ownerUid, lastSyncKey, System.currentTimeMillis())
            }
        }
    }

    suspend fun loadProductPhotoBitmap(product: StoreProduct): Bitmap? {
        if (product.id.isBlank()) return null
        if (!product.hasPhoto && product.photoBase64.isBlank()) return null
        productPhotoCache.get(product.id)?.let { return it }

        val fromDisk = ProductPhotoStorageManager.loadBitmap(appContext, product.id)
        if (fromDisk != null) {
            productPhotoCache.put(product.id, fromDisk)
            return fromDisk
        }

        if (product.photoBase64.isNotBlank()) {
            val decoded = withContext(Dispatchers.IO) {
                ProductPhotoStorageManager.saveBase64(appContext, product.id, product.photoBase64)
                runCatching {
                    val bytes = Base64.decode(product.photoBase64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }.getOrNull()
            }
            if (decoded != null) productPhotoCache.put(product.id, decoded)
            return decoded
        }

        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank() || !appViewModel.isOnline.value) return null
        val remoteBase64 = storeRepository.fetchProductPhoto(ownerUid, product.id).getOrNull()
            ?.takeIf { it.isNotBlank() } ?: return null
        val decoded = ProductPhotoStorageManager.loadBitmap(appContext, product.id)
            ?: withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = Base64.decode(remoteBase64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }.getOrNull()
            }
        if (decoded != null) productPhotoCache.put(product.id, decoded)
        return decoded
    }

    suspend fun loadProductPhotoBase64(product: StoreProduct): String {
        if (product.id.isBlank()) return product.photoBase64
        if (product.photoBase64.isNotBlank()) return product.photoBase64
        ProductPhotoStorageManager.readBase64(appContext, product.id)?.let { return it }
        if (!product.hasPhoto) return ""
        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank() || !appViewModel.isOnline.value) return ""
        return storeRepository.fetchProductPhoto(ownerUid, product.id).getOrNull().orEmpty()
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun saveProduct(
        product: StoreProduct,
        onResult: (Result<StoreProduct>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank() || _isStaffMode.value) {
            onResult(Result.failure(IllegalStateException("Hanya Admin yang dapat mengubah Master Barang.")))
            return
        }
        viewModelScope.launch {
            _isSaving.value = true
            val res = storeRepository.saveProduct(ownerUid, product, appViewModel.isOnline.value)
            _isSaving.value = false
            res.onSuccess { saved ->
                productPhotoCache.remove(saved.id)
                localMirrorRepository.upsertStoreProducts(ownerUid, listOf(saved))
                _statusMessage.value = "Barang '${saved.name}' berhasil disimpan."
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Gagal menyimpan barang."
            }
            onResult(res)
        }
    }

    fun addStoreUnit(
        unitName: String,
        onResult: (Result<String>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        val clean = unitName.trim().take(30)
        if (ownerUid.isBlank() || _isStaffMode.value) {
            onResult(Result.failure(IllegalStateException("Hanya Admin yang dapat mengelola satuan Toko.")))
            return
        }
        if (clean.isEmpty()) {
            onResult(Result.failure(IllegalArgumentException("Nama satuan tidak boleh kosong.")))
            return
        }
        if (storeUnits.value.any { it.equals(clean, ignoreCase = true) }) {
            _statusMessage.value = "Satuan '$clean' sudah ada."
            onResult(Result.success(clean))
            return
        }
        viewModelScope.launch {
            _isSaving.value = true
            val res = notaRepository.saveStoreUnit(
                ownerUid = ownerUid,
                unitName = clean,
                existingUnitCatalogEntries = appViewModel.storeUnitCatalogEntries.value,
                seedUnitsIfEmpty = storeUnits.value,
                isOnline = appViewModel.isOnline.value
            )
            _isSaving.value = false
            res.onSuccess { added ->
                val docId = NotaRepository.buildCatalogDocId(CatalogType.STORE_UNIT, added)
                val toUpsert = buildList {
                    if (appViewModel.storeUnitCatalogEntries.value.isEmpty()) {
                        storeUnits.value.map { it.trim().take(30) }.filter { it.isNotEmpty() }.forEach { seed ->
                            add(
                                CatalogEntry(
                                    id = NotaRepository.buildCatalogDocId(CatalogType.STORE_UNIT, seed),
                                    userId = ownerUid,
                                    entryType = CatalogType.STORE_UNIT.name,
                                    name = seed
                                )
                            )
                        }
                    }
                    add(
                        CatalogEntry(
                            id = docId,
                            userId = ownerUid,
                            entryType = CatalogType.STORE_UNIT.name,
                            name = added
                        )
                    )
                }
                localMirrorRepository.upsertCatalog(ownerUid, toUpsert)
                _statusMessage.value = "Satuan baru '$added' ditambahkan."
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Gagal menambah satuan."
            }
            onResult(res)
        }
    }

    fun renameStoreUnit(
        oldUnit: String,
        newUnit: String,
        onResult: (Result<Int>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        val cleanOld = oldUnit.trim()
        val cleanNew = newUnit.trim().take(30)
        if (ownerUid.isBlank() || _isStaffMode.value) {
            onResult(Result.failure(IllegalStateException("Hanya Admin yang dapat mengubah nama satuan Toko.")))
            return
        }
        if (cleanNew.isEmpty()) {
            onResult(Result.failure(IllegalArgumentException("Nama satuan baru wajib diisi.")))
            return
        }
        if (cleanOld == cleanNew) {
            onResult(Result.success(0))
            return
        }
        viewModelScope.launch {
            _isSaving.value = true
            val currentUnitEntries = appViewModel.storeUnitCatalogEntries.value
            val currentEffectiveUnits = storeUnits.value
            val catRes = notaRepository.renameStoreUnitCatalog(
                ownerUid = ownerUid,
                oldUnit = cleanOld,
                newUnit = cleanNew,
                existingUnitCatalogEntries = currentUnitEntries,
                currentEffectiveUnits = currentEffectiveUnits,
                isOnline = appViewModel.isOnline.value
            )
            if (catRes.isFailure) {
                _isSaving.value = false
                val err = catRes.exceptionOrNull()
                _statusMessage.value = err?.message ?: "Gagal mengganti nama satuan."
                onResult(Result.failure(err ?: IllegalStateException("Gagal mengganti nama satuan.")))
                return@launch
            }
            if (currentUnitEntries.isEmpty()) {
                val replaced = currentEffectiveUnits
                    .map { if (it.trim().equals(cleanOld, ignoreCase = true)) cleanNew else it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinctBy { it.lowercase(java.util.Locale("id", "ID")) }
                    .map { u ->
                        CatalogEntry(
                            id = NotaRepository.buildCatalogDocId(CatalogType.STORE_UNIT, u),
                            userId = ownerUid,
                            entryType = CatalogType.STORE_UNIT.name,
                            name = u
                        )
                    }
                localMirrorRepository.upsertCatalog(ownerUid, replaced)
            } else {
                val oldIds = currentUnitEntries
                    .filter { it.name.trim().equals(cleanOld, ignoreCase = true) && it.id.isNotBlank() }
                    .map { it.id }
                localMirrorRepository.deleteRecords(ownerUid, LocalCollectionType.CATALOG, oldIds)
                localMirrorRepository.upsertCatalog(
                    ownerUid,
                    listOf(
                        CatalogEntry(
                            id = NotaRepository.buildCatalogDocId(CatalogType.STORE_UNIT, cleanNew),
                            userId = ownerUid,
                            entryType = CatalogType.STORE_UNIT.name,
                            name = cleanNew
                        )
                    )
                )
            }
            val currentProductsList = products.value
            val prodRes = storeRepository.renameProductUnitBatch(
                ownerUid = ownerUid,
                oldUnit = cleanOld,
                newUnit = cleanNew,
                currentProducts = currentProductsList,
                isOnline = appViewModel.isOnline.value
            )
            _isSaving.value = false
            prodRes.onSuccess { updatedCount ->
                val updatedProducts = currentProductsList
                    .filter { it.id.isNotBlank() && it.unit.trim().equals(cleanOld, ignoreCase = true) }
                    .map { it.copy(unit = cleanNew) }
                if (updatedProducts.isNotEmpty()) {
                    localMirrorRepository.upsertStoreProducts(ownerUid, updatedProducts)
                }
                _statusMessage.value = if (updatedCount > 0) {
                    "Satuan '$cleanOld' diubah menjadi '$cleanNew' ($updatedCount barang ikut diperbarui)."
                } else {
                    "Satuan '$cleanOld' diubah menjadi '$cleanNew'."
                }
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Satuan diubah, namun gagal memperbarui sebagian barang."
            }
            onResult(prodRes)
        }
    }

    companion object {
        private const val TAG = "StoreViewModel"
        private const val STORE_DELTA_THROTTLE_MILLIS = 30_000L
        val DEFAULT_STORE_UNITS = listOf("zak", "pcs", "buah", "dus", "kg", "liter", "karung", "ikat")
    }

    fun deleteProduct(
        productId: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank() || _isStaffMode.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val res = storeRepository.deleteProduct(ownerUid, productId, appViewModel.isOnline.value)
            _isSaving.value = false
            res.onSuccess {
                productPhotoCache.remove(productId)
                localMirrorRepository.deleteRecord(ownerUid, LocalCollectionType.STORE_PRODUCTS, productId)
                _statusMessage.value = "Barang dihapus."
            }
                .onFailure { _statusMessage.value = it.message ?: "Gagal menghapus barang." }
            onResult(res)
        }
    }

    fun savePurchase(
        purchase: StorePurchase,
        onResult: (Result<StorePurchase>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank() || _isStaffMode.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val currentProductsList = products.value
            val res = storeRepository.savePurchase(
                ownerUid = ownerUid,
                purchase = purchase,
                currentProducts = currentProductsList,
                isOnline = appViewModel.isOnline.value
            )
            _isSaving.value = false
            res.onSuccess { saved ->
                localMirrorRepository.upsertStorePurchases(ownerUid, listOf(saved))
                val productById = currentProductsList.associateBy { it.id }
                val qtyDeltaById = mutableMapOf<String, Double>()
                val latestBuyById = mutableMapOf<String, Double>()
                saved.items.forEach { item ->
                    if (item.productId.isNotBlank()) {
                        qtyDeltaById[item.productId] = (qtyDeltaById[item.productId] ?: 0.0) + item.qty
                        if (item.buyPrice > 0.0) latestBuyById[item.productId] = item.buyPrice
                    }
                }
                val touchedProducts = qtyDeltaById.mapNotNull { (pid, delta) ->
                    productById[pid]?.let { existing ->
                        existing.copy(
                            stockQty = existing.stockQty + delta,
                            referenceBuyPrice = latestBuyById[pid] ?: existing.referenceBuyPrice
                        )
                    }
                }
                if (touchedProducts.isNotEmpty()) {
                    localMirrorRepository.upsertStoreProducts(ownerUid, touchedProducts)
                }
                _statusMessage.value = "Pembelian stok berhasil disimpan & stok bertambah otomatis."
            }.onFailure {
                _statusMessage.value = it.message ?: "Gagal menyimpan pembelian stok."
            }
            onResult(res)
        }
    }

    fun saveSale(
        sale: StoreSale,
        onResult: (Result<StoreSale>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank()) {
            onResult(Result.failure(IllegalStateException("Workspace belum siap.")))
            return
        }
        val isAdminWriter = !_isStaffMode.value
        // Estimate exact FIFO cost for every line item from current FIFO lots
        val summaries = stockSummaries.value
        val enrichedItems = sale.items.map { item ->
            val summary = summaries[item.productId]
            val est = StoreStockLedgerEngine.estimateFifoOutflow(summary, item.buyPrice, item.qty)
            item.copy(buyPrice = est.averageFifoUnitCost)
        }
        val totalFifoCost = enrichedItems.sumOf { it.buyPrice * it.qty }
        val enrichedSale = sale.copy(
            items = enrichedItems,
            fifoCostTotal = totalFifoCost
        )

        viewModelScope.launch {
            _isSaving.value = true
            val currentProductsList = products.value
            val res = storeRepository.saveSale(
                ownerUid = ownerUid,
                sale = enrichedSale,
                currentProducts = currentProductsList,
                isAdminWriter = isAdminWriter,
                isOnline = appViewModel.isOnline.value
            )
            _isSaving.value = false
            res.onSuccess { saved ->
                localMirrorRepository.upsertStoreSales(ownerUid, listOf(saved))
                if (saved.isApproved) {
                    val productById = currentProductsList.associateBy { it.id }
                    val qtySoldById = mutableMapOf<String, Double>()
                    val latestSellById = mutableMapOf<String, Double>()
                    saved.items.forEach { item ->
                        if (item.productId.isNotBlank()) {
                            qtySoldById[item.productId] = (qtySoldById[item.productId] ?: 0.0) + item.qty
                            if (item.unitPrice > 0.0) latestSellById[item.productId] = item.unitPrice
                        }
                    }
                    val touched = qtySoldById.mapNotNull { (pid, qty) ->
                        productById[pid]?.let { existing ->
                            existing.copy(
                                stockQty = existing.stockQty - qty,
                                referenceSellPrice = latestSellById[pid] ?: existing.referenceSellPrice
                            )
                        }
                    }
                    if (touched.isNotEmpty()) {
                        localMirrorRepository.upsertStoreProducts(ownerUid, touched)
                    }
                }
                _statusMessage.value = if (saved.isApproved) {
                    if (saved.deferredDelivery) {
                        "Nota Tunda Antar (D/O) ${saved.orderNumber} tersimpan & stok pembukuan terpotong (FIFO)."
                    } else {
                        "Nota Toko ${saved.orderNumber} tersimpan & stok terpotong (FIFO)."
                    }
                } else {
                    "Nota Toko ${saved.orderNumber} terkirim (Menunggu Review Admin)."
                }
                if (saved.documentationPhotoFileName.isNotBlank() && saved.documentationPhotoDriveFileId.isBlank()) {
                    appViewModel.uploadDoPhotoToDriveSilent(saved.documentationPhotoFileName) { driveId ->
                        updateSaleDocumentationPhoto(
                            saleId = saved.id,
                            fileName = saved.documentationPhotoFileName,
                            driveFileId = driveId,
                            autoUploadToDrive = false
                        )
                    }
                }
            }.onFailure {
                _statusMessage.value = it.message ?: "Gagal menyimpan penjualan toko."
            }
            onResult(res)
        }
    }

    fun approveSalesBatch(
        selectedSales: List<StoreSale>,
        onResult: (Result<Int>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank() || _isStaffMode.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val currentProductsList = products.value
            val res = storeRepository.approveSalesBatch(
                ownerUid = ownerUid,
                salesToApprove = selectedSales,
                currentProducts = currentProductsList,
                isOnline = appViewModel.isOnline.value
            )
            _isSaving.value = false
            res.onSuccess { count ->
                val pendingApproved = selectedSales.filter { it.isPending && it.id.isNotBlank() }
                    .map { it.copy(approvalStatus = StoreApprovalStatus.APPROVED.name) }
                if (pendingApproved.isNotEmpty()) {
                    localMirrorRepository.upsertStoreSales(ownerUid, pendingApproved)
                    val productById = currentProductsList.associateBy { it.id }
                    val totalSoldById = mutableMapOf<String, Double>()
                    val latestSellById = mutableMapOf<String, Double>()
                    pendingApproved.forEach { sale ->
                        sale.items.forEach { item ->
                            if (item.productId.isNotBlank()) {
                                totalSoldById[item.productId] = (totalSoldById[item.productId] ?: 0.0) + item.qty
                                if (item.unitPrice > 0.0) latestSellById[item.productId] = item.unitPrice
                            }
                        }
                    }
                    val touched = totalSoldById.mapNotNull { (pid, qty) ->
                        productById[pid]?.let { existing ->
                            existing.copy(
                                stockQty = existing.stockQty - qty,
                                referenceSellPrice = latestSellById[pid] ?: existing.referenceSellPrice
                            )
                        }
                    }
                    if (touched.isNotEmpty()) {
                        localMirrorRepository.upsertStoreProducts(ownerUid, touched)
                    }
                }
                _statusMessage.value = "$count nota karyawan disetujui. Stok & kas tersinkron otomatis."
            }.onFailure {
                _statusMessage.value = it.message ?: "Gagal menyetujui nota karyawan."
            }
            onResult(res)
        }
    }

    fun rejectSale(
        saleId: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank() || _isStaffMode.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val res = storeRepository.rejectOrDeleteSale(ownerUid, saleId, appViewModel.isOnline.value)
            _isSaving.value = false
            res.onSuccess {
                localMirrorRepository.deleteRecord(ownerUid, LocalCollectionType.STORE_SALES, saleId)
                _statusMessage.value = "Nota penjualan dihapus."
            }
                .onFailure { _statusMessage.value = it.message ?: "Gagal menghapus nota." }
            onResult(res)
        }
    }

    fun deletePurchase(
        purchaseId: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank() || _isStaffMode.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val res = storeRepository.deletePurchase(ownerUid, purchaseId, appViewModel.isOnline.value)
            _isSaving.value = false
            res.onSuccess {
                localMirrorRepository.deleteRecord(ownerUid, LocalCollectionType.STORE_PURCHASES, purchaseId)
                _statusMessage.value = "Nota pembelian stok dihapus."
            }
                .onFailure { _statusMessage.value = it.message ?: "Gagal menghapus pembelian." }
            onResult(res)
        }
    }

    fun deleteStockAdjustment(
        adjustment: StoreStockAdjustment,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank() || _isStaffMode.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val res = storeRepository.deleteStockAdjustment(ownerUid, adjustment, appViewModel.isOnline.value)
            _isSaving.value = false
            res.onSuccess {
                localMirrorRepository.deleteRecord(ownerUid, LocalCollectionType.STORE_STOCK_ADJUSTMENTS, adjustment.id)
                if (adjustment.linkedExpenseId.isNotBlank()) {
                    localMirrorRepository.deleteRecord(ownerUid, LocalCollectionType.EXPENSES, adjustment.linkedExpenseId)
                }
                _statusMessage.value = "Penyesuaian stok ${adjustment.voucherNumber} dihapus."
            }
                .onFailure { _statusMessage.value = it.message ?: "Gagal menghapus penyesuaian stok." }
            onResult(res)
        }
    }

    fun updateProductOpeningStock(
        product: StoreProduct,
        newOpeningStockQty: Double,
        newOpeningUnitCost: Double,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank() || _isStaffMode.value) return
        val openDate = product.openingStockDateMillis.takeIf { d -> d > 0L } ?: System.currentTimeMillis()
        val updatedProducts = products.value.map {
            if (it.id == product.id) {
                it.copy(
                    openingStockQty = newOpeningStockQty,
                    openingUnitCost = newOpeningUnitCost,
                    openingStockDateMillis = openDate
                )
            } else it
        }
        val recomputed = StoreStockLedgerEngine.computeAll(
            products = updatedProducts,
            purchases = purchases.value,
            sales = sales.value,
            adjustments = stockAdjustments.value
        )[product.id]
        val finalClosing = recomputed?.closingQty ?: newOpeningStockQty
        val finalAvgCost = recomputed?.weightedAvgUnitCost ?: newOpeningUnitCost

        viewModelScope.launch {
            _isSaving.value = true
            val res = storeRepository.updateProductOpeningStock(
                ownerUid = ownerUid,
                product = product,
                newOpeningStockQty = newOpeningStockQty,
                newOpeningUnitCost = newOpeningUnitCost,
                recomputedClosingQty = finalClosing,
                recomputedAvgCost = finalAvgCost,
                isOnline = appViewModel.isOnline.value
            )
            _isSaving.value = false
            res.onSuccess {
                localMirrorRepository.upsertStoreProducts(
                    ownerUid,
                    listOf(
                        product.copy(
                            openingStockQty = newOpeningStockQty,
                            openingUnitCost = newOpeningUnitCost,
                            openingStockDateMillis = openDate,
                            stockQty = finalClosing,
                            referenceBuyPrice = finalAvgCost
                        )
                    )
                )
                _statusMessage.value = "Stok Awal '${product.name}' diperbarui (PIN Admin terverifikasi)."
            }
                .onFailure { _statusMessage.value = it.message ?: "Gagal memperbarui Stok Awal." }
            onResult(res)
        }
    }

    fun recordStockLoss(
        product: StoreProduct,
        lossQty: Double,
        reason: String,
        onResult: (Result<StoreStockAdjustment>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank() || _isStaffMode.value) return
        val currentSummary = stockSummaries.value[product.id]
        val est = StoreStockLedgerEngine.estimateFifoOutflow(currentSummary, product.referenceBuyPrice, lossQty)
        val previewAdj = StoreStockAdjustment(
            id = "preview_loss",
            adjustmentDateMillis = System.currentTimeMillis(),
            adjustmentType = com.example.data.model.StoreStockAdjustmentType.STOCK_LOSS.name,
            sourceProductId = product.id,
            sourceProductName = product.name,
            sourceUnit = product.unit,
            sourceQty = lossQty,
            sourceFifoUnitCost = est.averageFifoUnitCost,
            totalFifoCost = est.totalFifoCost,
            reason = reason
        )
        val recomputed = StoreStockLedgerEngine.computeAll(
            products = products.value,
            purchases = purchases.value,
            sales = sales.value,
            adjustments = stockAdjustments.value + previewAdj
        )[product.id]
        val nextClosing = recomputed?.closingQty ?: (product.stockQty - lossQty)
        val nextAvg = recomputed?.weightedAvgUnitCost ?: product.referenceBuyPrice

        viewModelScope.launch {
            _isSaving.value = true
            val res = storeRepository.recordStockLoss(
                ownerUid = ownerUid,
                product = product,
                lossQty = lossQty,
                fifoUnitCost = est.averageFifoUnitCost,
                totalLossValue = est.totalFifoCost,
                reason = reason,
                newClosingQty = nextClosing,
                newAvgCost = nextAvg,
                isOnline = appViewModel.isOnline.value
            )
            _isSaving.value = false
            res.onSuccess { adj ->
                localMirrorRepository.upsertStoreStockAdjustments(ownerUid, listOf(adj))
                localMirrorRepository.upsertStoreProducts(
                    ownerUid,
                    listOf(product.copy(stockQty = nextClosing, referenceBuyPrice = nextAvg))
                )
                if (adj.linkedExpenseId.isNotBlank() && adj.totalFifoCost > 0.01) {
                    val expNote = "${adj.voucherNumber} • ${product.name.trim()} ($lossQty ${product.unit.trim()}): ${adj.reason}".take(200)
                    localMirrorRepository.upsertExpenses(
                        ownerUid,
                        listOf(
                            ExpenseEntry(
                                id = adj.linkedExpenseId,
                                userId = ownerUid,
                                expenseDateMillis = adj.adjustmentDateMillis,
                                categoryName = "Kerugian / Hilang Stok Toko",
                                amount = adj.totalFifoCost.coerceAtLeast(0.01),
                                paymentMethod = "INVENTORY_LOSS",
                                note = expNote,
                                accountId = "",
                                accountName = "Penyesuaian Persediaan",
                                nonCashAdjustment = true,
                                sourceModule = "TOKO_BARANG",
                                linkedAdjustmentId = adj.id
                            )
                        )
                    )
                }
                _statusMessage.value = "Lapor Hilang ${adj.voucherNumber} tersimpan & dicatat sebagai Beban Kerugian Stok."
            }.onFailure {
                _statusMessage.value = it.message ?: "Gagal mencatat Lapor Hilang Stok."
            }
            onResult(res)
        }
    }

    fun recordManufacture(
        sourceProduct: StoreProduct,
        sourceQty: Double,
        targetProduct: StoreProduct,
        targetQty: Double,
        reason: String,
        onResult: (Result<StoreStockAdjustment>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank() || _isStaffMode.value) return
        val currentSummary = stockSummaries.value[sourceProduct.id]
        val est = StoreStockLedgerEngine.estimateFifoOutflow(currentSummary, sourceProduct.referenceBuyPrice, sourceQty)
        val derivedTargetUnitCost = if (targetQty > 0.0) est.totalFifoCost / targetQty else 0.0

        val previewAdj = StoreStockAdjustment(
            id = "preview_mfg",
            adjustmentDateMillis = System.currentTimeMillis(),
            adjustmentType = com.example.data.model.StoreStockAdjustmentType.MANUFACTURE.name,
            sourceProductId = sourceProduct.id,
            sourceProductName = sourceProduct.name,
            sourceUnit = sourceProduct.unit,
            sourceQty = sourceQty,
            sourceFifoUnitCost = est.averageFifoUnitCost,
            totalFifoCost = est.totalFifoCost,
            targetProductId = targetProduct.id,
            targetProductName = targetProduct.name,
            targetUnit = targetProduct.unit,
            targetQty = targetQty,
            targetDerivedUnitCost = derivedTargetUnitCost,
            reason = reason
        )
        val recomputedAll = StoreStockLedgerEngine.computeAll(
            products = products.value,
            purchases = purchases.value,
            sales = sales.value,
            adjustments = stockAdjustments.value + previewAdj
        )
        val srcSummary = recomputedAll[sourceProduct.id]
        val dstSummary = recomputedAll[targetProduct.id]
        val nextSrcClosing = srcSummary?.closingQty ?: (sourceProduct.stockQty - sourceQty)
        val nextSrcAvg = srcSummary?.weightedAvgUnitCost ?: sourceProduct.referenceBuyPrice
        val nextDstClosing = dstSummary?.closingQty ?: (targetProduct.stockQty + targetQty)
        val nextDstAvg = dstSummary?.weightedAvgUnitCost ?: derivedTargetUnitCost

        viewModelScope.launch {
            _isSaving.value = true
            val res = storeRepository.recordManufacture(
                ownerUid = ownerUid,
                sourceProduct = sourceProduct,
                sourceQty = sourceQty,
                targetProduct = targetProduct,
                targetQty = targetQty,
                sourceFifoUnitCost = est.averageFifoUnitCost,
                totalFifoCost = est.totalFifoCost,
                targetDerivedUnitCost = derivedTargetUnitCost,
                reason = reason,
                newSourceClosingQty = nextSrcClosing,
                newSourceAvgCost = nextSrcAvg,
                newTargetClosingQty = nextDstClosing,
                newTargetAvgCost = nextDstAvg,
                isOnline = appViewModel.isOnline.value
            )
            _isSaving.value = false
            res.onSuccess { adj ->
                localMirrorRepository.upsertStoreStockAdjustments(ownerUid, listOf(adj))
                localMirrorRepository.upsertStoreProducts(
                    ownerUid,
                    listOf(
                        sourceProduct.copy(stockQty = nextSrcClosing, referenceBuyPrice = nextSrcAvg),
                        targetProduct.copy(stockQty = nextDstClosing, referenceBuyPrice = nextDstAvg)
                    )
                )
                _statusMessage.value = "Manufaktur ${adj.voucherNumber}: ${sourceProduct.name} -> ${targetProduct.name} tersimpan (Modal baru dihitung otomatis)."
            }.onFailure {
                _statusMessage.value = it.message ?: "Gagal menyimpan Manufaktur."
            }
            onResult(res)
        }
    }

    fun saveDeliveryNote(
        note: DeliveryNote,
        onResult: (Result<DeliveryNote>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank()) return
        viewModelScope.launch {
            _isSaving.value = true
            val res = storeRepository.saveDeliveryNote(ownerUid, note, appViewModel.isOnline.value)
            _isSaving.value = false
            res.onSuccess { saved ->
                localMirrorRepository.upsertDeliveryNotes(ownerUid, listOf(saved))
                _statusMessage.value = if (saved.deferredDeliveryOrder) {
                    "Nota Antaran D/O ${saved.deliveryNumber} tersimpan & siap dicetak."
                } else {
                    "Surat Jalan ${saved.deliveryNumber} siap dicetak."
                }
                if (saved.documentationPhotoFileName.isNotBlank() && saved.documentationPhotoDriveFileId.isBlank()) {
                    appViewModel.uploadDoPhotoToDriveSilent(saved.documentationPhotoFileName) { driveId ->
                        updateDeliveryNoteDocumentationPhoto(
                            deliveryNoteId = saved.id,
                            fileName = saved.documentationPhotoFileName,
                            driveFileId = driveId,
                            autoUploadToDrive = false
                        )
                    }
                }
            }.onFailure {
                _statusMessage.value = it.message ?: "Gagal menyimpan Surat Jalan."
            }
            onResult(res)
        }
    }

    fun updateSaleDocumentationPhoto(
        saleId: String,
        fileName: String,
        driveFileId: String = "",
        autoUploadToDrive: Boolean = true,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank() || saleId.isBlank()) return
        viewModelScope.launch {
            val res = storeRepository.updateSaleDocumentationPhoto(
                ownerUid = ownerUid,
                saleId = saleId,
                fileName = fileName,
                driveFileId = driveFileId,
                isOnline = appViewModel.isOnline.value
            )
            res.onSuccess {
                sales.value.firstOrNull { it.id == saleId }?.let { existing ->
                    localMirrorRepository.upsertStoreSales(
                        ownerUid,
                        listOf(
                            existing.copy(
                                documentationPhotoFileName = fileName.trim().take(120),
                                documentationPhotoDriveFileId = driveFileId.trim().take(128)
                            )
                        )
                    )
                }
                if (autoUploadToDrive && fileName.isNotBlank() && driveFileId.isBlank()) {
                    appViewModel.uploadDoPhotoToDriveSilent(fileName) { uploadedId ->
                        updateSaleDocumentationPhoto(
                            saleId = saleId,
                            fileName = fileName,
                            driveFileId = uploadedId,
                            autoUploadToDrive = false
                        )
                    }
                }
            }
            onResult(res)
        }
    }

    fun updateDeliveryNoteDocumentationPhoto(
        deliveryNoteId: String,
        fileName: String,
        driveFileId: String = "",
        autoUploadToDrive: Boolean = true,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank() || deliveryNoteId.isBlank()) return
        viewModelScope.launch {
            val res = storeRepository.updateDeliveryNoteDocumentationPhoto(
                ownerUid = ownerUid,
                deliveryNoteId = deliveryNoteId,
                fileName = fileName,
                driveFileId = driveFileId,
                isOnline = appViewModel.isOnline.value
            )
            res.onSuccess {
                deliveryNotes.value.firstOrNull { it.id == deliveryNoteId }?.let { existing ->
                    localMirrorRepository.upsertDeliveryNotes(
                        ownerUid,
                        listOf(
                            existing.copy(
                                documentationPhotoFileName = fileName.trim().take(120),
                                documentationPhotoDriveFileId = driveFileId.trim().take(128)
                            )
                        )
                    )
                }
                if (autoUploadToDrive && fileName.isNotBlank() && driveFileId.isBlank()) {
                    appViewModel.uploadDoPhotoToDriveSilent(fileName) { uploadedId ->
                        updateDeliveryNoteDocumentationPhoto(
                            deliveryNoteId = deliveryNoteId,
                            fileName = fileName,
                            driveFileId = uploadedId,
                            autoUploadToDrive = false
                        )
                    }
                }
            }
            onResult(res)
        }
    }

    fun recordDeliveryNotePrinted(
        deliveryNoteId: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank() || deliveryNoteId.isBlank()) return
        viewModelScope.launch {
            val res = storeRepository.incrementDeliveryNotePrintCount(
                ownerUid = ownerUid,
                deliveryNoteId = deliveryNoteId,
                isOnline = appViewModel.isOnline.value
            )
            res.onSuccess {
                deliveryNotes.value.firstOrNull { it.id == deliveryNoteId }?.let { existing ->
                    localMirrorRepository.upsertDeliveryNotes(
                        ownerUid,
                        listOf(
                            existing.copy(
                                printCount = existing.printCount + 1,
                                lastPrintedAtMillis = System.currentTimeMillis()
                            )
                        )
                    )
                }
            }
            onResult(res)
        }
    }

    fun saveStoreCustomerContact(
        contact: CustomerContact,
        onResult: (Result<CustomerContact>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank()) return
        viewModelScope.launch {
            _isSaving.value = true
            val desiredStoreType = contact.explicitStoreContactType() ?: contact.resolvedContactType()
            val normalizedName = contact.name.trim().lowercase()
            val existingByName = if (contact.id.isBlank() && normalizedName.isNotEmpty() && !_isStaffMode.value) {
                sharedContacts.value.firstOrNull { it.name.trim().lowercase() == normalizedName }
            } else {
                null
            }
            val mergedContact = if (existingByName != null) {
                // Preserve existing Hasil Bumi contactType, balances, bank & voice info while updating Mode Toko tag
                existingByName.copy(
                    storeContactType = desiredStoreType.name,
                    address = contact.address.trim().ifBlank { existingByName.address },
                    phone = contact.phone.trim().ifBlank { existingByName.phone }
                )
            } else {
                contact.copy(storeContactType = desiredStoreType.name)
            }
            val safeContact = if (_isStaffMode.value) {
                mergedContact.copy(initialReceivable = 0.0, initialPayable = 0.0)
            } else {
                mergedContact
            }
            val res = notaRepository.saveContactForWorkspace(ownerUid, safeContact, appViewModel.isOnline.value)
            _isSaving.value = false
            res.onSuccess { saved ->
                appViewModel.upsertContactLocally(ownerUid, saved)
                _statusMessage.value = "Kontak '${saved.name}' tersimpan."
            }
                .onFailure { _statusMessage.value = it.message ?: "Gagal menyimpan kontak." }
            onResult(res)
        }
    }

    fun appendExtraAddressToContact(
        contact: CustomerContact,
        extraAddress: CustomerExtraAddress,
        onResult: (Result<CustomerContact>) -> Unit = {}
    ) {
        val ownerUid = _workspaceOwnerUid.value
        if (ownerUid.isBlank() || contact.id.isBlank()) return
        viewModelScope.launch {
            val res = notaRepository.appendCustomerExtraAddress(
                ownerUid = ownerUid,
                contact = contact,
                newExtraAddress = extraAddress,
                isOnline = appViewModel.isOnline.value
            )
            res.onSuccess { saved ->
                appViewModel.upsertContactLocally(ownerUid, saved)
                _statusMessage.value = "Alamat pengiriman tambahan tersimpan ke profil ${contact.name}."
            }
            onResult(res)
        }
    }

    fun recordUnifiedDebtPayment(
        contactName: String,
        contactType: ContactType,
        isReceivable: Boolean,
        sourceModule: String,
        amount: Double,
        paymentMethod: PaymentMethod,
        accountId: String,
        accountName: String,
        note: String,
        onResult: (Result<DebtLedgerEntry>) -> Unit = {}
    ) {
        if (_isStaffMode.value) return
        val ownerUid = _workspaceOwnerUid.value
        val entryType = if (isReceivable) DebtEntryType.RECEIVE_RECEIVABLE else DebtEntryType.PAY_PAYABLE
        val entry = DebtLedgerEntry(
            contactType = contactType.name,
            contactName = contactName,
            entryType = entryType.name,
            paymentMethod = paymentMethod.name,
            amount = amount,
            entryDateMillis = System.currentTimeMillis(),
            note = note.trim().ifBlank {
                if (isReceivable) "Pelunasan Piutang ($sourceModule)" else "Pelunasan Utang ($sourceModule)"
            },
            accountId = accountId,
            accountName = accountName,
            sourceModule = sourceModule
        )
        viewModelScope.launch {
            _isSaving.value = true
            val res = notaRepository.saveDebtEntry(
                entry = entry,
                isOnline = appViewModel.isOnline.value
            )
            _isSaving.value = false
            res.onSuccess { saved ->
                if (ownerUid.isNotBlank()) {
                    localMirrorRepository.upsertDebtEntries(ownerUid, listOf(saved))
                }
                _statusMessage.value = "Pembayaran utang/piutang tersimpan & saldo kas/bank diperbarui."
            }.onFailure {
                _statusMessage.value = it.message ?: "Gagal mencatat pembayaran."
            }
            onResult(res)
        }
    }
}
