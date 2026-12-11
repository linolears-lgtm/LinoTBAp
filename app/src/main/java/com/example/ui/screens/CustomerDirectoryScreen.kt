package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.data.model.DebtActionMode
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.SyncedSale
import com.example.data.model.SyncedTransaction
import com.example.data.model.UiState
import com.example.domain.PartyBalanceCalculator
import com.example.domain.Formatters
import com.example.domain.PartyLedgerSummary
import com.example.domain.ReceiptDataBuilder
import com.example.ui.components.PrintReceiptOptionsDialog
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.components.scaffoldImeContentPadding
import com.example.ui.components.screenScaffoldInsets
import com.example.ui.screens.customers.CustomerCreateDialog
import com.example.ui.screens.customers.CustomerDetailDialog
import com.example.ui.screens.customers.CustomerDetailPane
import com.example.ui.components.AdminPinDeleteConfirmDialog
import com.example.ui.screens.customers.DebtMovementDialog
import com.example.ui.screens.customers.FinancialMutationReceiptDialog
import com.example.ui.screens.customers.PartyHighlightMode
import com.example.ui.screens.customers.PartySummaryCard
import com.example.ui.screens.riwayat.EmptyDetailPanePlaceholder
import com.example.ui.screens.riwayat.SaleDetailDialog
import com.example.ui.screens.riwayat.TransactionDetailDialog
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.util.ReceiptExporter
import com.example.util.ThermalReceiptPrinter
import com.example.viewmodel.AppViewModel
import java.util.Locale

private enum class DirectorySortMode(val label: String) {
    HIGHEST("Saldo Terbanyak"),
    LOWEST("Saldo Tersedikit"),
    NAME_ASC("Nama A–Z")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerDirectoryScreen(
    appViewModel: AppViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val adaptive = LocalAdaptiveLayout.current
    val partySummaries by appViewModel.partySummaries.collectAsStateWithLifecycle()
    val transactionsState by appViewModel.transactionsState.collectAsStateWithLifecycle()
    val salesState by appViewModel.salesState.collectAsStateWithLifecycle()
    val debtEntries by appViewModel.debtEntries.collectAsStateWithLifecycle()
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()
    val statusBanner by appViewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        appViewModel.clearStatusBanner()
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(DirectorySortMode.HIGHEST) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var selectedPartyKey by remember { mutableStateOf<String?>(null) }
    var dialogPartyKey by remember { mutableStateOf<String?>(null) }
    var movementTargetParty by remember { mutableStateOf<PartyLedgerSummary?>(null) }
    var pendingDeleteContact by remember { mutableStateOf<CustomerContact?>(null) }

    var previewPurchaseDetail by remember { mutableStateOf<SyncedTransaction?>(null) }
    var previewSaleDetail by remember { mutableStateOf<SyncedSale?>(null) }
    var previewDebtEntry by remember { mutableStateOf<DebtLedgerEntry?>(null) }
    var pendingDeletePurchase by remember { mutableStateOf<SyncedTransaction?>(null) }
    var pendingDeleteSale by remember { mutableStateOf<SyncedSale?>(null) }
    var pendingDeleteDebtEntry by remember { mutableStateOf<DebtLedgerEntry?>(null) }
    var pendingPrintPurchase by remember { mutableStateOf<SyncedTransaction?>(null) }
    var pendingPrintSale by remember { mutableStateOf<SyncedSale?>(null) }
    var pendingPrintDebtEntry by remember { mutableStateOf<DebtLedgerEntry?>(null) }

    val activeType = if (selectedTab == 0) ContactType.SUPPLIER else ContactType.BUYER
    val idLocale = remember { Locale("id", "ID") }

    val supplierCount = remember(partySummaries) {
        partySummaries.count { it.contactType == ContactType.SUPPLIER }
    }
    val buyerCount = remember(partySummaries) {
        partySummaries.count { it.contactType == ContactType.BUYER }
    }

    val filteredList = remember(partySummaries, activeType, searchQuery, sortMode) {
        val q = searchQuery.trim().lowercase(idLocale)
        val base = partySummaries.filter { party ->
            party.contactType == activeType && (
                q.isEmpty() ||
                    party.name.lowercase(idLocale).contains(q) ||
                    party.address.lowercase(idLocale).contains(q) ||
                    party.phone.lowercase(idLocale).contains(q)
                )
        }
        when (sortMode) {
            DirectorySortMode.HIGHEST -> base.sortedWith(
                compareByDescending<PartyLedgerSummary> { it.currentReceivable + it.currentPayable }
                    .thenBy { it.name.lowercase(idLocale) }
            )
            DirectorySortMode.LOWEST -> base.sortedWith(
                compareBy<PartyLedgerSummary> { it.currentReceivable + it.currentPayable }
                    .thenBy { it.name.lowercase(idLocale) }
            )
            DirectorySortMode.NAME_ASC -> base.sortedBy { it.name.lowercase(idLocale) }
        }
    }

    val activePaneParty = remember(filteredList, selectedPartyKey) {
        filteredList.firstOrNull { it.key == selectedPartyKey } ?: filteredList.firstOrNull()
    }
    val dialogParty = remember(partySummaries, dialogPartyKey) {
        dialogPartyKey?.let { key -> partySummaries.firstOrNull { it.key == key } }
    }

    val allPurchases = remember(transactionsState) {
        (transactionsState as? UiState.Success)?.data.orEmpty()
    }
    val allSales = remember(salesState) {
        (salesState as? UiState.Success)?.data.orEmpty()
    }

    Scaffold(
        contentWindowInsets = screenScaffoldInsets(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text("Catatan Customer", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "$supplierCount supplier • $buyerCount buyer",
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
                                    .testTag("customer_directory_back_button")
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
                        text = { Text("Nasabah / Supplier ($supplierCount)", maxLines = 1) },
                        modifier = Modifier.testTag("customer_tab_supplier")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Buyer / Customer ($buyerCount)", maxLines = 1) },
                        modifier = Modifier.testTag("customer_tab_buyer")
                    )
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateDialog = true },
                icon = { Icon(Icons.Filled.PersonAdd, contentDescription = "Tambah Langganan") },
                text = { Text(if (activeType == ContactType.SUPPLIER) "Tambah Supplier" else "Tambah Buyer") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_customer_fab")
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .scaffoldImeContentPadding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (adaptive.useListDetail) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = adaptive.maxContentWidth)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(0.44f)
                            .fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item(key = "directory_search_and_sort") {
                            DirectorySearchAndSortHeader(
                                searchQuery = searchQuery,
                                onSearchChange = { searchQuery = it },
                                sortMode = sortMode,
                                onSortChange = { sortMode = it }
                            )
                        }

                        if (filteredList.isEmpty()) {
                            item(key = "directory_empty") {
                                DirectoryEmptyCard(activeType = activeType, searchQuery = searchQuery)
                            }
                        } else {
                            items(filteredList, key = { it.key }) { party ->
                                PartySummaryCard(
                                    party = party,
                                    showRoleBadge = false,
                                    highlightMode = PartyHighlightMode.BOTH,
                                    isSelected = party.key == activePaneParty?.key,
                                    onCardClick = { selectedPartyKey = party.key },
                                    onRecordMovementClick = { movementTargetParty = party }
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(0.56f)
                            .fillMaxHeight()
                            .padding(bottom = 76.dp)
                    ) {
                        val paneParty = activePaneParty
                        if (paneParty != null) {
                            val partyNormalized = PartyBalanceCalculator.normalizeName(paneParty.name)
                            val filteredPurchases = remember(allPurchases, paneParty.contactType, partyNormalized) {
                                if (paneParty.contactType == ContactType.SUPPLIER) {
                                    allPurchases.filter {
                                        PartyBalanceCalculator.normalizeName(it.transaction.sellerName) == partyNormalized
                                    }
                                } else emptyList()
                            }
                            val filteredSales = remember(allSales, paneParty.contactType, partyNormalized) {
                                if (paneParty.contactType == ContactType.BUYER) {
                                    allSales.filter {
                                        PartyBalanceCalculator.normalizeName(it.sale.buyerName) == partyNormalized
                                    }
                                } else emptyList()
                            }
                            val filteredDebts = remember(debtEntries, paneParty.contactType, partyNormalized) {
                                debtEntries.filter {
                                    it.resolvedContactType() == paneParty.contactType &&
                                        PartyBalanceCalculator.normalizeName(it.contactName) == partyNormalized
                                }
                            }

                            CustomerDetailPane(
                                party = paneParty,
                                partyPurchases = filteredPurchases,
                                partySales = filteredSales,
                                partyDebtEntries = filteredDebts,
                                onSaveProfile = { updated ->
                                    appViewModel.saveContact(updated) {}
                                },
                                onDeleteProfile = { contact ->
                                    pendingDeleteContact = contact
                                },
                                onOpenDebtMovement = { movementTargetParty = paneParty },
                                onOpenPurchaseDetail = { tx -> previewPurchaseDetail = tx },
                                onOpenSaleDetail = { sale -> previewSaleDetail = sale },
                                onOpenDebtEntryDetail = { entry -> previewDebtEntry = entry },
                                onDeleteDebtEntry = { entry -> pendingDeleteDebtEntry = entry }
                            )
                        } else {
                            EmptyDetailPanePlaceholder(
                                title = "Pilih Langganan",
                                subtitle = "Ketuk salah satu nama di daftar kiri untuk melihat saldo, edit profil, atau buka riwayat nota."
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = adaptive.maxContentWidth),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "directory_search_and_sort") {
                        DirectorySearchAndSortHeader(
                            searchQuery = searchQuery,
                            onSearchChange = { searchQuery = it },
                            sortMode = sortMode,
                            onSortChange = { sortMode = it }
                        )
                    }

                    if (filteredList.isEmpty()) {
                        item(key = "directory_empty") {
                            DirectoryEmptyCard(activeType = activeType, searchQuery = searchQuery)
                        }
                    } else {
                        items(filteredList, key = { it.key }) { party ->
                            PartySummaryCard(
                                party = party,
                                showRoleBadge = false,
                                highlightMode = PartyHighlightMode.BOTH,
                                isSelected = false,
                                onCardClick = {
                                    selectedPartyKey = party.key
                                    dialogPartyKey = party.key
                                },
                                onRecordMovementClick = { movementTargetParty = party }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CustomerCreateDialog(
            initialType = activeType,
            onDismiss = { showCreateDialog = false },
            onSave = { contact ->
                appViewModel.saveContact(contact) {
                    showCreateDialog = false
                }
            }
        )
    }

    val modalParty = if (!adaptive.useListDetail) dialogParty else null
    if (modalParty != null) {
        val partyNormalized = PartyBalanceCalculator.normalizeName(modalParty.name)
        val filteredPurchases = remember(allPurchases, modalParty.contactType, partyNormalized) {
            if (modalParty.contactType == ContactType.SUPPLIER) {
                allPurchases.filter {
                    PartyBalanceCalculator.normalizeName(it.transaction.sellerName) == partyNormalized
                }
            } else emptyList()
        }
        val filteredSales = remember(allSales, modalParty.contactType, partyNormalized) {
            if (modalParty.contactType == ContactType.BUYER) {
                allSales.filter {
                    PartyBalanceCalculator.normalizeName(it.sale.buyerName) == partyNormalized
                }
            } else emptyList()
        }
        val filteredDebts = remember(debtEntries, modalParty.contactType, partyNormalized) {
            debtEntries.filter {
                it.resolvedContactType() == modalParty.contactType &&
                    PartyBalanceCalculator.normalizeName(it.contactName) == partyNormalized
            }
        }

        CustomerDetailDialog(
            party = modalParty,
            partyPurchases = filteredPurchases,
            partySales = filteredSales,
            partyDebtEntries = filteredDebts,
            onDismiss = { dialogPartyKey = null },
            onSaveProfile = { updated ->
                appViewModel.saveContact(updated) {
                    dialogPartyKey = null
                }
            },
            onDeleteProfile = { contact ->
                dialogPartyKey = null
                pendingDeleteContact = contact
            },
            onOpenDebtMovement = {
                movementTargetParty = modalParty
            },
            onOpenPurchaseDetail = { tx -> previewPurchaseDetail = tx },
            onOpenSaleDetail = { sale -> previewSaleDetail = sale },
            onOpenDebtEntryDetail = { entry -> previewDebtEntry = entry },
            onDeleteDebtEntry = { entry -> pendingDeleteDebtEntry = entry }
        )
    }

    val moveTarget = movementTargetParty
    if (moveTarget != null) {
        val defaultAction = when {
            moveTarget.netBalance < -0.5 -> DebtActionMode.BAYAR
            moveTarget.netBalance > 0.5 -> DebtActionMode.TERIMA
            moveTarget.contactType == ContactType.SUPPLIER -> DebtActionMode.BAYAR
            else -> DebtActionMode.TERIMA
        }
        DebtMovementDialog(
            party = moveTarget,
            allPurchases = allPurchases.map { it.transaction },
            allSales = allSales.map { it.sale },
            defaultActionMode = defaultAction,
            onDismiss = { movementTargetParty = null },
            onSave = { entry, allocations ->
                appViewModel.saveDebtEntry(entry, allocations) {
                    movementTargetParty = null
                }
            }
        )
    }

    val delContact = pendingDeleteContact
    if (delContact != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteContact = null },
            title = { Text("Hapus Profil Langganan?") },
            text = {
                Text("Profil \"${delContact.name}\" beserta saldo awalnya akan dihapus. Riwayat nota pembelian/penjualan tetap aman.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        appViewModel.deleteContact(delContact.id, delContact.name)
                        pendingDeleteContact = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteContact = null }) { Text("Batal") }
            }
        )
    }

    val detailPurchase = previewPurchaseDetail
    if (detailPurchase != null) {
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
            profile = businessProfile,
            paymentHistory = purchaseHistory,
            partyNetBalance = purchaseBalance,
            onDismiss = { previewPurchaseDetail = null },
            onPrintNota = { pendingPrintPurchase = detailPurchase },
            onSharePng = {
                ReceiptExporter.shareReceiptPngToWhatsApp(
                    context = context,
                    transaction = detailPurchase.transaction,
                    profile = businessProfile,
                    paymentHistory = purchaseHistory,
                    partyNetBalance = purchaseBalance
                )
            },
            onDeleteClick = {
                pendingDeletePurchase = detailPurchase
                previewPurchaseDetail = null
            }
        )
    }

    val detailSale = previewSaleDetail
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
            onDismiss = { previewSaleDetail = null },
            onPrintNota = { pendingPrintSale = detailSale },
            onDeleteClick = {
                pendingDeleteSale = detailSale
                previewSaleDetail = null
            }
        )
    }

    val detailDebt = previewDebtEntry
    if (detailDebt != null) {
        val linkedNotes = remember(detailDebt, allPurchases, allSales) {
            ReceiptDataBuilder.buildLinkedNoteSummaries(
                entry = detailDebt,
                purchases = allPurchases.map { it.transaction },
                sales = allSales.map { it.sale }
            )
        }
        val entryPartyBalance = remember(detailDebt, partySummaries) {
            ReceiptDataBuilder.resolvePartyNetBalance(
                detailDebt.resolvedContactType(),
                detailDebt.contactName,
                partySummaries
            )
        }
        FinancialMutationReceiptDialog(
            entry = detailDebt,
            profile = businessProfile,
            linkedNotes = linkedNotes,
            partyNetBalance = entryPartyBalance,
            onDismiss = { previewDebtEntry = null },
            onPrintReceipt = { pendingPrintDebtEntry = detailDebt },
            onSharePng = {
                ReceiptExporter.shareFinancialReceiptPngToWhatsApp(
                    context = context,
                    entry = detailDebt,
                    profile = businessProfile,
                    linkedNotes = linkedNotes,
                    partyNetBalance = entryPartyBalance
                )
            },
            onDeleteEntry = {
                pendingDeleteDebtEntry = detailDebt
                previewDebtEntry = null
            }
        )
    }

    val delPurchase = pendingDeletePurchase
    if (delPurchase != null) {
        AdminPinDeleteConfirmDialog(
            appViewModel = appViewModel,
            itemTitle = "Hapus Nota Pembelian?",
            itemDescription = "${delPurchase.transaction.sellerName} • ${delPurchase.transaction.commodityName} (${Formatters.formatRupiah(delPurchase.transaction.totalPrice)})",
            onDismiss = { pendingDeletePurchase = null },
            onDeleteAuthorized = {
                appViewModel.deleteTransaction(delPurchase.transaction.id)
                pendingDeletePurchase = null
            }
        )
    }

    val delSale = pendingDeleteSale
    if (delSale != null) {
        AdminPinDeleteConfirmDialog(
            appViewModel = appViewModel,
            itemTitle = "Hapus Nota Penjualan?",
            itemDescription = "${delSale.sale.buyerName} • ${delSale.sale.commodityName} (${Formatters.formatRupiah(delSale.sale.totalRevenue)})",
            onDismiss = { pendingDeleteSale = null },
            onDeleteAuthorized = {
                appViewModel.deleteSale(delSale.sale.id)
                pendingDeleteSale = null
            }
        )
    }

    val delDebt = pendingDeleteDebtEntry
    if (delDebt != null) {
        AdminPinDeleteConfirmDialog(
            appViewModel = appViewModel,
            itemTitle = "Hapus Mutasi Utang / Simpanan?",
            itemDescription = "${delDebt.contactName} • ${Formatters.formatRupiah(delDebt.amount)} (${delDebt.note.ifBlank { delDebt.resolvedEntryType().name }})",
            onDismiss = { pendingDeleteDebtEntry = null },
            onDeleteAuthorized = {
                appViewModel.deleteDebtEntry(delDebt)
                pendingDeleteDebtEntry = null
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

    val printDebt = pendingPrintDebtEntry
    if (printDebt != null) {
        val linkedNotes = remember(printDebt, allPurchases, allSales) {
            ReceiptDataBuilder.buildLinkedNoteSummaries(
                entry = printDebt,
                purchases = allPurchases.map { it.transaction },
                sales = allSales.map { it.sale }
            )
        }
        val entryPartyBalance = remember(printDebt, partySummaries) {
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
                    context = context,
                    entry = printDebt,
                    profile = businessProfile,
                    linkedNotes = linkedNotes,
                    partyNetBalance = entryPartyBalance
                )
            },
            onPrintViaSystemService = {
                ThermalReceiptPrinter.printFinancialReceiptViaAndroidService(
                    context = context,
                    entry = printDebt,
                    profile = businessProfile,
                    linkedNotes = linkedNotes,
                    partyNetBalance = entryPartyBalance
                )
            },
            onDismiss = { pendingPrintDebtEntry = null }
        )
    }
}

@Composable
private fun DirectorySearchAndSortHeader(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    sortMode: DirectorySortMode,
    onSortChange: (DirectorySortMode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Cari nama, desa/alamat, atau no. telepon...") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Cari"
                )
            },
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "Hapus pencarian")
                    }
                }
            } else null,
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("customer_search_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DirectorySortMode.entries.forEach { mode ->
                FilterChip(
                    selected = sortMode == mode,
                    onClick = { onSortChange(mode) },
                    label = { Text(mode.label, fontSize = 11.sp) },
                    modifier = Modifier.testTag("customer_sort_${mode.name}")
                )
            }
        }
    }
}

@Composable
private fun DirectoryEmptyCard(
    activeType: ContactType,
    searchQuery: String
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.People,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = if (searchQuery.isBlank()) {
                    "Belum ada data ${activeType.label}"
                } else {
                    "Tidak ditemukan hasil untuk \"$searchQuery\""
                },
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "Ketuk tombol Tambah di pojok kanan bawah untuk menyimpan nama langganan, alamat/desa, no. telepon, dan saldo utang/piutang awal.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
