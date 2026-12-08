package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.SyncedTransaction
import com.example.data.model.UiState
import com.example.domain.Formatters
import com.example.ui.components.AdminPinUnlockDialog
import com.example.ui.components.PrintReceiptOptionsDialog
import com.example.ui.screens.riwayat.EmptyDetailPanePlaceholder
import com.example.ui.screens.riwayat.TransactionDetailDialog
import com.example.ui.screens.riwayat.TransactionDetailPane
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.util.ReceiptExporter
import com.example.util.ThermalReceiptPrinter
import com.example.viewmodel.AppViewModel
import com.example.viewmodel.NotaViewModel
import java.util.Calendar

@Composable
fun StaffLockedFlow(
    appViewModel: AppViewModel,
    nota30ViewModel: NotaViewModel
) {
    var showTodayHistory by remember { mutableStateOf(false) }
    var showPinUnlockDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = showTodayHistory) {
        showTodayHistory = false
    }

    if (showTodayHistory) {
        StaffTodayHistoryScreen(
            appViewModel = appViewModel,
            onNavigateBack = { showTodayHistory = false },
            onRequestAdminUnlock = { showPinUnlockDialog = true }
        )
    } else {
        NotaTimbangScreen(
            appViewModel = appViewModel,
            notaViewModel = nota30ViewModel,
            onNavigateBack = { /* Locked to Nota 30 in Karyawan mode */ },
            isStaffLockedMode = true,
            onOpenStaffTodayHistory = { showTodayHistory = true },
            onRequestAdminUnlock = { showPinUnlockDialog = true }
        )
    }

    if (showPinUnlockDialog) {
        AdminPinUnlockDialog(
            onDismiss = { showPinUnlockDialog = false },
            onVerifyPin = { pin, onSuccess, onError ->
                appViewModel.verifyAdminPinAndUnlockCurrentDevice(
                    enteredPin = pin,
                    onSuccess = onSuccess,
                    onError = onError
                )
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StaffTodayHistoryScreen(
    appViewModel: AppViewModel,
    onNavigateBack: () -> Unit,
    onRequestAdminUnlock: () -> Unit
) {
    val context = LocalContext.current
    val adaptive = LocalAdaptiveLayout.current
    val transactionsState by appViewModel.transactionsState.collectAsStateWithLifecycle()
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()

    var selectedPurchaseKey by remember { mutableStateOf<String?>(null) }
    var dialogPurchase by remember { mutableStateOf<SyncedTransaction?>(null) }
    var pendingPrintPurchase by remember { mutableStateOf<SyncedTransaction?>(null) }

    val (startOfTodayMillis, endOfTodayMillis) = remember {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, 1)
        val end = cal.timeInMillis
        start to end
    }

    val todayTransactions = remember(transactionsState, startOfTodayMillis, endOfTodayMillis) {
        val all = (transactionsState as? UiState.Success)?.data.orEmpty()
        all.filter { synced ->
            val ts = synced.transaction.transactionDateMillis
            ts in startOfTodayMillis until endOfTodayMillis
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Riwayat Hari Ini",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${todayTransactions.size} nota hari ini • Mode Karyawan (Cetak Ulang)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("staff_history_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali ke Nota 30"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onRequestAdminUnlock,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("staff_history_unlock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LockOpen,
                            contentDescription = "Buka Akses Admin (PIN)",
                            tint = MaterialTheme.colorScheme.secondary
                        )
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
            when (val state = transactionsState) {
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
                    if (todayTransactions.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Belum Ada Nota Hari Ini",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Nota timbang yang Anda simpan hari ini akan tampil di sini untuk dicetak ulang.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (adaptive.useListDetail) {
                        val activePurchase = todayTransactions.firstOrNull { staffTxKey(it) == selectedPurchaseKey }
                            ?: todayTransactions.firstOrNull()
                        val activeKey = activePurchase?.let { staffTxKey(it) }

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
                                    items = todayTransactions,
                                    key = { staffTxKey(it) }
                                ) { syncedItem ->
                                    val key = staffTxKey(syncedItem)
                                    StaffTodayHistoryCard(
                                        item = syncedItem,
                                        isSelected = key == activeKey,
                                        onClick = { selectedPurchaseKey = key },
                                        onReprintClick = { pendingPrintPurchase = syncedItem }
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(0.55f)
                                    .fillMaxHeight()
                            ) {
                                if (activePurchase != null) {
                                    TransactionDetailPane(
                                        item = activePurchase,
                                        profile = businessProfile,
                                        onPrintNota = { pendingPrintPurchase = activePurchase },
                                        onSharePng = {
                                            ReceiptExporter.shareReceiptPngToWhatsApp(
                                                context,
                                                activePurchase.transaction,
                                                businessProfile
                                            )
                                        },
                                        onShareText = {
                                            ReceiptExporter.shareTextToWhatsApp(
                                                context,
                                                activePurchase.transaction,
                                                businessProfile
                                            )
                                        },
                                        onDeleteClick = {},
                                        canDelete = false
                                    )
                                } else {
                                    EmptyDetailPanePlaceholder(
                                        title = "Pilih Nota Hari Ini",
                                        subtitle = "Ketuk salah satu nota di sebelah kiri untuk melihat rincian dan cetak ulang."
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
                                items = todayTransactions,
                                key = { staffTxKey(it) }
                            ) { syncedItem ->
                                StaffTodayHistoryCard(
                                    item = syncedItem,
                                    isSelected = false,
                                    onClick = {
                                        selectedPurchaseKey = staffTxKey(syncedItem)
                                        dialogPurchase = syncedItem
                                    },
                                    onReprintClick = { pendingPrintPurchase = syncedItem }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val detailPurchase = if (!adaptive.useListDetail) dialogPurchase else null
    if (detailPurchase != null) {
        TransactionDetailDialog(
            item = detailPurchase,
            profile = businessProfile,
            onDismiss = { dialogPurchase = null },
            onPrintNota = { pendingPrintPurchase = detailPurchase },
            onSharePng = {
                ReceiptExporter.shareReceiptPngToWhatsApp(context, detailPurchase.transaction, businessProfile)
            },
            onShareText = {
                ReceiptExporter.shareTextToWhatsApp(context, detailPurchase.transaction, businessProfile)
            },
            onDeleteClick = {},
            canDelete = false
        )
    }

    val printPurchase = pendingPrintPurchase
    if (printPurchase != null) {
        PrintReceiptOptionsDialog(
            title = "Print Ulang Nota Timbang",
            onExportToRawBtApp = {
                ThermalReceiptPrinter.exportPurchaseImageToSystem(context, printPurchase.transaction, businessProfile)
            },
            onPrintViaSystemService = {
                ThermalReceiptPrinter.printPurchaseViaAndroidService(context, printPurchase.transaction, businessProfile)
            },
            onDismiss = { pendingPrintPurchase = null }
        )
    }
}

private fun staffTxKey(item: SyncedTransaction): String =
    item.transaction.id.ifBlank { "${item.transaction.transactionDateMillis}_${item.transaction.sellerName}" }

@Composable
private fun StaffTodayHistoryCard(
    item: SyncedTransaction,
    isSelected: Boolean,
    onClick: () -> Unit,
    onReprintClick: () -> Unit
) {
    val tx = item.transaction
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
            .testTag("staff_today_history_card")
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
                        text = Formatters.formatDateTime(tx.transactionDateMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = "Nota ${tx.gridCapacity}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.secondary,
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
                        onClick = onReprintClick,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("staff_reprint_item_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Print,
                            contentDescription = "Cetak Ulang Nota",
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
                        text = tx.sellerName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${tx.commodityName} • ${tx.weights.size} kotak • ${tx.sackCount} krg",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Formatters.formatRupiah(tx.totalPrice),
                        style = TabularNumericStyle.copy(fontSize = 16.sp),
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (tx.unpaidAmount > 0.5) {
                        Text(
                            text = "Hutang ${Formatters.formatRupiah(tx.unpaidAmount)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Bruto: ${Formatters.formatKg(tx.grossWeightKg)}",
                    style = TabularNumericStyle.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Netto: ${Formatters.formatKg(tx.netWeightKg)}",
                    style = TabularNumericStyle.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "@ ${Formatters.formatRupiah(tx.pricePerKg)}",
                    style = TabularNumericStyle.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
