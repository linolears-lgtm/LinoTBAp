package com.example.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CommodityConfig
import com.example.data.model.CustomerContact
import com.example.data.model.DeductionType
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialAccountType
import com.example.data.model.PaymentAllocation
import com.example.data.model.WeighingDraft
import com.example.data.model.WeighingRecord
import com.example.data.model.WeighingSaleDraft
import com.example.data.model.WeighingTransaction
import com.example.domain.AccountBalanceCalculator
import com.example.domain.CommodityRules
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

data class VoiceWriteOutcome(
    val writtenValue: String,
    val writtenCellIndex: Int,
    val isAllFull: Boolean,
    val gridCapacity: Int
)

data class MultiVoiceWriteOutcome(
    val writtenValues: List<String>,
    val lastWrittenCellIndex: Int,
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
data class EceranExtraLine(
    val id: String,
    val commodityName: String,
    val weightInput: String = "",
    val packagingInput: String = "",
    val deductionType: DeductionType = DeductionType.PERCENT,
    val deductionInput: String = "",
    val pricePerKgInput: String = "",
    val priceManuallyEdited: Boolean = false
) {
    val grossKg: Double
        get() = CommodityRules.parseDecimalInput(weightInput).coerceAtLeast(0.0)

    val packagingKg: Double
        get() = if (grossKg <= 0.0) {
            0.0
        } else {
            CommodityRules.parseDecimalInput(packagingInput).coerceIn(0.0, grossKg)
        }

    val afterPackagingKg: Double
        get() = (grossKg - packagingKg).coerceAtLeast(0.0)

    val deductionValue: Double
        get() = CommodityRules.parseDecimalInput(deductionInput).coerceAtLeast(0.0)

    val deductionKg: Double
        get() = if (afterPackagingKg <= 0.0) {
            0.0
        } else {
            when (deductionType) {
                DeductionType.PERCENT -> (afterPackagingKg * (deductionValue / 100.0)).coerceIn(0.0, afterPackagingKg)
                DeductionType.KG -> deductionValue.coerceIn(0.0, afterPackagingKg)
            }
        }

    val netKg: Double
        get() = (afterPackagingKg - deductionKg).coerceAtLeast(0.0)

    val pricePerKg: Double
        get() = CommodityRules.parseDecimalInput(pricePerKgInput).coerceAtLeast(0.0)

    val rawSubtotal: Double
        get() = netKg * pricePerKg
}

@Immutable
data class NotaUiState(
    val gridCapacity: Int = CAPACITY_300,
    val isCashNonMember: Boolean = false,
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
    val priceManuallyEdited: Boolean = false,
    val eceranExtraLines: List<EceranExtraLine> = emptyList(),
    val roundingMode: ThousandRoundingMode = ThousandRoundingMode.NONE,
    val balanceOffsetInput: String = "",
    val cashPaidInput: String = "",
    val bankPaidInput: String = "",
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
    val summaryExpanded: Boolean = false,
    val isVoiceActive: Boolean = false,
    val isSystemSpeaking: Boolean = false,
    val activeVoiceIndex: Int? = null,
    val voiceStatusText: String = "Mode Siap",
    val voiceRmsLevel: Float = 0f,
    val voiceTranscript: String = "",
    val pendingFocusCellIndex: Int? = null,
    val activeSourceDraftId: String? = null,
    val activeSourceDraftInfo: String? = null,
    val activeSourceDraftCreatorDeviceId: String = "",
    val activeSourceDraftCreatorDeviceName: String = "",
    val editingStaffDraft: WeighingDraft? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val savedTransaction: WeighingTransaction? = null,
    val savedMultiTransactions: List<WeighingTransaction> = emptyList(),
    val savedDraft: WeighingDraft? = null,
    val savedDraftWasEdit: Boolean = false,
    val savedWeighingRecord: WeighingRecord? = null,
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
    val isMultiItemEceran: Boolean
        get() = isRetailSingleMode && eceranExtraLines.isNotEmpty()

    val totalEceranItemCount: Int
        get() = if (isRetailSingleMode) 1 + eceranExtraLines.size else 1

    val combinedNetWeightKg: Double
        get() = if (isRetailSingleMode) netWeightKg + eceranExtraLines.sumOf { it.netKg } else netWeightKg
    val bankTransferDetail: String
        get() = if (bankPaid > 0.5 || paymentSelection == PaymentFlowSelection.FULL_BANK) {
            TransferDetailFormatter.buildPurchaseTransferDetail(
                warehouseBank = selectedBankAccount,
                customerBankName = counterpartyBankName,
                customerAccountNumber = counterpartyAccountNumber,
                customerAccountHolder = counterpartyAccountHolder
            )
        } else {
            ""
        }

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
        val extraSubtotal = if (isRetailSingleMode && eceranExtraLines.isNotEmpty()) {
            eceranExtraLines.sumOf { it.rawSubtotal }
        } else {
            0.0
        }
        val rawSubtotal = (netKg * price) + extraSubtotal
        val total = CommodityRules.applyThousandRounding(rawSubtotal, roundingMode)
        val roundingAdj = total - rawSubtotal
        val rawOffset = CommodityRules.parseDecimalInput(balanceOffsetInput).coerceAtLeast(0.0)
        val offset = if (total > 0.0) rawOffset.coerceAtMost(total) else rawOffset
        val remAfterOffset = (total - offset).coerceAtLeast(0.0)
        val effectiveCashInput: String
        val effectiveBankInput: String
        val cash: Double
        val bank: Double
        if (paymentDrafts.isNotEmpty()) {
            val summary = PaymentAllocationHelper.summarize(paymentDrafts, remAfterOffset)
            cash = summary.cashTotal
            bank = summary.bankTotal
            effectiveCashInput = if (cash > 0.5) Formatters.formatCurrencyForInput(cash) else ""
            effectiveBankInput = if (bank > 0.5) Formatters.formatCurrencyForInput(bank) else ""
        } else {
            effectiveCashInput = if (paymentSelection == PaymentFlowSelection.FULL_CASH) {
                Formatters.formatCurrencyForInput(remAfterOffset)
            } else {
                cashPaidInput
            }
            effectiveBankInput = if (paymentSelection == PaymentFlowSelection.FULL_BANK) {
                Formatters.formatCurrencyForInput(remAfterOffset)
            } else {
                bankPaidInput
            }
            cash = CommodityRules.parseDecimalInput(effectiveCashInput)
            bank = CommodityRules.parseDecimalInput(effectiveBankInput)
        }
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

    fun setCashNonMemberMode(enabled: Boolean) {
        _uiState.update { state ->
            if (enabled) {
                state.copy(
                    isCashNonMember = true,
                    sellerName = CASH_NON_MEMBER_LABEL,
                    balanceOffsetInput = "",
                    priceManuallyEdited = false,
                    paymentSelection = PaymentFlowSelection.FULL_CASH,
                    paymentDrafts = emptyList(),
                    bankPaidInput = "",
                    highlightPaymentSelection = false,
                    errorMessage = null
                ).recomputeFinancials()
            } else {
                val clearedSeller = if (state.sellerName.trim().equals(CASH_NON_MEMBER_LABEL, ignoreCase = true)) {
                    ""
                } else {
                    state.sellerName
                }
                state.copy(
                    isCashNonMember = false,
                    sellerName = clearedSeller,
                    priceManuallyEdited = false,
                    paymentSelection = PaymentFlowSelection.UNSELECTED,
                    cashPaidInput = "",
                    bankPaidInput = "",
                    errorMessage = null
                ).recomputeFinancials()
            }
        }
    }

    fun updateSellerName(name: String) {
        _uiState.update { state ->
            val trimmedNew = name.take(100)
            val changedParty = !trimmedNew.trim().equals(state.sellerName.trim(), ignoreCase = true)
            state.copy(
                sellerName = trimmedNew,
                balanceOffsetInput = if (changedParty) "" else state.balanceOffsetInput,
                priceManuallyEdited = if (changedParty) false else state.priceManuallyEdited,
                errorMessage = null
            ).recomputeFinancials()
        }
    }

    fun updateCommodityName(name: String) {
        _uiState.update { state ->
            val next = name.take(80)
            val changed = !next.trim().equals(state.commodityName.trim(), ignoreCase = true)
            state.copy(
                commodityName = next,
                priceManuallyEdited = if (changed) false else state.priceManuallyEdited,
                errorMessage = null
            ).recomputeCommodityRulesOnly()
        }
    }

    fun applyDefaultPriceIfNotManuallyEdited(pricePerKg: Double?) {
        val suggested = pricePerKg?.takeIf { it > 0.5 } ?: return
        _uiState.update { state ->
            if (state.priceManuallyEdited || state.editingStaffDraft != null) return@update state
            val formatted = Formatters.formatCurrencyForInput(suggested)
            if (state.pricePerKgInput == formatted) return@update state
            state.copy(
                pricePerKgInput = formatted,
                highlightPriceInput = false
            ).recomputeFinancials()
        }
    }

    fun applyReminderPrice(pricePerKg: Double) {
        if (pricePerKg <= 0.5) return
        _uiState.update { state ->
            state.copy(
                pricePerKgInput = Formatters.formatCurrencyForInput(pricePerKg),
                priceManuallyEdited = true,
                highlightPriceInput = false,
                errorMessage = null
            ).recomputeFinancials()
        }
    }

    fun prefillForCustomerShortcut(sellerName: String) {
        val cleanName = sellerName.trim().take(100)
        resetForm()
        _uiState.update { state ->
            state.copy(
                isCashNonMember = false,
                sellerName = cleanName,
                priceManuallyEdited = false,
                paymentSelection = PaymentFlowSelection.UNSELECTED,
                cashPaidInput = "",
                bankPaidInput = "",
                balanceOffsetInput = "",
                errorMessage = null
            ).recomputeFinancials()
        }
    }

    fun addEceranExtraLine(defaultCommodity: String, defaultPricePerKg: Double?) {
        _uiState.update { state ->
            if (!state.isRetailSingleMode) return@update state
            val nextCommodity = defaultCommodity.trim().ifBlank { state.commodityName.ifBlank { "Cengkeh" } }
            val nextPrice = defaultPricePerKg?.takeIf { it > 0.5 }
                ?.let { Formatters.formatCurrencyForInput(it) }
                ?: ""
            val newLine = EceranExtraLine(
                id = "ec_${System.nanoTime()}",
                commodityName = nextCommodity,
                pricePerKgInput = nextPrice,
                priceManuallyEdited = false
            )
            state.copy(
                eceranExtraLines = state.eceranExtraLines + newLine,
                errorMessage = null
            ).recomputeFinancials()
        }
    }

    fun removeEceranExtraLine(lineId: String) {
        _uiState.update { state ->
            state.copy(
                eceranExtraLines = state.eceranExtraLines.filterNot { it.id == lineId },
                errorMessage = null
            ).recomputeFinancials()
        }
    }

    fun updateEceranExtraLineCommodity(lineId: String, commodity: String, defaultPricePerKg: Double?) {
        _uiState.update { state ->
            val updated = state.eceranExtraLines.map { line ->
                if (line.id != lineId) line
                else {
                    val clean = commodity.take(80)
                    val changed = !clean.trim().equals(line.commodityName.trim(), ignoreCase = true)
                    val autoPrice = if (changed && defaultPricePerKg != null && defaultPricePerKg > 0.5) {
                        Formatters.formatCurrencyForInput(defaultPricePerKg)
                    } else if (changed) {
                        ""
                    } else {
                        line.pricePerKgInput
                    }
                    line.copy(
                        commodityName = clean,
                        pricePerKgInput = autoPrice,
                        priceManuallyEdited = if (changed) false else line.priceManuallyEdited
                    )
                }
            }
            state.copy(eceranExtraLines = updated, errorMessage = null).recomputeFinancials()
        }
    }

    fun updateEceranExtraLineWeight(lineId: String, raw: String) {
        val sanitized = CommodityRules.sanitizeDecimalString(raw)
        _uiState.update { state ->
            state.copy(
                eceranExtraLines = state.eceranExtraLines.map { if (it.id == lineId) it.copy(weightInput = sanitized) else it },
                errorMessage = null
            ).recomputeFinancials()
        }
    }

    fun updateEceranExtraLinePackaging(lineId: String, raw: String) {
        val sanitized = CommodityRules.sanitizeDecimalString(raw)
        _uiState.update { state ->
            state.copy(
                eceranExtraLines = state.eceranExtraLines.map { if (it.id == lineId) it.copy(packagingInput = sanitized) else it },
                errorMessage = null
            ).recomputeFinancials()
        }
    }

    fun updateEceranExtraLineDeductionType(lineId: String, type: DeductionType) {
        _uiState.update { state ->
            state.copy(
                eceranExtraLines = state.eceranExtraLines.map { if (it.id == lineId) it.copy(deductionType = type) else it },
                errorMessage = null
            ).recomputeFinancials()
        }
    }

    fun updateEceranExtraLineDeduction(lineId: String, raw: String) {
        val sanitized = CommodityRules.sanitizeDecimalString(raw)
        _uiState.update { state ->
            state.copy(
                eceranExtraLines = state.eceranExtraLines.map { if (it.id == lineId) it.copy(deductionInput = sanitized) else it },
                errorMessage = null
            ).recomputeFinancials()
        }
    }

    fun updateEceranExtraLinePrice(lineId: String, raw: String) {
        val sanitized = CommodityRules.sanitizeCurrencyInput(raw, maxLength = 15)
        _uiState.update { state ->
            state.copy(
                eceranExtraLines = state.eceranExtraLines.map {
                    if (it.id == lineId) it.copy(pricePerKgInput = sanitized, priceManuallyEdited = true) else it
                },
                errorMessage = null
            ).recomputeFinancials()
        }
    }

    fun dismissSavedMultiDialog(resetAfter: Boolean) {
        if (resetAfter) {
            resetForm()
        } else {
            _uiState.update { it.copy(savedMultiTransactions = emptyList()) }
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
            activeSourceDraftCreatorDeviceId = if (isStaffEditMode) "" else draft.createdByDeviceId,
            activeSourceDraftCreatorDeviceName = if (isStaffEditMode) "" else draft.createdByDeviceName,
            selectedBankAccountId = prev.selectedBankAccountId,
            selectedBankAccountName = prev.selectedBankAccountName,
            selectedBankAccount = prev.selectedBankAccount,
            editingStaffDraft = if (isStaffEditMode) draft else null
        ).recomputeAll()
    }

    fun syncDefaultAccounts(snapshot: MultiAccountFinancialSnapshot) {
        _uiState.update { state ->
            val allCashChoices = snapshot.cashAccounts + snapshot.staffEceranAccounts
            val preferredStaffWallet = if (
                state.isRetailSingleMode &&
                (state.activeSourceDraftCreatorDeviceId.isNotBlank() || state.activeSourceDraftCreatorDeviceName.isNotBlank())
            ) {
                AccountBalanceCalculator.findStaffEceranAccount(
                    accounts = snapshot.allAccountSummaries,
                    staffIdOrDeviceId = state.activeSourceDraftCreatorDeviceId,
                    staffName = state.activeSourceDraftCreatorDeviceName
                )?.account
            } else {
                null
            }

            val existingCash = allCashChoices.firstOrNull { it.account.id == state.selectedCashAccountId }?.account
            val resolvedCash = existingCash
                ?: preferredStaffWallet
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
                priceManuallyEdited = true,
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
                paymentDrafts = emptyList(),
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
                paymentDrafts = emptyList(),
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
                paymentDrafts = emptyList(),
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
                paymentDrafts = emptyList(),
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
                paymentDrafts = if (clearFullPaid) emptyList() else state.paymentDrafts,
                cashPaidInput = if (clearFullPaid) "" else state.cashPaidInput,
                bankPaidInput = if (clearFullPaid) "" else state.bankPaidInput,
                highlightPaymentSelection = false,
                errorMessage = null
            ).recomputeFinancials()
        }
    }

    fun clearPayments() = selectNotFullyPaid()

    private fun NotaUiState.ensureDraftRows(allAccounts: List<FinancialAccount>): List<PaymentAllocationDraft> {
        if (paymentDrafts.isNotEmpty()) return paymentDrafts
        val list = mutableListOf<PaymentAllocationDraft>()
        val cashAcc = allAccounts.firstOrNull { it.id == selectedCashAccountId }
            ?: allAccounts.firstOrNull { !it.archived && it.resolvedType() == FinancialAccountType.CASH }
        val bankAcc = allAccounts.firstOrNull { it.id == selectedBankAccountId }
            ?: allAccounts.firstOrNull { !it.archived && it.resolvedType() == FinancialAccountType.BANK }
        if (cashPaid > 0.5) {
            list.add(PaymentAllocationHelper.buildSingleRow(cashAcc, FinancialAccountType.CASH, cashPaid, "nota_pay_1"))
        }
        if (bankPaid > 0.5) {
            list.add(PaymentAllocationHelper.buildSingleRow(bankAcc, FinancialAccountType.BANK, bankPaid, "nota_pay_${list.size + 1}"))
        }
        if (list.isEmpty()) {
            val defaultAcc = if (paymentSelection == PaymentFlowSelection.FULL_BANK) bankAcc else cashAcc
            val defaultType = if (paymentSelection == PaymentFlowSelection.FULL_BANK) FinancialAccountType.BANK else FinancialAccountType.CASH
            list.add(PaymentAllocationHelper.buildSingleRow(defaultAcc, defaultType, 0.0, "nota_pay_1"))
        }
        return list
    }

    private fun applyDraftsUpdate(
        state: NotaUiState,
        newDrafts: List<PaymentAllocationDraft>,
        allAccounts: List<FinancialAccount>
    ): NotaUiState {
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
            selectedCashAccountId = summary.primaryCashAccountId.ifBlank { state.selectedCashAccountId },
            selectedCashAccountName = summary.primaryCashAccountName.ifBlank { state.selectedCashAccountName },
            selectedBankAccountId = summary.primaryBankAccountId.ifBlank { state.selectedBankAccountId },
            selectedBankAccountName = summary.primaryBankAccountName.ifBlank { state.selectedBankAccountName },
            selectedBankAccount = firstBankAcc,
            highlightPaymentSelection = false,
            errorMessage = null
        ).recomputeFinancials()
    }

    fun addPaymentMethodRow(allAccounts: List<FinancialAccount>) {
        _uiState.update { state ->
            val base = state.ensureDraftRows(allAccounts).toMutableList()
            val summary = PaymentAllocationHelper.summarize(base, state.remainingAfterOffset)
            val nextAcc = PaymentAllocationHelper.pickNextAccount(allAccounts, base)
            val rowId = "nota_pay_${System.nanoTime()}"
            base.add(
                PaymentAllocationHelper.buildSingleRow(
                    account = nextAcc,
                    fallbackType = nextAcc?.resolvedType() ?: FinancialAccountType.BANK,
                    amount = summary.remainingUnpaid,
                    rowId = rowId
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
                voiceStatusText = statusText,
                voiceRmsLevel = 0f,
                voiceTranscript = ""
            )
        }
    }

    fun setSystemSpeaking(speaking: Boolean) {
        _uiState.update {
            it.copy(
                isSystemSpeaking = speaking,
                voiceRmsLevel = if (speaking) 0f else it.voiceRmsLevel
            )
        }
    }

    fun setVoiceStatus(message: String) {
        _uiState.update { it.copy(voiceStatusText = message) }
    }

    fun setVoiceRmsLevel(level: Float) {
        _uiState.update { it.copy(voiceRmsLevel = level.coerceIn(0f, 1f)) }
    }

    fun setVoiceTranscript(transcript: String) {
        _uiState.update { it.copy(voiceTranscript = transcript.take(90)) }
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

    fun recordVoiceNumbers(rawNumbers: List<String>): MultiVoiceWriteOutcome? {
        val cleanedList = rawNumbers.mapNotNull { raw ->
            val sanitized = CommodityRules.sanitizeDecimalString(raw)
            if (sanitized.isNotBlank() && CommodityRules.parseDecimalInput(sanitized) > 0.0) sanitized else null
        }
        if (cleanedList.isEmpty()) return null

        val state = _uiState.value
        var targetIndex = state.activeVoiceIndex ?: state.cells.indexOfFirst { it.isBlank() }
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

        val written = mutableListOf<String>()
        var lastWritten = targetIndex
        var updatedState = state
        for (value in cleanedList) {
            if (targetIndex !in 0 until updatedState.gridCapacity) break
            val blockIdx = targetIndex / updatedState.cellsPerBlock
            val nextVisibleBlocks = if (!updatedState.isCompactThirtyMode && blockIdx >= updatedState.visibleBlocks) {
                (blockIdx + 3).coerceAtMost(updatedState.totalBlocks)
            } else {
                updatedState.visibleBlocks
            }
            updatedState = updatedState.applySingleCellChange(
                cellIndex = targetIndex,
                sanitizedValue = value,
                nextVisibleBlocks = nextVisibleBlocks,
                nextActiveVoiceIndex = targetIndex,
                nextVoiceStatusText = "Tertulis: ${written.plus(value).joinToString(", ")}"
            )
            written.add(value)
            lastWritten = targetIndex
            targetIndex++
        }

        if (written.isEmpty()) return null
        val isAllFull = lastWritten >= updatedState.gridCapacity - 1
        _uiState.value = updatedState
        return MultiVoiceWriteOutcome(
            writtenValues = written,
            lastWrittenCellIndex = lastWritten,
            isAllFull = isAllFull,
            gridCapacity = updatedState.gridCapacity
        )
    }

    fun clearAllVoiceCells() {
        _uiState.update { state ->
            val emptyCells = List(state.gridCapacity) { "" }
            val emptyWeights = List(state.gridCapacity) { 0.0 }
            state.copy(
                cells = emptyCells,
                parsedWeights = emptyWeights,
                blocks = NotaUiState.buildAllBlocks(state.gridCapacity, emptyCells, emptyWeights),
                activeVoiceIndex = if (state.isVoiceActive) 0 else null,
                voiceStatusText = "Semua kotak dikosongkan",
                errorMessage = null
            ).recomputeAll()
        }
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

    fun dismissSavedWeighingRecordDialog(resetAfter: Boolean) {
        if (resetAfter) {
            resetForm()
        } else {
            _uiState.update { it.copy(savedWeighingRecord = null) }
        }
    }

    fun saveAsNonLedgerWeighingRecord(
        moistureDeductionKg: Double,
        dirtDeductionKg: Double,
        extraNote: String,
        sourceDeviceName: String,
        onSave: suspend (WeighingRecord, String?) -> Result<WeighingRecord>
    ) {
        val current = _uiState.value
        val party = current.sellerName.trim()
        val commodity = current.commodityName.trim()

        if (party.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Nama penyetor / pihak wajib diisi.") }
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

        val safeMoisture = moistureDeductionKg.coerceAtLeast(0.0)
        val safeDirt = dirtDeductionKg.coerceAtLeast(0.0)
        val netKg = (current.weightAfterSackKg - safeMoisture - safeDirt).coerceAtLeast(0.0)
        val mergedNote = listOf(current.noteInput.trim(), extraNote.trim())
            .filter { it.isNotBlank() }
            .joinToString(" • ")

        val record = WeighingRecord(
            recordDateMillis = current.transactionDateMillis,
            gridCapacity = current.gridCapacity.toLong(),
            partyName = party,
            commodityName = commodity,
            weights = nonZeroWeights,
            weightCellIndices = nonZeroIndices,
            grossWeightKg = current.grossWeightKg,
            sackCount = current.sackCount.toLong(),
            sackTarePerSackKg = current.sackTarePerSackKg,
            autoSackDeductionKg = current.autoSackDeductionKg,
            moistureDeductionKg = safeMoisture,
            dirtDeductionKg = safeDirt,
            netWeightKg = netKg,
            note = mergedNote,
            sourceDeviceName = sourceDeviceName.ifBlank { "Admin" }
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = onSave(record, current.activeSourceDraftId)
            result.onSuccess { saved ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        activeSourceDraftId = null,
                        activeSourceDraftInfo = null,
                        savedWeighingRecord = saved
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = err.localizedMessage ?: "Gagal menyimpan riwayat timbang."
                    )
                }
            }
        }
    }

    fun resetForm() {
        val prev = _uiState.value
        val keepCashNonMember = prev.isRetailSingleMode && prev.isCashNonMember
        _uiState.value = NotaUiState(
            gridCapacity = prev.gridCapacity,
            isCashNonMember = keepCashNonMember,
            sellerName = if (keepCashNonMember) CASH_NON_MEMBER_LABEL else "",
            paymentSelection = if (keepCashNonMember) PaymentFlowSelection.FULL_CASH else PaymentFlowSelection.UNSELECTED,
            transactionDateMillis = System.currentTimeMillis(),
            commodityName = prev.commodityName.ifBlank { prev.commodityConfigs.firstOrNull()?.name ?: "Cengkeh" },
            commodityConfigs = prev.commodityConfigs,
            roundingMode = savedDefaultRoundingMode,
            cells = List(prev.gridCapacity) { "" },
            parsedWeights = List(prev.gridCapacity) { 0.0 },
            blocks = NotaUiState.buildInitialBlocks(prev.gridCapacity),
            visibleBlocks = initialVisibleBlocks,
            manualPackagingInput = "",
            selectedCashAccountId = prev.selectedCashAccountId,
            selectedCashAccountName = prev.selectedCashAccountName,
            selectedBankAccountId = prev.selectedBankAccountId,
            selectedBankAccountName = prev.selectedBankAccountName,
            selectedBankAccount = prev.selectedBankAccount,
            summaryExpanded = prev.isRetailSingleMode
        ).recomputeCommodityRulesOnly()
    }

    companion object {
        const val CASH_NON_MEMBER_LABEL = "Umum / Cash Eceran"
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

        if (current.isMultiItemEceran) {
            saveMultiEceranTransactionsInternal(current, seller, onSave)
            return
        }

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
            cashAccountId = if (current.cashPaid > 0.0) current.selectedCashAccountId else "",
            cashAccountName = if (current.cashPaid > 0.0) current.selectedCashAccountName else "",
            bankAccountId = if (current.bankPaid > 0.0) current.selectedBankAccountId else "",
            bankAccountName = if (current.bankPaid > 0.0) current.selectedBankAccountName else "",
            bankTransferDetail = if (current.bankPaid > 0.0) current.bankTransferDetail else "",
            paymentAllocations = resolvedAllocations,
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
                        activeSourceDraftInfo = null,
                        activeSourceDraftCreatorDeviceId = "",
                        activeSourceDraftCreatorDeviceName = ""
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

    private fun saveMultiEceranTransactionsInternal(
        current: NotaUiState,
        seller: String,
        onSave: suspend (WeighingTransaction, String?) -> Result<WeighingTransaction>
    ) {
        data class EceranItemBuild(
            val commodity: String,
            val grossKg: Double,
            val packagingKg: Double,
            val deductionType: DeductionType,
            val deductionValue: Double,
            val deductionKg: Double,
            val netKg: Double,
            val pricePerKg: Double,
            val itemTotal: Double
        )

        val primaryWeight = current.parsedWeights.firstOrNull { it > 0.0 } ?: 0.0
        val primarySubtotal = current.netWeightKg * current.pricePerKg
        val builds = mutableListOf<EceranItemBuild>()

        if (current.commodityName.trim().isEmpty() || primaryWeight <= 0.0 || current.netWeightKg <= 0.0 || current.pricePerKg <= 0.0) {
            _uiState.update {
                it.copy(errorMessage = "Lengkapi item #1 (barang, berat > 0, dan harga/kg) terlebih dahulu.")
            }
            return
        }
        builds.add(
            EceranItemBuild(
                commodity = current.commodityName.trim(),
                grossKg = current.grossWeightKg,
                packagingKg = current.autoSackDeductionKg,
                deductionType = current.deductionType,
                deductionValue = current.deductionValue,
                deductionKg = current.deductionKg,
                netKg = current.netWeightKg,
                pricePerKg = current.pricePerKg,
                itemTotal = primarySubtotal
            )
        )

        current.eceranExtraLines.forEachIndexed { idx, line ->
            val itemNo = idx + 2
            if (line.commodityName.trim().isEmpty()) {
                _uiState.update { it.copy(errorMessage = "Item #$itemNo: jenis barang wajib diisi.") }
                return
            }
            if (line.grossKg <= 0.0 || line.netKg <= 0.0) {
                _uiState.update { it.copy(errorMessage = "Item #$itemNo: berat & netto harus lebih dari 0 kg.") }
                return
            }
            if (line.pricePerKg <= 0.0) {
                _uiState.update { it.copy(errorMessage = "Item #$itemNo: harga/kg wajib diisi.") }
                return
            }
            builds.add(
                EceranItemBuild(
                    commodity = line.commodityName.trim(),
                    grossKg = line.grossKg,
                    packagingKg = line.packagingKg,
                    deductionType = line.deductionType,
                    deductionValue = line.deductionValue,
                    deductionKg = line.deductionKg,
                    netKg = line.netKg,
                    pricePerKg = line.pricePerKg,
                    itemTotal = line.rawSubtotal
                )
            )
        }

        // Apply any overall rounding delta to the last item so sum of item totals == current.totalPrice
        val sumRaw = builds.sumOf { it.itemTotal }
        val roundingDiff = current.totalPrice - sumRaw
        if (abs(roundingDiff) >= 0.5 && builds.isNotEmpty()) {
            val lastIdx = builds.lastIndex
            builds[lastIdx] = builds[lastIdx].copy(
                itemTotal = (builds[lastIdx].itemTotal + roundingDiff).coerceAtLeast(0.0)
            )
        }

        // Sequentially allocate settled (potong saldo), cash, bank, and unpaid across items
        var remOffset = current.balanceOffset.coerceAtLeast(0.0)
        var remCash = current.cashPaid.coerceAtLeast(0.0)
        var remBank = current.bankPaid.coerceAtLeast(0.0)

        val txsToSave = builds.mapIndexed { idx, item ->
            var need = item.itemTotal.coerceAtLeast(0.0)
            val allocOffset = minOf(need, remOffset)
            remOffset = (remOffset - allocOffset).coerceAtLeast(0.0)
            need = (need - allocOffset).coerceAtLeast(0.0)

            val allocCash = minOf(need, remCash)
            remCash = (remCash - allocCash).coerceAtLeast(0.0)
            need = (need - allocCash).coerceAtLeast(0.0)

            val allocBank = minOf(need, remBank)
            remBank = (remBank - allocBank).coerceAtLeast(0.0)
            need = (need - allocBank).coerceAtLeast(0.0)

            val itemUnpaid = if (need > 0.5) need else 0.0
            val itemAllocations = buildList {
                if (allocCash > 0.5) {
                    add(
                        PaymentAllocation(
                            accountId = current.selectedCashAccountId,
                            accountName = current.selectedCashAccountName,
                            accountType = FinancialAccountType.CASH.name,
                            amount = allocCash,
                            bankTransferDetail = ""
                        )
                    )
                }
                if (allocBank > 0.5) {
                    add(
                        PaymentAllocation(
                            accountId = current.selectedBankAccountId,
                            accountName = current.selectedBankAccountName,
                            accountType = FinancialAccountType.BANK.name,
                            amount = allocBank,
                            bankTransferDetail = current.bankTransferDetail
                        )
                    )
                }
            }
            WeighingTransaction(
                transactionDateMillis = current.transactionDateMillis + idx,
                sellerName = seller,
                commodityName = item.commodity,
                weights = listOf(item.grossKg),
                weightCellIndices = listOf(1L),
                grossWeightKg = item.grossKg,
                sackCount = if (item.packagingKg > 0.0) 1L else 0L,
                gridCapacity = NotaUiState.CAPACITY_ECERAN.toLong(),
                sackTarePerSackKg = if (item.packagingKg in 0.0001..50.0) item.packagingKg else 0.0,
                autoSackDeductionKg = item.packagingKg,
                deductionType = item.deductionType.name,
                deductionValue = item.deductionValue,
                deductionKg = item.deductionKg,
                netWeightKg = item.netKg,
                pricePerKg = item.pricePerKg,
                totalPrice = item.itemTotal,
                cashPaid = allocCash,
                bankPaid = allocBank,
                cashAccountId = if (allocCash > 0.5) current.selectedCashAccountId else "",
                cashAccountName = if (allocCash > 0.5) current.selectedCashAccountName else "",
                bankAccountId = if (allocBank > 0.5) current.selectedBankAccountId else "",
                bankAccountName = if (allocBank > 0.5) current.selectedBankAccountName else "",
                bankTransferDetail = if (allocBank > 0.5) current.bankTransferDetail else "",
                paymentAllocations = itemAllocations,
                unpaidAmount = itemUnpaid,
                settledAmount = allocOffset
            )
        }

        val draftIdToDelete = current.activeSourceDraftId
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val savedList = mutableListOf<WeighingTransaction>()
            var failureMessage: String? = null
            for ((index, tx) in txsToSave.withIndex()) {
                val res = onSave(tx, if (index == 0) draftIdToDelete else null)
                res.onSuccess { savedList.add(it) }
                    .onFailure { err ->
                        failureMessage = err.localizedMessage ?: "Gagal menyimpan item #${index + 1}."
                    }
                if (failureMessage != null) break
            }
            if (failureMessage != null && savedList.isEmpty()) {
                _uiState.update {
                    it.copy(isSaving = false, errorMessage = failureMessage)
                }
            } else {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        savedMultiTransactions = savedList,
                        activeSourceDraftId = null,
                        activeSourceDraftInfo = null,
                        activeSourceDraftCreatorDeviceId = "",
                        activeSourceDraftCreatorDeviceName = "",
                        errorMessage = failureMessage
                    )
                }
            }
        }
    }

    /**
     * Applies a parsed voice command (e.g. "Beli Cengkeh 15 kilo 145000 tunai print")
     * onto Nota Eceran state. Returns true when enough fields are filled to auto-save.
     */
    fun applyVoiceEceranCommand(
        commodityName: String,
        weightKg: Double,
        pricePerKg: Double?,
        sellerName: String,
        paymentMethod: String
    ): Boolean {
        val prev = _uiState.value
        val matchedCommodity = prev.commodityConfigs.firstOrNull {
            it.name.equals(commodityName.trim(), ignoreCase = true)
        }?.name ?: commodityName.trim().ifBlank { prev.commodityName }

        val useCashNonMember = sellerName.isBlank() && paymentMethod != "CREDIT" && paymentMethod != "BANK"
        val resolvedSeller = if (useCashNonMember) CASH_NON_MEMBER_LABEL else sellerName.trim()
        val flow = when (paymentMethod.uppercase()) {
            "BANK" -> PaymentFlowSelection.FULL_BANK
            "CREDIT" -> PaymentFlowSelection.NOT_FULLY_PAID
            else -> PaymentFlowSelection.FULL_CASH
        }
        val nextCells = MutableList(prev.gridCapacity) { "" }
        if (weightKg > 0.0 && nextCells.isNotEmpty()) {
            nextCells[0] = Formatters.formatInputDecimal(weightKg)
        }
        val priceText = if (pricePerKg != null && pricePerKg > 0.0) {
            Formatters.formatCurrencyForInput(pricePerKg)
        } else {
            ""
        }

        _uiState.value = NotaUiState(
            gridCapacity = prev.gridCapacity,
            isCashNonMember = useCashNonMember,
            transactionDateMillis = System.currentTimeMillis(),
            sellerName = resolvedSeller,
            commodityName = matchedCommodity,
            commodityConfigs = prev.commodityConfigs,
            roundingMode = savedDefaultRoundingMode,
            cells = nextCells,
            visibleBlocks = initialVisibleBlocks,
            pricePerKgInput = priceText,
            paymentSelection = flow,
            summaryExpanded = true,
            selectedCashAccountId = prev.selectedCashAccountId,
            selectedCashAccountName = prev.selectedCashAccountName,
            selectedBankAccountId = prev.selectedBankAccountId,
            selectedBankAccountName = prev.selectedBankAccountName,
            selectedBankAccount = prev.selectedBankAccount
        ).recomputeAll()

        return weightKg > 0.0 && (pricePerKg ?: 0.0) > 0.0 && resolvedSeller.isNotBlank()
    }
}
