package com.example.ui.screens.store

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.BusinessProfile
import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.data.model.DebtActionMode
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.DeliveryNote
import com.example.data.model.PaymentMethod
import com.example.data.model.StoreProduct
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.SyncedSale
import com.example.data.model.SyncedTransaction
import com.example.data.model.UiState
import com.example.data.model.WeighingTransaction
import com.example.domain.CompactWeighingReceiptFormatter
import com.example.domain.CrossNoteOffsetEngine
import com.example.domain.Formatters
import com.example.domain.MultiAccountFinancialSnapshot
import com.example.domain.PartyLedgerSummary
import com.example.domain.ReceiptDataBuilder
import com.example.domain.StoreFilterEngine
import com.example.domain.UnifiedCustomerHistoryBuilder
import com.example.domain.UnifiedCustomerHistoryEntry
import com.example.ui.components.AdminPinDeleteConfirmDialog
import com.example.ui.components.CurrencyVisualTransformation
import com.example.ui.components.MergedCompactReceiptDialog
import com.example.ui.components.NetBalancePill
import com.example.ui.components.PrintReceiptOptionsDialog
import com.example.ui.components.SetAdminPinDialog
import com.example.ui.components.screenScaffoldInsets
import com.example.ui.screens.CashMutationScreen
import com.example.ui.screens.customers.CrossNoteOffsetDialog
import com.example.ui.screens.customers.CustomerEditProfileDialog
import com.example.ui.screens.customers.DebtMovementDialog
import com.example.ui.screens.customers.FinancialMutationReceiptDialog
import com.example.ui.screens.customers.UnifiedCustomerHistoryDialog
import com.example.ui.screens.ledger.LedgerFinanceTab
import com.example.ui.screens.ledger.LedgerProfitTab
import com.example.ui.screens.ledger.NonOperationalTab
import com.example.ui.screens.riwayat.SaleDetailDialog
import com.example.ui.screens.riwayat.TransactionDetailDialog
import com.example.ui.theme.StoreBrightTheme
import com.example.util.PinSecurityHelper
import com.example.util.ReceiptExporter
import com.example.util.ThermalReceiptPrinter
import com.example.viewmodel.AppViewModel
import com.example.viewmodel.CoordinationViewModel
import com.example.viewmodel.StoreViewModel
import kotlin.math.roundToLong

data class StoreHistoryDeleteRequest(
    val isSale: Boolean,
    val targetId: String,
    val searchQuery: String
)

private enum class StoreRoute(val title: String) {
    DASHBOARD("Mode Toko Barang"),
    POS("Kasir Penjualan (POS)"),
    STOCK("Buku Stok & Manufaktur"),
    STOCK_HISTORY("Riwayat Stok Barang"),
    PURCHASE("Beli Stok Supplier"),
    SALES_HISTORY("Riwayat Penjualan Toko"),
    PURCHASE_HISTORY("Riwayat Beli Stok"),
    DEBT("Utang & Piutang Terpadu"),
    REVIEW("Review Karyawan Toko"),
    CONTACTS("Pelanggan & Supplier"),
    CASH_MUTATION_CASH("Mutasi & Akun Kas Tunai"),
    CASH_MUTATION_BANK("Mutasi & Akun Kas Bank"),
    LEDGER_FINANCE("Laporan Kas & Keuangan"),
    LEDGER_REPORT("Laba Rugi & Neraca Usaha"),
    NON_OPERATIONAL("Keuangan Non-Ops (CAPEX & Prive)")
}

/**
 * Self-contained Bright Sky-Blue & Teal Mode Toko (Penjualan Barang / Store POS) workspace host.
 * Starts on the clean button-driven StoreDashboardScreen (mirroring Hasil Bumi's UX),
 * and runs either full-screen on Phones or simultaneously on the Right 50% Split Pane on Tablets (>= 768dp)
 * with completely independent navigation & scroll state.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreWorkspaceHost(
    appViewModel: AppViewModel,
    storeViewModel: StoreViewModel,
    coordinationViewModel: CoordinationViewModel? = null,
    profile: BusinessProfile,
    isStaffRole: Boolean,
    canAdminWrite: Boolean,
    currentActorName: String,
    showSwitchToHasilBumiButton: Boolean,
    onSwitchToHasilBumi: () -> Unit,
    onRequireUpgrade: (String) -> Unit,
    voicePrefillSaleTrigger: StorePosVoicePrefill? = null,
    onConsumeVoicePrefill: () -> Unit = {},
    requestedTabIndex: Int? = null,
    onConsumeRequestedTab: () -> Unit = {},
    onNavigateToHasilBumiRiwayatDelete: ((tabIndex: Int, targetId: String) -> Unit)? = null,
    pendingHistoryDeleteRequest: StoreHistoryDeleteRequest? = null,
    onConsumePendingHistoryDeleteRequest: () -> Unit = {},
    applyStatusBarPadding: Boolean = true,
    modifier: Modifier = Modifier
) {
    val products by storeViewModel.products.collectAsStateWithLifecycle()
    val purchases by storeViewModel.purchases.collectAsStateWithLifecycle()
    val sales by storeViewModel.sales.collectAsStateWithLifecycle()
    val deliveryNotes by storeViewModel.deliveryNotes.collectAsStateWithLifecycle()
    val pendingSales by storeViewModel.pendingSales.collectAsStateWithLifecycle()
    val stockAdjustments by storeViewModel.stockAdjustments.collectAsStateWithLifecycle()
    val stockSummaries by storeViewModel.stockSummaries.collectAsStateWithLifecycle()
    val hbCommodityStocks by appViewModel.commodityStocks.collectAsStateWithLifecycle()
    val unseenAddOnWidgets by appViewModel.unseenAddOnWidgets.collectAsStateWithLifecycle()
    val sharedContacts by storeViewModel.sharedContacts.collectAsStateWithLifecycle()
    val storeUnits by storeViewModel.storeUnits.collectAsStateWithLifecycle()
    val statusMessage by storeViewModel.statusMessage.collectAsStateWithLifecycle()

    val teamOrdersState = coordinationViewModel?.teamOrders?.collectAsStateWithLifecycle()
    val teamOrders = teamOrdersState?.value.orEmpty()
    val staffMembers by appViewModel.staffMembers.collectAsStateWithLifecycle()
    val registeredDevices by appViewModel.registeredDevices.collectAsStateWithLifecycle()
    val staffForwardTargets = remember(coordinationViewModel, staffMembers, registeredDevices) {
        coordinationViewModel?.buildTargetOptions(staffMembers, registeredDevices).orEmpty()
    }

    val financialSummary by appViewModel.financialSummary.collectAsStateWithLifecycle()
    val multiAccountSnapshot by appViewModel.multiAccountSnapshot.collectAsStateWithLifecycle()
    val financialAccounts by appViewModel.financialAccounts.collectAsStateWithLifecycle()
    val deviceAccessState by appViewModel.deviceAccessState.collectAsStateWithLifecycle()
    val transactionsState by appViewModel.transactionsState.collectAsStateWithLifecycle()
    val salesState by appViewModel.salesState.collectAsStateWithLifecycle()
    val expensesState by appViewModel.expensesState.collectAsStateWithLifecycle()
    val cashJournalsState by appViewModel.cashJournalsState.collectAsStateWithLifecycle()
    val nonOperationalEntries by appViewModel.nonOperationalEntries.collectAsStateWithLifecycle()
    val savedCommodities by appViewModel.savedCommodities.collectAsStateWithLifecycle()
    val partySummaries by appViewModel.partySummaries.collectAsStateWithLifecycle()
    val syncedHasilBumiPurchases = remember(transactionsState) {
        (transactionsState as? UiState.Success)?.data.orEmpty()
    }
    val syncedHasilBumiSales = remember(salesState) {
        (salesState as? UiState.Success)?.data.orEmpty()
    }
    val hasilBumiPurchases = remember(syncedHasilBumiPurchases) {
        syncedHasilBumiPurchases.map { it.transaction }
    }
    val hasilBumiSales = remember(syncedHasilBumiSales) {
        syncedHasilBumiSales.map { it.sale }
    }
    val allExpenses = remember(expensesState) {
        (expensesState as? UiState.Success)?.data?.map { it.expense }.orEmpty()
    }
    val allCashJournals = remember(cashJournalsState) {
        (cashJournalsState as? UiState.Success)?.data?.map { it.entry }.orEmpty()
    }
    val debtEntries by appViewModel.debtEntries.collectAsStateWithLifecycle()

    val unifiedDebts = remember(sharedContacts, hasilBumiPurchases, hasilBumiSales, sales, purchases, debtEntries) {
        StoreFilterEngine.buildUnifiedDebtList(
            contacts = sharedContacts,
            hasilBumiPurchases = hasilBumiPurchases,
            hasilBumiSales = hasilBumiSales,
            storeSales = sales,
            storePurchases = purchases,
            debtEntries = debtEntries,
            filter = com.example.domain.UnifiedDebtFilterState()
        )
    }

    var currentRouteName by rememberSaveable { mutableStateOf(StoreRoute.DASHBOARD.name) }
    val currentRoute = remember(currentRouteName) {
        runCatching { StoreRoute.valueOf(currentRouteName) }.getOrDefault(StoreRoute.DASHBOARD)
    }
    var historyProductId by rememberSaveable { mutableStateOf("") }
    var salesHistoryInitialQuery by remember { mutableStateOf("") }
    var salesHistoryAutoDeleteId by remember { mutableStateOf<String?>(null) }
    var purchaseHistoryInitialQuery by remember { mutableStateOf("") }
    var purchaseHistoryAutoDeleteId by remember { mutableStateOf<String?>(null) }
    var pendingContactOpenName by remember { mutableStateOf<String?>(null) }
    var pendingContactOpenDebtMode by remember { mutableStateOf<DebtActionMode?>(null) }
    var pendingContactHistoryOnlyName by remember { mutableStateOf<String?>(null) }
    var shortcutReturnContactName by remember { mutableStateOf<String?>(null) }
    var posShortcutCustomerName by remember { mutableStateOf<String?>(null) }
    var purchaseShortcutSupplierName by remember { mutableStateOf<String?>(null) }

    var pendingDeleteStoreSale by remember { mutableStateOf<StoreSale?>(null) }
    var pendingDeleteStorePurchase by remember { mutableStateOf<StorePurchase?>(null) }
    var pendingDeleteDebtEntry by remember { mutableStateOf<DebtLedgerEntry?>(null) }

    var receiptPreviewSale by remember { mutableStateOf<StoreSale?>(null) }
    var deliveryDialogSale by remember { mutableStateOf<StoreSale?>(null) }
    var deliveryPreviewNote by remember { mutableStateOf<DeliveryNote?>(null) }
    var forwardingSale by remember { mutableStateOf<StoreSale?>(null) }
    var inspectingInvoice by remember { mutableStateOf<StoreInvoiceInspectTarget?>(null) }

    // Cross-mode Hasil Bumi detail inspection from unified contacts history
    var inspectingHbPurchase by remember { mutableStateOf<SyncedTransaction?>(null) }
    var inspectingHbSale by remember { mutableStateOf<SyncedSale?>(null) }
    var inspectingDebtEntry by remember { mutableStateOf<DebtLedgerEntry?>(null) }
    var pendingPrintHbPurchase by remember { mutableStateOf<SyncedTransaction?>(null) }
    var pendingPrintHbSale by remember { mutableStateOf<SyncedSale?>(null) }
    var pendingPrintDebt by remember { mutableStateOf<DebtLedgerEntry?>(null) }
    var mergedPrintHbTransactions by remember { mutableStateOf<List<WeighingTransaction>?>(null) }
    val hostContext = androidx.compose.ui.platform.LocalContext.current

    // PIN-Protected Opening Stock Edit Flow
    var pinPendingProduct by remember { mutableStateOf<StoreProduct?>(null) }
    var pinVerifiedProduct by remember { mutableStateOf<StoreProduct?>(null) }
    var showCreatePinDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            storeViewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(pendingHistoryDeleteRequest) {
        val req = pendingHistoryDeleteRequest ?: return@LaunchedEffect
        if (req.isSale) {
            salesHistoryInitialQuery = req.searchQuery
            salesHistoryAutoDeleteId = req.targetId
            currentRouteName = StoreRoute.SALES_HISTORY.name
        } else {
            purchaseHistoryInitialQuery = req.searchQuery
            purchaseHistoryAutoDeleteId = req.targetId
            currentRouteName = StoreRoute.PURCHASE_HISTORY.name
        }
        onConsumePendingHistoryDeleteRequest()
    }

    // Voice Assistant deep-link support
    LaunchedEffect(requestedTabIndex) {
        if (requestedTabIndex != null) {
            currentRouteName = when (requestedTabIndex) {
                0 -> StoreRoute.POS.name
                1 -> StoreRoute.STOCK.name
                2 -> if (!isStaffRole) StoreRoute.PURCHASE.name else StoreRoute.POS.name
                3 -> if (!isStaffRole) StoreRoute.DEBT.name else StoreRoute.POS.name
                4 -> if (!isStaffRole) StoreRoute.REVIEW.name else StoreRoute.POS.name
                else -> StoreRoute.DASHBOARD.name
            }
            onConsumeRequestedTab()
        }
    }

    val navigateBackInStore: () -> Unit = {
        val returnTarget = shortcutReturnContactName
        shortcutReturnContactName = null
        currentRouteName = when {
            returnTarget != null && (currentRoute == StoreRoute.POS || currentRoute == StoreRoute.PURCHASE) -> {
                pendingContactHistoryOnlyName = returnTarget
                StoreRoute.CONTACTS.name
            }
            currentRoute == StoreRoute.STOCK_HISTORY -> StoreRoute.STOCK.name
            else -> StoreRoute.DASHBOARD.name
        }
    }

    BackHandler(enabled = currentRoute != StoreRoute.DASHBOARD) {
        navigateBackInStore()
    }

    val requestOpeningStockEdit: (StoreProduct) -> Unit = { product ->
        if (!canAdminWrite) {
            onRequireUpgrade("Mengubah Stok Awal memerlukan langganan aktif.")
        } else {
            pinPendingProduct = product
        }
    }

    val routeHasOwnScaffoldTopBar = currentRoute == StoreRoute.CASH_MUTATION_CASH ||
        currentRoute == StoreRoute.CASH_MUTATION_BANK

    StoreBrightTheme {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            contentWindowInsets = if (routeHasOwnScaffoldTopBar) {
                WindowInsets(0, 0, 0, 0)
            } else if (applyStatusBarPadding) {
                screenScaffoldInsets()
            } else {
                WindowInsets.navigationBars
            },
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (!routeHasOwnScaffoldTopBar) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    tonalElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (applyStatusBarPadding) {
                                    Modifier.windowInsetsPadding(
                                        WindowInsets.statusBars
                                            .union(WindowInsets.displayCutout)
                                            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (currentRoute != StoreRoute.DASHBOARD) {
                                IconButton(
                                    onClick = navigateBackInStore,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .testTag("store_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Kembali ke Beranda Toko",
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Storefront,
                                    contentDescription = "Mode Toko",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(start = 4.dp)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = currentRoute.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isStaffRole) "Karyawan Toko" else "Mode Toko • Sky Blue Daylight",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.86f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (showSwitchToHasilBumiButton) {
                            FilledTonalButton(
                                onClick = onSwitchToHasilBumi,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("switch_to_hasil_bumi_button")
                            ) {
                                Icon(Icons.Default.Agriculture, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Hasil Bumi", fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (currentRoute) {
                    StoreRoute.DASHBOARD -> StoreDashboardScreen(
                        profile = profile,
                        isStaffRole = isStaffRole,
                        financialSummary = financialSummary,
                        multiAccountSnapshot = multiAccountSnapshot,
                        unifiedDebts = unifiedDebts,
                        products = products,
                        stockSummaries = stockSummaries,
                        sales = sales,
                        purchases = purchases,
                        pendingSalesCount = pendingSales.size,
                        contactCount = sharedContacts.size,
                        onOpenPos = { currentRouteName = StoreRoute.POS.name },
                        onOpenPurchasing = { currentRouteName = StoreRoute.PURCHASE.name },
                        onOpenSalesHistory = {
                            salesHistoryInitialQuery = ""
                            currentRouteName = StoreRoute.SALES_HISTORY.name
                        },
                        onOpenPurchaseHistory = {
                            purchaseHistoryInitialQuery = ""
                            currentRouteName = StoreRoute.PURCHASE_HISTORY.name
                        },
                        onOpenStockBook = { currentRouteName = StoreRoute.STOCK.name },
                        onOpenUnifiedDebt = { currentRouteName = StoreRoute.DEBT.name },
                        onOpenReviewQueue = { currentRouteName = StoreRoute.REVIEW.name },
                        onOpenContacts = { currentRouteName = StoreRoute.CONTACTS.name },
                        onOpenCashMutation = { method ->
                            currentRouteName = if (method == PaymentMethod.BANK) {
                                StoreRoute.CASH_MUTATION_BANK.name
                            } else {
                                StoreRoute.CASH_MUTATION_CASH.name
                            }
                        },
                        onOpenLedgerFinance = { currentRouteName = StoreRoute.LEDGER_FINANCE.name },
                        onOpenLedgerReport = { currentRouteName = StoreRoute.LEDGER_REPORT.name },
                        onOpenNonOperational = { currentRouteName = StoreRoute.NON_OPERATIONAL.name },
                        commodityStocks = hbCommodityStocks,
                        unseenAddOnWidgets = unseenAddOnWidgets,
                        onPlaceAddOnWidget = { widgetId, host ->
                            appViewModel.placeAddOnWidget(widgetId, host)
                        },
                        onDismissAddOnWidget = { widgetId ->
                            appViewModel.dismissNewWidgetNotification(widgetId)
                        }
                    )

                    StoreRoute.POS -> StorePosScreen(
                        products = products,
                        stockSummaries = stockSummaries,
                        salesHistory = sales,
                        deliveryNotes = deliveryNotes,
                        teamOrders = teamOrders,
                        contacts = sharedContacts,
                        financialAccounts = financialAccounts,
                        isStaffRole = isStaffRole,
                        canAdminWrite = canAdminWrite,
                        currentActorName = currentActorName,
                        voicePrefillSaleTrigger = voicePrefillSaleTrigger,
                        onConsumeVoicePrefill = onConsumeVoicePrefill,
                        onRequireUpgrade = onRequireUpgrade,
                        onSaveCustomerContact = { contact, onDone ->
                            storeViewModel.saveStoreCustomerContact(contact) { res ->
                                res.onSuccess { onDone(it) }
                            }
                        },
                        onSubmitSale = { sale, onSaved ->
                            storeViewModel.saveSale(sale) { res ->
                                res.onSuccess { saved -> onSaved(saved) }
                            }
                        },
                        onOpenReceiptPreview = { receiptPreviewSale = it },
                        onOpenDeliveryNoteDialog = { deliveryDialogSale = it },
                        onForwardSaleToStaff = if (!isStaffRole && coordinationViewModel != null) {
                            { saleToForward -> forwardingSale = saleToForward }
                        } else null,
                        onInspectSaleDetail = { inspectingInvoice = StoreInvoiceInspectTarget.Sale(it) },
                        initialCustomerName = posShortcutCustomerName,
                        onConsumeInitialCustomerName = { posShortcutCustomerName = null },
                        onReturnAfterSave = shortcutReturnContactName?.let { targetName ->
                            {
                                pendingContactHistoryOnlyName = targetName
                                shortcutReturnContactName = null
                                currentRouteName = StoreRoute.CONTACTS.name
                            }
                        }
                    )

                    StoreRoute.STOCK -> StoreStockViewerScreen(
                        products = products,
                        stockSummaries = stockSummaries,
                        availableUnits = storeUnits,
                        hbCommodityStocks = hbCommodityStocks,
                        isStaffRole = isStaffRole,
                        canAdminWrite = canAdminWrite,
                        onRequireUpgrade = onRequireUpgrade,
                        onOpenProductHistory = { product ->
                            historyProductId = product.id
                            currentRouteName = StoreRoute.STOCK_HISTORY.name
                        },
                        onRequestEditOpeningStock = requestOpeningStockEdit,
                        onSaveProduct = { storeViewModel.saveProduct(it) },
                        onDeleteProduct = { storeViewModel.deleteProduct(it) },
                        onAddUnit = { unit -> storeViewModel.addStoreUnit(unit) },
                        onRenameUnit = { oldU, newU -> storeViewModel.renameStoreUnit(oldU, newU) },
                        onRecordStockLoss = { prod, qty, note ->
                            storeViewModel.recordStockLoss(
                                product = prod,
                                lossQty = qty,
                                reason = note
                            )
                        },
                        onRecordManufacture = { src, srcQty, tgt, tgtQty, note ->
                            storeViewModel.recordManufacture(
                                sourceProduct = src,
                                sourceQty = srcQty,
                                targetProduct = tgt,
                                targetQty = tgtQty,
                                reason = note
                            )
                        },
                        onLoadProductPhoto = { storeViewModel.loadProductPhotoBitmap(it) },
                        onLoadProductPhotoBase64 = { storeViewModel.loadProductPhotoBase64(it) }
                    )

                    StoreRoute.STOCK_HISTORY -> {
                        val targetProd = products.firstOrNull { it.id == historyProductId }
                        if (targetProd == null) {
                            LaunchedEffect(Unit) { currentRouteName = StoreRoute.STOCK.name }
                        } else {
                            StoreStockHistoryScreen(
                                product = targetProd,
                                summary = stockSummaries[targetProd.id],
                                sales = sales,
                                purchases = purchases,
                                adjustments = stockAdjustments,
                                isStaffRole = isStaffRole,
                                onRequestEditOpeningStock = requestOpeningStockEdit,
                                onInspectInvoice = { inspectingInvoice = it }
                            )
                        }
                    }

                    StoreRoute.PURCHASE -> if (!isStaffRole) {
                        StorePurchasingScreen(
                            products = products,
                            stockSummaries = stockSummaries,
                            purchasesHistory = purchases,
                            contacts = sharedContacts,
                            financialAccounts = financialAccounts,
                            canAdminWrite = canAdminWrite,
                            onRequireUpgrade = onRequireUpgrade,
                            onSubmitPurchase = { storeViewModel.savePurchase(it) },
                            onInspectPurchaseDetail = { inspectingInvoice = StoreInvoiceInspectTarget.Purchase(it) },
                            initialSupplierName = purchaseShortcutSupplierName,
                            onConsumeInitialSupplierName = { purchaseShortcutSupplierName = null },
                            onReturnAfterSave = shortcutReturnContactName?.let { targetName ->
                                {
                                    pendingContactHistoryOnlyName = targetName
                                    shortcutReturnContactName = null
                                    currentRouteName = StoreRoute.CONTACTS.name
                                }
                            }
                        )
                    }

                    StoreRoute.SALES_HISTORY -> if (!isStaffRole) {
                        StoreSalesHistoryScreen(
                            sales = sales,
                            deliveryNotes = deliveryNotes,
                            teamOrders = teamOrders,
                            canAdminWrite = canAdminWrite,
                            onInspectSale = { inspectingInvoice = StoreInvoiceInspectTarget.Sale(it) },
                            onPrintReceipt = { receiptPreviewSale = it },
                            onOpenDeliveryNote = { deliveryDialogSale = it },
                            onForwardToStaff = if (coordinationViewModel != null) {
                                { saleToForward -> forwardingSale = saleToForward }
                            } else null,
                            onRequestDeleteSale = { saleToDelete -> pendingDeleteStoreSale = saleToDelete },
                            initialSearchQuery = salesHistoryInitialQuery,
                            autoTriggerDeleteSaleId = salesHistoryAutoDeleteId,
                            onConsumeAutoTriggerDelete = { salesHistoryAutoDeleteId = null },
                            onRequireUpgrade = onRequireUpgrade
                        )
                    }

                    StoreRoute.PURCHASE_HISTORY -> if (!isStaffRole) {
                        StorePurchaseHistoryScreen(
                            purchases = purchases,
                            onInspectPurchase = { inspectingInvoice = StoreInvoiceInspectTarget.Purchase(it) },
                            canAdminWrite = canAdminWrite,
                            onRequestDeletePurchase = { purchaseToDelete -> pendingDeleteStorePurchase = purchaseToDelete },
                            initialSearchQuery = purchaseHistoryInitialQuery,
                            autoTriggerDeletePurchaseId = purchaseHistoryAutoDeleteId,
                            onConsumeAutoTriggerDelete = { purchaseHistoryAutoDeleteId = null },
                            onRequireUpgrade = onRequireUpgrade
                        )
                    }

                    StoreRoute.DEBT -> if (!isStaffRole) {
                        StoreUnifiedDebtScreen(
                            contacts = sharedContacts,
                            hasilBumiPurchases = hasilBumiPurchases,
                            hasilBumiSales = hasilBumiSales,
                            storeSales = sales,
                            storePurchases = purchases,
                            debtEntries = debtEntries,
                            canAdminWrite = canAdminWrite,
                            onRequireUpgrade = onRequireUpgrade,
                            onOpenCustomerPayment = { contactName, _, initialActionMode ->
                                pendingContactOpenName = contactName
                                pendingContactOpenDebtMode = initialActionMode
                                currentRouteName = StoreRoute.CONTACTS.name
                            }
                        )
                    }

                    StoreRoute.REVIEW -> if (!isStaffRole) {
                        StoreMassApproveScreen(
                            pendingSales = pendingSales,
                            canAdminWrite = canAdminWrite,
                            onRequireUpgrade = onRequireUpgrade,
                            onApproveSelected = { storeViewModel.approveSalesBatch(it) },
                            onRejectSale = { storeViewModel.rejectSale(it) },
                            onPreviewReceipt = { receiptPreviewSale = it },
                            onOpenDeliveryNote = { deliveryDialogSale = it }
                        )
                    }

                    StoreRoute.CONTACTS -> StoreContactsDirectoryView(
                        contacts = sharedContacts,
                        partySummaries = partySummaries,
                        hasilBumiPurchases = syncedHasilBumiPurchases,
                        hasilBumiSales = syncedHasilBumiSales,
                        storeSales = sales,
                        storePurchases = purchases,
                        debtEntries = debtEntries,
                        accountSnapshot = multiAccountSnapshot,
                        canAdminWrite = canAdminWrite,
                        onRequireUpgrade = onRequireUpgrade,
                        onSaveContact = { contact ->
                            storeViewModel.saveStoreCustomerContact(contact)
                        },
                        onDeleteContact = { contact ->
                            appViewModel.deleteContact(contact.id, contact.name)
                        },
                        onSaveDebtEntry = { entry, allocations, onDone ->
                            appViewModel.saveDebtEntry(entry, allocations, onDone)
                        },
                        onApplyCrossNoteOffset = { plan, onDone ->
                            appViewModel.applyCrossNoteOffset(plan, onDone)
                        },
                        onOpenHasilBumiPurchase = { inspectingHbPurchase = it },
                        onOpenHasilBumiSale = { inspectingHbSale = it },
                        onOpenStoreSale = { inspectingInvoice = StoreInvoiceInspectTarget.Sale(it) },
                        onOpenStorePurchase = { inspectingInvoice = StoreInvoiceInspectTarget.Purchase(it) },
                        onOpenDebtEntry = { inspectingDebtEntry = it },
                        onDeleteDebtEntry = { entry -> pendingDeleteDebtEntry = entry },
                        onRequestDeleteHistoryEntry = { entry ->
                            when (entry) {
                                is UnifiedCustomerHistoryEntry.HasilBumiPurchase -> {
                                    val txId = entry.synced.transaction.id
                                    if (onNavigateToHasilBumiRiwayatDelete != null && txId.isNotBlank()) {
                                        onNavigateToHasilBumiRiwayatDelete(0, txId)
                                    } else {
                                        inspectingHbPurchase = entry.synced
                                    }
                                }
                                is UnifiedCustomerHistoryEntry.HasilBumiSale -> {
                                    val saleId = entry.synced.sale.id
                                    if (onNavigateToHasilBumiRiwayatDelete != null && saleId.isNotBlank()) {
                                        onNavigateToHasilBumiRiwayatDelete(1, saleId)
                                    } else {
                                        inspectingHbSale = entry.synced
                                    }
                                }
                                is UnifiedCustomerHistoryEntry.StoreSaleEntry -> {
                                    salesHistoryInitialQuery = entry.sale.orderNumber.ifBlank { entry.sale.customerName }
                                    salesHistoryAutoDeleteId = entry.sale.id
                                    currentRouteName = StoreRoute.SALES_HISTORY.name
                                }
                                is UnifiedCustomerHistoryEntry.StorePurchaseEntry -> {
                                    purchaseHistoryInitialQuery = entry.purchase.voucherNumber.ifBlank { entry.purchase.supplierName }
                                    purchaseHistoryAutoDeleteId = entry.purchase.id
                                    currentRouteName = StoreRoute.PURCHASE_HISTORY.name
                                }
                                is UnifiedCustomerHistoryEntry.DebtMutation -> {
                                    pendingDeleteDebtEntry = entry.entry
                                }
                            }
                        },
                        initialOpenContactName = pendingContactOpenName,
                        initialOpenDebtActionMode = pendingContactOpenDebtMode,
                        onConsumeInitialOpenContact = {
                            pendingContactOpenName = null
                            pendingContactOpenDebtMode = null
                        },
                        initialOpenHistoryOnlyContactName = pendingContactHistoryOnlyName,
                        onConsumeInitialOpenHistoryOnly = {
                            pendingContactHistoryOnlyName = null
                        },
                        onShortcutSellToCustomer = { customerName ->
                            if (!canAdminWrite) {
                                onRequireUpgrade("Mencatat penjualan Toko memerlukan langganan aktif.")
                            } else {
                                shortcutReturnContactName = customerName
                                posShortcutCustomerName = customerName
                                currentRouteName = StoreRoute.POS.name
                            }
                        },
                        onShortcutBuyFromSupplier = if (!isStaffRole) {
                            { supplierName ->
                                if (!canAdminWrite) {
                                    onRequireUpgrade("Mencatat pembelian stok supplier memerlukan langganan aktif.")
                                } else {
                                    shortcutReturnContactName = supplierName
                                    purchaseShortcutSupplierName = supplierName
                                    currentRouteName = StoreRoute.PURCHASE.name
                                }
                            }
                        } else null,
                        onMergePrintPurchases = { selectedTxs ->
                            mergedPrintHbTransactions = selectedTxs
                        }
                    )

                    StoreRoute.CASH_MUTATION_CASH -> if (!isStaffRole) {
                        CashMutationScreen(
                            appViewModel = appViewModel,
                            initialAccount = PaymentMethod.CASH,
                            onNavigateBack = navigateBackInStore
                        )
                    }

                    StoreRoute.CASH_MUTATION_BANK -> if (!isStaffRole) {
                        CashMutationScreen(
                            appViewModel = appViewModel,
                            initialAccount = PaymentMethod.BANK,
                            onNavigateBack = navigateBackInStore
                        )
                    }

                    StoreRoute.LEDGER_FINANCE -> if (!isStaffRole) {
                        LedgerFinanceTab(
                            summary = financialSummary,
                            accountSnapshot = multiAccountSnapshot,
                            purchases = hasilBumiPurchases,
                            sales = hasilBumiSales,
                            cashJournals = allCashJournals,
                            onSaveInitialBalances = { cash, bank ->
                                appViewModel.saveInitialBalances(cash, bank)
                            },
                            onOpenExpenseBook = { currentRouteName = StoreRoute.LEDGER_REPORT.name },
                            onOpenCashMutation = { method ->
                                currentRouteName = if (method == PaymentMethod.BANK) {
                                    StoreRoute.CASH_MUTATION_BANK.name
                                } else {
                                    StoreRoute.CASH_MUTATION_CASH.name
                                }
                            },
                            onSaveCashJournal = { journal ->
                                appViewModel.saveCashJournal(journal)
                            }
                        )
                    }

                    StoreRoute.LEDGER_REPORT -> if (!isStaffRole) {
                        LedgerProfitTab(
                            profile = profile,
                            contacts = sharedContacts,
                            purchases = hasilBumiPurchases,
                            sales = hasilBumiSales,
                            debtEntries = debtEntries,
                            expenses = allExpenses,
                            cashJournals = allCashJournals,
                            financialAccounts = financialAccounts,
                            nonOperationalEntries = nonOperationalEntries,
                            storeProducts = products,
                            storeSales = sales,
                            storePurchases = purchases,
                            storeStockAdjustments = stockAdjustments,
                            hasStaffEceranAccounts = multiAccountSnapshot.staffEceranAccounts.isNotEmpty(),
                            availableCommodities = savedCommodities,
                            onOpenExpenseBook = { currentRouteName = StoreRoute.LEDGER_FINANCE.name }
                        )
                    }

                    StoreRoute.NON_OPERATIONAL -> if (!isStaffRole) {
                        NonOperationalTab(
                            entries = nonOperationalEntries,
                            multiAccountSnapshot = multiAccountSnapshot,
                            canWrite = canAdminWrite,
                            onRequireUpgrade = onRequireUpgrade,
                            onSaveEntry = { entry -> appViewModel.saveNonOperationalEntry(entry) },
                            onDeleteEntry = { entry -> appViewModel.deleteNonOperationalEntry(entry.id) }
                        )
                    }
                }
            }
        }

        // Invoice Detail Inspector Dialog (from Stock History, POS History, Purchase History)
        inspectingInvoice?.let { target ->
            StoreInvoiceDetailDialog(
                target = target,
                isStaffRole = isStaffRole,
                canAdminWrite = canAdminWrite,
                profile = profile,
                deliveryNotes = deliveryNotes,
                teamOrders = teamOrders,
                onDismiss = { inspectingInvoice = null },
                onPrintSaleReceipt = { receiptPreviewSale = it },
                onOpenDeliveryNote = { deliveryDialogSale = it },
                onForwardSaleToStaff = if (!isStaffRole && coordinationViewModel != null) {
                    { saleToForward -> forwardingSale = saleToForward }
                } else null,
                onDeleteSale = { storeViewModel.rejectSale(it.id) },
                onDeletePurchase = { storeViewModel.deletePurchase(it.id) },
                onDeleteAdjustment = { storeViewModel.deleteStockAdjustment(it) },
                onUpdateSalePhoto = { saleId, fileName ->
                    storeViewModel.updateSaleDocumentationPhoto(saleId, fileName)
                },
                onReprintDeliveryNote = { dn -> deliveryPreviewNote = dn },
                onDownloadDoPhoto = { fileName, driveId ->
                    appViewModel.downloadDoPhotoFromDrive(fileName, driveId)
                },
                onRequireUpgrade = onRequireUpgrade
            )
        }

        // Step 1 of Opening Stock Edit: Verify Admin PIN (4-8 Alphanumeric)
        pinPendingProduct?.let { targetProduct ->
            if (!deviceAccessState.hasAdminPin) {
                AlertDialog(
                    onDismissRequest = { pinPendingProduct = null },
                    title = { Text("PIN Admin Belum Diatur", fontWeight = FontWeight.Bold) },
                    text = {
                        Text("Mengubah Stok Awal barang memerlukan PIN Admin (4-8 karakter huruf/angka) agar riwayat stok FIFO tetap aman. Atur PIN Admin sekarang?")
                    },
                    confirmButton = {
                        Button(onClick = { showCreatePinDialog = true }) {
                            Text("Buat PIN Admin")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { pinPendingProduct = null }) { Text("Batal") }
                    }
                )
            } else {
                var enteredPin by remember { mutableStateOf("") }
                var showPin by remember { mutableStateOf(false) }
                var pinError by remember { mutableStateOf<String?>(null) }
                AlertDialog(
                    onDismissRequest = { pinPendingProduct = null },
                    icon = { Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    title = { Text("Verifikasi PIN Admin", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Masukkan PIN Admin untuk membuka kunci edit Stok Awal \"${targetProduct.name}\".",
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedTextField(
                                value = enteredPin,
                                onValueChange = {
                                    enteredPin = PinSecurityHelper.sanitizePinInput(it)
                                    pinError = null
                                },
                                label = { Text("PIN Admin (4-8 karakter)") },
                                placeholder = { Text("Angka & huruf a-z / A-Z") },
                                trailingIcon = {
                                    IconButton(onClick = { showPin = !showPin }) {
                                        Icon(
                                            imageVector = if (showPin) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (showPin) "Sembunyikan PIN" else "Tampilkan PIN"
                                        )
                                    }
                                },
                                visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                singleLine = true,
                                isError = pinError != null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("opening_stock_pin_input")
                            )
                            pinError?.let {
                                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            enabled = PinSecurityHelper.isValidPinFormat(enteredPin),
                            onClick = {
                                appViewModel.verifyAdminPinForAction(
                                    enteredPin = enteredPin,
                                    onSuccess = {
                                        val verified = targetProduct
                                        pinPendingProduct = null
                                        pinVerifiedProduct = verified
                                    },
                                    onError = { err ->
                                        pinError = err
                                        enteredPin = ""
                                    }
                                )
                            },
                            modifier = Modifier.testTag("opening_stock_pin_confirm_btn")
                        ) { Text("Verifikasi") }
                    },
                    dismissButton = {
                        TextButton(onClick = { pinPendingProduct = null }) { Text("Batal") }
                    }
                )
            }
        }

        if (showCreatePinDialog) {
            SetAdminPinDialog(
                hasExistingPin = deviceAccessState.hasAdminPin,
                onDismiss = { showCreatePinDialog = false },
                onSavePin = { oldPin, newPin, onSuccess, onError ->
                    appViewModel.setOrUpdateAdminPin(
                        newPin = newPin,
                        currentPinIfRequired = oldPin,
                        onSuccess = {
                            showCreatePinDialog = false
                            onSuccess()
                        },
                        onError = onError
                    )
                }
            )
        }

        // Step 2 of Opening Stock Edit: Unlocked Editor after PIN verified
        pinVerifiedProduct?.let { prod ->
            var qtyText by remember(prod.id) { mutableStateOf(Formatters.formatInputDecimal(prod.openingStockQty)) }
            var costText by remember(prod.id) {
                mutableStateOf(
                    (prod.openingUnitCost.takeIf { it > 0 } ?: prod.referenceBuyPrice)
                        .roundToLong().toString()
                )
            }
            AlertDialog(
                onDismissRequest = { pinVerifiedProduct = null },
                title = { Text("Ubah Stok Awal: ${prod.name}", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Perubahan Stok Awal akan otomatis menghitung ulang saldo akhir & modal rata-rata FIFO berdasarkan seluruh riwayat transaksi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it },
                            label = { Text("Stok Awal (${prod.unit})") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("opening_stock_new_qty_input")
                        )
                        OutlinedTextField(
                            value = costText,
                            onValueChange = { costText = it.filter(Char::isDigit) },
                            label = { Text("Modal Awal / ${prod.unit} (Rp)") },
                            prefix = { Text("Rp ") },
                            visualTransformation = CurrencyVisualTransformation,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("opening_stock_new_cost_input")
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val newQty = qtyText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                            val newCost = costText.filter(Char::isDigit).toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                            storeViewModel.updateProductOpeningStock(prod, newQty, newCost)
                            pinVerifiedProduct = null
                        },
                        modifier = Modifier.testTag("opening_stock_save_btn")
                    ) { Text("Simpan Stok Awal", fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { pinVerifiedProduct = null }) { Text("Batal") }
                }
            )
        }

        // Pure Monochrome Thermal Receipt Preview Dialog
        receiptPreviewSale?.let { sale ->
            StoreMonochromePreviewDialog(
                title = "Nota Penjualan Toko",
                profile = profile,
                sale = sale,
                recipientPhone = sale.customerPhone,
                onDismiss = { receiptPreviewSale = null }
            )
        }

        // Partial Delivery Note (Surat Jalan) Builder Dialog
        deliveryDialogSale?.let { sale ->
            val matchedContact = sharedContacts.firstOrNull {
                it.name.trim().equals(sale.customerName.trim(), ignoreCase = true)
            }
            PartialDeliveryDialog(
                sale = sale,
                customerContact = matchedContact,
                createdByName = currentActorName,
                existingDeliveryNotes = deliveryNotes,
                forwardedOrders = teamOrders,
                onReprintExistingDeliveryNote = { existingNote ->
                    deliveryDialogSale = null
                    deliveryPreviewNote = existingNote
                },
                onDownloadDoPhoto = { fileName, driveId ->
                    appViewModel.downloadDoPhotoFromDrive(fileName, driveId)
                },
                onDismiss = { deliveryDialogSale = null },
                onSaveExtraAddress = { contact, extra ->
                    storeViewModel.appendExtraAddressToContact(contact, extra)
                },
                onConfirmDeliveryNote = { note ->
                    storeViewModel.saveDeliveryNote(note) { res ->
                        res.onSuccess { savedNote ->
                            deliveryDialogSale = null
                            deliveryPreviewNote = savedNote
                        }
                    }
                }
            )
        }

        // Forward Sale to Staff Checklist Dialog (Price-Free + Immediate SJ Deduction)
        forwardingSale?.let { sale ->
            ForwardSaleToStaffDialog(
                sale = sale,
                staffTargets = staffForwardTargets,
                existingDeliveryNotes = deliveryNotes,
                existingForwardedOrders = teamOrders,
                onDismiss = { forwardingSale = null },
                onConfirmForward = { items, targets, note ->
                    coordinationViewModel?.forwardStoreSaleToStaff(
                        sourceSaleId = sale.id.ifBlank { sale.orderNumber },
                        orderNumber = sale.orderNumber,
                        recipientName = sale.customerName,
                        note = note,
                        items = items,
                        targetMemberIds = targets,
                        onResult = { res ->
                            if (res.isSuccess) {
                                forwardingSale = null
                            }
                        }
                    )
                }
            )
        }

        // Pure Monochrome Delivery Note (Surat Jalan) Preview & Print Dialog
        deliveryPreviewNote?.let { dn ->
            val liveNote = deliveryNotes.firstOrNull { it.id == dn.id && dn.id.isNotBlank() } ?: dn
            StoreMonochromePreviewDialog(
                title = if (liveNote.deferredDeliveryOrder) "Nota Antaran D/O (Tanpa Harga)" else "Surat Jalan (Tanpa Harga)",
                profile = profile,
                deliveryNote = liveNote,
                recipientPhone = liveNote.recipientPhone,
                onRecordDeliveryNotePrinted = { noteId ->
                    storeViewModel.recordDeliveryNotePrinted(noteId)
                },
                onDismiss = { deliveryPreviewNote = null }
            )
        }

        // Cross-mode Hasil Bumi detail inspection dialogs opened from Store Contacts unified history
        inspectingHbPurchase?.let { detailPurchase ->
            val purchaseHistory = remember(detailPurchase.transaction, debtEntries) {
                ReceiptDataBuilder.buildPurchasePaymentHistory(detailPurchase.transaction, debtEntries)
            }
            val purchaseBalance = remember(detailPurchase.transaction.sellerName, partySummaries) {
                ReceiptDataBuilder.resolvePartyNetBalance(
                    ContactType.SUPPLIER,
                    detailPurchase.transaction.sellerName,
                    partySummaries
                )
            }
            TransactionDetailDialog(
                item = detailPurchase,
                profile = profile,
                paymentHistory = purchaseHistory,
                partyNetBalance = purchaseBalance,
                onDismiss = { inspectingHbPurchase = null },
                onPrintNota = { pendingPrintHbPurchase = detailPurchase },
                onSharePng = {
                    ReceiptExporter.shareReceiptPngToWhatsApp(
                        context = hostContext,
                        transaction = detailPurchase.transaction,
                        profile = profile,
                        paymentHistory = purchaseHistory,
                        partyNetBalance = purchaseBalance
                    )
                },
                onDeleteClick = { inspectingHbPurchase = null }
            )
        }

        inspectingHbSale?.let { detailSale ->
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
                onDismiss = { inspectingHbSale = null },
                onPrintNota = { pendingPrintHbSale = detailSale },
                onDeleteClick = { inspectingHbSale = null }
            )
        }

        inspectingDebtEntry?.let { detailDebt ->
            val linkedNotes = remember(detailDebt, hasilBumiPurchases, hasilBumiSales) {
                ReceiptDataBuilder.buildLinkedNoteSummaries(
                    entry = detailDebt,
                    purchases = hasilBumiPurchases,
                    sales = hasilBumiSales
                )
            }
            val entryBalance = remember(detailDebt, partySummaries) {
                ReceiptDataBuilder.resolvePartyNetBalance(
                    detailDebt.resolvedContactType(),
                    detailDebt.contactName,
                    partySummaries
                )
            }
            FinancialMutationReceiptDialog(
                entry = detailDebt,
                profile = profile,
                linkedNotes = linkedNotes,
                partyNetBalance = entryBalance,
                onDismiss = { inspectingDebtEntry = null },
                onPrintReceipt = { pendingPrintDebt = detailDebt },
                onSharePng = {
                    ReceiptExporter.shareFinancialReceiptPngToWhatsApp(
                        context = hostContext,
                        entry = detailDebt,
                        profile = profile,
                        linkedNotes = linkedNotes,
                        partyNetBalance = entryBalance
                    )
                },
                onDeleteEntry = { inspectingDebtEntry = null }
            )
        }

        pendingPrintHbPurchase?.let { printPurchase ->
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
                        context = hostContext,
                        transaction = printPurchase.transaction,
                        profile = profile,
                        paymentHistory = printHistory,
                        partyNetBalance = printBalance
                    )
                },
                onPrintViaSystemService = {
                    ThermalReceiptPrinter.printPurchaseViaAndroidService(
                        context = hostContext,
                        transaction = printPurchase.transaction,
                        profile = profile,
                        paymentHistory = printHistory,
                        partyNetBalance = printBalance
                    )
                },
                onDismiss = { pendingPrintHbPurchase = null }
            )
        }

        pendingPrintHbSale?.let { printSale ->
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
                        context = hostContext,
                        sale = printSale.sale,
                        profile = profile,
                        paymentHistory = printSaleHistory,
                        partyNetBalance = printSaleBalance
                    )
                },
                onPrintViaSystemService = {
                    ThermalReceiptPrinter.printSaleViaAndroidService(
                        context = hostContext,
                        sale = printSale.sale,
                        profile = profile,
                        paymentHistory = printSaleHistory,
                        partyNetBalance = printSaleBalance
                    )
                },
                onDismiss = { pendingPrintHbSale = null }
            )
        }

        pendingPrintDebt?.let { printDebt ->
            val linkedNotes = remember(printDebt, hasilBumiPurchases, hasilBumiSales) {
                ReceiptDataBuilder.buildLinkedNoteSummaries(
                    entry = printDebt,
                    purchases = hasilBumiPurchases,
                    sales = hasilBumiSales
                )
            }
            val entryBalance = remember(printDebt, partySummaries) {
                ReceiptDataBuilder.resolvePartyNetBalance(
                    printDebt.resolvedContactType(),
                    printDebt.contactName,
                    partySummaries
                )
            }
            PrintReceiptOptionsDialog(
                title = "Print Bukti Bayar / Terima",
                onExportToRawBtApp = {
                    ThermalReceiptPrinter.exportFinancialReceiptToSystem(
                        context = hostContext,
                        entry = printDebt,
                        profile = profile,
                        linkedNotes = linkedNotes,
                        partyNetBalance = entryBalance
                    )
                },
                onPrintViaSystemService = {
                    ThermalReceiptPrinter.printFinancialReceiptViaAndroidService(
                        context = hostContext,
                        entry = printDebt,
                        profile = profile,
                        linkedNotes = linkedNotes,
                        partyNetBalance = entryBalance
                    )
                },
                onDismiss = { pendingPrintDebt = null }
            )
        }

        // PIN-Protected Delete Confirmations for Store Sales, Store Purchases, and Debt Mutations
        pendingDeleteStoreSale?.let { targetSale ->
            AdminPinDeleteConfirmDialog(
                appViewModel = appViewModel,
                itemTitle = "Hapus Nota Penjualan Toko?",
                itemDescription = "${targetSale.orderNumber.ifBlank { "Nota Toko" }} • ${targetSale.customerName.ifBlank { "Tunai" }} (${Formatters.formatRupiah(targetSale.totalAmount)})",
                onDismiss = { pendingDeleteStoreSale = null },
                onDeleteAuthorized = {
                    storeViewModel.rejectSale(targetSale.id)
                    pendingDeleteStoreSale = null
                }
            )
        }

        pendingDeleteStorePurchase?.let { targetPurchase ->
            AdminPinDeleteConfirmDialog(
                appViewModel = appViewModel,
                itemTitle = "Hapus Faktur Beli Stok?",
                itemDescription = "${targetPurchase.voucherNumber.ifBlank { "Faktur" }} • ${targetPurchase.supplierName} (${Formatters.formatRupiah(targetPurchase.totalAmount)})",
                onDismiss = { pendingDeleteStorePurchase = null },
                onDeleteAuthorized = {
                    storeViewModel.deletePurchase(targetPurchase.id)
                    pendingDeleteStorePurchase = null
                }
            )
        }

        pendingDeleteDebtEntry?.let { targetDebt ->
            AdminPinDeleteConfirmDialog(
                appViewModel = appViewModel,
                itemTitle = "Hapus Mutasi Utang / Piutang?",
                itemDescription = "${targetDebt.contactName} • ${Formatters.formatRupiah(targetDebt.amount)} (${targetDebt.note.ifBlank { targetDebt.resolvedEntryType().name }})",
                onDismiss = { pendingDeleteDebtEntry = null },
                onDeleteAuthorized = {
                    appViewModel.deleteDebtEntry(targetDebt, purchases, sales)
                    pendingDeleteDebtEntry = null
                }
            )
        }

        val mergeHbList = mergedPrintHbTransactions
        if (!mergeHbList.isNullOrEmpty()) {
            val mergedData = remember(mergeHbList, debtEntries) {
                CompactWeighingReceiptFormatter.buildMergedData(
                    transactions = mergeHbList,
                    debtEntries = debtEntries,
                    title = "NOTA GABUNGAN TIMBANG"
                )
            }
            val mergedBalance = remember(mergedData.sellerName, partySummaries) {
                ReceiptDataBuilder.resolvePartyNetBalance(
                    ContactType.SUPPLIER,
                    mergedData.sellerName,
                    partySummaries
                )
            }
            MergedCompactReceiptDialog(
                merged = mergedData,
                profile = profile,
                partyNetBalance = mergedBalance,
                onDismiss = { mergedPrintHbTransactions = null }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StoreContactsDirectoryView(
    contacts: List<CustomerContact>,
    partySummaries: List<PartyLedgerSummary>,
    hasilBumiPurchases: List<SyncedTransaction>,
    hasilBumiSales: List<SyncedSale>,
    storeSales: List<StoreSale>,
    storePurchases: List<StorePurchase>,
    debtEntries: List<DebtLedgerEntry>,
    accountSnapshot: MultiAccountFinancialSnapshot,
    canAdminWrite: Boolean,
    onRequireUpgrade: (String) -> Unit,
    onSaveContact: (CustomerContact) -> Unit,
    onDeleteContact: (CustomerContact) -> Unit,
    onSaveDebtEntry: (DebtLedgerEntry, List<com.example.domain.PlannedNoteAllocation>, () -> Unit) -> Unit,
    onApplyCrossNoteOffset: (com.example.domain.CrossNoteOffsetPlan, () -> Unit) -> Unit,
    onOpenHasilBumiPurchase: (SyncedTransaction) -> Unit,
    onOpenHasilBumiSale: (SyncedSale) -> Unit,
    onOpenStoreSale: (StoreSale) -> Unit,
    onOpenStorePurchase: (StorePurchase) -> Unit,
    onOpenDebtEntry: (DebtLedgerEntry) -> Unit,
    onDeleteDebtEntry: (DebtLedgerEntry) -> Unit,
    onRequestDeleteHistoryEntry: (UnifiedCustomerHistoryEntry) -> Unit,
    initialOpenContactName: String? = null,
    initialOpenDebtActionMode: DebtActionMode? = null,
    onConsumeInitialOpenContact: () -> Unit = {},
    initialOpenHistoryOnlyContactName: String? = null,
    onConsumeInitialOpenHistoryOnly: () -> Unit = {},
    onShortcutSellToCustomer: ((String) -> Unit)? = null,
    onShortcutBuyFromSupplier: ((String) -> Unit)? = null,
    onMergePrintPurchases: ((List<WeighingTransaction>) -> Unit)? = null
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Pelanggan (BUYER), 1 = Supplier (SUPPLIER)
    var query by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedContactForHistory by remember { mutableStateOf<CustomerContact?>(null) }
    var editingContact by remember { mutableStateOf<CustomerContact?>(null) }
    var movementTargetPair by remember { mutableStateOf<Pair<PartyLedgerSummary, DebtActionMode>?>(null) }
    var crossOffsetTargetPartyName by remember { mutableStateOf<String?>(null) }

    val hbPurchaseModels = remember(hasilBumiPurchases) { hasilBumiPurchases.map { it.transaction } }
    val hbSaleModels = remember(hasilBumiSales) { hasilBumiSales.map { it.sale } }

    val latestStoreSaleByParty = remember(storeSales) {
        val map = hashMapOf<String, Long>()
        storeSales.filter { !it.quickCashSale && it.customerName.isNotBlank() }.forEach { s ->
            val key = s.customerName.trim().lowercase()
            val prev = map[key]
            if (prev == null || s.saleDateMillis > prev) {
                map[key] = s.saleDateMillis
            }
        }
        map
    }
    val latestStorePurchaseByParty = remember(storePurchases) {
        val map = hashMapOf<String, Long>()
        storePurchases.filter { it.supplierName.isNotBlank() }.forEach { p ->
            val key = p.supplierName.trim().lowercase()
            val prev = map[key]
            if (prev == null || p.purchaseDateMillis > prev) {
                map[key] = p.purchaseDateMillis
            }
        }
        map
    }
    val resolveStoreRole: (CustomerContact) -> ContactType = remember(latestStoreSaleByParty, latestStorePurchaseByParty) {
        { contact ->
            val key = contact.name.trim().lowercase()
            contact.resolvedStoreContactType(
                latestStoreSaleMillis = latestStoreSaleByParty[key],
                latestStorePurchaseMillis = latestStorePurchaseByParty[key]
            )
        }
    }

    // Merge registered contacts plus any POS/Hasil Bumi names not yet saved in contacts
    val directoryContacts = remember(contacts, storeSales, storePurchases, hbPurchaseModels, hbSaleModels) {
        val byNorm = linkedMapOf<String, CustomerContact>()
        contacts.forEach { c ->
            val key = c.name.trim().lowercase()
            if (key.isNotEmpty() && !byNorm.containsKey(key)) {
                byNorm[key] = c
            }
        }
        storeSales.filter { !it.quickCashSale && it.customerName.isNotBlank() }.forEach { s ->
            val key = s.customerName.trim().lowercase()
            if (!byNorm.containsKey(key)) {
                byNorm[key] = CustomerContact(
                    contactType = ContactType.BUYER.name,
                    storeContactType = ContactType.BUYER.name,
                    name = s.customerName.trim(),
                    address = s.customerAddress,
                    phone = s.customerPhone
                )
            }
        }
        storePurchases.filter { it.supplierName.isNotBlank() }.forEach { p ->
            val key = p.supplierName.trim().lowercase()
            if (!byNorm.containsKey(key)) {
                byNorm[key] = CustomerContact(
                    contactType = ContactType.SUPPLIER.name,
                    storeContactType = ContactType.SUPPLIER.name,
                    name = p.supplierName.trim()
                )
            }
        }
        byNorm.values.sortedBy { it.name.lowercase() }
    }

    val activeContactType = if (selectedTab == 0) ContactType.BUYER else ContactType.SUPPLIER
    val buyerCount = remember(directoryContacts, resolveStoreRole) {
        directoryContacts.count { resolveStoreRole(it) == ContactType.BUYER }
    }
    val supplierCount = remember(directoryContacts, resolveStoreRole) {
        directoryContacts.count { resolveStoreRole(it) == ContactType.SUPPLIER }
    }

    val filtered = remember(directoryContacts, activeContactType, query, resolveStoreRole) {
        val byType = directoryContacts.filter { resolveStoreRole(it) == activeContactType }
        if (query.isBlank()) byType
        else byType.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.address.contains(query, ignoreCase = true) ||
                it.phone.contains(query, ignoreCase = true)
        }
    }

    val buildPartySummaryForContact: (CustomerContact, com.example.domain.CombinedCustomerBalance) -> PartyLedgerSummary = { c, combined ->
        val existing = partySummaries.firstOrNull {
            it.name.trim().equals(c.name.trim(), ignoreCase = true)
        }
        val base = existing ?: PartyLedgerSummary(
            key = com.example.domain.PartyBalanceCalculator.normalizeName(c.name),
            contactType = resolveStoreRole(c),
            name = c.name,
            address = c.address,
            phone = c.phone,
            savedContact = c.takeIf { it.id.isNotBlank() },
            initialReceivable = c.initialReceivable,
            initialPayable = c.initialPayable,
            transactionReceivable = 0.0,
            transactionPayable = 0.0,
            totalKasbonGiven = 0.0,
            totalReceivablePaid = 0.0,
            totalLoanReceived = 0.0,
            totalPayablePaid = 0.0,
            currentReceivable = combined.totalNet.coerceAtLeast(0.0),
            currentPayable = (-combined.totalNet).coerceAtLeast(0.0),
            netBalance = combined.totalNet,
            unpaidNoteCount = 0,
            openUnpaidNoteTotal = 0.0,
            totalBayarOut = 0.0,
            totalTerimaIn = 0.0,
            transactionCount = 0,
            totalTransactionValue = 0.0,
            cashFlowTotal = 0.0,
            bankFlowTotal = 0.0,
            debtEntryCount = 0
        )
        base.copy(
            currentReceivable = combined.totalNet.coerceAtLeast(0.0),
            currentPayable = (-combined.totalNet).coerceAtLeast(0.0),
            netBalance = combined.totalNet,
            savedContact = base.savedContact ?: c.takeIf { it.id.isNotBlank() }
        )
    }

    // Auto-open contact history + Bayar/Terima modal when routed from StoreUnifiedDebtScreen
    LaunchedEffect(initialOpenContactName, directoryContacts) {
        val targetName = initialOpenContactName?.trim().orEmpty()
        if (targetName.isEmpty()) return@LaunchedEffect
        val matched = directoryContacts.firstOrNull {
            it.name.trim().equals(targetName, ignoreCase = true)
        } ?: CustomerContact(
            contactType = if (initialOpenDebtActionMode == DebtActionMode.BAYAR) ContactType.SUPPLIER.name else ContactType.BUYER.name,
            storeContactType = if (initialOpenDebtActionMode == DebtActionMode.BAYAR) ContactType.SUPPLIER.name else ContactType.BUYER.name,
            name = targetName
        )
        selectedTab = if (resolveStoreRole(matched) == ContactType.SUPPLIER) 1 else 0
        selectedContactForHistory = matched
        val combined = UnifiedCustomerHistoryBuilder.computeCombinedBalance(
            partyName = matched.name,
            contactType = null,
            contacts = contacts,
            hasilBumiPurchases = hbPurchaseModels,
            hasilBumiSales = hbSaleModels,
            storeSales = storeSales,
            storePurchases = storePurchases,
            debtEntries = debtEntries
        )
        val party = buildPartySummaryForContact(matched, combined)
        val defaultMode = initialOpenDebtActionMode ?: if (combined.totalNet < -0.5) DebtActionMode.BAYAR else DebtActionMode.TERIMA
        movementTargetPair = party to defaultMode
        onConsumeInitialOpenContact()
    }

    // Auto-reopen ONLY the contact history modal when returning from Jual / Beli Stok shortcut
    LaunchedEffect(initialOpenHistoryOnlyContactName, directoryContacts) {
        val targetName = initialOpenHistoryOnlyContactName?.trim().orEmpty()
        if (targetName.isEmpty()) return@LaunchedEffect
        val matched = directoryContacts.firstOrNull {
            it.name.trim().equals(targetName, ignoreCase = true)
        } ?: CustomerContact(
            contactType = activeContactType.name,
            storeContactType = activeContactType.name,
            name = targetName
        )
        selectedTab = if (resolveStoreRole(matched) == ContactType.SUPPLIER) 1 else 0
        selectedContactForHistory = matched
        onConsumeInitialOpenHistoryOnly()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        // Separated Tabs: Pelanggan vs Supplier (mirroring Catatan Customer Hasil Bumi)
        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Pelanggan ($buyerCount)", maxLines = 1, fontWeight = FontWeight.Bold) },
                modifier = Modifier.testTag("store_contacts_tab_buyer")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Supplier ($supplierCount)", maxLines = 1, fontWeight = FontWeight.Bold) },
                modifier = Modifier.testTag("store_contacts_tab_supplier")
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(if (selectedTab == 0) "Cari pelanggan..." else "Cari supplier...")
                },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("store_contacts_search_input")
            )
            Button(
                onClick = {
                    if (!canAdminWrite) onRequireUpgrade("Menambah kontak memerlukan langganan aktif.")
                    else showAddDialog = true
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                modifier = Modifier.testTag("store_contacts_add_button")
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = "Tambah Kontak", modifier = Modifier.size(18.dp))
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            items(filtered, key = { it.id.ifBlank { it.name.lowercase() } }) { c ->
                val combined = remember(
                    c.name,
                    contacts,
                    hbPurchaseModels,
                    hbSaleModels,
                    storeSales,
                    storePurchases,
                    debtEntries
                ) {
                    UnifiedCustomerHistoryBuilder.computeCombinedBalance(
                        partyName = c.name,
                        contactType = null,
                        contacts = contacts,
                        hasilBumiPurchases = hbPurchaseModels,
                        hasilBumiSales = hbSaleModels,
                        storeSales = storeSales,
                        storePurchases = storePurchases,
                        debtEntries = debtEntries
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        .clickable { selectedContactForHistory = c }
                        .testTag("store_contact_card_${c.id.ifBlank { c.name }}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = c.name,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = if (resolveStoreRole(c) == ContactType.SUPPLIER) "Supplier" else "Pelanggan",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (combined.totalEntryCount > 0) {
                                        "${combined.totalEntryCount} riwayat • Ketuk untuk buka riwayat"
                                    } else {
                                        "Ketuk nama untuk lihat riwayat transaksi"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            NetBalancePill(
                                netBalance = combined.totalNet,
                                amountFontSize = 12.sp,
                                compactZeroAsBadgeOnly = true
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (!canAdminWrite) {
                                        onRequireUpgrade("Mencatat bayar/terima memerlukan langganan aktif.")
                                    } else {
                                        val party = buildPartySummaryForContact(c, combined)
                                        val mode = if (combined.totalNet < -0.5) DebtActionMode.BAYAR else DebtActionMode.TERIMA
                                        movementTargetPair = party to mode
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("store_contact_pay_receive_${c.id.ifBlank { c.name }}")
                            ) {
                                Text("Bayar / Terima", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    if (!canAdminWrite) {
                                        onRequireUpgrade("Mengedit profil memerlukan langganan aktif.")
                                    } else {
                                        editingContact = c
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("store_contact_edit_profile_${c.id.ifBlank { c.name }}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit Profil",
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Edit Profil", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
        }
    }

    // Tapping customer/supplier name opens Unified History FIRST (POS + Hasil Bumi)
    selectedContactForHistory?.let { target ->
        val liveContact = contacts.firstOrNull {
            (target.id.isNotBlank() && it.id == target.id) ||
                it.name.trim().equals(target.name.trim(), ignoreCase = true)
        } ?: target
        val combinedBalance = remember(
            liveContact.name,
            contacts,
            hbPurchaseModels,
            hbSaleModels,
            storeSales,
            storePurchases,
            debtEntries
        ) {
            UnifiedCustomerHistoryBuilder.computeCombinedBalance(
                partyName = liveContact.name,
                contactType = null,
                contacts = contacts,
                hasilBumiPurchases = hbPurchaseModels,
                hasilBumiSales = hbSaleModels,
                storeSales = storeSales,
                storePurchases = storePurchases,
                debtEntries = debtEntries
            )
        }
        val unifiedEntries = remember(
            liveContact.name,
            hasilBumiPurchases,
            hasilBumiSales,
            storeSales,
            storePurchases,
            debtEntries
        ) {
            UnifiedCustomerHistoryBuilder.buildUnifiedHistory(
                partyName = liveContact.name,
                hasilBumiPurchases = hasilBumiPurchases,
                hasilBumiSales = hasilBumiSales,
                storeSales = storeSales,
                storePurchases = storePurchases,
                debtEntries = debtEntries
            )
        }
        val payables = remember(liveContact.name, hbPurchaseModels, storePurchases) {
            CrossNoteOffsetEngine.buildPayableCandidates(
                partyName = liveContact.name,
                hasilBumiPurchases = hbPurchaseModels,
                storePurchases = storePurchases
            )
        }
        val receivables = remember(liveContact.name, hbSaleModels, storeSales) {
            CrossNoteOffsetEngine.buildReceivableCandidates(
                partyName = liveContact.name,
                hasilBumiSales = hbSaleModels,
                storeSales = storeSales
            )
        }

        UnifiedCustomerHistoryDialog(
            partyName = liveContact.name,
            contactType = resolveStoreRole(liveContact),
            combinedBalance = combinedBalance,
            entries = unifiedEntries,
            onDismiss = { selectedContactForHistory = null },
            onEditProfileClick = {
                if (!canAdminWrite) {
                    onRequireUpgrade("Mengedit profil memerlukan langganan aktif.")
                } else {
                    editingContact = liveContact
                }
            },
            onOpenDebtMovement = {
                if (!canAdminWrite) {
                    onRequireUpgrade("Mencatat bayar/terima memerlukan langganan aktif.")
                } else {
                    val party = buildPartySummaryForContact(liveContact, combinedBalance)
                    val mode = if (combinedBalance.totalNet < -0.5) DebtActionMode.BAYAR else DebtActionMode.TERIMA
                    movementTargetPair = party to mode
                }
            },
            canCrossNoteOffset = payables.isNotEmpty() && receivables.isNotEmpty(),
            onOpenCrossNoteOffset = {
                if (!canAdminWrite) {
                    onRequireUpgrade("Memotong nota antar transaksi memerlukan langganan aktif.")
                } else {
                    crossOffsetTargetPartyName = liveContact.name
                }
            },
            onOpenHasilBumiPurchase = onOpenHasilBumiPurchase,
            onOpenHasilBumiSale = onOpenHasilBumiSale,
            onOpenStoreSale = onOpenStoreSale,
            onOpenStorePurchase = onOpenStorePurchase,
            onOpenDebtEntry = onOpenDebtEntry,
            onDeleteDebtEntry = onDeleteDebtEntry,
            onRequestDeleteHistoryEntry = { entry ->
                selectedContactForHistory = null
                onRequestDeleteHistoryEntry(entry)
            },
            onMergePrintPurchases = onMergePrintPurchases,
            floatingShortcuts = if (onShortcutSellToCustomer != null || onShortcutBuyFromSupplier != null) {
                {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onShortcutSellToCustomer != null) {
                            Button(
                                onClick = {
                                    val targetName = liveContact.name
                                    selectedContactForHistory = null
                                    onShortcutSellToCustomer(targetName)
                                },
                                shape = RoundedCornerShape(50),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 5.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("store_history_shortcut_sell_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PointOfSale,
                                    contentDescription = "Jual ke Pelanggan",
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Jual", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                        if (onShortcutBuyFromSupplier != null) {
                            Button(
                                onClick = {
                                    val targetName = liveContact.name
                                    selectedContactForHistory = null
                                    onShortcutBuyFromSupplier(targetName)
                                },
                                shape = RoundedCornerShape(50),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 5.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("store_history_shortcut_buy_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Inventory2,
                                    contentDescription = "Beli Stok dari Supplier",
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Beli Stok", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            } else null
        )
    }

    movementTargetPair?.let { (party, defaultAction) ->
        DebtMovementDialog(
            party = party,
            allPurchases = hbPurchaseModels,
            allSales = hbSaleModels,
            defaultActionMode = defaultAction,
            accountSnapshot = accountSnapshot,
            allStorePurchases = storePurchases,
            allStoreSales = storeSales,
            defaultSourceModule = "TOKO_BARANG",
            onDismiss = { movementTargetPair = null },
            onSave = { entry, allocations ->
                onSaveDebtEntry(entry, allocations) {
                    movementTargetPair = null
                }
            }
        )
    }

    crossOffsetTargetPartyName?.let { partyName ->
        val payables = remember(partyName, hbPurchaseModels, storePurchases) {
            CrossNoteOffsetEngine.buildPayableCandidates(
                partyName = partyName,
                hasilBumiPurchases = hbPurchaseModels,
                storePurchases = storePurchases
            )
        }
        val receivables = remember(partyName, hbSaleModels, storeSales) {
            CrossNoteOffsetEngine.buildReceivableCandidates(
                partyName = partyName,
                hasilBumiSales = hbSaleModels,
                storeSales = storeSales
            )
        }
        CrossNoteOffsetDialog(
            partyName = partyName,
            payableCandidates = payables,
            receivableCandidates = receivables,
            onDismiss = { crossOffsetTargetPartyName = null },
            onConfirmOffset = { plan ->
                onApplyCrossNoteOffset(plan) {
                    crossOffsetTargetPartyName = null
                }
            }
        )
    }

    // Profile Editor ONLY opens when user clicks "Edit Profil"
    editingContact?.let { target ->
        CustomerEditProfileDialog(
            initialContact = target.takeIf { it.id.isNotBlank() },
            fallbackName = target.name,
            fallbackContactType = resolveStoreRole(target),
            isStoreMode = true,
            onDismiss = { editingContact = null },
            onSave = { updated ->
                onSaveContact(updated)
                selectedTab = if (resolveStoreRole(updated) == ContactType.SUPPLIER) 1 else 0
                if (selectedContactForHistory != null) {
                    selectedContactForHistory = updated
                }
                editingContact = null
            },
            onDelete = if (target.id.isNotBlank()) {
                { contact ->
                    onDeleteContact(contact)
                    editingContact = null
                    selectedContactForHistory = null
                }
            } else null
        )
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var address by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var selectedType by remember(activeContactType) { mutableStateOf(activeContactType) }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Tambah Pelanggan / Supplier", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedType == ContactType.BUYER,
                            onClick = { selectedType = ContactType.BUYER },
                            label = { Text("Pelanggan", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("store_add_contact_type_buyer")
                        )
                        FilterChip(
                            selected = selectedType == ContactType.SUPPLIER,
                            onClick = { selectedType = ContactType.SUPPLIER },
                            label = { Text("Supplier", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("store_add_contact_type_supplier")
                        )
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Alamat Lengkap *") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("No. HP / WA") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.trim().isEmpty()) {
                        err = "Nama wajib diisi."
                        return@Button
                    }
                    if (address.trim().isEmpty()) {
                        err = "Alamat wajib diisi untuk kontak Mode Toko."
                        return@Button
                    }
                    onSaveContact(
                        CustomerContact(
                            contactType = selectedType.name,
                            storeContactType = selectedType.name,
                            name = name.trim(),
                            address = address.trim(),
                            phone = phone.trim()
                        )
                    )
                    selectedTab = if (selectedType == ContactType.SUPPLIER) 1 else 0
                    showAddDialog = false
                }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Batal") }
            }
        )
    }
}
