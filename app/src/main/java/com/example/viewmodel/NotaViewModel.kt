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
import com.example.domain.PaymentFlowSelection
import com.example.domain.ThousandRoundingMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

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
    val manualPackagingInput: String = "",
    val deductionType: DeductionType = DeductionType.PERCENT,
    val deductionInput: String = "",
    val pricePerKgInput: String = "",
    val roundingMode: ThousandRoundingMode = ThousandRoundingMode.NONE,
    val balanceOffsetInput: String = "",
    val cashPaidInput: String = "",
    val bankPaidInput: String = "",
    val paymentSelection: PaymentFlowSelection = PaymentFlowSelection.UNSELECTED,
    val highlightPaymentSelection: Boolean = false,
    val highlightPriceInput: Boolean = false,
    val summaryExpanded: Boolean = false,
    val isVoiceActive: Boolean = false,
    val isSystemSpeaking: Boolean = false,
    val activeVoiceIndex: Int? = null,
    val voiceStatusText: String = "Mode Siap",
    val pendingFocusCellIndex: Int? = null,
    val activeSourceDraftId: String? = null,
    val activeSourceDraftInfo: String? = null,
    val editingStaffDraft: WeighingDraft? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val savedTransaction: WeighingTransaction? = null,
    val savedDraft: WeighingDraft? = null,
    val savedDraftWasEdit: Boolean = false,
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
    val subtotalBeforeRounding: Double = 0.0,
    val roundingAdjustment: Double = 0.0,
    val totalPrice: Double = 0.0,
    val balanceOffset: Double = 0.0,
    val remainingAfterOffset: Double = 0.0,
    val cashPaid: Double = 0.0,
    val bankPaid: Double = 0.0,
    val totalPaid: Double = 0.0,
    val unpaidAmount: Double = 0.0,
    val overpaidAmount: Double = 0.0
) {
    val isRetailSingleMode: Boolean
        get() = gridCapacity == CAPACITY_ECERAN

    val isCompactThirtyMode: Boolean
        get() = gridCapacity == CAPACITY_30

    val totalBlocks: Int
        get() = when (gridCapacity) {
            CAPACITY_ECERAN -> 1
            CAPACITY_30 -> TOTAL_BLOCKS_30
            else -> TOTAL_BLOCKS_300
        }

    val colsPerBlock: Int
        get() = COLS_PER_BLOCK

    val cellsPerBlock: Int
        get() = ROWS_PER_BLOCK * colsPerBlock

    val visibleCellCount: Int
        get() = (visibleBlocks * cellsPerBlock).coerceAtMost(gridCapacity)

    val isAllExpanded: Boolean
        get() = visibleBlocks >= totalBlocks

    val needsRoundingWarning: Boolean
        get() = CommodityRules.needsThousandRounding(subtotalBeforeRounding) &&
            roundingMode == ThousandRoundingMode.NONE

    val isPaymentFlowResolved: Boolean
        get() = totalPrice <= 0.5 ||
            remainingAfterOffset <= 0.5 ||
            paymentSelection != PaymentFlowSelection.UNSELECTED ||
            totalPaid > 0.5

    companion object {
        const val CAPACITY_ECERAN = 1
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
            val totalBlocks = when (gridCapacity) {
                CAPACITY_ECERAN -> 1
                CAPACITY_30 -> TOTAL_BLOCKS_30
                else -> TOTAL_BLOCKS_300
            }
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
    val gridCapacity: Int = NotaUiState.CAPACITY_300,
    initialRoundingMode: ThousandRoundingMode = ThousandRoundingMode.NONE
) : ViewModel() {

    private var savedDefaultRoundingMode: ThousandRoundingMode = initialRoundingMode

    private val initialVisibleBlocks = when (gridCapacity) {
        NotaUiState.CAPACITY_ECERAN -> 1
        NotaUiState.CAPACITY_30 -> NotaUiState.TOTAL_BLOCKS_30
        else -> NotaUiState.DEFAULT_VISIBLE_BLOCKS_300
    }

    private val _uiState = MutableStateFlow(
        NotaUiState(
            gridCapacity = gridCapacity,
            roundingMode = initialRoundingMode,
            cells = List(gridCapacity) { "" },
            parsedWeights = List(gridCapacity) { 0.0 },
            blocks = NotaUiState.buildInitialBlocks(gridCapacity),
            visibleBlocks = initialVisibleBlocks,
            summaryExpanded = gridCapacity == NotaUiState.CAPACITY_ECERAN
        ).recomputeAll()
    )
    val uiState: StateFlow<NotaUiState> = _uiState.asStateFlow()

    fun syncPreferredRoundingMode(preferred: ThousandRoundingMode?) {
        if (preferred == null || preferred == ThousandRoundingMode.NONE) return
        savedDefaultRoundingMode = preferred
        _uiState.update { state ->
            if (state.roundingMode == ThousandRoundingMode.NONE) {
                state.copy(roundingMode = preferred).recomputeFinancials()
            } else {
                state
            }
        }
    }

    private fun NotaUiState.recomputeFinancials(
        nextGrossWeightKg: Double = grossWeightKg,
        nextSackCount: Int = sackCount,
        nextThresholdKg: Double = sackThresholdKg,
        nextTarePerSackKg: Double = sackTarePerSackKg
    ): NotaUiState {
        val effectiveSackCount: Int
        val effectiveTarePerSack: Double
        val autoSack: Double
        if (isRetailSingleMode) {
            val manualPackaging = if (nextGrossWeightKg <= 0.0) {
                0.0
            } else {
                CommodityRules.parseDecimalInput(manualPackagingInput)
                    .coerceIn(0.0, nextGrossWeightKg)
            }
            autoSack = manualPackaging
            effectiveSackCount = if (manualPackaging > 0.0) 1 else 0
            effectiveTarePerSack = if (manualPackaging in 0.0001..50.0) manualPackaging else 0.0
        } else {
            effectiveSackCount = nextSackCount
            effectiveTarePerSack = nextTarePerSackKg
            autoSack = if (nextTarePerSackKg <= 0.0 || nextSackCount <= 0 || nextGrossWeightKg <= 0.0) {
                0.0
            } else {
                (nextSackCount * nextTarePerSackKg).coerceIn(0.0, nextGrossWeightKg)
            }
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
        val rawSubtotal = netKg * price
        val total = CommodityRules.applyThousandRounding(rawSubtotal, roundingMode)
        val roundingAdj = total - rawSubtotal
        val rawOffset = CommodityRules.parseDecimalInput(balanceOffsetInput).coerceAtLeast(0.0)
        val offset = if (total > 0.0) rawOffset.coerceAtMost(total) else rawOffset
        val remAfterOffset = (total - offset).coerceAtLeast(0.0)
        val effectiveCashInput = if (paymentSelection == PaymentFlowSelection.FULL_CASH) {
            Formatters.formatCurrencyForInput(remAfterOffset)
        } else {
            cashPaidInput
        }
        val effectiveBankInput = if (paymentSelection == PaymentFlowSelection.FULL_BANK) {
            Formatters.formatCurrencyForInput(remAfterOffset)
        } else {
            bankPaidInput
        }
        val cash = CommodityRules.parseDecimalInput(effectiveCashInput)
        val bank = CommodityRules.parseDecimalInput(effectiveBankInput)
        val paid = cash + bank
        val covered = paid + offset
        val unpaid = (total - covered).coerceAtLeast(0.0)
        val overpaid = (covered - total).coerceAtLeast(0.0)
        return copy(
            cashPaidInput = effectiveCashInput,
            bankPaidInput = effectiveBankInput,
            grossWeightKg = nextGrossWeightKg,
            sackThresholdKg = nextThresholdKg,
            sackTarePerSackKg = effectiveTarePerSack,
            sackCount = effectiveSackCount,
            autoSackDeductionKg = autoSack,
            weightAfterSackKg = afterSack,
            deductionValue = dedVal,
            deductionKg = dedKg,
            netWeightKg = netKg,
            pricePerKg = price,
            subtotalBeforeRounding = rawSubtotal,
            roundingAdjustment = roundingAdj,
            totalPrice = total,
            balanceOffset = offset,
            remainingAfterOffset = remAfterOffset,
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
        _uiState.update { state ->
            val trimmedNew = name.take(100)
            val changedParty = !trimmedNew.trim().equals(state.sellerName.trim(), ignoreCase = true)
            state.copy(
                sellerName = trimmedNew,
                balanceOffsetInput = if (changedParty) "" else state.balanceOffsetInput,
                errorMessage = null
            ).recomputeFinancials()
        }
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
                activeSourceDraftInfo = null,
                editingStaffDraft = null
            )
        }
    }

    fun cancelStaffEdit() {
        resetForm()
    }

    fun loadDraftForStaffEdit(draft: WeighingDraft) {
        if (!draft.canBeEditedByStaff()) return
        populateFromDraft(draft = draft, isStaffEditMode = true)
    }

    fun loadFromWeighingDraft(draft: WeighingDraft) {
        populateFromDraft(draft = draft, isStaffEditMode = false)
    }

    private fun populateFromDraft(draft: WeighingDraft, isStaffEditMode: Boolean) {
        val prev = _uiState.value
        val updatedCells = MutableList(prev.gridCapacity) { "" }
        var maxFilledIndex = -1
        draft.weights.forEachIndexed { idx, weight ->
            if (weight > 0.0) {
                val cellIndex = (draft.weightCellIndices.getOrElse(idx) { (idx + 1).toLong() } - 1L)
                    .toInt()
                    .coerceIn(0, prev.gridCapacity - 1)
                val formatted = Formatters.formatInputDecimal(weight)
                updatedCells[cellIndex] = formatted
                if (cellIndex > maxFilledIndex) maxFilledIndex = cellIndex
            }
        }
        val neededBlocks = if (prev.isCompactThirtyMode || prev.isRetailSingleMode) {
            prev.totalBlocks
        } else {
            val blockForMax = if (maxFilledIndex >= 0) (maxFilledIndex / prev.cellsPerBlock) + 1 else initialVisibleBlocks
            blockForMax.coerceIn(initialVisibleBlocks, prev.totalBlocks)
        }
        val isEceranDraft = draft.resolvedDraftKind() == com.example.data.model.StaffDraftKind.ECERAN || prev.isRetailSingleMode
        val packagingText = if (isEceranDraft && draft.autoSackDeductionKg > 0.0) {
            Formatters.formatInputDecimal(draft.autoSackDeductionKg)
        } else {
            ""
        }
        val deductionText = if (isEceranDraft && draft.deductionValue > 0.0) {
            Formatters.formatInputDecimal(draft.deductionValue)
        } else {
            ""
        }
        val priceText = if (isEceranDraft && draft.pricePerKg > 0.0) {
            Formatters.formatCurrencyForInput(draft.pricePerKg)
        } else {
            ""
        }
        val offsetText = if (isEceranDraft && draft.settledAmount > 0.5) {
            Formatters.formatCurrencyForInput(draft.settledAmount)
        } else {
            ""
        }
        val cashText = if (isEceranDraft && draft.cashPaid > 0.5) {
            Formatters.formatCurrencyForInput(draft.cashPaid)
        } else {
            ""
        }
        val bankText = if (isEceranDraft && draft.bankPaid > 0.5) {
            Formatters.formatCurrencyForInput(draft.bankPaid)
        } else {
            ""
        }
        val resolvedPaymentSelection = if (isEceranDraft) {
            when {
                draft.unpaidAmount <= 0.5 && draft.cashPaid > 0.5 && draft.bankPaid <= 0.5 -> PaymentFlowSelection.FULL_CASH
                draft.unpaidAmount <= 0.5 && draft.bankPaid > 0.5 && draft.cashPaid <= 0.5 -> PaymentFlowSelection.FULL_BANK
                draft.totalPrice > 0.5 -> PaymentFlowSelection.NOT_FULLY_PAID
                else -> PaymentFlowSelection.UNSELECTED
            }
        } else {
            PaymentFlowSelection.UNSELECTED
        }

        val infoLabel = if (isStaffEditMode) {
            null
        } else {
            buildString {
                append(draft.partyName.ifBlank { "Tanpa Nama" })
                append(" • ")
                append(draft.commodityName)
                if (draft.createdByDeviceName.isNotBlank()) {
                    append(" (")
                    append(draft.createdByDeviceName)
                    append(")")
                }
            }
        }
        _uiState.value = NotaUiState(
            gridCapacity = prev.gridCapacity,
            transactionDateMillis = draft.weighingDateMillis,
            sellerName = draft.partyName.take(100),
            commodityName = draft.commodityName.ifBlank { prev.commodityName }.take(80),
            noteInput = draft.note.take(160),
            commodityConfigs = prev.commodityConfigs,
            roundingMode = savedDefaultRoundingMode,
            cells = updatedCells,
            visibleBlocks = neededBlocks,
            manualPackagingInput = packagingText,
            deductionType = if (isEceranDraft) draft.resolvedDeductionType() else DeductionType.PERCENT,
            deductionInput = deductionText,
            pricePerKgInput = priceText,
            balanceOffsetInput = offsetText,
            cashPaidInput = cashText,
            bankPaidInput = bankText,
            paymentSelection = resolvedPaymentSelection,
            summaryExpanded = isEceranDraft,
            activeSourceDraftId = if (isStaffEditMode) null else draft.id.ifBlank { null },
            activeSourceDraftInfo = infoLabel,
            editingStaffDraft = if (isStaffEditMode) draft else null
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

    fun updateManualPackagingInput(rawValue: String) {
        val sanitized = CommodityRules.sanitizeDecimalString(rawValue)
        _uiState.update {
            it.copy(
                manualPackagingInput = sanitized,
                errorMessage = null
            ).recomputeFinancials()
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
        val sanitized = CommodityRules.sanitizeCurrencyInput(rawValue, maxLength = 15)
        _uiState.update {
            it.copy(
                pricePerKgInput = sanitized,
                highlightPriceInput = false,
                errorMessage = null
            ).recomputeFinancials()
        }
    }

    fun updateRoundingMode(mode: ThousandRoundingMode) {
        if (mode == ThousandRoundingMode.DOWN || mode == ThousandRoundingMode.UP) {
            savedDefaultRoundingMode = mode
        }
        _uiState.update { state ->
            state.copy(roundingMode = mode, errorMessage = null).recomputeFinancials()
        }
    }

    fun updateBalanceOffsetInput(rawValue: String, maxAvailableBalance: Double) {
        val sanitized = CommodityRules.sanitizeCurrencyInput(rawValue, maxLength = 15)
        val parsed = CommodityRules.parseDecimalInput(sanitized)
        val capped = if (maxAvailableBalance > 0.0 && parsed > maxAvailableBalance) {
            Formatters.formatCurrencyForInput(maxAvailableBalance)
        } else {
            sanitized
        }
        _uiState.update { state ->
            val updated = state.copy(balanceOffsetInput = capped, errorMessage = null).recomputeFinancials()
            val resolved = if (updated.remainingAfterOffset <= 0.5 && updated.balanceOffset > 0.5) {
                updated.copy(highlightPaymentSelection = false)
            } else {
                updated
            }
            if (resolved.overpaidAmount > 1.0 && resolved.bankPaid == 0.0 && resolved.cashPaid > 0.0) {
                resolved.copy(
                    cashPaidInput = Formatters.formatCurrencyForInput(resolved.remainingAfterOffset)
                ).recomputeFinancials()
            } else if (resolved.overpaidAmount > 1.0 && resolved.cashPaid == 0.0 && resolved.bankPaid > 0.0) {
                resolved.copy(
                    bankPaidInput = Formatters.formatCurrencyForInput(resolved.remainingAfterOffset)
                ).recomputeFinancials()
            } else {
                resolved
            }
        }
    }

    fun applyBalanceOffset(availablePositiveBalance: Double) {
        val cleanAvail = availablePositiveBalance.coerceAtLeast(0.0)
        _uiState.update { state ->
            val target = if (state.totalPrice > 0.0) {
                minOf(cleanAvail, state.totalPrice)
            } else {
                cleanAvail
            }
            val recomputed = state.copy(
                balanceOffsetInput = Formatters.formatCurrencyForInput(target),
                errorMessage = null
            ).recomputeFinancials()
            val clearedHighlight = if (recomputed.remainingAfterOffset <= 0.5 && recomputed.balanceOffset > 0.5) {
                recomputed.copy(highlightPaymentSelection = false)
            } else {
                recomputed
            }
            when {
                clearedHighlight.overpaidAmount > 1.0 && clearedHighlight.bankPaid == 0.0 -> clearedHighlight.copy(
                    cashPaidInput = Formatters.formatCurrencyForInput(clearedHighlight.remainingAfterOffset),
                    bankPaidInput = ""
                ).recomputeFinancials()
                clearedHighlight.overpaidAmount > 1.0 && clearedHighlight.cashPaid == 0.0 -> clearedHighlight.copy(
                    cashPaidInput = "",
                    bankPaidInput = Formatters.formatCurrencyForInput(clearedHighlight.remainingAfterOffset)
                ).recomputeFinancials()
                else -> clearedHighlight
            }
        }
    }

    fun clearBalanceOffset() {
        _uiState.update {
            it.copy(balanceOffsetInput = "", errorMessage = null).recomputeFinancials()
        }
    }

    fun updateCashPaidInput(rawValue: String) {
        val sanitized = CommodityRules.sanitizeCurrencyInput(rawValue, maxLength = 15)
        _uiState.update { state ->
            val provisional = state.copy(
                cashPaidInput = sanitized,
                paymentSelection = if (state.paymentSelection == PaymentFlowSelection.FULL_CASH || state.paymentSelection == PaymentFlowSelection.FULL_BANK) {
                    PaymentFlowSelection.NOT_FULLY_PAID
                } else {
                    state.paymentSelection
                },
                errorMessage = null
            ).recomputeFinancials()
            val nextSelection = when {
                provisional.totalPaid > 0.5 && provisional.unpaidAmount <= 0.5 && provisional.bankPaid <= 0.5 -> PaymentFlowSelection.FULL_CASH
                provisional.totalPaid > 0.5 && provisional.unpaidAmount <= 0.5 && provisional.cashPaid <= 0.5 -> PaymentFlowSelection.FULL_BANK
                provisional.totalPaid > 0.5 -> PaymentFlowSelection.NOT_FULLY_PAID
                state.paymentSelection == PaymentFlowSelection.NOT_FULLY_PAID -> PaymentFlowSelection.NOT_FULLY_PAID
                else -> PaymentFlowSelection.UNSELECTED
            }
            provisional.copy(
                paymentSelection = nextSelection,
                highlightPaymentSelection = if (nextSelection != PaymentFlowSelection.UNSELECTED) false else provisional.highlightPaymentSelection
            )
        }
    }

    fun updateBankPaidInput(rawValue: String) {
        val sanitized = CommodityRules.sanitizeCurrencyInput(rawValue, maxLength = 15)
        _uiState.update { state ->
            val provisional = state.copy(
                bankPaidInput = sanitized,
                paymentSelection = if (state.paymentSelection == PaymentFlowSelection.FULL_CASH || state.paymentSelection == PaymentFlowSelection.FULL_BANK) {
                    PaymentFlowSelection.NOT_FULLY_PAID
                } else {
                    state.paymentSelection
                },
                errorMessage = null
            ).recomputeFinancials()
            val nextSelection = when {
                provisional.totalPaid > 0.5 && provisional.unpaidAmount <= 0.5 && provisional.cashPaid <= 0.5 -> PaymentFlowSelection.FULL_BANK
                provisional.totalPaid > 0.5 && provisional.unpaidAmount <= 0.5 && provisional.bankPaid <= 0.5 -> PaymentFlowSelection.FULL_CASH
                provisional.totalPaid > 0.5 -> PaymentFlowSelection.NOT_FULLY_PAID
                state.paymentSelection == PaymentFlowSelection.NOT_FULLY_PAID -> PaymentFlowSelection.NOT_FULLY_PAID
                else -> PaymentFlowSelection.UNSELECTED
            }
            provisional.copy(
                paymentSelection = nextSelection,
                highlightPaymentSelection = if (nextSelection != PaymentFlowSelection.UNSELECTED) false else provisional.highlightPaymentSelection
            )
        }
    }

    fun payFullCash() {
        _uiState.update { state ->
            state.copy(
                paymentSelection = PaymentFlowSelection.FULL_CASH,
                cashPaidInput = Formatters.formatCurrencyForInput(state.remainingAfterOffset),
                bankPaidInput = "",
                highlightPaymentSelection = false,
                errorMessage = null
            ).recomputeFinancials()
        }
    }

    fun payFullBank() {
        _uiState.update { state ->
            state.copy(
                paymentSelection = PaymentFlowSelection.FULL_BANK,
                cashPaidInput = "",
                bankPaidInput = Formatters.formatCurrencyForInput(state.remainingAfterOffset),
                highlightPaymentSelection = false,
                errorMessage = null
            ).recomputeFinancials()
        }
    }

    fun selectNotFullyPaid() {
        _uiState.update { state ->
            val clearFullPaid = state.unpaidAmount <= 0.5 && state.totalPaid > 0.5
            state.copy(
                paymentSelection = PaymentFlowSelection.NOT_FULLY_PAID,
                cashPaidInput = if (clearFullPaid) "" else state.cashPaidInput,
                bankPaidInput = if (clearFullPaid) "" else state.bankPaidInput,
                highlightPaymentSelection = false,
                errorMessage = null
            ).recomputeFinancials()
        }
    }

    fun clearPayments() = selectNotFullyPaid()

    fun toggleSummaryExpanded() {
        _uiState.update { it.copy(summaryExpanded = !it.summaryExpanded) }
    }

    fun setSummaryExpanded(expanded: Boolean) {
        _uiState.update { it.copy(summaryExpanded = expanded) }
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
            _uiState.update { it.copy(savedDraft = null, savedDraftWasEdit = false) }
        }
    }

    fun resetForm() {
        val prev = _uiState.value
        _uiState.value = NotaUiState(
            gridCapacity = prev.gridCapacity,
            transactionDateMillis = System.currentTimeMillis(),
            commodityName = prev.commodityName.ifBlank { prev.commodityConfigs.firstOrNull()?.name ?: "Cengkeh" },
            commodityConfigs = prev.commodityConfigs,
            roundingMode = savedDefaultRoundingMode,
            cells = List(prev.gridCapacity) { "" },
            parsedWeights = List(prev.gridCapacity) { 0.0 },
            blocks = NotaUiState.buildInitialBlocks(prev.gridCapacity),
            visibleBlocks = initialVisibleBlocks,
            manualPackagingInput = "",
            summaryExpanded = prev.isRetailSingleMode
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
        onSave: suspend (WeighingDraft) -> Result<WeighingDraft>,
        onUpdateEdit: (suspend (WeighingDraft, WeighingDraft) -> Result<WeighingDraft>)? = null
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

        val kind = if (current.isCompactThirtyMode) {
            com.example.data.model.StaffDraftKind.NOTA_30
        } else {
            com.example.data.model.StaffDraftKind.NOTA_300
        }
        val editingOriginal = current.editingStaffDraft
        val draft = WeighingDraft(
            id = editingOriginal?.id.orEmpty(),
            draftKind = kind.name,
            gridCapacity = kind.defaultGridCapacity,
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
            val result = if (editingOriginal != null && onUpdateEdit != null) {
                onUpdateEdit(editingOriginal, draft)
            } else {
                onSave(draft)
            }
            result.onSuccess { saved ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        editingStaffDraft = null,
                        savedDraft = saved,
                        savedDraftWasEdit = editingOriginal != null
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

    fun saveEceranAsStaffDraft(
        onSave: suspend (WeighingDraft) -> Result<WeighingDraft>,
        onUpdateEdit: suspend (WeighingDraft, WeighingDraft) -> Result<WeighingDraft>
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
            _uiState.update { it.copy(errorMessage = "Isi berat timbangan lebih dari 0 kg.") }
            return
        }
        if (current.netWeightKg <= 0.0) {
            _uiState.update {
                it.copy(errorMessage = "Berat Netto harus lebih dari 0 kg. Periksa potongan kemasan atau potongan tambahan.")
            }
            return
        }
        if (current.pricePerKg <= 0.0 || current.totalPrice <= 0.0) {
            _uiState.update {
                it.copy(
                    summaryExpanded = true,
                    highlightPriceInput = true,
                    errorMessage = "Isi Harga / Kilo dan rincian potongan terlebih dahulu sebelum menyimpan."
                )
            }
            return
        }
        if (!current.isPaymentFlowResolved) {
            _uiState.update {
                it.copy(
                    summaryExpanded = true,
                    highlightPaymentSelection = true,
                    errorMessage = "Pilih alur pembayaran (Lunas Tunai, Lunas Bank, atau Belum Bayar Penuh) terlebih dahulu."
                )
            }
            return
        }
        if (current.totalPrice > 0.0 && (current.totalPaid + current.balanceOffset) > current.totalPrice + 1.0) {
            _uiState.update {
                it.copy(
                    summaryExpanded = true,
                    errorMessage = "Total pembayaran (Tunai + Bank + Potong Saldo) melebihi Total Harga."
                )
            }
            return
        }

        val editingOriginal = current.editingStaffDraft
        val draft = WeighingDraft(
            id = editingOriginal?.id.orEmpty(),
            draftKind = com.example.data.model.StaffDraftKind.ECERAN.name,
            gridCapacity = com.example.data.model.StaffDraftKind.ECERAN.defaultGridCapacity,
            weighingDateMillis = current.transactionDateMillis,
            partyName = seller,
            commodityName = commodity,
            note = current.noteInput.trim(),
            weights = nonZeroWeights.take(1),
            weightCellIndices = nonZeroIndices.take(1),
            grossWeightKg = current.grossWeightKg,
            sackCount = current.sackCount.toLong(),
            sackTarePerSackKg = current.sackTarePerSackKg,
            autoSackDeductionKg = current.autoSackDeductionKg,
            netAfterSackKg = current.weightAfterSackKg,
            deductionType = current.deductionType.name,
            deductionValue = current.deductionValue,
            deductionKg = current.deductionKg,
            netWeightKg = current.netWeightKg,
            pricePerKg = current.pricePerKg,
            totalPrice = current.totalPrice,
            cashPaid = current.cashPaid,
            bankPaid = current.bankPaid,
            unpaidAmount = current.unpaidAmount,
            settledAmount = current.balanceOffset
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = if (editingOriginal != null) {
                onUpdateEdit(editingOriginal, draft)
            } else {
                onSave(draft)
            }
            result.onSuccess { saved ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        editingStaffDraft = null,
                        savedDraft = saved,
                        savedDraftWasEdit = editingOriginal != null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = err.localizedMessage ?: "Gagal menyimpan Nota Eceran."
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
            _uiState.update {
                it.copy(
                    errorMessage = if (current.isRetailSingleMode) {
                        "Isi berat timbangan lebih dari 0 kg."
                    } else {
                        "Isi minimal satu kotak timbangan lebih dari 0 kg."
                    }
                )
            }
            return
        }

        if (current.netWeightKg <= 0.0) {
            _uiState.update {
                it.copy(errorMessage = "Berat Netto harus lebih dari 0 kg. Periksa potongan kemasan atau potongan tambahan.")
            }
            return
        }

        // Auto push-open bottom panel when price or payment flow is still missing
        if (current.pricePerKg <= 0.0 || current.totalPrice <= 0.0) {
            _uiState.update {
                it.copy(
                    summaryExpanded = true,
                    highlightPriceInput = true,
                    errorMessage = "Isi Harga / Kilo dan rincian potongan terlebih dahulu sebelum menyimpan."
                )
            }
            return
        }

        if (!current.isPaymentFlowResolved) {
            _uiState.update {
                it.copy(
                    summaryExpanded = true,
                    highlightPaymentSelection = true,
                    errorMessage = "Pilih alur pembayaran (Lunas Tunai, Lunas Bank, atau Belum Bayar Penuh) terlebih dahulu."
                )
            }
            return
        }

        if (current.totalPrice > 0.0 && (current.totalPaid + current.balanceOffset) > current.totalPrice + 1.0) {
            _uiState.update {
                it.copy(
                    summaryExpanded = true,
                    errorMessage = "Total pembayaran (Tunai + Bank + Potong Saldo) melebihi Total Harga."
                )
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
            unpaidAmount = current.unpaidAmount,
            settledAmount = current.balanceOffset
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
