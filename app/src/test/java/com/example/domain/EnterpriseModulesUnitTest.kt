package com.example.domain

import com.example.data.model.BusinessProfile
import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.data.model.CustomerExtraAddress
import com.example.data.model.DebtEntryType
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.DeliveryNote
import com.example.data.model.DeliveryNoteItem
import com.example.data.model.ExpenseEntry
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialAccountType
import com.example.data.model.NonOperationalEntry
import com.example.data.model.NonOperationalFundingSource
import com.example.data.model.NonOperationalType
import com.example.data.model.PaymentAllocation
import com.example.data.model.SalesTransaction
import com.example.data.model.StoreApprovalStatus
import com.example.data.model.StoreProduct
import com.example.data.model.StorePurchase
import com.example.data.model.StorePurchaseItem
import com.example.data.model.StoreSale
import com.example.data.model.StoreSaleItem
import com.example.data.model.StoreStockAdjustment
import com.example.data.model.StoreStockAdjustmentType
import com.example.data.model.SubscriptionStatus
import com.example.data.model.SubscriptionUiState
import com.example.data.model.SyncedSale
import com.example.data.model.SyncedTransaction
import com.example.data.model.TeamOrder
import com.example.data.model.TeamOrderItem
import com.example.data.model.WeighingTransaction
import com.example.util.DefaultStartupView
import com.example.util.PinSecurityHelper
import com.example.util.StoreThermalPrinter
import com.example.voice.ByokGeminiVoiceClient
import com.example.voice.VoiceCommandStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Inet4Address
import java.net.InetAddress

class EnterpriseModulesUnitTest {

    // =========================================================================
    // MODULE 1: SUBSCRIPTION, READ-ONLY GUARD & IMPORT/EXPORT PROTECTION
    // =========================================================================

    @Test
    fun subscriptionUiState_enforcesReadOnlyAndImportExportRules() {
        val trial = SubscriptionUiState(status = SubscriptionStatus.TRIAL, daysRemaining = 45)
        assertTrue(trial.canAdminWrite)
        assertTrue(trial.canExport)
        assertFalse(trial.canImportRestore)

        val active = SubscriptionUiState(status = SubscriptionStatus.ACTIVE, activeProductId = "premium_yearly")
        assertTrue(active.canAdminWrite)
        assertTrue(active.canExport)
        assertTrue(active.canImportRestore)

        val expired = SubscriptionUiState(status = SubscriptionStatus.EXPIRED, daysRemaining = 0)
        assertFalse(expired.canAdminWrite)
        assertTrue(expired.canExport)
        assertFalse(expired.canImportRestore)
    }

    // =========================================================================
    // MODULE 2: NON-OPERATIONAL FINANCE (CAPEX, PRIVE & PERSONAL) + NERACA
    // =========================================================================

    @Test
    fun nonOperationalEntries_affectBalanceSheetWithoutCuttingNetProfit() {
        val now = 1_750_000_000_000L
        val bounds = PeriodBounds(startMillis = now - 86_400_000L, endMillis = now + 86_400_000L, label = "Tes Periode")
        val profile = BusinessProfile(
            initialCashBalance = 50_000_000.0,
            initialBankBalance = 30_000_000.0
        )

        val nonOps = listOf(
            // 1) CAPEX from Bank: Cash/Bank down 10M, Fixed Assets up 10M, Net Profit unchanged (0)
            NonOperationalEntry(
                id = "capex1",
                entryDateMillis = now,
                entryType = NonOperationalType.CAPEX.name,
                title = "Timbangan Digital Gudang",
                assetCategory = "Peralatan",
                fundingSource = NonOperationalFundingSource.BANK.name,
                amount = 10_000_000.0
            ),
            // 2) Prive from Cash: Cash down 5M, Equity down 5M, Net Profit unchanged (0)
            NonOperationalEntry(
                id = "prive1",
                entryDateMillis = now,
                entryType = NonOperationalType.PRIVE.name,
                title = "Tarik Keuntungan Bulanan",
                fundingSource = NonOperationalFundingSource.CASH.name,
                amount = 5_000_000.0
            ),
            // 3) Personal from Personal Wallet: NO impact on business Cash/Bank, Net Profit, or Neraca
            NonOperationalEntry(
                id = "pers_wallet",
                entryDateMillis = now,
                entryType = NonOperationalType.PERSONAL.name,
                title = "Belanja Rumah Pribadi",
                fundingSource = NonOperationalFundingSource.PERSONAL_WALLET.name,
                amount = 2_000_000.0
            ),
            // 4) Personal paid from Business Cash: auto-recorded as Prive (Cash down 1M, Equity down 1M, Net Profit unchanged)
            NonOperationalEntry(
                id = "pers_cash",
                entryDateMillis = now,
                entryType = NonOperationalType.PERSONAL.name,
                title = "Bayar Sekolah Anak",
                fundingSource = NonOperationalFundingSource.CASH.name,
                amount = 1_000_000.0
            )
        )

        val report = GlobalReportCalculator.calculate(
            bounds = bounds,
            profile = profile,
            contacts = emptyList(),
            purchases = emptyList(),
            sales = emptyList(),
            debtEntries = emptyList(),
            expenses = emptyList(),
            nonOperationalEntries = nonOps
        )

        // Operational Net Profit MUST stay 0 (none of CAPEX, Prive, or Personal cuts operational Net Profit)
        assertEquals(0.0, report.incomeStatement.netProfit, 0.01)

        val bs = report.balanceSheet
        // Cash: 50M - 5M (Prive) - 1M (Personal from business cash) = 44M
        assertEquals(44_000_000.0, bs.cashBalance, 0.01)
        // Bank: 30M - 10M (CAPEX) = 20M
        assertEquals(20_000_000.0, bs.bankBalance, 0.01)
        // Fixed Assets CAPEX: +10M
        assertEquals(10_000_000.0, bs.fixedAssetsCapex, 0.01)
        // Personal Wallet tracked separately without touching cash/equity
        assertEquals(2_000_000.0, bs.personalWalletTotalPeriod, 0.01)
        // Total Assets = 44M + 20M + 10M = 74M; Total Liabilities + Equity = 80M - 6M = 74M (Balanced!)
        assertEquals(74_000_000.0, bs.totalAssets, 0.01)
        assertEquals(bs.totalAssets, bs.totalLiabilitiesAndEquity, 0.01)
    }

    // =========================================================================
    // MODULE 3: STORE MULTI-FILTER, CUSTOMER LAST PRICE & UNIFIED DEBT
    // =========================================================================

    @Test
    fun storeFilterEngine_filtersAndSortsProductsAndFindsCustomerLastPrice() {
        val products = listOf(
            StoreProduct(id = "p1", name = "Semen Tiga Roda", unit = "zak", stockQty = 40.0, referenceSellPrice = 65_000.0),
            StoreProduct(id = "p2", name = "Paku 7cm", unit = "kg", stockQty = 0.0, referenceSellPrice = 22_000.0),
            StoreProduct(id = "p3", name = "Besi Beton 10mm", unit = "batang", stockQty = 8.0, referenceSellPrice = 75_000.0)
        )

        val lowStock = StoreFilterEngine.filterAndSortProducts(
            products = products,
            filter = StockFilterState(
                availability = StockAvailabilityFilter.IN_STOCK,
                numericMode = StockNumericFilterMode.LESS_THAN,
                numericThreshold = "10",
                sortOption = StockSortOption.STOCK_ASC
            )
        )
        assertEquals(1, lowStock.size)
        assertEquals("p3", lowStock.first().id)

        val salesHistory = listOf(
            StoreSale(
                id = "s1",
                saleDateMillis = 1000L,
                customerName = "Pak Budi",
                quickCashSale = false,
                items = listOf(StoreSaleItem(productId = "p1", productName = "Semen Tiga Roda", qty = 2.0, unitPrice = 63_000.0))
            ),
            StoreSale(
                id = "s2",
                saleDateMillis = 2000L,
                customerName = "Pak Budi",
                quickCashSale = false,
                items = listOf(StoreSaleItem(productId = "p1", productName = "Semen Tiga Roda", qty = 5.0, unitPrice = 61_500.0))
            ),
            StoreSale(
                id = "s3",
                saleDateMillis = 3000L,
                customerName = "Pak Budi",
                quickCashSale = true, // quick cash must be ignored for registered customer last-price history
                items = listOf(StoreSaleItem(productId = "p1", productName = "Semen Tiga Roda", qty = 1.0, unitPrice = 70_000.0))
            )
        )

        val lastPrice = StoreFilterEngine.findCustomerLastPrice(salesHistory, "pak budi", "p1")
        assertNotNull(lastPrice)
        assertEquals(61_500.0, lastPrice!!, 0.01)
        assertNull(StoreFilterEngine.findCustomerLastPrice(salesHistory, "Pak Budi", "p2"))
    }

    @Test
    fun storeFilterEngine_buildsUnifiedDebtAcrossStoreAndHasilBumi() {
        val contacts = listOf(
            CustomerContact(id = "c1", name = "Pak Budi", contactType = ContactType.BUYER.name),
            CustomerContact(id = "c2", name = "CV Bangunan Jaya", contactType = ContactType.SUPPLIER.name)
        )
        val storeSales = listOf(
            StoreSale(
                id = "ss1",
                saleDateMillis = 5000L,
                customerName = "Pak Budi",
                totalAmount = 1_000_000.0,
                cashReceived = 400_000.0,
                unpaidAmount = 600_000.0,
                approvalStatus = StoreApprovalStatus.APPROVED.name
            )
        )
        val storePurchases = listOf(
            StorePurchase(
                id = "sp1",
                purchaseDateMillis = 6000L,
                supplierName = "CV Bangunan Jaya",
                totalAmount = 2_500_000.0,
                bankPaid = 1_000_000.0,
                unpaidAmount = 1_500_000.0
            )
        )
        val debtEntries = listOf(
            DebtLedgerEntry(
                id = "d1",
                entryDateMillis = 7000L,
                contactName = "Pak Budi",
                contactType = ContactType.BUYER.name,
                entryType = DebtEntryType.RECEIVE_RECEIVABLE.name,
                amount = 200_000.0,
                sourceModule = "TOKO_BARANG"
            )
        )

        val unified = StoreFilterEngine.buildUnifiedDebtList(
            contacts = contacts,
            hasilBumiPurchases = emptyList(),
            hasilBumiSales = emptyList(),
            storeSales = storeSales,
            storePurchases = storePurchases,
            debtEntries = debtEntries,
            filter = UnifiedDebtFilterState(
                moduleFilter = UnifiedDebtModuleFilter.TOKO_BARANG,
                statusFilter = UnifiedDebtStatusFilter.UNPAID,
                sortOption = UnifiedDebtSortOption.AMOUNT_DESC
            )
        )

        assertEquals(2, unified.size)
        // Highest amount first: CV Bangunan Jaya (1.5M payable) then Pak Budi (400k receivable)
        assertEquals("CV Bangunan Jaya", unified[0].contactName)
        assertFalse(unified[0].isReceivable)
        assertEquals(1_500_000.0, unified[0].outstandingAmount, 0.01)

        assertEquals("Pak Budi", unified[1].contactName)
        assertTrue(unified[1].isReceivable)
        assertEquals(400_000.0, unified[1].outstandingAmount, 0.01)
    }

    @Test
    fun customerExtraAddress_encodesAndDecodesCleanly() {
        val addr = CustomerExtraAddress(
            label = "Proyek Jl. Merdeka",
            recipientName = "Mandor Agus",
            address = "Jl. Merdeka No. 12",
            phone = "08123456789"
        )
        val decoded = CustomerExtraAddress.decode(addr.encode())
        assertNotNull(decoded)
        assertEquals(addr, decoded)
    }

    // =========================================================================
    // MODULE 4: CUSTOMER SIMILARITY GUARD & VOICE ACTION LOCKOUT REGISTRY
    // =========================================================================

    @Test
    fun customerSimilarityGuard_flagsSimilarNamesAndAllowsDistinctNames() {
        val existing = listOf(
            CustomerContact(id = "1", name = "Pak Budi", voiceAlias = "Pak Budi"),
            CustomerContact(id = "2", name = "Bu Siti", voiceAlias = "Bu Siti")
        )

        val warning = CustomerSimilarityGuard.checkSimilarity(
            candidateName = "Pak Budy",
            candidateVoiceAlias = "Pak Budy",
            existingContacts = existing
        )
        assertNotNull(warning)
        assertEquals("Pak Budi", warning!!.existingCustomerName)

        val distinct = CustomerSimilarityGuard.checkSimilarity(
            candidateName = "Pak Budi Proyek Selatan",
            candidateVoiceAlias = "Pak Budi Selatan",
            existingContacts = existing
        )
        assertNull(distinct)
    }

    @Test
    fun voiceActionRegistry_excludesLockedActionsFromCalibrationQueue() {
        val totalCount = VoiceActionRegistry.allActions.size
        assertTrue(totalCount >= 12)

        val locked = setOf("nonops_prive", "toko_review_massal")
        val active = VoiceActionRegistry.activeActionsForCalibration(locked)
        assertEquals(totalCount - 2, active.size)
        assertTrue(active.none { it.actionId in locked })
    }

    // =========================================================================
    // MODE TOKO FIFO STOCK LEDGER, MANUFAKTUR, LOSS EXPENSE & VOICE ECERAN
    // =========================================================================

    @Test
    fun storeStockLedgerEngine_computesFifoCostAndWeightedAverageRemainingModal() {
        val t0 = 1_750_000_000_000L
        val prod = StoreProduct(
            id = "p_semen",
            name = "Semen Gresik",
            unit = "zak",
            openingStockQty = 10.0,
            openingUnitCost = 50_000.0,
            openingStockDateMillis = t0,
            referenceBuyPrice = 50_000.0,
            referenceSellPrice = 65_000.0
        )
        // Purchase 10 zak @ 60,000
        val purchase = StorePurchase(
            id = "pur1",
            voucherNumber = "BL-001",
            purchaseDateMillis = t0 + 1_000L,
            supplierName = "CV Makmur",
            totalAmount = 600_000.0,
            items = listOf(
                StorePurchaseItem(
                    productId = "p_semen",
                    productName = "Semen Gresik",
                    unit = "zak",
                    qty = 10.0,
                    buyPrice = 60_000.0,
                    subtotal = 600_000.0
                )
            )
        )
        // Sale 12 zak @ 65,000 -> FIFO consumes 10 @ 50k + 2 @ 60k = 620,000
        // Remaining lots: 8 zak @ 60,000 -> weighted average modal = 60,000, closing value = 480,000
        val sale = StoreSale(
            id = "sale1",
            orderNumber = "TK-001",
            saleDateMillis = t0 + 2_000L,
            customerName = "Pendatang / Tunai",
            totalAmount = 780_000.0,
            cashReceived = 780_000.0,
            approvalStatus = StoreApprovalStatus.APPROVED.name,
            items = listOf(
                StoreSaleItem(
                    productId = "p_semen",
                    productName = "Semen Gresik",
                    unit = "zak",
                    qty = 12.0,
                    unitPrice = 65_000.0,
                    subtotal = 780_000.0
                )
            )
        )

        val summaries = StoreStockLedgerEngine.computeAll(
            products = listOf(prod),
            purchases = listOf(purchase),
            sales = listOf(sale)
        )
        val summary = summaries["p_semen"]
        assertNotNull(summary)
        summary!!
        assertEquals(8.0, summary.closingQty, 0.001)
        assertEquals(60_000.0, summary.weightedAvgUnitCost, 0.01)
        assertEquals(480_000.0, summary.closingInventoryValue, 0.01)

        val saleRow = summary.rows.first { it.txType == StoreLedgerTxType.SALE }
        assertEquals(620_000.0, saleRow.outFifoCost, 0.01)
    }

    @Test
    fun storeStockLedgerEngine_manufactureTransfersFifoCostAndComputesTargetWeightedAverage() {
        val t0 = 1_750_000_000_000L
        val pakuDus = StoreProduct(
            id = "p_dus",
            name = "Paku 7",
            unit = "Dus",
            openingStockQty = 5.0,
            openingUnitCost = 200_000.0, // 5 dus @ 200k
            openingStockDateMillis = t0,
            referenceBuyPrice = 200_000.0
        )
        val pakuKg = StoreProduct(
            id = "p_kg",
            name = "Paku 7 Eceran",
            unit = "Kg",
            openingStockQty = 10.0,
            openingUnitCost = 18_000.0, // existing 10 kg @ 18k = 180k
            openingStockDateMillis = t0,
            referenceBuyPrice = 18_000.0
        )
        // Convert 2 Dus (FIFO cost = 400k) -> 20 Kg (derived unit cost = 20k/kg)
        // Target Paku Kg now has 10 kg @ 18k + 20 kg @ 20k = 30 kg, total 580k -> weighted avg = 19,333.33
        val manufacture = StoreStockAdjustment(
            id = "mfg1",
            voucherNumber = "MFG-001",
            adjustmentDateMillis = t0 + 5_000L,
            adjustmentType = StoreStockAdjustmentType.MANUFACTURE.name,
            sourceProductId = "p_dus",
            sourceProductName = "Paku 7",
            sourceUnit = "Dus",
            sourceQty = 2.0,
            targetProductId = "p_kg",
            targetProductName = "Paku 7 Eceran",
            targetUnit = "Kg",
            targetQty = 20.0,
            reason = "Buka dus untuk jual eceran"
        )

        val summaries = StoreStockLedgerEngine.computeAll(
            products = listOf(pakuDus, pakuKg),
            purchases = emptyList(),
            sales = emptyList(),
            adjustments = listOf(manufacture)
        )
        val dusSum = summaries["p_dus"]!!
        val kgSum = summaries["p_kg"]!!

        assertEquals(3.0, dusSum.closingQty, 0.001)
        assertEquals(600_000.0, dusSum.closingInventoryValue, 0.01)

        assertEquals(30.0, kgSum.closingQty, 0.001)
        assertEquals(580_000.0, kgSum.closingInventoryValue, 0.01)
        assertEquals(580_000.0 / 30.0, kgSum.weightedAvgUnitCost, 0.01)

        // Filtering rows by MANUFACTURE returns the manufacture row
        val mfgOnly = StoreStockLedgerEngine.filterRows(
            rows = kgSum.rows,
            filter = StoreStockHistoryFilter(typeFilter = StoreHistoryTypeFilter.MANUFACTURE)
        )
        assertEquals(1, mfgOnly.size)
        assertEquals(StoreLedgerTxType.MANUFACTURE_IN, mfgOnly.first().txType)
        assertEquals(20_000.0, mfgOnly.first().fifoCostRate, 0.01)
    }

    @Test
    fun stockLossAdjustment_postsNonCashExpenseInLabaRugiAndKeepsNeracaBalanced() {
        val t0 = 1_750_000_000_000L
        val bounds = PeriodBounds(startMillis = t0 - 86_400_000L, endMillis = t0 + 86_400_000L, label = "Tes Loss")
        val profile = BusinessProfile(
            initialCashBalance = 10_000_000.0,
            initialBankBalance = 5_000_000.0
        )
        val prod = StoreProduct(
            id = "p_cat",
            name = "Cat Tembok 5Kg",
            unit = "kaleng",
            openingStockQty = 10.0,
            openingUnitCost = 100_000.0, // Opening inventory = 1,000,000
            openingStockDateMillis = t0 - 1_000L,
            referenceBuyPrice = 100_000.0
        )
        // Report 2 kaleng rusak/hilang -> FIFO loss = 200,000
        val lossAdj = StoreStockAdjustment(
            id = "loss1",
            voucherNumber = "HLG-001",
            adjustmentDateMillis = t0,
            adjustmentType = StoreStockAdjustmentType.STOCK_LOSS.name,
            sourceProductId = "p_cat",
            sourceProductName = "Cat Tembok 5Kg",
            sourceUnit = "kaleng",
            sourceQty = 2.0,
            sourceFifoUnitCost = 100_000.0,
            totalFifoCost = 200_000.0,
            reason = "Kaleng pecah di gudang"
        )
        val nonCashLossExpense = ExpenseEntry(
            id = "exp_loss1",
            expenseDateMillis = t0,
            categoryName = "Kerugian Stok Hilang/Rusak",
            note = "Stok Hilang: Cat Tembok 5Kg (2 kaleng)",
            amount = 200_000.0,
            paymentMethod = "INVENTORY_LOSS",
            nonCashAdjustment = true,
            sourceModule = "TOKO_BARANG",
            linkedAdjustmentId = "loss1"
        )

        val report = GlobalReportCalculator.calculate(
            bounds = bounds,
            profile = profile,
            contacts = emptyList(),
            purchases = emptyList(),
            sales = emptyList(),
            debtEntries = emptyList(),
            expenses = listOf(nonCashLossExpense),
            storeProducts = listOf(prod),
            storeStockAdjustments = listOf(lossAdj)
        )

        // Laba Rugi: operational expense includes 200,000 non-cash loss -> Net Profit = -200,000
        assertEquals(200_000.0, report.incomeStatement.totalExpenses, 0.01)
        assertEquals(200_000.0, report.incomeStatement.nonCashInventoryLossExpenses, 0.01)
        assertEquals(-200_000.0, report.incomeStatement.netProfit, 0.01)

        // Neraca: Cash & Bank UNTOUCHED (non-cash loss), store inventory drops to 800,000, Neraca stays balanced
        val bs = report.balanceSheet
        assertEquals(10_000_000.0, bs.cashBalance, 0.01)
        assertEquals(5_000_000.0, bs.bankBalance, 0.01)
        assertEquals(800_000.0, bs.storeInventoryValue, 0.01)
        assertEquals(15_800_000.0, bs.totalAssets, 0.01)
        assertEquals(bs.totalAssets, bs.totalLiabilitiesAndEquity, 0.01)
    }

    @Test
    fun storeStockLedgerEngine_filterRowsMatchesDatePartyAndType() {
        val rows = listOf(
            StoreStockLedgerRow(
                rowId = "r1", dateMillis = 1000L, txType = StoreLedgerTxType.PURCHASE,
                particulars = "CV Sumber Jaya", voucherNo = "BL-001", referenceId = "p1",
                productId = "prod1", unit = "kg", rate = 10_000.0, fifoCostRate = 10_000.0,
                inQty = 10.0, inValue = 100_000.0, outQty = 0.0, outValue = 0.0,
                outFifoCost = 0.0, closingQty = 10.0, closingAvgCost = 10_000.0
            ),
            StoreStockLedgerRow(
                rowId = "r2", dateMillis = 2000L, txType = StoreLedgerTxType.SALE,
                particulars = "Pak Andi", voucherNo = "TK-001", referenceId = "s1",
                productId = "prod1", unit = "kg", rate = 15_000.0, fifoCostRate = 10_000.0,
                inQty = 0.0, inValue = 0.0, outQty = 4.0, outValue = 60_000.0,
                outFifoCost = 40_000.0, closingQty = 6.0, closingAvgCost = 10_000.0
            ),
            StoreStockLedgerRow(
                rowId = "r3", dateMillis = 3000L, txType = StoreLedgerTxType.STOCK_LOSS,
                particulars = "Basah hujan", voucherNo = "HLG-001", referenceId = "l1",
                productId = "prod1", unit = "kg", rate = 10_000.0, fifoCostRate = 10_000.0,
                inQty = 0.0, inValue = 0.0, outQty = 1.0, outValue = 10_000.0,
                outFifoCost = 10_000.0, closingQty = 5.0, closingAvgCost = 10_000.0
            )
        )

        val filtered = StoreStockLedgerEngine.filterRows(
            rows = rows,
            filter = StoreStockHistoryFilter(
                startDateMillis = 1500L,
                endDateMillis = 2500L,
                partyQuery = "andi",
                typeFilter = StoreHistoryTypeFilter.SALE
            )
        )
        assertEquals(1, filtered.size)
        assertEquals("r2", filtered.first().rowId)
    }

    @Test
    fun byokGeminiVoiceClient_parsesNotaEceranCommandLocally() {
        val parsed = ByokGeminiVoiceClient.tryParseNotaEceranLocally(
            transcript = "Beli Cengkeh 15 kilo 145000 tunai print",
            knownCustomers = listOf("Pak Rahman", "Bu Siti")
        )
        assertNotNull(parsed)
        parsed!!
        assertEquals("hb_nota_eceran", parsed.actionId)
        assertEquals(VoiceCommandStage.COMMIT_AND_PRINT, parsed.stage)
        assertEquals("CASH", parsed.paymentMethod)
        assertEquals(1, parsed.items.size)
        assertEquals("Cengkeh", parsed.items.first().productName)
        assertEquals(15.0, parsed.items.first().qty, 0.001)
        assertEquals(145_000.0, parsed.items.first().unitPriceOverride ?: 0.0, 0.01)

        // Ensure "beli stok" is NOT hijacked as Nota Eceran
        val storePurchase = ByokGeminiVoiceClient.tryParseNotaEceranLocally(
            transcript = "Beli stok paku 10 kilo 20000 tunai"
        )
        assertNull(storePurchase)
    }

    // =========================================================================
    // MULTI-ACCOUNT PAYMENTS, KASIR ROUNDING, ALPHANUMERIC PIN, SJ DEDUCTION & GEMINI AUTO-DISCOVERY
    // =========================================================================

    @Test
    fun paymentAllocationHelper_enforcesInvoiceCapAndUpdatesAccountBalances() {
        val drafts = listOf(
            PaymentAllocationDraft("r1", "cash1", "Kas Toko", FinancialAccountType.CASH, "400000"),
            PaymentAllocationDraft("r2", "bank_bri", "BRI", FinancialAccountType.BANK, "350000"),
            PaymentAllocationDraft("r3", "bank_bca", "BCA", FinancialAccountType.BANK, "250000")
        )
        val okSummary = PaymentAllocationHelper.summarize(drafts, targetInvoiceAmount = 1_200_000.0)
        assertFalse(okSummary.isOverpaid)
        assertEquals(400_000.0, okSummary.cashTotal, 0.01)
        assertEquals(600_000.0, okSummary.bankTotal, 0.01)
        assertEquals(200_000.0, okSummary.remainingUnpaid, 0.01)
        assertEquals(3, okSummary.allocations.size)

        val overSummary = PaymentAllocationHelper.summarize(drafts, targetInvoiceAmount = 900_000.0)
        assertTrue(overSummary.isOverpaid)
        assertEquals(100_000.0, overSummary.overpaidAmount, 0.01)

        // Verify AccountBalanceCalculator credits each individual account accurately
        val accounts = listOf(
            FinancialAccount(id = "cash1", name = "Kas Toko", accountType = FinancialAccountType.CASH.name, initialBalance = 1_000_000.0),
            FinancialAccount(id = "bank_bri", name = "BRI", accountType = FinancialAccountType.BANK.name, initialBalance = 2_000_000.0),
            FinancialAccount(id = "bank_bca", name = "BCA", accountType = FinancialAccountType.BANK.name, initialBalance = 3_000_000.0)
        )
        val sale = StoreSale(
            id = "s_multi",
            saleDateMillis = 1_750_000_000_000L,
            orderNumber = "TK-09",
            customerName = "Pak Andi",
            totalAmount = 1_200_000.0,
            cashReceived = 400_000.0,
            bankReceived = 600_000.0,
            unpaidAmount = 200_000.0,
            approvalStatus = StoreApprovalStatus.APPROVED.name,
            paymentAllocations = okSummary.allocations
        )
        val snapshot = AccountBalanceCalculator.computeAccountBalances(
            storedAccounts = accounts,
            profile = BusinessProfile(),
            purchases = emptyList(),
            sales = emptyList(),
            expenses = emptyList(),
            debtEntries = emptyList(),
            cashJournals = emptyList(),
            storeSales = listOf(sale)
        )
        val byId = snapshot.allAccountSummaries.associateBy { it.account.id }
        assertEquals(1_400_000.0, byId["cash1"]!!.currentBalance, 0.01)
        assertEquals(2_350_000.0, byId["bank_bri"]!!.currentBalance, 0.01)
        assertEquals(3_250_000.0, byId["bank_bca"]!!.currentBalance, 0.01)
    }

    @Test
    fun kasirThousandRounding_computesDownUpAndSignedAdjustment() {
        val (downTotal, downAdj) = PaymentAllocationHelper.applyKasirThousandRounding(10_450.0, ThousandRoundingMode.DOWN)
        assertEquals(10_000.0, downTotal, 0.01)
        assertEquals(-450.0, downAdj, 0.01)

        val (upTotal, upAdj) = PaymentAllocationHelper.applyKasirThousandRounding(10_450.0, ThousandRoundingMode.UP)
        assertEquals(11_000.0, upTotal, 0.01)
        assertEquals(550.0, upAdj, 0.01)

        val (noneTotal, noneAdj) = PaymentAllocationHelper.applyKasirThousandRounding(10_450.0, ThousandRoundingMode.NONE)
        assertEquals(10_450.0, noneTotal, 0.01)
        assertEquals(0.0, noneAdj, 0.01)
    }

    @Test
    fun pinSecurityHelper_supports4To8AlphanumericAndLegacyDigits() {
        assertTrue(PinSecurityHelper.isValidPinFormat("1234"))
        assertTrue(PinSecurityHelper.isValidPinFormat("Ab12"))
        assertTrue(PinSecurityHelper.isValidPinFormat("Bos2026X"))
        assertFalse(PinSecurityHelper.isValidPinFormat("A12"))
        assertFalse(PinSecurityHelper.isValidPinFormat("123456789"))
        assertFalse(PinSecurityHelper.isValidPinFormat("ab-12"))

        assertEquals("Ab12Cd89", PinSecurityHelper.sanitizePinInput("Ab 12!Cd8900"))

        val salt = PinSecurityHelper.generateSaltHex()
        val hash = PinSecurityHelper.hashPin("Gudang7A", salt)
        assertTrue(PinSecurityHelper.verifyPin("Gudang7A", salt, hash))
        assertFalse(PinSecurityHelper.verifyPin("gudang7a", salt, hash)) // case-sensitive
    }

    @Test
    fun deliveryNoteDeductionHelper_deductsForwardedStaffAndPriorDeliveryQtyImmediately() {
        val sale = StoreSale(
            id = "sale_100",
            orderNumber = "TK-100",
            customerName = "Pak Joko",
            items = listOf(
                StoreSaleItem(productId = "p1", productName = "Semen 50kg", unit = "zak", qty = 10.0, unitPrice = 65_000.0),
                StoreSaleItem(productId = "p2", productName = "Paku 7", unit = "kg", qty = 5.0, unitPrice = 20_000.0)
            )
        )
        val existingDn = DeliveryNote(
            id = "dn1",
            deliveryNumber = "SJ-001",
            saleId = "sale_100",
            printCount = 2,
            items = listOf(
                DeliveryNoteItem(productId = "p1", productName = "Semen 50kg", unit = "zak", orderedQty = 10.0, deliveredQty = 3.0)
            )
        )
        val forwardedOrder = TeamOrder(
            id = "ord1",
            orderNumber = "TK-100",
            sourceSaleId = "sale_100",
            items = listOf(
                TeamOrderItem(id = "i1", name = "Semen 50kg", qtyText = "4 zak", productId = "p1", qtyNumeric = 4.0, unit = "zak", checked = true),
                TeamOrderItem(id = "i2", name = "Paku 7", qtyText = "5 kg", productId = "p2", qtyNumeric = 5.0, unit = "kg", checked = false)
            )
        )

        val summary = DeliveryNoteDeductionHelper.summarizeForSale(
            sale = sale,
            allDeliveryNotes = listOf(existingDn),
            allTeamOrders = listOf(forwardedOrder)
        )
        assertEquals(2, summary.totalPrintCount)
        assertEquals("SJ Dicetak 2x", summary.deliveryStatusBadge)
        assertTrue(summary.hasForwardedStaffOrders)

        val semen = summary.itemBreakdowns[0]
        assertEquals(3.0, semen.alreadyDeliveredQty, 0.001)
        assertEquals(4.0, semen.forwardedToStaffQty, 0.001)
        assertEquals(3.0, semen.remainingForDeliveryQty, 0.001) // 10 - 3 - 4 = 3 remaining

        val paku = summary.itemBreakdowns[1]
        assertEquals(0.0, paku.remainingForDeliveryQty, 0.001) // 5 - 5 = 0 remaining
        assertTrue(summary.buildForwardReminderText().contains("Semen 50kg"))
    }

    @Test
    fun byokGeminiVoiceClient_autoDiscoversAndPrioritizesFastFlashModels() {
        val sampleModelsJson = """
            {
              "models": [
                { "name": "models/text-embedding-004", "supportedGenerationMethods": ["embedContent"] },
                { "name": "models/imagen-3.0-generate-002", "supportedGenerationMethods": ["generateContent"] },
                { "name": "models/veo-2.0-generate-001", "supportedGenerationMethods": ["generateContent"] },
                { "name": "models/gemini-2.5-flash-preview-tts", "supportedGenerationMethods": ["generateContent"] },
                { "name": "models/gemini-1.5-pro", "supportedGenerationMethods": ["generateContent"] },
                { "name": "models/gemini-2.0-flash", "supportedGenerationMethods": ["generateContent"] },
                { "name": "models/gemini-2.5-flash", "supportedGenerationMethods": ["generateContent"] },
                { "name": "models/gemini-2.5-flash-lite", "supportedGenerationMethods": ["generateContent"] },
                { "name": "models/gemini-2.5-pro", "supportedGenerationMethods": ["generateContent"] }
              ]
            }
        """.trimIndent()

        val eligible = ByokGeminiVoiceClient.parseEligibleModelsJson(sampleModelsJson)
        assertFalse(eligible.any { it.contains("embedding") || it.contains("imagen") || it.contains("veo") || it.contains("tts") })
        assertTrue(eligible.contains("gemini-2.5-flash"))
        assertTrue(eligible.contains("gemini-2.5-pro"))

        val best = ByokGeminiVoiceClient.selectBestModel(eligible)
        assertEquals("gemini-2.5-flash-lite", best)

        // Fallback when no flash model exists -> picks highest gemini model
        val proOnly = ByokGeminiVoiceClient.selectBestModel(listOf("gemini-1.5-pro", "gemini-2.5-pro"))
        assertEquals("gemini-2.5-pro", proOnly)
    }

    @Test
    fun byokGeminiVoiceClient_acceptsAqAndAizaKeysUsesHeaderAndIpv4OkHttp45s() {
        val aqKey = "  AQ.Ab8RN6TestSampleKeyValue1234567890  "
        val legacyKey = "AIzaSyTestSampleKeyValue1234567890"

        // 1. Accepts both AQ. and AIza formats without prefix restriction
        assertTrue(ByokGeminiVoiceClient.isAcceptableApiKeyFormat(aqKey))
        assertTrue(ByokGeminiVoiceClient.isAcceptableApiKeyFormat(legacyKey))
        assertFalse(ByokGeminiVoiceClient.isAcceptableApiKeyFormat(""))
        assertFalse(ByokGeminiVoiceClient.isAcceptableApiKeyFormat("short"))
        assertFalse(ByokGeminiVoiceClient.isAcceptableApiKeyFormat("AQ.has internal space"))

        // 2. Sends API key strictly via x-goog-api-key header, NEVER ?key= query param
        val modelsUrl = ByokGeminiVoiceClient.buildModelsUrl()
        assertEquals("https://generativelanguage.googleapis.com/v1beta/models", modelsUrl)
        assertFalse(modelsUrl.contains("?key="))

        val genUrl = ByokGeminiVoiceClient.buildGenerateContentUrl("models/gemini-2.5-flash")
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent",
            genUrl
        )
        assertFalse(genUrl.contains("?key="))

        val getReq = ByokGeminiVoiceClient.buildGetRequest(modelsUrl, aqKey)
        assertEquals(aqKey.trim(), getReq.header(ByokGeminiVoiceClient.API_KEY_HEADER))
        assertNull(getReq.url.queryParameter("key"))

        val postReq = ByokGeminiVoiceClient.buildPostRequest(genUrl, aqKey, """{"contents":[]}""")
        assertEquals(aqKey.trim(), postReq.header(ByokGeminiVoiceClient.API_KEY_HEADER))
        assertNull(postReq.url.queryParameter("key"))

        // 3. OkHttp timeouts configured to 45s & DNS prioritizes IPv4 before IPv6
        val client = ByokGeminiVoiceClient.httpClient
        assertEquals(45_000, client.connectTimeoutMillis)
        assertEquals(45_000, client.readTimeoutMillis)
        assertEquals(45_000, client.writeTimeoutMillis)

        val ipv6 = InetAddress.getByName("2404:6800:4003:c04::5f")
        val ipv4 = InetAddress.getByName("142.250.199.10")
        val sorted = ByokGeminiVoiceClient.prioritizeIpv4Addresses(listOf(ipv6, ipv4))
        assertEquals(2, sorted.size)
        assertTrue(sorted[0] is Inet4Address)
        assertEquals(ipv4, sorted[0])
        assertEquals(ipv6, sorted[1])
    }

    @Test
    fun unifiedCustomerHistoryBuilder_mergesHasilBumiAndPosChronologicallyAndComputesCombinedBalance() {
        val hbPurchase = WeighingTransaction(
            id = "hb_p1",
            sellerName = "Budi Santoso",
            totalPrice = 200_000.0,
            cashPaid = 150_000.0,
            unpaidAmount = 50_000.0,
            transactionDateMillis = 1_000L
        )
        val hbSale = SalesTransaction(
            id = "hb_s1",
            buyerName = "budi santoso",
            totalRevenue = 500_000.0,
            cashReceived = 300_000.0,
            unpaidAmount = 200_000.0,
            saleDateMillis = 3_000L
        )
        val posSale = StoreSale(
            id = "pos_s1",
            orderNumber = "POS-001",
            customerName = "Budi Santoso",
            totalAmount = 120_000.0,
            cashReceived = 20_000.0,
            unpaidAmount = 100_000.0,
            approvalStatus = StoreApprovalStatus.APPROVED.name,
            quickCashSale = false,
            saleDateMillis = 4_000L
        )
        val posPurchase = StorePurchase(
            id = "pos_p1",
            supplierName = "Budi Santoso",
            totalAmount = 80_000.0,
            cashPaid = 50_000.0,
            unpaidAmount = 30_000.0,
            purchaseDateMillis = 2_000L
        )
        val debt = DebtLedgerEntry(
            id = "d1",
            contactName = "Budi Santoso",
            entryType = DebtEntryType.RECEIVE_RECEIVABLE.name,
            amount = 40_000.0,
            sourceModule = "TOKO_BARANG",
            entryDateMillis = 5_000L
        )

        val entries = UnifiedCustomerHistoryBuilder.buildUnifiedHistory(
            partyName = "Budi Santoso",
            hasilBumiPurchases = listOf(SyncedTransaction(hbPurchase, pendingSync = false)),
            hasilBumiSales = listOf(SyncedSale(hbSale, pendingSync = false)),
            storeSales = listOf(posSale),
            storePurchases = listOf(posPurchase),
            debtEntries = listOf(debt)
        )

        assertEquals(5, entries.size)
        // Sorted newest-first: 5000 (debt), 4000 (posSale), 3000 (hbSale), 2000 (posPurchase), 1000 (hbPurchase)
        assertEquals(5_000L, entries[0].timestampMillis)
        assertEquals(4_000L, entries[1].timestampMillis)
        assertEquals(3_000L, entries[2].timestampMillis)
        assertEquals(2_000L, entries[3].timestampMillis)
        assertEquals(1_000L, entries[4].timestampMillis)

        assertEquals(2, UnifiedCustomerHistoryBuilder.filterHistory(entries, UnifiedHistoryFilter.HASIL_BUMI).size)
        assertEquals(2, UnifiedCustomerHistoryBuilder.filterHistory(entries, UnifiedHistoryFilter.TOKO_POS).size)
        assertEquals(1, UnifiedCustomerHistoryBuilder.filterHistory(entries, UnifiedHistoryFilter.FINANCE).size)

        val balance = UnifiedCustomerHistoryBuilder.computeCombinedBalance(
            partyName = "Budi Santoso",
            contactType = null,
            contacts = listOf(CustomerContact(id = "c1", name = "Budi Santoso", contactType = ContactType.SUPPLIER.name)),
            hasilBumiPurchases = listOf(hbPurchase),
            hasilBumiSales = listOf(hbSale),
            storeSales = listOf(posSale),
            storePurchases = listOf(posPurchase),
            debtEntries = listOf(debt)
        )
        // Hasil Bumi: +200k unpaid sale - 50k unpaid purchase = +150k
        // Store POS: +100k unpaid sale - 30k unpaid purchase - 40k receive_receivable = +30k
        // Combined = +180k
        assertEquals(150_000.0, balance.hasilBumiNet, 0.01)
        assertEquals(30_000.0, balance.storeNet, 0.01)
        assertEquals(180_000.0, balance.totalNet, 0.01)
    }

    @Test
    fun storeThermalPrinter_appendsCustomNoteAndFiveAutoCutterFeedLines() {
        val profile = BusinessProfile(
            businessName = "Toko Makmur",
            businessAddress = "Jl. Merdeka No. 10",
            businessPhone = "08123456789"
        )
        val sale = StoreSale(
            id = "s1",
            orderNumber = "INV-2026-01",
            customerName = "Pak Ahmad",
            items = listOf(
                StoreSaleItem(productName = "Beras 25kg", qty = 2.0, unit = "Sak", unitPrice = 300_000.0, subtotal = 600_000.0)
            ),
            totalAmount = 600_000.0,
            cashReceived = 600_000.0,
            unpaidAmount = 0.0,
            note = "Kirim pagi"
        )
        assertEquals(28, com.example.util.ThermalPaperWidth.MM_58.charsPerLine)
        assertEquals(36, com.example.util.ThermalPaperWidth.MM_80.charsPerLine)

        val invoiceLines = StoreThermalPrinter.buildStoreSaleTextLines(
            sale = sale,
            profile = profile,
            widthChars = com.example.util.ThermalPaperWidth.MM_58.charsPerLine,
            customExtraNote = "Titip di pos satpam"
        )
        assertTrue(invoiceLines.any { it.contains("Kirim pagi") })
        assertTrue(invoiceLines.any { it.contains("Titip di pos satpam") })
        assertTrue(invoiceLines.any { it.contains("Beras 25kg") })
        assertTrue(invoiceLines.any { it.contains(Formatters.formatRupiah(600_000.0)) })
        assertEquals(5, StoreThermalPrinter.AUTO_CUTTER_FEED_LINES)
        assertTrue(invoiceLines.takeLast(5).all { it.isEmpty() })

        val shareInvoiceLines = StoreThermalPrinter.buildStoreSaleTextLines(
            sale = sale,
            profile = profile,
            widthChars = com.example.util.ThermalPaperWidth.MM_58.charsPerLine,
            customExtraNote = "Titip di pos satpam",
            includeAutoCutterFeed = false
        )
        assertTrue(shareInvoiceLines.last().isNotEmpty())

        val dn = DeliveryNote(
            id = "dn1",
            deliveryNumber = "SJ-2026-01",
            customerName = "Pak Ahmad",
            destinationAddress = "Gudang Utara",
            items = listOf(
                DeliveryNoteItem(productName = "Beras 25kg", orderedQty = 2.0, deliveredQty = 2.0, unit = "Sak")
            ),
            note = "Jangan dibanting"
        )
        val dnLines = StoreThermalPrinter.buildDeliveryNoteTextLines(
            note = dn,
            profile = profile,
            widthChars = com.example.util.ThermalPaperWidth.MM_58.charsPerLine,
            customExtraNote = "Hubungi Pak RT"
        )
        assertTrue(dnLines.any { it.contains("Jangan dibanting") })
        assertTrue(dnLines.any { it.contains("Hubungi Pak RT") })
        assertFalse(dnLines.any { it.contains("Rp", ignoreCase = true) })
        assertFalse(dnLines.any { it.contains("Pengirim", ignoreCase = true) || it.contains("Supir", ignoreCase = true) })
        val sigLine = dnLines.firstOrNull { it.trim() == "Penerima Barang" }
        assertTrue(sigLine != null && sigLine.startsWith(" "))
        assertTrue(dnLines.takeLast(5).all { it.isEmpty() })

        val shareDnLines = StoreThermalPrinter.buildDeliveryNoteTextLines(
            note = dn,
            profile = profile,
            widthChars = com.example.util.ThermalPaperWidth.MM_58.charsPerLine,
            customExtraNote = "Hubungi Pak RT",
            includeAutoCutterFeed = false
        )
        assertTrue(shareDnLines.last().isNotEmpty())
    }

    @Test
    fun defaultStartupView_parsesAllThreeOptionsWithSafeFallback() {
        assertEquals(DefaultStartupView.HASIL_BUMI, DefaultStartupView.fromKey("hasil_bumi"))
        assertEquals(DefaultStartupView.TOKO, DefaultStartupView.fromKey("toko"))
        assertEquals(DefaultStartupView.DUAL_VIEW_TABLET, DefaultStartupView.fromKey("dual_view_tablet"))
        assertEquals(DefaultStartupView.DUAL_VIEW_TABLET, DefaultStartupView.fromKey(null))
        assertEquals(DefaultStartupView.DUAL_VIEW_TABLET, DefaultStartupView.fromKey("unknown_key"))
    }

    @Test
    fun compactZeroQtyEdit_overwritesDefaultZeroAndPreservesDecimalAndMultiDigit() {
        // Typing a digit when previous value is "0" replaces "0" directly
        assertEquals("5", com.example.ui.screens.store.applyCompactZeroQtyEdit("0", "05"))
        // Also works if cursor was before "0"
        assertEquals("5", com.example.ui.screens.store.applyCompactZeroQtyEdit("0", "50"))
        // Typing another zero stays "0"
        assertEquals("0", com.example.ui.screens.store.applyCompactZeroQtyEdit("0", "00"))
        // Decimal inputs from "0" become "0."
        assertEquals("0.", com.example.ui.screens.store.applyCompactZeroQtyEdit("0", "0."))
        assertEquals("0.", com.example.ui.screens.store.applyCompactZeroQtyEdit("0", "0,"))
        assertEquals("0.", com.example.ui.screens.store.applyCompactZeroQtyEdit("0", ".0"))
        // Backspace clears cleanly
        assertEquals("", com.example.ui.screens.store.applyCompactZeroQtyEdit("0", ""))
        // Normal multi-digit entry is preserved
        assertEquals("50", com.example.ui.screens.store.applyCompactZeroQtyEdit("5", "50"))
        assertEquals("12.5", com.example.ui.screens.store.applyCompactZeroQtyEdit("12.", "12.5"))
        // Duplicate decimal separator is ignored
        assertEquals("1.2", com.example.ui.screens.store.applyCompactZeroQtyEdit("1.2", "1.2."))
    }

    @Test
    fun crossNoteOffsetEngine_buildsBidirectionalPayableAndReceivablePlanAcrossHasilBumiAndStore() {
        val hbPurchase = WeighingTransaction(
            id = "tx_cengkeh",
            sellerName = "Pak Hasan",
            commodityName = "Cengkeh",
            netWeightKg = 50.0,
            pricePerKg = 100_000.0,
            totalPrice = 5_000_000.0,
            unpaidAmount = 5_000_000.0,
            transactionDateMillis = 1_000L
        )
        val storeSale = StoreSale(
            id = "sale_semen",
            orderNumber = "TK-055",
            customerName = "Pak Hasan",
            totalAmount = 700_000.0,
            unpaidAmount = 700_000.0,
            approvalStatus = StoreApprovalStatus.APPROVED.name,
            saleDateMillis = 2_000L
        )

        val payables = CrossNoteOffsetEngine.buildPayableCandidates(
            partyName = "Pak Hasan",
            hasilBumiPurchases = listOf(hbPurchase),
            storePurchases = emptyList()
        )
        val receivables = CrossNoteOffsetEngine.buildReceivableCandidates(
            partyName = "Pak Hasan",
            hasilBumiSales = emptyList(),
            storeSales = listOf(storeSale)
        )
        assertEquals(1, payables.size)
        assertEquals(1, receivables.size)

        val plan = CrossNoteOffsetEngine.createPlan(
            payable = payables.first(),
            receivable = receivables.first(),
            requestedAmount = 500_000.0,
            dateMillis = 3_000L,
            note = "Potong sebagian belanja semen"
        ).getOrThrow()

        assertEquals(500_000.0, plan.amount, 0.01)
        assertEquals(4_500_000.0, plan.payableNextUnpaid, 0.01)
        assertEquals(200_000.0, plan.receivableNextUnpaid, 0.01)
        assertEquals("sale_semen", plan.payableNextOffsets.last().counterpartNoteId)
        assertEquals("tx_cengkeh", plan.receivableNextOffsets.last().counterpartNoteId)
    }

    @Test
    fun commodityStockHistoryEngine_tracksChronologicalFifoStockAndAccumulatedVariance() {
        val t0 = 1_750_000_000_000L
        val p1 = WeighingTransaction(
            id = "p1",
            sellerName = "Pak Tani",
            commodityName = "Cengkeh",
            netWeightKg = 100.0,
            pricePerKg = 100_000.0,
            totalPrice = 10_000_000.0,
            transactionDateMillis = t0
        )
        val s1 = SalesTransaction(
            id = "s1",
            buyerName = "Bos Kota",
            commodityName = "Cengkeh",
            stockSoldKg = 60.0,
            actualSoldKg = 58.0,
            varianceKg = -2.0,
            sellPricePerKg = 120_000.0,
            totalRevenue = 6_960_000.0,
            fifoCostTotal = 6_000_000.0,
            profitAmount = 960_000.0,
            saleDateMillis = t0 + 10_000L
        )
        val history = CommodityStockHistoryEngine.buildLedger(
            commodityName = "Cengkeh",
            purchases = listOf(p1),
            sales = listOf(s1)
        )
        assertEquals(2, history.rows.size)
        assertEquals(40.0, history.closingStockKg, 0.001)
        assertEquals(-2.0, history.totalVarianceKg, 0.001)

        val salesOnly = CommodityStockHistoryEngine.filterRows(
            rows = history.rows,
            typeFilter = CommodityHistoryTypeFilter.SALE
        )
        assertEquals(1, salesOnly.size)
        assertEquals("Bos Kota", salesOnly.first().partyName)
    }

    @Test
    fun storeStockLedgerEngine_computesPendingDeferredDeliveryAndPhysicalWarehouseStockWithoutAlteringFifo() {
        val t0 = 1_750_000_000_000L
        val prod = StoreProduct(
            id = "p_semen",
            name = "Semen Tonasa",
            unit = "zak",
            openingStockQty = 50.0,
            openingUnitCost = 60_000.0,
            openingStockDateMillis = t0,
            referenceBuyPrice = 60_000.0
        )
        // Sold 20 zak as Tunda Antar (D/O): FIFO accounting stock immediately drops to 30 zak
        val doSale = StoreSale(
            id = "s_do1",
            orderNumber = "TK-DO1",
            saleDateMillis = t0 + 1_000L,
            customerName = "Pak Hasan",
            totalAmount = 1_400_000.0,
            cashReceived = 1_400_000.0,
            approvalStatus = StoreApprovalStatus.APPROVED.name,
            deferredDelivery = true,
            items = listOf(
                StoreSaleItem(
                    productId = "p_semen",
                    productName = "Semen Tonasa",
                    unit = "zak",
                    qty = 20.0,
                    unitPrice = 70_000.0,
                    subtotal = 1_400_000.0
                )
            )
        )
        // Partial Nota Antaran D/O delivers 8 zak -> 12 zak still physically in warehouse!
        val partialDn = DeliveryNote(
            id = "dn_do1",
            deliveryNumber = "DO-001",
            saleId = "s_do1",
            deliveryDateMillis = t0 + 2_000L,
            customerName = "Pak Hasan",
            partialDelivery = true,
            deferredDeliveryOrder = true,
            items = listOf(
                DeliveryNoteItem(
                    productId = "p_semen",
                    productName = "Semen Tonasa",
                    unit = "zak",
                    orderedQty = 20.0,
                    deliveredQty = 8.0
                )
            )
        )

        val summary = StoreStockLedgerEngine.computeAll(
            products = listOf(prod),
            purchases = emptyList(),
            sales = listOf(doSale),
            deliveryNotes = listOf(partialDn)
        )["p_semen"]!!

        // Accounting FIFO stock = 30 zak (50 - 20), Pending D/O = 12 zak (20 - 8), Physical warehouse = 42 zak!
        assertEquals(30.0, summary.closingQty, 0.001)
        assertEquals(12.0, summary.pendingDeferredDeliveryQty, 0.001)
        assertEquals(42.0, summary.physicalStockQty, 0.001)
        assertEquals(30.0 * 60_000.0, summary.closingInventoryValue, 0.01)
    }

    @Test
    fun storeThermalPrinter_printsPotongNotaAndNotaAntaranDoHeaders() {
        val profile = BusinessProfile(businessName = "Toko Bangunan Jaya")
        val sale = StoreSale(
            id = "s_do_off",
            orderNumber = "TK-DO99",
            customerName = "Pak Hasan",
            items = listOf(
                StoreSaleItem(productName = "Semen Tonasa", qty = 10.0, unit = "zak", unitPrice = 70_000.0, subtotal = 700_000.0)
            ),
            totalAmount = 700_000.0,
            unpaidAmount = 0.0,
            deferredDelivery = true,
            noteOffsets = listOf(
                com.example.data.model.NoteOffsetRecord(
                    offsetId = "off1",
                    amount = 700_000.0,
                    counterpartModule = "HASIL_BUMI",
                    counterpartType = "HASIL_BUMI_PURCHASE",
                    counterpartNoteId = "tx_cengkeh",
                    counterpartLabel = "Nota Cengkeh (HB-CENGKEH)"
                )
            )
        )
        val saleLines = StoreThermalPrinter.buildStoreSaleTextLines(sale, profile, 36)
        assertTrue(saleLines.any { it.contains("TUNDA ANTAR / D/O") })
        assertTrue(saleLines.any { it.contains("Potong Nota") })
        assertTrue(saleLines.any { it.contains("HB-CENGKEH") })

        val dn = DeliveryNote(
            id = "dn_do99",
            deliveryNumber = "DO-99",
            customerName = "Pak Hasan",
            destinationAddress = "Desa Barat",
            partialDelivery = true,
            deferredDeliveryOrder = true,
            items = listOf(DeliveryNoteItem(productName = "Semen Tonasa", orderedQty = 10.0, deliveredQty = 4.0, unit = "zak"))
        )
        val dnLines = StoreThermalPrinter.buildDeliveryNoteTextLines(dn, profile, 36)
        assertTrue(dnLines.any { it.contains("NOTA ANTARAN D/O") })
        assertTrue(dnLines.any { it.contains("PENGIRIMAN PARSIAL") })
    }

    @Test
    fun customerContact_separatesHasilBumiAndStoreCategoriesWithLegacyHistoryFallback() {
        // Explicit Mode Toko tag overrides Hasil Bumi tag and Toko history
        val explicitDual = CustomerContact(
            id = "c_dual",
            name = "Pak Rahmat",
            contactType = ContactType.SUPPLIER.name,
            storeContactType = ContactType.BUYER.name
        )
        assertEquals(ContactType.SUPPLIER, explicitDual.resolvedContactType())
        assertEquals(ContactType.BUYER, explicitDual.explicitStoreContactType())
        assertEquals(
            ContactType.BUYER,
            explicitDual.resolvedStoreContactType(latestStoreSaleMillis = null, latestStorePurchaseMillis = 9_999L)
        )

        // Legacy contact (storeContactType == "") follows Mode Toko history when present
        val legacySupplier = CustomerContact(
            id = "c_leg1",
            name = "Pak Tani",
            contactType = ContactType.SUPPLIER.name,
            storeContactType = ""
        )
        assertNull(legacySupplier.explicitStoreContactType())
        assertEquals(
            ContactType.BUYER,
            legacySupplier.resolvedStoreContactType(latestStoreSaleMillis = 5_000L, latestStorePurchaseMillis = null)
        )
        assertEquals(
            ContactType.SUPPLIER,
            legacySupplier.resolvedStoreContactType(latestStoreSaleMillis = 5_000L, latestStorePurchaseMillis = 8_000L)
        )
        assertEquals(
            ContactType.BUYER,
            legacySupplier.resolvedStoreContactType(latestStoreSaleMillis = 9_000L, latestStorePurchaseMillis = 8_000L)
        )
        // Legacy contact with NO Mode Toko history falls back to initial Hasil Bumi contactType
        assertEquals(
            ContactType.SUPPLIER,
            legacySupplier.resolvedStoreContactType(latestStoreSaleMillis = null, latestStorePurchaseMillis = null)
        )
    }

    @Test
    fun compactWeighingReceiptFormatter_buildsRedesignedMergedHeaderItemsAndAggregatedPaymentHistory() {
        val t1 = 1_765_000_000_000L
        val t2 = t1 + 3_600_000L
        val tx1 = WeighingTransaction(
            id = "tx_cengkeh",
            transactionDateMillis = t1,
            sellerName = "Pak Hasan",
            commodityName = "Cengkeh",
            weights = listOf(10.0),
            grossWeightKg = 10.0,
            sackCount = 1L,
            autoSackDeductionKg = 0.2,
            deductionType = com.example.data.model.DeductionType.KG.name,
            deductionValue = 0.3,
            deductionKg = 0.3,
            netWeightKg = 9.5,
            pricePerKg = 100_000.0,
            totalPrice = 950_000.0,
            cashPaid = 450_000.0,
            bankPaid = 0.0,
            unpaidAmount = 200_000.0
        )
        val tx2 = WeighingTransaction(
            id = "tx_kopi",
            transactionDateMillis = t2,
            sellerName = "Pak Hasan",
            commodityName = "Kopi",
            weights = listOf(20.0, 10.0),
            grossWeightKg = 30.0,
            sackCount = 2L,
            autoSackDeductionKg = 1.0,
            deductionKg = 0.0,
            netWeightKg = 29.0,
            pricePerKg = 50_000.0,
            totalPrice = 1_450_000.0,
            cashPaid = 0.0,
            bankPaid = 1_000_000.0,
            unpaidAmount = 450_000.0
        )
        // One debt ledger entry allocated across BOTH tx_cengkeh (200k) and tx_kopi (100k) -> aggregated once as 300k
        val sharedSettlement = DebtLedgerEntry(
            id = "debt_shared_1",
            entryDateMillis = t2 + 7_200_000L,
            contactName = "Pak Hasan",
            contactType = ContactType.SUPPLIER.name,
            entryType = DebtEntryType.PAY_PAYABLE.name,
            paymentMethod = "CASH",
            amount = 300_000.0,
            noteAllocations = listOf(
                com.example.data.model.NoteAllocationRecord("tx_cengkeh", 200_000.0).encode(),
                com.example.data.model.NoteAllocationRecord("tx_kopi", 100_000.0).encode()
            )
        )

        val merged = CompactWeighingReceiptFormatter.buildMergedData(
            transactions = listOf(tx2, tx1),
            debtEntries = listOf(sharedSettlement)
        )

        assertEquals("Pak Hasan", merged.sellerName)
        assertEquals(t2, merged.receiptDateMillis)
        assertEquals(2, merged.lines.size)

        val line1 = merged.lines[0]
        assertTrue(line1.titleLine.startsWith("1. Cengkeh ["))
        assertTrue(line1.titleLine.contains(":")) // includes HH:mm timestamp
        assertTrue(line1.detailLines.any { it.contains("Bruto 10.0 - 0.2 kg") })
        assertTrue(line1.detailLines.any { it.contains("Pot. Karung: -0.2 kg") })
        assertTrue(line1.detailLines.any { it.contains("Pot. Lain: -0.3 kg") })
        assertEquals("9.5 kg x 100.000", line1.netPriceLine)
        assertEquals(Formatters.formatRupiah(950_000.0), line1.subtotalText)

        // Aggregated payment history: cash tx1 + bank tx2 + single deduplicated debt settlement (300k) = 3 items
        assertEquals(3, merged.paymentHistory.size)
        val settlements = merged.paymentHistory.filter { it.label.contains("Pelunasan") }
        assertEquals(1, settlements.size)
        assertEquals(300_000.0, settlements.first().amount, 0.01)
        assertEquals("BAYAR SEBAGIAN", merged.resolvePaymentStatusLabel())

        val waText = CompactWeighingReceiptFormatter.buildWhatsAppText(
            merged = merged,
            profile = BusinessProfile(businessName = "UD Makmur Jaya"),
            partyNetBalance = -650_000.0
        )
        assertTrue(waText.contains("Tanggal :"))
        assertTrue(waText.contains("Penjual : Pak Hasan"))
        assertTrue(waText.contains("*TOTAL HARGA :"))
        assertTrue(waText.contains("*PEMBAYARAN*"))
        assertTrue(waText.contains("Riwayat Pembayaran:"))
        assertTrue(waText.contains("Terima kasih atas kerja samanya."))
    }

    @Test
    fun thermalReceiptPrinter_appendsFiveAutoCutterLinesOnlyForPrintNotShare() {
        assertEquals(5, com.example.util.ThermalReceiptPrinter.AUTO_CUTTER_FEED_LINES)
        assertEquals(180, com.example.util.ThermalReceiptPrinter.autoCutterBottomSpacePx(true))
        assertEquals(0, com.example.util.ThermalReceiptPrinter.autoCutterBottomSpacePx(false))
    }
}
