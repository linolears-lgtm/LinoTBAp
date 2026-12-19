package com.example.data

import android.content.Context
import android.util.Log
import com.example.data.model.DeliveryNote
import com.example.data.model.StoreApprovalStatus
import com.example.data.model.StoreProduct
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.StoreStockAdjustment
import com.example.data.model.StoreStockAdjustmentType
import com.example.util.ProductPhotoStorageManager
import com.example.util.SyncCollectionKeys
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class StoreRepository(context: Context) {

    private val appContext = context.applicationContext
    private val db = FirestoreProvider.getInstance(appContext)
    private val auth = Firebase.auth

    private fun requireAuthUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Pengguna belum login.")

    fun observeProducts(ownerUid: String): Flow<List<StoreProduct>> = flow {
        require(ownerUid.isNotBlank()) { "Owner UID kosong" }
        val colRef = db.collection("users").document(ownerUid).collection("storeProducts")
        emitAll(
            colRef
                .orderBy("name", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StoreProduct::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filterNot { it.archived }
                }
                .catch { error ->
                    rethrowIfCancellation(error)
                    Log.w(TAG, "observeProducts failed for $ownerUid", error)
                    emit(emptyList())
                }
        )
    }

    fun observePurchases(ownerUid: String): Flow<List<StorePurchase>> = flow {
        require(ownerUid.isNotBlank()) { "Owner UID kosong" }
        val colRef = db.collection("users").document(ownerUid).collection("storePurchases")
        emitAll(
            colRef
                .orderBy("purchaseDateMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StorePurchase::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    rethrowIfCancellation(error)
                    Log.w(TAG, "observePurchases failed for $ownerUid", error)
                    emit(emptyList())
                }
        )
    }

    fun observeSales(ownerUid: String): Flow<List<StoreSale>> = flow {
        require(ownerUid.isNotBlank()) { "Owner UID kosong" }
        val colRef = db.collection("users").document(ownerUid).collection("storeSales")
        emitAll(
            colRef
                .orderBy("saleDateMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StoreSale::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    rethrowIfCancellation(error)
                    Log.w(TAG, "observeSales failed for $ownerUid", error)
                    emit(emptyList())
                }
        )
    }

    fun observeDeliveryNotes(ownerUid: String): Flow<List<DeliveryNote>> = flow {
        require(ownerUid.isNotBlank()) { "Owner UID kosong" }
        val colRef = db.collection("users").document(ownerUid).collection("deliveryNotes")
        emitAll(
            colRef
                .orderBy("deliveryDateMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DeliveryNote::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    rethrowIfCancellation(error)
                    Log.w(TAG, "observeDeliveryNotes failed for $ownerUid", error)
                    emit(emptyList())
                }
        )
    }

    fun observeStockAdjustments(ownerUid: String): Flow<List<StoreStockAdjustment>> = flow {
        require(ownerUid.isNotBlank()) { "Owner UID kosong" }
        val colRef = db.collection("users").document(ownerUid).collection("storeStockAdjustments")
        emitAll(
            colRef
                .orderBy("adjustmentDateMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StoreStockAdjustment::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    rethrowIfCancellation(error)
                    Log.w(TAG, "observeStockAdjustments failed for $ownerUid", error)
                    emit(emptyList())
                }
        )
    }

    suspend fun saveProduct(
        ownerUid: String,
        product: StoreProduct,
        isOnline: Boolean
    ): Result<StoreProduct> {
        return try {
            val uid = requireAuthUid()
            require(uid == ownerUid) { "Hanya Admin yang dapat mengubah Master Barang." }
            val cleanName = product.name.trim().take(120)
            val cleanUnit = product.unit.trim().ifBlank { "pcs" }.take(30)
            require(cleanName.isNotEmpty()) { "Nama barang wajib diisi." }
            val colRef = db.collection("users").document(ownerUid).collection("storeProducts")
            val isExisting = product.id.isNotBlank()
            val docRef = if (isExisting) colRef.document(product.id) else colRef.document()
            val cleanPhoto = product.photoBase64.take(315_000)
            val hasPhotoFlag = cleanPhoto.isNotBlank() ||
                (isExisting && product.hasPhoto && ProductPhotoStorageManager.exists(appContext, docRef.id))
            val nowMillis = System.currentTimeMillis()

            var inlinePhotoFallback = ""
            if (cleanPhoto.isNotBlank()) {
                ProductPhotoStorageManager.saveBase64(appContext, docRef.id, cleanPhoto)
                val decoupledRes = saveProductPhoto(ownerUid, docRef.id, cleanPhoto, isOnline)
                if (decoupledRes.isFailure) {
                    // Fallback gracefully if firestore.rules for storeProductPhotos is not deployed yet
                    inlinePhotoFallback = cleanPhoto
                }
            } else if (!hasPhotoFlag) {
                ProductPhotoStorageManager.delete(appContext, docRef.id)
                runCatching {
                    val photoTask = db.collection("users").document(ownerUid)
                        .collection("storeProductPhotos").document(docRef.id).delete()
                    if (isOnline) photoTask.await()
                }
            }

            val task = if (isExisting) {
                // Regular edit NEVER overwrites openingStockQty/openingUnitCost (PIN-gated separately)
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "unit" to cleanUnit,
                        "referenceBuyPrice" to product.referenceBuyPrice.coerceAtLeast(0.0),
                        "referenceSellPrice" to product.referenceSellPrice.coerceAtLeast(0.0),
                        "photoBase64" to inlinePhotoFallback,
                        "hasPhoto" to hasPhotoFlag,
                        "archived" to product.archived,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                val initQty = product.openingStockQty.takeIf { it != 0.0 } ?: product.stockQty
                val initCost = product.openingUnitCost.takeIf { it > 0.0 }
                    ?: product.referenceBuyPrice.coerceAtLeast(0.0)
                val openDate = product.openingStockDateMillis.takeIf { it > 0L } ?: nowMillis
                docRef.set(
                    mapOf(
                        "userId" to ownerUid,
                        "name" to cleanName,
                        "unit" to cleanUnit,
                        "stockQty" to initQty,
                        "openingStockQty" to initQty,
                        "openingUnitCost" to initCost,
                        "openingStockDateMillis" to openDate,
                        "referenceBuyPrice" to initCost,
                        "referenceSellPrice" to product.referenceSellPrice.coerceAtLeast(0.0),
                        "photoBase64" to inlinePhotoFallback,
                        "hasPhoto" to hasPhotoFlag,
                        "archived" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (isOnline) task.await()
            Result.success(
                product.copy(
                    id = docRef.id,
                    userId = ownerUid,
                    name = cleanName,
                    unit = cleanUnit,
                    photoBase64 = "",
                    hasPhoto = hasPhotoFlag
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "saveProduct failed", e)
            Result.failure(e)
        }
    }

    suspend fun updateProductOpeningStock(
        ownerUid: String,
        product: StoreProduct,
        newOpeningStockQty: Double,
        newOpeningUnitCost: Double,
        recomputedClosingQty: Double,
        recomputedAvgCost: Double,
        isOnline: Boolean
    ): Result<Unit> {
        return try {
            val uid = requireAuthUid()
            require(uid == ownerUid) { "Hanya Admin yang dapat mengubah Stok Awal." }
            require(product.id.isNotBlank()) { "ID barang tidak valid." }
            val openDate = product.openingStockDateMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
            val docRef = db.collection("users").document(ownerUid)
                .collection("storeProducts").document(product.id)
            val task = docRef.update(
                mapOf(
                    "openingStockQty" to newOpeningStockQty,
                    "openingUnitCost" to newOpeningUnitCost.coerceAtLeast(0.0),
                    "openingStockDateMillis" to openDate,
                    "stockQty" to recomputedClosingQty,
                    "referenceBuyPrice" to recomputedAvgCost.coerceAtLeast(0.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (isOnline) task.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "updateProductOpeningStock failed", e)
            Result.failure(e)
        }
    }

    suspend fun renameProductUnitBatch(
        ownerUid: String,
        oldUnit: String,
        newUnit: String,
        currentProducts: List<StoreProduct>,
        isOnline: Boolean
    ): Result<Int> {
        return try {
            val uid = requireAuthUid()
            require(uid == ownerUid) { "Hanya Admin yang dapat mengubah satuan barang." }
            val cleanOld = oldUnit.trim()
            val cleanNew = newUnit.trim().take(30)
            require(cleanNew.isNotEmpty()) { "Nama satuan baru wajib diisi." }
            val matching = currentProducts.filter {
                it.id.isNotBlank() && it.unit.trim().equals(cleanOld, ignoreCase = true)
            }
            if (matching.isEmpty()) return Result.success(0)

            val colRef = db.collection("users").document(ownerUid).collection("storeProducts")
            matching.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { prod ->
                    batch.update(
                        colRef.document(prod.id),
                        mapOf(
                            "unit" to cleanNew,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                val task = batch.commit()
                if (isOnline) task.await()
            }
            Result.success(matching.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "renameProductUnitBatch failed", e)
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(
        ownerUid: String,
        productId: String,
        isOnline: Boolean
    ): Result<Unit> {
        return try {
            val uid = requireAuthUid()
            require(uid == ownerUid) { "Hanya Admin yang dapat menghapus barang." }
            val docRef = db.collection("users").document(ownerUid)
                .collection("storeProducts").document(productId)
            val task = docRef.delete()
            if (isOnline) task.await()
            ProductPhotoStorageManager.delete(appContext, productId)
            runCatching {
                val photoTask = db.collection("users").document(ownerUid)
                    .collection("storeProductPhotos").document(productId).delete()
                if (isOnline) photoTask.await()
            }
            writeTombstoneBestEffort(db, ownerUid, SyncCollectionKeys.STORE_PRODUCTS, productId, isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "deleteProduct failed", e)
            Result.failure(e)
        }
    }

    suspend fun savePurchase(
        ownerUid: String,
        purchase: StorePurchase,
        currentProducts: List<StoreProduct>,
        isOnline: Boolean
    ): Result<StorePurchase> {
        return try {
            val uid = requireAuthUid()
            require(uid == ownerUid) { "Hanya Admin yang dapat mencatat pembelian stok." }
            require(purchase.supplierName.isNotBlank()) { "Nama supplier wajib diisi." }
            require(purchase.items.isNotEmpty()) { "Pilih minimal 1 barang." }

            val userRoot = db.collection("users").document(ownerUid)
            val purchaseRef = userRoot.collection("storePurchases").document()
            val batch = db.batch()

            val itemsPayload = purchase.items.map { item ->
                mapOf(
                    "productId" to item.productId,
                    "productName" to item.productName.trim().take(120),
                    "unit" to item.unit.trim().take(30),
                    "qty" to item.qty,
                    "buyPrice" to item.buyPrice.coerceAtLeast(0.0),
                    "subtotal" to item.subtotal.coerceAtLeast(0.0)
                )
            }

            val vchNo = purchase.voucherNumber.ifBlank { generateOrderNumber("BL") }
            val purchasePayload = linkedMapOf<String, Any>(
                "userId" to ownerUid,
                "voucherNumber" to vchNo.take(60),
                "purchaseDateMillis" to purchase.purchaseDateMillis,
                "supplierName" to purchase.supplierName.trim().take(100),
                "items" to itemsPayload,
                "totalAmount" to purchase.totalAmount.coerceAtLeast(0.0),
                "cashPaid" to purchase.cashPaid.coerceAtLeast(0.0),
                "bankPaid" to purchase.bankPaid.coerceAtLeast(0.0),
                "unpaidAmount" to purchase.unpaidAmount.coerceAtLeast(0.0),
                "settledAmount" to purchase.settledAmount.coerceAtLeast(0.0),
                "cashAccountId" to purchase.cashAccountId.take(128),
                "cashAccountName" to purchase.cashAccountName.take(80),
                "bankAccountId" to purchase.bankAccountId.take(128),
                "bankAccountName" to purchase.bankAccountName.take(80),
                "bankTransferDetail" to purchase.bankTransferDetail.take(260),
                "note" to purchase.note.trim().take(240),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (purchase.paymentAllocations.isNotEmpty()) {
                purchasePayload["paymentAllocations"] = purchase.paymentAllocations
                    .filter { it.amount > 0.0 }
                    .take(20)
                    .map { it.toFirestoreMap() }
            }
            if (purchase.noteOffsets.isNotEmpty()) {
                purchasePayload["noteOffsets"] = purchase.noteOffsets.take(30).map { it.toFirestoreMap() }
            }
            batch.set(purchaseRef, purchasePayload)

            // Increment stock & refresh latest buy price per purchased product
            val productById = currentProducts.associateBy { it.id }
            val qtyDeltaById = mutableMapOf<String, Double>()
            val latestBuyPriceById = mutableMapOf<String, Double>()
            purchase.items.forEach { item ->
                if (item.productId.isNotBlank()) {
                    qtyDeltaById[item.productId] = (qtyDeltaById[item.productId] ?: 0.0) + item.qty
                    if (item.buyPrice > 0.0) {
                        latestBuyPriceById[item.productId] = item.buyPrice
                    }
                }
            }
            qtyDeltaById.forEach { (productId, delta) ->
                val existing = productById[productId] ?: return@forEach
                val prodRef = userRoot.collection("storeProducts").document(productId)
                val newStock = existing.stockQty + delta
                val newBuyPrice = latestBuyPriceById[productId] ?: existing.referenceBuyPrice
                batch.update(
                    prodRef,
                    mapOf(
                        "stockQty" to newStock,
                        "referenceBuyPrice" to newBuyPrice,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val task = batch.commit()
            if (isOnline) task.await()
            Result.success(purchase.copy(id = purchaseRef.id, userId = ownerUid))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "savePurchase failed", e)
            Result.failure(e)
        }
    }

    suspend fun saveSale(
        ownerUid: String,
        sale: StoreSale,
        currentProducts: List<StoreProduct>,
        isAdminWriter: Boolean,
        isOnline: Boolean
    ): Result<StoreSale> {
        return try {
            val authUid = requireAuthUid()
            require(sale.customerName.isNotBlank()) { "Nama pelanggan wajib diisi." }
            require(sale.items.isNotEmpty()) { "Keranjang penjualan tidak boleh kosong." }

            val effectiveStatus = if (isAdminWriter && authUid == ownerUid) {
                StoreApprovalStatus.APPROVED.name
            } else {
                StoreApprovalStatus.PENDING.name
            }
            val orderNo = sale.orderNumber.ifBlank { generateOrderNumber("TK") }

            val userRoot = db.collection("users").document(ownerUid)
            val saleRef = userRoot.collection("storeSales").document()

            val itemsPayload = sale.items.map { item ->
                mapOf(
                    "productId" to item.productId,
                    "productName" to item.productName.trim().take(120),
                    "unit" to item.unit.trim().take(30),
                    "qty" to item.qty,
                    "unitPrice" to item.unitPrice.coerceAtLeast(0.0),
                    "buyPrice" to item.buyPrice.coerceAtLeast(0.0),
                    "subtotal" to item.subtotal.coerceAtLeast(0.0)
                )
            }

            val saleData = linkedMapOf<String, Any>(
                "userId" to ownerUid,
                "saleDateMillis" to sale.saleDateMillis,
                "orderNumber" to orderNo.take(60),
                "customerName" to sale.customerName.trim().take(100),
                "customerAddress" to sale.customerAddress.trim().take(200),
                "customerPhone" to sale.customerPhone.trim().take(40),
                "quickCashSale" to sale.quickCashSale,
                "items" to itemsPayload,
                "subtotalBeforeRounding" to sale.subtotalBeforeRounding.coerceAtLeast(0.0),
                "roundingAdjustment" to sale.roundingAdjustment,
                "totalAmount" to sale.totalAmount.coerceAtLeast(0.0),
                "fifoCostTotal" to sale.fifoCostTotal.coerceAtLeast(0.0),
                "cashReceived" to sale.cashReceived.coerceAtLeast(0.0),
                "bankReceived" to sale.bankReceived.coerceAtLeast(0.0),
                "unpaidAmount" to sale.unpaidAmount.coerceAtLeast(0.0),
                "settledAmount" to sale.settledAmount.coerceAtLeast(0.0),
                "cashTendered" to sale.cashTendered.coerceAtLeast(0.0),
                "cashChange" to sale.cashChange.coerceAtLeast(0.0),
                "approvalStatus" to effectiveStatus,
                "createdByUid" to authUid,
                "createdByName" to sale.createdByName.trim().take(80),
                "cashAccountId" to sale.cashAccountId.take(128),
                "cashAccountName" to sale.cashAccountName.take(80),
                "bankAccountId" to sale.bankAccountId.take(128),
                "bankAccountName" to sale.bankAccountName.take(80),
                "bankTransferDetail" to sale.bankTransferDetail.take(260),
                "deferredDelivery" to sale.deferredDelivery,
                "documentationPhotoFileName" to sale.documentationPhotoFileName.trim().take(120),
                "documentationPhotoDriveFileId" to sale.documentationPhotoDriveFileId.trim().take(128),
                "note" to sale.note.trim().take(240),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (sale.paymentAllocations.isNotEmpty()) {
                saleData["paymentAllocations"] = sale.paymentAllocations
                    .filter { it.amount > 0.0 }
                    .take(20)
                    .map { it.toFirestoreMap() }
            }
            if (sale.noteOffsets.isNotEmpty()) {
                saleData["noteOffsets"] = sale.noteOffsets.take(30).map { it.toFirestoreMap() }
            }

            if (effectiveStatus == StoreApprovalStatus.APPROVED.name) {
                // Admin sale: atomically save sale, deduct stock, and update referenceSellPrice (Last Price Umum)
                val batch = db.batch()
                batch.set(saleRef, saleData)

                val productById = currentProducts.associateBy { it.id }
                val qtySoldById = mutableMapOf<String, Double>()
                val latestSellPriceById = mutableMapOf<String, Double>()
                sale.items.forEach { item ->
                    if (item.productId.isNotBlank()) {
                        qtySoldById[item.productId] = (qtySoldById[item.productId] ?: 0.0) + item.qty
                        if (item.unitPrice > 0.0) {
                            latestSellPriceById[item.productId] = item.unitPrice
                        }
                    }
                }
                qtySoldById.forEach { (productId, soldQty) ->
                    val existing = productById[productId] ?: return@forEach
                    val prodRef = userRoot.collection("storeProducts").document(productId)
                    val newStock = existing.stockQty - soldQty
                    val updatedSellPrice = latestSellPriceById[productId] ?: existing.referenceSellPrice
                    batch.update(
                        prodRef,
                        mapOf(
                            "stockQty" to newStock,
                            "referenceSellPrice" to updatedSellPrice,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                val task = batch.commit()
                if (isOnline) task.await()
            } else {
                // Staff sale: PENDING only, no stock mutation until Admin mass-approves
                val task = saleRef.set(saleData)
                if (isOnline) task.await()
            }

            Result.success(
                sale.copy(
                    id = saleRef.id,
                    userId = ownerUid,
                    orderNumber = orderNo,
                    approvalStatus = effectiveStatus,
                    createdByUid = authUid
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "saveSale failed", e)
            Result.failure(e)
        }
    }

    suspend fun approveSalesBatch(
        ownerUid: String,
        salesToApprove: List<StoreSale>,
        currentProducts: List<StoreProduct>,
        isOnline: Boolean
    ): Result<Int> {
        return try {
            val uid = requireAuthUid()
            require(uid == ownerUid) { "Hanya Admin yang dapat menyetujui nota karyawan." }
            val pendingOnly = salesToApprove.filter { it.isPending && it.id.isNotBlank() }
            if (pendingOnly.isEmpty()) return Result.success(0)

            val userRoot = db.collection("users").document(ownerUid)
            val batch = db.batch()
            val productById = currentProducts.associateBy { it.id }
            val totalSoldById = mutableMapOf<String, Double>()
            val latestSellPriceById = mutableMapOf<String, Double>()

            pendingOnly.forEach { sale ->
                val saleRef = userRoot.collection("storeSales").document(sale.id)
                batch.update(
                    saleRef,
                    mapOf(
                        "approvalStatus" to StoreApprovalStatus.APPROVED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                sale.items.forEach { item ->
                    if (item.productId.isNotBlank()) {
                        totalSoldById[item.productId] = (totalSoldById[item.productId] ?: 0.0) + item.qty
                        if (item.unitPrice > 0.0) {
                            latestSellPriceById[item.productId] = item.unitPrice
                        }
                    }
                }
            }

            totalSoldById.forEach { (productId, totalQty) ->
                val existing = productById[productId] ?: return@forEach
                val prodRef = userRoot.collection("storeProducts").document(productId)
                batch.update(
                    prodRef,
                    mapOf(
                        "stockQty" to (existing.stockQty - totalQty),
                        "referenceSellPrice" to (latestSellPriceById[productId] ?: existing.referenceSellPrice),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val task = batch.commit()
            if (isOnline) task.await()
            Result.success(pendingOnly.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "approveSalesBatch failed", e)
            Result.failure(e)
        }
    }

    suspend fun rejectOrDeleteSale(
        ownerUid: String,
        saleId: String,
        isOnline: Boolean
    ): Result<Unit> {
        return try {
            val uid = requireAuthUid()
            require(uid == ownerUid) { "Hanya Admin yang dapat menolak/menghapus nota." }
            val ref = db.collection("users").document(ownerUid).collection("storeSales").document(saleId)
            val task = ref.delete()
            if (isOnline) task.await()
            writeTombstoneBestEffort(db, ownerUid, SyncCollectionKeys.STORE_SALES, saleId, isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "rejectOrDeleteSale failed", e)
            Result.failure(e)
        }
    }

    suspend fun deletePurchase(
        ownerUid: String,
        purchaseId: String,
        isOnline: Boolean
    ): Result<Unit> {
        return try {
            val uid = requireAuthUid()
            require(uid == ownerUid) { "Hanya Admin yang dapat menghapus nota pembelian." }
            val ref = db.collection("users").document(ownerUid).collection("storePurchases").document(purchaseId)
            val task = ref.delete()
            if (isOnline) task.await()
            writeTombstoneBestEffort(db, ownerUid, SyncCollectionKeys.STORE_PURCHASES, purchaseId, isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "deletePurchase failed", e)
            Result.failure(e)
        }
    }

    /**
     * Records a Stock Loss / Shrinkage adjustment and automatically posts its FIFO cost value
     * as a non-cash operational loss expense ("Kerugian / Hilang Stok Toko") in Laba Rugi.
     */
    suspend fun recordStockLoss(
        ownerUid: String,
        product: StoreProduct,
        lossQty: Double,
        fifoUnitCost: Double,
        totalLossValue: Double,
        reason: String,
        newClosingQty: Double,
        newAvgCost: Double,
        isOnline: Boolean
    ): Result<StoreStockAdjustment> {
        return try {
            val uid = requireAuthUid()
            require(uid == ownerUid) { "Hanya Admin yang dapat mencatat Lapor Hilang Stok." }
            require(lossQty > 0.0) { "Jumlah stok hilang harus lebih dari 0." }

            val userRoot = db.collection("users").document(ownerUid)
            val adjRef = userRoot.collection("storeStockAdjustments").document()
            val expRef = userRoot.collection("expenses").document()
            val prodRef = userRoot.collection("storeProducts").document(product.id)
            val nowMillis = System.currentTimeMillis()
            val vchNo = generateOrderNumber("HLG")
            val cleanReason = reason.trim().ifBlank { "Stok hilang / rusak" }.take(240)

            val batch = db.batch()
            val linkedExpId = if (totalLossValue > 0.01) expRef.id else ""

            batch.set(
                adjRef,
                mapOf(
                    "userId" to ownerUid,
                    "adjustmentDateMillis" to nowMillis,
                    "voucherNumber" to vchNo.take(60),
                    "adjustmentType" to StoreStockAdjustmentType.STOCK_LOSS.name,
                    "sourceProductId" to product.id,
                    "sourceProductName" to product.name.trim().take(120),
                    "sourceUnit" to product.unit.trim().take(30),
                    "sourceQty" to lossQty,
                    "sourceFifoUnitCost" to fifoUnitCost.coerceAtLeast(0.0),
                    "totalFifoCost" to totalLossValue.coerceAtLeast(0.0),
                    "linkedExpenseId" to linkedExpId,
                    "reason" to cleanReason,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Automatically record non-cash operational loss expense in Laba Rugi (does NOT reduce Cash/Bank)
            if (totalLossValue > 0.01) {
                val note = "$vchNo • ${product.name.trim()} ($lossQty ${product.unit.trim()}): $cleanReason".take(200)
                batch.set(
                    expRef,
                    mapOf(
                        "userId" to ownerUid,
                        "expenseDateMillis" to nowMillis,
                        "categoryName" to "Kerugian / Hilang Stok Toko",
                        "amount" to totalLossValue.coerceAtLeast(0.01),
                        "paymentMethod" to "INVENTORY_LOSS",
                        "note" to note,
                        "accountId" to "",
                        "accountName" to "Penyesuaian Persediaan",
                        "nonCashAdjustment" to true,
                        "sourceModule" to "TOKO_BARANG",
                        "linkedAdjustmentId" to adjRef.id,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.update(
                prodRef,
                mapOf(
                    "stockQty" to newClosingQty,
                    "referenceBuyPrice" to newAvgCost.coerceAtLeast(0.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val task = batch.commit()
            if (isOnline) task.await()

            Result.success(
                StoreStockAdjustment(
                    id = adjRef.id,
                    userId = ownerUid,
                    adjustmentDateMillis = nowMillis,
                    voucherNumber = vchNo,
                    adjustmentType = StoreStockAdjustmentType.STOCK_LOSS.name,
                    sourceProductId = product.id,
                    sourceProductName = product.name,
                    sourceUnit = product.unit,
                    sourceQty = lossQty,
                    sourceFifoUnitCost = fifoUnitCost,
                    totalFifoCost = totalLossValue,
                    linkedExpenseId = linkedExpId,
                    reason = cleanReason
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "recordStockLoss failed", e)
            Result.failure(e)
        }
    }

    /**
     * Records a Manufacture / Unit Conversion (e.g., Paku 7/Dus -> Paku 7/Kg), transferring
     * exact FIFO cost from source units to target units and updating both products atomically.
     */
    suspend fun recordManufacture(
        ownerUid: String,
        sourceProduct: StoreProduct,
        sourceQty: Double,
        targetProduct: StoreProduct,
        targetQty: Double,
        sourceFifoUnitCost: Double,
        totalFifoCost: Double,
        targetDerivedUnitCost: Double,
        reason: String,
        newSourceClosingQty: Double,
        newSourceAvgCost: Double,
        newTargetClosingQty: Double,
        newTargetAvgCost: Double,
        isOnline: Boolean
    ): Result<StoreStockAdjustment> {
        return try {
            val uid = requireAuthUid()
            require(uid == ownerUid) { "Hanya Admin yang dapat melakukan Manufaktur / Rubah Satuan." }
            require(sourceQty > 0.0 && targetQty > 0.0) { "Jumlah asal dan hasil manufaktur harus lebih dari 0." }
            require(sourceProduct.id != targetProduct.id) { "Barang asal dan barang tujuan harus berbeda." }

            val userRoot = db.collection("users").document(ownerUid)
            val adjRef = userRoot.collection("storeStockAdjustments").document()
            val srcRef = userRoot.collection("storeProducts").document(sourceProduct.id)
            val dstRef = userRoot.collection("storeProducts").document(targetProduct.id)
            val nowMillis = System.currentTimeMillis()
            val vchNo = generateOrderNumber("MFG")
            val cleanReason = reason.trim().ifBlank { "Rubah satuan / pecah stok" }.take(240)

            val batch = db.batch()
            batch.set(
                adjRef,
                mapOf(
                    "userId" to ownerUid,
                    "adjustmentDateMillis" to nowMillis,
                    "voucherNumber" to vchNo.take(60),
                    "adjustmentType" to StoreStockAdjustmentType.MANUFACTURE.name,
                    "sourceProductId" to sourceProduct.id,
                    "sourceProductName" to sourceProduct.name.trim().take(120),
                    "sourceUnit" to sourceProduct.unit.trim().take(30),
                    "sourceQty" to sourceQty,
                    "sourceFifoUnitCost" to sourceFifoUnitCost.coerceAtLeast(0.0),
                    "totalFifoCost" to totalFifoCost.coerceAtLeast(0.0),
                    "targetProductId" to targetProduct.id,
                    "targetProductName" to targetProduct.name.trim().take(120),
                    "targetUnit" to targetProduct.unit.trim().take(30),
                    "targetQty" to targetQty,
                    "targetDerivedUnitCost" to targetDerivedUnitCost.coerceAtLeast(0.0),
                    "linkedExpenseId" to "",
                    "reason" to cleanReason,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                srcRef,
                mapOf(
                    "stockQty" to newSourceClosingQty,
                    "referenceBuyPrice" to newSourceAvgCost.coerceAtLeast(0.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                dstRef,
                mapOf(
                    "stockQty" to newTargetClosingQty,
                    "referenceBuyPrice" to newTargetAvgCost.coerceAtLeast(0.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val task = batch.commit()
            if (isOnline) task.await()

            Result.success(
                StoreStockAdjustment(
                    id = adjRef.id,
                    userId = ownerUid,
                    adjustmentDateMillis = nowMillis,
                    voucherNumber = vchNo,
                    adjustmentType = StoreStockAdjustmentType.MANUFACTURE.name,
                    sourceProductId = sourceProduct.id,
                    sourceProductName = sourceProduct.name,
                    sourceUnit = sourceProduct.unit,
                    sourceQty = sourceQty,
                    sourceFifoUnitCost = sourceFifoUnitCost,
                    totalFifoCost = totalFifoCost,
                    targetProductId = targetProduct.id,
                    targetProductName = targetProduct.name,
                    targetUnit = targetProduct.unit,
                    targetQty = targetQty,
                    targetDerivedUnitCost = targetDerivedUnitCost,
                    reason = cleanReason
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "recordManufacture failed", e)
            Result.failure(e)
        }
    }

    suspend fun deleteStockAdjustment(
        ownerUid: String,
        adjustment: StoreStockAdjustment,
        isOnline: Boolean
    ): Result<Unit> {
        return try {
            val uid = requireAuthUid()
            require(uid == ownerUid) { "Hanya Admin yang dapat menghapus penyesuaian stok." }
            val userRoot = db.collection("users").document(ownerUid)
            val batch = db.batch()
            batch.delete(userRoot.collection("storeStockAdjustments").document(adjustment.id))
            if (adjustment.linkedExpenseId.isNotBlank()) {
                batch.delete(userRoot.collection("expenses").document(adjustment.linkedExpenseId))
            }
            val task = batch.commit()
            if (isOnline) task.await()
            writeTombstoneBestEffort(db, ownerUid, SyncCollectionKeys.STORE_STOCK_ADJUSTMENTS, adjustment.id, isOnline)
            if (adjustment.linkedExpenseId.isNotBlank()) {
                writeTombstoneBestEffort(db, ownerUid, SyncCollectionKeys.EXPENSES, adjustment.linkedExpenseId, isOnline)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "deleteStockAdjustment failed", e)
            Result.failure(e)
        }
    }

    suspend fun saveDeliveryNote(
        ownerUid: String,
        note: DeliveryNote,
        isOnline: Boolean
    ): Result<DeliveryNote> {
        return try {
            requireAuthUid()
            require(note.items.isNotEmpty()) { "Pilih minimal 1 barang untuk Surat Jalan." }
            require(note.destinationAddress.isNotBlank()) { "Alamat tujuan Surat Jalan wajib diisi." }

            val colRef = db.collection("users").document(ownerUid).collection("deliveryNotes")
            val docRef = colRef.document()
            val delivNo = note.deliveryNumber.ifBlank { generateOrderNumber("SJ") }
            val itemsPayload = note.items.map { item ->
                mapOf(
                    "productId" to item.productId,
                    "productName" to item.productName.trim().take(120),
                    "unit" to item.unit.trim().take(30),
                    "orderedQty" to item.orderedQty,
                    "deliveredQty" to item.deliveredQty
                )
            }

            val task = docRef.set(
                mapOf(
                    "userId" to ownerUid,
                    "deliveryNumber" to delivNo.take(60),
                    "saleId" to note.saleId.ifBlank { docRef.id }.take(128),
                    "deliveryDateMillis" to note.deliveryDateMillis,
                    "customerName" to note.customerName.trim().take(100),
                    "recipientName" to note.recipientName.trim().ifBlank { note.customerName.trim() }.take(100),
                    "destinationAddress" to note.destinationAddress.trim().take(240),
                    "recipientPhone" to note.recipientPhone.trim().take(40),
                    "items" to itemsPayload,
                    "partialDelivery" to note.partialDelivery,
                    "deferredDeliveryOrder" to note.deferredDeliveryOrder,
                    "documentationPhotoFileName" to note.documentationPhotoFileName.trim().take(120),
                    "documentationPhotoDriveFileId" to note.documentationPhotoDriveFileId.trim().take(128),
                    "createdByName" to note.createdByName.trim().take(80),
                    "note" to note.note.trim().take(240),
                    "printCount" to note.printCount.coerceAtLeast(0),
                    "lastPrintedAtMillis" to note.lastPrintedAtMillis.coerceAtLeast(0L),
                    "forwardedDeductionNote" to note.forwardedDeductionNote.trim().take(240),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (isOnline) task.await()
            Result.success(
                note.copy(
                    id = docRef.id,
                    userId = ownerUid,
                    deliveryNumber = delivNo
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "saveDeliveryNote failed", e)
            Result.failure(e)
        }
    }

    suspend fun updateSaleDocumentationPhoto(
        ownerUid: String,
        saleId: String,
        fileName: String,
        driveFileId: String,
        isOnline: Boolean
    ): Result<Unit> {
        return try {
            val uid = requireAuthUid()
            require(uid == ownerUid) { "Hanya Admin yang dapat memperbarui foto dokumentasi nota." }
            require(saleId.isNotBlank()) { "ID nota tidak valid." }
            val docRef = db.collection("users").document(ownerUid)
                .collection("storeSales").document(saleId)
            val task = docRef.update(
                mapOf(
                    "documentationPhotoFileName" to fileName.trim().take(120),
                    "documentationPhotoDriveFileId" to driveFileId.trim().take(128),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (isOnline) task.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "updateSaleDocumentationPhoto failed", e)
            Result.failure(e)
        }
    }

    suspend fun updateDeliveryNoteDocumentationPhoto(
        ownerUid: String,
        deliveryNoteId: String,
        fileName: String,
        driveFileId: String,
        isOnline: Boolean
    ): Result<Unit> {
        return try {
            requireAuthUid()
            require(deliveryNoteId.isNotBlank()) { "ID Surat Jalan tidak valid." }
            val docRef = db.collection("users").document(ownerUid)
                .collection("deliveryNotes").document(deliveryNoteId)
            val task = docRef.update(
                mapOf(
                    "documentationPhotoFileName" to fileName.trim().take(120),
                    "documentationPhotoDriveFileId" to driveFileId.trim().take(128),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (isOnline) task.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "updateDeliveryNoteDocumentationPhoto failed", e)
            Result.failure(e)
        }
    }

    suspend fun incrementDeliveryNotePrintCount(
        ownerUid: String,
        deliveryNoteId: String,
        isOnline: Boolean
    ): Result<Unit> {
        return try {
            requireAuthUid()
            require(deliveryNoteId.isNotBlank()) { "ID Surat Jalan tidak valid." }
            val docRef = db.collection("users").document(ownerUid)
                .collection("deliveryNotes").document(deliveryNoteId)
            val task = docRef.update(
                mapOf(
                    "printCount" to FieldValue.increment(1L),
                    "lastPrintedAtMillis" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (isOnline) task.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "incrementDeliveryNotePrintCount failed", e)
            Result.failure(e)
        }
    }

    // ==================== DELTA SYNC & DECOUPLED PRODUCT PHOTOS ====================

    fun observePendingSales(ownerUid: String): Flow<List<StoreSale>> = flow {
        require(ownerUid.isNotBlank()) { "Owner UID kosong" }
        val colRef = db.collection("users").document(ownerUid).collection("storeSales")
        emitAll(
            colRef
                .whereEqualTo("approvalStatus", StoreApprovalStatus.PENDING.name)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StoreSale::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    rethrowIfCancellation(error)
                    Log.w(TAG, "observePendingSales failed for $ownerUid", error)
                    emit(emptyList())
                }
        )
    }

    suspend fun fetchProductsDelta(
        ownerUid: String,
        sinceMillis: Long
    ): Result<DeltaFetchResult<StoreProduct>> {
        val res = fetchCollectionDelta(
            colRef = db.collection("users").document(ownerUid).collection(SyncCollectionKeys.STORE_PRODUCTS),
            sinceMillis = sinceMillis
        ) { doc ->
            doc.toObject(StoreProduct::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        return res.map { delta ->
            val lightweight = delta.items.map { prod ->
                if (prod.photoBase64.isNotBlank()) {
                    ProductPhotoStorageManager.saveBase64(appContext, prod.id, prod.photoBase64)
                    prod.copy(photoBase64 = "", hasPhoto = true)
                } else {
                    prod
                }
            }
            delta.copy(items = lightweight)
        }
    }

    suspend fun fetchPurchasesDelta(
        ownerUid: String,
        sinceMillis: Long
    ): Result<DeltaFetchResult<StorePurchase>> = fetchCollectionDelta(
        colRef = db.collection("users").document(ownerUid).collection(SyncCollectionKeys.STORE_PURCHASES),
        sinceMillis = sinceMillis
    ) { doc ->
        doc.toObject(StorePurchase::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    suspend fun fetchSalesDelta(
        ownerUid: String,
        sinceMillis: Long
    ): Result<DeltaFetchResult<StoreSale>> = fetchCollectionDelta(
        colRef = db.collection("users").document(ownerUid).collection(SyncCollectionKeys.STORE_SALES),
        sinceMillis = sinceMillis
    ) { doc ->
        doc.toObject(StoreSale::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    suspend fun fetchDeliveryNotesDelta(
        ownerUid: String,
        sinceMillis: Long
    ): Result<DeltaFetchResult<DeliveryNote>> = fetchCollectionDelta(
        colRef = db.collection("users").document(ownerUid).collection(SyncCollectionKeys.DELIVERY_NOTES),
        sinceMillis = sinceMillis
    ) { doc ->
        doc.toObject(DeliveryNote::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    suspend fun fetchStockAdjustmentsDelta(
        ownerUid: String,
        sinceMillis: Long
    ): Result<DeltaFetchResult<StoreStockAdjustment>> = fetchCollectionDelta(
        colRef = db.collection("users").document(ownerUid).collection(SyncCollectionKeys.STORE_STOCK_ADJUSTMENTS),
        sinceMillis = sinceMillis
    ) { doc ->
        doc.toObject(StoreStockAdjustment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    suspend fun saveProductPhoto(
        ownerUid: String,
        productId: String,
        photoBase64: String,
        isOnline: Boolean
    ): Result<Boolean> {
        return try {
            val uid = requireAuthUid()
            require(uid == ownerUid)
            require(productId.isNotBlank())
            val clean = photoBase64.take(315_000)
            val photoRef = db.collection("users").document(ownerUid)
                .collection("storeProductPhotos").document(productId)
            if (clean.isBlank()) {
                ProductPhotoStorageManager.delete(appContext, productId)
                val task = photoRef.delete()
                if (isOnline) task.await()
            } else {
                ProductPhotoStorageManager.saveBase64(appContext, productId, clean)
                val task = photoRef.set(
                    mapOf(
                        "userId" to ownerUid,
                        "productId" to productId,
                        "photoBase64" to clean,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (isOnline) task.await()
            }
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "saveProductPhoto failed for $productId: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun fetchProductPhoto(
        ownerUid: String,
        productId: String
    ): Result<String?> {
        if (ownerUid.isBlank() || productId.isBlank()) return Result.success(null)
        return try {
            requireAuthUid()
            val userRoot = db.collection("users").document(ownerUid)
            val decoupled = runCatching {
                userRoot.collection("storeProductPhotos").document(productId).get().await()
            }.getOrNull()
            val fromDecoupled = decoupled?.getString("photoBase64")?.takeIf { it.isNotBlank() }
            if (fromDecoupled != null) {
                ProductPhotoStorageManager.saveBase64(appContext, productId, fromDecoupled)
                return Result.success(fromDecoupled)
            }
            val legacyDoc = runCatching {
                userRoot.collection("storeProducts").document(productId).get().await()
            }.getOrNull()
            val fromLegacy = legacyDoc?.getString("photoBase64")?.takeIf { it.isNotBlank() }
            if (fromLegacy != null) {
                ProductPhotoStorageManager.saveBase64(appContext, productId, fromLegacy)
            }
            Result.success(fromLegacy)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun generateOrderNumber(prefix: String): String {
        val sdf = SimpleDateFormat("yyMMdd-HHmmss", Locale.US)
        return "$prefix-${sdf.format(Date())}"
    }

    private fun rethrowIfCancellation(error: Throwable) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) {
            throw error
        }
    }

    companion object {
        private const val TAG = "StoreRepository"
    }
}
