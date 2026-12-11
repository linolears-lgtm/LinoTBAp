package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.DeductionType
import com.example.data.model.SalesTransaction
import com.example.data.model.WeighingSaleDraft
import com.example.data.model.WeighingTransaction
import com.example.domain.CommodityRules
import com.example.domain.FifoCalculationResult
import com.example.domain.FifoCalculator
import com.example.domain.Formatters
import com.example.domain.PaymentFlowSelection
import com.example.domain.ThousandRoundingMode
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
        get() = CommodityRules.parseDecimalInput(cashReceivedInput)

    val bankReceived: Double
        get() = CommodityRules.parseDecimalInput(bankReceivedInput)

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

    private fun SalesUiState.syncFullPaymentAmounts(): SalesUiState = when (paymentSelection) {
        PaymentFlowSelection.FULL_CASH -> copy(
            cashReceivedInput = Formatters.formatCurrencyForInput(remainingAfterOffset),
            bankReceivedInput = ""
        )
        PaymentFlowSelection.FULL_BANK -> copy(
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
                cashReceivedInput = if (clearFullPaid) "" else state.cashReceivedInput,
                bankReceivedInput = if (clearFullPaid) "" else state.bankReceivedInput,
                highlightPaymentSelection = false,
                errorMessage = null
            )
        }
    }

    fun clearReceipts() = selectNotFullyPaid()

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
