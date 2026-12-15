package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableIntStateOf
import com.example.data.model.ContactType
import com.example.data.model.DeductionType
import com.example.data.model.MenuFieldRegistry
import com.example.data.model.MenuFieldSpec
import com.example.data.model.MenuLayoutScope
import com.example.data.model.UiState
import com.example.ui.components.LocalWorkspaceLayout
import com.example.domain.CompactWeighingReceiptFormatter
import com.example.domain.Formatters
import com.example.domain.PartyBalanceCalculator
import com.example.domain.PaymentAllocationHelper
import com.example.domain.PaymentFlowSelection
import com.example.domain.PriceMemoryEngine
import com.example.domain.ReceiptDataBuilder
import com.example.domain.ThousandRoundingMode
import com.example.ui.components.CurrencyVisualTransformation
import com.example.ui.components.EditableComboBox
import com.example.ui.components.MergedCompactReceiptDialog
import com.example.ui.components.MultiAccountPaymentSection
import com.example.ui.components.PartyBalanceNotaBanner
import com.example.ui.components.PriceChangeReminderBanner
import com.example.ui.components.PrintReceiptOptionsDialog
import com.example.ui.components.QuickAddHasilBumiCustomerDialog
import com.example.ui.components.SellerComboBoxWithQuickAdd
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.components.scaffoldImeContentPadding
import com.example.ui.components.screenScaffoldInsets
import com.example.ui.screens.ledger.CompactAccountChipRow
import com.example.ui.screens.ledger.CounterpartyBankTransferCard
import com.example.ui.screens.nota.SaveDraftSuccessDialog
import com.example.ui.screens.nota.SaveSuccessDialog
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.util.AppPreferencesStore
import com.example.util.ReceiptExporter
import com.example.util.ThermalReceiptPrinter
import com.example.viewmodel.AppViewModel
import com.example.viewmodel.EceranExtraLine
import com.example.viewmodel.NotaViewModel
import java.util.Calendar
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NotaEceranScreen(
    appViewModel: AppViewModel,
    notaViewModel: NotaViewModel,
    onNavigateBack: () -> Unit,
    isStaffLockedMode: Boolean = false,
    staffModeSwitcher: (@Composable () -> Unit)? = null,
    onOpenStaffTodayHistory: (() -> Unit)? = null,
    onRequestAdminUnlock: (() -> Unit)? = null,
    voiceAutoPrintPending: Boolean = false,
    onConsumeVoiceAutoPrint: () -> Unit = {},
    onReturnAfterSave: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val adaptive = LocalAdaptiveLayout.current
    val appPrefs = remember(context) { AppPreferencesStore(context) }

    val state by notaViewModel.uiState.collectAsStateWithLifecycle()
    val savedSellers by appViewModel.savedSellers.collectAsStateWithLifecycle()
    val savedCommodities by appViewModel.savedCommodities.collectAsStateWithLifecycle()
    val commodityConfigs by appViewModel.commodityConfigs.collectAsStateWithLifecycle()
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()
    val partySummaries by appViewModel.partySummaries.collectAsStateWithLifecycle()
    val debtEntries by appViewModel.debtEntries.collectAsStateWithLifecycle()
    val multiAccountSnapshot by appViewModel.multiAccountSnapshot.collectAsStateWithLifecycle()
    val transactionsState by appViewModel.transactionsState.collectAsStateWithLifecycle()
    val allPurchaseTransactions = remember(transactionsState) {
        (transactionsState as? UiState.Success)?.data?.map { it.transaction }.orEmpty()
    }

    var reminderAckTick by remember { mutableIntStateOf(0) }
    var showQuickAddCustomerDialog by remember { mutableStateOf(false) }

    val priceLookup = remember(
        state.sellerName,
        state.isCashNonMember,
        state.commodityName,
        allPurchaseTransactions,
        reminderAckTick
    ) {
        PriceMemoryEngine.resolveDefaultPriceAndReminder(
            sellerName = state.sellerName,
            isCashNonMember = state.isCashNonMember,
            commodityName = state.commodityName,
            transactions = allPurchaseTransactions,
            prefs = appPrefs
        )
    }

    LaunchedEffect(
        priceLookup.suggestedPricePerKg,
        state.commodityName,
        state.sellerName,
        state.isCashNonMember,
        state.priceManuallyEdited
    ) {
        if (!state.priceManuallyEdited && state.editingStaffDraft == null && state.activeSourceDraftId == null) {
            notaViewModel.applyDefaultPriceIfNotManuallyEdited(priceLookup.suggestedPricePerKg)
        }
    }

    val matchedSellerSummary = remember(partySummaries, state.sellerName, isStaffLockedMode) {
        if (isStaffLockedMode || state.sellerName.isBlank()) {
            null
        } else {
            val targetKey = PartyBalanceCalculator.partyKey(ContactType.SUPPLIER, state.sellerName)
            partySummaries.firstOrNull { it.key == targetKey }
        }
    }
    val sellerAvailableOffset = (matchedSellerSummary?.netBalance ?: 0.0).coerceAtLeast(0.0)

    val eceranLayout = LocalWorkspaceLayout.current.menuSpec(MenuLayoutScope.NOTA_ECERAN)
    val eceranFontScale = eceranLayout.safeFontScale
    val defaultMemberMode = eceranLayout.defaultChoice(MenuFieldRegistry.EC_DEFAULT_MEMBER_MODE)
    val defaultDeductionRaw = eceranLayout.defaultChoice(MenuFieldRegistry.EC_DEFAULT_DEDUCTION)
    val defaultRoundingRaw = eceranLayout.defaultChoice(MenuFieldRegistry.EC_DEFAULT_ROUNDING)

    LaunchedEffect(defaultMemberMode, defaultDeductionRaw, defaultRoundingRaw) {
        val configuredRounding = ThousandRoundingMode.entries.firstOrNull { it.name == defaultRoundingRaw }
            ?: appPrefs.getPreferredRoundingMode()
        val effectiveRounding = if (defaultRoundingRaw != "NONE") configuredRounding else appPrefs.getPreferredRoundingMode()
        notaViewModel.syncPreferredRoundingMode(effectiveRounding)

        val isFreshForm = state.editingStaffDraft == null &&
            state.activeSourceDraftId == null &&
            state.grossWeightKg <= 0.0 &&
            state.sellerName.isBlank() &&
            state.pricePerKgInput.isBlank() &&
            state.deductionInput.isBlank()
        if (isFreshForm) {
            notaViewModel.setCashNonMemberMode(defaultMemberMode == "CASH_UMUM")
            notaViewModel.updateDeductionType(DeductionType.fromRaw(defaultDeductionRaw))
            if (defaultRoundingRaw != "NONE") {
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

    val useSplitPane = adaptive.useSplitPane
    val scrollState = rememberScrollState()
    val rightPaneScrollState = rememberScrollState()
    LaunchedEffect(state.highlightPaymentSelection, useSplitPane) {
        if (state.highlightPaymentSelection) {
            if (useSplitPane) {
                rightPaneScrollState.animateScrollTo(rightPaneScrollState.maxValue)
            } else {
                scrollState.animateScrollTo(scrollState.maxValue)
            }
        }
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showPrintOptionsForSaved by remember { mutableStateOf(false) }
    var showPrintOptionsForSavedDraft by remember { mutableStateOf(false) }

    LaunchedEffect(state.savedTransaction) {
        val tx = state.savedTransaction ?: return@LaunchedEffect
        PriceMemoryEngine.recordSavedTransactionPriceMemory(tx, allPurchaseTransactions, appPrefs)
        reminderAckTick++
    }
    LaunchedEffect(state.savedMultiTransactions) {
        if (state.savedMultiTransactions.isNotEmpty()) {
            state.savedMultiTransactions.forEach { tx ->
                PriceMemoryEngine.recordSavedTransactionPriceMemory(tx, allPurchaseTransactions, appPrefs)
            }
            reminderAckTick++
        }
    }

    LaunchedEffect(state.savedTransaction, voiceAutoPrintPending) {
        val tx = state.savedTransaction
        if (tx != null && voiceAutoPrintPending) {
            onConsumeVoiceAutoPrint()
            val hist = ReceiptDataBuilder.buildPurchasePaymentHistory(tx, debtEntries)
            val netBal = ReceiptDataBuilder.resolvePartyNetBalance(
                ContactType.SUPPLIER,
                tx.sellerName,
                partySummaries
            )
            ThermalReceiptPrinter.exportPurchaseImageToSystem(
                context = context,
                transaction = tx,
                profile = businessProfile,
                paymentHistory = hist,
                partyNetBalance = netBal
            )
        }
    }

    val singleWeightText = state.cells.firstOrNull().orEmpty()
    val isStaffEditing = isStaffLockedMode && state.editingStaffDraft != null

    val onSaveEceranClick: () -> Unit = {
        if (isStaffLockedMode) {
            notaViewModel.saveEceranAsStaffDraft(
                onSave = { draft -> appViewModel.saveWeighingDraft(draft) },
                onUpdateEdit = { original, edited ->
                    appViewModel.updateWeighingDraftByStaff(original, edited)
                }
            )
        } else {
            notaViewModel.saveTransaction { tx, draftId ->
                appViewModel.saveWeighingTransaction(tx, draftId)
            }
        }
    }

    Scaffold(
        contentWindowInsets = screenScaffoldInsets(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = if (isStaffEditing) "Edit Nota Eceran" else "Nota Eceran",
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = Formatters.formatDateTime(state.transactionDateMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    },
                    navigationIcon = {
                        if (!adaptive.isNavigationRailVisible) {
                            IconButton(
                                onClick = onNavigateBack,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("eceran_back_button")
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
                            onClick = { showDatePicker = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("eceran_date_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CalendarMonth,
                                contentDescription = "Pilih Tanggal Nota",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                        if (isStaffLockedMode && !adaptive.isNavigationRailVisible && onOpenStaffTodayHistory != null) {
                            IconButton(
                                onClick = onOpenStaffTodayHistory,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("eceran_staff_history_button")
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
                                onClick = onRequestAdminUnlock,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("eceran_admin_unlock_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LockOpen,
                                    contentDescription = "Buka Mode Admin",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = { showResetConfirm = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("eceran_reset_button")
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
                staffModeSwitcher?.invoke()
            }
        },
        bottomBar = {
            if (!useSplitPane) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .navigationBarsPadding()
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                        )
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = adaptive.maxContentWidth)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (state.isMultiItemEceran) {
                                        "NETTO ${Formatters.formatKg(state.combinedNetWeightKg)} (${state.totalEceranItemCount} item)"
                                    } else {
                                        "NETTO ${Formatters.formatKg(state.netWeightKg)}"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = Formatters.formatRupiah(state.totalPrice),
                                    style = TabularNumericStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = onSaveEceranClick,
                                enabled = !state.isSaving,
                                shape = MaterialTheme.shapes.medium,
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("eceran_save_button")
                            ) {
                                if (state.isSaving) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Menyimpan...", fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Save,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isStaffEditing) "Simpan Perubahan" else "Simpan Nota",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        val leftInputSection: @Composable () -> Unit = {
            if (isStaffEditing) {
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
                        .testTag("eceran_staff_edit_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Sedang mengedit nota tersimpan",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { notaViewModel.cancelStaffEdit() },
                            modifier = Modifier.testTag("eceran_cancel_staff_edit_button")
                        ) {
                            Text("Batal Edit")
                        }
                    }
                }
            } else if (!isStaffLockedMode && state.activeSourceDraftId != null) {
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
                        .testTag("eceran_active_source_draft_banner")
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
                                text = "MEMPROSES NOTA ECERAN KARYAWAN",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${state.activeSourceDraftInfo.orEmpty()} • Otomatis masuk Buku Besar & hapus dari antrean saat disimpan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        TextButton(
                            onClick = { notaViewModel.clearActiveSourceDraft() },
                            modifier = Modifier.testTag("eceran_detach_source_draft_button")
                        ) {
                            Text("Lepas")
                        }
                    }
                }
            }

            // Error Banner (inline at top if validation fails)
            state.errorMessage?.let { err ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("eceran_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 1. Data Penjual & Barang (dinamis mengikuti Pengaturan -> Tata Letak -> Nota Eceran)
            val txRows = remember(eceranLayout) {
                eceranLayout.groupFieldsIntoRows(
                    setOf(
                        MenuFieldRegistry.EC_MODE_SELECTOR,
                        MenuFieldRegistry.EC_SELLER_NAME,
                        MenuFieldRegistry.EC_COMMODITY
                    )
                )
            }
            if (txRows.isNotEmpty()) {
                EceranSectionCard(title = "DATA TRANSAKSI") {
                    EceranDynamicFieldRows(rows = txRows) { field, isCompactInline ->
                        when (field.fieldId) {
                            MenuFieldRegistry.EC_MODE_SELECTOR -> {
                                val memberLabel = eceranLayout.resolvedLabel(
                                    MenuFieldRegistry.EC_MODE_SELECTOR,
                                    "Nasabah / Langganan"
                                )
                                val cashLabel = eceranLayout.resolvedSecondaryLabel(
                                    MenuFieldRegistry.EC_MODE_SELECTOR,
                                    "Cash Non-Langganan (Umum)"
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        FilterChip(
                                            selected = !state.isCashNonMember,
                                            onClick = { notaViewModel.setCashNonMemberMode(false) },
                                            label = {
                                                if (!field.hideLabel) {
                                                    Text(
                                                        text = memberLabel,
                                                        fontSize = (12f * eceranFontScale).sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.Person,
                                                    contentDescription = memberLabel.ifBlank { "Nasabah / Langganan" },
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            modifier = Modifier.testTag("eceran_mode_member_chip")
                                        )
                                        FilterChip(
                                            selected = state.isCashNonMember,
                                            onClick = { notaViewModel.setCashNonMemberMode(true) },
                                            label = {
                                                if (!field.hideLabel) {
                                                    Text(
                                                        text = cashLabel,
                                                        fontSize = (12f * eceranFontScale).sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.Payments,
                                                    contentDescription = cashLabel.ifBlank { "Cash Non-Langganan" },
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            modifier = Modifier.testTag("eceran_mode_cash_non_member_chip")
                                        )
                                    }

                                    if (state.isCashNonMember && !field.hideLabel) {
                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("eceran_cash_non_member_badge")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Payments,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Pembelian Tunai Umum (Non-Langganan)",
                                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                    Text(
                                                        text = "Otomatis Lunas Tunai atas nama \"${NotaViewModel.CASH_NON_MEMBER_LABEL}\" tanpa input nasabah/kasbon.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            MenuFieldRegistry.EC_SELLER_NAME -> {
                                if (!state.isCashNonMember) {
                                    val sellerLbl = eceranLayout.resolvedLabel(
                                        MenuFieldRegistry.EC_SELLER_NAME,
                                        if (isCompactInline) "Penjual" else "Nama Penjual / Customer"
                                    )
                                    SellerComboBoxWithQuickAdd(
                                        label = sellerLbl,
                                        value = state.sellerName,
                                        suggestions = savedSellers,
                                        onValueChange = notaViewModel::updateSellerName,
                                        placeholder = if (isCompactInline) "Nama penjual" else "Pilih atau ketik nama penjual",
                                        testTagPrefix = "eceran_seller_combobox",
                                        onQuickAddClick = { showQuickAddCustomerDialog = true },
                                        showQuickAdd = !isStaffLockedMode && !isCompactInline
                                    )
                                }
                            }

                            MenuFieldRegistry.EC_COMMODITY -> {
                                val defaultCommLbl = if (state.isMultiItemEceran) {
                                    "Jenis Barang (#1)"
                                } else if (isCompactInline) {
                                    "Barang"
                                } else {
                                    "Jenis Barang"
                                }
                                val commLbl = eceranLayout.resolvedLabel(
                                    MenuFieldRegistry.EC_COMMODITY,
                                    defaultCommLbl
                                )
                                EditableComboBox(
                                    label = commLbl,
                                    value = state.commodityName,
                                    suggestions = savedCommodities,
                                    onValueChange = notaViewModel::updateCommodityName,
                                    placeholder = if (isCompactInline) "Komoditas" else "Pilih atau ketik komoditas",
                                    testTagPrefix = "eceran_commodity_combobox"
                                )
                            }
                        }
                    }

                    if (!state.isCashNonMember && matchedSellerSummary != null && abs(matchedSellerSummary.netBalance) > 0.5) {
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
                            onClearOffset = notaViewModel::clearBalanceOffset,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("eceran_party_balance_banner")
                        )
                    }

                    PriceChangeReminderBanner(
                        reminder = priceLookup.reminder,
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
                }
            }

            // 2. Timbangan Tunggal & Potongan Kemasan Manual (dinamis mengikuti Tata Letak)
            val weightRows = remember(eceranLayout) {
                eceranLayout.groupFieldsIntoRows(
                    setOf(
                        MenuFieldRegistry.EC_WEIGHT_INPUT,
                        MenuFieldRegistry.EC_PACKAGING_INPUT,
                        MenuFieldRegistry.EC_DEDUCTION,
                        MenuFieldRegistry.EC_WEIGHT_SUMMARY
                    )
                )
            }
            EceranSectionCard(title = "TIMBANGAN & POTONGAN KEMASAN") {
                EceranDynamicFieldRows(rows = weightRows) { field, isCompactInline ->
                    when (field.fieldId) {
                        MenuFieldRegistry.EC_WEIGHT_INPUT -> {
                            val weightLbl = eceranLayout.resolvedLabel(MenuFieldRegistry.EC_WEIGHT_INPUT, "Berat (Kg)")
                            OutlinedTextField(
                                value = singleWeightText,
                                onValueChange = { notaViewModel.updateCell(0, it) },
                                label = if (weightLbl.isNotBlank()) ({ Text(weightLbl) }) else null,
                                placeholder = { Text("0") },
                                suffix = { Text("kg") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next
                                ),
                                textStyle = TabularNumericStyle.copy(
                                    fontSize = (18f * eceranFontScale).sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewOnFocus()
                                    .testTag("eceran_weight_input")
                            )
                        }

                        MenuFieldRegistry.EC_PACKAGING_INPUT -> {
                            val packLbl = eceranLayout.resolvedLabel(MenuFieldRegistry.EC_PACKAGING_INPUT, "Kemasan (Kg)")
                            OutlinedTextField(
                                value = state.manualPackagingInput,
                                onValueChange = notaViewModel::updateManualPackagingInput,
                                label = if (packLbl.isNotBlank()) ({ Text(packLbl) }) else null,
                                placeholder = { Text(if (isCompactInline) "0" else "0 (opsional)") },
                                suffix = { Text("kg") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next
                                ),
                                textStyle = TabularNumericStyle.copy(
                                    fontSize = (16f * eceranFontScale).sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewOnFocus()
                                    .testTag("eceran_packaging_input")
                            )
                        }

                        MenuFieldRegistry.EC_DEDUCTION -> {
                            val potPctLbl = eceranLayout.resolvedLabel(MenuFieldRegistry.EC_DEDUCTION, "Pot. %")
                            val potKgLbl = eceranLayout.resolvedSecondaryLabel(MenuFieldRegistry.EC_DEDUCTION, "Pot. Kg")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = state.deductionType == DeductionType.PERCENT,
                                    onClick = { notaViewModel.updateDeductionType(DeductionType.PERCENT) },
                                    label = {
                                        Text(
                                            text = if (field.hideLabel) "%" else potPctLbl.ifBlank { "Pot. %" },
                                            fontSize = (12f * eceranFontScale).sp
                                        )
                                    },
                                    modifier = Modifier.testTag("eceran_deduction_percent_chip")
                                )
                                FilterChip(
                                    selected = state.deductionType == DeductionType.KG,
                                    onClick = { notaViewModel.updateDeductionType(DeductionType.KG) },
                                    label = {
                                        Text(
                                            text = if (field.hideLabel) "Kg" else potKgLbl.ifBlank { "Pot. Kg" },
                                            fontSize = (12f * eceranFontScale).sp
                                        )
                                    },
                                    modifier = Modifier.testTag("eceran_deduction_kg_chip")
                                )
                                OutlinedTextField(
                                    value = state.deductionInput,
                                    onValueChange = notaViewModel::updateDeductionInput,
                                    label = if (!field.hideLabel) {
                                        {
                                            Text(
                                                if (state.deductionType == DeductionType.PERCENT) "Potongan (%)" else "Potongan (Kg)"
                                            )
                                        }
                                    } else null,
                                    placeholder = { Text("0") },
                                    suffix = {
                                        Text(if (state.deductionType == DeductionType.PERCENT) "%" else "kg")
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal,
                                        imeAction = ImeAction.Next
                                    ),
                                    textStyle = TabularNumericStyle.copy(fontSize = (14f * eceranFontScale).sp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .bringIntoViewOnFocus()
                                        .testTag("eceran_deduction_input")
                                )
                            }
                        }

                        MenuFieldRegistry.EC_WEIGHT_SUMMARY -> {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    WeightMetricMini(
                                        label = "BRUTO",
                                        value = Formatters.formatKg(state.grossWeightKg),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    WeightMetricMini(
                                        label = "KEMASAN",
                                        value = if (state.autoSackDeductionKg > 0.0) {
                                            "-${Formatters.formatKg(state.autoSackDeductionKg)}"
                                        } else {
                                            "0 kg"
                                        },
                                        color = if (state.autoSackDeductionKg > 0.0) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    if (state.deductionKg > 0.0) {
                                        WeightMetricMini(
                                            label = "POTONGAN",
                                            value = "-${Formatters.formatKg(state.deductionKg)}",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    WeightMetricMini(
                                        label = "NETTO",
                                        value = Formatters.formatKg(state.netWeightKg),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2b. Multi-Item / Tambah Timbang Eceran (mirip gaya tambah Jual Toko, compact)
            if (!isStaffLockedMode) {
                if (state.eceranExtraLines.isNotEmpty()) {
                    state.eceranExtraLines.forEachIndexed { idx, extraLine ->
                        CompactExtraEceranItemCard(
                            itemNumber = idx + 2,
                            line = extraLine,
                            savedCommodities = savedCommodities,
                            onCommodityChange = { nextComm ->
                                val lookup = PriceMemoryEngine.resolveDefaultPriceAndReminder(
                                    sellerName = state.sellerName,
                                    isCashNonMember = state.isCashNonMember,
                                    commodityName = nextComm,
                                    transactions = allPurchaseTransactions,
                                    prefs = appPrefs
                                )
                                notaViewModel.updateEceranExtraLineCommodity(extraLine.id, nextComm, lookup.suggestedPricePerKg)
                            },
                            onWeightChange = { notaViewModel.updateEceranExtraLineWeight(extraLine.id, it) },
                            onPackagingChange = { notaViewModel.updateEceranExtraLinePackaging(extraLine.id, it) },
                            onDeductionTypeChange = { notaViewModel.updateEceranExtraLineDeductionType(extraLine.id, it) },
                            onDeductionChange = { notaViewModel.updateEceranExtraLineDeduction(extraLine.id, it) },
                            onPriceChange = { notaViewModel.updateEceranExtraLinePrice(extraLine.id, it) },
                            onRemove = { notaViewModel.removeEceranExtraLine(extraLine.id) }
                        )
                    }
                }

                if (eceranLayout.isFieldVisible(MenuFieldRegistry.EC_EXTRA_ITEMS_BTN)) {
                    val extraBtnLabel = eceranLayout.resolvedLabel(
                        MenuFieldRegistry.EC_EXTRA_ITEMS_BTN,
                        "Tambah Timbang / Hasil Bumi Lain"
                    )
                    val extraBtnWidth = eceranLayout.fieldSpec(MenuFieldRegistry.EC_EXTRA_ITEMS_BTN).safeWidthPercent
                    Row(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val defaultComm = state.commodityName.ifBlank { savedCommodities.firstOrNull() ?: "Cengkeh" }
                                val lookup = PriceMemoryEngine.resolveDefaultPriceAndReminder(
                                    sellerName = state.sellerName,
                                    isCashNonMember = state.isCashNonMember,
                                    commodityName = defaultComm,
                                    transactions = allPurchaseTransactions,
                                    prefs = appPrefs
                                )
                                notaViewModel.addEceranExtraLine(defaultComm, lookup.suggestedPricePerKg)
                            },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .weight(extraBtnWidth)
                                .height((48f * eceranLayout.safeButtonScale).dp)
                                .testTag("eceran_add_extra_item_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Tambah Timbang / Hasil Bumi",
                                modifier = Modifier.size(18.dp)
                            )
                            if (extraBtnLabel.isNotBlank()) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (state.eceranExtraLines.isEmpty()) {
                                        extraBtnLabel
                                    } else {
                                        "Tambah Item #${state.totalEceranItemCount + 1}"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (extraBtnWidth < 0.96f) {
                            Spacer(modifier = Modifier.weight((1f - extraBtnWidth).coerceAtLeast(0.05f)))
                        }
                    }
                }
            }
        }

        val priceAndPaymentSection: @Composable () -> Unit = {
                // 3. Harga & Pembulatan (dinamis: bisa perkecil Harga/Kg & taruh Pembulatan di sampingnya!)
                val priceRows = remember(eceranLayout) {
                    eceranLayout.groupFieldsIntoRows(
                        setOf(
                            MenuFieldRegistry.EC_PRICE_PER_KG,
                            MenuFieldRegistry.EC_ROUNDING
                        )
                    )
                }
                EceranSectionCard(title = "HARGA & PEMBULATAN") {
                    EceranDynamicFieldRows(rows = priceRows) { field, isCompactInline ->
                        when (field.fieldId) {
                            MenuFieldRegistry.EC_PRICE_PER_KG -> {
                                val priceLbl = eceranLayout.resolvedLabel(
                                    MenuFieldRegistry.EC_PRICE_PER_KG,
                                    if (isCompactInline) "Harga / Kg" else "Harga / Kilo (Rp)"
                                )
                                OutlinedTextField(
                                    value = state.pricePerKgInput,
                                    onValueChange = notaViewModel::updatePricePerKgInput,
                                    label = if (priceLbl.isNotBlank()) ({ Text(priceLbl, maxLines = 1, overflow = TextOverflow.Ellipsis) }) else null,
                                    prefix = { Text("Rp ") },
                                    isError = state.highlightPriceInput,
                                    supportingText = if (state.highlightPriceInput) {
                                        { Text("Wajib diisi") }
                                    } else {
                                        null
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Next
                                    ),
                                    visualTransformation = CurrencyVisualTransformation,
                                    textStyle = TabularNumericStyle.copy(
                                        fontSize = ((if (isCompactInline) 15f else 17f) * eceranFontScale).sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bringIntoViewOnFocus()
                                        .testTag("eceran_price_input")
                                )
                            }

                            MenuFieldRegistry.EC_ROUNDING -> {
                                val roundingLbl = eceranLayout.resolvedLabel(
                                    MenuFieldRegistry.EC_ROUNDING,
                                    if (isCompactInline) "BULATKAN" else "PEMBULATAN RIBUAN"
                                )
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (state.needsRoundingWarning) {
                                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                    } else {
                                        Color.Transparent
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (state.needsRoundingWarning) {
                                                Modifier.border(
                                                    1.5.dp,
                                                    MaterialTheme.colorScheme.secondary,
                                                    MaterialTheme.shapes.medium
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                ) {
                                    Column(
                                        modifier = if (state.needsRoundingWarning) Modifier.padding(8.dp) else Modifier,
                                        verticalArrangement = Arrangement.spacedBy(if (isCompactInline) 3.dp else 6.dp)
                                    ) {
                                        if (roundingLbl.isNotBlank()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (state.needsRoundingWarning) {
                                                    Icon(
                                                        imageVector = Icons.Filled.WarningAmber,
                                                        contentDescription = "Saran Pembulatan",
                                                        tint = MaterialTheme.colorScheme.secondary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                                Text(
                                                    text = roundingLbl.uppercase(),
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = if (state.needsRoundingWarning) FontWeight.Bold else FontWeight.Medium
                                                    ),
                                                    color = if (state.needsRoundingWarning) {
                                                        MaterialTheme.colorScheme.secondary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (state.needsRoundingWarning && !isCompactInline) {
                                            Text(
                                                text = "Subtotal (${Formatters.formatRupiah(state.subtotalBeforeRounding)}) memiliki nominal ratusan/satuan rupiah. Pilih Bulat Bawah atau Bulat Atas — pilihan akan diingat otomatis di nota berikutnya.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(if (isCompactInline) 4.dp else 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            ThousandRoundingMode.entries.forEach { mode ->
                                                val chipText = if (isCompactInline) {
                                                    when (mode) {
                                                        ThousandRoundingMode.NONE -> "Asli"
                                                        ThousandRoundingMode.DOWN -> "↓Bwh"
                                                        ThousandRoundingMode.UP -> "↑Ats"
                                                    }
                                                } else {
                                                    mode.shortLabel
                                                }
                                                FilterChip(
                                                    selected = state.roundingMode == mode,
                                                    onClick = {
                                                        notaViewModel.updateRoundingMode(mode)
                                                        if (mode == ThousandRoundingMode.DOWN || mode == ThousandRoundingMode.UP) {
                                                            appPrefs.savePreferredRoundingMode(mode)
                                                        }
                                                    },
                                                    label = { Text(chipText, fontSize = (11f * eceranFontScale).sp) },
                                                    modifier = Modifier.testTag("eceran_rounding_${mode.name.lowercase()}_chip")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (abs(state.roundingAdjustment) >= 0.5) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Pembulatan (${state.roundingMode.shortLabel})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = Formatters.formatSignedRupiah(state.roundingAdjustment),
                                style = TabularNumericStyle.copy(fontSize = 12.sp),
                                color = if (state.roundingAdjustment < 0.0) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    }

                    // Potong Saldo / Kasbon (Admin only, when seller has positive kasbon balance)
                    if (sellerAvailableOffset > 0.5 || state.balanceOffset > 0.5) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                                    MaterialTheme.shapes.medium
                                )
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "POTONG SALDO / KASBON",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    if (sellerAvailableOffset > 0.5) {
                                        Text(
                                            text = "Tersedia: +${Formatters.formatRupiah(sellerAvailableOffset)}",
                                            style = TabularNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = state.balanceOffsetInput,
                                        onValueChange = { notaViewModel.updateBalanceOffsetInput(it, sellerAvailableOffset) },
                                        label = { Text("Nominal Potong Saldo") },
                                        prefix = { Text("Rp ") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Number,
                                            imeAction = ImeAction.Next
                                        ),
                                        visualTransformation = CurrencyVisualTransformation,
                                        textStyle = TabularNumericStyle.copy(fontSize = 13.sp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .bringIntoViewOnFocus()
                                            .testTag("eceran_balance_offset_input")
                                    )
                                    if (sellerAvailableOffset > 0.5) {
                                        Button(
                                            onClick = { notaViewModel.applyBalanceOffset(sellerAvailableOffset) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("eceran_apply_max_offset_button")
                                        ) {
                                            Text("Maks", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (state.balanceOffset > 0.5) {
                                        OutlinedButton(
                                            onClick = notaViewModel::clearBalanceOffset,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("eceran_clear_offset_button")
                                        ) {
                                            Text("0", fontSize = 12.sp)
                                        }
                                    }
                                }
                                if (state.balanceOffset > 0.5) {
                                    Text(
                                        text = "Sisa dibayar tunai/bank: ${Formatters.formatRupiah(state.remainingAfterOffset)}",
                                        style = TabularNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Alur Pembayaran (Wajib Pilih Tanpa Default)
                val paymentHighlight = state.highlightPaymentSelection
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = if (paymentHighlight) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.42f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (paymentHighlight) 2.dp else 1.dp,
                            color = if (paymentHighlight) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                            shape = MaterialTheme.shapes.large
                        )
                        .testTag("eceran_payment_section")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (paymentHighlight) {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = "Wajib Pilih Pembayaran",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            val paySectionTitle = eceranLayout.resolvedLabel(
                                MenuFieldRegistry.EC_PAYMENT_SECTION,
                                "ALUR PEMBAYARAN KE PENJUAL (WAJIB PILIH)"
                            )
                            Text(
                                text = if (paymentHighlight) {
                                    "WAJIB PILIH ALUR PEMBAYARAN KE PENJUAL"
                                } else {
                                    paySectionTitle.uppercase()
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (paymentHighlight) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        if (paymentHighlight) {
                            Text(
                                text = "Pilih Lunas Tunai, Lunas Bank, Belum Bayar Penuh, atau ketik nominal bayar sebagian terlebih dahulu.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }

                        val eceranAccounts = (multiAccountSnapshot.cashAccounts + multiAccountSnapshot.staffEceranAccounts + multiAccountSnapshot.bankAccounts).map { it.account }
                        val eceranDrafts = PaymentAllocationHelper.deriveDisplayDrafts(
                            explicitDrafts = state.paymentDrafts,
                            cashAmount = state.cashPaid,
                            bankAmount = state.bankPaid,
                            selectedCashAccountId = state.selectedCashAccountId,
                            selectedBankAccountId = state.selectedBankAccountId,
                            paymentSelection = state.paymentSelection,
                            allAccounts = eceranAccounts,
                            idPrefix = "eceran"
                        )
                        val eceranPaySummary = PaymentAllocationHelper.summarize(eceranDrafts, state.remainingAfterOffset)

                        MultiAccountPaymentSection(
                            drafts = eceranDrafts,
                            summary = eceranPaySummary,
                            targetInvoiceAmount = state.remainingAfterOffset,
                            availableAccounts = eceranAccounts,
                            isOutgoingPayment = true,
                            allowUnpaid = !state.isCashNonMember,
                            unpaidLabel = "Belum Bayar Penuh (Sisa Utang)",
                            creditChipLabel = "Belum Bayar Penuh",
                            counterpartyBankTitle = "Rekening Tujuan Penjual (Bisa Diubah)",
                            counterpartyBankName = state.counterpartyBankName,
                            counterpartyAccountNumber = state.counterpartyAccountNumber,
                            counterpartyAccountHolder = state.counterpartyAccountHolder,
                            transferPreview = state.bankTransferDetail,
                            onCounterpartyBankChange = if (isStaffLockedMode) null else notaViewModel::updateCounterpartyBank,
                            onSelectFullCash = notaViewModel::payFullCash,
                            onSelectFullBank = notaViewModel::payFullBank,
                            onSelectUnpaid = notaViewModel::selectNotFullyPaid,
                            onUpdateRowAccount = { idx, acc ->
                                notaViewModel.updatePaymentRowAccount(idx, acc, eceranAccounts)
                            },
                            onUpdateRowAmount = { idx, digits ->
                                notaViewModel.updatePaymentRowAmount(idx, digits, eceranAccounts)
                            },
                            onFillRowRemaining = { idx ->
                                notaViewModel.fillPaymentRowRemaining(idx, eceranAccounts)
                            },
                            onAddPaymentRow = { notaViewModel.addPaymentMethodRow(eceranAccounts) },
                            onRemovePaymentRow = { idx ->
                                notaViewModel.removePaymentRow(idx, eceranAccounts)
                            },
                            explicitUnpaidSelected = state.paymentSelection == PaymentFlowSelection.NOT_FULLY_PAID,
                            isSelectionPending = state.paymentSelection == PaymentFlowSelection.UNSELECTED,
                            hideAccountPickerForStaff = isStaffLockedMode,
                            testTagPrefix = "eceran_multi_pay"
                        )

                        if (state.totalPrice > 0.0) {
                            val offsetNote = if (state.balanceOffset > 0.5) {
                                " • Potong Saldo ${Formatters.formatRupiah(state.balanceOffset)}"
                            } else {
                                ""
                            }
                            val (statusBg, statusFg, statusLabel) = when {
                                state.overpaidAmount > 1.0 -> Triple(
                                    MaterialTheme.colorScheme.errorContainer,
                                    MaterialTheme.colorScheme.onErrorContainer,
                                    "Pembayaran lebih ${Formatters.formatRupiah(state.overpaidAmount)} dari total harga"
                                )
                                !state.isPaymentFlowResolved -> Triple(
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                                    MaterialTheme.colorScheme.onErrorContainer,
                                    "Alur pembayaran belum dipilih — pilih Lunas Tunai, Lunas Bank, atau Belum Bayar Penuh"
                                )
                                state.unpaidAmount > 0.5 -> Triple(
                                    MaterialTheme.colorScheme.errorContainer,
                                    MaterialTheme.colorScheme.onErrorContainer,
                                    "Belum Bayar Penuh (Sisa: −${Formatters.formatRupiah(state.unpaidAmount)})$offsetNote"
                                )
                                else -> Triple(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.onPrimaryContainer,
                                    "Status Pembayaran: Lunas$offsetNote"
                                )
                            }
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = statusBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = statusFg,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
        }

        val bodyInsetsModifier = if (useSplitPane) {
            Modifier.scaffoldImeContentPadding(innerPadding)
        } else {
            // bottomBar already applies imePadding() and navigationBarsPadding();
            // consuming innerPadding without a second imePadding prevents the viewport from
            // collapsing to 0dp (black screen) when the soft keyboard opens.
            Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(bodyInsetsModifier),
            contentAlignment = Alignment.TopCenter
        ) {
            if (useSplitPane) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = adaptive.maxContentWidth)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.52f)
                            .fillMaxHeight()
                            .verticalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        leftInputSection()
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 3.dp,
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .weight(0.48f)
                            .fillMaxHeight()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(18.dp)
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Sticky Hero Total Card
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                        RoundedCornerShape(14.dp)
                                    )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "TOTAL HARGA NOTA ECERAN",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = if (state.isMultiItemEceran) {
                                                "Netto ${Formatters.formatKg(state.combinedNetWeightKg)} • ${state.totalEceranItemCount} item"
                                            } else {
                                                "Netto ${Formatters.formatKg(state.netWeightKg)}"
                                            },
                                            style = TabularNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    Text(
                                        text = Formatters.formatRupiah(state.totalPrice),
                                        style = TabularNumericStyle.copy(fontSize = 24.sp, fontWeight = FontWeight.ExtraBold),
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rightPaneScrollState),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                priceAndPaymentSection()
                                Spacer(modifier = Modifier.height(4.dp))
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Button(
                                onClick = onSaveEceranClick,
                                enabled = !state.isSaving,
                                shape = MaterialTheme.shapes.medium,
                                contentPadding = PaddingValues(vertical = 12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("eceran_save_button")
                            ) {
                                if (state.isSaving) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Menyimpan...", fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Save,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isStaffEditing) "Simpan Perubahan" else "Simpan Nota Eceran",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = adaptive.maxContentWidth)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    leftInputSection()
                    priceAndPaymentSection()
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = state.transactionDateMillis)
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
            title = { Text("Bersihkan Nota Eceran?") },
            text = {
                Text("Seluruh isian timbangan, kemasan, potongan, harga, dan pembayaran yang sedang diisi akan dikosongkan.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        notaViewModel.resetForm()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("eceran_confirm_reset_button")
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

    if (state.savedMultiTransactions.isNotEmpty()) {
        val mergedData = remember(state.savedMultiTransactions, debtEntries) {
            CompactWeighingReceiptFormatter.buildMergedData(
                transactions = state.savedMultiTransactions,
                debtEntries = debtEntries,
                title = "NOTA TIMBANG ECERAN"
            )
        }
        val savedPartyNetBalance = remember(mergedData.sellerName, partySummaries) {
            ReceiptDataBuilder.resolvePartyNetBalance(
                ContactType.SUPPLIER,
                mergedData.sellerName,
                partySummaries
            )
        }
        MergedCompactReceiptDialog(
            merged = mergedData,
            profile = businessProfile,
            partyNetBalance = savedPartyNetBalance,
            primaryCloseLabel = if (onReturnAfterSave != null) "Selesai & Kembali" else "Selesai & Nota Baru",
            onDismiss = {
                notaViewModel.dismissSavedMultiDialog(resetAfter = true)
                onReturnAfterSave?.invoke()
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

    val savedDraft = state.savedDraft
    if (savedDraft != null) {
        val previewTx = remember(savedDraft) { savedDraft.toPreviewPurchaseTransaction() }
        SaveDraftSuccessDialog(
            draft = savedDraft,
            profile = businessProfile,
            wasEdit = state.savedDraftWasEdit,
            onPrintSlip = { showPrintOptionsForSavedDraft = true },
            onSharePng = {
                ReceiptExporter.shareReceiptPngToWhatsApp(
                    context = context,
                    transaction = previewTx,
                    profile = businessProfile
                )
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
            PrintReceiptOptionsDialog(
                title = "Print Nota Eceran",
                onExportToRawBtApp = {
                    ThermalReceiptPrinter.exportPurchaseImageToSystem(
                        context = context,
                        transaction = previewTx,
                        profile = businessProfile
                    )
                },
                onPrintViaSystemService = {
                    ThermalReceiptPrinter.printPurchaseViaAndroidService(
                        context = context,
                        transaction = previewTx,
                        profile = businessProfile
                    )
                },
                onDismiss = { showPrintOptionsForSavedDraft = false }
            )
        }
    }
}

@Composable
private fun CompactExtraEceranItemCard(
    itemNumber: Int,
    line: EceranExtraLine,
    savedCommodities: List<String>,
    onCommodityChange: (String) -> Unit,
    onWeightChange: (String) -> Unit,
    onPackagingChange: (String) -> Unit,
    onDeductionTypeChange: (DeductionType) -> Unit,
    onDeductionChange: (String) -> Unit,
    onPriceChange: (String) -> Unit,
    onRemove: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val compactFormula = remember(line.grossKg, line.packagingKg, line.deductionKg, line.netKg, line.pricePerKg, line.rawSubtotal) {
        val g = CompactWeighingReceiptFormatter.formatCompactKg(line.grossKg)
        val n = CompactWeighingReceiptFormatter.formatCompactKg(line.netKg)
        val expr = buildString {
            append(g)
            if (line.packagingKg > 0.0005) append("-${CompactWeighingReceiptFormatter.formatCompactKg(line.packagingKg)}")
            if (line.deductionKg > 0.0005) append("-${CompactWeighingReceiptFormatter.formatCompactKg(line.deductionKg)}")
            if (line.packagingKg > 0.0005 || line.deductionKg > 0.0005) append("=$n") else append("kg")
        }
        "$expr x ${CompactWeighingReceiptFormatter.formatCompactNumber(line.pricePerKg)} = ${CompactWeighingReceiptFormatter.formatCompactNumber(line.rawSubtotal)}"
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = cs.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, cs.primary.copy(alpha = 0.35f), MaterialTheme.shapes.medium)
            .testTag("eceran_extra_item_card_$itemNumber")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = cs.primaryContainer
                ) {
                    Text(
                        text = "#$itemNumber",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = cs.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    EditableComboBox(
                        label = "Hasil Bumi #$itemNumber",
                        value = line.commodityName,
                        suggestions = savedCommodities,
                        onValueChange = onCommodityChange,
                        placeholder = "Pilih komoditas",
                        testTagPrefix = "eceran_extra_commodity_$itemNumber"
                    )
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("eceran_extra_remove_$itemNumber")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Hapus Item #$itemNumber",
                        tint = cs.error
                    )
                }
            }

            // Compact 3-field row: Berat | Karung | Rafaksi + toggle %/kg
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = line.weightInput,
                    onValueChange = onWeightChange,
                    label = { Text("Berat", fontSize = 11.sp) },
                    suffix = { Text("kg", fontSize = 11.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    textStyle = TabularNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier
                        .weight(1f)
                        .bringIntoViewOnFocus()
                        .testTag("eceran_extra_weight_$itemNumber")
                )
                OutlinedTextField(
                    value = line.packagingInput,
                    onValueChange = onPackagingChange,
                    label = { Text("Karung", fontSize = 11.sp) },
                    suffix = { Text("kg", fontSize = 11.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    textStyle = TabularNumericStyle.copy(fontSize = 13.sp),
                    modifier = Modifier
                        .weight(0.95f)
                        .bringIntoViewOnFocus()
                        .testTag("eceran_extra_packaging_$itemNumber")
                )
                OutlinedTextField(
                    value = line.deductionInput,
                    onValueChange = onDeductionChange,
                    label = { Text("Rafaksi", fontSize = 11.sp) },
                    suffix = { Text(if (line.deductionType == DeductionType.PERCENT) "%" else "kg", fontSize = 11.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    textStyle = TabularNumericStyle.copy(fontSize = 13.sp),
                    modifier = Modifier
                        .weight(0.95f)
                        .bringIntoViewOnFocus()
                        .testTag("eceran_extra_rafaksi_$itemNumber")
                )
                FilterChip(
                    selected = line.deductionType == DeductionType.KG,
                    onClick = {
                        onDeductionTypeChange(
                            if (line.deductionType == DeductionType.PERCENT) DeductionType.KG else DeductionType.PERCENT
                        )
                    },
                    label = { Text(if (line.deductionType == DeductionType.PERCENT) "%" else "Kg", fontSize = 11.sp) },
                    modifier = Modifier.testTag("eceran_extra_ded_type_$itemNumber")
                )
            }

            // Compact Harga/Kg + live compact print preview
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = line.pricePerKgInput,
                    onValueChange = onPriceChange,
                    label = { Text("Harga / Kg (Rp)", fontSize = 11.sp) },
                    prefix = { Text("Rp ", fontSize = 12.sp) },
                    singleLine = true,
                    visualTransformation = CurrencyVisualTransformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    textStyle = TabularNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier
                        .weight(1.1f)
                        .bringIntoViewOnFocus()
                        .testTag("eceran_extra_price_$itemNumber")
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text(
                            text = compactFormula,
                            style = TabularNumericStyle.copy(fontSize = 11.sp),
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = Formatters.formatRupiah(line.rawSubtotal),
                            style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                            color = cs.primary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EceranDynamicFieldRows(
    rows: List<List<MenuFieldSpec>>,
    renderField: @Composable (field: MenuFieldSpec, isCompactInline: Boolean) -> Unit
) {
    rows.forEach { rowFields ->
        if (rowFields.size == 1) {
            val single = rowFields.first()
            val wPct = single.safeWidthPercent
            if (wPct >= 0.96f) {
                renderField(single, false)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(modifier = Modifier.weight(wPct)) {
                        renderField(single, true)
                    }
                    Spacer(modifier = Modifier.weight((1f - wPct).coerceAtLeast(0.05f)))
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                rowFields.forEach { field ->
                    Box(modifier = Modifier.weight(field.safeWidthPercent)) {
                        renderField(field, true)
                    }
                }
            }
        }
    }
}

@Composable
private fun EceranSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            content()
        }
    }
}

@Composable
private fun WeightMetricMini(
    label: String,
    value: String,
    color: Color
) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            color = color
        )
    }
}
