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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

data class SalesUiState(
    val saleDateMillis: Long = System.currentTimeMillis(),
    val buyerName: String = "",
    val commodityName: String = "Cengkeh",
    val stockSoldInput: String = "",
    val actualSoldInput: String = "",
    val sellPricePerKgInput: String = "",
    val cashReceivedInput: String = "",
    val bankReceivedInput: String = "",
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

    val totalRevenue: Double
        get() = actualSoldKg * sellPricePerKg

    val fifoResult: FifoCalculationResult
        get() = FifoCalculator.calculateFifoForSale(
            commodityName = commodityName,
            stockSoldKg = stockSoldKg,
            purchases = purchasesSnapshot,
            existingSales = salesSnapshot
        )

    val availableStockKg: Double
        get() = fifoResult.availableBeforeSaleKg

    val fifoCostTotal: Double
        get() = fifoResult.totalCost

    val profitAmount: Double
        get() = totalRevenue - fifoCostTotal

    val cashReceived: Double
        get() = CommodityRules.parseDecimalInput(cashReceivedInput)

    val bankReceived: Double
        get() = CommodityRules.parseDecimalInput(bankReceivedInput)

    val totalReceived: Double
        get() = cashReceived + bankReceived

    val unpaidAmount: Double
        get() = (totalRevenue - totalReceived).coerceAtLeast(0.0)

    val overpaidAmount: Double
        get() = (totalReceived - totalRevenue).coerceAtLeast(0.0)
}

class SalesViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(SalesUiState())
    val uiState: StateFlow<SalesUiState> = _uiState.asStateFlow()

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
        if (value <= 0.0) return ""
        val plain = Formatters.formatWeightPlain(value)
        return plain.replace(",", ".")
    }

    fun updateBuyerName(name: String) {
        _uiState.update { it.copy(buyerName = name.take(100), errorMessage = null) }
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
        }
    }

    fun updateSellPriceInput(raw: String) {
        _uiState.update {
            it.copy(sellPricePerKgInput = CommodityRules.sanitizeDecimalString(raw, maxLength = 15), errorMessage = null)
        }
    }

    fun updateCashReceivedInput(raw: String) {
        _uiState.update {
            it.copy(cashReceivedInput = CommodityRules.sanitizeDecimalString(raw, maxLength = 15), errorMessage = null)
        }
    }

    fun updateBankReceivedInput(raw: String) {
        _uiState.update {
            it.copy(bankReceivedInput = CommodityRules.sanitizeDecimalString(raw, maxLength = 15), errorMessage = null)
        }
    }

    fun receiveFullCash() {
        _uiState.update { state ->
            val rev = state.totalRevenue.roundToLong().coerceAtLeast(0L)
            state.copy(
                cashReceivedInput = if (rev > 0L) rev.toString() else "",
                bankReceivedInput = "",
                errorMessage = null
            )
        }
    }

    fun receiveFullBank() {
        _uiState.update { state ->
            val rev = state.totalRevenue.roundToLong().coerceAtLeast(0L)
            state.copy(
                cashReceivedInput = "",
                bankReceivedInput = if (rev > 0L) rev.toString() else "",
                errorMessage = null
            )
        }
    }

    fun clearReceipts() {
        _uiState.update {
            it.copy(cashReceivedInput = "", bankReceivedInput = "", errorMessage = null)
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
        if (current.totalRevenue > 0.0 && current.totalReceived > current.totalRevenue + 1.0) {
            _uiState.update {
                it.copy(errorMessage = "Nominal diterima (Tunai + Bank) melebihi Total Penjualan.")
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
