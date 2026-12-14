package com.example.data

import com.example.data.local.FullBackupArchive
import com.example.data.local.toModel
import com.example.data.model.BusinessProfile
import com.example.data.model.CashJournalAccount
import com.example.data.model.CashJournalType
import com.example.data.model.CatalogType
import com.example.data.model.ContactType
import com.example.data.model.DebtEntryType
import com.example.data.model.DeductionType
import com.example.data.model.PaymentMethod
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class RestoreExistingIds(
    val profileExists: Boolean,
    val commodityIds: Set<String>,
    val catalogIds: Set<String>,
    val contactIds: Set<String>,
    val transactionIds: Set<String>,
    val saleIds: Set<String>,
    val debtEntryIds: Set<String>,
    val draftIds: Set<String>,
    val expenseIds: Set<String>,
    val cashJournalIds: Set<String> = emptySet(),
    val storeProductIds: Set<String> = emptySet(),
    val storePurchaseIds: Set<String> = emptySet(),
    val storeSaleIds: Set<String> = emptySet(),
    val storeDeliveryNoteIds: Set<String> = emptySet(),
    val storeAdjustmentIds: Set<String> = emptySet()
)

data class RestoreResultSummary(
    val restoredCount: Int,
    val skippedCount: Int
)

class FirestoreBackupRestorer(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private sealed class BatchOp {
        data class SetOp(val ref: DocumentReference, val data: Map<String, Any>) : BatchOp()
        data class UpdateOp(val ref: DocumentReference, val data: Map<String, Any>) : BatchOp()
    }

    suspend fun mergeRestoreArchive(
        archive: FullBackupArchive,
        existingProfile: BusinessProfile?,
        existingIds: RestoreExistingIds,
        isOnline: Boolean
    ): Result<RestoreResultSummary> = withContext(Dispatchers.IO) {
        try {
            val uid = auth.currentUser?.uid
            check(!uid.isNullOrBlank()) { "Pengguna harus masuk dengan Google terlebih dahulu." }
            val userDoc = db.collection("users").document(uid)

            val ops = mutableListOf<BatchOp>()
            var skipped = 0

            // 1. Business profile (never overwrites adminPinHash/adminPinSalt)
            archive.profile?.let { profile ->
                val cleanName = profile.businessName.trim().take(80).ifBlank {
                    existingProfile?.businessName?.ifBlank { "UD. Nota Timbang Hasil Bumi" }
                        ?: "UD. Nota Timbang Hasil Bumi"
                }
                val cleanAddress = profile.businessAddress.trim().take(160)
                val cleanPhone = profile.businessPhone.trim().take(30)
                val cleanUrl = profile.appsScriptUrl.trim().take(300)
                val cleanCash = profile.initialCashBalance.coerceAtLeast(0.0)
                val cleanBank = profile.initialBankBalance.coerceAtLeast(0.0)
                val cleanUpdateCode = profile.latestAppVersionCode.coerceIn(0L, 1_000_000L)
                val cleanUpdateName = profile.latestAppVersionName.trim().take(30)
                val rawUpdateUrl = profile.appUpdateUrl.trim().take(400)
                val cleanUpdateUrl = if (rawUpdateUrl.startsWith("https://")) rawUpdateUrl else ""
                val cleanUpdateNotes = profile.appUpdateNotes.trim().take(400)

                if (existingIds.profileExists) {
                    val updateMap = mutableMapOf<String, Any>(
                        "businessName" to cleanName,
                        "businessAddress" to cleanAddress,
                        "businessPhone" to cleanPhone,
                        "appsScriptUrl" to cleanUrl,
                        "initialCashBalance" to cleanCash,
                        "initialBankBalance" to cleanBank,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (cleanUpdateCode > 0L || cleanUpdateUrl.isNotEmpty()) {
                        updateMap["latestAppVersionCode"] = cleanUpdateCode
                        updateMap["latestAppVersionName"] = cleanUpdateName
                        updateMap["appUpdateUrl"] = cleanUpdateUrl
                        updateMap["appUpdateNotes"] = cleanUpdateNotes
                    }
                    ops.add(BatchOp.UpdateOp(userDoc, updateMap))
                } else {
                    ops.add(
                        BatchOp.SetOp(
                            userDoc,
                            mapOf(
                                "userId" to uid,
                                "businessName" to cleanName,
                                "businessAddress" to cleanAddress,
                                "businessPhone" to cleanPhone,
                                "appsScriptUrl" to cleanUrl,
                                "initialCashBalance" to cleanCash,
                                "initialBankBalance" to cleanBank,
                                "latestAppVersionCode" to cleanUpdateCode,
                                "latestAppVersionName" to cleanUpdateName,
                                "appUpdateUrl" to cleanUpdateUrl,
                                "appUpdateNotes" to cleanUpdateNotes,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    )
                }
            }

            // 2. Commodities
            val commCol = userDoc.collection("commodities")
            archive.commodities.forEachIndexed { idx, item ->
                val name = item.name.trim().take(80)
                val threshold = item.sackThresholdKg.coerceIn(0.1, 10000.0)
                val tare = item.autoSackTareKg.coerceIn(0.0, 50.0)
                if (name.isEmpty()) {
                    skipped++
                } else {
                    val docId = sanitizeDocId(item.id, "restored_cmd_$idx")
                    val ref = commCol.document(docId)
                    if (docId in existingIds.commodityIds) {
                        ops.add(
                            BatchOp.UpdateOp(
                                ref,
                                mapOf(
                                    "name" to name,
                                    "sackThresholdKg" to threshold,
                                    "autoSackTareKg" to tare,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        )
                    } else {
                        ops.add(
                            BatchOp.SetOp(
                                ref,
                                mapOf(
                                    "userId" to uid,
                                    "name" to name,
                                    "sackThresholdKg" to threshold,
                                    "autoSackTareKg" to tare,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        )
                    }
                }
            }

            // 3. Catalog
            val catCol = userDoc.collection("catalog")
            archive.catalog.forEachIndexed { idx, item ->
                val name = item.name.trim().take(100)
                val entryType = CatalogType.fromRaw(item.entryType).name
                if (name.isEmpty()) {
                    skipped++
                } else {
                    val docId = sanitizeDocId(item.id, "restored_cat_$idx")
                    val ref = catCol.document(docId)
                    if (docId in existingIds.catalogIds) {
                        ops.add(
                            BatchOp.UpdateOp(
                                ref,
                                mapOf(
                                    "entryType" to entryType,
                                    "name" to name,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        )
                    } else {
                        ops.add(
                            BatchOp.SetOp(
                                ref,
                                mapOf(
                                    "userId" to uid,
                                    "entryType" to entryType,
                                    "name" to name,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        )
                    }
                }
            }

            // 4. Contacts
            val contactCol = userDoc.collection("contacts")
            archive.contacts.forEachIndexed { idx, item ->
                val name = item.name.trim().take(100)
                if (name.isEmpty()) {
                    skipped++
                } else {
                    val docId = sanitizeDocId(item.id, "restored_contact_$idx")
                    val ref = contactCol.document(docId)
                    val restoredStoreType = when (item.storeContactType.trim().uppercase()) {
                        ContactType.SUPPLIER.name -> ContactType.SUPPLIER.name
                        ContactType.BUYER.name -> ContactType.BUYER.name
                        else -> ""
                    }
                    val common = mapOf(
                        "contactType" to ContactType.fromRaw(item.contactType).name,
                        "storeContactType" to restoredStoreType,
                        "name" to name,
                        "address" to item.address.trim().take(160),
                        "phone" to item.phone.trim().take(30),
                        "initialReceivable" to item.initialReceivable.coerceAtLeast(0.0),
                        "initialPayable" to item.initialPayable.coerceAtLeast(0.0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (docId in existingIds.contactIds) {
                        ops.add(BatchOp.UpdateOp(ref, common))
                    } else {
                        ops.add(
                            BatchOp.SetOp(
                                ref,
                                common + mapOf(
                                    "userId" to uid,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                        )
                    }
                }
            }

            // 5. Purchases (Transactions)
            val txCol = userDoc.collection("transactions")
            archive.transactions.forEachIndexed { idx, tx ->
                val seller = tx.sellerName.trim().take(100)
                val commodity = tx.commodityName.trim().take(80)
                val cleanWeights = tx.weights.take(300)
                if (seller.isEmpty() || commodity.isEmpty() || cleanWeights.isEmpty()) {
                    skipped++
                } else {
                    val cleanIndices = if (tx.weightCellIndices.size == cleanWeights.size) {
                        tx.weightCellIndices
                    } else {
                        cleanWeights.indices.map { it.toLong() }
                    }
                    val cap = if (tx.gridCapacity in setOf(1L, 10L, 30L, 300L)) tx.gridCapacity else 300L
                    val docId = sanitizeDocId(tx.id, "restored_tx_${tx.transactionDateMillis}_$idx")
                    val ref = txCol.document(docId)
                    val common = mapOf(
                        "transactionDateMillis" to tx.transactionDateMillis.coerceAtLeast(0L),
                        "sellerName" to seller,
                        "commodityName" to commodity,
                        "weights" to cleanWeights,
                        "weightCellIndices" to cleanIndices,
                        "grossWeightKg" to tx.grossWeightKg.coerceAtLeast(0.0),
                        "sackCount" to tx.sackCount.coerceIn(0L, 600L),
                        "gridCapacity" to cap,
                        "sackTarePerSackKg" to tx.sackTarePerSackKg.coerceIn(0.0, 50.0),
                        "autoSackDeductionKg" to tx.autoSackDeductionKg.coerceAtLeast(0.0),
                        "deductionType" to DeductionType.fromRaw(tx.deductionType).name,
                        "deductionValue" to tx.deductionValue.coerceAtLeast(0.0),
                        "deductionKg" to tx.deductionKg.coerceAtLeast(0.0),
                        "netWeightKg" to tx.netWeightKg.coerceAtLeast(0.0),
                        "pricePerKg" to tx.pricePerKg.coerceAtLeast(0.0),
                        "totalPrice" to tx.totalPrice.coerceAtLeast(0.0),
                        "cashPaid" to tx.cashPaid.coerceAtLeast(0.0),
                        "bankPaid" to tx.bankPaid.coerceAtLeast(0.0),
                        "unpaidAmount" to tx.unpaidAmount.coerceAtLeast(0.0),
                        "settledAmount" to tx.settledAmount.coerceAtLeast(0.0),
                        "noteOffsets" to tx.noteOffsets.take(50).map { it.toModel().toFirestoreMap() },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (docId in existingIds.transactionIds) {
                        ops.add(BatchOp.UpdateOp(ref, common))
                    } else {
                        ops.add(
                            BatchOp.SetOp(
                                ref,
                                common + mapOf(
                                    "userId" to uid,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                        )
                    }
                }
            }

            // 6. Sales
            val salesCol = userDoc.collection("sales")
            archive.sales.forEachIndexed { idx, sale ->
                val buyer = sale.buyerName.trim().take(100)
                val commodity = sale.commodityName.trim().take(80)
                if (buyer.isEmpty() || commodity.isEmpty() || sale.stockSoldKg <= 0.0 || sale.actualSoldKg <= 0.0) {
                    skipped++
                } else {
                    val cleanWeights = sale.weights.take(300)
                    val cleanIndices = if (sale.weightCellIndices.size == cleanWeights.size) {
                        sale.weightCellIndices
                    } else {
                        cleanWeights.indices.map { it.toLong() }
                    }
                    val docId = sanitizeDocId(sale.id, "restored_sale_${sale.saleDateMillis}_$idx")
                    val ref = salesCol.document(docId)
                    val common = mutableMapOf<String, Any>(
                        "saleDateMillis" to sale.saleDateMillis.coerceAtLeast(0L),
                        "buyerName" to buyer,
                        "commodityName" to commodity,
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
                        "noteOffsets" to sale.noteOffsets.take(50).map { it.toModel().toFirestoreMap() },
                        "weights" to cleanWeights,
                        "weightCellIndices" to cleanIndices,
                        "grossWeightKg" to sale.grossWeightKg.coerceAtLeast(0.0),
                        "sackCount" to sale.sackCount.coerceIn(0L, 600L),
                        "sackTarePerSackKg" to sale.sackTarePerSackKg.coerceIn(0.0, 50.0),
                        "autoSackDeductionKg" to sale.autoSackDeductionKg.coerceAtLeast(0.0),
                        "deductionType" to DeductionType.fromRaw(sale.deductionType).name,
                        "deductionValue" to sale.deductionValue.coerceAtLeast(0.0),
                        "deductionKg" to sale.deductionKg.coerceAtLeast(0.0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (docId in existingIds.saleIds) {
                        ops.add(BatchOp.UpdateOp(ref, common))
                    } else {
                        ops.add(
                            BatchOp.SetOp(
                                ref,
                                common + mapOf(
                                    "userId" to uid,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                        )
                    }
                }
            }

            // 7. Debt Ledger Entries
            val debtCol = userDoc.collection("debtEntries")
            archive.debtEntries.forEachIndexed { idx, item ->
                val name = item.contactName.trim().take(100)
                if (name.isEmpty() || item.amount <= 0.0) {
                    skipped++
                } else {
                    val docId = sanitizeDocId(item.id, "restored_debt_${item.entryDateMillis}_$idx")
                    val ref = debtCol.document(docId)
                    val common = mapOf(
                        "contactType" to ContactType.fromRaw(item.contactType).name,
                        "contactName" to name,
                        "entryType" to DebtEntryType.fromRaw(item.entryType).name,
                        "paymentMethod" to PaymentMethod.fromRaw(item.paymentMethod).name,
                        "amount" to item.amount,
                        "entryDateMillis" to item.entryDateMillis.coerceAtLeast(0L),
                        "note" to item.note.trim().take(160),
                        "noteAllocations" to item.noteAllocations.take(50).map { it.take(160) },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (docId in existingIds.debtEntryIds) {
                        ops.add(BatchOp.UpdateOp(ref, common))
                    } else {
                        ops.add(
                            BatchOp.SetOp(
                                ref,
                                common + mapOf(
                                    "userId" to uid,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                        )
                    }
                }
            }

            // 8. Weighing Drafts
            val draftCol = userDoc.collection("weighingDrafts")
            archive.weighingDrafts.forEachIndexed { idx, item ->
                val party = item.partyName.trim().take(100)
                val commodity = item.commodityName.trim().take(80)
                val cleanWeights = item.weights.take(300)
                if (party.isEmpty() || commodity.isEmpty() || cleanWeights.isEmpty()) {
                    skipped++
                } else {
                    val cleanIndices = if (item.weightCellIndices.size == cleanWeights.size) {
                        item.weightCellIndices
                    } else {
                        cleanWeights.indices.map { it.toLong() }
                    }
                    val docId = sanitizeDocId(item.id, "restored_draft_${item.weighingDateMillis}_$idx")
                    val ref = draftCol.document(docId)
                    if (docId !in existingIds.draftIds) {
                        val kind = com.example.data.model.StaffDraftKind.fromRaw(item.draftKind)
                        val restoredWeights = if (kind == com.example.data.model.StaffDraftKind.ECERAN) {
                            cleanWeights.take(1)
                        } else if (kind == com.example.data.model.StaffDraftKind.NOTA_30) {
                            cleanWeights.take(30)
                        } else {
                            cleanWeights
                        }
                        val restoredIndices = cleanIndices.take(restoredWeights.size)
                        val createMap = linkedMapOf<String, Any>(
                            "userId" to uid,
                            "draftKind" to kind.name,
                            "gridCapacity" to kind.defaultGridCapacity,
                            "weighingDateMillis" to item.weighingDateMillis.coerceAtLeast(0L),
                            "partyName" to party,
                            "commodityName" to commodity,
                            "note" to item.note.trim().take(160),
                            "weights" to restoredWeights,
                            "weightCellIndices" to restoredIndices,
                            "grossWeightKg" to item.grossWeightKg.coerceAtLeast(0.0),
                            "sackCount" to item.sackCount.coerceIn(0L, 600L),
                            "sackTarePerSackKg" to item.sackTarePerSackKg.coerceIn(0.0, 50.0),
                            "autoSackDeductionKg" to item.autoSackDeductionKg.coerceAtLeast(0.0),
                            "netAfterSackKg" to item.netAfterSackKg.coerceAtLeast(0.0),
                            "createdByDeviceId" to item.createdByDeviceId.trim().take(128),
                            "createdByDeviceName" to item.createdByDeviceName.trim().take(80),
                            "staffEditCount" to 0L,
                            "editedAtMillis" to 0L,
                            "editedByDeviceName" to "",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (kind == com.example.data.model.StaffDraftKind.ECERAN) {
                            createMap["deductionType"] = DeductionType.fromRaw(item.deductionType).name
                            createMap["deductionValue"] = item.deductionValue.coerceAtLeast(0.0)
                            createMap["deductionKg"] = item.deductionKg.coerceAtLeast(0.0)
                            createMap["netWeightKg"] = item.netWeightKg.coerceAtLeast(0.0)
                            createMap["pricePerKg"] = item.pricePerKg.coerceAtLeast(0.0)
                            createMap["totalPrice"] = item.totalPrice.coerceAtLeast(0.0)
                            createMap["cashPaid"] = item.cashPaid.coerceAtLeast(0.0)
                            createMap["bankPaid"] = item.bankPaid.coerceAtLeast(0.0)
                            createMap["unpaidAmount"] = item.unpaidAmount.coerceAtLeast(0.0)
                            createMap["settledAmount"] = item.settledAmount.coerceAtLeast(0.0)
                        }
                        ops.add(BatchOp.SetOp(ref, createMap))
                    }
                }
            }

            // 9. Expenses
            val expCol = userDoc.collection("expenses")
            archive.expenses.forEachIndexed { idx, item ->
                val category = item.categoryName.trim().take(80)
                if (category.isEmpty() || item.amount <= 0.0) {
                    skipped++
                } else {
                    val docId = sanitizeDocId(item.id, "restored_exp_${item.expenseDateMillis}_$idx")
                    val ref = expCol.document(docId)
                    val common = mapOf(
                        "expenseDateMillis" to item.expenseDateMillis.coerceAtLeast(0L),
                        "categoryName" to category,
                        "amount" to item.amount,
                        "paymentMethod" to PaymentMethod.fromRaw(item.paymentMethod).name,
                        "note" to item.note.trim().take(160),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (docId in existingIds.expenseIds) {
                        ops.add(BatchOp.UpdateOp(ref, common))
                    } else {
                        ops.add(
                            BatchOp.SetOp(
                                ref,
                                common + mapOf(
                                    "userId" to uid,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                        )
                    }
                }
            }

            // 10. Cash Journals
            val journalCol = userDoc.collection("cashJournals")
            archive.cashJournals.forEachIndexed { idx, item ->
                if (!item.amount.isFinite() || item.amount <= 0.0) {
                    skipped++
                } else {
                    val resolvedType = CashJournalType.fromRaw(item.entryType)
                    val resolvedAccount = if (resolvedType.isTransfer) {
                        CashJournalAccount.BOTH
                    } else {
                        val parsed = CashJournalAccount.fromRaw(item.account)
                        if (parsed == CashJournalAccount.BOTH) CashJournalAccount.CASH else parsed
                    }
                    val docId = sanitizeDocId(item.id, "restored_cj_${item.entryDateMillis}_$idx")
                    val ref = journalCol.document(docId)
                    val common = mapOf(
                        "entryDateMillis" to item.entryDateMillis.coerceAtLeast(0L),
                        "entryType" to resolvedType.name,
                        "account" to resolvedAccount.name,
                        "amount" to item.amount,
                        "note" to item.note.trim().take(160),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (docId in existingIds.cashJournalIds) {
                        ops.add(BatchOp.UpdateOp(ref, common))
                    } else {
                        ops.add(
                            BatchOp.SetOp(
                                ref,
                                common + mapOf(
                                    "userId" to uid,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                        )
                    }
                }
            }

            // 11. Mode Toko: Store Products
            val storeProdCol = userDoc.collection("storeProducts")
            archive.storeProducts.forEachIndexed { idx, p ->
                val name = p.name.trim().take(120)
                if (name.isEmpty()) {
                    skipped++
                } else {
                    val docId = sanitizeDocId(p.id, "restored_sp_$idx")
                    val ref = storeProdCol.document(docId)
                    val common = mapOf(
                        "name" to name,
                        "unit" to p.unit.trim().take(30).ifBlank { "pcs" },
                        "stockQty" to p.stockQty,
                        "openingStockQty" to p.openingStockQty,
                        "openingUnitCost" to p.openingUnitCost.coerceAtLeast(0.0),
                        "openingStockDateMillis" to p.openingStockDateMillis.coerceAtLeast(0L),
                        "referenceBuyPrice" to p.referenceBuyPrice.coerceAtLeast(0.0),
                        "referenceSellPrice" to p.referenceSellPrice.coerceAtLeast(0.0),
                        "archived" to p.archived,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (docId in existingIds.storeProductIds) {
                        ops.add(BatchOp.UpdateOp(ref, common))
                    } else {
                        ops.add(BatchOp.SetOp(ref, common + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())))
                    }
                }
            }

            // 12. Mode Toko: Store Purchases
            val storePurchCol = userDoc.collection("storePurchases")
            archive.storePurchases.forEachIndexed { idx, p ->
                val sup = p.supplierName.trim().take(120)
                if (sup.isEmpty() || p.items.isEmpty()) {
                    skipped++
                } else {
                    val docId = sanitizeDocId(p.id, "restored_spurch_${p.purchaseDateMillis}_$idx")
                    val ref = storePurchCol.document(docId)
                    val common = mapOf(
                        "purchaseDateMillis" to p.purchaseDateMillis.coerceAtLeast(0L),
                        "voucherNumber" to p.voucherNumber.trim().take(40),
                        "supplierName" to sup,
                        "items" to p.items.take(100).map { it ->
                            mapOf(
                                "productId" to it.productId.take(120),
                                "productName" to it.productName.take(120),
                                "unit" to it.unit.take(30),
                                "qty" to it.qty.coerceAtLeast(0.0),
                                "buyPrice" to it.buyPrice.coerceAtLeast(0.0),
                                "subtotal" to it.subtotal.coerceAtLeast(0.0)
                            )
                        },
                        "totalAmount" to p.totalAmount.coerceAtLeast(0.0),
                        "cashPaid" to p.cashPaid.coerceAtLeast(0.0),
                        "bankPaid" to p.bankPaid.coerceAtLeast(0.0),
                        "unpaidAmount" to p.unpaidAmount.coerceAtLeast(0.0),
                        "settledAmount" to p.settledAmount.coerceAtLeast(0.0),
                        "noteOffsets" to p.noteOffsets.take(50).map { it.toModel().toFirestoreMap() },
                        "cashAccountId" to p.cashAccountId.take(120),
                        "cashAccountName" to p.cashAccountName.take(80),
                        "bankAccountId" to p.bankAccountId.take(120),
                        "bankAccountName" to p.bankAccountName.take(80),
                        "note" to p.note.trim().take(240),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (docId in existingIds.storePurchaseIds) {
                        ops.add(BatchOp.UpdateOp(ref, common))
                    } else {
                        ops.add(BatchOp.SetOp(ref, common + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())))
                    }
                }
            }

            // 13. Mode Toko: Store Sales (including Tunda Antar D/O + Drive photo refs)
            val storeSaleCol = userDoc.collection("storeSales")
            archive.storeSales.forEachIndexed { idx, s ->
                val cust = s.customerName.trim().take(120)
                if (cust.isEmpty() || s.items.isEmpty()) {
                    skipped++
                } else {
                    val docId = sanitizeDocId(s.id, "restored_ssale_${s.saleDateMillis}_$idx")
                    val ref = storeSaleCol.document(docId)
                    val safeStatus = if (s.approvalStatus in setOf("APPROVED", "PENDING", "REJECTED")) s.approvalStatus else "APPROVED"
                    val common = mapOf(
                        "saleDateMillis" to s.saleDateMillis.coerceAtLeast(0L),
                        "orderNumber" to s.orderNumber.trim().take(40),
                        "customerName" to cust,
                        "customerAddress" to s.customerAddress.trim().take(200),
                        "customerPhone" to s.customerPhone.trim().take(40),
                        "quickCashSale" to s.quickCashSale,
                        "items" to s.items.take(100).map { it ->
                            mapOf(
                                "productId" to it.productId.take(120),
                                "productName" to it.productName.take(120),
                                "unit" to it.unit.take(30),
                                "qty" to it.qty.coerceAtLeast(0.0),
                                "unitPrice" to it.unitPrice.coerceAtLeast(0.0),
                                "buyPrice" to it.buyPrice.coerceAtLeast(0.0),
                                "subtotal" to it.subtotal.coerceAtLeast(0.0)
                            )
                        },
                        "subtotalBeforeRounding" to s.subtotalBeforeRounding.coerceAtLeast(0.0),
                        "roundingAdjustment" to s.roundingAdjustment,
                        "totalAmount" to s.totalAmount.coerceAtLeast(0.0),
                        "cashReceived" to s.cashReceived.coerceAtLeast(0.0),
                        "bankReceived" to s.bankReceived.coerceAtLeast(0.0),
                        "cashTendered" to s.cashTendered.coerceAtLeast(0.0),
                        "cashChange" to s.cashChange.coerceAtLeast(0.0),
                        "unpaidAmount" to s.unpaidAmount.coerceAtLeast(0.0),
                        "settledAmount" to s.settledAmount.coerceAtLeast(0.0),
                        "noteOffsets" to s.noteOffsets.take(50).map { it.toModel().toFirestoreMap() },
                        "fifoCostTotal" to s.fifoCostTotal.coerceAtLeast(0.0),
                        "approvalStatus" to safeStatus,
                        "createdByUid" to uid,
                        "createdByName" to s.createdByName.trim().take(80),
                        "cashAccountId" to s.cashAccountId.take(120),
                        "cashAccountName" to s.cashAccountName.take(80),
                        "bankAccountId" to s.bankAccountId.take(120),
                        "bankAccountName" to s.bankAccountName.take(80),
                        "note" to s.note.trim().take(240),
                        "deferredDelivery" to s.deferredDelivery,
                        "documentationPhotoFileName" to s.documentationPhotoFileName.trim().take(120),
                        "documentationPhotoDriveFileId" to s.documentationPhotoDriveFileId.trim().take(160),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (docId in existingIds.storeSaleIds) {
                        ops.add(BatchOp.UpdateOp(ref, common))
                    } else {
                        ops.add(BatchOp.SetOp(ref, common + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())))
                    }
                }
            }

            // 14. Mode Toko: Delivery Notes (including Nota Antaran D/O + Drive photo refs)
            val dnCol = userDoc.collection("deliveryNotes")
            archive.storeDeliveryNotes.forEachIndexed { idx, dn ->
                val cust = dn.customerName.trim().take(120)
                if (cust.isEmpty() || dn.items.isEmpty()) {
                    skipped++
                } else {
                    val docId = sanitizeDocId(dn.id, "restored_dn_${dn.deliveryDateMillis}_$idx")
                    val ref = dnCol.document(docId)
                    val common = mapOf(
                        "deliveryNumber" to dn.deliveryNumber.trim().take(40),
                        "saleId" to dn.saleId.trim().take(120),
                        "deliveryDateMillis" to dn.deliveryDateMillis.coerceAtLeast(0L),
                        "customerName" to cust,
                        "recipientName" to dn.recipientName.trim().take(120),
                        "destinationAddress" to dn.destinationAddress.trim().take(240),
                        "recipientPhone" to dn.recipientPhone.trim().take(40),
                        "items" to dn.items.take(100).map { it ->
                            mapOf(
                                "productId" to it.productId.take(120),
                                "productName" to it.productName.take(120),
                                "unit" to it.unit.take(30),
                                "orderedQty" to it.orderedQty.coerceAtLeast(0.0),
                                "deliveredQty" to it.deliveredQty.coerceAtLeast(0.0)
                            )
                        },
                        "partialDelivery" to dn.partialDelivery,
                        "deferredDeliveryOrder" to dn.deferredDeliveryOrder,
                        "documentationPhotoFileName" to dn.documentationPhotoFileName.trim().take(120),
                        "documentationPhotoDriveFileId" to dn.documentationPhotoDriveFileId.trim().take(160),
                        "createdByName" to dn.createdByName.trim().take(80),
                        "note" to dn.note.trim().take(240),
                        "printCount" to dn.printCount.coerceAtLeast(0L),
                        "lastPrintedAtMillis" to dn.lastPrintedAtMillis.coerceAtLeast(0L),
                        "forwardedDeductionNote" to dn.forwardedDeductionNote.trim().take(320),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (docId in existingIds.storeDeliveryNoteIds) {
                        ops.add(BatchOp.UpdateOp(ref, common))
                    } else {
                        ops.add(BatchOp.SetOp(ref, common + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())))
                    }
                }
            }

            // 15. Mode Toko: Store Stock Adjustments
            val adjCol = userDoc.collection("storeStockAdjustments")
            archive.storeStockAdjustments.forEachIndexed { idx, adj ->
                if (adj.sourceProductId.isBlank() || adj.sourceQty <= 0.0) {
                    skipped++
                } else {
                    val docId = sanitizeDocId(adj.id, "restored_adj_${adj.adjustmentDateMillis}_$idx")
                    val ref = adjCol.document(docId)
                    val safeType = if (adj.adjustmentType in setOf("STOCK_LOSS", "MANUFACTURE")) adj.adjustmentType else "STOCK_LOSS"
                    val common = mapOf(
                        "adjustmentDateMillis" to adj.adjustmentDateMillis.coerceAtLeast(0L),
                        "voucherNumber" to adj.voucherNumber.trim().take(40),
                        "adjustmentType" to safeType,
                        "sourceProductId" to adj.sourceProductId.take(120),
                        "sourceProductName" to adj.sourceProductName.take(120),
                        "sourceUnit" to adj.sourceUnit.take(30),
                        "sourceQty" to adj.sourceQty.coerceAtLeast(0.0),
                        "sourceFifoUnitCost" to adj.sourceFifoUnitCost.coerceAtLeast(0.0),
                        "totalFifoCost" to adj.totalFifoCost.coerceAtLeast(0.0),
                        "targetProductId" to adj.targetProductId.take(120),
                        "targetProductName" to adj.targetProductName.take(120),
                        "targetUnit" to adj.targetUnit.take(30),
                        "targetQty" to adj.targetQty.coerceAtLeast(0.0),
                        "targetDerivedUnitCost" to adj.targetDerivedUnitCost.coerceAtLeast(0.0),
                        "linkedExpenseId" to adj.linkedExpenseId.take(120),
                        "reason" to adj.reason.trim().take(240),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (docId in existingIds.storeAdjustmentIds) {
                        ops.add(BatchOp.UpdateOp(ref, common))
                    } else {
                        ops.add(BatchOp.SetOp(ref, common + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())))
                    }
                }
            }

            // Commit in chunks of 350 (safely below Firestore's 500-write batch limit)
            ops.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { op ->
                    when (op) {
                        is BatchOp.SetOp -> batch.set(op.ref, op.data)
                        is BatchOp.UpdateOp -> batch.update(op.ref, op.data)
                    }
                }
                val task = batch.commit()
                if (isOnline) {
                    task.await()
                }
            }

            Result.success(
                RestoreResultSummary(
                    restoredCount = ops.size,
                    skippedCount = skipped
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun sanitizeDocId(rawId: String, fallback: String): String {
        val cleaned = rawId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        return cleaned.ifBlank {
            fallback.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        }
    }
}
