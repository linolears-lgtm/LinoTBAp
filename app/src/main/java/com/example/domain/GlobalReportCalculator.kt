package com.example.domain

import com.example.data.model.BusinessProfile
import com.example.data.model.CashJournalEntry
import com.example.data.model.CustomerContact
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.ExpenseEntry
import com.example.data.model.NonOperationalEntry
import com.example.data.model.NonOperationalType
import com.example.data.model.PaymentMethod
import com.example.data.model.SalesTransaction
import com.example.data.model.StoreProduct
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.StoreStockAdjustment
import com.example.data.model.WeighingTransaction
import java.util.Calendar
import java.util.Locale

enum class GlobalPeriodMode(val label: String) {
    MONTHLY("Bulanan"),
    MULTI_MONTH("Multi-Bulan"),
    YEARLY("Tahunan")
}

data class ExpenseCategoryBreakdown(
    val categoryName: String,
    val totalAmount: Double,
    val entryCount: Int,
    val cashAmount: Double,
    val bankAmount: Double,
    val percentage: Double
)

data class GlobalBalanceSheet(
    val cashBalance: Double = 0.0,
    val bankBalance: Double = 0.0,
    val staffEceranBalance: Double = 0.0,
    val inventoryValueFifo: Double = 0.0,
    val storeInventoryValue: Double = 0.0,
    val inventoryTotalKg: Double = 0.0,
    val receivableBalance: Double = 0.0,
    val fixedAssetsCapex: Double = 0.0,
    val totalAssets: Double = 0.0,
    val payableBalance: Double = 0.0,
    val initialNetEquity: Double = 0.0,
    val otherIncomeCumulative: Double = 0.0,
    val ownerDrawPriveCumulative: Double = 0.0,
    val personalFromBusinessCashCumulative: Double = 0.0,
    val personalWalletTotalPeriod: Double = 0.0,
    val ownerDrawPrivePeriod: Double = 0.0,
    val capexAddedPeriod: Double = 0.0,
    val retainedEarningsOperational: Double = 0.0,
    val retainedEarningsAndAdjustments: Double = 0.0,
    val netEquity: Double = 0.0,
    val totalLiabilitiesAndEquity: Double = 0.0
)

data class GlobalIncomeStatement(
    val totalRevenue: Double = 0.0,
    val totalFifoCost: Double = 0.0,
    val grossProfit: Double = 0.0,
    val grossMarginPct: Double = 0.0,
    val otherIncome: Double = 0.0,
    val cashOtherIncome: Double = 0.0,
    val bankOtherIncome: Double = 0.0,
    val otherIncomeCount: Int = 0,
    val totalExpenses: Double = 0.0,
    val cashExpenses: Double = 0.0,
    val bankExpenses: Double = 0.0,
    val nonCashInventoryLossExpenses: Double = 0.0,
    val netProfit: Double = 0.0,
    val netMarginPct: Double = 0.0,
    val totalStockSoldKg: Double = 0.0,
    val totalActualSoldKg: Double = 0.0,
    val totalVarianceKg: Double = 0.0,
    val salesCount: Int = 0,
    val expenseCount: Int = 0,
    val totalPurchasesRp: Double = 0.0,
    val purchaseCount: Int = 0
)

data class GlobalFinancialReport(
    val periodLabel: String,
    val rangeStartMillis: Long,
    val rangeEndMillis: Long,
    val incomeStatement: GlobalIncomeStatement,
    val balanceSheet: GlobalBalanceSheet,
    val expenseBreakdown: List<ExpenseCategoryBreakdown>,
    val periodSales: List<SalesTransaction>,
    val periodExpenses: List<ExpenseEntry>
)

data class PeriodBounds(
    val startMillis: Long,
    val endMillis: Long,
    val label: String
)

object GlobalReportCalculator {

    private val idLocale = Locale("id", "ID")

    val fullMonthNames = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember"
    )

    val shortMonthNames = listOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
    )

    fun computePeriodBounds(
        mode: GlobalPeriodMode,
        singleMonth: Int,
        singleYear: Int,
        startMonth: Int,
        startYear: Int,
        endMonth: Int,
        endYear: Int,
        yearlyYear: Int
    ): PeriodBounds {
        return when (mode) {
            GlobalPeriodMode.MONTHLY -> {
                val safeMonth = singleMonth.coerceIn(0, 11)
                val start = monthStartMillis(singleYear, safeMonth)
                val end = monthEndMillis(singleYear, safeMonth)
                PeriodBounds(
                    startMillis = start,
                    endMillis = end,
                    label = "${fullMonthNames[safeMonth]} $singleYear"
                )
            }

            GlobalPeriodMode.MULTI_MONTH -> {
                val sMonth = startMonth.coerceIn(0, 11)
                val eMonth = endMonth.coerceIn(0, 11)
                val rawStart = monthStartMillis(startYear, sMonth)
                val rawEnd = monthEndMillis(endYear, eMonth)
                if (rawStart <= rawEnd) {
                    PeriodBounds(
                        startMillis = rawStart,
                        endMillis = rawEnd,
                        label = "${shortMonthNames[sMonth]} $startYear – ${shortMonthNames[eMonth]} $endYear"
                    )
                } else {
                    PeriodBounds(
                        startMillis = monthStartMillis(endYear, eMonth),
                        endMillis = monthEndMillis(startYear, sMonth),
                        label = "${shortMonthNames[eMonth]} $endYear – ${shortMonthNames[sMonth]} $startYear"
                    )
                }
            }

            GlobalPeriodMode.YEARLY -> {
                val start = monthStartMillis(yearlyYear, 0)
                val end = monthEndMillis(yearlyYear, 11)
                PeriodBounds(
                    startMillis = start,
                    endMillis = end,
                    label = "Tahun $yearlyYear (Jan – Des)"
                )
            }
        }
    }

    fun calculate(
        bounds: PeriodBounds,
        profile: BusinessProfile,
        contacts: List<CustomerContact>,
        purchases: List<WeighingTransaction>,
        sales: List<SalesTransaction>,
        debtEntries: List<DebtLedgerEntry>,
        expenses: List<ExpenseEntry>,
        cashJournals: List<CashJournalEntry> = emptyList(),
        selectedCommodity: String? = null,
        financialAccounts: List<com.example.data.model.FinancialAccount> = emptyList(),
        nonOperationalEntries: List<NonOperationalEntry> = emptyList(),
        storeProducts: List<StoreProduct> = emptyList(),
        storeSales: List<StoreSale> = emptyList(),
        storePurchases: List<StorePurchase> = emptyList(),
        storeStockAdjustments: List<StoreStockAdjustment> = emptyList()
    ): GlobalFinancialReport {
        val start = bounds.startMillis
        val end = bounds.endMillis

        // 1. Period Flow (Income Statement & Expense Category Breakdown)
        val periodPurchases = purchases.filter { tx ->
            val inPeriod = tx.transactionDateMillis in start..end
            val inScope = selectedCommodity == null || tx.commodityName.equals(selectedCommodity, ignoreCase = true)
            inPeriod && inScope
        }
        val periodSales = sales.filter { sale ->
            val inPeriod = sale.saleDateMillis in start..end
            val inScope = selectedCommodity == null || sale.commodityName.equals(selectedCommodity, ignoreCase = true)
            inPeriod && inScope
        }
        val periodExpenses = expenses.filter { exp ->
            exp.expenseDateMillis in start..end
        }
        val periodOtherIncomeEntries = cashJournals.filter { j ->
            j.entryDateMillis in start..end &&
                j.resolvedEntryType() == com.example.data.model.CashJournalType.INCOME_OTHER
        }

        val totalRevenue = periodSales.sumOf { it.totalRevenue }
        val totalFifoCost = periodSales.sumOf { it.fifoCostTotal }
        val grossProfit = periodSales.sumOf { it.profitAmount }
        val grossMarginPct = if (totalRevenue > 0.0) (grossProfit / totalRevenue) * 100.0 else 0.0

        val effectiveAccounts = AccountBalanceCalculator.resolveEffectiveAccounts(financialAccounts, profile)
        val accountTypeById = effectiveAccounts.associate { it.id to it.resolvedType() }

        val bankOtherIncome = periodOtherIncomeEntries
            .filter { entry ->
                val resolvedType = accountTypeById[entry.toAccountId]
                resolvedType == com.example.data.model.FinancialAccountType.BANK ||
                    (resolvedType == null && entry.resolvedAccount() == com.example.data.model.CashJournalAccount.BANK)
            }
            .sumOf { it.amount.coerceAtLeast(0.0) }
        val totalOtherIncome = periodOtherIncomeEntries.sumOf { it.amount.coerceAtLeast(0.0) }
        val cashOtherIncome = (totalOtherIncome - bankOtherIncome).coerceAtLeast(0.0)

        val cashExpenses = periodExpenses
            .filter { !it.isNonCashExpense && it.resolvedPaymentMethod() == PaymentMethod.CASH }
            .sumOf { it.amount.coerceAtLeast(0.0) }
        val bankExpenses = periodExpenses
            .filter { !it.isNonCashExpense && it.resolvedPaymentMethod() == PaymentMethod.BANK }
            .sumOf { it.amount.coerceAtLeast(0.0) }
        val nonCashInventoryLossExpenses = periodExpenses
            .filter { it.isNonCashExpense }
            .sumOf { it.amount.coerceAtLeast(0.0) }
        val totalExpenses = cashExpenses + bankExpenses + nonCashInventoryLossExpenses

        // Net Profit explicitly includes INCOME_OTHER (Bonus/Bunga Bank/Pemasukan Lain)
        val netProfit = grossProfit + totalOtherIncome - totalExpenses
        val totalIncomeBase = totalRevenue + totalOtherIncome
        val netMarginPct = if (totalIncomeBase > 0.0) (netProfit / totalIncomeBase) * 100.0 else 0.0

        val incomeStatement = GlobalIncomeStatement(
            totalRevenue = totalRevenue,
            totalFifoCost = totalFifoCost,
            grossProfit = grossProfit,
            grossMarginPct = grossMarginPct,
            otherIncome = totalOtherIncome,
            cashOtherIncome = cashOtherIncome,
            bankOtherIncome = bankOtherIncome,
            otherIncomeCount = periodOtherIncomeEntries.size,
            totalExpenses = totalExpenses,
            cashExpenses = cashExpenses,
            bankExpenses = bankExpenses,
            nonCashInventoryLossExpenses = nonCashInventoryLossExpenses,
            netProfit = netProfit,
            netMarginPct = netMarginPct,
            totalStockSoldKg = periodSales.sumOf { it.stockSoldKg },
            totalActualSoldKg = periodSales.sumOf { it.actualSoldKg },
            totalVarianceKg = periodSales.sumOf { it.varianceKg },
            salesCount = periodSales.size,
            expenseCount = periodExpenses.size,
            totalPurchasesRp = periodPurchases.sumOf { it.totalPrice },
            purchaseCount = periodPurchases.size
        )

        // 2. Expense Category Breakdown (sorted largest first with % share)
        val breakdown = computeExpenseBreakdown(periodExpenses)

        // 3. Balance Sheet Snapshot as of Period End (<= end) using Multi-Account Engine
        val purchasesAsOf = purchases.filter { it.transactionDateMillis <= end }
        val salesAsOf = sales.filter { it.saleDateMillis <= end }
        val debtsAsOf = debtEntries.filter { it.entryDateMillis <= end }
        val expensesAsOf = expenses.filter { it.expenseDateMillis <= end }
        val journalsAsOf = cashJournals.filter { it.entryDateMillis <= end }
        val nonOpAsOf = nonOperationalEntries.filter { it.entryDateMillis <= end }
        val nonOpPeriod = nonOperationalEntries.filter { it.entryDateMillis in start..end }
        val storeSalesAsOf = storeSales.filter { it.saleDateMillis <= end && it.isApproved }
        val storePurchasesAsOf = storePurchases.filter { it.purchaseDateMillis <= end }

        val multiAccountAsOf = AccountBalanceCalculator.computeAccountBalances(
            storedAccounts = financialAccounts,
            profile = profile,
            purchases = purchasesAsOf,
            sales = salesAsOf,
            expenses = expensesAsOf,
            debtEntries = debtsAsOf,
            cashJournals = journalsAsOf,
            nonOperationalEntries = nonOpAsOf,
            storeSales = storeSalesAsOf,
            storePurchases = storePurchasesAsOf
        )

        val cashAsOf = multiAccountAsOf.totalCashBalance
        val bankAsOf = multiAccountAsOf.totalBankBalance
        val staffEceranAsOf = multiAccountAsOf.totalStaffEceranBalance
        val otherIncomeCumulativeAsOf = multiAccountAsOf.totalOtherIncome

        val stocksAsOf = FifoCalculator.computeAllCommodityStocks(purchasesAsOf, salesAsOf)
        val inventoryValueAsOf = stocksAsOf.sumOf { it.inventoryValueRp }
        val inventoryTotalKgAsOf = stocksAsOf.sumOf { it.remainingStockKg }
        val storeLedgerAsOf = StoreStockLedgerEngine.computeAll(
            products = storeProducts,
            purchases = storePurchasesAsOf,
            sales = storeSalesAsOf,
            adjustments = storeStockAdjustments,
            asOfMillis = end
        )
        val storeInventoryValue = storeLedgerAsOf.values
            .sumOf { it.closingInventoryValue.coerceAtLeast(0.0) }

        val fixedAssetsCapexAsOf = nonOpAsOf
            .filter { it.resolvedType() == NonOperationalType.CAPEX }
            .sumOf { it.amount.coerceAtLeast(0.0) }
        val ownerDrawPriveCumulative = nonOpAsOf
            .filter { it.resolvedType() == NonOperationalType.PRIVE }
            .sumOf { it.amount.coerceAtLeast(0.0) }
        val personalFromBusinessCashCumulative = nonOpAsOf
            .filter { it.resolvedType() == NonOperationalType.PERSONAL && it.affectsBusinessAccounts }
            .sumOf { it.amount.coerceAtLeast(0.0) }
        val totalEffectivePriveCumulative = ownerDrawPriveCumulative + personalFromBusinessCashCumulative

        val capexAddedPeriod = nonOpPeriod
            .filter { it.resolvedType() == NonOperationalType.CAPEX }
            .sumOf { it.amount.coerceAtLeast(0.0) }
        val ownerDrawPrivePeriod = nonOpPeriod
            .filter { it.isEffectivePrive }
            .sumOf { it.amount.coerceAtLeast(0.0) }
        val personalWalletTotalPeriod = nonOpPeriod
            .filter { it.resolvedType() == NonOperationalType.PERSONAL && !it.affectsBusinessAccounts }
            .sumOf { it.amount.coerceAtLeast(0.0) }

        val partiesAsOf = PartyBalanceCalculator.computePartySummaries(
            contacts = contacts,
            purchases = purchasesAsOf,
            sales = salesAsOf,
            debtEntries = debtsAsOf
        )
        val storeReceivablesAsOf = storeSalesAsOf.sumOf { it.unpaidAmount.coerceAtLeast(0.0) }
        val storePayablesAsOf = storePurchasesAsOf.sumOf { it.unpaidAmount.coerceAtLeast(0.0) }
        val receivableAsOf = partiesAsOf.sumOf { it.currentReceivable } + storeReceivablesAsOf
        val payableAsOf = partiesAsOf.sumOf { it.currentPayable } + storePayablesAsOf

        // CAPEX moves Cash/Bank -> Fixed Assets (totalAssets unchanged, Net Profit untouched).
        // Prive & business-funded Personal reduce Cash/Bank & Equity (Net Profit untouched).
        // Personal Wallet expenses never touch business Cash/Bank, Assets, Equity, or Net Profit.
        val totalAssets = cashAsOf + bankAsOf + staffEceranAsOf + inventoryValueAsOf + storeInventoryValue + receivableAsOf + fixedAssetsCapexAsOf
        val netEquity = totalAssets - payableAsOf
        val initialReceivableSum = contacts.sumOf { it.initialReceivable.coerceAtLeast(0.0) }
        val initialPayableSum = contacts.sumOf { it.initialPayable.coerceAtLeast(0.0) }
        val initialNetEquity = multiAccountAsOf.totalInitialCash +
            multiAccountAsOf.totalInitialBank +
            multiAccountAsOf.totalInitialStaffEceran +
            initialReceivableSum - initialPayableSum
        val retainedEarningsAndAdjustments = netEquity - initialNetEquity
        // Add back Prive so operational retained earnings line remains pure & reconciles cleanly:
        // netEquity = initialNetEquity + retainedEarningsOperational + otherIncomeCumulative - totalEffectivePriveCumulative
        val retainedEarningsOperational = retainedEarningsAndAdjustments - otherIncomeCumulativeAsOf + totalEffectivePriveCumulative

        val balanceSheet = GlobalBalanceSheet(
            cashBalance = cashAsOf,
            bankBalance = bankAsOf,
            staffEceranBalance = staffEceranAsOf,
            inventoryValueFifo = inventoryValueAsOf,
            storeInventoryValue = storeInventoryValue,
            inventoryTotalKg = inventoryTotalKgAsOf,
            receivableBalance = receivableAsOf,
            fixedAssetsCapex = fixedAssetsCapexAsOf,
            totalAssets = totalAssets,
            payableBalance = payableAsOf,
            initialNetEquity = initialNetEquity,
            otherIncomeCumulative = otherIncomeCumulativeAsOf,
            ownerDrawPriveCumulative = ownerDrawPriveCumulative,
            personalFromBusinessCashCumulative = personalFromBusinessCashCumulative,
            personalWalletTotalPeriod = personalWalletTotalPeriod,
            ownerDrawPrivePeriod = ownerDrawPrivePeriod,
            capexAddedPeriod = capexAddedPeriod,
            retainedEarningsOperational = retainedEarningsOperational,
            retainedEarningsAndAdjustments = retainedEarningsAndAdjustments,
            netEquity = netEquity,
            totalLiabilitiesAndEquity = payableAsOf + netEquity
        )

        return GlobalFinancialReport(
            periodLabel = bounds.label,
            rangeStartMillis = start,
            rangeEndMillis = end,
            incomeStatement = incomeStatement,
            balanceSheet = balanceSheet,
            expenseBreakdown = breakdown,
            periodSales = periodSales,
            periodExpenses = periodExpenses
        )
    }

    fun computeExpenseBreakdown(expenses: List<ExpenseEntry>): List<ExpenseCategoryBreakdown> {
        val total = expenses.sumOf { it.amount.coerceAtLeast(0.0) }
        if (expenses.isEmpty()) return emptyList()

        return expenses
            .groupBy { normalizeCategory(it.categoryName) }
            .values
            .mapNotNull { group ->
                val displayName = group.firstOrNull()?.categoryName?.trim().orEmpty()
                if (displayName.isEmpty()) return@mapNotNull null
                val catTotal = group.sumOf { it.amount.coerceAtLeast(0.0) }
                val cashAmt = group
                    .filter { !it.isNonCashExpense && it.resolvedPaymentMethod() == PaymentMethod.CASH }
                    .sumOf { it.amount.coerceAtLeast(0.0) }
                val bankAmt = group
                    .filter { !it.isNonCashExpense && it.resolvedPaymentMethod() == PaymentMethod.BANK }
                    .sumOf { it.amount.coerceAtLeast(0.0) }
                val pct = if (total > 0.0) (catTotal / total) * 100.0 else 0.0
                ExpenseCategoryBreakdown(
                    categoryName = displayName,
                    totalAmount = catTotal,
                    entryCount = group.size,
                    cashAmount = cashAmt,
                    bankAmount = bankAmt,
                    percentage = pct
                )
            }
            .sortedByDescending { it.totalAmount }
    }

    private fun normalizeCategory(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase(idLocale)

    private fun monthStartMillis(year: Int, monthZeroBased: Int): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased.coerceIn(0, 11))
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun monthEndMillis(year: Int, monthZeroBased: Int): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased.coerceIn(0, 11))
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }
}
