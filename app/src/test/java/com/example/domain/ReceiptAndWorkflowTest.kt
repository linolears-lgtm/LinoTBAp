package com.example.domain

import com.example.data.model.BusinessProfile
import com.example.data.model.ContactType
import com.example.data.model.DebtEntryType
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.NoteAllocationRecord
import com.example.data.model.PaymentMethod
import com.example.data.model.SalesTransaction
import com.example.data.model.WeighingTransaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptAndWorkflowTest {

    @Test
    fun `needsThousandRounding only flags non-exact thousand amounts`() {
        assertFalse(CommodityRules.needsThousandRounding(0.0))
        assertFalse(CommodityRules.needsThousandRounding(129_000.0))
        assertFalse(CommodityRules.needsThousandRounding(1_500_000.0))
        assertTrue(CommodityRules.needsThousandRounding(129_210.0))
        assertTrue(CommodityRules.needsThousandRounding(129_005.0))
        assertTrue(CommodityRules.needsThousandRounding(500.0))
    }

    @Test
    fun `buildPartyBalanceFooter formats Sisa Utang and Sisa Simpanan cleanly`() {
        val debtFooter = ReceiptDataBuilder.buildPartyBalanceFooter(250_000.0)
        assertNotNull(debtFooter)
        assertEquals("Sisa Utang", debtFooter!!.label)
        assertEquals(250_000.0, debtFooter.amount, 0.01)
        assertTrue(debtFooter.isCustomerDebt)

        val creditFooter = ReceiptDataBuilder.buildPartyBalanceFooter(-175_000.0)
        assertNotNull(creditFooter)
        assertEquals("Sisa Simpanan", creditFooter!!.label)
        assertEquals(175_000.0, creditFooter.amount, 0.01)
        assertFalse(creditFooter.isCustomerDebt)

        assertNull(ReceiptDataBuilder.buildPartyBalanceFooter(0.0))
        assertNull(ReceiptDataBuilder.buildPartyBalanceFooter(0.4))
        assertNull(ReceiptDataBuilder.buildPartyBalanceFooter(null))
    }

    @Test
    fun `buildPurchasePaymentHistory reconciles initial offset and subsequent linked payments chronologically`() {
        val t0 = 1_700_000_000_000L
        val t1 = t0 + 3_600_000L
        val t2 = t0 + 86_400_000L

        // Total 1,000,000: 200,000 initial Potong Saldo + 300,000 initial Tunai + 500,000 linked later
        val tx = WeighingTransaction(
            id = "tx_purchase_1",
            transactionDateMillis = t0,
            sellerName = "Pak Ali",
            commodityName = "Cengkeh",
            netWeightKg = 10.0,
            pricePerKg = 100_000.0,
            totalPrice = 1_000_000.0,
            cashPaid = 300_000.0,
            bankPaid = 0.0,
            unpaidAmount = 0.0,
            settledAmount = 700_000.0 // 200k initial Potong Saldo + 500k linked allocations
        )

        val debtEntries = listOf(
            DebtLedgerEntry(
                id = "debt_2",
                contactType = ContactType.SUPPLIER.name,
                contactName = "Pak Ali",
                entryType = DebtEntryType.PAY_PAYABLE.name,
                paymentMethod = PaymentMethod.BANK.name,
                amount = 200_000.0,
                entryDateMillis = t2,
                note = "Pelunasan transfer",
                noteAllocations = listOf(NoteAllocationRecord("tx_purchase_1", 200_000.0).encode())
            ),
            DebtLedgerEntry(
                id = "debt_1",
                contactType = ContactType.SUPPLIER.name,
                contactName = "Pak Ali",
                entryType = DebtEntryType.PAY_PAYABLE.name,
                paymentMethod = PaymentMethod.CASH.name,
                amount = 300_000.0,
                entryDateMillis = t1,
                note = "Cicilan 1",
                noteAllocations = listOf(NoteAllocationRecord("tx_purchase_1", 300_000.0).encode())
            )
        )

        val history = ReceiptDataBuilder.buildPurchasePaymentHistory(tx, debtEntries)
        assertEquals(4, history.size)
        // Initial payments at t0
        assertEquals(t0, history[0].dateMillis)
        assertEquals("Potong Saldo (Awal)", history[0].label)
        assertEquals(200_000.0, history[0].amount, 0.01)

        assertEquals(t0, history[1].dateMillis)
        assertEquals("Bayar Tunai", history[1].label)
        assertEquals(300_000.0, history[1].amount, 0.01)

        // Chronological linked allocations: t1 before t2
        assertEquals(t1, history[2].dateMillis)
        assertEquals("Pelunasan (Kas Tunai)", history[2].label)
        assertEquals(300_000.0, history[2].amount, 0.01)

        assertEquals(t2, history[3].dateMillis)
        assertEquals("Pelunasan (Kas Bank)", history[3].label)
        assertEquals(200_000.0, history[3].amount, 0.01)
        assertEquals("Pelunasan transfer", history[3].note)
    }

    @Test
    fun `buildSalePaymentHistory and buildLinkedNoteSummaries work accurately`() {
        val t0 = 1_700_000_000_000L
        val t1 = t0 + 7_200_000L

        val sale = SalesTransaction(
            id = "sale_1",
            saleDateMillis = t0,
            buyerName = "CV Makmur",
            commodityName = "Kopra",
            stockSoldKg = 500.0,
            actualSoldKg = 500.0,
            sellPricePerKg = 10_000.0,
            totalRevenue = 5_000_000.0,
            cashReceived = 1_000_000.0,
            bankReceived = 0.0,
            unpaidAmount = 1_500_000.0,
            settledAmount = 2_500_000.0
        )

        val entry = DebtLedgerEntry(
            id = "debt_sale_1",
            contactType = ContactType.BUYER.name,
            contactName = "CV Makmur",
            entryType = DebtEntryType.RECEIVE_RECEIVABLE.name,
            paymentMethod = PaymentMethod.BANK.name,
            amount = 2_500_000.0,
            entryDateMillis = t1,
            note = "Transfer BCA",
            noteAllocations = listOf(NoteAllocationRecord("sale_1", 2_500_000.0).encode())
        )

        val history = ReceiptDataBuilder.buildSalePaymentHistory(sale, listOf(entry))
        assertEquals(2, history.size)
        assertEquals("Terima Tunai", history[0].label)
        assertEquals(1_000_000.0, history[0].amount, 0.01)
        assertEquals("Pelunasan (Kas Bank)", history[1].label)
        assertEquals(2_500_000.0, history[1].amount, 0.01)

        val summaries = ReceiptDataBuilder.buildLinkedNoteSummaries(entry, emptyList(), listOf(sale))
        assertEquals(1, summaries.size)
        assertEquals("Kopra", summaries[0].summary.commodityName)
        assertEquals(2_500_000.0, summaries[0].allocatedAmount, 0.01)
        assertFalse(summaries[0].summary.isPaidOff)
    }

    @Test
    fun `Nota Eceran uses single weight and manual optional Kemasan ignoring auto sack tare`() {
        val vm = com.example.viewmodel.NotaViewModel(
            gridCapacity = com.example.viewmodel.NotaUiState.CAPACITY_ECERAN
        )
        // Even with a commodity config that has autoSackTareKg > 0, Eceran must NOT apply auto sack tare
        vm.syncCommodityConfigs(
            listOf(
                com.example.data.model.CommodityConfig(
                    name = "Cengkeh",
                    sackThresholdKg = 50.0,
                    autoSackTareKg = 1.5
                )
            )
        )
        vm.updateSellerName("Ibu Siti")
        vm.updateCommodityName("Cengkeh")
        vm.updateCell(0, "12.5")

        val zeroPack = vm.uiState.value
        assertTrue(zeroPack.isRetailSingleMode)
        assertEquals(12.5, zeroPack.grossWeightKg, 0.001)
        assertEquals(0, zeroPack.sackCount)
        assertEquals(0.0, zeroPack.autoSackDeductionKg, 0.001)
        assertEquals(12.5, zeroPack.netWeightKg, 0.001)

        // Manual Kemasan = 0.5 kg
        vm.updateManualPackagingInput("0.5")
        vm.updatePricePerKgInput("100000")
        val withPack = vm.uiState.value
        assertEquals(1, withPack.sackCount)
        assertEquals(0.5, withPack.autoSackDeductionKg, 0.001)
        assertEquals(0.5, withPack.sackTarePerSackKg, 0.001)
        assertEquals(12.0, withPack.netWeightKg, 0.001)
        assertEquals(1_200_000.0, withPack.totalPrice, 0.01)
        assertFalse(withPack.isPaymentFlowResolved)

        vm.payFullCash()
        val paidState = vm.uiState.value
        assertTrue(paidState.isPaymentFlowResolved)
        assertEquals(1_200_000.0, paidState.cashPaid, 0.01)
        assertEquals(0.0, paidState.unpaidAmount, 0.01)

        // Large packaging (> 50 kg) still deducts cleanly without exceeding Firestore sackTarePerSackKg <= 50 rule
        vm.updateCell(0, "200")
        vm.updateManualPackagingInput("60")
        val heavyCrate = vm.uiState.value
        assertEquals(60.0, heavyCrate.autoSackDeductionKg, 0.001)
        assertEquals(140.0, heavyCrate.netWeightKg, 0.001)
        assertTrue(heavyCrate.sackTarePerSackKg <= 50.0)
    }

    @Test
    fun `HistoricalSummaryCalculator filters by commodity, party, scope, and 1-3-6-12m or custom timeline`() {
        val now = 1_796_900_000_000L // reference timestamp
        val dayMs = 86_400_000L

        val p1 = com.example.data.model.SyncedTransaction(
            transaction = WeighingTransaction(
                id = "p1",
                transactionDateMillis = now - 5 * dayMs,
                sellerName = "Aco",
                commodityName = "Cengkeh",
                netWeightKg = 10.0,
                pricePerKg = 140_000.0,
                totalPrice = 1_400_000.0
            ),
            pendingSync = false
        )
        val p2 = com.example.data.model.SyncedTransaction(
            transaction = WeighingTransaction(
                id = "p2",
                transactionDateMillis = now - 45 * dayMs, // ~1.5 months ago
                sellerName = "Aco",
                commodityName = "Cengkeh",
                netWeightKg = 20.0,
                pricePerKg = 130_000.0,
                totalPrice = 2_600_000.0
            ),
            pendingSync = false
        )
        val p3 = com.example.data.model.SyncedTransaction(
            transaction = WeighingTransaction(
                id = "p3",
                transactionDateMillis = now - 10 * dayMs,
                sellerName = "Budi",
                commodityName = "Kopra",
                netWeightKg = 50.0,
                pricePerKg = 10_000.0,
                totalPrice = 500_000.0
            ),
            pendingSync = false
        )

        // 1-month window for Cengkeh + Aco -> only p1
        val res1m = HistoricalSummaryCalculator.compute(
            purchases = listOf(p1, p2, p3),
            sales = emptyList(),
            scope = HistoricalTxScope.PURCHASE,
            selectedCommodity = "Cengkeh",
            selectedParty = "Aco",
            preset = HistoricalTimePreset.ONE_MONTH,
            nowMillis = now
        )
        assertEquals(1, res1m.transactionCount)
        assertEquals(10.0, res1m.totalWeightKg, 0.001)
        assertEquals(1_400_000.0, res1m.totalAmount, 0.01)
        assertEquals(140_000.0, res1m.avgPricePerKg, 0.01)

        // 3-month window for Cengkeh + Aco -> p1 + p2
        val res3m = HistoricalSummaryCalculator.compute(
            purchases = listOf(p1, p2, p3),
            sales = emptyList(),
            scope = HistoricalTxScope.PURCHASE,
            selectedCommodity = "Cengkeh",
            selectedParty = "Aco",
            preset = HistoricalTimePreset.THREE_MONTHS,
            nowMillis = now
        )
        assertEquals(2, res3m.transactionCount)
        assertEquals(30.0, res3m.totalWeightKg, 0.001)
        assertEquals(4_000_000.0, res3m.totalAmount, 0.01)
        assertEquals(4_000_000.0 / 30.0, res3m.avgPricePerKg, 0.01)

        // Custom range covering only p2
        val resCustom = HistoricalSummaryCalculator.compute(
            purchases = listOf(p1, p2, p3),
            sales = emptyList(),
            scope = HistoricalTxScope.ALL,
            selectedCommodity = null,
            selectedParty = null,
            preset = HistoricalTimePreset.CUSTOM,
            customStartMillis = now - 50 * dayMs,
            customEndMillis = now - 40 * dayMs,
            nowMillis = now
        )
        assertEquals(1, resCustom.transactionCount)
        assertEquals(20.0, resCustom.totalWeightKg, 0.001)
    }

    @Test
    fun `FifoCalculator computes remaining stock valuation and average cost of selected sold stock`() {
        val t0 = 1_700_000_000_000L
        val purchases = listOf(
            WeighingTransaction(
                id = "b1",
                transactionDateMillis = t0,
                commodityName = "Cengkeh",
                netWeightKg = 10.0,
                pricePerKg = 100_000.0,
                totalPrice = 1_000_000.0
            ),
            WeighingTransaction(
                id = "b2",
                transactionDateMillis = t0 + 1000L,
                commodityName = "Cengkeh",
                netWeightKg = 10.0,
                pricePerKg = 120_000.0,
                totalPrice = 1_200_000.0
            )
        )

        // Selling 15 kg consumes 10 kg @ 100k + 5 kg @ 120k = 1,600,000 -> avg = 106,666.67 / kg
        val result = FifoCalculator.calculateFifoForSale(
            commodityName = "Cengkeh",
            stockSoldKg = 15.0,
            purchases = purchases,
            existingSales = emptyList()
        )
        assertEquals(20.0, result.availableBeforeSaleKg, 0.001)
        assertEquals(2_200_000.0, result.availableBeforeSaleValueRp, 0.01)
        assertEquals(110_000.0, result.availableAverageCostPerKg, 0.01)
        assertEquals(1_600_000.0, result.totalCost, 0.01)
        assertEquals(15.0, result.consumedKg, 0.001)
        assertEquals(1_600_000.0 / 15.0, result.averageSelectedCostPerKg, 0.01)
    }

    @Test
    fun `4-to-8 alphanumeric Admin PIN format and Sheets 100+ tx reminder rules work cleanly`() {
        assertTrue(com.example.util.PinSecurityHelper.isValidNewAdminPinFormat("1234"))
        assertTrue(com.example.util.PinSecurityHelper.isValidNewAdminPinFormat("12345"))
        assertTrue(com.example.util.PinSecurityHelper.isValidNewAdminPinFormat("12ab"))
        assertTrue(com.example.util.PinSecurityHelper.isValidNewAdminPinFormat("Bos2026X"))
        assertFalse(com.example.util.PinSecurityHelper.isValidNewAdminPinFormat("123"))
        assertFalse(com.example.util.PinSecurityHelper.isValidNewAdminPinFormat("123456789"))
        assertFalse(com.example.util.PinSecurityHelper.isValidNewAdminPinFormat("12-ab"))

        // 100 transactions or fewer -> no reminder
        assertFalse(shouldTriggerSheetsSyncReminder(100, isDriveConnected = false, lastSyncMillis = 0L))
        // > 100 transactions & not connected -> remind!
        assertTrue(shouldTriggerSheetsSyncReminder(101, isDriveConnected = false, lastSyncMillis = 0L))
        // > 100 transactions & recently synced -> no reminder
        val now = 1_796_900_000_000L
        assertFalse(shouldTriggerSheetsSyncReminder(150, isDriveConnected = true, lastSyncMillis = now - 3_600_000L, nowMillis = now))
        // > 100 transactions & stale sync (> 7 days) -> remind!
        assertTrue(shouldTriggerSheetsSyncReminder(150, isDriveConnected = true, lastSyncMillis = now - 10L * 86_400_000L, nowMillis = now))
    }
}


