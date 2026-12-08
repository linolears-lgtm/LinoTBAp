package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.example.data.model.SyncedWeighingDraft
import com.example.data.model.UiState
import com.example.data.model.WeighingDraft
import com.example.domain.Formatters
import com.example.ui.components.PrintReceiptOptionsDialog
import com.example.ui.screens.riwayat.EmptyDetailPanePlaceholder
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.WhatsAppGreen
import com.example.util.ReceiptExporter
import com.example.util.ThermalReceiptPrinter
import com.example.viewmodel.AppViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DraftQueueScreen(
    appViewModel: AppViewModel,
    onNavigateBack: () -> Unit,
    onProcessAsPurchase: (WeighingDraft) -> Unit,
    onProcessAsSale: (WeighingDraft) -> Unit
) {
    val context = LocalContext.current
    val adaptive = LocalAdaptiveLayout.current
    val draftsState by appViewModel.weighingDraftsState.collectAsStateWithLifecycle()
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()
    val statusBanner by appViewModel.statusBanner.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedDraftKey by remember { mutableStateOf<String?>(null) }
    var dialogDraft by remember { mutableStateOf<SyncedWeighingDraft?>(null) }
    var pendingPrintDraft by remember { mutableStateOf<WeighingDraft?>(null) }
    var pendingDeleteDraft by remember { mutableStateOf<WeighingDraft?>(null) }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            appViewModel.clearStatusBanner()
        }
    }

    val draftList = (draftsState as? UiState.Success)?.data.orEmpty()

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Antrean Draf Timbang 300",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${draftList.size} draf menunggu diproses Admin ke Pembelian / Penjualan",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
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
                    if (state.data.isEmpty()) {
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
                                text = "Antrean Draf Kosong",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Hasil timbangan 300 yang dicatat karyawan akan masuk ke sini secara real-time untuk Anda lengkapi potongan lanjutan & harganya.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (adaptive.useListDetail) {
                        val activeDraft = state.data.firstOrNull { draftKey(it) == selectedDraftKey }
                            ?: state.data.firstOrNull()
                        val activeKey = activeDraft?.let { draftKey(it) }

                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(0.45f)
                                    .fillMaxHeight(),
                                contentPadding = PaddingValues(bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(
                                    items = state.data,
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
                                    .weight(0.55f)
                                    .fillMaxHeight()
                            ) {
                                if (activeDraft != null) {
                                    DraftDetailPane(
                                        item = activeDraft,
                                        profile = businessProfile,
                                        isAdminActionsVisible = true,
                                        onProcessAsPurchase = { onProcessAsPurchase(activeDraft.draft) },
                                        onProcessAsSale = { onProcessAsSale(activeDraft.draft) },
                                        onPrintSlip = { pendingPrintDraft = activeDraft.draft },
                                        onSharePng = {
                                            ReceiptExporter.shareDraftReceiptPngToWhatsApp(
                                                context,
                                                activeDraft.draft,
                                                businessProfile
                                            )
                                        },
                                        onShareText = {
                                            ReceiptExporter.shareDraftTextToWhatsApp(
                                                context,
                                                activeDraft.draft,
                                                businessProfile
                                            )
                                        },
                                        onDeleteDraft = { pendingDeleteDraft = activeDraft.draft }
                                    )
                                } else {
                                    EmptyDetailPanePlaceholder(
                                        title = "Pilih Draf Timbangan",
                                        subtitle = "Ketuk salah satu draf di sebelah kiri untuk melihat rincian timbangan dan memprosesnya."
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
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(
                                items = state.data,
                                key = { draftKey(it) }
                            ) { syncedItem ->
                                WeighingDraftCard(
                                    item = syncedItem,
                                    isSelected = false,
                                    onClick = {
                                        selectedDraftKey = draftKey(syncedItem)
                                        dialogDraft = syncedItem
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

    val activeDialogDraft = if (!adaptive.useListDetail) dialogDraft else null
    if (activeDialogDraft != null) {
        DraftDetailDialog(
            item = activeDialogDraft,
            profile = businessProfile,
            isAdminActionsVisible = true,
            onDismiss = { dialogDraft = null },
            onProcessAsPurchase = {
                dialogDraft = null
                onProcessAsPurchase(activeDialogDraft.draft)
            },
            onProcessAsSale = {
                dialogDraft = null
                onProcessAsSale(activeDialogDraft.draft)
            },
            onPrintSlip = { pendingPrintDraft = activeDialogDraft.draft },
            onSharePng = {
                ReceiptExporter.shareDraftReceiptPngToWhatsApp(context, activeDialogDraft.draft, businessProfile)
            },
            onShareText = {
                ReceiptExporter.shareDraftTextToWhatsApp(context, activeDialogDraft.draft, businessProfile)
            },
            onDeleteDraft = {
                dialogDraft = null
                pendingDeleteDraft = activeDialogDraft.draft
            }
        )
    }

    val printDraft = pendingPrintDraft
    if (printDraft != null) {
        PrintReceiptOptionsDialog(
            title = "Print Slip Timbang 300",
            onExportToRawBtApp = {
                ThermalReceiptPrinter.exportDraftImageToSystem(context, printDraft, businessProfile)
            },
            onPrintViaSystemService = {
                ThermalReceiptPrinter.printDraftViaAndroidService(context, printDraft, businessProfile)
            },
            onDismiss = { pendingPrintDraft = null }
        )
    }

    val deleteTarget = pendingDeleteDraft
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteDraft = null },
            title = { Text("Hapus Draf Timbangan?") },
            text = {
                Text(
                    "Draf timbangan untuk \"${deleteTarget.partyName}\" (${deleteTarget.commodityName}, ${Formatters.formatKg(deleteTarget.grossWeightKg)}) akan dihapus permanen dari antrean."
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
    val syncColor = if (item.pendingSync) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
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
            .border(if (isSelected) 2.dp else 1.dp, borderColor, MaterialTheme.shapes.large)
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = Formatters.formatDateTime(draft.weighingDateMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "Draf 300",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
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
                            contentDescription = "Cetak Slip Timbangan",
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
                        text = "${draft.commodityName} • ${draft.weights.size} kotak • ${draft.sackCount} krg",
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
                    Text(
                        text = Formatters.formatKg(draft.netAfterSackKg),
                        style = TabularNumericStyle.copy(fontSize = 16.sp),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (draft.autoSackDeductionKg > 0.0) "Pasca Karung" else "Bruto",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                if (draft.autoSackDeductionKg > 0.0) {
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
fun DraftDetailPane(
    item: SyncedWeighingDraft,
    profile: BusinessProfile,
    isAdminActionsVisible: Boolean,
    onProcessAsPurchase: () -> Unit = {},
    onProcessAsSale: () -> Unit = {},
    onPrintSlip: () -> Unit,
    onSharePng: () -> Unit,
    onShareText: () -> Unit,
    onDeleteDraft: () -> Unit = {}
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DraftDetailContent(
                item = item,
                profile = profile,
                isAdminActionsVisible = isAdminActionsVisible,
                onProcessAsPurchase = onProcessAsPurchase,
                onProcessAsSale = onProcessAsSale,
                onPrintSlip = onPrintSlip,
                onSharePng = onSharePng,
                onShareText = onShareText,
                onDeleteDraft = onDeleteDraft
            )
        }
    }
}

@Composable
fun DraftDetailDialog(
    item: SyncedWeighingDraft,
    profile: BusinessProfile,
    isAdminActionsVisible: Boolean,
    onDismiss: () -> Unit,
    onProcessAsPurchase: () -> Unit = {},
    onProcessAsSale: () -> Unit = {},
    onPrintSlip: () -> Unit,
    onSharePng: () -> Unit,
    onShareText: () -> Unit,
    onDeleteDraft: () -> Unit = {}
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = item.draft.partyName,
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "${item.draft.commodityName} • ${Formatters.formatDateTime(item.draft.weighingDateMillis)}",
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
                DraftDetailContent(
                    item = item,
                    profile = profile,
                    isAdminActionsVisible = isAdminActionsVisible,
                    onProcessAsPurchase = onProcessAsPurchase,
                    onProcessAsSale = onProcessAsSale,
                    onPrintSlip = onPrintSlip,
                    onSharePng = onSharePng,
                    onShareText = onShareText,
                    onDeleteDraft = onDeleteDraft
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}

@Composable
private fun DraftDetailContent(
    item: SyncedWeighingDraft,
    profile: BusinessProfile,
    isAdminActionsVisible: Boolean,
    onProcessAsPurchase: () -> Unit,
    onProcessAsSale: () -> Unit,
    onPrintSlip: () -> Unit,
    onSharePng: () -> Unit,
    onShareText: () -> Unit,
    onDeleteDraft: () -> Unit
) {
    val draft = item.draft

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
                text = "${profile.businessName.ifBlank { "Nota Timbang" }} • SLIP TIMBANG 300 (DRAF)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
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

    // Weighing Summary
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

    // Weighing box grid preview (3 columns)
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

    if (isAdminActionsVisible) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = "PROSES DRAF MENJADI TRANSAKSI (ADMIN)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onProcessAsPurchase,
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
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    // Weighing-only Print & WhatsApp Export (available to both Admin and Staff Read-Only)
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
        Text("Print Slip Timbang (RawBT / Sistem)", fontWeight = FontWeight.Bold)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = onSharePng,
            colors = ButtonDefaults.buttonColors(
                containerColor = WhatsAppGreen,
                contentColor = Color(0xFF042612)
            ),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("draft_detail_share_png_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Image,
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("WA Gambar", fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        OutlinedButton(
            onClick = onShareText,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("draft_detail_share_text_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Share,
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("WA Teks", fontSize = 13.sp)
        }
    }

    if (isAdminActionsVisible) {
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
            Text("Hapus Draf")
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
