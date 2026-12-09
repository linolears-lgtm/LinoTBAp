package com.example.domain

import com.example.data.model.BusinessProfile
import com.example.data.model.CashJournalEntry
import com.example.data.model.CustomerContact
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.ExpenseEntry
import com.example.data.model.PaymentMethod
import com.example.data.model.SalesTransaction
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
    val inventoryValueFifo: Double = 0.0,
    val inventoryTotalKg: Double = 0.0,
    val receivableBalance: Double = 0.0,
    val totalAssets: Double = 0.0,
    val payableBalance: Double = 0.0,
    val initialNetEquity: Double = 0.0,
    val retainedEarningsAndAdjustments: Double = 0.0,
    val netEquity: Double = 0.0,
    val totalLiabilitiesAndEquity: Double = 0.0
)

data class GlobalIncomeStatement(
    val totalRevenue: Double = 0.0,
    val totalFifoCost: Double = 0.0,
    val grossProfit: Double = 0.0,
    val grossMarginPct: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val cashExpenses: Double = 0.0,
    val bankExpenses: Double = 0.0,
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
        selectedCommodity: String? = null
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

        val totalRevenue = periodSales.sumOf { it.totalRevenue }
        val totalFifoCost = periodSales.sumOf { it.fifoCostTotal }
        val grossProfit = periodSales.sumOf { it.profitAmount }
        val grossMarginPct = if (totalRevenue > 0.0) (grossProfit / totalRevenue) * 100.0 else 0.0

        val cashExpenses = periodExpenses
            .filter { it.resolvedPaymentMethod() == PaymentMethod.CASH }
            .sumOf { it.amount.coerceAtLeast(0.0) }
        val bankExpenses = periodExpenses
            .filter { it.resolvedPaymentMethod() == PaymentMethod.BANK }
            .sumOf { it.amount.coerceAtLeast(0.0) }
        val totalExpenses = cashExpenses + bankExpenses

        val netProfit = grossProfit - totalExpenses
        val netMarginPct = if (totalRevenue > 0.0) (netProfit / totalRevenue) * 100.0 else 0.0

        val incomeStatement = GlobalIncomeStatement(
            totalRevenue = totalRevenue,
            totalFifoCost = totalFifoCost,
            grossProfit = grossProfit,
            grossMarginPct = grossMarginPct,
            totalExpenses = totalExpenses,
            cashExpenses = cashExpenses,
            bankExpenses = bankExpenses,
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

        // 3. Balance Sheet Snapshot as of Period End (<= end)
        val purchasesAsOf = purchases.filter { it.transactionDateMillis <= end }
        val salesAsOf = sales.filter { it.saleDateMillis <= end }
        val debtsAsOf = debtEntries.filter { it.entryDateMillis <= end }
        val expensesAsOf = expenses.filter { it.expenseDateMillis <= end }
        val journalsAsOf = cashJournals.filter { it.entryDateMillis <= end }

        val debtImpactAsOf = PartyBalanceCalculator.computeDebtCashImpact(debtsAsOf)
        val journalImpactAsOf = CashMutationCalculator.computeJournalImpact(journalsAsOf)
        val cashOutPurchasesAsOf = purchasesAsOf.sumOf { it.cashPaid }
        val bankOutPurchasesAsOf = purchasesAsOf.sumOf { it.bankPaid }
        val cashInSalesAsOf = salesAsOf.sumOf { it.cashReceived }
        val bankInSalesAsOf = salesAsOf.sumOf { it.bankReceived }
        val cashOutExpensesAsOf = expensesAsOf
            .filter { it.resolvedPaymentMethod() == PaymentMethod.CASH }
            .sumOf { it.amount.coerceAtLeast(0.0) }
        val bankOutExpensesAsOf = expensesAsOf
            .filter { it.resolvedPaymentMethod() == PaymentMethod.BANK }
            .sumOf { it.amount.coerceAtLeast(0.0) }

        val cashAsOf = profile.initialCashBalance +
            cashInSalesAsOf + debtImpactAsOf.cashIn + journalImpactAsOf.cashIn -
            cashOutPurchasesAsOf - debtImpactAsOf.cashOut - cashOutExpensesAsOf - journalImpactAsOf.cashOut

        val bankAsOf = profile.initialBankBalance +
            bankInSalesAsOf + debtImpactAsOf.bankIn + journalImpactAsOf.bankIn -
            bankOutPurchasesAsOf - debtImpactAsOf.bankOut - bankOutExpensesAsOf - journalImpactAsOf.bankOut

        val stocksAsOf = FifoCalculator.computeAllCommodityStocks(purchasesAsOf, salesAsOf)
        val inventoryValueAsOf = stocksAsOf.sumOf { it.inventoryValueRp }
        val inventoryTotalKgAsOf = stocksAsOf.sumOf { it.remainingStockKg }

        val partiesAsOf = PartyBalanceCalculator.computePartySummaries(
            contacts = contacts,
            purchases = purchasesAsOf,
            sales = salesAsOf,
            debtEntries = debtsAsOf
        )
        val receivableAsOf = partiesAsOf.sumOf { it.currentReceivable }
        val payableAsOf = partiesAsOf.sumOf { it.currentPayable }

        val totalAssets = cashAsOf + bankAsOf + inventoryValueAsOf + receivableAsOf
        val netEquity = totalAssets - payableAsOf
        val initialReceivableSum = contacts.sumOf { it.initialReceivable.coerceAtLeast(0.0) }
        val initialPayableSum = contacts.sumOf { it.initialPayable.coerceAtLeast(0.0) }
        val initialNetEquity = profile.initialCashBalance + profile.initialBankBalance +
            initialReceivableSum - initialPayableSum
        val retainedEarningsAndAdjustments = netEquity - initialNetEquity

        val balanceSheet = GlobalBalanceSheet(
            cashBalance = cashAsOf,
            bankBalance = bankAsOf,
            inventoryValueFifo = inventoryValueAsOf,
            inventoryTotalKg = inventoryTotalKgAsOf,
            receivableBalance = receivableAsOf,
            totalAssets = totalAssets,
            payableBalance = payableAsOf,
            initialNetEquity = initialNetEquity,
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
                    .filter { it.resolvedPaymentMethod() == PaymentMethod.CASH }
                    .sumOf { it.amount.coerceAtLeast(0.0) }
                val bankAmt = group
                    .filter { it.resolvedPaymentMethod() == PaymentMethod.BANK }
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
