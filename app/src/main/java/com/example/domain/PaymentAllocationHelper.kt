package com.example.domain

import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialAccountType
import com.example.data.model.PaymentAllocation
import kotlin.math.roundToLong

data class PaymentAllocationDraft(
    val id: String,
    val accountId: String,
    val accountName: String,
    val accountType: FinancialAccountType,
    val amountText: String = "",
    val bankTransferDetail: String = ""
) {
    val amount: Double
        get() = amountText.filter(Char::isDigit).toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    val isBank: Boolean
        get() = accountType == FinancialAccountType.BANK
}

data class PaymentAllocationSummary(
    val cashTotal: Double = 0.0,
    val bankTotal: Double = 0.0,
    val totalPaid: Double = 0.0,
    val remainingUnpaid: Double = 0.0,
    val overpaidAmount: Double = 0.0,
    val allocations: List<PaymentAllocation> = emptyList(),
    val primaryCashAccountId: String = "",
    val primaryCashAccountName: String = "",
    val primaryBankAccountId: String = "",
    val primaryBankAccountName: String = "",
    val hasAnyBankRow: Boolean = false
) {
    val isOverpaid: Boolean get() = overpaidAmount > 1.0
    val isFullyPaid: Boolean get() = !isOverpaid && remainingUnpaid <= 1.0 && totalPaid > 0.5
}

object PaymentAllocationHelper {

    fun summarize(
        drafts: List<PaymentAllocationDraft>,
        targetInvoiceAmount: Double,
        counterpartyTransferDetailBuilder: ((FinancialAccount?) -> String)? = null,
        accountsById: Map<String, FinancialAccount> = emptyMap()
    ): PaymentAllocationSummary {
        val cleanTarget = targetInvoiceAmount.coerceAtLeast(0.0)
        val nonZeroAllocations = mutableListOf<PaymentAllocation>()
        var cashTotal = 0.0
        var bankTotal = 0.0
        var primaryCashId = ""
        var primaryCashName = ""
        var primaryBankId = ""
        var primaryBankName = ""
        var hasAnyBankRow = false

        drafts.forEach { row ->
            if (row.isBank) hasAnyBankRow = true
            val amt = row.amount
            if (amt > 0.5) {
                val transferDetail = if (row.isBank) {
                    row.bankTransferDetail.ifBlank {
                        counterpartyTransferDetailBuilder?.invoke(accountsById[row.accountId]).orEmpty()
                    }
                } else {
                    ""
                }
                nonZeroAllocations.add(
                    PaymentAllocation(
                        accountId = row.accountId,
                        accountName = row.accountName,
                        accountType = row.accountType.name,
                        amount = amt,
                        bankTransferDetail = transferDetail
                    )
                )
                if (row.isBank) {
                    bankTotal += amt
                    if (primaryBankId.isBlank()) {
                        primaryBankId = row.accountId
                        primaryBankName = row.accountName
                    }
                } else {
                    cashTotal += amt
                    if (primaryCashId.isBlank()) {
                        primaryCashId = row.accountId
                        primaryCashName = row.accountName
                    }
                }
            }
        }

        val totalPaid = cashTotal + bankTotal
        val unpaid = (cleanTarget - totalPaid).coerceAtLeast(0.0)
        val overpaid = (totalPaid - cleanTarget).coerceAtLeast(0.0)

        return PaymentAllocationSummary(
            cashTotal = cashTotal,
            bankTotal = bankTotal,
            totalPaid = totalPaid,
            remainingUnpaid = unpaid,
            overpaidAmount = overpaid,
            allocations = nonZeroAllocations,
            primaryCashAccountId = primaryCashId,
            primaryCashAccountName = primaryCashName,
            primaryBankAccountId = primaryBankId,
            primaryBankAccountName = primaryBankName,
            hasAnyBankRow = hasAnyBankRow
        )
    }

    /**
     * Picks the best next account when the user taps "+ Tambah Metode Bayar":
     * prefers an unused Bank account if Cash is already selected, or any unused active account.
     */
    fun pickNextAccount(
        allAccounts: List<FinancialAccount>,
        existingDrafts: List<PaymentAllocationDraft>
    ): FinancialAccount? {
        val active = allAccounts.filter { !it.archived }
        if (active.isEmpty()) return null
        val usedIds = existingDrafts.map { it.accountId }.toSet()
        val unused = active.filterNot { it.id in usedIds }
        val hasCashAlready = existingDrafts.any { !it.isBank }
        if (hasCashAlready) {
            unused.firstOrNull { it.resolvedType() == FinancialAccountType.BANK }?.let { return it }
        }
        return unused.firstOrNull()
            ?: active.firstOrNull { it.resolvedType() == FinancialAccountType.BANK }
            ?: active.firstOrNull()
    }

    fun buildSingleRow(
        account: FinancialAccount?,
        fallbackType: FinancialAccountType,
        amount: Double,
        rowId: String = "pay_1"
    ): PaymentAllocationDraft {
        val accId = account?.id ?: if (fallbackType == FinancialAccountType.BANK) {
            AccountBalanceCalculator.DEFAULT_BANK_ACCOUNT_ID
        } else {
            AccountBalanceCalculator.DEFAULT_CASH_ACCOUNT_ID
        }
        val accName = account?.name?.ifBlank { fallbackType.label } ?: fallbackType.label
        val accType = account?.resolvedType() ?: fallbackType
        return PaymentAllocationDraft(
            id = rowId,
            accountId = accId,
            accountName = accName,
            accountType = accType,
            amountText = if (amount > 0.5) amount.roundToLong().toString() else ""
        )
    }

    fun deriveDisplayDrafts(
        explicitDrafts: List<PaymentAllocationDraft>,
        cashAmount: Double,
        bankAmount: Double,
        selectedCashAccountId: String,
        selectedBankAccountId: String,
        paymentSelection: PaymentFlowSelection,
        allAccounts: List<FinancialAccount>,
        idPrefix: String = "pay"
    ): List<PaymentAllocationDraft> {
        if (explicitDrafts.isNotEmpty()) return explicitDrafts
        val cashAcc = allAccounts.firstOrNull { it.id == selectedCashAccountId }
            ?: allAccounts.firstOrNull { !it.archived && it.resolvedType() == FinancialAccountType.CASH }
        val bankAcc = allAccounts.firstOrNull { it.id == selectedBankAccountId }
            ?: allAccounts.firstOrNull { !it.archived && it.resolvedType() == FinancialAccountType.BANK }
        val list = mutableListOf<PaymentAllocationDraft>()
        if (cashAmount > 0.5) {
            list.add(buildSingleRow(cashAcc, FinancialAccountType.CASH, cashAmount, "${idPrefix}_cash"))
        }
        if (bankAmount > 0.5) {
            list.add(buildSingleRow(bankAcc, FinancialAccountType.BANK, bankAmount, "${idPrefix}_bank"))
        }
        if (list.isEmpty()) {
            val isBank = paymentSelection == PaymentFlowSelection.FULL_BANK
            list.add(
                buildSingleRow(
                    account = if (isBank) bankAcc else cashAcc,
                    fallbackType = if (isBank) FinancialAccountType.BANK else FinancialAccountType.CASH,
                    amount = 0.0,
                    rowId = "${idPrefix}_empty"
                )
            )
        }
        return list
    }

    /**
     * Computes exact Rp 1.000 rounding result for Kasir Toko.
     * Example: 10.250 -> DOWN = 10.000 (-250), UP = 11.000 (+750), NONE = 10.250 (0).
     */
    fun applyKasirThousandRounding(
        rawSubtotal: Double,
        mode: ThousandRoundingMode
    ): Pair<Double, Double> {
        val rounded = CommodityRules.applyThousandRounding(rawSubtotal, mode)
        val delta = rounded - rawSubtotal
        return rounded to delta
    }
}
