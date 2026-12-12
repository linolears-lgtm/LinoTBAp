package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CustomerContact
import com.example.data.model.DeductionType
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialAccountType
import com.example.data.model.PaymentAllocation
import com.example.data.model.SalesTransaction
import com.example.data.model.WeighingSaleDraft
import com.example.data.model.WeighingTransaction
import com.example.domain.CommodityRules
import com.example.domain.FifoCalculationResult
import com.example.domain.FifoCalculator
import com.example.domain.Formatters
import com.example.domain.MultiAccountFinancialSnapshot
import com.example.domain.PaymentAllocationDraft
import com.example.domain.PaymentAllocationHelper
import com.example.domain.PaymentFlowSelection
import com.example.domain.ThousandRoundingMode
import com.example.domain.TransferDetailFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

data class SalesUiState(
    val saleDateMillis: Long = System.currentTimeMillis(),
    val buyerName: String = "",
    val commodityName: String = "Cengkeh",
    val stockSoldInput: String = "",
    val actualSoldInput: String = "",
    val sellPricePerKgInput: String = "",
    val roundingMode: ThousandRoundingMode = ThousandRoundingMode.NONE,
    val balanceOffsetInput: String = "",
    val cashReceivedInput: String = "",
    val bankReceivedInput: String = "",
    val selectedCashAccountId: String = "",
    val selectedCashAccountName: String = "",
    val selectedBankAccountId: String = "",
    val selectedBankAccountName: String = "",
    val selectedBankAccount: FinancialAccount? = null,
    val counterpartyBankName: String = "",
    val counterpartyAccountNumber: String = "",
    val counterpartyAccountHolder: String = "",
    val paymentDrafts: List<PaymentAllocationDraft> = emptyList(),
    val paymentSelection: PaymentFlowSelection = PaymentFlowSelection.UNSELECTED,
    val highlightPaymentSelection: Boolean = false,
    val highlightPriceInput: Boolean = false,
    val purchasesSnapshot: List<WeighingTransaction> = emptyList(),
    val salesSnapshot: List<SalesTransaction> = emptyList(),
    val attachedWeighingDraft: WeighingSaleDraft? = null,
    val attachedDeductionType: DeductionType = DeductionType.PERCENT,
    val attachedDeductionInput: String = "",
    val stockSyncedWithDraftNet: Boolean = true,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val savedSale: SalesTransaction? = null
) {
    val bankTransferDetail: String
        get() = if (bankReceived > 0.5 || paymentSelection == PaymentFlowSelection.FULL_BANK) {
            TransferDetailFormatter.buildSaleTransferDetail(
                warehouseBank = selectedBankAccount,
                customerBankName = counterpartyBankName,
                customerAccountNumber = counterpartyAccountNumber,
                customerAccountHolder = counterpartyAccountHolder
            )
        } else {
            ""
        }
    val stockSoldKg: Double
        get() = CommodityRules.parseDecimalInput(stockSoldInput)

    val actualSoldKg: Double
        get() = CommodityRules.parseDecimalInput(actualSoldInput)

    /**
     * Variance = Berat Jual Asli - Jual Stok.
     * Negative means Penyusutan (kurang), Positive means Kelebihan (lebih).
     * Never modifies remaining stock; strictly informational/tracked.
     */
    val varianceKg: Double
        get() = if (stockSoldKg > 0.0 || actualSoldKg > 0.0) actualSoldKg - stockSoldKg else 0.0

    val sellPricePerKg: Double
        get() = CommodityRules.parseDecimalInput(sellPricePerKgInput)

    val subtotalRevenue: Double
        get() = actualSoldKg * sellPricePerKg

    val totalRevenue: Double
        get() = CommodityRules.applyThousandRounding(subtotalRevenue, roundingMode)

    val roundingAdjustment: Double
        get() = totalRevenue - subtotalRevenue

    val fifoResult: FifoCalculationResult
        get() = FifoCalculator.calculateFifoForSale(
            commodityName = commodityName,
            stockSoldKg = stockSoldKg,
            purchases = purchasesSnapshot,
            existingSales = salesSnapshot
        )

    val availableStockKg: Double
        get() = fifoResult.availableBeforeSaleKg

    val availableStockValueRp: Double
        get() = fifoResult.availableBeforeSaleValueRp

    val availableAvgCostPerKg: Double
        get() = fifoResult.availableAverageCostPerKg

    val fifoCostTotal: Double
        get() = fifoResult.totalCost

    val selectedAvgCostPerKg: Double
        get() = fifoResult.averageSelectedCostPerKg

    val profitAmount: Double
        get() = totalRevenue - fifoCostTotal

    val balanceOffset: Double
        get() {
            val raw = CommodityRules.parseDecimalInput(balanceOffsetInput).coerceAtLeast(0.0)
            return if (totalRevenue > 0.0) raw.coerceAtMost(totalRevenue) else raw
        }

    val remainingAfterOffset: Double
        get() = (totalRevenue - balanceOffset).coerceAtLeast(0.0)

    val cashReceived: Double
        get() = if (paymentDrafts.isNotEmpty()) {
            paymentDrafts.filterNot { it.isBank }.sumOf { it.amount }
        } else {
            CommodityRules.parseDecimalInput(cashReceivedInput)
        }

    val bankReceived: Double
        get() = if (paymentDrafts.isNotEmpty()) {
            paymentDrafts.filter { it.isBank }.sumOf { it.amount }
        } else {
            CommodityRules.parseDecimalInput(bankReceivedInput)
        }

    val totalReceived: Double
        get() = cashReceived + bankReceived

    val unpaidAmount: Double
        get() = (totalRevenue - totalReceived - balanceOffset).coerceAtLeast(0.0)

    val overpaidAmount: Double
        get() = (totalReceived + balanceOffset - totalRevenue).coerceAtLeast(0.0)

    val needsRoundingWarning: Boolean
        get() = CommodityRules.needsThousandRounding(subtotalRevenue) &&
            roundingMode == ThousandRoundingMode.NONE

    val isPaymentFlowResolved: Boolean
        get() = totalRevenue <= 0.5 ||
            remainingAfterOffset <= 0.5 ||
            paymentSelection != PaymentFlowSelection.UNSELECTED ||
            totalReceived > 0.5
}

class SalesViewModel(
    initialRoundingMode: ThousandRoundingMode = ThousandRoundingMode.NONE
) : ViewModel() {

    private var savedDefaultRoundingMode: ThousandRoundingMode = initialRoundingMode

    private val _uiState = MutableStateFlow(SalesUiState(roundingMode = initialRoundingMode))
    val uiState: StateFlow<SalesUiState> = _uiState.asStateFlow()

    fun syncPreferredRoundingMode(preferred: ThousandRoundingMode?) {
        if (preferred == null || preferred == ThousandRoundingMode.NONE) return
        savedDefaultRoundingMode = preferred
        _uiState.update { state ->
            if (state.roundingMode == ThousandRoundingMode.NONE) {
                state.copy(roundingMode = preferred).syncFullPaymentAmounts()
            } else {
                state
            }
        }
    }

    private fun SalesUiState.syncFullPaymentAmounts(): SalesUiState = when {
        paymentDrafts.isNotEmpty() -> this
        paymentSelection == PaymentFlowSelection.FULL_CASH -> copy(
            cashReceivedInput = Formatters.formatCurrencyForInput(remainingAfterOffset),
            bankReceivedInput = ""
        )
        paymentSelection == PaymentFlowSelection.FULL_BANK -> copy(
            cashReceivedInput = "",
            bankReceivedInput = Formatters.formatCurrencyForInput(remainingAfterOffset)
        )
        else -> this
    }

    fun syncInventoryData(
        purchases: List<WeighingTransaction>,
        sales: List<SalesTransaction>,
        defaultCommodity: String?
    ) {
        _uiState.update { state ->
            state.copy(
                purchasesSnapshot = purchases,
                salesSnapshot = sales,
                commodityName = state.commodityName.ifBlank { defaultCommodity ?: "Cengkeh" }
            )
        }
    }

    fun syncDefaultAccounts(snapshot: MultiAccountFinancialSnapshot) {
        _uiState.update { state ->
            val existingCash = snapshot.cashAccounts.firstOrNull { it.account.id == state.selectedCashAccountId }?.account
            val resolvedCash = existingCash
                ?: snapshot.defaultCashAccount?.account
                ?: snapshot.cashAccounts.firstOrNull()?.account

            val existingBank = snapshot.bankAccounts.firstOrNull { it.account.id == state.selectedBankAccountId }?.account
            val resolvedBank = existingBank
                ?: snapshot.defaultBankAccount?.account
                ?: snapshot.bankAccounts.firstOrNull()?.account

            state.copy(
                selectedCashAccountId = resolvedCash?.id.orEmpty(),
                selectedCashAccountName = resolvedCash?.name.orEmpty(),
                selectedBankAccountId = resolvedBank?.id.orEmpty(),
                selectedBankAccountName = resolvedBank?.name.orEmpty(),
                selectedBankAccount = resolvedBank
            )
        }
    }

    fun selectCashAccount(account: FinancialAccount) {
        _uiState.update {
            it.copy(
                selectedCashAccountId = account.id,
                selectedCashAccountName = account.name
            )
        }
    }

    fun selectBankAccount(account: FinancialAccount) {
        _uiState.update {
            it.copy(
                selectedBankAccountId = account.id,
                selectedBankAccountName = account.name,
                selectedBankAccount = account
            )
        }
    }

    fun prefillCounterpartyBank(contact: CustomerContact?, fallbackName: String) {
        _uiState.update { state ->
            val holder = contact?.bankAccountHolder?.ifBlank { fallbackName.trim() }
                ?: fallbackName.trim()
            state.copy(
                counterpartyBankName = contact?.bankName.orEmpty(),
                counterpartyAccountNumber = contact?.bankAccountNumber.orEmpty(),
                counterpartyAccountHolder = holder
            )
        }
    }

    fun updateCounterpartyBank(
        bankName: String,
        accountNumber: String,
        accountHolder: String
    ) {
        _uiState.update {
            it.copy(
                counterpartyBankName = bankName.take(80),
                counterpartyAccountNumber = accountNumber.take(60),
                counterpartyAccountHolder = accountHolder.take(100)
            )
        }
    }

    fun updateDate(millis: Long) {
        _uiState.update { it.copy(saleDateMillis = millis) }
    }

    fun applyWeighingDraft(draft: WeighingSaleDraft) {
        val netFormatted = formatDecimalForInput(draft.netWeightKg)
        val priceFormatted = if (draft.pricePerKg > 0.0) {
            formatDecimalForInput(draft.pricePerKg)
        } else {
            null
        }
        val deductionFormatted = if (draft.deductionValue > 0.0) {
            formatDecimalForInput(draft.deductionValue)
        } else {
            ""
        }
        _uiState.update { prev ->
            prev.copy(
                saleDateMillis = draft.dateMillis,
                buyerName = draft.partyName.ifBlank { prev.buyerName }.take(100),
                commodityName = draft.commodityName.take(80),
                stockSoldInput = netFormatted,
                actualSoldInput = netFormatted,
                sellPricePerKgInput = priceFormatted ?: prev.sellPricePerKgInput,
                attachedWeighingDraft = draft,
                attachedDeductionType = draft.deductionType,
                attachedDeductionInput = deductionFormatted,
                stockSyncedWithDraftNet = true,
                errorMessage = null,
                savedSale = null
            )
        }
    }

    fun updateAttachedDeductionType(type: DeductionType) {
        recomputeAttachedDraft(type = type, rawInput = _uiState.value.attachedDeductionInput)
    }

    fun updateAttachedDeductionInput(raw: String) {
        val sanitized = CommodityRules.sanitizeDecimalString(raw)
        recomputeAttachedDraft(type = _uiState.value.attachedDeductionType, rawInput = sanitized)
    }

    private fun recomputeAttachedDraft(type: DeductionType, rawInput: String) {
        _uiState.update { state ->
            val draft = state.attachedWeighingDraft ?: return@update state.copy(
                attachedDeductionType = type,
                attachedDeductionInput = rawInput
            )
            val baseAfterSack = (draft.grossWeightKg - draft.autoSackDeductionKg).coerceAtLeast(0.0)
            val dedVal = CommodityRules.parseDecimalInput(rawInput)
            val dedKg = when (type) {
                DeductionType.PERCENT -> (baseAfterSack * (dedVal / 100.0)).coerceIn(0.0, baseAfterSack)
                DeductionType.KG -> dedVal.coerceIn(0.0, baseAfterSack)
            }
            val newNet = (baseAfterSack - dedKg).coerceAtLeast(0.0)
            val updatedDraft = draft.copy(
                deductionType = type,
                deductionValue = dedVal,
                deductionKg = dedKg,
                netWeightKg = newNet
            )
            val netStr = formatDecimalForInput(newNet)
            state.copy(
                attachedWeighingDraft = updatedDraft,
                attachedDeductionType = type,
                attachedDeductionInput = rawInput,
                actualSoldInput = netStr,
                stockSoldInput = if (state.stockSyncedWithDraftNet) netStr else state.stockSoldInput,
                errorMessage = null
            )
        }
    }

    fun detachWeighingDraft() {
        _uiState.update {
            it.copy(
                attachedWeighingDraft = null,
                attachedDeductionInput = "",
                stockSyncedWithDraftNet = true
            )
        }
    }

    private fun formatDecimalForInput(value: Double): String {
        return Formatters.formatInputDecimal(value)
    }

    fun updateBuyerName(name: String) {
        _uiState.update { state ->
            val trimmedNew = name.take(100)
            val changedParty = !trimmedNew.trim().equals(state.buyerName.trim(), ignoreCase = true)
            state.copy(
                buyerName = trimmedNew,
                balanceOffsetInput = if (changedParty) "" else state.balanceOffsetInput,
                errorMessage = null
            )
        }
    }

    fun updateCommodityName(name: String) {
        _uiState.update { it.copy(commodityName = name.take(80), errorMessage = null) }
    }

    fun updateStockSoldInput(raw: String) {
        _uiState.update {
            it.copy(
                stockSoldInput = CommodityRules.sanitizeDecimalString(raw),
                stockSyncedWithDraftNet = false,
                errorMessage = null
            )
        }
    }

    fun updateActualSoldInput(raw: String) {
        _uiState.update {
            it.copy(actualSoldInput = CommodityRules.sanitizeDecimalString(raw), errorMessage = null)
                .syncFullPaymentAmounts()
        }
    }

    fun updateSellPriceInput(raw: String) {
        _uiState.update {
            it.copy(
                sellPricePerKgInput = CommodityRules.sanitizeCurrencyInput(raw, maxLength = 15),
                highlightPriceInput = false,
                errorMessage = null
            ).syncFullPaymentAmounts()
        }
    }

    fun updateRoundingMode(mode: ThousandRoundingMode) {
        if (mode == ThousandRoundingMode.DOWN || mode == ThousandRoundingMode.UP) {
            savedDefaultRoundingMode = mode
        }
        _uiState.update { state ->
            state.copy(roundingMode = mode, errorMessage = null).syncFullPaymentAmounts()
        }
    }

    fun updateBalanceOffsetInput(raw: String, maxAvailablePayableAbs: Double) {
        val sanitized = CommodityRules.sanitizeCurrencyInput(raw, maxLength = 15)
        val parsed = CommodityRules.parseDecimalInput(sanitized)
        val capped = if (maxAvailablePayableAbs > 0.0 && parsed > maxAvailablePayableAbs) {
            Formatters.formatCurrencyForInput(maxAvailablePayableAbs)
        } else {
            sanitized
        }
        _uiState.update { state ->
            val updated = state.copy(balanceOffsetInput = capped, errorMessage = null)
                .syncFullPaymentAmounts()
            val cleared = if (updated.remainingAfterOffset <= 0.5 && updated.balanceOffset > 0.5) {
                updated.copy(highlightPaymentSelection = false)
            } else {
                updated
            }
            when {
                cleared.overpaidAmount > 1.0 && cleared.bankReceived == 0.0 && cleared.cashReceived > 0.0 -> cleared.copy(
                    cashReceivedInput = Formatters.formatCurrencyForInput(cleared.remainingAfterOffset)
                )
                cleared.overpaidAmount > 1.0 && cleared.cashReceived == 0.0 && cleared.bankReceived > 0.0 -> cleared.copy(
                    bankReceivedInput = Formatters.formatCurrencyForInput(cleared.remainingAfterOffset)
                )
                else -> cleared
            }
        }
    }

    fun applyBalanceOffset(availablePayableAbs: Double) {
        val cleanAvail = availablePayableAbs.coerceAtLeast(0.0)
        _uiState.update { state ->
            val target = if (state.totalRevenue > 0.0) {
                minOf(cleanAvail, state.totalRevenue)
            } else {
                cleanAvail
            }
            val updated = state.copy(
                balanceOffsetInput = Formatters.formatCurrencyForInput(target),
                errorMessage = null
            ).syncFullPaymentAmounts()
            val cleared = if (updated.remainingAfterOffset <= 0.5 && updated.balanceOffset > 0.5) {
                updated.copy(highlightPaymentSelection = false)
            } else {
                updated
            }
            when {
                cleared.overpaidAmount > 1.0 && cleared.bankReceived == 0.0 -> cleared.copy(
                    cashReceivedInput = Formatters.formatCurrencyForInput(cleared.remainingAfterOffset),
                    bankReceivedInput = ""
                )
                cleared.overpaidAmount > 1.0 && cleared.cashReceived == 0.0 -> cleared.copy(
                    cashReceivedInput = "",
                    bankReceivedInput = Formatters.formatCurrencyForInput(cleared.remainingAfterOffset)
                )
                else -> cleared
            }
        }
    }

    fun clearBalanceOffset() {
        _uiState.update { it.copy(balanceOffsetInput = "", errorMessage = null).syncFullPaymentAmounts() }
    }

    fun updateCashReceivedInput(raw: String) {
        val sanitized = CommodityRules.sanitizeCurrencyInput(raw, maxLength = 15)
        _uiState.update { state ->
            val provisional = state.copy(
                paymentDrafts = emptyList(),
                cashReceivedInput = sanitized,
                paymentSelection = if (state.paymentSelection == PaymentFlowSelection.FULL_CASH || state.paymentSelection == PaymentFlowSelection.FULL_BANK) {
                    PaymentFlowSelection.NOT_FULLY_PAID
                } else {
                    state.paymentSelection
                },
                errorMessage = null
            )
            val nextSelection = when {
                provisional.totalReceived > 0.5 && provisional.unpaidAmount <= 0.5 && provisional.bankReceived <= 0.5 -> PaymentFlowSelection.FULL_CASH
                provisional.totalReceived > 0.5 && provisional.unpaidAmount <= 0.5 && provisional.cashReceived <= 0.5 -> PaymentFlowSelection.FULL_BANK
                provisional.totalReceived > 0.5 -> PaymentFlowSelection.NOT_FULLY_PAID
                state.paymentSelection == PaymentFlowSelection.NOT_FULLY_PAID -> PaymentFlowSelection.NOT_FULLY_PAID
                else -> PaymentFlowSelection.UNSELECTED
            }
            provisional.copy(
                paymentSelection = nextSelection,
                highlightPaymentSelection = if (nextSelection != PaymentFlowSelection.UNSELECTED) false else provisional.highlightPaymentSelection
            )
        }
    }

    fun updateBankReceivedInput(raw: String) {
        val sanitized = CommodityRules.sanitizeCurrencyInput(raw, maxLength = 15)
        _uiState.update { state ->
            val provisional = state.copy(
                paymentDrafts = emptyList(),
                bankReceivedInput = sanitized,
                paymentSelection = if (state.paymentSelection == PaymentFlowSelection.FULL_CASH || state.paymentSelection == PaymentFlowSelection.FULL_BANK) {
                    PaymentFlowSelection.NOT_FULLY_PAID
                } else {
                    state.paymentSelection
                },
                errorMessage = null
            )
            val nextSelection = when {
                provisional.totalReceived > 0.5 && provisional.unpaidAmount <= 0.5 && provisional.cashReceived <= 0.5 -> PaymentFlowSelection.FULL_BANK
                provisional.totalReceived > 0.5 && provisional.unpaidAmount <= 0.5 && provisional.bankReceived <= 0.5 -> PaymentFlowSelection.FULL_CASH
                provisional.totalReceived > 0.5 -> PaymentFlowSelection.NOT_FULLY_PAID
                state.paymentSelection == PaymentFlowSelection.NOT_FULLY_PAID -> PaymentFlowSelection.NOT_FULLY_PAID
                else -> PaymentFlowSelection.UNSELECTED
            }
            provisional.copy(
                paymentSelection = nextSelection,
                highlightPaymentSelection = if (nextSelection != PaymentFlowSelection.UNSELECTED) false else provisional.highlightPaymentSelection
            )
        }
    }

    fun receiveFullCash() {
        _uiState.update { state ->
            state.copy(
                paymentSelection = PaymentFlowSelection.FULL_CASH,
                paymentDrafts = emptyList(),
                cashReceivedInput = Formatters.formatCurrencyForInput(state.remainingAfterOffset),
                bankReceivedInput = "",
                highlightPaymentSelection = false,
                errorMessage = null
            )
        }
    }

    fun receiveFullBank() {
        _uiState.update { state ->
            state.copy(
                paymentSelection = PaymentFlowSelection.FULL_BANK,
                paymentDrafts = emptyList(),
                cashReceivedInput = "",
                bankReceivedInput = Formatters.formatCurrencyForInput(state.remainingAfterOffset),
                highlightPaymentSelection = false,
                errorMessage = null
            )
        }
    }

    fun selectNotFullyPaid() {
        _uiState.update { state ->
            val clearFullPaid = state.unpaidAmount <= 0.5 && state.totalReceived > 0.5
            state.copy(
                paymentSelection = PaymentFlowSelection.NOT_FULLY_PAID,
                paymentDrafts = if (clearFullPaid) emptyList() else state.paymentDrafts,
                cashReceivedInput = if (clearFullPaid) "" else state.cashReceivedInput,
                bankReceivedInput = if (clearFullPaid) "" else state.bankReceivedInput,
                highlightPaymentSelection = false,
                errorMessage = null
            )
        }
    }

    fun clearReceipts() = selectNotFullyPaid()

    private fun SalesUiState.ensureDraftRows(allAccounts: List<FinancialAccount>): List<PaymentAllocationDraft> {
        if (paymentDrafts.isNotEmpty()) return paymentDrafts
        val list = mutableListOf<PaymentAllocationDraft>()
        val cashAcc = allAccounts.firstOrNull { it.id == selectedCashAccountId }
            ?: allAccounts.firstOrNull { !it.archived && it.resolvedType() == FinancialAccountType.CASH }
        val bankAcc = allAccounts.firstOrNull { it.id == selectedBankAccountId }
            ?: allAccounts.firstOrNull { !it.archived && it.resolvedType() == FinancialAccountType.BANK }
        if (cashReceived > 0.5) {
            list.add(PaymentAllocationHelper.buildSingleRow(cashAcc, FinancialAccountType.CASH, cashReceived, "sale_pay_1"))
        }
        if (bankReceived > 0.5) {
            list.add(PaymentAllocationHelper.buildSingleRow(bankAcc, FinancialAccountType.BANK, bankReceived, "sale_pay_${list.size + 1}"))
        }
        if (list.isEmpty()) {
            val defaultAcc = if (paymentSelection == PaymentFlowSelection.FULL_BANK) bankAcc else cashAcc
            val defaultType = if (paymentSelection == PaymentFlowSelection.FULL_BANK) FinancialAccountType.BANK else FinancialAccountType.CASH
            list.add(PaymentAllocationHelper.buildSingleRow(defaultAcc, defaultType, 0.0, "sale_pay_1"))
        }
        return list
    }

    private fun applyDraftsUpdate(
        state: SalesUiState,
        newDrafts: List<PaymentAllocationDraft>,
        allAccounts: List<FinancialAccount>
    ): SalesUiState {
        val summary = PaymentAllocationHelper.summarize(newDrafts, state.remainingAfterOffset)
        val firstBankAcc = allAccounts.firstOrNull { it.id == summary.primaryBankAccountId } ?: state.selectedBankAccount
        val nextSelection = when {
            summary.totalPaid > 0.5 && summary.remainingUnpaid <= 0.5 && summary.bankTotal <= 0.5 && newDrafts.size == 1 ->
                PaymentFlowSelection.FULL_CASH
            summary.totalPaid > 0.5 && summary.remainingUnpaid <= 0.5 && summary.cashTotal <= 0.5 && newDrafts.size == 1 ->
                PaymentFlowSelection.FULL_BANK
            else -> PaymentFlowSelection.NOT_FULLY_PAID
        }
        return state.copy(
            paymentDrafts = newDrafts,
            paymentSelection = nextSelection,
            cashReceivedInput = if (summary.cashTotal > 0.5) Formatters.formatCurrencyForInput(summary.cashTotal) else "",
            bankReceivedInput = if (summary.bankTotal > 0.5) Formatters.formatCurrencyForInput(summary.bankTotal) else "",
            selectedCashAccountId = summary.primaryCashAccountId.ifBlank { state.selectedCashAccountId },
            selectedCashAccountName = summary.primaryCashAccountName.ifBlank { state.selectedCashAccountName },
            selectedBankAccountId = summary.primaryBankAccountId.ifBlank { state.selectedBankAccountId },
            selectedBankAccountName = summary.primaryBankAccountName.ifBlank { state.selectedBankAccountName },
            selectedBankAccount = firstBankAcc,
            highlightPaymentSelection = false,
            errorMessage = null
        )
    }

    fun addPaymentMethodRow(allAccounts: List<FinancialAccount>) {
        _uiState.update { state ->
            val base = state.ensureDraftRows(allAccounts).toMutableList()
            val summary = PaymentAllocationHelper.summarize(base, state.remainingAfterOffset)
            val nextAcc = PaymentAllocationHelper.pickNextAccount(allAccounts, base)
            base.add(
                PaymentAllocationHelper.buildSingleRow(
                    account = nextAcc,
                    fallbackType = nextAcc?.resolvedType() ?: FinancialAccountType.BANK,
                    amount = summary.remainingUnpaid,
                    rowId = "sale_pay_${System.nanoTime()}"
                )
            )
            applyDraftsUpdate(state, base, allAccounts)
        }
    }

    fun updatePaymentRowAccount(index: Int, account: FinancialAccount, allAccounts: List<FinancialAccount>) {
        _uiState.update { state ->
            val base = state.ensureDraftRows(allAccounts).toMutableList()
            if (index !in base.indices) return@update state
            base[index] = base[index].copy(
                accountId = account.id,
                accountName = account.name,
                accountType = account.resolvedType()
            )
            applyDraftsUpdate(state, base, allAccounts)
        }
    }

    fun updatePaymentRowAmount(index: Int, digits: String, allAccounts: List<FinancialAccount>) {
        val sanitized = CommodityRules.sanitizeCurrencyInput(digits, maxLength = 15)
        _uiState.update { state ->
            val base = state.ensureDraftRows(allAccounts).toMutableList()
            if (index !in base.indices) return@update state
            base[index] = base[index].copy(amountText = sanitized)
            applyDraftsUpdate(state, base, allAccounts)
        }
    }

    fun fillPaymentRowRemaining(index: Int, allAccounts: List<FinancialAccount>) {
        _uiState.update { state ->
            val base = state.ensureDraftRows(allAccounts).toMutableList()
            if (index !in base.indices) return@update state
            val otherSum = base.filterIndexed { i, _ -> i != index }.sumOf { it.amount }
            val rem = (state.remainingAfterOffset - otherSum).coerceAtLeast(0.0)
            base[index] = base[index].copy(
                amountText = if (rem > 0.5) Formatters.formatCurrencyForInput(rem) else ""
            )
            applyDraftsUpdate(state, base, allAccounts)
        }
    }

    fun removePaymentRow(index: Int, allAccounts: List<FinancialAccount>) {
        _uiState.update { state ->
            val base = state.ensureDraftRows(allAccounts).toMutableList()
            if (base.size <= 1 || index !in base.indices) return@update state
            base.removeAt(index)
            applyDraftsUpdate(state, base, allAccounts)
        }
    }

    fun dismissSavedDialog(resetAfter: Boolean) {
        if (resetAfter) {
            resetForm()
        } else {
            _uiState.update { it.copy(savedSale = null) }
        }
    }

    fun resetForm() {
        val prev = _uiState.value
        _uiState.value = SalesUiState(
            saleDateMillis = System.currentTimeMillis(),
            commodityName = prev.commodityName,
            roundingMode = savedDefaultRoundingMode,
            selectedCashAccountId = prev.selectedCashAccountId,
            selectedCashAccountName = prev.selectedCashAccountName,
            selectedBankAccountId = prev.selectedBankAccountId,
            selectedBankAccountName = prev.selectedBankAccountName,
            selectedBankAccount = prev.selectedBankAccount,
            purchasesSnapshot = prev.purchasesSnapshot,
            salesSnapshot = prev.salesSnapshot
        )
    }

    fun saveSale(
        onWeighingDraftConsumed: () -> Unit = {},
        onSave: suspend (SalesTransaction, String?) -> Result<SalesTransaction>
    ) {
        val current = _uiState.value
        val buyer = current.buyerName.trim()
        val commodity = current.commodityName.trim()

        if (buyer.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Nama pembeli wajib diisi.") }
            return
        }
        if (commodity.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Jenis barang wajib diisi.") }
            return
        }
        if (current.stockSoldKg <= 0.0) {
            _uiState.update { it.copy(errorMessage = "Jumlah Jual Stok (Kg) harus lebih dari 0.") }
            return
        }
        if (current.actualSoldKg <= 0.0) {
            _uiState.update { it.copy(errorMessage = "Berat Jual Asli (Kg) harus lebih dari 0.") }
            return
        }
        if (current.sellPricePerKg <= 0.0 || current.totalRevenue <= 0.0) {
            _uiState.update {
                it.copy(
                    highlightPriceInput = true,
                    errorMessage = "Isi Harga Jual / Kg terlebih dahulu sebelum menyimpan."
                )
            }
            return
        }
        if (!current.isPaymentFlowResolved) {
            _uiState.update {
                it.copy(
                    highlightPaymentSelection = true,
                    errorMessage = "Pilih alur pembayaran (Lunas Tunai, Lunas Bank, atau Belum Bayar Penuh) terlebih dahulu."
                )
            }
            return
        }
        if (current.totalRevenue > 0.0 && (current.totalReceived + current.balanceOffset) > current.totalRevenue + 1.0) {
            _uiState.update {
                it.copy(errorMessage = "Total diterima (Tunai + Bank + Potong Saldo) melebihi Total Penjualan.")
            }
            return
        }

        val fifo = current.fifoResult
        val draft = current.attachedWeighingDraft
        val resolvedAllocations: List<PaymentAllocation> = if (current.paymentDrafts.isNotEmpty()) {
            current.paymentDrafts.filter { it.amount > 0.5 }.map { row ->
                PaymentAllocation(
                    accountId = row.accountId,
                    accountName = row.accountName,
                    accountType = row.accountType.name,
                    amount = row.amount,
                    bankTransferDetail = if (row.isBank) current.bankTransferDetail else ""
                )
            }
        } else {
            emptyList()
        }

        val sale = SalesTransaction(
            saleDateMillis = current.saleDateMillis,
            buyerName = buyer,
            commodityName = commodity,
            stockSoldKg = current.stockSoldKg,
            actualSoldKg = current.actualSoldKg,
            varianceKg = current.varianceKg,
            sellPricePerKg = current.sellPricePerKg,
            totalRevenue = current.totalRevenue,
            fifoCostTotal = fifo.totalCost,
            fifoBreakdownSummary = fifo.breakdownSummary.ifBlank { "Belum ada lapisan pembelian tercatat" },
            profitAmount = current.profitAmount,
            cashReceived = current.cashReceived,
            bankReceived = current.bankReceived,
            cashAccountId = if (current.cashReceived > 0.0) current.selectedCashAccountId else "",
            cashAccountName = if (current.cashReceived > 0.0) current.selectedCashAccountName else "",
            bankAccountId = if (current.bankReceived > 0.0) current.selectedBankAccountId else "",
            bankAccountName = if (current.bankReceived > 0.0) current.selectedBankAccountName else "",
            bankTransferDetail = if (current.bankReceived > 0.0) current.bankTransferDetail else "",
            paymentAllocations = resolvedAllocations,
            unpaidAmount = current.unpaidAmount,
            settledAmount = current.balanceOffset,
            weights = draft?.weights.orEmpty(),
            weightCellIndices = draft?.weightCellIndices.orEmpty(),
            grossWeightKg = draft?.grossWeightKg ?: 0.0,
            sackCount = draft?.sackCount ?: 0L,
            sackTarePerSackKg = draft?.sackTarePerSackKg ?: 0.0,
            autoSackDeductionKg = draft?.autoSackDeductionKg ?: 0.0,
            deductionType = draft?.deductionType?.name ?: DeductionType.PERCENT.name,
            deductionValue = draft?.deductionValue ?: 0.0,
            deductionKg = draft?.deductionKg ?: 0.0
        )
        val sourceDraftId = draft?.sourceDraftId

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = onSave(sale, sourceDraftId)
            result.onSuccess { saved ->
                if (draft != null) {
                    onWeighingDraftConsumed()
                }
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        savedSale = saved,
                        attachedWeighingDraft = null,
                        attachedDeductionInput = "",
                        stockSyncedWithDraftNet = true
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = err.localizedMessage ?: "Gagal menyimpan transaksi penjualan."
                    )
                }
            }
        }
    }
}
