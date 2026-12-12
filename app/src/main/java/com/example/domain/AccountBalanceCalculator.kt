package com.example.domain

import com.example.data.model.AccountBalanceSummary
import com.example.data.model.BusinessProfile
import com.example.data.model.CashJournalAccount
import com.example.data.model.CashJournalEntry
import com.example.data.model.CashJournalType
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.ExpenseEntry
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialAccountType
import com.example.data.model.NonOperationalEntry
import com.example.data.model.NonOperationalFundingSource
import com.example.data.model.PaymentMethod
import com.example.data.model.SalesTransaction
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.WeighingTransaction
import java.util.Locale

data class MultiAccountFinancialSnapshot(
    val allAccountSummaries: List<AccountBalanceSummary> = emptyList(),
    val cashAccounts: List<AccountBalanceSummary> = emptyList(),
    val bankAccounts: List<AccountBalanceSummary> = emptyList(),
    val staffEceranAccounts: List<AccountBalanceSummary> = emptyList(),
    val defaultCashAccount: AccountBalanceSummary? = null,
    val defaultBankAccount: AccountBalanceSummary? = null,
    val totalCashBalance: Double = 0.0,
    val totalBankBalance: Double = 0.0,
    val totalStaffEceranBalance: Double = 0.0,
    val totalInitialCash: Double = 0.0,
    val totalInitialBank: Double = 0.0,
    val totalInitialStaffEceran: Double = 0.0,
    val totalOtherIncome: Double = 0.0,
    val totalOtherIncomeCash: Double = 0.0,
    val totalOtherIncomeBank: Double = 0.0
)

data class SpecificAccountMutationReport(
    val title: String,
    val subtitle: String,
    val filterAccountId: String?,
    val filterType: FinancialAccountType?,
    val initialBalance: Double,
    val totalIn: Double,
    val totalOut: Double,
    val finalBalance: Double,
    val rowsNewestFirst: List<CashMutationRow>
)

object AccountBalanceCalculator {

    const val DEFAULT_CASH_ACCOUNT_ID = "default_cash_main"
    const val DEFAULT_BANK_ACCOUNT_ID = "default_bank_main"
    private val idLocale = Locale("id", "ID")

    /**
     * Resolves the effective list of financial accounts, automatically synthesizing
     * virtual default Cash/Bank accounts backed by BusinessProfile initial balances
     * whenever the user has not yet created custom accounts of that category.
     */
    fun resolveEffectiveAccounts(
        storedAccounts: List<FinancialAccount>,
        profile: BusinessProfile
    ): List<FinancialAccount> {
        val result = mutableListOf<FinancialAccount>()
        val sorted = storedAccounts.sortedWith(
            compareBy<FinancialAccount> { it.sortOrder }.thenBy { it.name.lowercase(idLocale) }
        )

        val hasAnyCash = sorted.any { it.resolvedType() == FinancialAccountType.CASH }
        val hasAnyBank = sorted.any { it.resolvedType() == FinancialAccountType.BANK }

        if (!hasAnyCash) {
            result.add(
                FinancialAccount(
                    id = DEFAULT_CASH_ACCOUNT_ID,
                    userId = profile.userId,
                    name = "Kas Tunai Utama",
                    accountType = FinancialAccountType.CASH.name,
                    initialBalance = profile.initialCashBalance.coerceAtLeast(0.0),
                    defaultQuickPay = true,
                    archived = false,
                    sortOrder = 0L
                )
            )
        }
        if (!hasAnyBank) {
            result.add(
                FinancialAccount(
                    id = DEFAULT_BANK_ACCOUNT_ID,
                    userId = profile.userId,
                    name = "Kas Bank Utama",
                    accountType = FinancialAccountType.BANK.name,
                    bankName = "Kas Bank Utama",
                    initialBalance = profile.initialBankBalance.coerceAtLeast(0.0),
                    defaultQuickPay = true,
                    archived = false,
                    sortOrder = 1L
                )
            )
        }
        result.addAll(sorted)
        return result
    }

    fun resolveDefaultCashAccount(effectiveAccounts: List<FinancialAccount>): FinancialAccount {
        val activeCash = effectiveAccounts.filter {
            it.resolvedType() == FinancialAccountType.CASH && !it.archived
        }
        return activeCash.firstOrNull { it.defaultQuickPay }
            ?: activeCash.firstOrNull()
            ?: effectiveAccounts.firstOrNull { it.resolvedType() == FinancialAccountType.CASH }
            ?: FinancialAccount(
                id = DEFAULT_CASH_ACCOUNT_ID,
                name = "Kas Tunai Utama",
                accountType = FinancialAccountType.CASH.name,
                defaultQuickPay = true
            )
    }

    fun resolveDefaultBankAccount(effectiveAccounts: List<FinancialAccount>): FinancialAccount {
        val activeBank = effectiveAccounts.filter {
            it.resolvedType() == FinancialAccountType.BANK && !it.archived
        }
        return activeBank.firstOrNull { it.defaultQuickPay }
            ?: activeBank.firstOrNull()
            ?: effectiveAccounts.firstOrNull { it.resolvedType() == FinancialAccountType.BANK }
            ?: FinancialAccount(
                id = DEFAULT_BANK_ACCOUNT_ID,
                name = "Kas Bank Utama",
                accountType = FinancialAccountType.BANK.name,
                bankName = "Kas Bank Utama",
                defaultQuickPay = true
            )
    }

    private class MutableAccumulator(val account: FinancialAccount) {
        val initial: Double = account.initialBalance.coerceAtLeast(0.0)
        var totalIn: Double = 0.0
        var totalOut: Double = 0.0
    }

    fun computeAccountBalances(
        storedAccounts: List<FinancialAccount>,
        profile: BusinessProfile,
        purchases: List<WeighingTransaction>,
        sales: List<SalesTransaction>,
        expenses: List<ExpenseEntry>,
        debtEntries: List<DebtLedgerEntry>,
        cashJournals: List<CashJournalEntry>,
        nonOperationalEntries: List<NonOperationalEntry> = emptyList(),
        storeSales: List<StoreSale> = emptyList(),
        storePurchases: List<StorePurchase> = emptyList()
    ): MultiAccountFinancialSnapshot {
        val effective = resolveEffectiveAccounts(storedAccounts, profile)
        val defaultCash = resolveDefaultCashAccount(effective)
        val defaultBank = resolveDefaultBankAccount(effective)

        val accumulators = linkedMapOf<String, MutableAccumulator>()
        effective.forEach { acc ->
            val key = acc.id.ifBlank { "${acc.accountType}_${acc.name}" }
            accumulators[key] = MutableAccumulator(acc.copy(id = key))
        }

        fun resolveTargetId(preferredId: String, fallbackId: String): String {
            val clean = preferredId.trim()
            return if (clean.isNotEmpty() && clean in accumulators) clean else fallbackId
        }

        fun resolveJournalFallbackId(accountScope: CashJournalAccount): String = when (accountScope) {
            CashJournalAccount.BANK -> defaultBank.id
            CashJournalAccount.STAFF_ECERAN ->
                effective.firstOrNull { it.resolvedType() == FinancialAccountType.STAFF_ECERAN && !it.archived }?.id
                    ?: defaultCash.id
            else -> defaultCash.id
        }

        // 1. Purchase outflows
        purchases.forEach { tx ->
            if (tx.paymentAllocations.isNotEmpty()) {
                tx.paymentAllocations.forEach { alloc ->
                    if (alloc.amount > 0.0001) {
                        val fallback = if (alloc.isBank) defaultBank.id else defaultCash.id
                        val id = resolveTargetId(alloc.accountId, fallback)
                        accumulators[id]?.let { it.totalOut += alloc.amount }
                    }
                }
            } else {
                if (tx.cashPaid > 0.0001) {
                    val id = resolveTargetId(tx.cashAccountId, defaultCash.id)
                    accumulators[id]?.let { it.totalOut += tx.cashPaid }
                }
                if (tx.bankPaid > 0.0001) {
                    val id = resolveTargetId(tx.bankAccountId, defaultBank.id)
                    accumulators[id]?.let { it.totalOut += tx.bankPaid }
                }
            }
        }

        // 2. Sales inflows
        sales.forEach { sale ->
            if (sale.paymentAllocations.isNotEmpty()) {
                sale.paymentAllocations.forEach { alloc ->
                    if (alloc.amount > 0.0001) {
                        val fallback = if (alloc.isBank) defaultBank.id else defaultCash.id
                        val id = resolveTargetId(alloc.accountId, fallback)
                        accumulators[id]?.let { it.totalIn += alloc.amount }
                    }
                }
            } else {
                if (sale.cashReceived > 0.0001) {
                    val id = resolveTargetId(sale.cashAccountId, defaultCash.id)
                    accumulators[id]?.let { it.totalIn += sale.cashReceived }
                }
                if (sale.bankReceived > 0.0001) {
                    val id = resolveTargetId(sale.bankAccountId, defaultBank.id)
                    accumulators[id]?.let { it.totalIn += sale.bankReceived }
                }
            }
        }

        // 3. Expense outflows (skip non-cash inventory loss adjustments so Cash/Bank stays intact)
        expenses.forEach { exp ->
            if (exp.isNonCashExpense) return@forEach
            val amt = exp.amount.coerceAtLeast(0.0)
            if (amt > 0.0001) {
                val fallback = if (exp.resolvedPaymentMethod() == PaymentMethod.BANK) defaultBank.id else defaultCash.id
                val id = resolveTargetId(exp.accountId, fallback)
                accumulators[id]?.let { it.totalOut += amt }
            }
        }

        // 4. Debt inflows/outflows
        debtEntries.forEach { debt ->
            val amt = debt.amount.coerceAtLeast(0.0)
            if (amt > 0.0001) {
                val fallback = if (debt.resolvedPaymentMethod() == PaymentMethod.BANK) defaultBank.id else defaultCash.id
                val id = resolveTargetId(debt.accountId, fallback)
                val isInflow = debt.resolvedEntryType().isCashInflow
                accumulators[id]?.let {
                    if (isInflow) it.totalIn += amt else it.totalOut += amt
                }
            }
        }

        // 5. Cash Journals (transfers, INCOME_OTHER, capital, owner draw, adjustments)
        var totalOtherIncome = 0.0
        var totalOtherIncomeCash = 0.0
        var totalOtherIncomeBank = 0.0

        cashJournals.forEach { journal ->
            val amt = journal.amount.coerceAtLeast(0.0)
            if (amt <= 0.0001) return@forEach
            val type = journal.resolvedEntryType()
            when (type) {
                CashJournalType.BANK_TO_CASH -> {
                    val fromId = resolveTargetId(journal.fromAccountId, defaultBank.id)
                    val toId = resolveTargetId(journal.toAccountId, defaultCash.id)
                    accumulators[fromId]?.let { it.totalOut += amt }
                    accumulators[toId]?.let { it.totalIn += amt }
                }

                CashJournalType.CASH_TO_BANK -> {
                    val fromId = resolveTargetId(journal.fromAccountId, defaultCash.id)
                    val toId = resolveTargetId(journal.toAccountId, defaultBank.id)
                    accumulators[fromId]?.let { it.totalOut += amt }
                    accumulators[toId]?.let { it.totalIn += amt }
                }

                CashJournalType.ACCOUNT_TRANSFER -> {
                    val fromId = resolveTargetId(journal.fromAccountId, defaultCash.id)
                    val toId = resolveTargetId(journal.toAccountId, defaultBank.id)
                    if (fromId != toId) {
                        accumulators[fromId]?.let { it.totalOut += amt }
                        accumulators[toId]?.let { it.totalIn += amt }
                    }
                }

                CashJournalType.INCOME_OTHER -> {
                    val fallback = resolveJournalFallbackId(journal.resolvedAccount())
                    val targetId = resolveTargetId(journal.toAccountId, fallback)
                    val targetAcc = accumulators[targetId]
                    targetAcc?.let { it.totalIn += amt }
                    totalOtherIncome += amt
                    if (targetAcc?.account?.resolvedType() == FinancialAccountType.BANK) {
                        totalOtherIncomeBank += amt
                    } else {
                        totalOtherIncomeCash += amt
                    }
                }

                CashJournalType.CAPITAL_IN,
                CashJournalType.ADJUSTMENT_IN -> {
                    val fallback = resolveJournalFallbackId(journal.resolvedAccount())
                    val targetId = resolveTargetId(journal.toAccountId, fallback)
                    accumulators[targetId]?.let { it.totalIn += amt }
                }

                CashJournalType.OWNER_DRAW,
                CashJournalType.ADJUSTMENT_OUT -> {
                    val fallback = resolveJournalFallbackId(journal.resolvedAccount())
                    val sourceId = resolveTargetId(
                        journal.fromAccountId.ifBlank { journal.toAccountId },
                        fallback
                    )
                    accumulators[sourceId]?.let { it.totalOut += amt }
                }
            }
        }

        // 6. Module 2: Non-Operational Entries (CAPEX, Prive, and Personal paid from business Cash/Bank)
        // Personal entries funded from PERSONAL_WALLET never touch business accounts.
        nonOperationalEntries.forEach { entry ->
            val amt = entry.amount.coerceAtLeast(0.0)
            if (amt <= 0.0001 || !entry.affectsBusinessAccounts) return@forEach
            val fallback = if (entry.resolvedFundingSource() == NonOperationalFundingSource.BANK) {
                defaultBank.id
            } else {
                defaultCash.id
            }
            val sourceId = resolveTargetId(entry.accountId, fallback)
            accumulators[sourceId]?.let { it.totalOut += amt }
        }

        // 7. Module 3: Approved Store Sales inflows
        storeSales.filter { it.isApproved }.forEach { sale ->
            if (sale.paymentAllocations.isNotEmpty()) {
                sale.paymentAllocations.forEach { alloc ->
                    if (alloc.amount > 0.0001) {
                        val fallback = if (alloc.isBank) defaultBank.id else defaultCash.id
                        val id = resolveTargetId(alloc.accountId, fallback)
                        accumulators[id]?.let { it.totalIn += alloc.amount }
                    }
                }
            } else {
                if (sale.cashReceived > 0.0001) {
                    val id = resolveTargetId(sale.cashAccountId, defaultCash.id)
                    accumulators[id]?.let { it.totalIn += sale.cashReceived }
                }
                if (sale.bankReceived > 0.0001) {
                    val id = resolveTargetId(sale.bankAccountId, defaultBank.id)
                    accumulators[id]?.let { it.totalIn += sale.bankReceived }
                }
            }
        }

        // 8. Module 3: Store Stock Purchase outflows
        storePurchases.forEach { purchase ->
            if (purchase.paymentAllocations.isNotEmpty()) {
                purchase.paymentAllocations.forEach { alloc ->
                    if (alloc.amount > 0.0001) {
                        val fallback = if (alloc.isBank) defaultBank.id else defaultCash.id
                        val id = resolveTargetId(alloc.accountId, fallback)
                        accumulators[id]?.let { it.totalOut += alloc.amount }
                    }
                }
            } else {
                if (purchase.cashPaid > 0.0001) {
                    val id = resolveTargetId(purchase.cashAccountId, defaultCash.id)
                    accumulators[id]?.let { it.totalOut += purchase.cashPaid }
                }
                if (purchase.bankPaid > 0.0001) {
                    val id = resolveTargetId(purchase.bankAccountId, defaultBank.id)
                    accumulators[id]?.let { it.totalOut += purchase.bankPaid }
                }
            }
        }

        val summaries = accumulators.values.map { acc ->
            AccountBalanceSummary(
                account = acc.account,
                initialBalance = acc.initial,
                totalIn = acc.totalIn,
                totalOut = acc.totalOut,
                currentBalance = acc.initial + acc.totalIn - acc.totalOut
            )
        }

        val allCash = summaries.filter { it.account.resolvedType() == FinancialAccountType.CASH }
        val allBank = summaries.filter { it.account.resolvedType() == FinancialAccountType.BANK }
        val allStaff = summaries.filter { it.account.resolvedType() == FinancialAccountType.STAFF_ECERAN }

        val activeCash = allCash.filter { !it.account.archived }
        val activeBank = allBank.filter { !it.account.archived }
        val activeStaff = allStaff.filter { !it.account.archived }

        return MultiAccountFinancialSnapshot(
            allAccountSummaries = summaries,
            cashAccounts = activeCash,
            bankAccounts = activeBank,
            staffEceranAccounts = activeStaff,
            defaultCashAccount = summaries.firstOrNull { it.account.id == defaultCash.id } ?: activeCash.firstOrNull(),
            defaultBankAccount = summaries.firstOrNull { it.account.id == defaultBank.id } ?: activeBank.firstOrNull(),
            totalCashBalance = allCash.sumOf { it.currentBalance },
            totalBankBalance = allBank.sumOf { it.currentBalance },
            totalStaffEceranBalance = allStaff.sumOf { it.currentBalance },
            totalInitialCash = allCash.sumOf { it.initialBalance },
            totalInitialBank = allBank.sumOf { it.initialBalance },
            totalInitialStaffEceran = allStaff.sumOf { it.initialBalance },
            totalOtherIncome = totalOtherIncome,
            totalOtherIncomeCash = totalOtherIncomeCash,
            totalOtherIncomeBank = totalOtherIncomeBank
        )
    }

    private data class RawEntry(
        val id: String,
        val dateMillis: Long,
        val tieOrder: Int,
        val category: CashMutationCategory,
        val title: String,
        val subtitle: String,
        val amountIn: Double,
        val amountOut: Double,
        val sourceJournal: CashJournalEntry? = null
    )

    /**
     * Builds chronological running-balance mutations for either a single accountId
     * OR a whole category (CASH / BANK / STAFF_ECERAN).
     */
    fun buildMutationsReport(
        filterAccountId: String?,
        filterType: FinancialAccountType,
        storedAccounts: List<FinancialAccount>,
        profile: BusinessProfile,
        purchases: List<WeighingTransaction>,
        sales: List<SalesTransaction>,
        expenses: List<ExpenseEntry>,
        debtEntries: List<DebtLedgerEntry>,
        cashJournals: List<CashJournalEntry>,
        nonOperationalEntries: List<NonOperationalEntry> = emptyList(),
        storeSales: List<StoreSale> = emptyList(),
        storePurchases: List<StorePurchase> = emptyList()
    ): SpecificAccountMutationReport {
        val effective = resolveEffectiveAccounts(storedAccounts, profile)
        val defaultCash = resolveDefaultCashAccount(effective)
        val defaultBank = resolveDefaultBankAccount(effective)
        val accountMap = effective.associateBy { it.id }

        fun resolveTargetId(preferredId: String, fallbackId: String): String {
            val clean = preferredId.trim()
            return if (clean.isNotEmpty() && clean in accountMap) clean else fallbackId
        }

        fun matchesScope(accountId: String): Boolean {
            if (!filterAccountId.isNullOrBlank()) return accountId == filterAccountId
            val acc = accountMap[accountId] ?: return false
            return acc.resolvedType() == filterType
        }

        fun accountTag(accountId: String, storedName: String): String {
            val resolved = accountMap[accountId]?.name?.ifBlank { storedName } ?: storedName
            return resolved.ifBlank { "" }
        }

        val scopedAccounts = if (!filterAccountId.isNullOrBlank()) {
            listOfNotNull(accountMap[filterAccountId])
        } else {
            effective.filter { it.resolvedType() == filterType }
        }

        val initialBalance = scopedAccounts.sumOf { it.initialBalance.coerceAtLeast(0.0) }
        val movements = mutableListOf<RawEntry>()

        // 1. Sales inflows
        sales.forEach { sale ->
            if (sale.paymentAllocations.isNotEmpty()) {
                sale.paymentAllocations.forEachIndexed { idx, alloc ->
                    if (alloc.amount > 0.0001) {
                        val fallback = if (alloc.isBank) defaultBank.id else defaultCash.id
                        val accId = resolveTargetId(alloc.accountId, fallback)
                        if (matchesScope(accId)) {
                            val accName = accountTag(accId, alloc.accountName)
                            val baseSub = "${sale.commodityName} (${Formatters.formatKg(sale.actualSoldKg)})"
                            val detail = alloc.bankTransferDetail.ifBlank {
                                if (accName.isNotEmpty()) "$accName • $baseSub" else baseSub
                            }
                            movements.add(
                                RawEntry(
                                    id = "sale_alloc_${idx}_${sale.id}",
                                    dateMillis = sale.saleDateMillis,
                                    tieOrder = 1,
                                    category = CashMutationCategory.SALES,
                                    title = "Penjualan • ${sale.buyerName}",
                                    subtitle = detail,
                                    amountIn = alloc.amount,
                                    amountOut = 0.0
                                )
                            )
                        }
                    }
                }
            } else {
                if (sale.cashReceived > 0.0001) {
                    val accId = resolveTargetId(sale.cashAccountId, defaultCash.id)
                    if (matchesScope(accId)) {
                        val accName = accountTag(accId, sale.cashAccountName)
                        val baseSub = "${sale.commodityName} (${Formatters.formatKg(sale.actualSoldKg)})"
                        movements.add(
                            RawEntry(
                                id = "sale_cash_${sale.id}",
                                dateMillis = sale.saleDateMillis,
                                tieOrder = 1,
                                category = CashMutationCategory.SALES,
                                title = "Penjualan • ${sale.buyerName}",
                                subtitle = if (accName.isNotEmpty()) "$accName • $baseSub" else baseSub,
                                amountIn = sale.cashReceived,
                                amountOut = 0.0
                            )
                        )
                    }
                }
                if (sale.bankReceived > 0.0001) {
                    val accId = resolveTargetId(sale.bankAccountId, defaultBank.id)
                    if (matchesScope(accId)) {
                        val detail = sale.bankTransferDetail.ifBlank {
                            val accName = accountTag(accId, sale.bankAccountName)
                            "$accName • ${sale.commodityName} (${Formatters.formatKg(sale.actualSoldKg)})"
                        }
                        movements.add(
                            RawEntry(
                                id = "sale_bank_${sale.id}",
                                dateMillis = sale.saleDateMillis,
                                tieOrder = 1,
                                category = CashMutationCategory.SALES,
                                title = "Penjualan • ${sale.buyerName}",
                                subtitle = detail,
                                amountIn = sale.bankReceived,
                                amountOut = 0.0
                            )
                        )
                    }
                }
            }
        }

        // 2. Purchase outflows
        purchases.forEach { tx ->
            if (tx.paymentAllocations.isNotEmpty()) {
                tx.paymentAllocations.forEachIndexed { idx, alloc ->
                    if (alloc.amount > 0.0001) {
                        val fallback = if (alloc.isBank) defaultBank.id else defaultCash.id
                        val accId = resolveTargetId(alloc.accountId, fallback)
                        if (matchesScope(accId)) {
                            val accName = accountTag(accId, alloc.accountName)
                            val baseSub = "${tx.commodityName} (${Formatters.formatKg(tx.netWeightKg)})"
                            val detail = alloc.bankTransferDetail.ifBlank {
                                if (accName.isNotEmpty()) "$accName • $baseSub" else baseSub
                            }
                            movements.add(
                                RawEntry(
                                    id = "purchase_alloc_${idx}_${tx.id}",
                                    dateMillis = tx.transactionDateMillis,
                                    tieOrder = 2,
                                    category = CashMutationCategory.PURCHASE,
                                    title = "Pembelian • ${tx.sellerName}",
                                    subtitle = detail,
                                    amountIn = 0.0,
                                    amountOut = alloc.amount
                                )
                            )
                        }
                    }
                }
            } else {
                if (tx.cashPaid > 0.0001) {
                    val accId = resolveTargetId(tx.cashAccountId, defaultCash.id)
                    if (matchesScope(accId)) {
                        val accName = accountTag(accId, tx.cashAccountName)
                        val baseSub = "${tx.commodityName} (${Formatters.formatKg(tx.netWeightKg)})"
                        movements.add(
                            RawEntry(
                                id = "purchase_cash_${tx.id}",
                                dateMillis = tx.transactionDateMillis,
                                tieOrder = 2,
                                category = CashMutationCategory.PURCHASE,
                                title = "Pembelian • ${tx.sellerName}",
                                subtitle = if (accName.isNotEmpty()) "$accName • $baseSub" else baseSub,
                                amountIn = 0.0,
                                amountOut = tx.cashPaid
                            )
                        )
                    }
                }
                if (tx.bankPaid > 0.0001) {
                    val accId = resolveTargetId(tx.bankAccountId, defaultBank.id)
                    if (matchesScope(accId)) {
                        val detail = tx.bankTransferDetail.ifBlank {
                            val accName = accountTag(accId, tx.bankAccountName)
                            "$accName • ${tx.commodityName} (${Formatters.formatKg(tx.netWeightKg)})"
                        }
                        movements.add(
                            RawEntry(
                                id = "purchase_bank_${tx.id}",
                                dateMillis = tx.transactionDateMillis,
                                tieOrder = 2,
                                category = CashMutationCategory.PURCHASE,
                                title = "Pembelian • ${tx.sellerName}",
                                subtitle = detail,
                                amountIn = 0.0,
                                amountOut = tx.bankPaid
                            )
                        )
                    }
                }
            }
        }

        // 3. Expenses
        expenses.forEach { exp ->
            if (exp.amount > 0.0001) {
                val fallback = if (exp.resolvedPaymentMethod() == PaymentMethod.BANK) defaultBank.id else defaultCash.id
                val accId = resolveTargetId(exp.accountId, fallback)
                if (matchesScope(accId)) {
                    val accName = accountTag(accId, exp.accountName)
                    val noteText = exp.note.ifBlank { "Biaya operasional" }
                    movements.add(
                        RawEntry(
                            id = "expense_${exp.id}",
                            dateMillis = exp.expenseDateMillis,
                            tieOrder = 3,
                            category = CashMutationCategory.EXPENSE,
                            title = "Pengeluaran • ${exp.categoryName}",
                            subtitle = if (accName.isNotEmpty()) "$accName • $noteText" else noteText,
                            amountIn = 0.0,
                            amountOut = exp.amount
                        )
                    )
                }
            }
        }

        // 4. Debt ledger
        debtEntries.forEach { debt ->
            if (debt.amount > 0.0001) {
                val fallback = if (debt.resolvedPaymentMethod() == PaymentMethod.BANK) defaultBank.id else defaultCash.id
                val accId = resolveTargetId(debt.accountId, fallback)
                if (matchesScope(accId)) {
                    val entryType = debt.resolvedEntryType()
                    val accName = accountTag(accId, debt.accountName)
                    val defaultSub = debt.bankTransferDetail.ifBlank {
                        debt.note.ifBlank { entryType.simplifiedDetailLabel }
                    }
                    movements.add(
                        RawEntry(
                            id = "debt_${debt.id}",
                            dateMillis = debt.entryDateMillis,
                            tieOrder = 4,
                            category = CashMutationCategory.DEBT,
                            title = "${entryType.simplifiedActionLabel} • ${debt.contactName}",
                            subtitle = if (accName.isNotEmpty() && !defaultSub.contains(accName)) "$accName • $defaultSub" else defaultSub,
                            amountIn = if (entryType.isCashInflow) debt.amount else 0.0,
                            amountOut = if (entryType.isCashInflow) 0.0 else debt.amount
                        )
                    )
                }
            }
        }

        // 5. Cash Journals
        cashJournals.forEach { journal ->
            val amt = journal.amount.coerceAtLeast(0.0)
            if (amt <= 0.0001) return@forEach
            val type = journal.resolvedEntryType()

            fun fallbackForScope(scope: CashJournalAccount): String = when (scope) {
                CashJournalAccount.BANK -> defaultBank.id
                CashJournalAccount.STAFF_ECERAN ->
                    effective.firstOrNull { it.resolvedType() == FinancialAccountType.STAFF_ECERAN && !it.archived }?.id
                        ?: defaultCash.id
                else -> defaultCash.id
            }

            when (type) {
                CashJournalType.BANK_TO_CASH,
                CashJournalType.CASH_TO_BANK,
                CashJournalType.ACCOUNT_TRANSFER -> {
                    val fromFallback = if (type == CashJournalType.BANK_TO_CASH) defaultBank.id else defaultCash.id
                    val toFallback = if (type == CashJournalType.BANK_TO_CASH) defaultCash.id else defaultBank.id
                    val fromId = resolveTargetId(journal.fromAccountId, fromFallback)
                    val toId = resolveTargetId(journal.toAccountId, toFallback)
                    val fromName = accountTag(fromId, journal.fromAccountName).ifBlank { "Akun Asal" }
                    val toName = accountTag(toId, journal.toAccountName).ifBlank { "Akun Tujuan" }
                    val fromInScope = matchesScope(fromId)
                    val toInScope = matchesScope(toId)
                    val baseTitle = "Pindah Saldo: $fromName → $toName"

                    if (fromInScope && !toInScope) {
                        movements.add(
                            RawEntry(
                                id = "journal_out_${journal.id}",
                                dateMillis = journal.entryDateMillis,
                                tieOrder = 5,
                                category = CashMutationCategory.JOURNAL,
                                title = baseTitle,
                                subtitle = journal.note.ifBlank { "Keluar dari $fromName ke $toName" },
                                amountIn = 0.0,
                                amountOut = amt,
                                sourceJournal = journal
                            )
                        )
                    } else if (toInScope && !fromInScope) {
                        movements.add(
                            RawEntry(
                                id = "journal_in_${journal.id}",
                                dateMillis = journal.entryDateMillis,
                                tieOrder = 5,
                                category = CashMutationCategory.JOURNAL,
                                title = baseTitle,
                                subtitle = journal.note.ifBlank { "Masuk ke $toName dari $fromName" },
                                amountIn = amt,
                                amountOut = 0.0,
                                sourceJournal = journal
                            )
                        )
                    } else if (fromInScope && toInScope && filterAccountId.isNullOrBlank()) {
                        // Internal transfer between two accounts of the same category (e.g., Brankas -> Uang Kecil):
                        // Show both legs or neutral note so user can inspect & edit/delete it!
                        movements.add(
                            RawEntry(
                                id = "journal_int_${journal.id}",
                                dateMillis = journal.entryDateMillis,
                                tieOrder = 5,
                                category = CashMutationCategory.JOURNAL,
                                title = "$baseTitle (Internal)",
                                subtitle = journal.note.ifBlank { "Pemindahan internal ${Formatters.formatRupiah(amt)}" },
                                amountIn = amt,
                                amountOut = amt,
                                sourceJournal = journal
                            )
                        )
                    }
                }

                CashJournalType.INCOME_OTHER,
                CashJournalType.CAPITAL_IN,
                CashJournalType.ADJUSTMENT_IN -> {
                    val targetId = resolveTargetId(journal.toAccountId, fallbackForScope(journal.resolvedAccount()))
                    if (matchesScope(targetId)) {
                        val accName = accountTag(targetId, journal.toAccountName)
                        val titleText = if (type == CashJournalType.INCOME_OTHER && journal.incomeCategory.isNotBlank()) {
                            "Pemasukan • ${journal.incomeCategory}"
                        } else {
                            type.title
                        }
                        val subText = journal.note.ifBlank { accName.ifBlank { type.shortLabel } }
                        movements.add(
                            RawEntry(
                                id = "journal_${journal.id}",
                                dateMillis = journal.entryDateMillis,
                                tieOrder = 5,
                                category = CashMutationCategory.JOURNAL,
                                title = titleText,
                                subtitle = if (accName.isNotEmpty() && !subText.contains(accName)) "$accName • $subText" else subText,
                                amountIn = amt,
                                amountOut = 0.0,
                                sourceJournal = journal
                            )
                        )
                    }
                }

                CashJournalType.OWNER_DRAW,
                CashJournalType.ADJUSTMENT_OUT -> {
                    val sourceId = resolveTargetId(
                        journal.fromAccountId.ifBlank { journal.toAccountId },
                        fallbackForScope(journal.resolvedAccount())
                    )
                    if (matchesScope(sourceId)) {
                        val accName = accountTag(sourceId, journal.fromAccountName.ifBlank { journal.toAccountName })
                        val subText = journal.note.ifBlank { accName.ifBlank { type.shortLabel } }
                        movements.add(
                            RawEntry(
                                id = "journal_${journal.id}",
                                dateMillis = journal.entryDateMillis,
                                tieOrder = 5,
                                category = CashMutationCategory.JOURNAL,
                                title = type.title,
                                subtitle = if (accName.isNotEmpty() && !subText.contains(accName)) "$accName • $subText" else subText,
                                amountIn = 0.0,
                                amountOut = amt,
                                sourceJournal = journal
                            )
                        )
                    }
                }
            }
        }

        // 6. Module 2: Non-Operational outflows (CAPEX, Prive, Business-funded Personal)
        nonOperationalEntries.forEach { entry ->
            val amt = entry.amount.coerceAtLeast(0.0)
            if (amt <= 0.0001 || !entry.affectsBusinessAccounts) return@forEach
            val fallback = if (entry.resolvedFundingSource() == NonOperationalFundingSource.BANK) {
                defaultBank.id
            } else {
                defaultCash.id
            }
            val sourceId = resolveTargetId(entry.accountId, fallback)
            if (matchesScope(sourceId)) {
                val accName = accountTag(sourceId, entry.accountName)
                val typeLabel = entry.resolvedType().shortLabel
                val detail = entry.note.ifBlank {
                    entry.assetCategory.ifBlank { entry.resolvedType().label }
                }
                movements.add(
                    RawEntry(
                        id = "nonop_${entry.id}",
                        dateMillis = entry.entryDateMillis,
                        tieOrder = 6,
                        category = CashMutationCategory.JOURNAL,
                        title = "[$typeLabel] • ${entry.title}",
                        subtitle = if (accName.isNotEmpty()) "$accName • $detail" else detail,
                        amountIn = 0.0,
                        amountOut = amt
                    )
                )
            }
        }

        // 7. Module 3: Approved Store Sales inflows
        storeSales.filter { it.isApproved }.forEach { sale ->
            if (sale.paymentAllocations.isNotEmpty()) {
                sale.paymentAllocations.forEachIndexed { idx, alloc ->
                    if (alloc.amount > 0.0001) {
                        val fallback = if (alloc.isBank) defaultBank.id else defaultCash.id
                        val accId = resolveTargetId(alloc.accountId, fallback)
                        if (matchesScope(accId)) {
                            val accName = accountTag(accId, alloc.accountName)
                            val baseSub = "${sale.orderNumber} • ${sale.items.size} item"
                            val detail = alloc.bankTransferDetail.ifBlank {
                                if (accName.isNotEmpty()) "$accName • $baseSub" else baseSub
                            }
                            movements.add(
                                RawEntry(
                                    id = "storesale_alloc_${idx}_${sale.id}",
                                    dateMillis = sale.saleDateMillis,
                                    tieOrder = 1,
                                    category = CashMutationCategory.SALES,
                                    title = "[Toko Barang] Penjualan • ${sale.customerName}",
                                    subtitle = detail,
                                    amountIn = alloc.amount,
                                    amountOut = 0.0
                                )
                            )
                        }
                    }
                }
            } else {
                if (sale.cashReceived > 0.0001) {
                    val accId = resolveTargetId(sale.cashAccountId, defaultCash.id)
                    if (matchesScope(accId)) {
                        val accName = accountTag(accId, sale.cashAccountName)
                        val baseSub = "${sale.orderNumber} • ${sale.items.size} item"
                        movements.add(
                            RawEntry(
                                id = "storesale_cash_${sale.id}",
                                dateMillis = sale.saleDateMillis,
                                tieOrder = 1,
                                category = CashMutationCategory.SALES,
                                title = "[Toko Barang] Penjualan • ${sale.customerName}",
                                subtitle = if (accName.isNotEmpty()) "$accName • $baseSub" else baseSub,
                                amountIn = sale.cashReceived,
                                amountOut = 0.0
                            )
                        )
                    }
                }
                if (sale.bankReceived > 0.0001) {
                    val accId = resolveTargetId(sale.bankAccountId, defaultBank.id)
                    if (matchesScope(accId)) {
                        val detail = sale.bankTransferDetail.ifBlank {
                            val accName = accountTag(accId, sale.bankAccountName)
                            "$accName • ${sale.orderNumber}"
                        }
                        movements.add(
                            RawEntry(
                                id = "storesale_bank_${sale.id}",
                                dateMillis = sale.saleDateMillis,
                                tieOrder = 1,
                                category = CashMutationCategory.SALES,
                                title = "[Toko Barang] Penjualan • ${sale.customerName}",
                                subtitle = detail,
                                amountIn = sale.bankReceived,
                                amountOut = 0.0
                            )
                        )
                    }
                }
            }
        }

        // 8. Module 3: Store Stock Purchase outflows
        storePurchases.forEach { purchase ->
            if (purchase.paymentAllocations.isNotEmpty()) {
                purchase.paymentAllocations.forEachIndexed { idx, alloc ->
                    if (alloc.amount > 0.0001) {
                        val fallback = if (alloc.isBank) defaultBank.id else defaultCash.id
                        val accId = resolveTargetId(alloc.accountId, fallback)
                        if (matchesScope(accId)) {
                            val accName = accountTag(accId, alloc.accountName)
                            val baseSub = "${purchase.items.size} item stok toko"
                            val detail = alloc.bankTransferDetail.ifBlank {
                                if (accName.isNotEmpty()) "$accName • $baseSub" else baseSub
                            }
                            movements.add(
                                RawEntry(
                                    id = "storebuy_alloc_${idx}_${purchase.id}",
                                    dateMillis = purchase.purchaseDateMillis,
                                    tieOrder = 2,
                                    category = CashMutationCategory.PURCHASE,
                                    title = "[Toko Barang] Beli Stok • ${purchase.supplierName}",
                                    subtitle = detail,
                                    amountIn = 0.0,
                                    amountOut = alloc.amount
                                )
                            )
                        }
                    }
                }
            } else {
                if (purchase.cashPaid > 0.0001) {
                    val accId = resolveTargetId(purchase.cashAccountId, defaultCash.id)
                    if (matchesScope(accId)) {
                        val accName = accountTag(accId, purchase.cashAccountName)
                        val baseSub = "${purchase.items.size} item stok toko"
                        movements.add(
                            RawEntry(
                                id = "storebuy_cash_${purchase.id}",
                                dateMillis = purchase.purchaseDateMillis,
                                tieOrder = 2,
                                category = CashMutationCategory.PURCHASE,
                                title = "[Toko Barang] Beli Stok • ${purchase.supplierName}",
                                subtitle = if (accName.isNotEmpty()) "$accName • $baseSub" else baseSub,
                                amountIn = 0.0,
                                amountOut = purchase.cashPaid
                            )
                        )
                    }
                }
                if (purchase.bankPaid > 0.0001) {
                    val accId = resolveTargetId(purchase.bankAccountId, defaultBank.id)
                    if (matchesScope(accId)) {
                        val detail = purchase.bankTransferDetail.ifBlank {
                            val accName = accountTag(accId, purchase.bankAccountName)
                            "$accName • ${purchase.items.size} item stok toko"
                        }
                        movements.add(
                            RawEntry(
                                id = "storebuy_bank_${purchase.id}",
                                dateMillis = purchase.purchaseDateMillis,
                                tieOrder = 2,
                                category = CashMutationCategory.PURCHASE,
                                title = "[Toko Barang] Beli Stok • ${purchase.supplierName}",
                                subtitle = detail,
                                amountIn = 0.0,
                                amountOut = purchase.bankPaid
                            )
                        )
                    }
                }
            }
        }

        val chronological = movements.sortedWith(
            compareBy<RawEntry> { it.dateMillis }.thenBy { it.tieOrder }.thenBy { it.id }
        )

        var running = initialBalance
        var totalIn = 0.0
        var totalOut = 0.0

        val rows = chronological.map { m ->
            val netInternal = m.amountIn > 0.0 && m.amountOut > 0.0 && kotlin.math.abs(m.amountIn - m.amountOut) < 0.0001
            if (!netInternal) {
                totalIn += m.amountIn
                totalOut += m.amountOut
            }
            running += (m.amountIn - m.amountOut)
            CashMutationRow(
                id = m.id,
                dateMillis = m.dateMillis,
                category = m.category,
                title = m.title,
                subtitle = m.subtitle,
                amountIn = m.amountIn,
                amountOut = m.amountOut,
                runningBalance = running,
                sourceJournal = m.sourceJournal
            )
        }

        val targetAccount = filterAccountId?.let { accountMap[it] }
        val reportTitle = targetAccount?.name ?: "Semua ${filterType.label}"
        val reportSubtitle = if (targetAccount != null) {
            targetAccount.formattedBankIdentity().ifBlank { targetAccount.resolvedType().label }
        } else {
            "${scopedAccounts.count { !it.archived }} akun aktif"
        }

        return SpecificAccountMutationReport(
            title = reportTitle,
            subtitle = reportSubtitle,
            filterAccountId = filterAccountId,
            filterType = filterType,
            initialBalance = initialBalance,
            totalIn = totalIn,
            totalOut = totalOut,
            finalBalance = running,
            rowsNewestFirst = rows.asReversed()
        )
    }

    /**
     * Finds the active optional Staff Eceran cash wallet linked to a specific staff member/device.
     */
    fun findStaffEceranAccount(
        accounts: List<AccountBalanceSummary>,
        staffIdOrDeviceId: String,
        staffName: String = ""
    ): AccountBalanceSummary? {
        val cleanId = staffIdOrDeviceId.trim()
        val cleanName = staffName.trim()
        val activeStaffWallets = accounts.filter {
            it.account.resolvedType() == FinancialAccountType.STAFF_ECERAN && !it.account.archived
        }
        if (cleanId.isNotEmpty()) {
            activeStaffWallets.firstOrNull { it.account.linkedStaffId.equals(cleanId, ignoreCase = true) }
                ?.let { return it }
        }
        if (cleanName.isNotEmpty()) {
            activeStaffWallets.firstOrNull {
                it.account.linkedStaffName.equals(cleanName, ignoreCase = true)
            }?.let { return it }
        }
        return null
    }
}

object TransferDetailFormatter {

    fun formatBankIdentity(
        bankName: String,
        accountNumber: String,
        accountHolderName: String
    ): String = buildString {
        val b = bankName.trim()
        val n = accountNumber.trim()
        val h = accountHolderName.trim()
        if (b.isNotEmpty()) append(b)
        if (n.isNotEmpty()) {
            if (isNotEmpty()) append(" ")
            append("NoRek $n")
        }
        if (h.isNotEmpty()) {
            if (isNotEmpty()) append(" ")
            append("Atas Nama $h")
        }
    }

    /**
     * Purchase / Outflow transfer: Warehouse Bank -> Customer/Supplier Bank
     * Example: "BANK BRI NoRek 012398128 Atas Nama ACO ke BANK BNI NoRek 2139128 Atas Nama BUDI"
     */
    fun buildPurchaseTransferDetail(
        warehouseBank: FinancialAccount?,
        customerBankName: String,
        customerAccountNumber: String,
        customerAccountHolder: String
    ): String {
        val fromPart = warehouseBank?.formattedBankIdentity()?.trim().orEmpty()
        val toPart = formatBankIdentity(customerBankName, customerAccountNumber, customerAccountHolder)
        return when {
            fromPart.isNotEmpty() && toPart.isNotEmpty() -> "$fromPart ke $toPart"
            fromPart.isNotEmpty() -> "Dari $fromPart"
            toPart.isNotEmpty() -> "Ke $toPart"
            else -> ""
        }.take(260)
    }

    /**
     * Sale / Inflow transfer: Buyer Bank -> Warehouse Bank
     * Example: "BANK BNI NoRek 2139128 Atas Nama BUDI ke BANK BRI NoRek 012398128 Atas Nama ACO"
     */
    fun buildSaleTransferDetail(
        warehouseBank: FinancialAccount?,
        customerBankName: String,
        customerAccountNumber: String,
        customerAccountHolder: String
    ): String {
        val fromPart = formatBankIdentity(customerBankName, customerAccountNumber, customerAccountHolder)
        val toPart = warehouseBank?.formattedBankIdentity()?.trim().orEmpty()
        return when {
            fromPart.isNotEmpty() && toPart.isNotEmpty() -> "$fromPart ke $toPart"
            toPart.isNotEmpty() -> "Masuk ke $toPart"
            fromPart.isNotEmpty() -> "Dari $fromPart"
            else -> ""
        }.take(260)
    }
}
