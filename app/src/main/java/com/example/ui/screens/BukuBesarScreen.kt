package com.example.ui.screens

import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.RichTooltip
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.MenuLayoutScope
import com.example.data.model.PaymentMethod
import com.example.data.model.UiState
import com.example.data.model.WidgetHostTarget
import com.example.domain.CommodityStockSummary
import com.example.domain.Formatters
import com.example.ui.components.PlacedAddOnWidgetsHost
import com.example.ui.components.ProvideMenuLayoutScale
import com.example.ui.screens.ledger.CommodityStockHistoryDialog
import com.example.ui.screens.ledger.LedgerFinanceTab
import com.example.ui.screens.ledger.LedgerProfitTab
import com.example.ui.screens.ledger.NonOperationalTab
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.viewmodel.AppViewModel
import java.util.Calendar
import java.util.Locale

private data class CommodityBreakdown(
    val commodityName: String,
    val txCount: Int,
    val totalGrossKg: Double,
    val totalNetKg: Double,
    val totalSacks: Long,
    val totalValueRp: Double
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BukuBesarScreen(
    appViewModel: AppViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToExpenses: () -> Unit = {},
    onNavigateToCashMutation: (PaymentMethod) -> Unit = {},
    initialTab: Int = 0,
    canWrite: Boolean = true,
    onRequireUpgrade: (String) -> Unit = {}
) {
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()
    val contacts by appViewModel.contacts.collectAsStateWithLifecycle()
    val debtEntries by appViewModel.debtEntries.collectAsStateWithLifecycle()
    val transactionsState by appViewModel.transactionsState.collectAsStateWithLifecycle()
    val salesState by appViewModel.salesState.collectAsStateWithLifecycle()
    val expensesState by appViewModel.expensesState.collectAsStateWithLifecycle()
    val cashJournalsState by appViewModel.cashJournalsState.collectAsStateWithLifecycle()
    val nonOperationalEntries by appViewModel.nonOperationalEntries.collectAsStateWithLifecycle()
    val storeProducts by appViewModel.storeProductsMirror.collectAsStateWithLifecycle()
    val storeSales by appViewModel.storeSalesMirror.collectAsStateWithLifecycle()
    val storePurchases by appViewModel.storePurchasesMirror.collectAsStateWithLifecycle()
    val storeStockAdjustments by appViewModel.storeAdjustmentsMirror.collectAsStateWithLifecycle()
    val financialSummary by appViewModel.financialSummary.collectAsStateWithLifecycle()
    val financialAccounts by appViewModel.financialAccounts.collectAsStateWithLifecycle()
    val multiAccountSnapshot by appViewModel.multiAccountSnapshot.collectAsStateWithLifecycle()
    val commodityStocks by appViewModel.commodityStocks.collectAsStateWithLifecycle()
    val savedCommodities by appViewModel.savedCommodities.collectAsStateWithLifecycle()
    val statusBanner by appViewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        appViewModel.clearStatusBanner()
    }

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    val tabTitles = listOf("Stok", "Keuangan", "Laporan", "Non-Ops")
    val tabDescriptions = remember {
        listOf(
            "Stok & Pembelian: Pantau sisa stok komoditas Hasil Bumi (FIFO), akumulasi selisih susut, dan filter riwayat beli per penjual/barang.",
            "Keuangan & Kas: Cek saldo Kas Tunai & Bank per akun, atur saldo awal, pindah saldo antar rekening, serta catat pemasukan lain.",
            "Laporan Global: Laporan Laba Rugi dan Posisi Neraca menyeluruh (gabungan Hasil Bumi, Mode Toko, Pengeluaran & Kerugian Stok).",
            "Keuangan Non-Operasional: Catat Investasi Aset (CAPEX), Tarik Keuntungan (Prive) & Pengeluaran Pribadi — tercermin di Neraca tanpa memotong Laba Bersih usaha."
        )
    }
    var showTabTooltipBanner by remember { mutableStateOf(false) }
    val tooltipScope = rememberCoroutineScope()

    var selectedSeller by remember { mutableStateOf<String?>(null) }
    var selectedCommodity by remember { mutableStateOf<String?>(null) }
    var dateRangeStartMillis by remember { mutableStateOf<Long?>(null) }
    var dateRangeEndMillis by remember { mutableStateOf<Long?>(null) }
    var showDateRangeDialog by remember { mutableStateOf(false) }
    var inspectedStockCommodity by remember { mutableStateOf<String?>(null) }

    val allTransactions = remember(transactionsState) {
        (transactionsState as? UiState.Success)?.data?.map { it.transaction }.orEmpty()
    }
    val allSales = remember(salesState) {
        (salesState as? UiState.Success)?.data?.map { it.sale }.orEmpty()
    }
    val allExpenses = remember(expensesState) {
        (expensesState as? UiState.Success)?.data?.map { it.expense }.orEmpty()
    }
    val allCashJournals = remember(cashJournalsState) {
        (cashJournalsState as? UiState.Success)?.data?.map { it.entry }.orEmpty()
    }

    val sellerOptions = remember(allTransactions) {
        allTransactions
            .map { it.sellerName.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedBy { it.lowercase(Locale("id", "ID")) }
    }

    val commodityOptions = remember(allTransactions) {
        allTransactions
            .map { it.commodityName.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedBy { it.lowercase(Locale("id", "ID")) }
    }

    val filteredTransactions = remember(
        allTransactions,
        selectedSeller,
        selectedCommodity,
        dateRangeStartMillis,
        dateRangeEndMillis
    ) {
        val startBound = dateRangeStartMillis?.let { startOfDayMillis(it) }
        val endBound = dateRangeEndMillis?.let { endOfDayMillis(it) }
        allTransactions.filter { tx ->
            val matchSeller = selectedSeller == null || tx.sellerName.equals(selectedSeller, ignoreCase = true)
            val matchCommodity = selectedCommodity == null || tx.commodityName.equals(selectedCommodity, ignoreCase = true)
            val matchStart = startBound == null || tx.transactionDateMillis >= startBound
            val matchEnd = endBound == null || tx.transactionDateMillis <= endBound
            matchSeller && matchCommodity && matchStart && matchEnd
        }
    }

    val totalBrutoKg = remember(filteredTransactions) { filteredTransactions.sumOf { it.grossWeightKg } }
    val totalNettoKg = remember(filteredTransactions) { filteredTransactions.sumOf { it.netWeightKg } }
    val totalKarung = remember(filteredTransactions) { filteredTransactions.sumOf { it.sackCount } }
    val totalNilaiRp = remember(filteredTransactions) { filteredTransactions.sumOf { it.totalPrice } }

    val breakdowns = remember(filteredTransactions) {
        filteredTransactions
            .groupBy { it.commodityName }
            .map { (commodity, list) ->
                CommodityBreakdown(
                    commodityName = commodity,
                    txCount = list.size,
                    totalGrossKg = list.sumOf { it.grossWeightKg },
                    totalNetKg = list.sumOf { it.netWeightKg },
                    totalSacks = list.sumOf { it.sackCount },
                    totalValueRp = list.sumOf { it.totalPrice }
                )
            }
            .sortedByDescending { it.totalValueRp }
    }

    val adaptive = LocalAdaptiveLayout.current

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "Buku Besar & Keuangan",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "${allTransactions.size} beli • ${allSales.size} jual • ${allExpenses.size} beban",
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
                                    .testTag("buku_besar_back_button")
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
                            onClick = { showTabTooltipBanner = !showTabTooltipBanner },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("buku_besar_tab_help_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.HelpOutline,
                                contentDescription = "Penjelasan Fungsi Tab Buku Besar",
                                tint = if (showTabTooltipBanner) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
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
                    tabTitles.forEachIndexed { idx, title ->
                        val tooltipState = rememberTooltipState(isPersistent = false)
                        TooltipBox(
                            positionProvider = TooltipDefaults.rememberRichTooltipPositionProvider(),
                            tooltip = {
                                RichTooltip(
                                    title = { Text("Tab $title", fontWeight = FontWeight.Bold) },
                                    action = {
                                        TextButton(onClick = { tooltipState.dismiss() }) {
                                            Text("Tutup")
                                        }
                                    }
                                ) {
                                    Text(
                                        text = tabDescriptions[idx],
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            },
                            state = tooltipState
                        ) {
                            Tab(
                                selected = selectedTab == idx,
                                onClick = {
                                    if (selectedTab == idx) {
                                        tooltipScope.launch { tooltipState.show() }
                                    } else {
                                        selectedTab = idx
                                    }
                                },
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Icon(
                                            imageVector = Icons.Filled.Info,
                                            contentDescription = "Info Tab $title",
                                            modifier = Modifier.size(13.dp),
                                            tint = if (selectedTab == idx) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                            }
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("buku_besar_tab_$idx")
                            )
                        }
                    }
                }
                AnimatedVisibility(visible = showTabTooltipBanner) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("buku_besar_tab_tooltip_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = tabDescriptions[selectedTab],
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { showTabTooltipBanner = false },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Tutup Penjelasan",
                                    modifier = Modifier.size(16.dp)
                                )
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
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                transactionsState is UiState.Loading && salesState is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                selectedTab == 1 -> {
                    LedgerFinanceTab(
                        summary = financialSummary,
                        accountSnapshot = multiAccountSnapshot,
                        purchases = allTransactions,
                        sales = allSales,
                        cashJournals = allCashJournals,
                        onSaveInitialBalances = { cash, bank ->
                            if (canWrite) appViewModel.saveInitialBalances(cash, bank)
                            else onRequireUpgrade("Mode Read-Only aktif. Berlangganan untuk mengubah saldo awal.")
                        },
                        onOpenExpenseBook = onNavigateToExpenses,
                        onOpenCashMutation = onNavigateToCashMutation,
                        onSaveCashJournal = { entry ->
                            if (canWrite) appViewModel.saveCashJournal(entry)
                            else onRequireUpgrade("Mode Read-Only aktif. Berlangganan untuk mencatat jurnal kas.")
                        }
                    )
                }

                selectedTab == 2 -> {
                    LedgerProfitTab(
                        profile = businessProfile,
                        contacts = contacts,
                        purchases = allTransactions,
                        sales = allSales,
                        debtEntries = debtEntries,
                        expenses = allExpenses,
                        cashJournals = allCashJournals,
                        financialAccounts = financialAccounts,
                        nonOperationalEntries = nonOperationalEntries,
                        storeProducts = storeProducts,
                        storeSales = storeSales,
                        storePurchases = storePurchases,
                        storeStockAdjustments = storeStockAdjustments,
                        hasStaffEceranAccounts = multiAccountSnapshot.staffEceranAccounts.isNotEmpty(),
                        availableCommodities = savedCommodities,
                        onOpenExpenseBook = onNavigateToExpenses
                    )
                }

                selectedTab == 3 -> {
                    NonOperationalTab(
                        entries = nonOperationalEntries,
                        multiAccountSnapshot = multiAccountSnapshot,
                        canWrite = canWrite,
                        onRequireUpgrade = onRequireUpgrade,
                        onSaveEntry = { entry -> appViewModel.saveNonOperationalEntry(entry) },
                        onDeleteEntry = { entry -> appViewModel.deleteNonOperationalEntry(entry.id) }
                    )
                }

                else -> {
                    PurchasesAndStockTab(
                        allTransactionsEmpty = allTransactions.isEmpty(),
                        sellerOptions = sellerOptions,
                        commodityOptions = commodityOptions,
                        selectedSeller = selectedSeller,
                        selectedCommodity = selectedCommodity,
                        dateRangeStartMillis = dateRangeStartMillis,
                        dateRangeEndMillis = dateRangeEndMillis,
                        totalBrutoKg = totalBrutoKg,
                        totalNettoKg = totalNettoKg,
                        totalKarung = totalKarung,
                        totalNilaiRp = totalNilaiRp,
                        breakdowns = breakdowns,
                        commodityStocks = commodityStocks,
                        onSelectSeller = { selectedSeller = it },
                        onClearSeller = { selectedSeller = null },
                        onSelectCommodity = { selectedCommodity = it },
                        onClearCommodity = { selectedCommodity = null },
                        onOpenDateRange = { showDateRangeDialog = true },
                        onClearDateRange = {
                            dateRangeStartMillis = null
                            dateRangeEndMillis = null
                        },
                        onClickCommodityStock = { stockName -> inspectedStockCommodity = stockName }
                    )
                }
            }
        }
    }

    inspectedStockCommodity?.let { commodity ->
        CommodityStockHistoryDialog(
            commodityName = commodity,
            purchases = allTransactions,
            sales = allSales,
            onDismiss = { inspectedStockCommodity = null }
        )
    }

    if (showDateRangeDialog) {
        val rangeState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = dateRangeStartMillis,
            initialSelectedEndDateMillis = dateRangeEndMillis
        )
        DatePickerDialog(
            onDismissRequest = { showDateRangeDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        dateRangeStartMillis = rangeState.selectedStartDateMillis
                        dateRangeEndMillis = rangeState.selectedEndDateMillis ?: rangeState.selectedStartDateMillis
                        showDateRangeDialog = false
                    }
                ) { Text("Terapkan", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangeDialog = false }) { Text("Batal") }
            }
        ) {
            DateRangePicker(
                state = rangeState,
                title = {
                    Text(
                        text = "Pilih Rentang Tanggal",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 20.dp, top = 16.dp)
                    )
                },
                modifier = Modifier.height(460.dp)
            )
        }
    }
}

@Composable
private fun PurchasesAndStockTab(
    allTransactionsEmpty: Boolean,
    sellerOptions: List<String>,
    commodityOptions: List<String>,
    selectedSeller: String?,
    selectedCommodity: String?,
    dateRangeStartMillis: Long?,
    dateRangeEndMillis: Long?,
    totalBrutoKg: Double,
    totalNettoKg: Double,
    totalKarung: Long,
    totalNilaiRp: Double,
    breakdowns: List<CommodityBreakdown>,
    commodityStocks: List<CommodityStockSummary>,
    onSelectSeller: (String) -> Unit,
    onClearSeller: () -> Unit,
    onSelectCommodity: (String) -> Unit,
    onClearCommodity: () -> Unit,
    onOpenDateRange: () -> Unit,
    onClearDateRange: () -> Unit,
    onClickCommodityStock: (String) -> Unit
) {
    val adaptive = LocalAdaptiveLayout.current
    ProvideMenuLayoutScale(MenuLayoutScope.BUKU_BESAR) { menuSpec ->
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = adaptive.maxContentWidth),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = (14f * menuSpec.paddingFactor).dp),
        verticalArrangement = Arrangement.spacedBy((14f * menuSpec.paddingFactor).dp)
    ) {
        item(key = "buku_besar_addon_widgets", contentType = "addon_widgets") {
            PlacedAddOnWidgetsHost(
                hostTarget = WidgetHostTarget.MENU_BUKU_BESAR,
                commodityStocks = commodityStocks
            )
        }
        item(key = "purchase_filter_card", contentType = "filter") {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "FILTER DINAMIS PEMBELIAN",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (adaptive.useTwoColumnCards) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                DynamicFilterDropdownRow(
                                    label = "Nama Penjual",
                                    placeholder = "Pilih penjual tersimpan",
                                    selectedValue = selectedSeller,
                                    options = sellerOptions,
                                    onSelect = onSelectSeller,
                                    onClear = onClearSeller,
                                    testTagPrefix = "filter_seller"
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                DynamicFilterDropdownRow(
                                    label = "Jenis Barang",
                                    placeholder = "Pilih barang tersimpan",
                                    selectedValue = selectedCommodity,
                                    options = commodityOptions,
                                    onSelect = onSelectCommodity,
                                    onClear = onClearCommodity,
                                    testTagPrefix = "filter_commodity"
                                )
                            }
                        }
                    } else {
                        DynamicFilterDropdownRow(
                            label = "Nama Penjual",
                            placeholder = "Pilih penjual tersimpan",
                            selectedValue = selectedSeller,
                            options = sellerOptions,
                            onSelect = onSelectSeller,
                            onClear = onClearSeller,
                            testTagPrefix = "filter_seller"
                        )

                        DynamicFilterDropdownRow(
                            label = "Jenis Barang",
                            placeholder = "Pilih barang tersimpan",
                            selectedValue = selectedCommodity,
                            options = commodityOptions,
                            onSelect = onSelectCommodity,
                            onClear = onClearCommodity,
                            testTagPrefix = "filter_commodity"
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenDateRange,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("filter_date_range_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DateRange,
                                contentDescription = "Pilih Rentang Tanggal",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (dateRangeStartMillis != null && dateRangeEndMillis != null) {
                                    "${Formatters.formatDateShort(dateRangeStartMillis)} – ${Formatters.formatDateShort(dateRangeEndMillis)}"
                                } else if (dateRangeStartMillis != null) {
                                    "Mulai ${Formatters.formatDateShort(dateRangeStartMillis)}"
                                } else {
                                    "Filter Rentang Tanggal"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (dateRangeStartMillis != null || dateRangeEndMillis != null) {
                            IconButton(
                                onClick = onClearDateRange,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("clear_date_range_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Hapus Filter Tanggal",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "purchase_metrics_card", contentType = "metrics") {
            if (adaptive.useFourColumnKpi) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LedgerMetricCard(
                        title = "Total Berat Bruto",
                        value = Formatters.formatKg(totalBrutoKg),
                        icon = Icons.Filled.Scale,
                        accent = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        tag = "metric_total_bruto"
                    )
                    LedgerMetricCard(
                        title = "Total Berat Netto",
                        value = Formatters.formatKg(totalNettoKg),
                        icon = Icons.Filled.TrendingUp,
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        tag = "metric_total_netto"
                    )
                    LedgerMetricCard(
                        title = "Total Karung",
                        value = "$totalKarung karung",
                        icon = Icons.Filled.Inventory2,
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f),
                        tag = "metric_total_karung"
                    )
                    LedgerMetricCard(
                        title = "Total Nilai Beli",
                        value = Formatters.formatRupiah(totalNilaiRp),
                        icon = Icons.Filled.AccountBalanceWallet,
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        tag = "metric_total_nilai"
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LedgerMetricCard(
                            title = "Total Berat Bruto",
                            value = Formatters.formatKg(totalBrutoKg),
                            icon = Icons.Filled.Scale,
                            accent = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            tag = "metric_total_bruto"
                        )
                        LedgerMetricCard(
                            title = "Total Berat Netto",
                            value = Formatters.formatKg(totalNettoKg),
                            icon = Icons.Filled.TrendingUp,
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                            tag = "metric_total_netto"
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LedgerMetricCard(
                            title = "Total Karung",
                            value = "$totalKarung karung",
                            icon = Icons.Filled.Inventory2,
                            accent = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f),
                            tag = "metric_total_karung"
                        )
                        LedgerMetricCard(
                            title = "Total Nilai Beli",
                            value = Formatters.formatRupiah(totalNilaiRp),
                            icon = Icons.Filled.AccountBalanceWallet,
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                            tag = "metric_total_nilai"
                        )
                    }
                }
            }
        }

        // Live FIFO Inventory Remaining Stock
        if (commodityStocks.isNotEmpty()) {
            item(key = "stock_section_header", contentType = "section_header") {
                Text(
                    text = "SISA STOK & AKUMULASI SELISIH",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            val defaultStockCols = when {
                adaptive.useThreeColumnCards -> 3
                adaptive.useTwoColumnCards -> 2
                else -> 1
            }
            val stockCols = if (menuSpec.gridColumns != MenuLayoutScope.BUKU_BESAR.defaultGridColumns) {
                menuSpec.gridColumns.coerceIn(1, if (adaptive.isCompact) 2 else 4)
            } else {
                defaultStockCols
            }
            if (stockCols > 1) {
                val groupedStocks = commodityStocks.chunked(stockCols)
                items(
                    items = groupedStocks,
                    key = { group -> "stock_row_${stockCols}_${group.first().commodityName}" },
                    contentType = { "stock_row_card" }
                ) { group ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        group.forEach { stock ->
                            Box(modifier = Modifier.weight(1f)) {
                                CommodityStockCard(
                                    stock = stock,
                                    onClick = { onClickCommodityStock(stock.commodityName) }
                                )
                            }
                        }
                        repeat(stockCols - group.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            } else {
                items(
                    items = commodityStocks,
                    key = { "stock_${it.commodityName}" },
                    contentType = { "stock_card" }
                ) { stock ->
                    CommodityStockCard(
                        stock = stock,
                        onClick = { onClickCommodityStock(stock.commodityName) }
                    )
                }
            }
        }

        item(key = "breakdown_section_header", contentType = "section_header") {
            Text(
                text = "REKAP PEMBELIAN PER JENIS BARANG",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (breakdowns.isEmpty()) {
            item(key = "breakdown_empty_card", contentType = "empty_box") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = if (allTransactionsEmpty) "Belum ada data Buku Besar" else "Tidak ada transaksi sesuai filter",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        } else {
            val defaultBreakdownCols = when {
                adaptive.useThreeColumnCards -> 3
                adaptive.useTwoColumnCards -> 2
                else -> 1
            }
            val breakdownCols = if (menuSpec.gridColumns != MenuLayoutScope.BUKU_BESAR.defaultGridColumns) {
                menuSpec.gridColumns.coerceIn(1, if (adaptive.isCompact) 2 else 4)
            } else {
                defaultBreakdownCols
            }
            if (breakdownCols > 1) {
                val groupedBreakdowns = breakdowns.chunked(breakdownCols)
                items(
                    items = groupedBreakdowns,
                    key = { group -> "bd_row_${breakdownCols}_${group.first().commodityName}" },
                    contentType = { "breakdown_row_card" }
                ) { group ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        group.forEach { row ->
                            Box(modifier = Modifier.weight(1f)) { CommodityBreakdownCard(row = row) }
                        }
                        repeat(breakdownCols - group.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            } else {
                items(
                    items = breakdowns,
                    key = { "bd_${it.commodityName}" },
                    contentType = { "breakdown_card" }
                ) { row ->
                    CommodityBreakdownCard(row = row)
                }
            }
        }
    }
    }
}

@Composable
private fun CommodityStockCard(
    stock: CommodityStockSummary,
    onClick: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
            .testTag("buku_besar_stock_card_${stock.commodityName}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stock.commodityName,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Beli ${Formatters.formatKg(stock.totalPurchasedKg)} • Jual Stok ${Formatters.formatKg(stock.totalStockSoldKg)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (kotlin.math.abs(stock.totalVarianceKg) > 0.0001) {
                    Text(
                        text = "Selisih tercatat: ${Formatters.formatSignedKg(stock.totalVarianceKg)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (stock.totalVarianceKg < 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = "Ketuk untuk histori stok lengkap →",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Sisa ${Formatters.formatKg(stock.remainingStockKg)}",
                    style = TabularNumericStyle.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = Formatters.formatRupiah(stock.inventoryValueRp),
                    style = TabularNumericStyle.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@Composable
private fun CommodityBreakdownCard(row: CommodityBreakdown) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.commodityName,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${row.txCount} nota • Bruto ${Formatters.formatKg(row.totalGrossKg)} • ${row.totalSacks} krg",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Formatters.formatRupiah(row.totalValueRp),
                    style = TabularNumericStyle.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Netto ${Formatters.formatKg(row.totalNetKg)}",
                    style = TabularNumericStyle.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DynamicFilterDropdownRow(
    label: String,
    placeholder: String,
    selectedValue: String?,
    options: List<String>,
    onSelect: (String) -> Unit,
    onClear: () -> Unit,
    testTagPrefix: String
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { if (options.isNotEmpty()) expanded = it },
            modifier = Modifier.weight(1f)
        ) {
            OutlinedTextField(
                value = selectedValue.orEmpty(),
                onValueChange = {},
                readOnly = true,
                enabled = options.isNotEmpty(),
                label = { Text(label) },
                placeholder = {
                    Text(if (options.isEmpty()) "Belum ada data tersimpan" else placeholder)
                },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable, options.isNotEmpty())
                    .testTag("${testTagPrefix}_dropdown")
            )

            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            onSelect(option)
                            expanded = false
                        }
                    )
                }
            }
        }

        if (selectedValue != null) {
            IconButton(
                onClick = onClear,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("${testTagPrefix}_clear_x")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Hapus filter $label",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun LedgerMetricCard(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    tag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = TabularNumericStyle.copy(fontSize = 16.sp),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun startOfDayMillis(millis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

private fun endOfDayMillis(millis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }
    return cal.timeInMillis
}
