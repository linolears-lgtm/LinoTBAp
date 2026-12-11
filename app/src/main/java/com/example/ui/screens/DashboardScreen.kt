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
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storefront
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.example.R
import com.example.data.model.BusinessProfile
import com.example.data.model.UiState
import com.example.domain.Formatters
import com.example.ui.components.AdminPinSetupReminderDialog
import com.example.ui.components.KeyboardAwareFormDialog
import com.example.ui.components.SetAdminPinDialog
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.viewmodel.AppViewModel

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
    onNavigateToCustomers: () -> Unit,
    onNavigateToReceivableList: () -> Unit,
    onNavigateToPayableList: () -> Unit,
    onNavigateToRiwayat: () -> Unit,
    onNavigateToHistoricalSummary: () -> Unit,
    onNavigateToCommodities: () -> Unit,
    onNavigateToDevices: () -> Unit,
    onNavigateToDataBackup: () -> Unit,
    onSignOutConfirmed: () -> Unit
) {
    val isOnline by appViewModel.isOnline.collectAsStateWithLifecycle()
    val pendingSyncCount by appViewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val pendingDraftCount by appViewModel.pendingDraftCount.collectAsStateWithLifecycle()
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()
    val transactionsState by appViewModel.transactionsState.collectAsStateWithLifecycle()
    val salesState by appViewModel.salesState.collectAsStateWithLifecycle()
    val expensesState by appViewModel.expensesState.collectAsStateWithLifecycle()
    val financialSummary by appViewModel.financialSummary.collectAsStateWithLifecycle()
    val partySummaries by appViewModel.partySummaries.collectAsStateWithLifecycle()
    val commodityConfigs by appViewModel.commodityConfigs.collectAsStateWithLifecycle()
    val registeredDevices by appViewModel.registeredDevices.collectAsStateWithLifecycle()
    val deviceAccessState by appViewModel.deviceAccessState.collectAsStateWithLifecycle()
    val driveSyncConfig by appViewModel.driveSyncConfig.collectAsStateWithLifecycle()
    val localStorageStats by appViewModel.localStorageStats.collectAsStateWithLifecycle()
    val totalTransactionCount by appViewModel.totalTransactionCount.collectAsStateWithLifecycle()
    val shouldShowSheetsSyncReminder by appViewModel.shouldShowSheetsSyncReminder.collectAsStateWithLifecycle()
    val statusBanner by appViewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showBusinessDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showSetAdminPinDialog by remember { mutableStateOf(false) }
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
    val adaptive = LocalAdaptiveLayout.current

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

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { showBusinessDialog = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("business_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Storefront,
                                    contentDescription = "Pengaturan Usaha dan Struk",
                                    tint = MaterialTheme.colorScheme.secondary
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

                // Network & Cloud Sync Status Strip
                item {
                    StatusConnectivityCard(
                        isOnline = isOnline,
                        pendingSyncCount = pendingSyncCount
                    )
                }

                // Educational Google Sheets Sync Reminder (> 100 transactions)
                if (shouldShowSheetsSyncReminder && !dismissedSheetsBannerThisSession) {
                    item(key = "dashboard_sheets_sync_reminder") {
                        SheetsSyncReminderBanner(
                            totalTransactions = totalTransactionCount,
                            isDriveConnected = driveSyncConfig.isConnected,
                            onOpenGuide = { showSheetsGuideDialog = true },
                            onSyncNow = onNavigateToDataBackup,
                            onDismiss = { dismissedSheetsBannerThisSession = true }
                        )
                    }
                }

                // Live Executive KPI Strip: 4-col on wide tablet, 2+2 on portrait tablet & phone
                if (adaptive.useFourColumnKpi) {
                    item(key = "dashboard_kpi_four_col") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DebtDashboardTile(
                                title = "KAS TUNAI",
                                subtitle = "Saldo tunai aktif",
                                amount = financialSummary.currentCashBalance,
                                icon = Icons.Filled.Payments,
                                accent = if (financialSummary.currentCashBalance < 0.0) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                tag = "dashboard_cash_strip",
                                onClick = onNavigateToBukuBesar,
                                modifier = Modifier.weight(1f)
                            )
                            DebtDashboardTile(
                                title = "KAS BANK",
                                subtitle = "Saldo rekening aktif",
                                amount = financialSummary.currentBankBalance,
                                icon = Icons.Filled.AccountBalance,
                                accent = if (financialSummary.currentBankBalance < 0.0) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.tertiary
                                },
                                tag = "dashboard_bank_strip",
                                onClick = onNavigateToBukuBesar,
                                modifier = Modifier.weight(1f)
                            )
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
                } else {
                    // Live Kas Tunai & Kas Bank Strip
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.large)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
                                .clickable(onClick = onNavigateToBukuBesar)
                                .testTag("dashboard_cash_strip")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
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
                                }

                                Column(modifier = Modifier.weight(1f)) {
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
                                }
                            }
                        }
                    }

                    // Live Total Piutang & Total Utang Clickable Strip (right below Kas Tunai & Kas Bank)
                    item {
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
                }

                // Section: Nota Timbang (3 cards side-by-side: Nota 30 | Nota Eceran | Nota 300)
                item {
                    Text(
                        text = "NOTA TIMBANG (BELI & JUAL)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NotaModeCard(
                            title = "Nota 30",
                            subtitle = "30 kotak ringkas + suara",
                            badge = "30 KOTAK",
                            icon = Icons.Filled.Speed,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            tag = "menu_nota_30_card",
                            onClick = onNavigateToNota30,
                            modifier = Modifier.weight(1f)
                        )
                        NotaModeCard(
                            title = "Eceran",
                            subtitle = "1 timbang + kemasan",
                            badge = "TUNGGAL",
                            icon = Icons.Filled.ShoppingBag,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            tag = "menu_nota_eceran_card",
                            onClick = onNavigateToNotaEceran,
                            modifier = Modifier.weight(1f)
                        )
                        NotaModeCard(
                            title = "Nota 300",
                            subtitle = "300 kotak beli & jual",
                            badge = "LENGKAP",
                            icon = Icons.Filled.Scale,
                            accentColor = MaterialTheme.colorScheme.primary,
                            tag = "menu_nota_300_card",
                            onClick = onNavigateToNota300,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Antrean Draf Timbang 300 Karyawan (ringkas agar tidak mengganggu area utama)
                item {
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

                item {
                    Text(
                        text = "PENJUALAN, BUKU BESAR & PENGATURAN",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                val menuColumns = when {
                    adaptive.useThreeColumnCards -> 3
                    adaptive.useTwoColumnCards -> 2
                    else -> 1
                }
                val menuSpecs: List<@Composable () -> Unit> = listOf(
                    {
                        MenuNavigationCard(
                            title = "Penjualan",
                            description = "Catat penjualan, perhitungan modal stok otomatis, selisih penyusutan, & kas masuk",
                            icon = Icons.Filled.PointOfSale,
                            accentColor = MaterialTheme.colorScheme.primary,
                            trailingLabel = "$saleCount jual",
                            tag = "menu_sales_card",
                            onClick = onNavigateToSales
                        )
                    },
                    {
                        MenuNavigationCard(
                            title = "Buku Pengeluaran",
                            description = "Catat gaji, bensin, & biaya operasional dengan peruntukan otomatis diingat",
                            icon = Icons.Filled.ReceiptLong,
                            accentColor = MaterialTheme.colorScheme.error,
                            trailingLabel = "$expenseCount beban",
                            tag = "menu_expenses_card",
                            onClick = onNavigateToExpenses
                        )
                    },
                    {
                        MenuNavigationCard(
                            title = "Buku Besar & Neraca",
                            description = "Stok komoditas, saldo kas tunai/bank, hutang/piutang, & laporan global",
                            icon = Icons.Filled.AccountBalanceWallet,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            trailingLabel = "Global",
                            tag = "menu_buku_besar_card",
                            onClick = onNavigateToBukuBesar
                        )
                    },
                    {
                        MenuNavigationCard(
                            title = "Catatan Customer",
                            description = "Daftar Nasabah/Supplier & Buyer, alamat/desa, telepon, saldo awal & cicilan",
                            icon = Icons.Filled.People,
                            accentColor = MaterialTheme.colorScheme.primary,
                            trailingLabel = "${partySummaries.size} orang",
                            tag = "menu_customers_card",
                            onClick = onNavigateToCustomers
                        )
                    },
                    {
                        MenuNavigationCard(
                            title = stringResource(id = R.string.menu_riwayat),
                            description = "Daftar nota pembelian & penjualan, ekspor ulang struk WA & print",
                            icon = Icons.Filled.History,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            trailingLabel = "${purchaseCount + saleCount} data",
                            tag = "menu_riwayat_card",
                            onClick = onNavigateToRiwayat
                        )
                    },
                    {
                        MenuNavigationCard(
                            title = "Rekap Historis",
                            description = "Filter & total kg/harga per hasil bumi, per nasabah, & rentang 1–12 bln atau custom",
                            icon = Icons.Filled.Analytics,
                            accentColor = MaterialTheme.colorScheme.primary,
                            trailingLabel = "Filter",
                            tag = "menu_historical_summary_card",
                            onClick = onNavigateToHistoricalSummary
                        )
                    },
                    {
                        MenuNavigationCard(
                            title = "Kelola Jenis Barang",
                            description = "Edit nama komoditas, batas berat/karung, & potongan karung otomatis",
                            icon = Icons.Filled.Inventory2,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            trailingLabel = "${commodityConfigs.size} barang",
                            tag = "menu_commodities_card",
                            onClick = onNavigateToCommodities
                        )
                    },
                    {
                        MenuNavigationCard(
                            title = "Akses & Perangkat",
                            description = "PIN Admin 4 angka, atur HP/tablet karyawan (Eceran, Nota 30 & 300), & kontrol jarak jauh",
                            icon = Icons.Filled.AdminPanelSettings,
                            accentColor = if (deviceAccessState.hasAdminPin) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            trailingLabel = if (deviceAccessState.hasAdminPin) {
                                "${registeredDevices.size} HP • PIN Aktif"
                            } else {
                                "${registeredDevices.size} HP"
                            },
                            tag = "menu_devices_card",
                            onClick = onNavigateToDevices
                        )
                    },
                    {
                        MenuNavigationCard(
                            title = "Pusat Data & Backup",
                            description = "Database lokal HP, sync Google Drive & Sheets pribadi, backup JSON & ekspor Excel",
                            icon = Icons.Filled.CloudUpload,
                            accentColor = if (driveSyncConfig.isConnected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.tertiary
                            },
                            trailingLabel = if (driveSyncConfig.isConnected) {
                                "Drive Aktif"
                            } else {
                                "${localStorageStats.totalRecords} lokal"
                            },
                            tag = "menu_data_backup_card",
                            onClick = onNavigateToDataBackup
                        )
                    }
                )

                if (menuColumns > 1) {
                    menuSpecs.chunked(menuColumns).forEachIndexed { rowIdx, rowCards ->
                        item(key = "dashboard_menu_row_${menuColumns}_$rowIdx") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                rowCards.forEach { card ->
                                    Box(modifier = Modifier.weight(1f)) { card() }
                                }
                                repeat(menuColumns - rowCards.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    menuSpecs.forEachIndexed { idx, card ->
                        item(key = "dashboard_menu_single_$idx") {
                            card()
                        }
                    }
                }

                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                MaterialTheme.shapes.medium
                            )
                            .clickable { showBusinessDialog = true }
                            .testTag("business_header_shortcut")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Storefront,
                                contentDescription = "Header Struk",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Header Struk & URL Apps Script",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (businessProfile.businessPhone.isNotBlank()) {
                                        "${businessProfile.businessName} • ${businessProfile.businessPhone}"
                                    } else {
                                        "Ketuk untuk atur nama gudang, kontak WA, & webhook Sheets"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Buka Pengaturan",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showBusinessDialog) {
        BusinessProfileDialog(
            profile = businessProfile,
            onDismiss = { showBusinessDialog = false },
            onSave = { name, address, phone, scriptUrl ->
                appViewModel.saveBusinessProfile(
                    businessName = name,
                    businessAddress = address,
                    businessPhone = phone,
                    appsScriptUrl = scriptUrl,
                    onComplete = { showBusinessDialog = false }
                )
            }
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
                onNavigateToDataBackup()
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
private fun BusinessProfileDialog(
    profile: BusinessProfile,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var name by remember(profile) { mutableStateOf(profile.businessName) }
    var address by remember(profile) { mutableStateOf(profile.businessAddress) }
    var phone by remember(profile) { mutableStateOf(profile.businessPhone) }
    var scriptUrl by remember(profile) { mutableStateOf(profile.appsScriptUrl) }

    KeyboardAwareFormDialog(
        onDismissRequest = onDismiss,
        title = "Pengaturan Usaha & Struk",
        subtitle = "Tampil pada bagian atas struk thermal, gambar PNG, dan ringkasan WhatsApp.",
        actions = {
            OutlinedButton(onClick = onDismiss) { Text("Batal") }
            Button(
                onClick = { onSave(name, address, phone, scriptUrl) },
                modifier = Modifier.testTag("save_business_profile_button")
            ) {
                Text("Simpan", fontWeight = FontWeight.Bold)
            }
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(80) },
            label = { Text("Nama Usaha / Gudang") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("business_name_input")
        )
        OutlinedTextField(
            value = address,
            onValueChange = { address = it.take(160) },
            label = { Text("Alamat Singkat (Opsional)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("business_address_input")
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it.take(30) },
            label = { Text("No. Telepon / WhatsApp (Opsional)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("business_phone_input")
        )
        OutlinedTextField(
            value = scriptUrl,
            onValueChange = { scriptUrl = it.take(300) },
            label = { Text("URL Google Apps Script (Opsional)") },
            placeholder = { Text("https://script.google.com/macros/s/.../exec") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done
            ),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("apps_script_url_input")
        )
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

