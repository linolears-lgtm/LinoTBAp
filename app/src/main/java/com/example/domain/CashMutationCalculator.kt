package com.example.domain

import com.example.data.model.BusinessProfile
import com.example.data.model.CashJournalEntry
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.ExpenseEntry
import com.example.data.model.PaymentMethod
import com.example.data.model.SalesTransaction
import com.example.data.model.WeighingTransaction

data class CashJournalImpact(
    val cashIn: Double = 0.0,
    val cashOut: Double = 0.0,
    val bankIn: Double = 0.0,
    val bankOut: Double = 0.0
)

enum class CashMutationCategory(val label: String) {
    ALL("Semua"),
    JOURNAL("Jurnal Kas"),
    SALES("Penjualan"),
    PURCHASE("Pembelian"),
    EXPENSE("Pengeluaran"),
    DEBT("Hutang/Piutang")
}

data class CashMutationRow(
    val id: String,
    val dateMillis: Long,
    val category: CashMutationCategory,
    val title: String,
    val subtitle: String,
    val amountIn: Double,
    val amountOut: Double,
    val runningBalance: Double,
    val sourceJournal: CashJournalEntry? = null
) {
    val isInflow: Boolean
        get() = amountIn > 0.0
}

data class CashAccountMutationReport(
    val account: PaymentMethod,
    val initialBalance: Double,
    val totalIn: Double,
    val totalOut: Double,
    val finalBalance: Double,
    val rowsNewestFirst: List<CashMutationRow>
)

object CashMutationCalculator {

    fun computeJournalImpact(entries: List<CashJournalEntry>): CashJournalImpact {
        var cashIn = 0.0
        var cashOut = 0.0
        var bankIn = 0.0
        var bankOut = 0.0

        entries.forEach { entry ->
            val cDelta = entry.cashDelta()
            if (cDelta > 0.0) cashIn += cDelta else if (cDelta < 0.0) cashOut += -cDelta

            val bDelta = entry.bankDelta()
            if (bDelta > 0.0) bankIn += bDelta else if (bDelta < 0.0) bankOut += -bDelta
        }

        return CashJournalImpact(
            cashIn = cashIn,
            cashOut = cashOut,
            bankIn = bankIn,
            bankOut = bankOut
        )
    }

    private data class RawMovement(
        val id: String,
        val dateMillis: Long,
        val tieBreakOrder: Int,
        val category: CashMutationCategory,
        val title: String,
        val subtitle: String,
        val amountIn: Double,
        val amountOut: Double,
        val sourceJournal: CashJournalEntry? = null
    )

    fun buildAccountMutations(
        account: PaymentMethod,
        profile: BusinessProfile,
        purchases: List<WeighingTransaction>,
        sales: List<SalesTransaction>,
        expenses: List<ExpenseEntry>,
        debtEntries: List<DebtLedgerEntry>,
        cashJournals: List<CashJournalEntry>
    ): CashAccountMutationReport {
        val initialBalance = when (account) {
            PaymentMethod.CASH -> profile.initialCashBalance
            PaymentMethod.BANK -> profile.initialBankBalance
        }

        val movements = mutableListOf<RawMovement>()

        // 1. Sales inflows
        sales.forEach { sale ->
            val amt = if (account == PaymentMethod.CASH) sale.cashReceived else sale.bankReceived
            if (amt > 0.0001) {
                movements.add(
                    RawMovement(
                        id = "sale_${sale.id}",
                        dateMillis = sale.saleDateMillis,
                        tieBreakOrder = 1,
                        category = CashMutationCategory.SALES,
                        title = "Penjualan • ${sale.buyerName}",
                        subtitle = "${sale.commodityName} (${Formatters.formatKg(sale.actualSoldKg)})",
                        amountIn = amt,
                        amountOut = 0.0
                    )
                )
            }
        }

        // 2. Purchase outflows
        purchases.forEach { tx ->
            val amt = if (account == PaymentMethod.CASH) tx.cashPaid else tx.bankPaid
            if (amt > 0.0001) {
                movements.add(
                    RawMovement(
                        id = "purchase_${tx.id}",
                        dateMillis = tx.transactionDateMillis,
                        tieBreakOrder = 2,
                        category = CashMutationCategory.PURCHASE,
                        title = "Pembelian • ${tx.sellerName}",
                        subtitle = "${tx.commodityName} (${Formatters.formatKg(tx.netWeightKg)})",
                        amountIn = 0.0,
                        amountOut = amt
                    )
                )
            }
        }

        // 3. Expense outflows
        expenses.forEach { exp ->
            if (exp.resolvedPaymentMethod() == account && exp.amount > 0.0001) {
                movements.add(
                    RawMovement(
                        id = "expense_${exp.id}",
                        dateMillis = exp.expenseDateMillis,
                        tieBreakOrder = 3,
                        category = CashMutationCategory.EXPENSE,
                        title = "Pengeluaran • ${exp.categoryName}",
                        subtitle = exp.note.ifBlank { "Biaya operasional" },
                        amountIn = 0.0,
                        amountOut = exp.amount
                    )
                )
            }
        }

        // 4. Debt / Bayar / Terima movements
        debtEntries.forEach { debt ->
            if (debt.resolvedPaymentMethod() == account && debt.amount > 0.0001) {
                val entryType = debt.resolvedEntryType()
                val allocCount = debt.parsedNoteAllocations().size
                val defaultSub = if (allocCount > 0) {
                    "${entryType.simplifiedDetailLabel} • $allocCount nota"
                } else {
                    entryType.simplifiedDetailLabel
                }
                movements.add(
                    RawMovement(
                        id = "debt_${debt.id}",
                        dateMillis = debt.entryDateMillis,
                        tieBreakOrder = 4,
                        category = CashMutationCategory.DEBT,
                        title = "${entryType.simplifiedActionLabel} • ${debt.contactName}",
                        subtitle = debt.note.ifBlank { defaultSub },
                        amountIn = if (entryType.isCashInflow) debt.amount else 0.0,
                        amountOut = if (entryType.isCashInflow) 0.0 else debt.amount
                    )
                )
            }
        }

        // 5. Cash Journal entries (transfers, capital, owner draws, adjustments)
        cashJournals.forEach { journal ->
            val delta = if (account == PaymentMethod.CASH) journal.cashDelta() else journal.bankDelta()
            if (kotlin.math.abs(delta) > 0.0001) {
                val type = journal.resolvedEntryType()
                val defaultSubtitle = when (type) {
                    com.example.data.model.CashJournalType.BANK_TO_CASH ->
                        if (account == PaymentMethod.CASH) "Masuk dari Kas Bank" else "Dipindah ke Kas Tunai"
                    com.example.data.model.CashJournalType.CASH_TO_BANK ->
                        if (account == PaymentMethod.BANK) "Masuk dari Kas Tunai" else "Disetor ke Kas Bank"
                    else -> "${type.title} (${journal.resolvedAccount().label})"
                }
                movements.add(
                    RawMovement(
                        id = "journal_${journal.id}",
                        dateMillis = journal.entryDateMillis,
                        tieBreakOrder = 5,
                        category = CashMutationCategory.JOURNAL,
                        title = type.title,
                        subtitle = journal.note.ifBlank { defaultSubtitle },
                        amountIn = if (delta > 0.0) delta else 0.0,
                        amountOut = if (delta < 0.0) -delta else 0.0,
                        sourceJournal = journal
                    )
                )
            }
        }

        // Sort oldest -> newest to compute exact running balance from Initial Balance
        val chronological = movements.sortedWith(
            compareBy<RawMovement> { it.dateMillis }
                .thenBy { it.tieBreakOrder }
                .thenBy { it.id }
        )

        var running = initialBalance
        var totalIn = 0.0
        var totalOut = 0.0

        val computed = chronological.map { m ->
            totalIn += m.amountIn
            totalOut += m.amountOut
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

        return CashAccountMutationReport(
            account = account,
            initialBalance = initialBalance,
            totalIn = totalIn,
            totalOut = totalOut,
            finalBalance = running,
            rowsNewestFirst = computed.asReversed()
        )
    }
}
