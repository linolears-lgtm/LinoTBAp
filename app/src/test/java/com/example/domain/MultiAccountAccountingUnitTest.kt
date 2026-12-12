package com.example.domain

import com.example.data.model.BusinessProfile
import com.example.data.model.CashJournalAccount
import com.example.data.model.CashJournalEntry
import com.example.data.model.CashJournalType
import com.example.data.model.ExpenseEntry
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialAccountType
import com.example.data.model.PaymentMethod
import com.example.data.model.SalesTransaction
import com.example.data.model.WeighingTransaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MultiAccountAccountingUnitTest {

    private val nowMillis = 1_735_689_600_000L // 2025-01-01T00:00:00Z
    private val periodBounds = PeriodBounds(
        startMillis = nowMillis - 86_400_000L,
        endMillis = nowMillis + 86_400_000L * 30L,
        label = "Januari 2025"
    )

    private val kasBrankas = FinancialAccount(
        id = "cash_brankas",
        name = "Kas Brankas",
        accountType = FinancialAccountType.CASH.name,
        initialBalance = 10_000_000.0,
        defaultQuickPay = true,
        sortOrder = 0L
    )

    private val kasUangKecil = FinancialAccount(
        id = "cash_kecil",
        name = "Kas Tunai Uang Kecil",
        accountType = FinancialAccountType.CASH.name,
        initialBalance = 2_000_000.0,
        defaultQuickPay = false,
        sortOrder = 1L
    )

    private val bankBri = FinancialAccount(
        id = "bank_bri",
        name = "Bank BRI",
        accountType = FinancialAccountType.BANK.name,
        bankName = "BANK BRI",
        accountNumber = "012398128",
        accountHolderName = "ACO",
        initialBalance = 25_000_000.0,
        defaultQuickPay = true,
        sortOrder = 2L
    )

    private val bankMandiri = FinancialAccount(
        id = "bank_mandiri",
        name = "Bank Mandiri",
        accountType = FinancialAccountType.BANK.name,
        bankName = "BANK MANDIRI",
        accountNumber = "9988776655",
        accountHolderName = "ACO",
        initialBalance = 15_000_000.0,
        defaultQuickPay = false,
        sortOrder = 3L
    )

    private val staffEceranBudi = FinancialAccount(
        id = "staff_eceran_budi",
        name = "Kas Eceran - Budi",
        accountType = FinancialAccountType.STAFF_ECERAN.name,
        initialBalance = 0.0,
        linkedStaffId = "staff_uid_budi",
        linkedStaffName = "Budi",
        sortOrder = 4L
    )

    private val allAccounts = listOf(kasBrankas, kasUangKecil, bankBri, bankMandiri, staffEceranBudi)

    @Test
    fun multiAccountBalances_tracksSeparateCashBankAndLegacyFallback() {
        val profile = BusinessProfile(businessName = "UD Maju")
        val purchases = listOf(
            // Legacy transaction with blank cashAccountId -> falls back to default cash (Kas Brankas)
            WeighingTransaction(
                id = "tx_legacy",
                transactionDateMillis = nowMillis,
                sellerName = "Petani A",
                commodityName = "Kopi",
                netWeightKg = 100.0,
                pricePerKg = 20_000.0,
                totalPrice = 2_000_000.0,
                cashPaid = 2_000_000.0
            ),
            // Bank purchase explicitly from Bank Mandiri
            WeighingTransaction(
                id = "tx_mandiri",
                transactionDateMillis = nowMillis + 1_000L,
                sellerName = "Petani B",
                commodityName = "Kopi",
                netWeightKg = 50.0,
                pricePerKg = 20_000.0,
                totalPrice = 1_000_000.0,
                bankPaid = 1_000_000.0,
                bankAccountId = bankMandiri.id,
                bankAccountName = bankMandiri.displayTitle()
            )
        )
        val expenses = listOf(
            // Expense explicitly from Kas Uang Kecil
            ExpenseEntry(
                id = "exp_1",
                expenseDateMillis = nowMillis + 2_000L,
                categoryName = "Bensin",
                amount = 150_000.0,
                paymentMethod = PaymentMethod.CASH.name,
                accountId = kasUangKecil.id,
                accountName = kasUangKecil.name
            )
        )

        val snapshot = AccountBalanceCalculator.computeAccountBalances(
            storedAccounts = allAccounts,
            profile = profile,
            purchases = purchases,
            sales = emptyList(),
            debtEntries = emptyList(),
            expenses = expenses,
            cashJournals = emptyList()
        )

        assertEquals(kasBrankas.id, snapshot.defaultCashAccount?.account?.id)
        assertEquals(bankBri.id, snapshot.defaultBankAccount?.account?.id)

        val brankasBal = snapshot.allAccountSummaries.first { it.account.id == kasBrankas.id }.currentBalance
        val kecilBal = snapshot.allAccountSummaries.first { it.account.id == kasUangKecil.id }.currentBalance
        val briBal = snapshot.allAccountSummaries.first { it.account.id == bankBri.id }.currentBalance
        val mandiriBal = snapshot.allAccountSummaries.first { it.account.id == bankMandiri.id }.currentBalance

        assertEquals(8_000_000.0, brankasBal, 0.01)
        assertEquals(1_850_000.0, kecilBal, 0.01)
        assertEquals(25_000_000.0, briBal, 0.01)
        assertEquals(14_000_000.0, mandiriBal, 0.01)
        assertEquals(9_850_000.0, snapshot.totalCashBalance, 0.01)
        assertEquals(39_000_000.0, snapshot.totalBankBalance, 0.01)
    }

    @Test
    fun transferDetailFormatter_buildsExactPurchaseAndSaleTransferStrings() {
        val purchaseText = TransferDetailFormatter.buildPurchaseTransferDetail(
            warehouseBank = bankBri,
            customerBankName = "BANK BNI",
            customerAccountNumber = "2139128",
            customerAccountHolder = "BUDI"
        )
        assertEquals(
            "BANK BRI NoRek 012398128 Atas Nama ACO ke BANK BNI NoRek 2139128 Atas Nama BUDI",
            purchaseText
        )

        val saleText = TransferDetailFormatter.buildSaleTransferDetail(
            warehouseBank = bankBri,
            customerBankName = "BANK BNI",
            customerAccountNumber = "2139128",
            customerAccountHolder = "BUDI"
        )
        assertEquals(
            "BANK BNI NoRek 2139128 Atas Nama BUDI ke BANK BRI NoRek 012398128 Atas Nama ACO",
            saleText
        )
    }

    @Test
    fun accountTransfer_andStaffEceranDeduction_preserveTotalAssetsAndBalanceSheet() {
        val profile = BusinessProfile(businessName = "UD Maju")
        val transferToBudi = CashJournalEntry(
            id = "j_transfer_budi",
            entryDateMillis = nowMillis + 1_000L,
            entryType = CashJournalType.ACCOUNT_TRANSFER.name,
            account = CashJournalAccount.CASH.name,
            fromAccountId = kasBrankas.id,
            fromAccountName = kasBrankas.name,
            toAccountId = staffEceranBudi.id,
            toAccountName = staffEceranBudi.name,
            amount = 3_000_000.0,
            note = "Modal eceran harian Budi"
        )
        val eceranPurchase = WeighingTransaction(
            id = "tx_eceran_1",
            transactionDateMillis = nowMillis + 2_000L,
            sellerName = "Petani Eceran",
            commodityName = "Lada",
            netWeightKg = 10.0,
            pricePerKg = 80_000.0,
            totalPrice = 800_000.0,
            cashPaid = 800_000.0,
            cashAccountId = staffEceranBudi.id,
            cashAccountName = staffEceranBudi.name
        )

        val snapshot = AccountBalanceCalculator.computeAccountBalances(
            storedAccounts = allAccounts,
            profile = profile,
            purchases = listOf(eceranPurchase),
            sales = emptyList(),
            debtEntries = emptyList(),
            expenses = emptyList(),
            cashJournals = listOf(transferToBudi)
        )

        val budiWallet = AccountBalanceCalculator.findStaffEceranAccount(
            accounts = snapshot.allAccountSummaries,
            staffIdOrDeviceId = "staff_uid_budi",
            staffName = "Budi"
        )
        assertNotNull(budiWallet)
        assertEquals(2_200_000.0, budiWallet!!.currentBalance, 0.01)
        assertEquals(7_000_000.0, snapshot.allAccountSummaries.first { it.account.id == kasBrankas.id }.currentBalance, 0.01)

        val report = GlobalReportCalculator.calculate(
            bounds = periodBounds,
            profile = profile,
            contacts = emptyList(),
            purchases = listOf(eceranPurchase),
            sales = emptyList(),
            debtEntries = emptyList(),
            expenses = emptyList(),
            cashJournals = listOf(transferToBudi),
            financialAccounts = allAccounts
        )

        // Initial total cash+bank = 10M + 2M + 25M + 15M = 52M.
        // 3M moved to Staff Eceran, 800k spent on inventory -> Cash(9M) + Bank(40M) + StaffEceran(2.2M) + Inventory(0.8M) = 52M!
        assertEquals(9_000_000.0, report.balanceSheet.cashBalance, 0.01)
        assertEquals(40_000_000.0, report.balanceSheet.bankBalance, 0.01)
        assertEquals(2_200_000.0, report.balanceSheet.staffEceranBalance, 0.01)
        assertEquals(800_000.0, report.balanceSheet.inventoryValueFifo, 0.01)
        assertEquals(52_000_000.0, report.balanceSheet.totalAssets, 0.01)
        assertEquals(0.0, report.incomeStatement.netProfit, 0.01)
        assertTrue(
            "Neraca must balance: assets=${report.balanceSheet.totalAssets} vs L+E=${report.balanceSheet.totalLiabilitiesAndEquity}",
            abs(report.balanceSheet.totalAssets - report.balanceSheet.totalLiabilitiesAndEquity) < 0.01
        )
    }

    @Test
    fun incomeOther_isReflectedInBothIncomeStatementAndBalanceSheet() {
        val profile = BusinessProfile(businessName = "UD Maju")
        val bankInterest = CashJournalEntry(
            id = "j_bunga_bank",
            entryDateMillis = nowMillis + 5_000L,
            entryType = CashJournalType.INCOME_OTHER.name,
            account = CashJournalAccount.BANK.name,
            toAccountId = bankBri.id,
            toAccountName = bankBri.displayTitle(),
            incomeCategory = "Bunga Bank",
            amount = 250_000.0,
            note = "Bunga tabungan bulanan BRI"
        )
        val cashBonus = CashJournalEntry(
            id = "j_bonus_tunai",
            entryDateMillis = nowMillis + 6_000L,
            entryType = CashJournalType.INCOME_OTHER.name,
            account = CashJournalAccount.CASH.name,
            toAccountId = kasUangKecil.id,
            toAccountName = kasUangKecil.name,
            incomeCategory = "Cashback / Rabat",
            amount = 100_000.0,
            note = "Rabat supplier"
        )
        val expense = ExpenseEntry(
            id = "exp_listrik",
            expenseDateMillis = nowMillis + 7_000L,
            categoryName = "Listrik",
            amount = 50_000.0,
            paymentMethod = PaymentMethod.CASH.name,
            accountId = kasUangKecil.id,
            accountName = kasUangKecil.name
        )
        val purchase = WeighingTransaction(
            id = "tx_buy_1",
            transactionDateMillis = nowMillis + 1_000L,
            sellerName = "Petani",
            commodityName = "Kopi",
            netWeightKg = 100.0,
            pricePerKg = 10_000.0,
            totalPrice = 1_000_000.0,
            cashPaid = 1_000_000.0,
            cashAccountId = kasBrankas.id
        )
        val sale = SalesTransaction(
            id = "sale_1",
            saleDateMillis = nowMillis + 2_000L,
            buyerName = "Pabrik",
            commodityName = "Kopi",
            stockSoldKg = 100.0,
            actualSoldKg = 100.0,
            sellPricePerKg = 15_000.0,
            totalRevenue = 1_500_000.0,
            fifoCostTotal = 1_000_000.0,
            profitAmount = 500_000.0,
            bankReceived = 1_500_000.0,
            bankAccountId = bankBri.id
        )

        val report = GlobalReportCalculator.calculate(
            bounds = periodBounds,
            profile = profile,
            contacts = emptyList(),
            purchases = listOf(purchase),
            sales = listOf(sale),
            debtEntries = emptyList(),
            expenses = listOf(expense),
            cashJournals = listOf(bankInterest, cashBonus),
            financialAccounts = allAccounts
        )

        // Laba Rugi checks:
        // Gross Profit = 500k; Other Income = 350k (250k Bank + 100k Cash); Expenses = 50k
        // Net Profit = 500k + 350k - 50k = 800k
        assertEquals(500_000.0, report.incomeStatement.grossProfit, 0.01)
        assertEquals(350_000.0, report.incomeStatement.otherIncome, 0.01)
        assertEquals(250_000.0, report.incomeStatement.bankOtherIncome, 0.01)
        assertEquals(100_000.0, report.incomeStatement.cashOtherIncome, 0.01)
        assertEquals(50_000.0, report.incomeStatement.totalExpenses, 0.01)
        assertEquals(800_000.0, report.incomeStatement.netProfit, 0.01)

        // Neraca checks:
        // Initial equity = 52M
        // Cash = 10M - 1M + 2M + 100k - 50k = 11.05M
        // Bank = 25M + 1.5M + 250k + 15M = 41.75M
        // Total Assets = 52.8M
        assertEquals(11_050_000.0, report.balanceSheet.cashBalance, 0.01)
        assertEquals(41_750_000.0, report.balanceSheet.bankBalance, 0.01)
        assertEquals(52_800_000.0, report.balanceSheet.totalAssets, 0.01)
        assertEquals(52_000_000.0, report.balanceSheet.initialNetEquity, 0.01)
        assertEquals(350_000.0, report.balanceSheet.otherIncomeCumulative, 0.01)
        assertEquals(450_000.0, report.balanceSheet.retainedEarningsOperational, 0.01)
        assertEquals(52_800_000.0, report.balanceSheet.netEquity, 0.01)
        assertTrue(
            "Neraca must balance with INCOME_OTHER included",
            abs(report.balanceSheet.totalAssets - report.balanceSheet.totalLiabilitiesAndEquity) < 0.01
        )
    }
}
