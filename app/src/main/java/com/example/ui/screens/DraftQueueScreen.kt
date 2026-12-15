package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.BusinessProfile
import com.example.data.model.DeductionType
import com.example.data.model.StaffDraftKind
import com.example.data.model.SyncedWeighingDraft
import com.example.data.model.UiState
import com.example.data.model.WeighingDraft
import com.example.domain.AccountBalanceCalculator
import com.example.domain.Formatters
import com.example.domain.MultiAccountFinancialSnapshot
import com.example.domain.StaffEditAuditCalculator
import com.example.domain.StaffEditDiffReport
import com.example.domain.StaffFieldChange
import com.example.domain.StaffWeightCellChange
import com.example.data.model.MenuLayoutScope
import com.example.ui.components.PrintReceiptOptionsDialog
import com.example.ui.components.ProvideMenuLayoutScale
import com.example.ui.screens.riwayat.EmptyDetailPanePlaceholder
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.WhatsAppGreen
import com.example.util.ReceiptExporter
import com.example.util.ThermalReceiptPrinter
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.launch

private enum class ReviewQueueFilter(val label: String) {
    ALL("Semua"),
    ECERAN("Eceran"),
    NOTA_30("Nota 30"),
    NOTA_300("Nota 300")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DraftQueueScreen(
    appViewModel: AppViewModel,
    onNavigateBack: () -> Unit,
    onEditEceranInForm: (WeighingDraft) -> Unit,
    onProcessNota30Purchase: (WeighingDraft) -> Unit,
    onProcessNota300Purchase: (WeighingDraft) -> Unit,
    onProcessAsSale: (WeighingDraft) -> Unit
) {
    val context = LocalContext.current
    val adaptive = LocalAdaptiveLayout.current
    val draftsState by appViewModel.weighingDraftsState.collectAsStateWithLifecycle()
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()
    val multiAccountSnapshot by appViewModel.multiAccountSnapshot.collectAsStateWithLifecycle()
    val weighingOnlyMode by appViewModel.weighingOnlyMode.collectAsStateWithLifecycle()
    val statusBanner by appViewModel.statusBanner.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    var activeFilter by remember { mutableStateOf(ReviewQueueFilter.ALL) }
    var selectedDraftKey by remember { mutableStateOf<String?>(null) }
    var dialogDraftKey by remember { mutableStateOf<String?>(null) }
    var pendingPrintDraft by remember { mutableStateOf<WeighingDraft?>(null) }
    var pendingDeleteDraft by remember { mutableStateOf<WeighingDraft?>(null) }
    var pendingSaveRecordDraft by remember { mutableStateOf<WeighingDraft?>(null) }
    var isApprovingEceran by remember { mutableStateOf(false) }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            appViewModel.clearStatusBanner()
        }
    }

    val allDrafts = (draftsState as? UiState.Success)?.data.orEmpty()
    val eceranCount = remember(allDrafts) { allDrafts.count { it.draft.resolvedDraftKind() == StaffDraftKind.ECERAN } }
    val nota30Count = remember(allDrafts) { allDrafts.count { it.draft.resolvedDraftKind() == StaffDraftKind.NOTA_30 } }
    val nota300Count = remember(allDrafts) { allDrafts.count { it.draft.resolvedDraftKind() == StaffDraftKind.NOTA_300 } }
    val editedCount = remember(allDrafts) { allDrafts.count { it.draft.wasEditedByStaff() } }

    val filteredDrafts = remember(allDrafts, activeFilter) {
        when (activeFilter) {
            ReviewQueueFilter.ALL -> allDrafts
            ReviewQueueFilter.ECERAN -> allDrafts.filter { it.draft.resolvedDraftKind() == StaffDraftKind.ECERAN }
            ReviewQueueFilter.NOTA_30 -> allDrafts.filter { it.draft.resolvedDraftKind() == StaffDraftKind.NOTA_30 }
            ReviewQueueFilter.NOTA_300 -> allDrafts.filter { it.draft.resolvedDraftKind() == StaffDraftKind.NOTA_300 }
        }
    }

    val approveEceranAndAdvance: (WeighingDraft, String?) -> Unit = { draft, overrideCashAccountId ->
        if (!isApprovingEceran) {
            isApprovingEceran = true
            val currentIdx = filteredDrafts.indexOfFirst { it.draft.id == draft.id }
            val nextCandidateKey = filteredDrafts.getOrNull(currentIdx + 1)?.let(::draftKey)
                ?: filteredDrafts.getOrNull(currentIdx - 1)?.let(::draftKey)
            appViewModel.approveEceranDraftToTransaction(
                draft = draft,
                overrideCashAccountId = overrideCashAccountId
            ) {
                isApprovingEceran = false
                selectedDraftKey = nextCandidateKey
                if (dialogDraftKey != null) {
                    dialogDraftKey = nextCandidateKey
                }
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Review Karyawan",
                            style = MaterialTheme.typography.titleLarge
                        )
                        val editedSuffix = if (editedCount > 0) " • $editedCount diedit" else ""
                        Text(
                            text = "${allDrafts.size} input menunggu review 1-per-1$editedSuffix",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (editedCount > 0) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    if (!adaptive.isNavigationRailVisible) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("draft_queue_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        ProvideMenuLayoutScale(MenuLayoutScope.DRAFT_EXPENSE) { menuSpec ->
            val spacingDp = (10f * menuSpec.paddingFactor).dp
            val leftWeight = menuSpec.safeSplitRatio
            val rightWeight = (1f - leftWeight).coerceAtLeast(0.32f)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
            // Filter Chips Row
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = activeFilter == ReviewQueueFilter.ALL,
                        onClick = { activeFilter = ReviewQueueFilter.ALL },
                        label = { Text("Semua (${allDrafts.size})") },
                        modifier = Modifier.testTag("review_filter_all")
                    )
                }
                item {
                    FilterChip(
                        selected = activeFilter == ReviewQueueFilter.ECERAN,
                        onClick = { activeFilter = ReviewQueueFilter.ECERAN },
                        label = { Text("Eceran ($eceranCount)") },
                        modifier = Modifier.testTag("review_filter_eceran")
                    )
                }
                item {
                    FilterChip(
                        selected = activeFilter == ReviewQueueFilter.NOTA_30,
                        onClick = { activeFilter = ReviewQueueFilter.NOTA_30 },
                        label = { Text("Nota 30 ($nota30Count)") },
                        modifier = Modifier.testTag("review_filter_nota30")
                    )
                }
                item {
                    FilterChip(
                        selected = activeFilter == ReviewQueueFilter.NOTA_300,
                        onClick = { activeFilter = ReviewQueueFilter.NOTA_300 },
                        label = { Text("Nota 300 ($nota300Count)") },
                        modifier = Modifier.testTag("review_filter_nota300")
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                when (val state = draftsState) {
                    UiState.Loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    is UiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    is UiState.Success -> {
                        if (filteredDrafts.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Inbox,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(52.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = if (allDrafts.isEmpty()) "Antrean Review Kosong" else "Tidak Ada Data di Filter Ini",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Seluruh input karyawan (Nota Eceran, Draf Nota 30, dan Draf Nota 300) akan masuk ke sini secara real-time untuk Anda review 1-per-1.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else if (adaptive.useListDetail) {
                            val activeIndex = filteredDrafts.indexOfFirst { draftKey(it) == selectedDraftKey }
                                .takeIf { it >= 0 } ?: 0
                            val activeDraft = filteredDrafts.getOrNull(activeIndex)
                            val activeKey = activeDraft?.let { draftKey(it) }

                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = adaptive.maxContentWidth)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(leftWeight)
                                        .fillMaxHeight(),
                                    contentPadding = PaddingValues(bottom = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(spacingDp)
                                ) {
                                    items(
                                        items = filteredDrafts,
                                        key = { draftKey(it) }
                                    ) { syncedItem ->
                                        val key = draftKey(syncedItem)
                                        WeighingDraftCard(
                                            item = syncedItem,
                                            isSelected = key == activeKey,
                                            onClick = { selectedDraftKey = key },
                                            onPrintClick = { pendingPrintDraft = syncedItem.draft }
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(rightWeight)
                                        .fillMaxHeight()
                                ) {
                                    if (activeDraft != null) {
                                        AdminReviewDetailPane(
                                            item = activeDraft,
                                            profile = businessProfile,
                                            accountSnapshot = multiAccountSnapshot,
                                            currentIndex = activeIndex,
                                            totalCount = filteredDrafts.size,
                                            isApprovingEceran = isApprovingEceran,
                                            onPrevItem = {
                                                val prev = filteredDrafts.getOrNull(activeIndex - 1)
                                                if (prev != null) selectedDraftKey = draftKey(prev)
                                            },
                                            onNextItem = {
                                                val next = filteredDrafts.getOrNull(activeIndex + 1)
                                                if (next != null) selectedDraftKey = draftKey(next)
                                            },
                                            onApproveEceran = { chosenAccountId ->
                                                approveEceranAndAdvance(activeDraft.draft, chosenAccountId)
                                            },
                                            onEditEceranInForm = { onEditEceranInForm(activeDraft.draft) },
                                            onProcessNota30Purchase = { onProcessNota30Purchase(activeDraft.draft) },
                                            onProcessNota300Purchase = { onProcessNota300Purchase(activeDraft.draft) },
                                            onProcessAsSale = { onProcessAsSale(activeDraft.draft) },
                                            onSaveToWeighingRecords = { pendingSaveRecordDraft = activeDraft.draft },
                                            weighingOnlyMode = weighingOnlyMode,
                                            onPrintSlip = { pendingPrintDraft = activeDraft.draft },
                                            onSharePng = { shareAdminReviewPng(context, activeDraft.draft, businessProfile) },
                                            onDeleteDraft = { pendingDeleteDraft = activeDraft.draft }
                                        )
                                    } else {
                                        EmptyDetailPanePlaceholder(
                                            title = "Pilih Input Karyawan",
                                            subtitle = "Ketuk salah satu nota di sebelah kiri untuk review rincian & perubahan."
                                        )
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = adaptive.maxContentWidth),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(spacingDp)
                            ) {
                                items(
                                    items = filteredDrafts,
                                    key = { draftKey(it) }
                                ) { syncedItem ->
                                    WeighingDraftCard(
                                        item = syncedItem,
                                        isSelected = false,
                                        onClick = {
                                            val key = draftKey(syncedItem)
                                            selectedDraftKey = key
                                            dialogDraftKey = key
                                        },
                                        onPrintClick = { pendingPrintDraft = syncedItem.draft }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }

    // Phone 1-by-1 Review Dialog (supports Prev / Next stepper without closing)
    val activeDialogIdx = if (!adaptive.useListDetail && dialogDraftKey != null) {
        filteredDrafts.indexOfFirst { draftKey(it) == dialogDraftKey }
    } else {
        -1
    }
    val activeDialogDraft = filteredDrafts.getOrNull(activeDialogIdx)
    if (activeDialogDraft != null) {
        AlertDialog(
            onDismissRequest = { dialogDraftKey = null },
            title = {
                Column {
                    Text(
                        text = activeDialogDraft.draft.partyName,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${activeDialogDraft.draft.resolvedDraftKind().label} • ${activeDialogDraft.draft.commodityName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ReviewStepperBar(
                        currentIndex = activeDialogIdx,
                        totalCount = filteredDrafts.size,
                        onPrev = {
                            val prev = filteredDrafts.getOrNull(activeDialogIdx - 1)
                            if (prev != null) dialogDraftKey = draftKey(prev)
                        },
                        onNext = {
                            val next = filteredDrafts.getOrNull(activeDialogIdx + 1)
                            if (next != null) dialogDraftKey = draftKey(next)
                        }
                    )
                    AdminReviewDetailContent(
                        item = activeDialogDraft,
                        profile = businessProfile,
                        accountSnapshot = multiAccountSnapshot,
                        isApprovingEceran = isApprovingEceran,
                        onApproveEceran = { chosenAccountId ->
                            approveEceranAndAdvance(activeDialogDraft.draft, chosenAccountId)
                        },
                        onEditEceranInForm = {
                            dialogDraftKey = null
                            onEditEceranInForm(activeDialogDraft.draft)
                        },
                        onProcessNota30Purchase = {
                            dialogDraftKey = null
                            onProcessNota30Purchase(activeDialogDraft.draft)
                        },
                        onProcessNota300Purchase = {
                            dialogDraftKey = null
                            onProcessNota300Purchase(activeDialogDraft.draft)
                        },
                        onProcessAsSale = {
                            dialogDraftKey = null
                            onProcessAsSale(activeDialogDraft.draft)
                        },
                        onSaveToWeighingRecords = {
                            dialogDraftKey = null
                            pendingSaveRecordDraft = activeDialogDraft.draft
                        },
                        weighingOnlyMode = weighingOnlyMode,
                        onPrintSlip = { pendingPrintDraft = activeDialogDraft.draft },
                        onSharePng = { shareAdminReviewPng(context, activeDialogDraft.draft, businessProfile) },
                        onDeleteDraft = {
                            dialogDraftKey = null
                            pendingDeleteDraft = activeDialogDraft.draft
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { dialogDraftKey = null }) {
                    Text("Tutup")
                }
            }
        )
    }

    val printDraft = pendingPrintDraft
    if (printDraft != null) {
        val kind = printDraft.resolvedDraftKind()
        val printTitle = when (kind) {
            StaffDraftKind.ECERAN -> "Print Nota Eceran"
            StaffDraftKind.NOTA_30 -> "Print Slip Timbang 30"
            StaffDraftKind.NOTA_300 -> "Print Slip Timbang 300"
        }
        PrintReceiptOptionsDialog(
            title = printTitle,
            onExportToRawBtApp = {
                if (kind == StaffDraftKind.ECERAN) {
                    ThermalReceiptPrinter.exportPurchaseImageToSystem(
                        context = context,
                        transaction = printDraft.toPreviewPurchaseTransaction(),
                        profile = businessProfile
                    )
                } else {
                    ThermalReceiptPrinter.exportDraftImageToSystem(context, printDraft, businessProfile)
                }
            },
            onPrintViaSystemService = {
                if (kind == StaffDraftKind.ECERAN) {
                    ThermalReceiptPrinter.printPurchaseViaAndroidService(
                        context = context,
                        transaction = printDraft.toPreviewPurchaseTransaction(),
                        profile = businessProfile
                    )
                } else {
                    ThermalReceiptPrinter.printDraftViaAndroidService(context, printDraft, businessProfile)
                }
            },
            onDismiss = { pendingPrintDraft = null }
        )
    }

    val deleteTarget = pendingDeleteDraft
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteDraft = null },
            title = { Text("Tolak & Hapus Input Karyawan?") },
            text = {
                Text(
                    "${deleteTarget.resolvedDraftKind().label} untuk \"${deleteTarget.partyName}\" (${deleteTarget.commodityName}, ${Formatters.formatKg(deleteTarget.grossWeightKg)}) akan dihapus permanen dari antrean review."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        appViewModel.deleteWeighingDraft(deleteTarget.id)
                        pendingDeleteDraft = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_draft_button")
                ) {
                    Text("Ya, Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteDraft = null }) {
                    Text("Batal")
                }
            }
        )
    }

    val recordDraft = pendingSaveRecordDraft
    if (recordDraft != null) {
        NonLedgerWeighingSaveDialog(
            partyName = recordDraft.partyName,
            commodityName = recordDraft.commodityName,
            weightAfterSackKg = recordDraft.netAfterSackKg,
            sackCount = recordDraft.sackCount.toInt(),
            onDismiss = { pendingSaveRecordDraft = null },
            onConfirmSave = { moistureKg, dirtKg, extraNote ->
                val targetDraft = recordDraft
                pendingSaveRecordDraft = null
                val currentIdx = filteredDrafts.indexOfFirst { it.draft.id == targetDraft.id }
                val nextCandidateKey = filteredDrafts.getOrNull(currentIdx + 1)?.let(::draftKey)
                    ?: filteredDrafts.getOrNull(currentIdx - 1)?.let(::draftKey)
                val mergedNote = listOf(targetDraft.note.trim(), extraNote.trim())
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
                val record = com.example.data.model.WeighingRecord(
                    recordDateMillis = targetDraft.weighingDateMillis,
                    gridCapacity = targetDraft.effectiveGridCapacity(),
                    partyName = targetDraft.partyName,
                    commodityName = targetDraft.commodityName,
                    weights = targetDraft.weights,
                    weightCellIndices = targetDraft.weightCellIndices,
                    grossWeightKg = targetDraft.grossWeightKg,
                    sackCount = targetDraft.sackCount,
                    sackTarePerSackKg = targetDraft.sackTarePerSackKg,
                    autoSackDeductionKg = targetDraft.autoSackDeductionKg,
                    moistureDeductionKg = moistureKg,
                    dirtDeductionKg = dirtKg,
                    netWeightKg = (targetDraft.netAfterSackKg - moistureKg - dirtKg).coerceAtLeast(0.0),
                    note = mergedNote,
                    sourceDeviceName = targetDraft.createdByDeviceName.ifBlank { "Karyawan" }
                )
                scope.launch {
                    appViewModel.saveWeighingRecord(record, sourceDraftId = targetDraft.id)
                    selectedDraftKey = nextCandidateKey
                }
            }
        )
    }
}

private fun shareAdminReviewPng(
    context: android.content.Context,
    draft: WeighingDraft,
    profile: BusinessProfile
) {
    if (draft.resolvedDraftKind() == StaffDraftKind.ECERAN) {
        ReceiptExporter.shareReceiptPngToWhatsApp(
            context = context,
            transaction = draft.toPreviewPurchaseTransaction(),
            profile = profile
        )
    } else {
        ReceiptExporter.shareDraftReceiptPngToWhatsApp(context, draft, profile)
    }
}

fun draftKey(item: SyncedWeighingDraft): String =
    item.draft.id.ifBlank { "${item.draft.weighingDateMillis}_${item.draft.partyName}_${item.draft.grossWeightKg}" }

@Composable
fun WeighingDraftCard(
    item: SyncedWeighingDraft,
    isSelected: Boolean,
    onClick: () -> Unit,
    onPrintClick: () -> Unit
) {
    val draft = item.draft
    val kind = draft.resolvedDraftKind()
    val wasEdited = draft.wasEditedByStaff()
    val kindColor = when (kind) {
        StaffDraftKind.ECERAN -> MaterialTheme.colorScheme.tertiary
        StaffDraftKind.NOTA_30 -> MaterialTheme.colorScheme.secondary
        StaffDraftKind.NOTA_300 -> MaterialTheme.colorScheme.primary
    }
    val syncColor = if (item.pendingSync) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        wasEdited -> MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .border(if (isSelected || wasEdited) 1.8.dp else 1.dp, borderColor, MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("weighing_draft_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = kindColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = kind.shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.Bold,
                            color = kindColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    if (wasEdited) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.testTag("draft_edited_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = "Diedit Karyawan",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "DIEDIT",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                    Text(
                        text = Formatters.formatDateTime(draft.weighingDateMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = syncColor.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (item.pendingSync) Icons.Filled.CloudSync else Icons.Filled.CloudDone,
                                contentDescription = if (item.pendingSync) "Antre Sinkron" else "Tersinkron",
                                tint = syncColor,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (item.pendingSync) "Antre" else "Cloud",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = syncColor
                            )
                        }
                    }
                    IconButton(
                        onClick = onPrintClick,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("draft_card_print_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Print,
                            contentDescription = "Cetak",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = draft.partyName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (kind == StaffDraftKind.ECERAN) {
                            "${draft.commodityName} • Netto ${Formatters.formatKg(draft.effectiveNetWeightKg())}"
                        } else {
                            "${draft.commodityName} • ${draft.weights.size} kotak • ${draft.sackCount} krg"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    if (draft.createdByDeviceName.isNotBlank()) {
                        Text(
                            text = "Dicatat di: ${draft.createdByDeviceName}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    if (kind == StaffDraftKind.ECERAN) {
                        Text(
                            text = Formatters.formatRupiah(draft.totalPrice),
                            style = TabularNumericStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (draft.unpaidAmount > 0.5) {
                                "Belum Lunas ${Formatters.formatRupiah(draft.unpaidAmount)}"
                            } else {
                                "Lunas"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = if (draft.unpaidAmount > 0.5) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    } else {
                        Text(
                            text = Formatters.formatKg(draft.netAfterSackKg),
                            style = TabularNumericStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (draft.autoSackDeductionKg > 0.0) "Pasca Karung" else "Bruto",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (draft.note.isNotBlank()) {
                Text(
                    text = "Catatan: ${draft.note}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Bruto: ${Formatters.formatKg(draft.grossWeightKg)}",
                    style = TabularNumericStyle.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (kind == StaffDraftKind.ECERAN) {
                    Text(
                        text = "@ ${Formatters.formatRupiah(draft.pricePerKg)}/kg",
                        style = TabularNumericStyle.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (draft.autoSackDeductionKg > 0.0) {
                    Text(
                        text = "Pot. Karung: -${Formatters.formatKg(draft.autoSackDeductionKg)}",
                        style = TabularNumericStyle.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text(
                        text = "Tanpa pot. karung",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ReviewStepperBar(
    currentIndex: Int,
    totalCount: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(
                onClick = onPrev,
                enabled = currentIndex > 0,
                modifier = Modifier.testTag("review_prev_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Sebelumnya",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Sebelumnya", fontSize = 12.sp)
            }
            Text(
                text = "Review ${currentIndex + 1} / $totalCount",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            TextButton(
                onClick = onNext,
                enabled = currentIndex < totalCount - 1,
                modifier = Modifier.testTag("review_next_button")
            ) {
                Text("Berikutnya", fontSize = 12.sp)
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Berikutnya",
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun AdminReviewDetailPane(
    item: SyncedWeighingDraft,
    profile: BusinessProfile,
    accountSnapshot: MultiAccountFinancialSnapshot,
    currentIndex: Int,
    totalCount: Int,
    isApprovingEceran: Boolean,
    onPrevItem: () -> Unit,
    onNextItem: () -> Unit,
    onApproveEceran: (String?) -> Unit,
    onEditEceranInForm: () -> Unit,
    onProcessNota30Purchase: () -> Unit,
    onProcessNota300Purchase: () -> Unit,
    onProcessAsSale: () -> Unit,
    onSaveToWeighingRecords: () -> Unit,
    weighingOnlyMode: Boolean,
    onPrintSlip: () -> Unit,
    onSharePng: () -> Unit,
    onDeleteDraft: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxSize()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ReviewStepperBar(
                currentIndex = currentIndex,
                totalCount = totalCount,
                onPrev = onPrevItem,
                onNext = onNextItem
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AdminReviewDetailContent(
                    item = item,
                    profile = profile,
                    accountSnapshot = accountSnapshot,
                    isApprovingEceran = isApprovingEceran,
                    onApproveEceran = onApproveEceran,
                    onEditEceranInForm = onEditEceranInForm,
                    onProcessNota30Purchase = onProcessNota30Purchase,
                    onProcessNota300Purchase = onProcessNota300Purchase,
                    onProcessAsSale = onProcessAsSale,
                    onSaveToWeighingRecords = onSaveToWeighingRecords,
                    weighingOnlyMode = weighingOnlyMode,
                    onPrintSlip = onPrintSlip,
                    onSharePng = onSharePng,
                    onDeleteDraft = onDeleteDraft
                )
            }
        }
    }
}

@Composable
private fun AdminReviewDetailContent(
    item: SyncedWeighingDraft,
    profile: BusinessProfile,
    accountSnapshot: MultiAccountFinancialSnapshot,
    isApprovingEceran: Boolean,
    onApproveEceran: (String?) -> Unit,
    onEditEceranInForm: () -> Unit,
    onProcessNota30Purchase: () -> Unit,
    onProcessNota300Purchase: () -> Unit,
    onProcessAsSale: () -> Unit,
    onSaveToWeighingRecords: () -> Unit,
    weighingOnlyMode: Boolean,
    onPrintSlip: () -> Unit,
    onSharePng: () -> Unit,
    onDeleteDraft: () -> Unit
) {
    val draft = item.draft
    val kind = draft.resolvedDraftKind()
    val diffReport = remember(draft) { StaffEditAuditCalculator.computeDiff(draft) }
    val staffWallet = remember(accountSnapshot, draft.createdByDeviceId, draft.createdByDeviceName) {
        AccountBalanceCalculator.findStaffEceranAccount(
            accounts = accountSnapshot.allAccountSummaries,
            staffIdOrDeviceId = draft.createdByDeviceId,
            staffName = draft.createdByDeviceName
        )
    }
    val defaultCashAccount = accountSnapshot.defaultCashAccount
    var deductFromStaffWallet by remember(draft.id, staffWallet?.account?.id) {
        mutableStateOf(staffWallet != null)
    }

    // ADMIN-ONLY SILENT EDIT COMPARISON CARD
    if (diffReport.wasEdited) {
        StaffEditDiffCard(
            diffReport = diffReport,
            draft = draft
        )
    }

    // Header Info
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "${profile.businessName.ifBlank { "Nota Timbang" }} • ${kind.label.uppercase()}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${draft.partyName} — ${draft.commodityName}",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = Formatters.formatDateTime(draft.weighingDateMillis),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (draft.createdByDeviceName.isNotBlank()) {
                Text(
                    text = "Dicatat di perangkat: ${draft.createdByDeviceName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (draft.note.isNotBlank()) {
                Text(
                    text = "Catatan: ${draft.note}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }

    // Metrics Summary
    if (kind == StaffDraftKind.ECERAN) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DraftMetricLine("Berat Bruto", Formatters.formatKg(draft.grossWeightKg), bold = true)
                if (draft.autoSackDeductionKg > 0.0) {
                    DraftMetricLine(
                        "Pot. Kemasan",
                        "- ${Formatters.formatKg(draft.autoSackDeductionKg)}",
                        valueColor = MaterialTheme.colorScheme.error
                    )
                }
                if (draft.deductionKg > 0.0) {
                    val dedLabel = if (draft.resolvedDeductionType() == DeductionType.PERCENT) {
                        "Potongan (${Formatters.formatWeightPlain(draft.deductionValue)}%)"
                    } else {
                        "Potongan (Kg)"
                    }
                    DraftMetricLine(
                        dedLabel,
                        "- ${Formatters.formatKg(draft.deductionKg)}",
                        valueColor = MaterialTheme.colorScheme.error
                    )
                }
                DraftMetricLine("Berat Netto", Formatters.formatKg(draft.effectiveNetWeightKg()), bold = true)
                DraftMetricLine("Harga / Kg", Formatters.formatRupiah(draft.pricePerKg))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DraftMetricLine(
                    label = "Total Harga",
                    value = Formatters.formatRupiah(draft.totalPrice),
                    bold = true,
                    valueColor = MaterialTheme.colorScheme.primary
                )
                if (draft.settledAmount > 0.5) {
                    DraftMetricLine("Potong Saldo", Formatters.formatRupiah(draft.settledAmount))
                }
                if (draft.cashPaid > 0.5) {
                    DraftMetricLine("Kas Tunai", Formatters.formatRupiah(draft.cashPaid))
                }
                if (draft.bankPaid > 0.5) {
                    DraftMetricLine("Kas Bank", Formatters.formatRupiah(draft.bankPaid))
                }
                if (draft.unpaidAmount > 0.5) {
                    DraftMetricLine(
                        "Sisa Belum Bayar",
                        Formatters.formatRupiah(draft.unpaidAmount),
                        bold = true,
                        valueColor = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    } else {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DraftMetricLine("Jumlah Kotak", "${draft.weights.size} kotak")
                DraftMetricLine("Jumlah Karung", "${draft.sackCount} karung")
                DraftMetricLine("Berat Bruto", Formatters.formatKg(draft.grossWeightKg), bold = true)
                if (draft.autoSackDeductionKg > 0.0) {
                    val perSack = Formatters.formatWeightPlain(draft.sackTarePerSackKg)
                    DraftMetricLine(
                        "Pot. Karung ($perSack kg/krg)",
                        "- ${Formatters.formatKg(draft.autoSackDeductionKg)}",
                        valueColor = MaterialTheme.colorScheme.error
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DraftMetricLine(
                    label = if (draft.autoSackDeductionKg > 0.0) "Netto Pasca Karung" else "Total Timbangan",
                    value = Formatters.formatKg(draft.netAfterSackKg),
                    bold = true,
                    valueColor = MaterialTheme.colorScheme.primary
                )
            }
        }

        Text(
            text = "RINCIAN KOTAK TIMBANGAN (${draft.weights.size})",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val entries = draft.weights.indices.map { i ->
                val boxNo = draft.weightCellIndices.getOrElse(i) { (i + 1).toLong() }
                "#${boxNo}: ${Formatters.formatWeightPlain(draft.weights[i])}"
            }
            entries.chunked(3).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    row.forEach { cellText ->
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = cellText,
                                style = TabularNumericStyle.copy(fontSize = 11.sp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                maxLines = 1
                            )
                        }
                    }
                    repeat(3 - row.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    // Admin Decision Actions per Draft Kind
    Text(
        text = "TINDAKAN REVIEW ADMIN",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold
    )

    when (kind) {
        StaffDraftKind.ECERAN -> {
            if (staffWallet != null) {
                val projectedRemaining = staffWallet.currentBalance - draft.cashPaid
                val isShort = projectedRemaining < -0.5
                val walletAccent = if (isShort) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.tertiary
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = walletAccent.copy(alpha = 0.11f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, walletAccent.copy(alpha = 0.45f), MaterialTheme.shapes.medium)
                        .testTag("review_staff_eceran_reconciliation_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AccountBalanceWallet,
                                contentDescription = "Kas Eceran Karyawan",
                                tint = walletAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "COCOKKAN KAS ECERAN KARYAWAN",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = walletAccent
                            )
                        }
                        DraftMetricLine(
                            label = staffWallet.account.displayTitle(),
                            value = Formatters.formatRupiah(staffWallet.currentBalance),
                            bold = true
                        )
                        if (draft.cashPaid > 0.5) {
                            DraftMetricLine(
                                label = "Tunai Draf Eceran Ini",
                                value = "- ${Formatters.formatRupiah(draft.cashPaid)}",
                                valueColor = MaterialTheme.colorScheme.error
                            )
                            HorizontalDivider(color = walletAccent.copy(alpha = 0.25f))
                            DraftMetricLine(
                                label = "Estimasi Sisa Pegangan",
                                value = Formatters.formatRupiah(projectedRemaining),
                                bold = true,
                                valueColor = walletAccent
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = deductFromStaffWallet,
                                    onClick = { deductFromStaffWallet = true },
                                    label = {
                                        Text(
                                            text = "Potong Kas Karyawan",
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("review_payout_staff_wallet_chip")
                                )
                                FilterChip(
                                    selected = !deductFromStaffWallet,
                                    onClick = { deductFromStaffWallet = false },
                                    label = {
                                        Text(
                                            text = "Potong ${defaultCashAccount?.account?.name ?: "Kas Admin"}",
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("review_payout_admin_cash_chip")
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val chosenCashId = when {
                        draft.cashPaid <= 0.5 -> null
                        deductFromStaffWallet && staffWallet != null -> staffWallet.account.id
                        else -> defaultCashAccount?.account?.id
                    }
                    onApproveEceran(chosenCashId)
                },
                enabled = !isApprovingEceran,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("review_approve_eceran_button")
            ) {
                if (isApprovingEceran) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Menyetujui...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Setujui ke Buku Besar", fontWeight = FontWeight.Bold)
                }
            }
            OutlinedButton(
                onClick = onEditEceranInForm,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("review_edit_eceran_form_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Ubah Dulu di Nota Eceran", fontWeight = FontWeight.SemiBold)
            }
        }

        StaffDraftKind.NOTA_30 -> {
            if (weighingOnlyMode) {
                Button(
                    onClick = onSaveToWeighingRecords,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("draft_save_weighing_record_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Simpan ke Riwayat Timbang (Tanpa Buku Besar)", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = onProcessNota30Purchase,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("draft_process_nota30_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Speed,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Proses ke Nota Beli 30", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onSaveToWeighingRecords,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("draft_save_weighing_record_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Simpan ke Riwayat Timbang (Tanpa Buku Besar)", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        StaffDraftKind.NOTA_300 -> {
            if (weighingOnlyMode) {
                Button(
                    onClick = onSaveToWeighingRecords,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("draft_save_weighing_record_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Simpan ke Riwayat Timbang (Tanpa Buku Besar)", fontWeight = FontWeight.Bold)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onProcessNota300Purchase,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("draft_process_purchase_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Scale,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ke Pembelian", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Button(
                        onClick = onProcessAsSale,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("draft_process_sale_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PointOfSale,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ke Penjualan", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                OutlinedButton(
                    onClick = onSaveToWeighingRecords,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("draft_save_weighing_record_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Simpan ke Riwayat Timbang (Tanpa Buku Besar)", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    Button(
        onClick = onPrintSlip,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = MaterialTheme.colorScheme.onSecondary
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("draft_detail_print_button")
    ) {
        Icon(
            imageVector = Icons.Filled.Print,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (kind == StaffDraftKind.ECERAN) {
                "Print Nota Eceran (RawBT / Sistem)"
            } else {
                "Print Slip Timbang (RawBT / Sistem)"
            },
            fontWeight = FontWeight.Bold
        )
    }

    Button(
        onClick = onSharePng,
        colors = ButtonDefaults.buttonColors(
            containerColor = WhatsAppGreen,
            contentColor = Color(0xFF042612)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("draft_detail_share_png_button")
    ) {
        Icon(
            imageVector = Icons.Filled.Image,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (kind == StaffDraftKind.ECERAN) {
                "Bagikan Gambar Nota ke WhatsApp"
            } else {
                "Bagikan Gambar Slip ke WhatsApp"
            },
            fontWeight = FontWeight.Bold
        )
    }

    OutlinedButton(
        onClick = onDeleteDraft,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .testTag("draft_detail_delete_button")
    ) {
        Icon(
            imageVector = Icons.Filled.DeleteOutline,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("Tolak & Hapus")
    }
}

@Composable
private fun StaffEditDiffCard(
    diffReport: StaffEditDiffReport,
    draft: WeighingDraft
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.52f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, MaterialTheme.colorScheme.error, MaterialTheme.shapes.medium)
            .testTag("admin_staff_edit_diff_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.HistoryEdu,
                    contentDescription = "Audit Edit Karyawan",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PERUBAHAN OLEH KARYAWAN (ISIAN AWAL VS EDITAN)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.error
                    )
                    val editMeta = buildList {
                        if (draft.editedAtMillis > 0L) add(Formatters.formatDateTime(draft.editedAtMillis))
                        if (draft.editedByDeviceName.isNotBlank()) add(draft.editedByDeviceName)
                    }.joinToString(" • ")
                    if (editMeta.isNotEmpty()) {
                        Text(
                            text = "Diedit pada: $editMeta",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            if (!diffReport.hasAnyDifference) {
                Text(
                    text = "Karyawan menekan Edit dan menyimpan ulang nota ini, namun seluruh nilai akhirnya sama dengan isian awal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            } else {
                if (diffReport.fieldChanges.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        diffReport.fieldChanges.forEach { change ->
                            StaffFieldChangeRow(change)
                        }
                    }
                }

                if (diffReport.cellChanges.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.error.copy(alpha = 0.3f))
                    Text(
                        text = "PERUBAHAN KOTAK TIMBANGAN (${diffReport.cellChanges.size} KOTAK)",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        diffReport.cellChanges.forEach { cellChange ->
                            StaffCellChangeRow(cellChange)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StaffFieldChangeRow(change: StaffFieldChange) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = change.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!change.deltaText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = change.deltaText,
                            style = TabularNumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Awal: ${change.beforeText}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "→",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = "Editan: ${change.afterText}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun StaffCellChangeRow(change: StaffWeightCellChange) {
    val beforeText = change.beforeWeightKg?.let { Formatters.formatKg(it) } ?: "(kosong)"
    val afterText = change.afterWeightKg?.let { Formatters.formatKg(it) } ?: "(dihapus)"
    val deltaKg = (change.afterWeightKg ?: 0.0) - (change.beforeWeightKg ?: 0.0)
    val sign = if (deltaKg >= 0.0) "+" else "-"
    val deltaText = "$sign${Formatters.formatKg(kotlin.math.abs(deltaKg))}"

    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Kotak #${change.boxNumber}",
                style = TabularNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$beforeText → $afterText ($deltaText)",
                style = TabularNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun DraftMetricLine(
    label: String,
    value: String,
    bold: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = TabularNumericStyle.copy(
                fontSize = if (bold) 15.sp else 13.sp,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
            ),
            color = valueColor
        )
    }
}
