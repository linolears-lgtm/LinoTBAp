package com.example.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CommodityConfig
import com.example.data.model.DeductionType
import com.example.data.model.WeighingDraft
import com.example.data.model.WeighingSaleDraft
import com.example.data.model.WeighingTransaction
import com.example.domain.CommodityRules
import com.example.domain.Formatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

data class VoiceWriteOutcome(
    val writtenValue: String,
    val writtenCellIndex: Int,
    val isAllFull: Boolean,
    val gridCapacity: Int
)

@Immutable
data class WeighingBlockSnapshot(
    val blockIndex: Int,
    val startBox: Int,
    val endBox: Int,
    val cellValues: List<String>,
    val colSubtotals: List<Double>,
    val blockTotal: Double
)

@Immutable
data class NotaUiState(
    val gridCapacity: Int = CAPACITY_300,
    val transactionDateMillis: Long = System.currentTimeMillis(),
    val sellerName: String = "",
    val commodityName: String = "Cengkeh",
    val noteInput: String = "",
    val commodityConfigs: List<CommodityConfig> = CommodityRules.defaultCommodityConfigs,
    val cells: List<String> = List(CAPACITY_300) { "" },
    val parsedWeights: List<Double> = List(CAPACITY_300) { 0.0 },
    val blocks: List<WeighingBlockSnapshot> = buildInitialBlocks(CAPACITY_300),
    val visibleBlocks: Int = DEFAULT_VISIBLE_BLOCKS_300,
    val deductionType: DeductionType = DeductionType.PERCENT,
    val deductionInput: String = "",
    val pricePerKgInput: String = "",
    val cashPaidInput: String = "",
    val bankPaidInput: String = "",
    val summaryExpanded: Boolean = true,
    val isVoiceActive: Boolean = false,
    val isSystemSpeaking: Boolean = false,
    val activeVoiceIndex: Int? = null,
    val voiceStatusText: String = "Mode Siap",
    val pendingFocusCellIndex: Int? = null,
    val activeSourceDraftId: String? = null,
    val activeSourceDraftInfo: String? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val savedTransaction: WeighingTransaction? = null,
    val savedDraft: WeighingDraft? = null,
    // Pre-computed aggregates (eliminates O(300 x 10) reparsing per keystroke on Main Thread)
    val filledCount: Int = 0,
    val grossWeightKg: Double = 0.0,
    val sackThresholdKg: Double = 80.0,
    val sackTarePerSackKg: Double = 0.0,
    val sackCount: Int = 0,
    val autoSackDeductionKg: Double = 0.0,
    val weightAfterSackKg: Double = 0.0,
    val deductionValue: Double = 0.0,
    val deductionKg: Double = 0.0,
    val netWeightKg: Double = 0.0,
    val pricePerKg: Double = 0.0,
    val totalPrice: Double = 0.0,
    val cashPaid: Double = 0.0,
    val bankPaid: Double = 0.0,
    val totalPaid: Double = 0.0,
    val unpaidAmount: Double = 0.0,
    val overpaidAmount: Double = 0.0
) {
    val isCompactThirtyMode: Boolean
        get() = gridCapacity == CAPACITY_30

    val totalBlocks: Int
        get() = if (isCompactThirtyMode) TOTAL_BLOCKS_30 else TOTAL_BLOCKS_300

    val colsPerBlock: Int
        get() = COLS_PER_BLOCK

    val cellsPerBlock: Int
        get() = ROWS_PER_BLOCK * colsPerBlock

    val visibleCellCount: Int
        get() = (visibleBlocks * cellsPerBlock).coerceAtMost(gridCapacity)

    val isAllExpanded: Boolean
        get() = visibleBlocks >= totalBlocks

    companion object {
        const val CAPACITY_30 = 30
        const val CAPACITY_300 = 300
        const val ROWS_PER_BLOCK = 5
        const val COLS_PER_BLOCK = 3
        const val TOTAL_BLOCKS_30 = 2   // 2 blocks × (3×5) = 30 cells
        const val TOTAL_BLOCKS_300 = 20 // 20 blocks × (3×5) = 300 cells
        const val DEFAULT_VISIBLE_BLOCKS_300 = 3 // 45 cells

        fun buildBlockSnapshot(
            blockIndex: Int,
            gridCapacity: Int,
            cells: List<String>,
            parsedWeights: List<Double>
        ): WeighingBlockSnapshot {
            val cellsPerBlock = ROWS_PER_BLOCK * COLS_PER_BLOCK
            val baseIdx = blockIndex * cellsPerBlock
            val startBox = baseIdx + 1
            val endBox = (startBox + cellsPerBlock - 1).coerceAtMost(gridCapacity)
            val blockCells = ArrayList<String>(cellsPerBlock)
            for (i in 0 until cellsPerBlock) {
                val idx = baseIdx + i
                blockCells.add(if (idx in cells.indices) cells[idx] else "")
            }
            val subtotals = ArrayList<Double>(COLS_PER_BLOCK)
            var blockTotal = 0.0
            for (col in 0 until COLS_PER_BLOCK) {
                var sum = 0.0
                for (row in 0 until ROWS_PER_BLOCK) {
                    val idx = baseIdx + col * ROWS_PER_BLOCK + row
                    if (idx in parsedWeights.indices) {
                        sum += parsedWeights[idx]
                    }
                }
                subtotals.add(sum)
                blockTotal += sum
            }
            return WeighingBlockSnapshot(
                blockIndex = blockIndex,
                startBox = startBox,
                endBox = endBox,
                cellValues = blockCells,
                colSubtotals = subtotals,
                blockTotal = blockTotal
            )
        }

        fun buildAllBlocks(
            gridCapacity: Int,
            cells: List<String>,
            parsedWeights: List<Double>
        ): List<WeighingBlockSnapshot> {
            val totalBlocks = if (gridCapacity == CAPACITY_30) TOTAL_BLOCKS_30 else TOTAL_BLOCKS_300
            return List(totalBlocks) { blockIdx ->
                buildBlockSnapshot(blockIdx, gridCapacity, cells, parsedWeights)
            }
        }

        fun buildInitialBlocks(gridCapacity: Int): List<WeighingBlockSnapshot> {
            val emptyCells = List(gridCapacity) { "" }
            val emptyWeights = List(gridCapacity) { 0.0 }
            return buildAllBlocks(gridCapacity, emptyCells, emptyWeights)
        }
    }
}

class NotaViewModel(
    val gridCapacity: Int = NotaUiState.CAPACITY_300
) : ViewModel() {

    private val initialVisibleBlocks =
        if (gridCapacity == NotaUiState.CAPACITY_30) NotaUiState.TOTAL_BLOCKS_30 else NotaUiState.DEFAULT_VISIBLE_BLOCKS_300

    private val _uiState = MutableStateFlow(
        NotaUiState(
            gridCapacity = gridCapacity,
            cells = List(gridCapacity) { "" },
            parsedWeights = List(gridCapacity) { 0.0 },
            blocks = NotaUiState.buildInitialBlocks(gridCapacity),
            visibleBlocks = initialVisibleBlocks
        ).recomputeAll()
    )
    val uiState: StateFlow<NotaUiState> = _uiState.asStateFlow()

    private fun NotaUiState.recomputeFinancials(
        nextGrossWeightKg: Double = grossWeightKg,
        nextSackCount: Int = sackCount,
        nextThresholdKg: Double = sackThresholdKg,
        nextTarePerSackKg: Double = sackTarePerSackKg
    ): NotaUiState {
        val autoSack = if (nextTarePerSackKg <= 0.0 || nextSackCount <= 0 || nextGrossWeightKg <= 0.0) {
            0.0
        } else {
            (nextSackCount * nextTarePerSackKg).coerceIn(0.0, nextGrossWeightKg)
        }
        val afterSack = (nextGrossWeightKg - autoSack).coerceAtLeast(0.0)
        val dedVal = CommodityRules.parseDecimalInput(deductionInput)
        val dedKg = if (afterSack <= 0.0) {
            0.0
        } else {
            when (deductionType) {
                DeductionType.PERCENT -> (afterSack * (dedVal / 100.0)).coerceIn(0.0, afterSack)
                DeductionType.KG -> dedVal.coerceIn(0.0, afterSack)
            }
        }
        val netKg = (afterSack - dedKg).coerceAtLeast(0.0)
        val price = CommodityRules.parseDecimalInput(pricePerKgInput)
        val total = netKg * price
        val cash = CommodityRules.parseDecimalInput(cashPaidInput)
        val bank = CommodityRules.parseDecimalInput(bankPaidInput)
        val paid = cash + bank
        val unpaid = (total - paid).coerceAtLeast(0.0)
        val overpaid = (paid - total).coerceAtLeast(0.0)
        return copy(
            grossWeightKg = nextGrossWeightKg,
            sackThresholdKg = nextThresholdKg,
            sackTarePerSackKg = nextTarePerSackKg,
            sackCount = nextSackCount,
            autoSackDeductionKg = autoSack,
            weightAfterSackKg = afterSack,
            deductionValue = dedVal,
            deductionKg = dedKg,
            netWeightKg = netKg,
            pricePerKg = price,
            totalPrice = total,
            cashPaid = cash,
            bankPaid = bank,
            totalPaid = paid,
            unpaidAmount = unpaid,
            overpaidAmount = overpaid
        )
    }

    private fun NotaUiState.recomputeAll(): NotaUiState {
        val weights = cells.map { CommodityRules.parseDecimalInput(it) }
        val threshold = CommodityRules.sackThresholdKg(commodityName, commodityConfigs)
        val tare = CommodityRules.autoSackTareKg(commodityName, commodityConfigs)
        var filled = 0
        var gross = 0.0
        var sacks = 0
        for (w in weights) {
            if (w > 0.0) {
                filled += 1
                gross += w
                sacks += CommodityRules.sacksForSingleWeight(w, threshold)
            }
        }
        val allBlocks = NotaUiState.buildAllBlocks(gridCapacity, cells, weights)
        return copy(
            parsedWeights = weights,
            blocks = allBlocks,
            filledCount = filled
        ).recomputeFinancials(
            nextGrossWeightKg = gross,
            nextSackCount = sacks,
            nextThresholdKg = threshold,
            nextTarePerSackKg = tare
        )
    }

    private fun NotaUiState.recomputeCommodityRulesOnly(): NotaUiState {
        val threshold = CommodityRules.sackThresholdKg(commodityName, commodityConfigs)
        val tare = CommodityRules.autoSackTareKg(commodityName, commodityConfigs)
        var sacks = 0
        for (w in parsedWeights) {
            if (w > 0.0) {
                sacks += CommodityRules.sacksForSingleWeight(w, threshold)
            }
        }
        return recomputeFinancials(
            nextGrossWeightKg = grossWeightKg,
            nextSackCount = sacks,
            nextThresholdKg = threshold,
            nextTarePerSackKg = tare
        )
    }

    /**
     * O(1) incremental cell mutation: updates only the 1 affected cell & 1 block snapshot so
     * Compose skips all other visible blocks completely while typing!
     */
    private fun NotaUiState.applySingleCellChange(
        cellIndex: Int,
        sanitizedValue: String,
        nextVisibleBlocks: Int = visibleBlocks,
        nextActiveVoiceIndex: Int? = activeVoiceIndex,
        nextVoiceStatusText: String = voiceStatusText,
        clearError: Boolean = true
    ): NotaUiState {
        val oldWeight = parsedWeights[cellIndex]
        val newWeight = CommodityRules.parseDecimalInput(sanitizedValue)

        val updatedCells = cells.toMutableList()
        updatedCells[cellIndex] = sanitizedValue

        val updatedWeights = parsedWeights.toMutableList()
        updatedWeights[cellIndex] = newWeight

        val blockIndex = cellIndex / cellsPerBlock
        val updatedBlocks = blocks.toMutableList()
        if (blockIndex in updatedBlocks.indices) {
            updatedBlocks[blockIndex] = NotaUiState.buildBlockSnapshot(
                blockIndex = blockIndex,
                gridCapacity = gridCapacity,
                cells = updatedCells,
                parsedWeights = updatedWeights
            )
        }

        val filledDelta = (if (newWeight > 0.0) 1 else 0) - (if (oldWeight > 0.0) 1 else 0)
        val nextFilled = (filledCount + filledDelta).coerceAtLeast(0)
        val nextGross = (grossWeightKg - oldWeight + newWeight).coerceAtLeast(0.0)
        val sackDelta = CommodityRules.sacksForSingleWeight(newWeight, sackThresholdKg) -
            CommodityRules.sacksForSingleWeight(oldWeight, sackThresholdKg)
        val nextSacks = (sackCount + sackDelta).coerceAtLeast(0)

        return copy(
            cells = updatedCells,
            parsedWeights = updatedWeights,
            blocks = updatedBlocks,
            visibleBlocks = nextVisibleBlocks,
            activeVoiceIndex = nextActiveVoiceIndex,
            voiceStatusText = nextVoiceStatusText,
            errorMessage = if (clearError) null else errorMessage,
            filledCount = nextFilled
        ).recomputeFinancials(
            nextGrossWeightKg = nextGross,
            nextSackCount = nextSacks
        )
    }

    fun syncCommodityConfigs(configs: List<CommodityConfig>) {
        if (configs.isEmpty()) return
        _uiState.update { state ->
            val currentName = state.commodityName.ifBlank { configs.first().name }
            state.copy(
                commodityConfigs = configs,
                commodityName = currentName
            ).recomputeCommodityRulesOnly()
        }
    }

    fun updateDate(millis: Long) {
        _uiState.update { it.copy(transactionDateMillis = millis) }
    }

    fun updateSellerName(name: String) {
        _uiState.update { it.copy(sellerName = name.take(100), errorMessage = null) }
    }

    fun updateCommodityName(name: String) {
        _uiState.update {
            it.copy(commodityName = name.take(80), errorMessage = null)
                .recomputeCommodityRulesOnly()
        }
    }

    fun updateNoteInput(note: String) {
        _uiState.update { it.copy(noteInput = note.take(160), errorMessage = null) }
    }

    fun clearActiveSourceDraft() {
        _uiState.update {
            it.copy(
                activeSourceDraftId = null,
                activeSourceDraftInfo = null
            )
        }
    }

    fun loadFromWeighingDraft(draft: WeighingDraft) {
        val prev = _uiState.value
        val updatedCells = MutableList(prev.gridCapacity) { "" }
        var maxFilledIndex = -1
        draft.weights.forEachIndexed { idx, weight ->
            if (weight > 0.0) {
                val cellIndex = (draft.weightCellIndices.getOrElse(idx) { (idx + 1).toLong() } - 1L)
                    .toInt()
                    .coerceIn(0, prev.gridCapacity - 1)
                val formatted = Formatters.formatWeightPlain(weight).replace(",", ".")
                updatedCells[cellIndex] = formatted
                if (cellIndex > maxFilledIndex) maxFilledIndex = cellIndex
            }
        }
        val neededBlocks = if (prev.isCompactThirtyMode) {
            prev.totalBlocks
        } else {
            val blockForMax = if (maxFilledIndex >= 0) (maxFilledIndex / prev.cellsPerBlock) + 1 else initialVisibleBlocks
            blockForMax.coerceIn(initialVisibleBlocks, prev.totalBlocks)
        }
        val infoLabel = buildString {
            append(draft.partyName.ifBlank { "Tanpa Nama" })
            append(" • ")
            append(draft.commodityName)
            if (draft.createdByDeviceName.isNotBlank()) {
                append(" (")
                append(draft.createdByDeviceName)
                append(")")
            }
        }
        _uiState.value = NotaUiState(
            gridCapacity = prev.gridCapacity,
            transactionDateMillis = draft.weighingDateMillis,
            sellerName = draft.partyName.take(100),
            commodityName = draft.commodityName.ifBlank { prev.commodityName }.take(80),
            noteInput = draft.note.take(160),
            commodityConfigs = prev.commodityConfigs,
            cells = updatedCells,
            visibleBlocks = neededBlocks,
            activeSourceDraftId = draft.id.ifBlank { null },
            activeSourceDraftInfo = infoLabel
        ).recomputeAll()
    }

    fun updateCell(cellIndex: Int, rawValue: String) {
        val capacity = _uiState.value.gridCapacity
        if (cellIndex !in 0 until capacity) return
        val sanitized = CommodityRules.sanitizeDecimalString(rawValue)
        _uiState.update { state ->
            if (state.cells[cellIndex] == sanitized) return@update state
            var nextVisibleBlocks = state.visibleBlocks
            if (!state.isCompactThirtyMode) {
                val visibleLimit = state.visibleBlocks * state.cellsPerBlock
                if (sanitized.isNotEmpty() && cellIndex >= visibleLimit - 5 && nextVisibleBlocks < state.totalBlocks) {
                    nextVisibleBlocks = (nextVisibleBlocks + 3).coerceAtMost(state.totalBlocks)
                }
            }
            state.applySingleCellChange(
                cellIndex = cellIndex,
                sanitizedValue = sanitized,
                nextVisibleBlocks = nextVisibleBlocks
            )
        }
    }

    /**
     * Explicit vertical column-first focus navigation:
     * Nota 30: 1->5, 6->10, 11->15 (Block 1), 16->20, 21->25, 26->30 (Block 2)
     * Nota 300: 1->2->3->4->5->6->...->300
     */
    fun requestFocusNextCell(currentCellIndex: Int) {
        val state = _uiState.value
        val nextIndex = currentCellIndex + 1
        if (nextIndex !in 0 until state.gridCapacity) return
        _uiState.update { current ->
            val targetBlockIdx = nextIndex / current.cellsPerBlock
            val nextVisibleBlocks = if (!current.isCompactThirtyMode && targetBlockIdx >= current.visibleBlocks) {
                (targetBlockIdx + 3).coerceAtMost(current.totalBlocks)
            } else {
                current.visibleBlocks
            }
            current.copy(
                visibleBlocks = nextVisibleBlocks,
                pendingFocusCellIndex = nextIndex
            )
        }
    }

    fun consumePendingFocusCell() {
        _uiState.update { it.copy(pendingFocusCellIndex = null) }
    }

    fun openMoreBlocks() {
        _uiState.update { state ->
            if (state.isCompactThirtyMode) return@update state
            val next = (state.visibleBlocks + 3).coerceAtMost(state.totalBlocks)
            state.copy(visibleBlocks = next)
        }
    }

    fun toggleShowAllBlocks() {
        _uiState.update { state ->
            if (state.isCompactThirtyMode) return@update state
            val next = if (state.isAllExpanded) NotaUiState.DEFAULT_VISIBLE_BLOCKS_300 else state.totalBlocks
            state.copy(visibleBlocks = next)
        }
    }

    fun updateDeductionType(type: DeductionType) {
        _uiState.update { it.copy(deductionType = type).recomputeFinancials() }
    }

    fun updateDeductionInput(rawValue: String) {
        val sanitized = CommodityRules.sanitizeDecimalString(rawValue)
        _uiState.update { it.copy(deductionInput = sanitized).recomputeFinancials() }
    }

    fun updatePricePerKgInput(rawValue: String) {
        val sanitized = CommodityRules.sanitizeDecimalString(rawValue)
        _uiState.update { it.copy(pricePerKgInput = sanitized, errorMessage = null).recomputeFinancials() }
    }

    fun updateCashPaidInput(rawValue: String) {
        val sanitized = CommodityRules.sanitizeDecimalString(rawValue, maxLength = 15)
        _uiState.update { it.copy(cashPaidInput = sanitized, errorMessage = null).recomputeFinancials() }
    }

    fun updateBankPaidInput(rawValue: String) {
        val sanitized = CommodityRules.sanitizeDecimalString(rawValue, maxLength = 15)
        _uiState.update { it.copy(bankPaidInput = sanitized, errorMessage = null).recomputeFinancials() }
    }

    fun payFullCash() {
        _uiState.update { state ->
            val amount = state.totalPrice.roundToLong().coerceAtLeast(0L)
            state.copy(
                cashPaidInput = if (amount > 0L) amount.toString() else "",
                bankPaidInput = "",
                errorMessage = null
            ).recomputeFinancials()
        }
    }

    fun payFullBank() {
        _uiState.update { state ->
            val amount = state.totalPrice.roundToLong().coerceAtLeast(0L)
            state.copy(
                cashPaidInput = "",
                bankPaidInput = if (amount > 0L) amount.toString() else "",
                errorMessage = null
            ).recomputeFinancials()
        }
    }

    fun clearPayments() {
        _uiState.update {
            it.copy(cashPaidInput = "", bankPaidInput = "", errorMessage = null).recomputeFinancials()
        }
    }

    fun toggleSummaryExpanded() {
        _uiState.update { it.copy(summaryExpanded = !it.summaryExpanded) }
    }

    // ==================== ASISTEN SUARA DUA ARAH (30 / 300 KOLOM) ====================

    fun startVoiceSession(): Int {
        val state = _uiState.value
        val firstEmpty = state.cells.indexOfFirst { it.isBlank() }
        if (firstEmpty == -1) {
            _uiState.update {
                it.copy(
                    isVoiceActive = false,
                    isSystemSpeaking = false,
                    activeVoiceIndex = null,
                    voiceStatusText = "Selesai (${state.gridCapacity} Penuh)"
                )
            }
            return -1
        }
        val blockIdx = firstEmpty / state.cellsPerBlock
        val nextVisibleBlocks = if (!state.isCompactThirtyMode && blockIdx >= state.visibleBlocks) {
            (blockIdx + 3).coerceAtMost(state.totalBlocks)
        } else {
            state.visibleBlocks
        }
        _uiState.update {
            it.copy(
                isVoiceActive = true,
                isSystemSpeaking = false,
                activeVoiceIndex = firstEmpty,
                visibleBlocks = nextVisibleBlocks,
                voiceStatusText = "Mendengarkan...",
                errorMessage = null
            )
        }
        return firstEmpty
    }

    fun stopVoiceSession(statusText: String = "Mode Siap") {
        _uiState.update {
            it.copy(
                isVoiceActive = false,
                isSystemSpeaking = false,
                activeVoiceIndex = null,
                voiceStatusText = statusText
            )
        }
    }

    fun setSystemSpeaking(speaking: Boolean) {
        _uiState.update { it.copy(isSystemSpeaking = speaking) }
    }

    fun setVoiceStatus(message: String) {
        _uiState.update { it.copy(voiceStatusText = message) }
    }

    fun recordVoiceNumber(rawNumber: String): VoiceWriteOutcome? {
        val sanitized = CommodityRules.sanitizeDecimalString(rawNumber)
        if (sanitized.isBlank() || CommodityRules.parseDecimalInput(sanitized) <= 0.0) return null

        val state = _uiState.value
        val targetIndex = state.activeVoiceIndex ?: state.cells.indexOfFirst { it.isBlank() }
        if (targetIndex !in 0 until state.gridCapacity) {
            _uiState.update {
                it.copy(
                    isVoiceActive = false,
                    activeVoiceIndex = null,
                    voiceStatusText = "Selesai (${state.gridCapacity} Penuh)"
                )
            }
            return null
        }

        val blockIdx = targetIndex / state.cellsPerBlock
        val nextVisibleBlocks = if (!state.isCompactThirtyMode && blockIdx >= state.visibleBlocks) {
            (blockIdx + 3).coerceAtMost(state.totalBlocks)
        } else {
            state.visibleBlocks
        }

        val isAllFull = targetIndex >= state.gridCapacity - 1

        _uiState.update { current ->
            current.applySingleCellChange(
                cellIndex = targetIndex,
                sanitizedValue = sanitized,
                nextVisibleBlocks = nextVisibleBlocks,
                nextActiveVoiceIndex = targetIndex,
                nextVoiceStatusText = "Tertulis: $sanitized"
            )
        }

        return VoiceWriteOutcome(
            writtenValue = sanitized,
            writtenCellIndex = targetIndex,
            isAllFull = isAllFull,
            gridCapacity = state.gridCapacity
        )
    }

    fun advanceVoiceCursorAfterSpeech(): Boolean {
        val state = _uiState.value
        if (!state.isVoiceActive) return false
        val currentIdx = state.activeVoiceIndex ?: 0
        val nextIdx = currentIdx + 1
        if (nextIdx >= state.gridCapacity) {
            _uiState.update {
                it.copy(
                    isVoiceActive = false,
                    isSystemSpeaking = false,
                    activeVoiceIndex = null,
                    voiceStatusText = "Selesai (${state.gridCapacity} Penuh)"
                )
            }
            return false
        }
        val blockIdx = nextIdx / state.cellsPerBlock
        val nextVisibleBlocks = if (!state.isCompactThirtyMode && blockIdx >= state.visibleBlocks) {
            (blockIdx + 3).coerceAtMost(state.totalBlocks)
        } else {
            state.visibleBlocks
        }
        _uiState.update {
            it.copy(
                activeVoiceIndex = nextIdx,
                visibleBlocks = nextVisibleBlocks
            )
        }
        return true
    }

    fun undoVoiceEntry() {
        _uiState.update { state ->
            val currentIdx = state.activeVoiceIndex ?: return@update state
            val targetIdx = if (currentIdx > 0) currentIdx - 1 else 0
            state.applySingleCellChange(
                cellIndex = targetIdx,
                sanitizedValue = "",
                nextActiveVoiceIndex = targetIdx,
                nextVoiceStatusText = "Angka dihapus",
                clearError = false
            )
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

    fun dismissSavedDraftDialog(resetAfter: Boolean) {
        if (resetAfter) {
            resetForm()
        } else {
            _uiState.update { it.copy(savedDraft = null) }
        }
    }

    fun resetForm() {
        val prev = _uiState.value
        _uiState.value = NotaUiState(
            gridCapacity = prev.gridCapacity,
            transactionDateMillis = System.currentTimeMillis(),
            commodityName = prev.commodityName.ifBlank { prev.commodityConfigs.firstOrNull()?.name ?: "Cengkeh" },
            commodityConfigs = prev.commodityConfigs,
            cells = List(prev.gridCapacity) { "" },
            parsedWeights = List(prev.gridCapacity) { 0.0 },
            blocks = NotaUiState.buildInitialBlocks(prev.gridCapacity),
            visibleBlocks = initialVisibleBlocks
        ).recomputeCommodityRulesOnly()
    }

    fun buildSaleDraft(): WeighingSaleDraft? {
        val current = _uiState.value
        val commodity = current.commodityName.trim()
        if (commodity.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Pilih jenis barang terlebih dahulu sebelum kirim ke Penjualan.") }
            return null
        }

        val nonZeroWeights = mutableListOf<Double>()
        val nonZeroIndices = mutableListOf<Long>()
        current.parsedWeights.forEachIndexed { idx, value ->
            if (value > 0.0) {
                nonZeroWeights.add(value)
                nonZeroIndices.add((idx + 1).toLong())
            }
        }
        if (nonZeroWeights.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Isi minimal satu kotak timbangan sebelum kirim ke Penjualan.") }
            return null
        }
        if (current.netWeightKg <= 0.0) {
            _uiState.update { it.copy(errorMessage = "Berat Netto timbangan harus lebih dari 0 kg.") }
            return null
        }

        _uiState.update { it.copy(errorMessage = null) }
        return WeighingSaleDraft(
            dateMillis = current.transactionDateMillis,
            partyName = current.sellerName.trim(),
            commodityName = commodity,
            weights = nonZeroWeights,
            weightCellIndices = nonZeroIndices,
            grossWeightKg = current.grossWeightKg,
            sackCount = current.sackCount.toLong(),
            sackTarePerSackKg = current.sackTarePerSackKg,
            autoSackDeductionKg = current.autoSackDeductionKg,
            deductionType = current.deductionType,
            deductionValue = current.deductionValue,
            deductionKg = current.deductionKg,
            netWeightKg = current.netWeightKg,
            pricePerKg = current.pricePerKg,
            sourceDraftId = current.activeSourceDraftId
        )
    }

    fun saveAsWeighingDraft(
        onSave: suspend (WeighingDraft) -> Result<WeighingDraft>
    ) {
        val current = _uiState.value
        val party = current.sellerName.trim()
        val commodity = current.commodityName.trim()

        if (party.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Nama orang / pihak wajib diisi.") }
            return
        }
        if (commodity.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Jenis barang wajib diisi.") }
            return
        }

        val nonZeroWeights = mutableListOf<Double>()
        val nonZeroIndices = mutableListOf<Long>()
        current.parsedWeights.forEachIndexed { idx, value ->
            if (value > 0.0) {
                nonZeroWeights.add(value)
                nonZeroIndices.add((idx + 1).toLong())
            }
        }
        if (nonZeroWeights.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Isi minimal satu kotak timbangan lebih dari 0 kg.") }
            return
        }

        val draft = WeighingDraft(
            weighingDateMillis = current.transactionDateMillis,
            partyName = party,
            commodityName = commodity,
            note = current.noteInput.trim(),
            weights = nonZeroWeights,
            weightCellIndices = nonZeroIndices,
            grossWeightKg = current.grossWeightKg,
            sackCount = current.sackCount.toLong(),
            sackTarePerSackKg = current.sackTarePerSackKg,
            autoSackDeductionKg = current.autoSackDeductionKg,
            netAfterSackKg = current.weightAfterSackKg
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = onSave(draft)
            result.onSuccess { saved ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        savedDraft = saved
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = err.localizedMessage ?: "Gagal menyimpan draf timbangan."
                    )
                }
            }
        }
    }

    fun saveTransaction(
        onSave: suspend (WeighingTransaction, String?) -> Result<WeighingTransaction>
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
        current.parsedWeights.forEachIndexed { idx, value ->
            if (value > 0.0) {
                nonZeroWeights.add(value)
                nonZeroIndices.add((idx + 1).toLong())
            }
        }

        if (nonZeroWeights.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Isi minimal satu kotak timbangan lebih dari 0 kg.") }
            return
        }

        if (current.totalPrice > 0.0 && current.totalPaid > current.totalPrice + 1.0) {
            _uiState.update {
                it.copy(errorMessage = "Nominal pembayaran (Tunai + Bank) melebihi Total Harga.")
            }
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
            gridCapacity = current.gridCapacity.toLong(),
            sackTarePerSackKg = current.sackTarePerSackKg,
            autoSackDeductionKg = current.autoSackDeductionKg,
            deductionType = current.deductionType.name,
            deductionValue = current.deductionValue,
            deductionKg = current.deductionKg,
            netWeightKg = current.netWeightKg,
            pricePerKg = current.pricePerKg,
            totalPrice = current.totalPrice,
            cashPaid = current.cashPaid,
            bankPaid = current.bankPaid,
            unpaidAmount = current.unpaidAmount
        )
        val draftIdToDelete = current.activeSourceDraftId

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = onSave(tx, draftIdToDelete)
            result.onSuccess { saved ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        savedTransaction = saved,
                        activeSourceDraftId = null,
                        activeSourceDraftInfo = null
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
