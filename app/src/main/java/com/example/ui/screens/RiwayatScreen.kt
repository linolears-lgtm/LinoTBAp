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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.model.ContactType
import com.example.data.model.SalesTransaction
import com.example.data.model.SyncedSale
import com.example.data.model.SyncedTransaction
import com.example.data.model.UiState
import com.example.data.model.WeighingTransaction
import com.example.domain.Formatters
import com.example.domain.ReceiptDataBuilder
import com.example.data.model.MenuLayoutScope
import com.example.data.model.WidgetHostTarget
import com.example.ui.components.AdminPinDeleteConfirmDialog
import com.example.ui.components.PlacedAddOnWidgetsHost
import com.example.ui.components.PrintReceiptOptionsDialog
import com.example.ui.components.ProvideMenuLayoutScale
import com.example.ui.screens.riwayat.EmptyDetailPanePlaceholder
import com.example.ui.screens.riwayat.SaleDetailDialog
import com.example.ui.screens.riwayat.SaleDetailPane
import com.example.ui.screens.riwayat.TransactionDetailDialog
import com.example.ui.screens.riwayat.TransactionDetailPane
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.util.ReceiptExporter
import com.example.util.ThermalReceiptPrinter
import com.example.viewmodel.AppViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RiwayatScreen(
    appViewModel: AppViewModel,
    onNavigateBack: () -> Unit,
    initialTab: Int = 0,
    initialDeleteTargetId: String? = null,
    onConsumeInitialDeleteTarget: () -> Unit = {}
) {
    val context = LocalContext.current
    val adaptive = LocalAdaptiveLayout.current
    val transactionsState by appViewModel.transactionsState.collectAsStateWithLifecycle()
    val salesState by appViewModel.salesState.collectAsStateWithLifecycle()
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()
    val debtEntries by appViewModel.debtEntries.collectAsStateWithLifecycle()
    val partySummaries by appViewModel.partySummaries.collectAsStateWithLifecycle()
    val commodityStocks by appViewModel.commodityStocks.collectAsStateWithLifecycle()

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var selectedPurchaseKey by remember { mutableStateOf<String?>(null) }
    var dialogPurchase by remember { mutableStateOf<SyncedTransaction?>(null) }
    var pendingDeletePurchase by remember { mutableStateOf<WeighingTransaction?>(null) }
    var selectedSaleKey by remember { mutableStateOf<String?>(null) }
    var dialogSale by remember { mutableStateOf<SyncedSale?>(null) }
    var pendingDeleteSale by remember { mutableStateOf<SalesTransaction?>(null) }
    var pendingPrintPurchase by remember { mutableStateOf<SyncedTransaction?>(null) }
    var pendingPrintSale by remember { mutableStateOf<SyncedSale?>(null) }

    val purchases = remember(transactionsState) {
        (transactionsState as? UiState.Success)?.data.orEmpty()
    }
    val sales = remember(salesState) {
        (salesState as? UiState.Success)?.data.orEmpty()
    }
    val purchaseCount = purchases.size
    val saleCount = sales.size

    LaunchedEffect(initialDeleteTargetId, purchases, sales) {
        val targetId = initialDeleteTargetId?.trim().orEmpty()
        if (targetId.isEmpty()) return@LaunchedEffect
        val matchedPurchase = purchases.firstOrNull { it.transaction.id == targetId }
        if (matchedPurchase != null) {
            selectedTab = 0
            selectedPurchaseKey = purchaseKey(matchedPurchase)
            pendingDeletePurchase = matchedPurchase.transaction
            onConsumeInitialDeleteTarget()
            return@LaunchedEffect
        }
        val matchedSale = sales.firstOrNull { it.sale.id == targetId }
        if (matchedSale != null) {
            selectedTab = 1
            selectedSaleKey = saleKey(matchedSale)
            pendingDeleteSale = matchedSale.sale
            onConsumeInitialDeleteTarget()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "Riwayat Transaksi",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "$purchaseCount pembelian • $saleCount penjualan",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    },
                    navigationIcon = {
                        if (!adaptive.isNavigationRailVisible) {
                            IconButton(
                                onClick = onNavigateBack,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("riwayat_back_button")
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
                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Pembelian ($purchaseCount)") },
                        modifier = Modifier.testTag("riwayat_tab_purchases")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Penjualan ($saleCount)") },
                        modifier = Modifier.testTag("riwayat_tab_sales")
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (selectedTab == 0) {
                when (val state = transactionsState) {
                    UiState.Loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    is UiState.Error -> {
                        ErrorCenteredBox(state.message)
                    }

                    is UiState.Success -> {
                        if (state.data.isEmpty()) {
                            EmptyRiwayatState(
                                title = "Belum Ada Riwayat Pembelian",
                                subtitle = "Nota timbang 30 atau 300 yang Anda simpan akan muncul di sini."
                            )
                        } else if (adaptive.useListDetail) {
                            val activePurchase = state.data.firstOrNull { purchaseKey(it) == selectedPurchaseKey }
                                ?: state.data.firstOrNull()
                            val activeKey = activePurchase?.let { purchaseKey(it) }

                            ProvideMenuLayoutScale(MenuLayoutScope.RIWAYAT_HB) { menuSpec ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = adaptive.maxContentWidth)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(menuSpec.safeSplitRatio)
                                        .fillMaxHeight(),
                                    contentPadding = PaddingValues(bottom = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy((10f * menuSpec.paddingFactor).dp)
                                ) {
                                    item(key = "riwayat_addon_host_tablet") {
                                        PlacedAddOnWidgetsHost(
                                            hostTarget = WidgetHostTarget.MENU_RIWAYAT,
                                            commodityStocks = commodityStocks
                                        )
                                    }
                                    items(
                                        items = state.data,
                                        key = { purchaseKey(it) },
                                        contentType = { "purchase_card" }
                                    ) { syncedItem ->
                                        val key = purchaseKey(syncedItem)
                                        TransactionHistoryCard(
                                            item = syncedItem,
                                            isSelected = key == activeKey,
                                            onClick = { selectedPurchaseKey = key },
                                            onDeleteClick = { pendingDeletePurchase = syncedItem.transaction }
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .weight((1f - menuSpec.safeSplitRatio).coerceAtLeast(0.32f))
                                        .fillMaxHeight()
                                ) {
                                    if (activePurchase != null) {
                                        val activeHistory = remember(activePurchase.transaction, debtEntries) {
                                            ReceiptDataBuilder.buildPurchasePaymentHistory(activePurchase.transaction, debtEntries)
                                        }
                                        val activeBalance = remember(activePurchase.transaction.sellerName, partySummaries) {
                                            ReceiptDataBuilder.resolvePartyNetBalance(
                                                ContactType.SUPPLIER,
                                                activePurchase.transaction.sellerName,
                                                partySummaries
                                            )
                                        }
                                        TransactionDetailPane(
                                            item = activePurchase,
                                            profile = businessProfile,
                                            paymentHistory = activeHistory,
                                            partyNetBalance = activeBalance,
                                            onPrintNota = { pendingPrintPurchase = activePurchase },
                                            onSharePng = {
                                                ReceiptExporter.shareReceiptPngToWhatsApp(
                                                    context = context,
                                                    transaction = activePurchase.transaction,
                                                    profile = businessProfile,
                                                    paymentHistory = activeHistory,
                                                    partyNetBalance = activeBalance
                                                )
                                            },
                                            onDeleteClick = { pendingDeletePurchase = activePurchase.transaction },
                                            canDelete = true
                                        )
                                    } else {
                                        EmptyDetailPanePlaceholder(
                                            title = "Pilih Transaksi Pembelian",
                                            subtitle = "Ketuk salah satu nota di sebelah kiri untuk melihat rincian dan cetak ulang."
                                        )
                                    }
                                }
                            }
                            }
                        } else {
                            ProvideMenuLayoutScale(MenuLayoutScope.RIWAYAT_HB) { menuSpec ->
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = adaptive.maxContentWidth),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy((10f * menuSpec.paddingFactor).dp)
                            ) {
                                item(key = "riwayat_addon_host_phone") {
                                    PlacedAddOnWidgetsHost(
                                        hostTarget = WidgetHostTarget.MENU_RIWAYAT,
                                        commodityStocks = commodityStocks
                                    )
                                }
                                items(
                                    items = state.data,
                                    key = { purchaseKey(it) },
                                    contentType = { "purchase_card" }
                                ) { syncedItem ->
                                    TransactionHistoryCard(
                                        item = syncedItem,
                                        isSelected = false,
                                        onClick = {
                                            selectedPurchaseKey = purchaseKey(syncedItem)
                                            dialogPurchase = syncedItem
                                        },
                                        onDeleteClick = { pendingDeletePurchase = syncedItem.transaction }
                                    )
                                }
                            }
                            }
                        }
                    }
                }
            } else {
                when (val state = salesState) {
                    UiState.Loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    is UiState.Error -> {
                        ErrorCenteredBox(state.message)
                    }

                    is UiState.Success -> {
                        if (state.data.isEmpty()) {
                            EmptyRiwayatState(
                                title = "Belum Ada Riwayat Penjualan",
                                subtitle = "Transaksi penjualan yang Anda catat di menu Penjualan akan muncul di sini."
                            )
                        } else if (adaptive.useListDetail) {
                            val activeSale = state.data.firstOrNull { saleKey(it) == selectedSaleKey }
                                ?: state.data.firstOrNull()
                            val activeKey = activeSale?.let { saleKey(it) }

                            ProvideMenuLayoutScale(MenuLayoutScope.RIWAYAT_HB) { menuSpec ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = adaptive.maxContentWidth)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(menuSpec.safeSplitRatio)
                                        .fillMaxHeight(),
                                    contentPadding = PaddingValues(bottom = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy((10f * menuSpec.paddingFactor).dp)
                                ) {
                                    items(
                                        items = state.data,
                                        key = { saleKey(it) },
                                        contentType = { "sale_card" }
                                    ) { syncedSale ->
                                        val key = saleKey(syncedSale)
                                        SaleHistoryCard(
                                            item = syncedSale,
                                            isSelected = key == activeKey,
                                            onClick = { selectedSaleKey = key },
                                            onDeleteClick = { pendingDeleteSale = syncedSale.sale }
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .weight((1f - menuSpec.safeSplitRatio).coerceAtLeast(0.32f))
                                        .fillMaxHeight()
                                ) {
                                    if (activeSale != null) {
                                        val activeSaleHistory = remember(activeSale.sale, debtEntries) {
                                            ReceiptDataBuilder.buildSalePaymentHistory(activeSale.sale, debtEntries)
                                        }
                                        val activeSaleBalance = remember(activeSale.sale.buyerName, partySummaries) {
                                            ReceiptDataBuilder.resolvePartyNetBalance(
                                                ContactType.BUYER,
                                                activeSale.sale.buyerName,
                                                partySummaries
                                            )
                                        }
                                        SaleDetailPane(
                                            item = activeSale,
                                            paymentHistory = activeSaleHistory,
                                            partyNetBalance = activeSaleBalance,
                                            onPrintNota = { pendingPrintSale = activeSale },
                                            onDeleteClick = { pendingDeleteSale = activeSale.sale }
                                        )
                                    } else {
                                        EmptyDetailPanePlaceholder(
                                            title = "Pilih Transaksi Penjualan",
                                            subtitle = "Ketuk salah satu penjualan di sebelah kiri untuk melihat rincian modal dan cetak ulang."
                                        )
                                    }
                                }
                            }
                            }
                        } else {
                            ProvideMenuLayoutScale(MenuLayoutScope.RIWAYAT_HB) { menuSpec ->
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = adaptive.maxContentWidth),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy((10f * menuSpec.paddingFactor).dp)
                            ) {
                                items(
                                    items = state.data,
                                    key = { saleKey(it) },
                                    contentType = { "sale_card" }
                                ) { syncedSale ->
                                    SaleHistoryCard(
                                        item = syncedSale,
                                        isSelected = false,
                                        onClick = {
                                            selectedSaleKey = saleKey(syncedSale)
                                            dialogSale = syncedSale
                                        },
                                        onDeleteClick = { pendingDeleteSale = syncedSale.sale }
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

    val detailPurchase = if (!adaptive.useListDetail) dialogPurchase else null
    if (detailPurchase != null) {
        val detailHistory = remember(detailPurchase.transaction, debtEntries) {
            ReceiptDataBuilder.buildPurchasePaymentHistory(detailPurchase.transaction, debtEntries)
        }
        val detailBalance = remember(detailPurchase.transaction.sellerName, partySummaries) {
            ReceiptDataBuilder.resolvePartyNetBalance(
                ContactType.SUPPLIER,
                detailPurchase.transaction.sellerName,
                partySummaries
            )
        }
        TransactionDetailDialog(
            item = detailPurchase,
            profile = businessProfile,
            paymentHistory = detailHistory,
            partyNetBalance = detailBalance,
            onDismiss = { dialogPurchase = null },
            onPrintNota = { pendingPrintPurchase = detailPurchase },
            onSharePng = {
                ReceiptExporter.shareReceiptPngToWhatsApp(
                    context = context,
                    transaction = detailPurchase.transaction,
                    profile = businessProfile,
                    paymentHistory = detailHistory,
                    partyNetBalance = detailBalance
                )
            },
            onDeleteClick = {
                dialogPurchase = null
                pendingDeletePurchase = detailPurchase.transaction
            }
        )
    }

    val detailSale = if (!adaptive.useListDetail) dialogSale else null
    if (detailSale != null) {
        val saleHistory = remember(detailSale.sale, debtEntries) {
            ReceiptDataBuilder.buildSalePaymentHistory(detailSale.sale, debtEntries)
        }
        val saleBalance = remember(detailSale.sale.buyerName, partySummaries) {
            ReceiptDataBuilder.resolvePartyNetBalance(
                ContactType.BUYER,
                detailSale.sale.buyerName,
                partySummaries
            )
        }
        SaleDetailDialog(
            item = detailSale,
            paymentHistory = saleHistory,
            partyNetBalance = saleBalance,
            onDismiss = { dialogSale = null },
            onPrintNota = { pendingPrintSale = detailSale },
            onDeleteClick = {
                dialogSale = null
                pendingDeleteSale = detailSale.sale
            }
        )
    }

    val printPurchase = pendingPrintPurchase
    if (printPurchase != null) {
        val printHistory = remember(printPurchase.transaction, debtEntries) {
            ReceiptDataBuilder.buildPurchasePaymentHistory(printPurchase.transaction, debtEntries)
        }
        val printBalance = remember(printPurchase.transaction.sellerName, partySummaries) {
            ReceiptDataBuilder.resolvePartyNetBalance(
                ContactType.SUPPLIER,
                printPurchase.transaction.sellerName,
                partySummaries
            )
        }
        PrintReceiptOptionsDialog(
            title = "Print Ulang Nota Timbang",
            onExportToRawBtApp = {
                ThermalReceiptPrinter.exportPurchaseImageToSystem(
                    context = context,
                    transaction = printPurchase.transaction,
                    profile = businessProfile,
                    paymentHistory = printHistory,
                    partyNetBalance = printBalance
                )
            },
            onPrintViaSystemService = {
                ThermalReceiptPrinter.printPurchaseViaAndroidService(
                    context = context,
                    transaction = printPurchase.transaction,
                    profile = businessProfile,
                    paymentHistory = printHistory,
                    partyNetBalance = printBalance
                )
            },
            onDismiss = { pendingPrintPurchase = null }
        )
    }

    val printSale = pendingPrintSale
    if (printSale != null) {
        val printSaleHistory = remember(printSale.sale, debtEntries) {
            ReceiptDataBuilder.buildSalePaymentHistory(printSale.sale, debtEntries)
        }
        val printSaleBalance = remember(printSale.sale.buyerName, partySummaries) {
            ReceiptDataBuilder.resolvePartyNetBalance(
                ContactType.BUYER,
                printSale.sale.buyerName,
                partySummaries
            )
        }
        PrintReceiptOptionsDialog(
            title = "Print Ulang Nota Penjualan",
            onExportToRawBtApp = {
                ThermalReceiptPrinter.exportSaleImageToSystem(
                    context = context,
                    sale = printSale.sale,
                    profile = businessProfile,
                    paymentHistory = printSaleHistory,
                    partyNetBalance = printSaleBalance
                )
            },
            onPrintViaSystemService = {
                ThermalReceiptPrinter.printSaleViaAndroidService(
                    context = context,
                    sale = printSale.sale,
                    profile = businessProfile,
                    paymentHistory = printSaleHistory,
                    partyNetBalance = printSaleBalance
                )
            },
            onDismiss = { pendingPrintSale = null }
        )
    }

    val toDeletePurchase = pendingDeletePurchase
    if (toDeletePurchase != null) {
        AdminPinDeleteConfirmDialog(
            appViewModel = appViewModel,
            itemTitle = "Hapus Pembelian Permanen?",
            itemDescription = "Nota milik ${toDeletePurchase.sellerName} (${toDeletePurchase.commodityName}, ${Formatters.formatRupiah(toDeletePurchase.totalPrice)}) akan dihapus permanen dari perangkat dan cloud.",
            onDismiss = { pendingDeletePurchase = null },
            onDeleteAuthorized = {
                appViewModel.deleteTransaction(toDeletePurchase.id)
                pendingDeletePurchase = null
            }
        )
    }

    val toDeleteSale = pendingDeleteSale
    if (toDeleteSale != null) {
        AdminPinDeleteConfirmDialog(
            appViewModel = appViewModel,
            itemTitle = "Hapus Penjualan Permanen?",
            itemDescription = "Penjualan ke ${toDeleteSale.buyerName} (${toDeleteSale.commodityName}, ${Formatters.formatRupiah(toDeleteSale.totalRevenue)}) akan dihapus permanen.",
            onDismiss = { pendingDeleteSale = null },
            onDeleteAuthorized = {
                appViewModel.deleteSale(toDeleteSale.id)
                pendingDeleteSale = null
            }
        )
    }
}

private fun purchaseKey(item: SyncedTransaction): String =
    item.transaction.id.ifBlank { "${item.transaction.transactionDateMillis}_${item.transaction.sellerName}" }

private fun saleKey(item: SyncedSale): String =
    item.sale.id.ifBlank { "${item.sale.saleDateMillis}_${item.sale.buyerName}" }

@Composable
private fun ErrorCenteredBox(message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error
        )
    }
}

@Composable
private fun EmptyRiwayatState(title: String, subtitle: String) {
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
        Text(text = title, style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TransactionHistoryCard(
    item: SyncedTransaction,
    isSelected: Boolean,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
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
            .testTag("history_item_card")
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
                    SyncStatusBadge(pendingSync = item.pendingSync, syncColor = syncColor)
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("delete_history_item_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus Transaksi",
                            tint = MaterialTheme.colorScheme.error,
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

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = Formatters.formatRupiah(tx.totalPrice),
                        style = TabularNumericStyle.copy(fontSize = 16.sp),
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (tx.unpaidAmount > 0.5) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = "Utang −${Formatters.formatRupiah(tx.unpaidAmount)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else if (tx.settledAmount > 0.5) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            Text(
                                text = "Lunas (Pelunasan)",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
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

@Composable
private fun SaleHistoryCard(
    item: SyncedSale,
    isSelected: Boolean,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val sale = item.sale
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
            .testTag("sale_history_card")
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
                        text = Formatters.formatDateTime(sale.saleDateMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (sale.hasWeighingDetails) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "Nota 300 • ${sale.weights.size} ktk",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SyncStatusBadge(pendingSync = item.pendingSync, syncColor = syncColor)
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("delete_sale_item_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus Penjualan",
                            tint = MaterialTheme.colorScheme.error,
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
                        text = sale.buyerName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${sale.commodityName} • Stok ${Formatters.formatKg(sale.stockSoldKg)} → Asli ${Formatters.formatKg(sale.actualSoldKg)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = Formatters.formatRupiah(sale.totalRevenue),
                        style = TabularNumericStyle.copy(fontSize = 15.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Laba ${Formatters.formatRupiah(sale.profitAmount)}",
                        style = TabularNumericStyle.copy(fontSize = 12.sp),
                        color = if (sale.profitAmount >= 0.0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                    if (sale.unpaidAmount > 0.5) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "Piutang +${Formatters.formatRupiah(sale.unpaidAmount)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else if (sale.settledAmount > 0.5) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            Text(
                                text = "Lunas (Pelunasan)",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Selisih: ${Formatters.formatSignedKg(sale.varianceKg)}",
                    style = TabularNumericStyle.copy(fontSize = 12.sp),
                    color = when {
                        sale.varianceKg < -0.0001 -> MaterialTheme.colorScheme.error
                        sale.varianceKg > 0.0001 -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Text(
                    text = "Modal Pokok: ${Formatters.formatRupiah(sale.fifoCostTotal)}",
                    style = TabularNumericStyle.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SyncStatusBadge(
    pendingSync: Boolean,
    syncColor: androidx.compose.ui.graphics.Color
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
                imageVector = if (pendingSync) Icons.Filled.CloudSync else Icons.Filled.CloudDone,
                contentDescription = if (pendingSync) "Antre Sinkron" else "Tersinkron",
                tint = syncColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = if (pendingSync) "Antre Sinkron" else "Tersinkron",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = syncColor
            )
        }
    }
}
