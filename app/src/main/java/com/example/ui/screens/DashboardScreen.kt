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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.heightIn
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AppWidgetRegistry
import com.example.data.model.CashJournalType
import com.example.data.model.PaymentMethod
import com.example.data.model.SubscriptionUiState
import com.example.data.model.UiState
import com.example.data.model.WidgetHostTarget
import com.example.data.model.WorkspaceLayoutConfig
import com.example.domain.Formatters
import com.example.ui.components.AddOnWidgetCardContent
import com.example.ui.components.AdminPinSetupReminderDialog
import com.example.ui.components.LocalWorkspaceLayout
import com.example.ui.components.NewWidgetDiscoveryBanner
import com.example.ui.components.ReadOnlySubscriptionBanner
import com.example.ui.components.ScaledWidgetSlot
import com.example.ui.components.SetAdminPinDialog
import com.example.ui.screens.ledger.CashJournalEntryDialog
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.viewmodel.AppViewModel
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton

@Composable
fun DashboardScreen(
    appViewModel: AppViewModel,
    userDisplayName: String?,
    userEmail: String?,
    onNavigateToNota30: () -> Unit,
    onNavigateToNotaEceran: () -> Unit,
    onNavigateToNota300: () -> Unit,
    onNavigateToDraftQueue: () -> Unit,
    onNavigateToSales: () -> Unit,
    onNavigateToExpenses: () -> Unit,
    onNavigateToBukuBesar: () -> Unit,
    onNavigateToNonOperational: () -> Unit = { onNavigateToBukuBesar() },
    onNavigateToCashMutation: (PaymentMethod) -> Unit = { onNavigateToBukuBesar() },
    onNavigateToCustomers: () -> Unit,
    onNavigateToReceivableList: () -> Unit,
    onNavigateToPayableList: () -> Unit,
    onNavigateToRiwayat: () -> Unit,
    onNavigateToHistoricalSummary: () -> Unit,
    onNavigateToSettings: (Int) -> Unit,
    onNavigateToWeighingRecords: () -> Unit = {},
    onNavigateToOrderIntercom: () -> Unit = {},
    subscriptionState: SubscriptionUiState = SubscriptionUiState(),
    onOpenPaywall: () -> Unit = {},
    showStoreSwitchButton: Boolean = false,
    onSwitchToStoreMode: () -> Unit = {},
    isVoiceHandsFreeActive: Boolean = false,
    onToggleVoiceHandsFree: () -> Unit = {},
    onSignOutConfirmed: () -> Unit
) {
    val isOnline by appViewModel.isOnline.collectAsStateWithLifecycle()
    val pendingSyncCount by appViewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val pendingDraftCount by appViewModel.pendingDraftCount.collectAsStateWithLifecycle()
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()
    val weighingOnlyMode by appViewModel.weighingOnlyMode.collectAsStateWithLifecycle()
    val weighingRecordsState by appViewModel.weighingRecordsState.collectAsStateWithLifecycle()
    val staffMembers by appViewModel.staffMembers.collectAsStateWithLifecycle()
    val myDownlineLinks by appViewModel.myDownlineLinks.collectAsStateWithLifecycle()
    val transactionsState by appViewModel.transactionsState.collectAsStateWithLifecycle()
    val salesState by appViewModel.salesState.collectAsStateWithLifecycle()
    val expensesState by appViewModel.expensesState.collectAsStateWithLifecycle()
    val financialSummary by appViewModel.financialSummary.collectAsStateWithLifecycle()
    val multiAccountSnapshot by appViewModel.multiAccountSnapshot.collectAsStateWithLifecycle()
    val partySummaries by appViewModel.partySummaries.collectAsStateWithLifecycle()
    val commodityConfigs by appViewModel.commodityConfigs.collectAsStateWithLifecycle()
    val registeredDevices by appViewModel.registeredDevices.collectAsStateWithLifecycle()
    val deviceAccessState by appViewModel.deviceAccessState.collectAsStateWithLifecycle()
    val driveSyncConfig by appViewModel.driveSyncConfig.collectAsStateWithLifecycle()
    val totalTransactionCount by appViewModel.totalTransactionCount.collectAsStateWithLifecycle()
    val shouldShowSheetsSyncReminder by appViewModel.shouldShowSheetsSyncReminder.collectAsStateWithLifecycle()
    val statusBanner by appViewModel.statusBanner.collectAsStateWithLifecycle()
    val commodityStocks by appViewModel.commodityStocks.collectAsStateWithLifecycle()
    val unseenAddOnWidgets by appViewModel.unseenAddOnWidgets.collectAsStateWithLifecycle()
    val workspaceLayout = LocalWorkspaceLayout.current

    val snackbarHostState = remember { SnackbarHostState() }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showSetAdminPinDialog by remember { mutableStateOf(false) }
    var showStaffPairingDialog by remember { mutableStateOf(false) }
    var showIncomeOtherDialog by remember { mutableStateOf(false) }
    var dismissedPinReminderThisSession by remember { mutableStateOf(false) }
    var showSheetsGuideDialog by remember { mutableStateOf(false) }
    var dismissedSheetsBannerThisSession by remember { mutableStateOf(false) }

    val shouldPromptPinSetup = deviceAccessState.isInitialized &&
        !deviceAccessState.hasAdminPin &&
        !dismissedPinReminderThisSession &&
        !showSetAdminPinDialog

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            appViewModel.clearStatusBanner()
        }
    }

    val purchaseCount = (transactionsState as? UiState.Success)?.data?.size ?: 0
    val saleCount = (salesState as? UiState.Success)?.data?.size ?: 0
    val expenseCount = (expensesState as? UiState.Success)?.data?.size ?: 0
    val weighingRecordCount = (weighingRecordsState as? UiState.Success)?.data?.size ?: 0
    val activeStaffEmailCount = remember(staffMembers) { staffMembers.count { it.activeMember } }
    val adaptive = LocalAdaptiveLayout.current

    val hbDashboardRows = remember(workspaceLayout, weighingOnlyMode) {
        val hiddenInWeighingOnly = setOf(
            AppWidgetRegistry.HB_CASH_BANK,
            AppWidgetRegistry.HB_CATAT_PENGELUARAN,
            AppWidgetRegistry.HB_CATAT_PEMASUKAN,
            AppWidgetRegistry.HB_PIUTANG_UTANG,
            AppWidgetRegistry.HB_NOTA_ECERAN,
            AppWidgetRegistry.HB_LAPOR_JUALAN,
            AppWidgetRegistry.HB_BUKU_BESAR,
            AppWidgetRegistry.HB_CUSTOMER,
            AppWidgetRegistry.HB_REKAP_HISTORIS
        )
        val filtered = workspaceLayout
            .visibleWidgetsForHost(WidgetHostTarget.DASHBOARD_HASIL_BUMI)
            .filter { spec -> !weighingOnlyMode || spec.widgetId !in hiddenInWeighingOnly }
        WorkspaceLayoutConfig.chunkIntoGridRows(filtered)
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = adaptive.maxContentWidth),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = businessProfile.businessName.ifBlank {
                                    stringResource(id = R.string.default_business_name)
                                },
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = userDisplayName?.takeIf { it.isNotBlank() }
                                    ?: userEmail
                                    ?: "Akun Google Aktif",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showStoreSwitchButton) {
                                FilledTonalButton(
                                    onClick = onSwitchToStoreMode,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("dashboard_switch_to_toko_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Storefront,
                                        contentDescription = "Switch ke Mode Toko",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Toko", fontSize = 12.sp, maxLines = 1)
                                }
                            }
                            FilledTonalIconButton(
                                onClick = onToggleVoiceHandsFree,
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("dashboard_voice_handsfree_btn")
                            ) {
                                Icon(
                                    imageVector = if (isVoiceHandsFreeActive) Icons.Filled.Mic else Icons.Filled.MicOff,
                                    contentDescription = if (isVoiceHandsFreeActive) "Matikan Asisten Suara" else "Aktifkan Asisten Suara",
                                    tint = if (isVoiceHandsFreeActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { showSignOutDialog = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = "Keluar Akun",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Global Read-Only Subscription Banner (Module 1)
                if (subscriptionState.isExpired) {
                    item(key = "dashboard_readonly_banner") {
                        ReadOnlySubscriptionBanner(
                            subscriptionState = subscriptionState,
                            onOpenPaywall = onOpenPaywall
                        )
                    }
                }

                // New Developer Widget Discovery Notification Banner
                if (unseenAddOnWidgets.isNotEmpty()) {
                    item(key = "dashboard_new_widget_banner") {
                        NewWidgetDiscoveryBanner(
                            unseenWidgets = unseenAddOnWidgets,
                            onPlaceWidget = { widgetId, host ->
                                appViewModel.placeAddOnWidget(widgetId, host)
                            },
                            onDismissWidget = { widgetId ->
                                appViewModel.dismissNewWidgetNotification(widgetId)
                            },
                            onOpenLayoutStudio = {
                                onNavigateToSettings(SettingsTab.LAYOUT_STUDIO.index)
                            }
                        )
                    }
                }

                // Educational Google Sheets Sync Reminder (> 100 transactions)
                if (!weighingOnlyMode && shouldShowSheetsSyncReminder && !dismissedSheetsBannerThisSession) {
                    item(key = "dashboard_sheets_sync_reminder") {
                        SheetsSyncReminderBanner(
                            totalTransactions = totalTransactionCount,
                            isDriveConnected = driveSyncConfig.isConnected,
                            onOpenGuide = { showSheetsGuideDialog = true },
                            onSyncNow = { onNavigateToSettings(SettingsTab.DATA_BACKUP.index) },
                            onDismiss = { dismissedSheetsBannerThisSession = true }
                        )
                    }
                }

                // Dynamic User-Customizable Dashboard Grid (order, width span, scale, visibility + Add-On widgets)
                hbDashboardRows.forEachIndexed { rowIdx, rowWidgets ->
                    val rowKey = "hb_row_${rowIdx}_" + rowWidgets.joinToString("_") { it.widgetId }
                    item(key = rowKey) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            rowWidgets.forEach { spec ->
                                ScaledWidgetSlot(
                                    sizeScale = spec.sizeScale,
                                    modifier = Modifier.weight(spec.span.units.toFloat())
                                ) {
                                    when (spec.widgetId) {
                                        AppWidgetRegistry.HB_SYNC_STATUS -> {
                                            StatusConnectivityCard(
                                                isOnline = isOnline,
                                                pendingSyncCount = pendingSyncCount
                                            )
                                        }

                                        AppWidgetRegistry.HB_WEIGHING_ONLY -> {
                                            val accent = if (weighingOnlyMode) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
                                            Surface(
                                                shape = MaterialTheme.shapes.large,
                                                color = if (weighingOnlyMode) {
                                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.13f)
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainer
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .border(1.dp, accent.copy(alpha = if (weighingOnlyMode) 0.55f else 0.7f), MaterialTheme.shapes.large)
                                                    .testTag("dashboard_weighing_only_card")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Scale,
                                                        contentDescription = "Mode Timbang Saja",
                                                        tint = if (weighingOnlyMode) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Mode Timbang Saja",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Text(
                                                            text = if (weighingOnlyMode) {
                                                                "Aktif • Eceran, Buku Besar, Keuangan & Penjualan disembunyikan."
                                                            } else {
                                                                "Sembunyikan Eceran, Buku Besar & Keuangan bila hanya ingin menimbang."
                                                            },
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Switch(
                                                        checked = weighingOnlyMode,
                                                        onCheckedChange = { appViewModel.toggleWeighingOnlyMode(it) },
                                                        modifier = Modifier.testTag("dashboard_weighing_only_switch")
                                                    )
                                                }
                                            }
                                        }

                                        AppWidgetRegistry.HB_CASH_BANK -> {
                                            val cashSub = "${financialSummary.cashAccountCount} akun • Ketuk rincian"
                                            val bankSub = "${financialSummary.bankAccountCount} bank • Ketuk rincian"
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                if (adaptive.isMediumOrLarger) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        DebtDashboardTile(
                                                            title = "KAS TUNAI",
                                                            subtitle = cashSub,
                                                            amount = financialSummary.currentCashBalance,
                                                            icon = Icons.Filled.Payments,
                                                            accent = if (financialSummary.currentCashBalance < 0.0) {
                                                                MaterialTheme.colorScheme.error
                                                            } else {
                                                                MaterialTheme.colorScheme.primary
                                                            },
                                                            tag = "dashboard_cash_strip",
                                                            onClick = { onNavigateToCashMutation(PaymentMethod.CASH) },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        DebtDashboardTile(
                                                            title = "KAS BANK",
                                                            subtitle = bankSub,
                                                            amount = financialSummary.currentBankBalance,
                                                            icon = Icons.Filled.AccountBalance,
                                                            accent = if (financialSummary.currentBankBalance < 0.0) {
                                                                MaterialTheme.colorScheme.error
                                                            } else {
                                                                MaterialTheme.colorScheme.tertiary
                                                            },
                                                            tag = "dashboard_bank_strip",
                                                            onClick = { onNavigateToCashMutation(PaymentMethod.BANK) },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                } else {
                                                    Surface(
                                                        shape = MaterialTheme.shapes.large,
                                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(MaterialTheme.shapes.large)
                                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Column(
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .clickable { onNavigateToCashMutation(PaymentMethod.CASH) }
                                                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                                                    .testTag("dashboard_cash_strip")
                                                            ) {
                                                                Row(
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                                ) {
                                                                    Icon(
                                                                        imageVector = Icons.Filled.Payments,
                                                                        contentDescription = null,
                                                                        tint = MaterialTheme.colorScheme.primary,
                                                                        modifier = Modifier.size(15.dp)
                                                                    )
                                                                    Text(
                                                                        text = "KAS TUNAI",
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                    )
                                                                }
                                                                Spacer(modifier = Modifier.height(3.dp))
                                                                Text(
                                                                    text = Formatters.formatRupiah(financialSummary.currentCashBalance),
                                                                    style = TabularNumericStyle.copy(fontSize = 15.sp),
                                                                    color = if (financialSummary.currentCashBalance < 0.0) {
                                                                        MaterialTheme.colorScheme.error
                                                                    } else {
                                                                        MaterialTheme.colorScheme.primary
                                                                    },
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                Text(
                                                                    text = cashSub,
                                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                            Column(
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .clickable { onNavigateToCashMutation(PaymentMethod.BANK) }
                                                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                                                    .testTag("dashboard_bank_strip")
                                                            ) {
                                                                Row(
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                                ) {
                                                                    Icon(
                                                                        imageVector = Icons.Filled.AccountBalance,
                                                                        contentDescription = null,
                                                                        tint = MaterialTheme.colorScheme.tertiary,
                                                                        modifier = Modifier.size(15.dp)
                                                                    )
                                                                    Text(
                                                                        text = "KAS BANK",
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                    )
                                                                }
                                                                Spacer(modifier = Modifier.height(3.dp))
                                                                Text(
                                                                    text = Formatters.formatRupiah(financialSummary.currentBankBalance),
                                                                    style = TabularNumericStyle.copy(fontSize = 15.sp),
                                                                    color = if (financialSummary.currentBankBalance < 0.0) {
                                                                        MaterialTheme.colorScheme.error
                                                                    } else {
                                                                        MaterialTheme.colorScheme.tertiary
                                                                    },
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                Text(
                                                                    text = bankSub,
                                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                    }
                                                }

                                                if (financialSummary.staffEceranCount > 0) {
                                                    Surface(
                                                        shape = MaterialTheme.shapes.medium,
                                                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.11f),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(MaterialTheme.shapes.medium)
                                                            .border(
                                                                1.dp,
                                                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f),
                                                                MaterialTheme.shapes.medium
                                                            )
                                                            .clickable { onNavigateToCashMutation(PaymentMethod.CASH) }
                                                            .testTag("dashboard_staff_eceran_strip")
                                                    ) {
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(horizontal = 12.dp, vertical = 7.dp),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Text(
                                                                text = "Kas Eceran Karyawan (${financialSummary.staffEceranCount} staf)",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = MaterialTheme.colorScheme.secondary
                                                            )
                                                            Text(
                                                                text = Formatters.formatRupiah(financialSummary.staffEceranBalance),
                                                                style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                                                color = if (financialSummary.staffEceranBalance < 0.0) {
                                                                    MaterialTheme.colorScheme.error
                                                                } else {
                                                                    MaterialTheme.colorScheme.secondary
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        AppWidgetRegistry.HB_CATAT_PENGELUARAN -> {
                                            SlimRedActionStrip(
                                                title = "Catat Pengeluaran",
                                                subtitle = "Catat gaji, bensin & biaya operasional harian",
                                                badgeText = "$expenseCount beban",
                                                icon = Icons.Filled.ReceiptLong,
                                                tag = "menu_expenses_card",
                                                onClick = onNavigateToExpenses
                                            )
                                        }

                                        AppWidgetRegistry.HB_CATAT_PEMASUKAN -> {
                                            SlimGreenActionStrip(
                                                title = "Catat Pemasukan",
                                                subtitle = "Catat bunga bank, bonus, jasa giro & pemasukan kas/bank lainnya",
                                                badgeText = if (financialSummary.totalOtherIncome > 0.5) {
                                                    Formatters.formatRupiah(financialSummary.totalOtherIncome)
                                                } else {
                                                    "Bunga / Bonus"
                                                },
                                                icon = Icons.Filled.Savings,
                                                tag = "dashboard_catat_pemasukan_button",
                                                onClick = { showIncomeOtherDialog = true }
                                            )
                                        }

                                        AppWidgetRegistry.HB_PIUTANG_UTANG -> {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                DebtDashboardTile(
                                                    title = "TOTAL PIUTANG",
                                                    subtitle = "${financialSummary.activeReceivablePartyCount} orang • Piutang kita",
                                                    amount = financialSummary.totalReceivableFromBuyers,
                                                    icon = Icons.Filled.ArrowDownward,
                                                    accent = MaterialTheme.colorScheme.secondary,
                                                    tag = "dashboard_total_piutang_card",
                                                    onClick = onNavigateToReceivableList,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                DebtDashboardTile(
                                                    title = "TOTAL UTANG",
                                                    subtitle = "${financialSummary.activePayablePartyCount} orang • Utang kita",
                                                    amount = financialSummary.totalPayableToSellers,
                                                    icon = Icons.Filled.ArrowUpward,
                                                    accent = MaterialTheme.colorScheme.error,
                                                    tag = "dashboard_total_utang_card",
                                                    onClick = onNavigateToPayableList,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }

                                        AppWidgetRegistry.HB_NOTA_30 -> {
                                            NotaModeCard(
                                                title = "Nota 30",
                                                subtitle = "30 kotak + suara non-stop",
                                                badge = "30 KOTAK",
                                                icon = Icons.Filled.Speed,
                                                accentColor = MaterialTheme.colorScheme.secondary,
                                                tag = "menu_nota_30_card",
                                                onClick = onNavigateToNota30,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        AppWidgetRegistry.HB_NOTA_ECERAN -> {
                                            NotaModeCard(
                                                title = "Eceran",
                                                subtitle = "1 timbang + kemasan",
                                                badge = "TUNGGAL",
                                                icon = Icons.Filled.ShoppingBag,
                                                accentColor = MaterialTheme.colorScheme.tertiary,
                                                tag = "menu_nota_eceran_card",
                                                onClick = onNavigateToNotaEceran,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        AppWidgetRegistry.HB_NOTA_300 -> {
                                            NotaModeCard(
                                                title = "Nota 300",
                                                subtitle = if (weighingOnlyMode) "300 kotak + suara non-stop" else "300 kotak beli & jual",
                                                badge = "LENGKAP",
                                                icon = Icons.Filled.Scale,
                                                accentColor = MaterialTheme.colorScheme.primary,
                                                tag = "menu_nota_300_card",
                                                onClick = onNavigateToNota300,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        AppWidgetRegistry.HB_REVIEW_KARYAWAN -> {
                                            val hasPending = pendingDraftCount > 0
                                            val accent = if (hasPending) {
                                                MaterialTheme.colorScheme.secondary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                            Surface(
                                                shape = MaterialTheme.shapes.medium,
                                                color = if (hasPending) {
                                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.11f)
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerLow
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(MaterialTheme.shapes.medium)
                                                    .border(
                                                        width = 1.dp,
                                                        color = if (hasPending) {
                                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                                                        } else {
                                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                                        },
                                                        shape = MaterialTheme.shapes.medium
                                                    )
                                                    .clickable(onClick = onNavigateToDraftQueue)
                                                    .testTag("menu_draft_queue_card")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Inbox,
                                                        contentDescription = "Review Karyawan",
                                                        tint = accent,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Review Karyawan",
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = if (hasPending) FontWeight.SemiBold else FontWeight.Medium,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "Review 1-per-1 Nota Eceran, Nota 30 & Nota 300",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Surface(
                                                        shape = RoundedCornerShape(50),
                                                        color = if (hasPending) {
                                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f)
                                                        } else {
                                                            MaterialTheme.colorScheme.surfaceContainerHighest
                                                        }
                                                    ) {
                                                        Text(
                                                            text = if (hasPending) "$pendingDraftCount review" else "0 antrean",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                            fontWeight = if (hasPending) FontWeight.Bold else FontWeight.Medium,
                                                            color = accent,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                        contentDescription = "Buka Review Karyawan",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }

                                        AppWidgetRegistry.HB_LAPOR_JUALAN -> {
                                            RedPrimaryActionBox(
                                                title = "Lapor Jualan",
                                                subtitle = "Catat penjualan, modal stok otomatis, susut & kas masuk",
                                                badgeText = "$saleCount jual",
                                                icon = Icons.Filled.PointOfSale,
                                                tag = "menu_sales_card",
                                                onClick = onNavigateToSales
                                            )
                                        }

                                        AppWidgetRegistry.HB_BUKU_BESAR -> {
                                            MenuNavigationCard(
                                                title = "Buku Besar & Neraca",
                                                description = "Stok komoditas, saldo kas tunai/bank, hutang/piutang, & laporan global",
                                                icon = Icons.Filled.AccountBalanceWallet,
                                                accentColor = MaterialTheme.colorScheme.secondary,
                                                trailingLabel = "Global",
                                                tag = "menu_buku_besar_card",
                                                onClick = onNavigateToBukuBesar
                                            )
                                        }

                                        AppWidgetRegistry.HB_RIWAYAT -> {
                                            if (weighingOnlyMode) {
                                                MenuNavigationCard(
                                                    title = "Riwayat Timbang",
                                                    description = "Arsip penimbangan non-buku besar (tanpa harga/keuangan), filter tanggal & bagikan WA",
                                                    icon = Icons.Filled.FactCheck,
                                                    accentColor = MaterialTheme.colorScheme.primary,
                                                    trailingLabel = "$weighingRecordCount slip",
                                                    tag = "menu_weighing_records_card",
                                                    onClick = onNavigateToWeighingRecords
                                                )
                                            } else {
                                                MenuNavigationCard(
                                                    title = stringResource(id = R.string.menu_riwayat),
                                                    description = "Daftar nota pembelian & penjualan, ekspor ulang struk WA & print",
                                                    icon = Icons.Filled.History,
                                                    accentColor = MaterialTheme.colorScheme.tertiary,
                                                    trailingLabel = "${purchaseCount + saleCount} data",
                                                    tag = "menu_riwayat_card",
                                                    onClick = onNavigateToRiwayat
                                                )
                                            }
                                        }

                                        AppWidgetRegistry.HB_CUSTOMER -> {
                                            CompactPairedMenuCard(
                                                title = "Catatan Customer",
                                                subtitle = "Nasabah, saldo & cicilan",
                                                badge = "${partySummaries.size} orang",
                                                icon = Icons.Filled.People,
                                                accentColor = MaterialTheme.colorScheme.primary,
                                                tag = "menu_customers_card",
                                                onClick = onNavigateToCustomers,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        AppWidgetRegistry.HB_REKAP_HISTORIS -> {
                                            CompactPairedMenuCard(
                                                title = "Rekap Historis",
                                                subtitle = "Filter kg, nasabah & bulan",
                                                badge = "Filter",
                                                icon = Icons.Filled.Analytics,
                                                accentColor = MaterialTheme.colorScheme.secondary,
                                                tag = "menu_historical_summary_card",
                                                onClick = onNavigateToHistoricalSummary,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        AppWidgetRegistry.HB_ORDER_INTERCOM -> {
                                            MenuNavigationCard(
                                                title = "Order & Intercom",
                                                description = "Teruskan gambar nota order tanpa harga (AI/OCR) & panggilan suara 2 arah ke 1 atau banyak karyawan",
                                                icon = Icons.Filled.Campaign,
                                                accentColor = MaterialTheme.colorScheme.secondary,
                                                trailingLabel = "Tim Live",
                                                tag = "menu_order_intercom_card",
                                                onClick = onNavigateToOrderIntercom
                                            )
                                        }

                                        AppWidgetRegistry.HB_SETTINGS -> {
                                            val settingsSummary = "${commodityConfigs.size} barang • $activeStaffEmailCount email • ${registeredDevices.size} HP • ${myDownlineLinks.size} downline"
                                            MenuNavigationCard(
                                                title = "Pengaturan",
                                                description = "Jenis Barang, Akses & PIN, Backup, Desain Nota, Tata Letak & Widget ($settingsSummary)",
                                                icon = Icons.Filled.Settings,
                                                accentColor = if (deviceAccessState.hasAdminPin) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.secondary
                                                },
                                                trailingLabel = "8 Tab",
                                                tag = "menu_unified_settings_card",
                                                onClick = { onNavigateToSettings(SettingsTab.COMMODITIES.index) }
                                            )
                                        }

                                        AppWidgetRegistry.HB_JOIN_STAFF -> {
                                            Surface(
                                                shape = MaterialTheme.shapes.medium,
                                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(MaterialTheme.shapes.medium)
                                                    .border(
                                                        1.dp,
                                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
                                                        MaterialTheme.shapes.medium
                                                    )
                                                    .clickable { showStaffPairingDialog = true }
                                                    .testTag("dashboard_pair_as_staff_button")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(14.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Badge,
                                                        contentDescription = "Masuk sebagai Karyawan",
                                                        tint = MaterialTheme.colorScheme.secondary,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Masuk sebagai Karyawan (Email Admin + PIN)",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Text(
                                                            text = "Hubungkan akun Google pribadi HP ini ke ruang kerja gudang Admin",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                        contentDescription = "Hubungkan sebagai Karyawan",
                                                        tint = MaterialTheme.colorScheme.secondary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }

                                        else -> {
                                            AddOnWidgetCardContent(
                                                spec = spec,
                                                commodityStocks = commodityStocks,
                                                onOpenBukuBesar = onNavigateToBukuBesar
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
    }

    if (showIncomeOtherDialog) {
        CashJournalEntryDialog(
            initialType = CashJournalType.INCOME_OTHER,
            initialAccount = PaymentMethod.BANK,
            currentCashBalance = financialSummary.currentCashBalance,
            currentBankBalance = financialSummary.currentBankBalance,
            accountSnapshot = multiAccountSnapshot,
            onDismiss = { showIncomeOtherDialog = false },
            onSave = { entry ->
                appViewModel.saveCashJournal(entry)
                showIncomeOtherDialog = false
            }
        )
    }

    if (showStaffPairingDialog) {
        StaffPairingDialog(
            appViewModel = appViewModel,
            onDismiss = { showStaffPairingDialog = false }
        )
    }

    if (shouldPromptPinSetup) {
        AdminPinSetupReminderDialog(
            onSetupNow = {
                dismissedPinReminderThisSession = true
                showSetAdminPinDialog = true
            },
            onLater = {
                dismissedPinReminderThisSession = true
            }
        )
    }

    if (showSetAdminPinDialog) {
        SetAdminPinDialog(
            hasExistingPin = deviceAccessState.hasAdminPin,
            onDismiss = { showSetAdminPinDialog = false },
            onSavePin = { oldPin, newPin, onSuccess, onError ->
                appViewModel.setOrUpdateAdminPin(
                    newPin = newPin,
                    currentPinIfRequired = oldPin,
                    onSuccess = onSuccess,
                    onError = onError
                )
            }
        )
    }

    if (showSheetsGuideDialog) {
        SheetsSyncGuideDialog(
            totalTransactions = totalTransactionCount,
            isDriveConnected = driveSyncConfig.isConnected,
            onDismiss = { showSheetsGuideDialog = false },
            onGoToBackup = {
                showSheetsGuideDialog = false
                onNavigateToSettings(SettingsTab.DATA_BACKUP.index)
            }
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("Keluar dari Akun?") },
            text = {
                Text(
                    if (pendingSyncCount > 0) {
                        "Masih ada $pendingSyncCount transaksi yang menunggu sinkronisasi cloud. Pastikan perangkat online terlebih dahulu agar semua data terkirim sebelum keluar."
                    } else {
                        "Anda akan keluar dari akun Google dan kembali ke layar masuk."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onSignOutConfirmed()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_sign_out_button")
                ) {
                    Text("Ya, Keluar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun DebtDashboardTile(
    title: String,
    subtitle: String,
    amount: Double,
    icon: ImageVector,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = accent.copy(alpha = 0.12f),
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .border(1.dp, accent.copy(alpha = 0.42f), MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = Formatters.formatRupiah(amount),
                style = TabularNumericStyle.copy(fontSize = 15.sp),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NotaModeCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    accentColor: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.22f),
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                )
            )
            .border(1.dp, accentColor.copy(alpha = 0.55f), MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 10.dp, vertical = 12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.22f),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accentColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StatusConnectivityCard(
    isOnline: Boolean,
    pendingSyncCount: Int
) {
    val netColor = if (isOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    val syncColor = if (pendingSyncCount == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = netColor.copy(alpha = 0.12f),
            modifier = Modifier
                .weight(1f)
                .border(1.dp, netColor.copy(alpha = 0.35f), MaterialTheme.shapes.medium)
                .testTag("network_status_badge")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isOnline) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                    contentDescription = if (isOnline) "Online" else "Offline",
                    tint = netColor,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = if (isOnline) "Online" else "Offline",
                        style = MaterialTheme.typography.titleSmall,
                        color = netColor
                    )
                    Text(
                        text = if (isOnline) "Terhubung" else "Cache Lokal",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = syncColor.copy(alpha = 0.12f),
            modifier = Modifier
                .weight(1.25f)
                .border(1.dp, syncColor.copy(alpha = 0.35f), MaterialTheme.shapes.medium)
                .testTag("pending_sync_badge")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = when {
                        pendingSyncCount == 0 -> Icons.Filled.CloudDone
                        isOnline -> Icons.Filled.CloudSync
                        else -> Icons.Filled.CloudOff
                    },
                    contentDescription = "Status Sinkronisasi",
                    tint = syncColor,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = if (pendingSyncCount == 0) "Tersinkron" else "$pendingSyncCount Belum Sinkron",
                        style = MaterialTheme.typography.titleSmall,
                        color = syncColor
                    )
                    Text(
                        text = if (pendingSyncCount == 0) "Cloud terbaru" else "Antrean cloud",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuNavigationCard(
    title: String,
    description: String,
    icon: ImageVector,
    accentColor: Color,
    trailingLabel: String,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = accentColor.copy(alpha = 0.16f),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accentColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = trailingLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Buka $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun SlimRedActionStrip(
    title: String,
    subtitle: String,
    badgeText: String,
    icon: ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    val redAccent = MaterialTheme.colorScheme.error
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = redAccent.copy(alpha = 0.22f),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.medium)
            .border(
                width = 1.2.dp,
                color = redAccent.copy(alpha = 0.72f),
                shape = MaterialTheme.shapes.medium
            )
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = redAccent,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = redAccent.copy(alpha = 0.28f)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.Bold,
                    color = redAccent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Buka $title",
                tint = redAccent,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun SlimGreenActionStrip(
    title: String,
    subtitle: String,
    badgeText: String,
    icon: ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    val greenAccent = MaterialTheme.colorScheme.primary
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = greenAccent.copy(alpha = 0.16f),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.medium)
            .border(
                width = 1.2.dp,
                color = greenAccent.copy(alpha = 0.62f),
                shape = MaterialTheme.shapes.medium
            )
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = greenAccent,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = greenAccent.copy(alpha = 0.22f)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.Bold,
                    color = greenAccent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Buka $title",
                tint = greenAccent,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun RedPrimaryActionBox(
    title: String,
    subtitle: String,
    badgeText: String,
    icon: ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    val redAccent = MaterialTheme.colorScheme.error
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(MaterialTheme.shapes.large)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        redAccent.copy(alpha = 0.88f),
                        redAccent.copy(alpha = 0.70f)
                    )
                )
            )
            .border(1.2.dp, redAccent, MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.20f),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.22f)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Buka $title",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun CompactPairedMenuCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    accentColor: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp,
        modifier = modifier
            .heightIn(min = 104.dp)
            .clip(MaterialTheme.shapes.large)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = accentColor.copy(alpha = 0.16f),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accentColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SheetsSyncReminderBanner(
    totalTransactions: Int,
    isDriveConnected: Boolean,
    onOpenGuide: () -> Unit,
    onSyncNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.secondary
    Surface(
        shape = MaterialTheme.shapes.large,
        color = accent.copy(alpha = 0.13f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.2.dp, accent.copy(alpha = 0.5f), MaterialTheme.shapes.large)
            .testTag("sheets_sync_reminder_banner")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.TableChart,
                    contentDescription = "Pengingat Sinkronisasi Google Sheets",
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Transaksi Sudah $totalTransactions Data — Yuk Sinkron ke Google Sheets",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    Text(
                        text = if (isDriveConnected) {
                            "Data transaksi sudah melampaui 100 catatan dan belum disinkronkan baru-baru ini."
                        } else {
                            "Catat cadangan rapi di Google Sheets pribadi agar arsip aman & mudah dibuka di komputer."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenGuide,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sheets_reminder_guide_button")
                ) {
                    Text("Cara Sinkron", maxLines = 1)
                }
                Button(
                    onClick = onSyncNow,
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("sheets_reminder_open_backup_button")
                ) {
                    Text("Sinkron Sekarang", fontWeight = FontWeight.Bold, maxLines = 1)
                }
                TextButton(onClick = onDismiss) {
                    Text("Nanti")
                }
            }
        }
    }
}

@Composable
private fun SheetsSyncGuideDialog(
    totalTransactions: Int,
    isDriveConnected: Boolean,
    onDismiss: () -> Unit,
    onGoToBackup: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.TableChart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Panduan Sinkron Google Sheets",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Pembukuan Anda kini memiliki $totalTransactions transaksi. Menyinkronkan ke Google Sheets membuat semua nota pembelian, penjualan, kas, dan utang/piutang otomatis tersimpan sebagai file Spreadsheet di Google Drive Anda.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Langkah cepat (1 menit):",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "1. Tekan tombol \"Buka Pusat Data & Backup\" di bawah.\n" +
                        "2. ${if (isDriveConnected) "Akun Google Drive sudah terhubung — langsung tekan" else "Tekan \"Hubungkan Google Drive & Sheets\" lalu pilih akun Google Anda, kemudian tekan"} \"Sinkronkan Sekarang\".\n" +
                        "3. Aktifkan sakelar \"Auto-Sync\" agar setiap transaksi baru otomatis terkirim ke Google Sheets.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onGoToBackup,
                modifier = Modifier.testTag("sheets_guide_go_backup_button")
            ) {
                Text("Buka Pusat Data & Backup", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

