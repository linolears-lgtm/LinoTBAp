package com.example.data.local

import com.example.data.model.CashJournalEntry
import com.example.data.model.CustomerContact
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.DeliveryNote
import com.example.data.model.DeliveryNoteItem
import com.example.data.model.ExpenseEntry
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialAccountType
import com.example.data.model.NonOperationalEntry
import com.example.data.model.NonOperationalFundingSource
import com.example.data.model.NonOperationalType
import com.example.data.model.NoteOffsetRecord
import com.example.data.model.PaymentAllocation
import com.example.data.model.SalesTransaction
import com.example.data.model.StoreProduct
import com.example.data.model.StorePurchase
import com.example.data.model.StorePurchaseItem
import com.example.data.model.StoreSale
import com.example.data.model.StoreSaleItem
import com.example.data.model.StoreStockAdjustment
import com.example.data.model.StoreStockAdjustmentType
import com.example.data.model.WeighingRecord
import com.example.data.model.WeighingTransaction
import com.example.util.SyncCollectionKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeltaSyncAndArchiveCodecTest {

    @Test
    fun losslessRoundTripPreservesMultiAccountAndStoreFields() {
        val uid = "owner_123"
        val alloc = PaymentAllocation(
            accountId = "acc_bca",
            accountName = "BCA Utama",
            accountType = FinancialAccountType.BANK.name,
            amount = 1_500_000.0,
            bankTransferDetail = "BCA 123456 a.n. Budi"
        )
        val offset = NoteOffsetRecord(
            offsetId = "off_1",
            dateMillis = 1700000000000L,
            amount = 250_000.0,
            counterpartModule = "TOKO_BARANG",
            counterpartType = "STORE_SALE",
            counterpartNoteId = "ss_1",
            counterpartLabel = "TK-01",
            note = "Potong nota"
        )

        val tx = WeighingTransaction(
            id = "tx_1",
            userId = uid,
            transactionDateMillis = 1700000001000L,
            sellerName = "Pak Tani",
            commodityName = "Cengkeh",
            weights = listOf(45.5, 50.0),
            weightCellIndices = listOf(0L, 1L),
            grossWeightKg = 95.5,
            sackCount = 2L,
            netWeightKg = 93.5,
            pricePerKg = 100_000.0,
            totalPrice = 9_350_000.0,
            cashPaid = 500_000.0,
            bankPaid = 1_500_000.0,
            unpaidAmount = 7_100_000.0,
            settledAmount = 250_000.0,
            cashAccountId = "acc_cash",
            cashAccountName = "Kas Tunai",
            bankAccountId = "acc_bca",
            bankAccountName = "BCA Utama",
            bankTransferDetail = "Transfer BCA",
            paymentAllocations = listOf(alloc),
            noteOffsets = listOf(offset)
        )
        val txRestored = BackupJsonCodec.transactionAdapter
            .fromJson(BackupJsonCodec.transactionAdapter.toJson(tx.toDto()))!!
            .toModel(uid)
        assertEquals(tx.cashAccountId, txRestored.cashAccountId)
        assertEquals(tx.bankAccountId, txRestored.bankAccountId)
        assertEquals(tx.bankTransferDetail, txRestored.bankTransferDetail)
        assertEquals(1, txRestored.paymentAllocations.size)
        assertEquals("BCA Utama", txRestored.paymentAllocations.first().accountName)
        assertEquals(1, txRestored.noteOffsets.size)

        val sale = SalesTransaction(
            id = "sale_1",
            userId = uid,
            saleDateMillis = 1700000002000L,
            buyerName = "PT Makmur",
            commodityName = "Cengkeh",
            stockSoldKg = 90.0,
            actualSoldKg = 91.0,
            totalRevenue = 10_000_000.0,
            cashAccountId = "acc_cash",
            cashAccountName = "Kas Tunai",
            bankAccountId = "acc_bca",
            bankAccountName = "BCA Utama",
            bankTransferDetail = "Masuk BCA",
            paymentAllocations = listOf(alloc)
        )
        val saleRestored = BackupJsonCodec.saleAdapter
            .fromJson(BackupJsonCodec.saleAdapter.toJson(sale.toDto()))!!
            .toModel(uid)
        assertEquals(sale.cashAccountId, saleRestored.cashAccountId)
        assertEquals(sale.bankTransferDetail, saleRestored.bankTransferDetail)
        assertEquals(1, saleRestored.paymentAllocations.size)

        val contact = CustomerContact(
            id = "c_1",
            userId = uid,
            name = "Bu Ani",
            bankName = "BRI",
            bankAccountNumber = "009988",
            bankAccountHolder = "Ani S",
            extraAddresses = listOf("Gudang Timur|Ani|Jl. Merdeka 10|08123"),
            voiceAlias = "ani makmur",
            voiceSignature = "sig_1"
        )
        val contactRestored = BackupJsonCodec.contactAdapter
            .fromJson(BackupJsonCodec.contactAdapter.toJson(contact.toDto()))!!
            .toModel(uid)
        assertEquals(contact.bankName, contactRestored.bankName)
        assertEquals(contact.bankAccountNumber, contactRestored.bankAccountNumber)
        assertEquals(contact.extraAddresses, contactRestored.extraAddresses)
        assertEquals(contact.voiceAlias, contactRestored.voiceAlias)

        val debt = DebtLedgerEntry(
            id = "d_1",
            userId = uid,
            contactName = "Bu Ani",
            amount = 500_000.0,
            accountId = "acc_bca",
            accountName = "BCA Utama",
            bankTransferDetail = "Via VA",
            sourceModule = "TOKO_BARANG",
            relatedOrderId = "ord_9"
        )
        val debtRestored = BackupJsonCodec.debtAdapter
            .fromJson(BackupJsonCodec.debtAdapter.toJson(debt.toDto()))!!
            .toModel(uid)
        assertEquals("acc_bca", debtRestored.accountId)
        assertEquals("TOKO_BARANG", debtRestored.sourceModule)
        assertEquals("ord_9", debtRestored.relatedOrderId)

        val exp = ExpenseEntry(
            id = "exp_1",
            userId = uid,
            categoryName = "Kerugian / Hilang Stok Toko",
            amount = 120_000.0,
            accountId = "acc_cash",
            accountName = "Penyesuaian Persediaan",
            nonCashAdjustment = true,
            sourceModule = "TOKO_BARANG",
            linkedAdjustmentId = "adj_1"
        )
        val expRestored = BackupJsonCodec.expenseAdapter
            .fromJson(BackupJsonCodec.expenseAdapter.toJson(exp.toDto()))!!
            .toModel(uid)
        assertTrue(expRestored.nonCashAdjustment)
        assertEquals("TOKO_BARANG", expRestored.sourceModule)
        assertEquals("adj_1", expRestored.linkedAdjustmentId)

        val cj = CashJournalEntry(
            id = "cj_1",
            userId = uid,
            entryType = "ACCOUNT_TRANSFER",
            amount = 300_000.0,
            fromAccountId = "acc_bca",
            fromAccountName = "BCA Utama",
            toAccountId = "acc_cash",
            toAccountName = "Kas Tunai",
            incomeCategory = "Bunga"
        )
        val cjRestored = BackupJsonCodec.cashJournalAdapter
            .fromJson(BackupJsonCodec.cashJournalAdapter.toJson(cj.toDto()))!!
            .toModel(uid)
        assertEquals("acc_bca", cjRestored.fromAccountId)
        assertEquals("acc_cash", cjRestored.toAccountId)
        assertEquals("Bunga", cjRestored.incomeCategory)

        val fa = FinancialAccount(
            id = "fa_1",
            userId = uid,
            name = "Kas Eceran",
            accountType = FinancialAccountType.STAFF_ECERAN.name,
            initialBalance = 500_000.0,
            defaultQuickPay = true,
            linkedStaffId = "staff_1",
            linkedStaffName = "Rudi",
            sortOrder = 2L
        )
        val faRestored = BackupJsonCodec.financialAccountAdapter
            .fromJson(BackupJsonCodec.financialAccountAdapter.toJson(fa.toDto()))!!
            .toModel(uid)
        assertEquals(fa.linkedStaffId, faRestored.linkedStaffId)
        assertTrue(faRestored.defaultQuickPay)

        val nonOp = NonOperationalEntry(
            id = "no_1",
            userId = uid,
            entryType = NonOperationalType.CAPEX.name,
            title = "Timbangan Digital",
            assetCategory = "Peralatan",
            fundingSource = NonOperationalFundingSource.BANK.name,
            accountId = "acc_bca",
            accountName = "BCA Utama",
            amount = 2_500_000.0
        )
        val nonOpRestored = BackupJsonCodec.nonOperationalAdapter
            .fromJson(BackupJsonCodec.nonOperationalAdapter.toJson(nonOp.toDto()))!!
            .toModel(uid)
        assertEquals("Timbangan Digital", nonOpRestored.title)
        assertEquals("acc_bca", nonOpRestored.accountId)

        val wr = WeighingRecord(
            id = "wr_1",
            userId = uid,
            partyName = "Pak Joko",
            commodityName = "Kopi",
            weights = listOf(60.0),
            weightCellIndices = listOf(0L),
            grossWeightKg = 60.0,
            netWeightKg = 58.0,
            sourceDeviceName = "HP Gudang"
        )
        val wrRestored = BackupJsonCodec.weighingRecordAdapter
            .fromJson(BackupJsonCodec.weighingRecordAdapter.toJson(wr.toDto()))!!
            .toModel(uid)
        assertEquals("HP Gudang", wrRestored.sourceDeviceName)
        assertEquals(58.0, wrRestored.netWeightKg, 0.001)

        val prod = StoreProduct(
            id = "sp_1",
            userId = uid,
            name = "Pupuk Urea",
            unit = "zak",
            stockQty = 15.0,
            photoBase64 = "SHOULD_NOT_BE_IN_JSON",
            hasPhoto = true
        )
        val prodJson = BackupJsonCodec.storeProductAdapter.toJson(prod.toDto())
        assertFalse(prodJson.contains("SHOULD_NOT_BE_IN_JSON"))
        val prodRestored = BackupJsonCodec.storeProductAdapter.fromJson(prodJson)!!.toModel(uid)
        assertTrue(prodRestored.hasPhoto)
        assertEquals("", prodRestored.photoBase64)

        val spurch = StorePurchase(
            id = "spur_1",
            userId = uid,
            supplierName = "CV Tani",
            items = listOf(StorePurchaseItem("sp_1", "Pupuk Urea", "zak", 10.0, 120_000.0, 1_200_000.0)),
            totalAmount = 1_200_000.0,
            bankTransferDetail = "Mandiri",
            paymentAllocations = listOf(alloc)
        )
        val spurchRestored = BackupJsonCodec.storePurchaseAdapter
            .fromJson(BackupJsonCodec.storePurchaseAdapter.toJson(spurch.toDto()))!!
            .toModel(uid)
        assertEquals("Mandiri", spurchRestored.bankTransferDetail)
        assertEquals(1, spurchRestored.paymentAllocations.size)

        val ssale = StoreSale(
            id = "ss_1",
            userId = uid,
            customerName = "Pak Ali",
            items = listOf(StoreSaleItem("sp_1", "Pupuk Urea", "zak", 2.0, 140_000.0, 120_000.0, 280_000.0)),
            createdByUid = "staff_uid_9",
            bankTransferDetail = "QRIS",
            paymentAllocations = listOf(alloc)
        )
        val ssaleRestored = BackupJsonCodec.storeSaleAdapter
            .fromJson(BackupJsonCodec.storeSaleAdapter.toJson(ssale.toDto()))!!
            .toModel(uid)
        assertEquals("staff_uid_9", ssaleRestored.createdByUid)
        assertEquals("QRIS", ssaleRestored.bankTransferDetail)
        assertEquals(1, ssaleRestored.paymentAllocations.size)

        val dn = DeliveryNote(
            id = "dn_1",
            userId = uid,
            deliveryNumber = "SJ-01",
            saleId = "ss_1",
            items = listOf(DeliveryNoteItem("sp_1", "Pupuk Urea", "zak", 2.0, 2.0)),
            printCount = 3
        )
        val dnRestored = BackupJsonCodec.deliveryNoteAdapter
            .fromJson(BackupJsonCodec.deliveryNoteAdapter.toJson(dn.toDto()))!!
            .toModel(uid)
        assertEquals(3, dnRestored.printCount)

        val adj = StoreStockAdjustment(
            id = "adj_1",
            userId = uid,
            adjustmentType = StoreStockAdjustmentType.STOCK_LOSS.name,
            sourceProductId = "sp_1",
            linkedExpenseId = "exp_1"
        )
        val adjRestored = BackupJsonCodec.storeAdjustmentAdapter
            .fromJson(BackupJsonCodec.storeAdjustmentAdapter.toJson(adj.toDto()))!!
            .toModel(uid)
        assertEquals("exp_1", adjRestored.linkedExpenseId)
    }

    @Test
    fun legacySchemaV2ArchiveDecodesCleanlyWithSafeDefaults() {
        val legacyJson = """
            {
              "schemaVersion": 2,
              "exportedAtMillis": 1700000000000,
              "businessName": "UD Lama",
              "transactions": [
                {
                  "id": "tx_legacy",
                  "transactionDateMillis": 1700000000000,
                  "sellerName": "Pak Budi",
                  "commodityName": "Kakao",
                  "grossWeightKg": 50.0,
                  "netWeightKg": 49.0,
                  "pricePerKg": 40000.0,
                  "totalPrice": 1960000.0
                }
              ],
              "storeProducts": [
                {
                  "id": "sp_legacy",
                  "name": "Karung Goni",
                  "unit": "pcs",
                  "stockQty": 100.0
                }
              ]
            }
        """.trimIndent()

        val archive = BackupJsonCodec.decodeArchive(legacyJson)
        assertNotNull(archive)
        assertEquals(2, archive!!.schemaVersion)
        assertEquals("UD Lama", archive.businessName)
        assertEquals(1, archive.transactions.size)
        assertEquals(emptyList<PaymentAllocationDto>(), archive.transactions.first().paymentAllocations)
        assertEquals(1, archive.storeProducts.size)
        assertFalse(archive.storeProducts.first().hasPhoto)
        assertTrue(archive.financialAccounts.isEmpty())
        assertTrue(archive.nonOperationalEntries.isEmpty())
        assertTrue(archive.weighingRecords.isEmpty())
    }

    @Test
    fun syncCollectionKeysMapToLocalCollectionTypes() {
        SyncCollectionKeys.ALL_COLLECTIONS.forEach { key ->
            assertNotNull("Missing mapping for $key", SyncCollectionKeys.toLocalCollectionType(key))
        }
        assertNull(SyncCollectionKeys.toLocalCollectionType("unknownCollection"))
    }
}
