package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableIntStateOf
import com.example.data.model.ContactType
import com.example.data.model.DeductionType
import com.example.data.model.MenuFieldRegistry
import com.example.data.model.MenuLayoutScope
import com.example.data.model.UiState
import com.example.data.model.WeighingSaleDraft
import com.example.domain.Formatters
import com.example.domain.PartyBalanceCalculator
import com.example.domain.PriceMemoryEngine
import com.example.domain.ThousandRoundingMode
import com.example.ui.components.EditableComboBox
import com.example.ui.components.LocalWorkspaceLayout
import com.example.ui.components.PartyBalanceNotaBanner
import com.example.ui.components.PriceChangeReminderBanner
import com.example.ui.components.PrintReceiptOptionsDialog
import com.example.ui.components.ProvideMenuLayoutScale
import com.example.ui.components.QuickAddHasilBumiCustomerDialog
import com.example.ui.components.SellerComboBoxWithQuickAdd
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.components.rememberIsKeyboardVisible
import com.example.ui.components.screenScaffoldInsets
import com.example.ui.screens.nota.CollapsibleSummaryDock
import com.example.ui.screens.nota.FocusRequesterPool
import com.example.ui.screens.nota.SaveDraftSuccessDialog
import com.example.ui.screens.nota.SaveSuccessDialog
import com.example.ui.screens.nota.VoiceAssistantControlBar
import com.example.ui.screens.nota.VoiceReadyBlue
import com.example.ui.screens.nota.VoiceStopRed
import com.example.ui.screens.nota.WeighingBlockCard
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.domain.ReceiptDataBuilder
import com.example.util.AppPreferencesStore
import com.example.util.IndonesianVoiceParser
import com.example.util.ReceiptExporter
import com.example.util.ThermalReceiptPrinter
import com.example.util.TwoWayVoiceController
import com.example.util.VoiceAction
import com.example.viewmodel.AppViewModel
import com.example.viewmodel.NotaUiState
import com.example.viewmodel.NotaViewModel
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotaTimbangScreen(
    appViewModel: AppViewModel,
    notaViewModel: NotaViewModel,
    onNavigateBack: () -> Unit,
    onOpenCommodityManager: () -> Unit = {},
    onSendToSales: ((WeighingSaleDraft) -> Unit)? = null,
    isStaffLockedMode: Boolean = false,
    isStaffDraftMode: Boolean = false,
    staffModeSwitcher: (@Composable () -> Unit)? = null,
    onOpenStaffTodayHistory: (() -> Unit)? = null,
    onRequestAdminUnlock: (() -> Unit)? = null,
    onReturnAfterSave: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val state by notaViewModel.uiState.collectAsStateWithLifecycle()
    val savedSellers by appViewModel.savedSellers.collectAsStateWithLifecycle()
    val allPartyNames by appViewModel.allPartyNames.collectAsStateWithLifecycle()
    val savedCommodities by appViewModel.savedCommodities.collectAsStateWithLifecycle()
    val commodityConfigs by appViewModel.commodityConfigs.collectAsStateWithLifecycle()
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()
    val weighingOnlyMode by appViewModel.weighingOnlyMode.collectAsStateWithLifecycle()
    val activeDeviceDisplayName by appViewModel.activeDeviceDisplayName.collectAsStateWithLifecycle()
    val partySummaries by appViewModel.partySummaries.collectAsStateWithLifecycle()
    val debtEntries by appViewModel.debtEntries.collectAsStateWithLifecycle()
    val multiAccountSnapshot by appViewModel.multiAccountSnapshot.collectAsStateWithLifecycle()
    val transactionsState by appViewModel.transactionsState.collectAsStateWithLifecycle()
    val allPurchaseTransactions = remember(transactionsState) {
        (transactionsState as? UiState.Success)?.data?.map { it.transaction }.orEmpty()
    }
    val effectiveWeighingOnlyMode = !isStaffDraftMode && weighingOnlyMode

    val matchedSellerSummary = remember(partySummaries, state.sellerName, isStaffLockedMode, isStaffDraftMode) {
        if (isStaffLockedMode || isStaffDraftMode || state.sellerName.isBlank()) {
            null
        } else {
            val targetKey = PartyBalanceCalculator.partyKey(ContactType.SUPPLIER, state.sellerName)
            partySummaries.firstOrNull { it.key == targetKey }
        }
    }
    val sellerAvailableOffset = (matchedSellerSummary?.netBalance ?: 0.0).coerceAtLeast(0.0)

    val appPrefs = remember(context) { AppPreferencesStore(context) }
    val isKeyboardVisible = rememberIsKeyboardVisible()
    var isDockInputFocused by remember { mutableStateOf(false) }
    var reminderAckTick by remember { mutableIntStateOf(0) }
    var showQuickAddCustomerDialog by remember { mutableStateOf(false) }

    val priceLookup = remember(
        state.sellerName,
        state.commodityName,
        allPurchaseTransactions,
        reminderAckTick,
        isStaffDraftMode,
        effectiveWeighingOnlyMode
    ) {
        if (isStaffDraftMode || effectiveWeighingOnlyMode) {
            null
        } else {
            PriceMemoryEngine.resolveDefaultPriceAndReminder(
                sellerName = state.sellerName,
                isCashNonMember = PriceMemoryEngine.isCashNonMemberSeller(state.sellerName),
                commodityName = state.commodityName,
                transactions = allPurchaseTransactions,
                prefs = appPrefs
            )
        }
    }

    LaunchedEffect(
        priceLookup?.suggestedPricePerKg,
        state.commodityName,
        state.sellerName,
        state.priceManuallyEdited
    ) {
        if (!isStaffDraftMode && !effectiveWeighingOnlyMode && !state.priceManuallyEdited && state.editingStaffDraft == null) {
            notaViewModel.applyDefaultPriceIfNotManuallyEdited(priceLookup?.suggestedPricePerKg)
        }
    }

    LaunchedEffect(state.savedTransaction) {
        val tx = state.savedTransaction ?: return@LaunchedEffect
        PriceMemoryEngine.recordSavedTransactionPriceMemory(tx, allPurchaseTransactions, appPrefs)
        reminderAckTick++
    }

    val notaTimbangLayout = LocalWorkspaceLayout.current.menuSpec(MenuLayoutScope.NOTA_TIMBANG)
    val ntDefaultDeduction = notaTimbangLayout.defaultChoice(MenuFieldRegistry.NT_DEFAULT_DEDUCTION)
    val ntDefaultRounding = notaTimbangLayout.defaultChoice(MenuFieldRegistry.NT_DEFAULT_ROUNDING)

    LaunchedEffect(ntDefaultDeduction, ntDefaultRounding) {
        val configuredRounding = ThousandRoundingMode.entries.firstOrNull { it.name == ntDefaultRounding }
            ?: appPrefs.getPreferredRoundingMode()
        val effectiveRounding = if (ntDefaultRounding != "NONE") configuredRounding else appPrefs.getPreferredRoundingMode()
        notaViewModel.syncPreferredRoundingMode(effectiveRounding)

        val isFreshForm = state.editingStaffDraft == null &&
            state.activeSourceDraftId == null &&
            state.grossWeightKg <= 0.0 &&
            state.pricePerKgInput.isBlank() &&
            state.deductionInput.isBlank()
        if (isFreshForm) {
            notaViewModel.updateDeductionType(DeductionType.fromRaw(ntDefaultDeduction))
            if (ntDefaultRounding != "NONE") {
                notaViewModel.updateRoundingMode(configuredRounding)
            }
        }
    }

    LaunchedEffect(commodityConfigs) {
        notaViewModel.syncCommodityConfigs(commodityConfigs)
    }

    LaunchedEffect(multiAccountSnapshot, state.activeSourceDraftId) {
        notaViewModel.syncDefaultAccounts(multiAccountSnapshot)
    }

    LaunchedEffect(matchedSellerSummary?.key, matchedSellerSummary?.savedContact, state.sellerName) {
        notaViewModel.prefillCounterpartyBank(matchedSellerSummary?.savedContact, state.sellerName)
    }

    val listState = rememberLazyListState()
    val focusRequesterPool = remember(state.gridCapacity) {
        FocusRequesterPool(List(state.gridCapacity) { FocusRequester() })
    }
    val onCellValueChangeStable = remember(notaViewModel) { notaViewModel::updateCell }
    val onMoveToNextCellStable = remember(notaViewModel) { notaViewModel::requestFocusNextCell }

    var showDatePicker by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showNonLedgerSaveDialog by remember { mutableStateOf(false) }

    val controllerRef = remember { arrayOfNulls<TwoWayVoiceController>(1) }

    val voiceController = remember(context, state.gridCapacity) {
        TwoWayVoiceController(
            context = context,
            onSpeakingChanged = { speaking -> notaViewModel.setSystemSpeaking(speaking) },
            onAction = { action ->
                val controller = controllerRef[0] ?: return@TwoWayVoiceController
                when (action) {
                    VoiceAction.Undo -> {
                        controller.playConfirmFeedback()
                        notaViewModel.undoVoiceEntry()
                        controller.speakAndResume(
                            text = "Dihapus, silakan ulangi",
                            resumeListening = true
                        )
                    }
                    VoiceAction.ClearAll -> {
                        controller.playConfirmFeedback()
                        notaViewModel.clearAllVoiceCells()
                        controller.speakAndResume(
                            text = "Semua kotak dikosongkan, lanjutkan",
                            resumeListening = true
                        )
                    }
                    VoiceAction.Stop -> {
                        controller.playConfirmFeedback()
                        controller.speakAndResume(
                            text = "Input suara selesai",
                            onAfterSpeech = {
                                controller.stopSession()
                                notaViewModel.stopVoiceSession("Mode Siap")
                            },
                            resumeListening = false
                        )
                    }
                    is VoiceAction.Number -> {
                        val outcome = notaViewModel.recordVoiceNumber(action.value)
                        if (outcome != null) {
                            controller.playConfirmFeedback()
                            val spokenNumber = IndonesianVoiceParser.toSpokenIndonesianNumber(outcome.writtenValue)
                            if (outcome.isAllFull) {
                                controller.speakAndResume(
                                    text = "Tertulis $spokenNumber. Semua ${outcome.gridCapacity} kolom timbangan telah penuh.",
                                    onAfterSpeech = {
                                        notaViewModel.stopVoiceSession("Selesai (${outcome.gridCapacity} Penuh)")
                                    },
                                    resumeListening = false
                                )
                            } else {
                                controller.speakAndResume(
                                    text = "Tertulis $spokenNumber, lanjutkan",
                                    onAfterSpeech = {
                                        notaViewModel.advanceVoiceCursorAfterSpeech()
                                    },
                                    resumeListening = true
                                )
                            }
                        }
                    }
                    is VoiceAction.Numbers -> {
                        val outcome = notaViewModel.recordVoiceNumbers(action.values)
                        if (outcome != null) {
                            controller.playConfirmFeedback()
                            val spokenList = outcome.writtenValues.joinToString(", ") {
                                IndonesianVoiceParser.toSpokenIndonesianNumber(it)
                            }
                            if (outcome.isAllFull) {
                                controller.speakAndResume(
                                    text = "Tertulis $spokenList. Semua ${outcome.gridCapacity} kolom timbangan telah penuh.",
                                    onAfterSpeech = {
                                        notaViewModel.stopVoiceSession("Selesai (${outcome.gridCapacity} Penuh)")
                                    },
                                    resumeListening = false
                                )
                            } else {
                                controller.speakAndResume(
                                    text = "Tertulis $spokenList, lanjutkan",
                                    onAfterSpeech = {
                                        notaViewModel.advanceVoiceCursorAfterSpeech()
                                    },
                                    resumeListening = true
                                )
                            }
                        }
                    }
                    is VoiceAction.Unrecognized -> Unit
                }
            },
            onFatalError = { errMsg ->
                notaViewModel.stopVoiceSession(errMsg)
            },
            onRmsLevelChanged = { rms -> notaViewModel.setVoiceRmsLevel(rms) },
            onTranscriptChanged = { transcript -> notaViewModel.setVoiceTranscript(transcript) }
        ).also { controllerRef[0] = it }
    }

    DisposableEffect(voiceController) {
        onDispose {
            voiceController.destroy()
            notaViewModel.stopVoiceSession("Mode Siap")
        }
    }

    fun startInteractiveVoice() {
        val targetIndex = notaViewModel.startVoiceSession()
        if (targetIndex == -1) {
            voiceController.speakAndResume(
                text = "Semua ${state.gridCapacity} kolom timbangan telah penuh.",
                resumeListening = false
            )
            return
        }
        voiceController.startSession("Silakan mulai sebut angka")
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startInteractiveVoice()
        } else {
            notaViewModel.stopVoiceSession("Izin mikrofon ditolak")
        }
    }

    fun toggleVoiceInteractive() {
        if (state.isVoiceActive) {
            voiceController.stopSession()
            notaViewModel.stopVoiceSession("Mode Siap")
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startInteractiveVoice()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val adaptive = LocalAdaptiveLayout.current
    val useSideSummaryPane = adaptive.useSplitPane
    val blocksPerRow = when {
        useSideSummaryPane -> if (adaptive.contentWidthDp >= 930.dp) 2 else 1
        adaptive.useTwoBlocksPerRow -> 2
        else -> 1
    }
    val useHeaderTwoCols = if (useSideSummaryPane) {
        adaptive.contentWidthDp >= 860.dp
    } else {
        adaptive.useTwoColumnCards
    }
    val blockRowCount = (state.visibleBlocks + blocksPerRow - 1) / blocksPerRow
    val hasActiveDraftBanner = !isStaffDraftMode && state.activeSourceDraftId != null
    val hasStaffEditBanner = isStaffDraftMode && state.editingStaffDraft != null
    val blockListOffset = 3 +
        (if (hasActiveDraftBanner) 1 else 0) +
        (if (hasStaffEditBanner) 1 else 0) +
        (if (state.errorMessage != null) 1 else 0)

    LaunchedEffect(state.activeVoiceIndex, state.isVoiceActive, state.visibleBlocks, blocksPerRow) {
        val activeIdx = state.activeVoiceIndex
        if (state.isVoiceActive && activeIdx != null) {
            val blockIdx = activeIdx / state.cellsPerBlock
            if (blockIdx in 0 until state.visibleBlocks) {
                val rowIdx = blockIdx / blocksPerRow
                listState.animateScrollToItem(index = blockListOffset + rowIdx)
            }
        }
    }

    LaunchedEffect(state.pendingFocusCellIndex, state.visibleBlocks, blocksPerRow) {
        val nextIdx = state.pendingFocusCellIndex ?: return@LaunchedEffect
        val blockIdx = nextIdx / state.cellsPerBlock
        if (blockIdx in 0 until state.visibleBlocks) {
            val lazyIdx = blockListOffset + (blockIdx / blocksPerRow)
            val visibleItems = listState.layoutInfo.visibleItemsInfo
            val isBlockVisible = visibleItems.any { it.index == lazyIdx }
            if (!isBlockVisible) {
                listState.animateScrollToItem(index = lazyIdx)
                delay(60L)
            }
            runCatching {
                focusRequesterPool.items[nextIdx].requestFocus()
            }
        }
        notaViewModel.consumePendingFocusCell()
    }

    val screenTitle = when {
        hasStaffEditBanner && state.isCompactThirtyMode -> "Edit Nota 30"
        hasStaffEditBanner -> "Edit Nota 300"
        isStaffDraftMode && state.isCompactThirtyMode -> "Nota 30 (Draf)"
        isStaffDraftMode -> "Nota 300 (Draf)"
        state.isCompactThirtyMode -> "Nota Timbang 30"
        else -> "Nota Timbang 300"
    }
    val screenSubtitle = when {
        isStaffDraftMode -> "Mode Karyawan (Timbangan Saja) • ${state.filledCount} / ${state.gridCapacity} kotak"
        isStaffLockedMode -> "Mode Karyawan • ${state.filledCount} / ${state.gridCapacity} kotak"
        else -> "${state.filledCount} / ${state.gridCapacity} kotak terisi"
    }

    Scaffold(
        contentWindowInsets = screenScaffoldInsets(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = screenTitle,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = screenSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                },
                navigationIcon = {
                    if (!adaptive.isNavigationRailVisible) {
                        IconButton(
                            onClick = {
                                if (state.isVoiceActive) {
                                    voiceController.stopSession()
                                    notaViewModel.stopVoiceSession("Mode Siap")
                                }
                                onNavigateBack()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("nota_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali"
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { toggleVoiceInteractive() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("voice_input_top_icon")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (state.isVoiceActive) VoiceStopRed else VoiceReadyBlue),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (state.isVoiceActive) Icons.Filled.StopCircle else Icons.Filled.Mic,
                                contentDescription = if (state.isVoiceActive) "Stop Suara" else "Input Suara",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    if (isStaffLockedMode && !adaptive.isNavigationRailVisible && onOpenStaffTodayHistory != null) {
                        IconButton(
                            onClick = {
                                if (state.isVoiceActive) {
                                    voiceController.stopSession()
                                    notaViewModel.stopVoiceSession("Mode Siap")
                                }
                                onOpenStaffTodayHistory()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("staff_today_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = "Riwayat Hari Ini",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (isStaffLockedMode && !adaptive.isNavigationRailVisible && onRequestAdminUnlock != null) {
                        IconButton(
                            onClick = {
                                if (state.isVoiceActive) {
                                    voiceController.stopSession()
                                    notaViewModel.stopVoiceSession("Mode Siap")
                                }
                                onRequestAdminUnlock()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("staff_unlock_admin_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LockOpen,
                                contentDescription = "Buka Mode Admin (PIN)",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    IconButton(
                        onClick = { showResetConfirm = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("reset_form_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = "Bersihkan Form",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            if (!useSideSummaryPane) {
                val compactKeyboardBar = isKeyboardVisible &&
                    !isDockInputFocused &&
                    !state.summaryExpanded &&
                    !state.highlightPaymentSelection &&
                    !state.highlightPriceInput
                CollapsibleSummaryDock(
                    state = state,
                    onToggleExpanded = {
                        if (compactKeyboardBar) {
                            notaViewModel.setSummaryExpanded(true)
                        } else {
                            notaViewModel.toggleSummaryExpanded()
                        }
                    },
                    onDeductionTypeChange = { notaViewModel.updateDeductionType(it) },
                    onDeductionInputChange = { notaViewModel.updateDeductionInput(it) },
                    onPriceInputChange = { notaViewModel.updatePricePerKgInput(it) },
                    onRoundingModeChange = { mode ->
                        notaViewModel.updateRoundingMode(mode)
                        appPrefs.savePreferredRoundingMode(mode)
                    },
                    onCashPaidChange = { notaViewModel.updateCashPaidInput(it) },
                    onBankPaidChange = { notaViewModel.updateBankPaidInput(it) },
                    onPayFullCash = { notaViewModel.payFullCash() },
                    onPayFullBank = { notaViewModel.payFullBank() },
                    onClearPayments = { notaViewModel.selectNotFullyPaid() },
                    onSaveClick = {
                        if (state.isVoiceActive) {
                            voiceController.stopSession()
                            notaViewModel.stopVoiceSession("Mode Siap")
                        }
                        if (isStaffDraftMode) {
                            notaViewModel.saveAsWeighingDraft(
                                onSave = { draft -> appViewModel.saveWeighingDraft(draft) },
                                onUpdateEdit = { original, edited ->
                                    appViewModel.updateWeighingDraftByStaff(original, edited)
                                }
                            )
                        } else {
                            notaViewModel.saveTransaction { tx, sourceDraftId ->
                                appViewModel.saveWeighingTransaction(tx, sourceDraftId)
                            }
                        }
                    },
                    onSendToSalesClick = if (!isStaffDraftMode && !effectiveWeighingOnlyMode && !state.isCompactThirtyMode && onSendToSales != null) {
                        {
                            if (state.isVoiceActive) {
                                voiceController.stopSession()
                                notaViewModel.stopVoiceSession("Mode Siap")
                            }
                            val draft = notaViewModel.buildSaleDraft()
                            if (draft != null) {
                                onSendToSales(draft)
                            }
                        }
                    } else {
                        null
                    },
                    onSaveToWeighingRecordsClick = if (!isStaffDraftMode) {
                        {
                            if (state.isVoiceActive) {
                                voiceController.stopSession()
                                notaViewModel.stopVoiceSession("Mode Siap")
                            }
                            showNonLedgerSaveDialog = true
                        }
                    } else {
                        null
                    },
                    isDraftOnlyMode = isStaffDraftMode,
                    isWeighingOnlyMode = effectiveWeighingOnlyMode,
                    availableBalanceOffset = if (effectiveWeighingOnlyMode) 0.0 else sellerAvailableOffset,
                    onBalanceOffsetChange = { notaViewModel.updateBalanceOffsetInput(it, sellerAvailableOffset) },
                    onApplyMaxBalanceOffset = { notaViewModel.applyBalanceOffset(sellerAvailableOffset) },
                    onClearBalanceOffset = { notaViewModel.clearBalanceOffset() },
                    accountSnapshot = multiAccountSnapshot,
                    onSelectCashAccount = notaViewModel::selectCashAccount,
                    onSelectBankAccount = notaViewModel::selectBankAccount,
                    onCounterpartyBankChange = notaViewModel::updateCounterpartyBank,
                    onAddPaymentRow = notaViewModel::addPaymentMethodRow,
                    onUpdatePaymentRowAccount = notaViewModel::updatePaymentRowAccount,
                    onUpdatePaymentRowAmount = notaViewModel::updatePaymentRowAmount,
                    onFillPaymentRowRemaining = notaViewModel::fillPaymentRowRemaining,
                    onRemovePaymentRow = notaViewModel::removePaymentRow,
                    isCompactKeyboardMode = compactKeyboardBar,
                    onDockFocusChanged = { isDockInputFocused = it }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .then(
                    if (useSideSummaryPane) {
                        Modifier
                            .imePadding()
                            .navigationBarsPadding()
                    } else {
                        Modifier
                    }
                )
        ) {
            staffModeSwitcher?.invoke()
            ProvideMenuLayoutScale(MenuLayoutScope.NOTA_TIMBANG) { notaMenuSpec ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = adaptive.maxContentWidth)
                        .then(
                            if (useSideSummaryPane) {
                                Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            } else {
                                Modifier
                            }
                        ),
                    horizontalArrangement = if (useSideSummaryPane) Arrangement.spacedBy(14.dp) else Arrangement.Start
                ) {
                LazyColumn(
                    state = listState,
                    modifier = if (useSideSummaryPane) {
                        Modifier
                            .weight(notaMenuSpec.safeSplitRatio)
                            .fillMaxHeight()
                    } else {
                        Modifier.fillMaxSize()
                    },
                    contentPadding = if (useSideSummaryPane) {
                        PaddingValues(bottom = 16.dp)
                    } else {
                        PaddingValues(horizontal = 16.dp, vertical = (12f * notaMenuSpec.paddingFactor).dp)
                    },
                    verticalArrangement = Arrangement.spacedBy((12f * notaMenuSpec.paddingFactor).dp)
                ) {
                    if (hasStaffEditBanner) {
                        item(key = "staff_edit_mode_banner") {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f),
                                        MaterialTheme.shapes.medium
                                    )
                                    .testTag("nota_staff_edit_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Sedang mengedit draf tersimpan",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = { notaViewModel.cancelStaffEdit() },
                                        modifier = Modifier.testTag("nota_cancel_staff_edit_button")
                                    ) {
                                        Text("Batal Edit")
                                    }
                                }
                            }
                        }
                    }
                    if (hasActiveDraftBanner) {
                        item(key = "active_draft_source_banner") {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f),
                                        MaterialTheme.shapes.medium
                                    )
                                    .testTag("active_source_draft_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "MEMPROSES DRAF TIMBANG KARYAWAN",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${state.activeSourceDraftInfo.orEmpty()} • Draf otomatis terhapus setelah transaksi disimpan.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    TextButton(
                                        onClick = { notaViewModel.clearActiveSourceDraft() },
                                        modifier = Modifier.testTag("detach_source_draft_button")
                                    ) {
                                        Text("Lepas")
                                    }
                                }
                            }
                        }
                    }
                item(key = "voice_assistant_bar") {
                    VoiceAssistantControlBar(
                        isVoiceActive = state.isVoiceActive,
                        isSystemSpeaking = state.isSystemSpeaking,
                        activeVoiceBoxNumber = state.activeVoiceIndex?.plus(1),
                        statusText = state.voiceStatusText,
                        voiceRmsLevel = state.voiceRmsLevel,
                        voiceTranscript = state.voiceTranscript,
                        onToggleVoice = { toggleVoiceInteractive() }
                    )
                }

                if (state.errorMessage != null) {
                    item(key = "nota_error_banner") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                item(key = "nota_header_form") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                MaterialTheme.shapes.large
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "TANGGAL & WAKTU TRANSAKSI",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = Formatters.formatDateTime(state.transactionDateMillis),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showDatePicker = true },
                                    modifier = Modifier
                                        .height(44.dp)
                                        .testTag("change_date_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CalendarMonth,
                                        contentDescription = "Ubah Tanggal",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Ubah")
                                }
                            }

                            val tareHint = if (state.sackTarePerSackKg > 0.0) {
                                " • Pot. karung: ${Formatters.formatWeightPlain(state.sackTarePerSackKg)} kg/krg"
                            } else {
                                " • Tanpa pot. karung"
                            }
                            val commoditySupporting =
                                "Batas 1 krg: <= ${Formatters.formatWeightPlain(state.sackThresholdKg)} kg$tareHint"

                            val partyLabel = if (isStaffDraftMode) {
                                "Nama Orang / Pihak (Wajib)"
                            } else {
                                "Nama Penjual / Pelanggan"
                            }
                            val partyPlaceholder = if (isStaffDraftMode) {
                                "Ketik atau pilih nama penjual / pembeli..."
                            } else {
                                "Ketik atau pilih nama penjual..."
                            }
                            val partySuggestions = if (isStaffDraftMode) allPartyNames else savedSellers
                            val commodityLabel = if (isStaffDraftMode) "Jenis Barang (Wajib)" else "Jenis Barang"

                            if (useHeaderTwoCols) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        SellerComboBoxWithQuickAdd(
                                            label = partyLabel,
                                            value = state.sellerName,
                                            onValueChange = { notaViewModel.updateSellerName(it) },
                                            suggestions = partySuggestions,
                                            placeholder = partyPlaceholder,
                                            testTagPrefix = "seller_combobox",
                                            onQuickAddClick = { showQuickAddCustomerDialog = true },
                                            showQuickAdd = !isStaffLockedMode
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        EditableComboBox(
                                            label = commodityLabel,
                                            value = state.commodityName,
                                            onValueChange = { notaViewModel.updateCommodityName(it) },
                                            suggestions = savedCommodities,
                                            placeholder = "Pilih atau ketik komoditas...",
                                            testTagPrefix = "commodity_combobox",
                                            supportingText = commoditySupporting
                                        )
                                    }
                                }
                            } else {
                                SellerComboBoxWithQuickAdd(
                                    label = partyLabel,
                                    value = state.sellerName,
                                    onValueChange = { notaViewModel.updateSellerName(it) },
                                    suggestions = partySuggestions,
                                    placeholder = partyPlaceholder,
                                    testTagPrefix = "seller_combobox",
                                    onQuickAddClick = { showQuickAddCustomerDialog = true },
                                    showQuickAdd = !isStaffLockedMode
                                )

                                EditableComboBox(
                                    label = commodityLabel,
                                    value = state.commodityName,
                                    onValueChange = { notaViewModel.updateCommodityName(it) },
                                    suggestions = savedCommodities,
                                    placeholder = "Pilih atau ketik komoditas...",
                                    testTagPrefix = "commodity_combobox",
                                    supportingText = commoditySupporting
                                )
                            }

                            PriceChangeReminderBanner(
                                reminder = priceLookup?.reminder,
                                onUseLatestCashPrice = { rem ->
                                    appPrefs.markCashPriceAcknowledgedForCustomer(rem.sellerName, rem.commodityName, rem.latestCashPrice)
                                    notaViewModel.applyReminderPrice(rem.latestCashPrice)
                                    reminderAckTick++
                                },
                                onUseCustomerLastPrice = { rem ->
                                    appPrefs.markCashPriceAcknowledgedForCustomer(rem.sellerName, rem.commodityName, rem.latestCashPrice)
                                    notaViewModel.applyReminderPrice(rem.customerLastPrice)
                                    reminderAckTick++
                                },
                                onDismiss = { rem ->
                                    appPrefs.markCashPriceAcknowledgedForCustomer(rem.sellerName, rem.commodityName, rem.latestCashPrice)
                                    reminderAckTick++
                                }
                            )

                            if (matchedSellerSummary != null && abs(matchedSellerSummary.netBalance) > 0.5) {
                                val canOffset = matchedSellerSummary.netBalance > 0.5
                                val maxApply = if (state.totalPrice > 0.5) {
                                    minOf(sellerAvailableOffset, state.totalPrice)
                                } else {
                                    sellerAvailableOffset
                                }
                                PartyBalanceNotaBanner(
                                    partyName = matchedSellerSummary.name,
                                    netBalance = matchedSellerSummary.netBalance,
                                    unpaidNoteCount = matchedSellerSummary.unpaidNoteCount,
                                    canOffsetCurrentNote = canOffset,
                                    appliedOffsetAmount = state.balanceOffset,
                                    maxApplicableOffset = maxApply,
                                    onApplyFullOffset = { notaViewModel.applyBalanceOffset(sellerAvailableOffset) },
                                    onClearOffset = { notaViewModel.clearBalanceOffset() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("nota_party_balance_banner")
                                )
                            }

                            if (isStaffDraftMode) {
                                OutlinedTextField(
                                    value = state.noteInput,
                                    onValueChange = { notaViewModel.updateNoteInput(it) },
                                    label = { Text("Catatan Muatan / Plat (Opsional)") },
                                    placeholder = { Text("Mis. Truk kuning / pengiriman pagi") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bringIntoViewOnFocus()
                                        .testTag("draft_note_input")
                                )
                            }

                            if (!isStaffLockedMode) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = onOpenCommodityManager,
                                        modifier = Modifier.testTag("nota_manage_commodities_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Tune,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Atur Jenis Barang & Pot. Karung")
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "grid_section_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val gridLabel = if (state.isCompactThirtyMode) {
                            "GRID RINGKAS 30 (2 BLOK × 3×5 • 1–15, 16–30)"
                        } else {
                            "GRID TIMBANGAN (URUT KOLOM 1–5, 6–10, 11–15)"
                        }
                        Text(
                            text = gridLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "1–${state.visibleCellCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                items(
                    count = blockRowCount,
                    key = { rowIdx -> "weighing_block_row_${state.gridCapacity}_${blocksPerRow}_$rowIdx" },
                    contentType = { "weighing_block_row_$blocksPerRow" }
                ) { rowIdx ->
                    val activeVoiceIdx = if (state.isVoiceActive) state.activeVoiceIndex else null
                    val cellsPerBlock = state.cellsPerBlock
                    if (blocksPerRow == 2) {
                        val firstBlockIdx = rowIdx * 2
                        val secondBlockIdx = firstBlockIdx + 1
                        val firstBlock = state.blocks.getOrNull(firstBlockIdx)
                        val secondBlock = if (secondBlockIdx < state.visibleBlocks) state.blocks.getOrNull(secondBlockIdx) else null
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                if (firstBlock != null) {
                                    WeighingBlockCard(
                                        block = firstBlock,
                                        colsPerBlock = state.colsPerBlock,
                                        totalCells = state.gridCapacity,
                                        activeVoiceCellInBlock = activeVoiceIdx?.takeIf { it / cellsPerBlock == firstBlockIdx },
                                        focusRequesterPool = focusRequesterPool,
                                        onCellValueChange = onCellValueChangeStable,
                                        onMoveToNextCell = onMoveToNextCellStable
                                    )
                                }
                            }
                            if (secondBlock != null) {
                                Box(modifier = Modifier.weight(1f)) {
                                    WeighingBlockCard(
                                        block = secondBlock,
                                        colsPerBlock = state.colsPerBlock,
                                        totalCells = state.gridCapacity,
                                        activeVoiceCellInBlock = activeVoiceIdx?.takeIf { it / cellsPerBlock == secondBlockIdx },
                                        focusRequesterPool = focusRequesterPool,
                                        onCellValueChange = onCellValueChangeStable,
                                        onMoveToNextCell = onMoveToNextCellStable
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    } else {
                        val block = state.blocks.getOrNull(rowIdx)
                        if (block != null) {
                            WeighingBlockCard(
                                block = block,
                                colsPerBlock = state.colsPerBlock,
                                totalCells = state.gridCapacity,
                                activeVoiceCellInBlock = activeVoiceIdx?.takeIf { it / cellsPerBlock == rowIdx },
                                focusRequesterPool = focusRequesterPool,
                                onCellValueChange = onCellValueChangeStable,
                                onMoveToNextCell = onMoveToNextCellStable
                            )
                        }
                    }
                }

                if (!state.isCompactThirtyMode) {
                    item(key = "grid_expansion_controls") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!state.isAllExpanded) {
                                Button(
                                    onClick = { notaViewModel.openMoreBlocks() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("open_45_more_button")
                                ) {
                                    Text("Buka 45 Kotak Lagi", fontWeight = FontWeight.SemiBold)
                                }
                            }

                            OutlinedButton(
                                onClick = { notaViewModel.toggleShowAllBlocks() },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("toggle_all_blocks_button")
                            ) {
                                Icon(
                                    imageVector = if (state.isAllExpanded) Icons.Filled.UnfoldLess else Icons.Filled.UnfoldMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (state.isAllExpanded) "Ciutkan (45)" else "Tampilkan Semua")
                            }
                        }
                    }
                }

                item(key = "grid_bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
                }

                if (useSideSummaryPane) {
                    CollapsibleSummaryDock(
                        state = state,
                        onToggleExpanded = {},
                        onDeductionTypeChange = { notaViewModel.updateDeductionType(it) },
                        onDeductionInputChange = { notaViewModel.updateDeductionInput(it) },
                        onPriceInputChange = { notaViewModel.updatePricePerKgInput(it) },
                        onRoundingModeChange = { mode ->
                            notaViewModel.updateRoundingMode(mode)
                            appPrefs.savePreferredRoundingMode(mode)
                        },
                        onCashPaidChange = { notaViewModel.updateCashPaidInput(it) },
                        onBankPaidChange = { notaViewModel.updateBankPaidInput(it) },
                        onPayFullCash = { notaViewModel.payFullCash() },
                        onPayFullBank = { notaViewModel.payFullBank() },
                        onClearPayments = { notaViewModel.selectNotFullyPaid() },
                        onSaveClick = {
                            if (state.isVoiceActive) {
                                voiceController.stopSession()
                                notaViewModel.stopVoiceSession("Mode Siap")
                            }
                            if (isStaffDraftMode) {
                                notaViewModel.saveAsWeighingDraft(
                                    onSave = { draft -> appViewModel.saveWeighingDraft(draft) },
                                    onUpdateEdit = { original, edited ->
                                        appViewModel.updateWeighingDraftByStaff(original, edited)
                                    }
                                )
                            } else {
                                notaViewModel.saveTransaction { tx, sourceDraftId ->
                                    appViewModel.saveWeighingTransaction(tx, sourceDraftId)
                                }
                            }
                        },
                        onSendToSalesClick = if (!isStaffDraftMode && !effectiveWeighingOnlyMode && !state.isCompactThirtyMode && onSendToSales != null) {
                            {
                                if (state.isVoiceActive) {
                                    voiceController.stopSession()
                                    notaViewModel.stopVoiceSession("Mode Siap")
                                }
                                val draft = notaViewModel.buildSaleDraft()
                                if (draft != null) {
                                    onSendToSales(draft)
                                }
                            }
                        } else {
                            null
                        },
                        onSaveToWeighingRecordsClick = if (!isStaffDraftMode) {
                            {
                                if (state.isVoiceActive) {
                                    voiceController.stopSession()
                                    notaViewModel.stopVoiceSession("Mode Siap")
                                }
                                showNonLedgerSaveDialog = true
                            }
                        } else {
                            null
                        },
                        isDraftOnlyMode = isStaffDraftMode,
                        isWeighingOnlyMode = effectiveWeighingOnlyMode,
                        availableBalanceOffset = if (effectiveWeighingOnlyMode) 0.0 else sellerAvailableOffset,
                        onBalanceOffsetChange = { notaViewModel.updateBalanceOffsetInput(it, sellerAvailableOffset) },
                        onApplyMaxBalanceOffset = { notaViewModel.applyBalanceOffset(sellerAvailableOffset) },
                        onClearBalanceOffset = { notaViewModel.clearBalanceOffset() },
                        accountSnapshot = multiAccountSnapshot,
                        onSelectCashAccount = notaViewModel::selectCashAccount,
                        onSelectBankAccount = notaViewModel::selectBankAccount,
                        onCounterpartyBankChange = notaViewModel::updateCounterpartyBank,
                        onAddPaymentRow = notaViewModel::addPaymentMethodRow,
                        onUpdatePaymentRowAccount = notaViewModel::updatePaymentRowAccount,
                        onUpdatePaymentRowAmount = notaViewModel::updatePaymentRowAmount,
                        onFillPaymentRowRemaining = notaViewModel::fillPaymentRowRemaining,
                        onRemovePaymentRow = notaViewModel::removePaymentRow,
                        isCompactKeyboardMode = false,
                        onDockFocusChanged = { isDockInputFocused = it },
                        isSidePanel = true,
                        modifier = Modifier
                            .weight((1f - notaMenuSpec.safeSplitRatio).coerceAtLeast(0.32f))
                            .widthIn(min = 310.dp, max = 460.dp)
                            .fillMaxHeight()
                    )
                }
                }
            }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = state.transactionDateMillis
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedUtcMillis = datePickerState.selectedDateMillis
                        if (pickedUtcMillis != null) {
                            val currentCal = Calendar.getInstance().apply {
                                timeInMillis = state.transactionDateMillis
                            }
                            val pickedCal = Calendar.getInstance().apply {
                                timeInMillis = pickedUtcMillis
                            }
                            val merged = Calendar.getInstance().apply {
                                set(Calendar.YEAR, pickedCal.get(Calendar.YEAR))
                                set(Calendar.MONTH, pickedCal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, pickedCal.get(Calendar.DAY_OF_MONTH))
                                set(Calendar.HOUR_OF_DAY, currentCal.get(Calendar.HOUR_OF_DAY))
                                set(Calendar.MINUTE, currentCal.get(Calendar.MINUTE))
                                set(Calendar.SECOND, 0)
                            }
                            notaViewModel.updateDate(merged.timeInMillis)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Batal")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Bersihkan Form Nota?") },
            text = {
                Text("Seluruh angka timbangan, potongan, harga, dan pembayaran yang sedang diisi akan dihapus dari layar.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        if (state.isVoiceActive) {
                            voiceController.stopSession()
                        }
                        notaViewModel.resetForm()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_reset_button")
                ) {
                    Text("Ya, Bersihkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }

    var showPrintOptionsForSaved by remember { mutableStateOf(false) }
    var showPrintOptionsForSavedDraft by remember { mutableStateOf(false) }

    val savedTx = state.savedTransaction
    if (savedTx != null) {
        val savedPaymentHistory = remember(savedTx, debtEntries) {
            ReceiptDataBuilder.buildPurchasePaymentHistory(savedTx, debtEntries)
        }
        val savedPartyNetBalance = remember(savedTx.sellerName, partySummaries) {
            ReceiptDataBuilder.resolvePartyNetBalance(
                ContactType.SUPPLIER,
                savedTx.sellerName,
                partySummaries
            )
        }
        SaveSuccessDialog(
            transaction = savedTx,
            profile = businessProfile,
            onPrintNota = { showPrintOptionsForSaved = true },
            onSharePng = {
                ReceiptExporter.shareReceiptPngToWhatsApp(
                    context = context,
                    transaction = savedTx,
                    profile = businessProfile,
                    paymentHistory = savedPaymentHistory,
                    partyNetBalance = savedPartyNetBalance
                )
            },
            onFinishAndClear = {
                showPrintOptionsForSaved = false
                notaViewModel.dismissSavedDialog(resetAfter = true)
                onReturnAfterSave?.invoke()
            },
            onKeepEditing = {
                showPrintOptionsForSaved = false
                notaViewModel.dismissSavedDialog(resetAfter = false)
            }
        )

        if (showPrintOptionsForSaved) {
            PrintReceiptOptionsDialog(
                title = "Print Nota Timbang",
                onExportToRawBtApp = {
                    ThermalReceiptPrinter.exportPurchaseImageToSystem(
                        context = context,
                        transaction = savedTx,
                        profile = businessProfile,
                        paymentHistory = savedPaymentHistory,
                        partyNetBalance = savedPartyNetBalance
                    )
                },
                onPrintViaSystemService = {
                    ThermalReceiptPrinter.printPurchaseViaAndroidService(
                        context = context,
                        transaction = savedTx,
                        profile = businessProfile,
                        paymentHistory = savedPaymentHistory,
                        partyNetBalance = savedPartyNetBalance
                    )
                },
                onDismiss = { showPrintOptionsForSaved = false }
            )
        }
    }

    val savedDraft = state.savedDraft
    if (savedDraft != null) {
        SaveDraftSuccessDialog(
            draft = savedDraft,
            profile = businessProfile,
            wasEdit = state.savedDraftWasEdit,
            onPrintSlip = { showPrintOptionsForSavedDraft = true },
            onSharePng = {
                ReceiptExporter.shareDraftReceiptPngToWhatsApp(context, savedDraft, businessProfile)
            },
            onEditSavedDraft = if (savedDraft.canBeEditedByStaff()) {
                {
                    showPrintOptionsForSavedDraft = false
                    notaViewModel.loadDraftForStaffEdit(savedDraft)
                }
            } else {
                null
            },
            onFinishAndClear = {
                showPrintOptionsForSavedDraft = false
                notaViewModel.dismissSavedDraftDialog(resetAfter = true)
            },
            onKeepEditing = {
                showPrintOptionsForSavedDraft = false
                notaViewModel.dismissSavedDraftDialog(resetAfter = false)
            }
        )

        if (showPrintOptionsForSavedDraft) {
            val slipTitle = if (savedDraft.effectiveGridCapacity() == NotaUiState.CAPACITY_30.toLong()) {
                "Print Slip Timbang 30"
            } else {
                "Print Slip Timbang 300"
            }
            PrintReceiptOptionsDialog(
                title = slipTitle,
                onExportToRawBtApp = {
                    ThermalReceiptPrinter.exportDraftImageToSystem(context, savedDraft, businessProfile)
                },
                onPrintViaSystemService = {
                    ThermalReceiptPrinter.printDraftViaAndroidService(context, savedDraft, businessProfile)
                },
                onDismiss = { showPrintOptionsForSavedDraft = false }
            )
        }
    }

    if (showNonLedgerSaveDialog) {
        NonLedgerWeighingSaveDialog(
            partyName = state.sellerName,
            commodityName = state.commodityName,
            weightAfterSackKg = state.weightAfterSackKg,
            sackCount = state.sackCount,
            onDismiss = { showNonLedgerSaveDialog = false },
            onConfirmSave = { moistureKg, dirtKg, extraNote ->
                showNonLedgerSaveDialog = false
                notaViewModel.saveAsNonLedgerWeighingRecord(
                    moistureDeductionKg = moistureKg,
                    dirtDeductionKg = dirtKg,
                    extraNote = extraNote,
                    sourceDeviceName = activeDeviceDisplayName,
                    onSave = { record, sourceDraftId ->
                        appViewModel.saveWeighingRecord(record, sourceDraftId)
                    }
                )
            }
        )
    }

    val savedRecord = state.savedWeighingRecord
    if (savedRecord != null) {
        AlertDialog(
            onDismissRequest = { notaViewModel.dismissSavedWeighingRecordDialog(resetAfter = false) },
            title = { Text("Tersimpan di Riwayat Timbang") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${savedRecord.partyName} • ${savedRecord.commodityName}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Bruto ${Formatters.formatKg(savedRecord.grossWeightKg)} • ${savedRecord.sackCount} karung • Netto ${Formatters.formatKg(savedRecord.netWeightKg)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Catatan ini disimpan terpisah di Riwayat Timbang (tidak masuk ke Buku Besar keuangan).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { notaViewModel.dismissSavedWeighingRecordDialog(resetAfter = true) },
                    modifier = Modifier.testTag("saved_record_finish_clear_button")
                ) {
                    Text("Selesai & Nota Baru", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = { shareWeighingRecordText(context, savedRecord, businessProfile) }
                    ) {
                        Text("Bagikan WA")
                    }
                    TextButton(
                        onClick = { notaViewModel.dismissSavedWeighingRecordDialog(resetAfter = false) }
                    ) {
                        Text("Tetap di Form")
                    }
                }
            }
        )
    }

    if (showQuickAddCustomerDialog) {
        QuickAddHasilBumiCustomerDialog(
            initialName = state.sellerName,
            onDismiss = { showQuickAddCustomerDialog = false },
            onSave = { newContact ->
                appViewModel.saveContact(newContact) {
                    notaViewModel.updateSellerName(newContact.name)
                    showQuickAddCustomerDialog = false
                }
            }
        )
    }
}

@Composable
internal fun NonLedgerWeighingSaveDialog(
    partyName: String,
    commodityName: String,
    weightAfterSackKg: Double,
    sackCount: Int,
    onDismiss: () -> Unit,
    onConfirmSave: (moistureKg: Double, dirtKg: Double, note: String) -> Unit
) {
    var moistureInput by remember { mutableStateOf("") }
    var dirtInput by remember { mutableStateOf("") }
    var extraNote by remember { mutableStateOf("") }

    val moistureKg = moistureInput.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val dirtKg = dirtInput.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val previewNet = (weightAfterSackKg - moistureKg - dirtKg).coerceAtLeast(0.0)

    com.example.ui.components.KeyboardAwareFormDialog(
        onDismissRequest = onDismiss,
        title = "Simpan ke Riwayat Timbang",
        actions = {
            TextButton(onClick = onDismiss) { Text("Batal") }
            Button(
                onClick = { onConfirmSave(moistureKg, dirtKg, extraNote.trim()) },
                modifier = Modifier.testTag("confirm_save_non_ledger_record_button")
            ) {
                Text("Simpan (Tanpa Buku Besar)", fontWeight = FontWeight.Bold)
            }
        }
    ) {
        Text(
            text = "${partyName.ifBlank { "Penyetor" }} • $commodityName ($sackCount krg)\nDisimpan ke Riwayat Timbang tanpa mencatat harga/kas/utang di Buku Besar.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = moistureInput,
                onValueChange = { moistureInput = it.take(8) },
                label = { Text("Pot. Air (Kg)") },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Next
                ),
                modifier = Modifier
                    .weight(1f)
                    .bringIntoViewOnFocus()
                    .testTag("non_ledger_moisture_input")
            )
            OutlinedTextField(
                value = dirtInput,
                onValueChange = { dirtInput = it.take(8) },
                label = { Text("Pot. Kotoran (Kg)") },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Next
                ),
                modifier = Modifier
                    .weight(1f)
                    .bringIntoViewOnFocus()
                    .testTag("non_ledger_dirt_input")
            )
        }
        OutlinedTextField(
            value = extraNote,
            onValueChange = { extraNote = it.take(120) },
            label = { Text("Catatan Tambahan (Opsional)") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("non_ledger_note_input")
        )
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Netto Akhir", style = MaterialTheme.typography.labelMedium)
                Text(
                    text = Formatters.formatKg(previewNet),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
