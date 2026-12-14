package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.NotaRepository
import com.example.data.StoreRepository
import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.data.model.CustomerExtraAddress
import com.example.data.model.DebtEntryType
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.DeliveryNote
import com.example.data.model.PaymentMethod
import com.example.data.model.StoreProduct
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.StoreStockAdjustment
import com.example.domain.StoreProductStockSummary
import com.example.domain.StoreStockLedgerEngine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class StoreViewModel(
    appContext: Context,
    private val notaRepository: NotaRepository,
    private val appViewModel: AppViewModel
) : ViewModel() {

    private val storeRepository = StoreRepository(appContext)

    private val _workspaceOwnerUid = MutableStateFlow("")
    private val _isStaffMode = MutableStateFlow(false)

    val workspaceOwnerUid: StateFlow<String> = _workspaceOwnerUid.asStateFlow()
    val isStaffMode: StateFlow<Boolean> = _isStaffMode.asStateFlow()

    fun bindWorkspace(ownerUid: String, isStaff: Boolean) {
        if (_workspaceOwnerUid.value != ownerUid) {
            _workspaceOwnerUid.value = ownerUid
        }
        _isStaffMode.value = isStaff
    }

    val products: StateFlow<List<StoreProduct>> = _workspaceOwnerUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList()) else storeRepository.observeProducts(uid)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val purchases: StateFlow<List<StorePurchase>> = combine(_workspaceOwnerUid, _isStaffMode) { uid, isStaff ->
        if (uid.isBlank() || isStaff) "" else uid
    }
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList()) else storeRepository.observePurchases(uid)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val sales: StateFlow<List<StoreSale>> = _workspaceOwnerUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList()) else storeRepository.observeSales(uid)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val deliveryNotes: StateFlow<List<DeliveryNote>> = _workspaceOwnerUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList()) else storeRepository.observeDeliveryNotes(uid)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val stockAdjustments: StateFlow<List<StoreStockAdjustment>> = _workspaceOwnerUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList()) else storeRepository.observeStockAdjustments(uid)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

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
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Shared contacts readable by both Admin and active Staff. */
    val sharedContacts: StateFlow<List<CustomerContact>> = _workspaceOwnerUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList()) else notaRepository.observeContacts(uid)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val pendingSales: StateFlow<List<StoreSale>> = sales
        .map { list -> list.filter { it.isPending } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val pendingSalesCount: StateFlow<Int> = pendingSales
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 0)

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
    }.stateIn(viewModelScope, SharingStarted.Eagerly, DEFAULT_STORE_UNITS)

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        // Real-time financial sync: mirror Store products/sales/purchases/adjustments/deliveryNotes into AppViewModel
        viewModelScope.launch {
            combine(products, sales, purchases, stockAdjustments, deliveryNotes) { prods, sls, purch, adjs, dns ->
                listOf(prods, sls, purch, adjs, dns)
            }.collect {
                if (!_isStaffMode.value) {
                    appViewModel.syncStoreFinancialsMirror(
                        products = products.value,
                        sales = sales.value,
                        purchases = purchases.value,
                        adjustments = stockAdjustments.value,
                        deliveryNotes = deliveryNotes.value
                    )
                }
            }
        }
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
            res.onSuccess {
                _statusMessage.value = "Barang '${it.name}' berhasil disimpan."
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
            val catRes = notaRepository.renameStoreUnitCatalog(
                ownerUid = ownerUid,
                oldUnit = cleanOld,
                newUnit = cleanNew,
                existingUnitCatalogEntries = appViewModel.storeUnitCatalogEntries.value,
                currentEffectiveUnits = storeUnits.value,
                isOnline = appViewModel.isOnline.value
            )
            if (catRes.isFailure) {
                _isSaving.value = false
                val err = catRes.exceptionOrNull()
                _statusMessage.value = err?.message ?: "Gagal mengganti nama satuan."
                onResult(Result.failure(err ?: IllegalStateException("Gagal mengganti nama satuan.")))
                return@launch
            }
            val prodRes = storeRepository.renameProductUnitBatch(
                ownerUid = ownerUid,
                oldUnit = cleanOld,
                newUnit = cleanNew,
                currentProducts = products.value,
                isOnline = appViewModel.isOnline.value
            )
            _isSaving.value = false
            prodRes.onSuccess { updatedCount ->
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
            res.onSuccess { _statusMessage.value = "Barang dihapus." }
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
            val res = storeRepository.savePurchase(
                ownerUid = ownerUid,
                purchase = purchase,
                currentProducts = products.value,
                isOnline = appViewModel.isOnline.value
            )
            _isSaving.value = false
            res.onSuccess {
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
            val res = storeRepository.saveSale(
                ownerUid = ownerUid,
                sale = enrichedSale,
                currentProducts = products.value,
                isAdminWriter = isAdminWriter,
                isOnline = appViewModel.isOnline.value
            )
            _isSaving.value = false
            res.onSuccess { saved ->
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
            val res = storeRepository.approveSalesBatch(
                ownerUid = ownerUid,
                salesToApprove = selectedSales,
                currentProducts = products.value,
                isOnline = appViewModel.isOnline.value
            )
            _isSaving.value = false
            res.onSuccess { count ->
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
            res.onSuccess { _statusMessage.value = "Nota penjualan dihapus." }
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
            res.onSuccess { _statusMessage.value = "Nota pembelian stok dihapus." }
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
            res.onSuccess { _statusMessage.value = "Penyesuaian stok ${adjustment.voucherNumber} dihapus." }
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
        val updatedProducts = products.value.map {
            if (it.id == product.id) {
                it.copy(
                    openingStockQty = newOpeningStockQty,
                    openingUnitCost = newOpeningUnitCost,
                    openingStockDateMillis = it.openingStockDateMillis.takeIf { d -> d > 0L } ?: System.currentTimeMillis()
                )
            } else it
        }
        val recomputed = StoreStockLedgerEngine.computeAll(
            products = updatedProducts,
            purchases = purchases.value,
            sales = sales.value,
            adjustments = stockAdjustments.value
        )[product.id]

        viewModelScope.launch {
            _isSaving.value = true
            val res = storeRepository.updateProductOpeningStock(
                ownerUid = ownerUid,
                product = product,
                newOpeningStockQty = newOpeningStockQty,
                newOpeningUnitCost = newOpeningUnitCost,
                recomputedClosingQty = recomputed?.closingQty ?: newOpeningStockQty,
                recomputedAvgCost = recomputed?.weightedAvgUnitCost ?: newOpeningUnitCost,
                isOnline = appViewModel.isOnline.value
            )
            _isSaving.value = false
            res.onSuccess { _statusMessage.value = "Stok Awal '${product.name}' diperbarui (PIN Admin terverifikasi)." }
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

        viewModelScope.launch {
            _isSaving.value = true
            val res = storeRepository.recordStockLoss(
                ownerUid = ownerUid,
                product = product,
                lossQty = lossQty,
                fifoUnitCost = est.averageFifoUnitCost,
                totalLossValue = est.totalFifoCost,
                reason = reason,
                newClosingQty = recomputed?.closingQty ?: (product.stockQty - lossQty),
                newAvgCost = recomputed?.weightedAvgUnitCost ?: product.referenceBuyPrice,
                isOnline = appViewModel.isOnline.value
            )
            _isSaving.value = false
            res.onSuccess { adj ->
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
                newSourceClosingQty = srcSummary?.closingQty ?: (sourceProduct.stockQty - sourceQty),
                newSourceAvgCost = srcSummary?.weightedAvgUnitCost ?: sourceProduct.referenceBuyPrice,
                newTargetClosingQty = dstSummary?.closingQty ?: (targetProduct.stockQty + targetQty),
                newTargetAvgCost = dstSummary?.weightedAvgUnitCost ?: derivedTargetUnitCost,
                isOnline = appViewModel.isOnline.value
            )
            _isSaving.value = false
            res.onSuccess { adj ->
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
            res.onSuccess { _statusMessage.value = "Kontak '${it.name}' tersimpan." }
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
            res.onSuccess {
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
            res.onSuccess {
                _statusMessage.value = "Pembayaran utang/piutang tersimpan & saldo kas/bank diperbarui."
            }.onFailure {
                _statusMessage.value = it.message ?: "Gagal mencatat pembayaran."
            }
            onResult(res)
        }
    }
}
