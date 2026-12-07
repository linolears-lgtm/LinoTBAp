package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.DeductionType
import com.example.data.model.WeighingTransaction
import com.example.domain.CommodityRules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NotaUiState(
    val transactionDateMillis: Long = System.currentTimeMillis(),
    val sellerName: String = "",
    val commodityName: String = "Cengkeh",
    val cells: List<String> = List(TOTAL_CELLS) { "" },
    val visibleBlocks: Int = DEFAULT_VISIBLE_BLOCKS,
    val deductionType: DeductionType = DeductionType.PERCENT,
    val deductionInput: String = "",
    val pricePerKgInput: String = "",
    val summaryExpanded: Boolean = true,
    val isListeningVoice: Boolean = false,
    val voiceStatusMessage: String? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val savedTransaction: WeighingTransaction? = null
) {
    val parsedWeights: List<Double>
        get() = cells.map { CommodityRules.parseDecimalInput(it) }

    val filledCount: Int
        get() = parsedWeights.count { it > 0.0 }

    val grossWeightKg: Double
        get() = parsedWeights.sum()

    val sackThresholdKg: Double
        get() = CommodityRules.sackThresholdKg(commodityName)

    val sackCount: Int
        get() = CommodityRules.calculateTotalSacks(parsedWeights, commodityName)

    val deductionValue: Double
        get() = CommodityRules.parseDecimalInput(deductionInput)

    val deductionKg: Double
        get() {
            val gross = grossWeightKg
            if (gross <= 0.0) return 0.0
            return when (deductionType) {
                DeductionType.PERCENT -> (gross * (deductionValue / 100.0)).coerceIn(0.0, gross)
                DeductionType.KG -> deductionValue.coerceIn(0.0, gross)
            }
        }

    val netWeightKg: Double
        get() = (grossWeightKg - deductionKg).coerceAtLeast(0.0)

    val pricePerKg: Double
        get() = CommodityRules.parseDecimalInput(pricePerKgInput)

    val totalPrice: Double
        get() = netWeightKg * pricePerKg

    val visibleCellCount: Int
        get() = visibleBlocks * CELLS_PER_BLOCK

    val isAllExpanded: Boolean
        get() = visibleBlocks >= TOTAL_BLOCKS

    companion object {
        const val TOTAL_BLOCKS = 20
        const val ROWS_PER_BLOCK = 5
        const val COLS_PER_BLOCK = 3
        const val CELLS_PER_BLOCK = ROWS_PER_BLOCK * COLS_PER_BLOCK // 15
        const val TOTAL_CELLS = TOTAL_BLOCKS * CELLS_PER_BLOCK // 300
        const val DEFAULT_VISIBLE_BLOCKS = 3 // 45 cells
    }
}

class NotaViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(NotaUiState())
    val uiState: StateFlow<NotaUiState> = _uiState.asStateFlow()

    fun updateDate(millis: Long) {
        _uiState.update { it.copy(transactionDateMillis = millis) }
    }

    fun updateSellerName(name: String) {
        _uiState.update { it.copy(sellerName = name.take(100), errorMessage = null) }
    }

    fun updateCommodityName(name: String) {
        _uiState.update { it.copy(commodityName = name.take(80), errorMessage = null) }
    }

    fun updateCell(cellIndex: Int, rawValue: String) {
        if (cellIndex !in 0 until NotaUiState.TOTAL_CELLS) return
        val sanitized = CommodityRules.sanitizeDecimalString(rawValue)
        _uiState.update { state ->
            val updated = state.cells.toMutableList()
            updated[cellIndex] = sanitized
            // Auto-expand 3 more blocks when user fills near the last visible cell
            var nextVisibleBlocks = state.visibleBlocks
            val visibleLimit = state.visibleBlocks * NotaUiState.CELLS_PER_BLOCK
            if (sanitized.isNotEmpty() && cellIndex >= visibleLimit - 5 && nextVisibleBlocks < NotaUiState.TOTAL_BLOCKS) {
                nextVisibleBlocks = (nextVisibleBlocks + 3).coerceAtMost(NotaUiState.TOTAL_BLOCKS)
            }
            state.copy(
                cells = updated,
                visibleBlocks = nextVisibleBlocks,
                errorMessage = null
            )
        }
    }

    fun openMoreBlocks() {
        _uiState.update { state ->
            val next = (state.visibleBlocks + 3).coerceAtMost(NotaUiState.TOTAL_BLOCKS)
            state.copy(visibleBlocks = next)
        }
    }

    fun toggleShowAllBlocks() {
        _uiState.update { state ->
            val next = if (state.isAllExpanded) NotaUiState.DEFAULT_VISIBLE_BLOCKS else NotaUiState.TOTAL_BLOCKS
            state.copy(visibleBlocks = next)
        }
    }

    fun updateDeductionType(type: DeductionType) {
        _uiState.update { it.copy(deductionType = type) }
    }

    fun updateDeductionInput(rawValue: String) {
        val sanitized = CommodityRules.sanitizeDecimalString(rawValue)
        _uiState.update { it.copy(deductionInput = sanitized) }
    }

    fun updatePricePerKgInput(rawValue: String) {
        val sanitized = CommodityRules.sanitizeDecimalString(rawValue)
        _uiState.update { it.copy(pricePerKgInput = sanitized) }
    }

    fun toggleSummaryExpanded() {
        _uiState.update { it.copy(summaryExpanded = !it.summaryExpanded) }
    }

    fun setVoiceListening(listening: Boolean) {
        _uiState.update {
            it.copy(
                isListeningVoice = listening,
                voiceStatusMessage = if (listening) "Mendengarkan... ucapkan angka atau 'hapus'" else it.voiceStatusMessage
            )
        }
    }

    fun setVoiceStatus(message: String?) {
        _uiState.update { it.copy(voiceStatusMessage = message) }
    }

    fun applyVoiceNumbers(numbers: List<String>) {
        if (numbers.isEmpty()) return
        _uiState.update { state ->
            val updated = state.cells.toMutableList()
            val placedIndices = mutableListOf<Int>()
            for (num in numbers) {
                val targetIndex = updated.indexOfFirst { it.isBlank() }
                if (targetIndex == -1) break
                updated[targetIndex] = CommodityRules.sanitizeDecimalString(num)
                placedIndices.add(targetIndex)
            }
            val highestIndex = placedIndices.maxOrNull() ?: 0
            val requiredBlocks = ((highestIndex + 5) / NotaUiState.CELLS_PER_BLOCK) + 1
            val nextVisibleBlocks = maxOf(state.visibleBlocks, requiredBlocks)
                .coerceAtMost(NotaUiState.TOTAL_BLOCKS)

            val summaryMsg = if (placedIndices.isEmpty()) {
                "Seluruh 300 kotak timbangan sudah penuh."
            } else {
                val labels = placedIndices.map { "#${it + 1} (${updated[it]} kg)" }.joinToString(", ")
                "Suara masuk: $labels"
            }

            state.copy(
                cells = updated,
                visibleBlocks = nextVisibleBlocks,
                voiceStatusMessage = summaryMsg,
                errorMessage = null
            )
        }
    }

    fun applyVoiceUndo() {
        _uiState.update { state ->
            val lastFilled = state.cells.indexOfLast { it.isNotBlank() }
            if (lastFilled == -1) {
                state.copy(voiceStatusMessage = "Belum ada kotak timbangan untuk dihapus.")
            } else {
                val removedVal = state.cells[lastFilled]
                val updated = state.cells.toMutableList()
                updated[lastFilled] = ""
                state.copy(
                    cells = updated,
                    voiceStatusMessage = "Kotak #${lastFilled + 1} ($removedVal kg) dikosongkan."
                )
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun dismissSavedDialog(resetAfter: Boolean) {
        if (resetAfter) {
            resetForm()
        } else {
            _uiState.update { it.copy(savedTransaction = null) }
        }
    }

    fun resetForm() {
        _uiState.value = NotaUiState(
            transactionDateMillis = System.currentTimeMillis(),
            commodityName = _uiState.value.commodityName.ifBlank { "Cengkeh" }
        )
    }

    fun saveTransaction(
        onSave: suspend (WeighingTransaction) -> Result<WeighingTransaction>
    ) {
        val current = _uiState.value
        val seller = current.sellerName.trim()
        val commodity = current.commodityName.trim()

        if (seller.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Nama penjual / pelanggan wajib diisi.") }
            return
        }
        if (commodity.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Jenis barang wajib diisi.") }
            return
        }

        val nonZeroWeights = mutableListOf<Double>()
        val nonZeroIndices = mutableListOf<Long>()
        current.cells.forEachIndexed { idx, raw ->
            val value = CommodityRules.parseDecimalInput(raw)
            if (value > 0.0) {
                nonZeroWeights.add(value)
                nonZeroIndices.add((idx + 1).toLong())
            }
        }

        if (nonZeroWeights.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Isi minimal satu kotak timbangan lebih dari 0 kg.") }
            return
        }

        val tx = WeighingTransaction(
            transactionDateMillis = current.transactionDateMillis,
            sellerName = seller,
            commodityName = commodity,
            weights = nonZeroWeights,
            weightCellIndices = nonZeroIndices,
            grossWeightKg = current.grossWeightKg,
            sackCount = current.sackCount.toLong(),
            deductionType = current.deductionType.name,
            deductionValue = current.deductionValue,
            deductionKg = current.deductionKg,
            netWeightKg = current.netWeightKg,
            pricePerKg = current.pricePerKg,
            totalPrice = current.totalPrice
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = onSave(tx)
            result.onSuccess { saved ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        savedTransaction = saved
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = err.localizedMessage ?: "Gagal menyimpan transaksi."
                    )
                }
            }
        }
    }
}
