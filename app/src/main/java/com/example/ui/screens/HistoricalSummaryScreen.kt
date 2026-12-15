package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.domain.HistoricalRecordItem
import com.example.domain.HistoricalSummaryCalculator
import com.example.domain.HistoricalTimePreset
import com.example.domain.HistoricalTxScope
import com.example.domain.ReceiptDataBuilder
import com.example.data.model.MenuLayoutScope
import com.example.ui.components.AdminPinDeleteConfirmDialog
import com.example.ui.components.PrintReceiptOptionsDialog
import com.example.ui.components.ProvideMenuLayoutScale
import com.example.ui.components.scaffoldImeContentPadding
import com.example.ui.components.screenScaffoldInsets
import com.example.ui.screens.riwayat.SaleDetailDialog
import com.example.ui.screens.riwayat.TransactionDetailDialog
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.util.ReceiptExporter
import com.example.util.ThermalReceiptPrinter
import com.example.viewmodel.AppViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HistoricalSummaryScreen(
    appViewModel: AppViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val adaptive = LocalAdaptiveLayout.current
    val transactionsState by appViewModel.transactionsState.collectAsStateWithLifecycle()
    val salesState by appViewModel.salesState.collectAsStateWithLifecycle()
    val savedCommodities by appViewModel.savedCommodities.collectAsStateWithLifecycle()
    val savedSellers by appViewModel.savedSellers.collectAsStateWithLifecycle()
    val savedBuyers by appViewModel.savedBuyers.collectAsStateWithLifecycle()
    val allPartyNames by appViewModel.allPartyNames.collectAsStateWithLifecycle()
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()
    val debtEntries by appViewModel.debtEntries.collectAsStateWithLifecycle()
    val partySummaries by appViewModel.partySummaries.collectAsStateWithLifecycle()
    val statusBanner by appViewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            appViewModel.clearStatusBanner()
        }
    }

    val purchases = remember(transactionsState) {
        (transactionsState as? UiState.Success)?.data.orEmpty()
    }
    val sales = remember(salesState) {
        (salesState as? UiState.Success)?.data.orEmpty()
    }

    var selectedScope by remember { mutableStateOf(HistoricalTxScope.PURCHASE) }
    var selectedPreset by remember { mutableStateOf(HistoricalTimePreset.ONE_MONTH) }
    var customStartMillis by remember {
        mutableStateOf(
            HistoricalSummaryCalculator.resolveDateRange(
                HistoricalTimePreset.ONE_MONTH,
                null,
                null
            ).first ?: System.currentTimeMillis()
        )
    }
    var customEndMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }

    var selectedCommodity by remember { mutableStateOf<String?>(null) }
    var selectedParty by remember { mutableStateOf<String?>(null) }
    var commodityMenuExpanded by remember { mutableStateOf(false) }
    var partyMenuExpanded by remember { mutableStateOf(false) }

    var dialogPurchase by remember { mutableStateOf<SyncedTransaction?>(null) }
    var dialogSale by remember { mutableStateOf<SyncedSale?>(null) }
    var pendingPrintPurchase by remember { mutableStateOf<SyncedTransaction?>(null) }
    var pendingPrintSale by remember { mutableStateOf<SyncedSale?>(null) }
    var pendingDeletePurchase by remember { mutableStateOf<WeighingTransaction?>(null) }
    var pendingDeleteSale by remember { mutableStateOf<SalesTransaction?>(null) }

    val idLocale = remember { Locale("id", "ID") }
    val dateShortFormatter = remember { SimpleDateFormat("dd MMM yyyy", idLocale) }

    val commodityOptions = remember(savedCommodities, purchases, sales) {
        val seen = linkedMapOf<String, String>()
        savedCommodities.forEach { name ->
            val clean = name.trim()
            val key = clean.lowercase(idLocale)
            if (key.isNotEmpty() && key !in seen) seen[key] = clean
        }
        purchases.forEach {
            val clean = it.transaction.commodityName.trim()
            val key = clean.lowercase(idLocale)
            if (key.isNotEmpty() && key !in seen) seen[key] = clean
        }
        sales.forEach {
            val clean = it.sale.commodityName.trim()
            val key = clean.lowercase(idLocale)
            if (key.isNotEmpty() && key !in seen) seen[key] = clean
        }
        seen.values.toList()
    }

    val partyOptions = remember(selectedScope, savedSellers, savedBuyers, allPartyNames) {
        when (selectedScope) {
            HistoricalTxScope.PURCHASE -> savedSellers
            HistoricalTxScope.SALE -> savedBuyers
            HistoricalTxScope.ALL -> allPartyNames
        }
    }

    val summary = remember(
        purchases,
        sales,
        selectedScope,
        selectedCommodity,
        selectedParty,
        selectedPreset,
        customStartMillis,
        customEndMillis
    ) {
        HistoricalSummaryCalculator.compute(
            purchases = purchases,
            sales = sales,
            scope = selectedScope,
            selectedCommodity = selectedCommodity,
            selectedParty = selectedParty,
            preset = selectedPreset,
            customStartMillis = customStartMillis,
            customEndMillis = customEndMillis
        )
    }

    val rangeDisplay = remember(selectedPreset, summary.startMillis, summary.endMillis) {
        if (selectedPreset == HistoricalTimePreset.ALL) {
            "Seluruh Waktu"
        } else {
            val startTxt = summary.startMillis?.let { dateShortFormatter.format(Date(it)) } ?: "-"
            val endTxt = summary.endMillis?.let { dateShortFormatter.format(Date(it)) } ?: "-"
            "$startTxt – $endTxt"
        }
    }

    val hasActiveExtraFilter = selectedCommodity != null || selectedParty != null || selectedPreset != HistoricalTimePreset.ONE_MONTH

    Scaffold(
        contentWindowInsets = screenScaffoldInsets(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Rekap Historis",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Total Kg & Harga per Hasil Bumi & Nasabah",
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
                                .testTag("historical_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali"
                            )
                        }
                    }
                },
                actions = {
                    if (hasActiveExtraFilter) {
                        IconButton(
                            onClick = {
                                selectedCommodity = null
                                selectedParty = null
                                selectedPreset = HistoricalTimePreset.ONE_MONTH
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("historical_reset_filter_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FilterAltOff,
                                contentDescription = "Reset Filter"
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
        val useSplitPane = adaptive.useSplitPane
        val stackDropdownsInLeftPane = useSplitPane && adaptive.contentWidthDp < 920.dp
        val leftFilterScrollState = rememberScrollState()

        val filterCardBlock: @Composable () -> Unit = {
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
                            // Jenis Transaksi
                            Text(
                                text = "JENIS TRANSAKSI",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HistoricalTxScope.entries.forEach { scope ->
                                    FilterChip(
                                        selected = selectedScope == scope,
                                        onClick = {
                                            selectedScope = scope
                                            if (selectedParty != null && scope != HistoricalTxScope.ALL) {
                                                val allowed = when (scope) {
                                                    HistoricalTxScope.PURCHASE -> savedSellers
                                                    HistoricalTxScope.SALE -> savedBuyers
                                                    HistoricalTxScope.ALL -> allPartyNames
                                                }
                                                if (allowed.none { it.equals(selectedParty, ignoreCase = true) }) {
                                                    selectedParty = null
                                                }
                                            }
                                        },
                                        label = { Text(scope.label) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("historical_scope_${scope.name.lowercase()}")
                                    )
                                }
                            }

                            // Hasil Bumi & Nasabah Dropdowns
                            val commodityDropdown: @Composable (Modifier) -> Unit = { mod ->
                                ExposedDropdownMenuBox(
                                    expanded = commodityMenuExpanded,
                                    onExpandedChange = { commodityMenuExpanded = !commodityMenuExpanded },
                                    modifier = mod
                                ) {
                                    OutlinedTextField(
                                        value = selectedCommodity ?: "Semua Hasil Bumi",
                                        onValueChange = {},
                                        readOnly = true,
                                        singleLine = true,
                                        label = { Text("Hasil Bumi") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Inventory2,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        trailingIcon = {
                                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = commodityMenuExpanded)
                                        },
                                        modifier = Modifier
                                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                            .fillMaxWidth()
                                            .testTag("historical_commodity_dropdown")
                                    )
                                    ExposedDropdownMenu(
                                        expanded = commodityMenuExpanded,
                                        onDismissRequest = { commodityMenuExpanded = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Semua Hasil Bumi", fontWeight = FontWeight.SemiBold) },
                                            onClick = {
                                                selectedCommodity = null
                                                commodityMenuExpanded = false
                                            }
                                        )
                                        commodityOptions.forEach { item ->
                                            DropdownMenuItem(
                                                text = { Text(item) },
                                                onClick = {
                                                    selectedCommodity = item
                                                    commodityMenuExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            val partyDropdown: @Composable (Modifier) -> Unit = { mod ->
                                ExposedDropdownMenuBox(
                                    expanded = partyMenuExpanded,
                                    onExpandedChange = { partyMenuExpanded = !partyMenuExpanded },
                                    modifier = mod
                                ) {
                                    OutlinedTextField(
                                        value = selectedParty ?: "Semua Nasabah",
                                        onValueChange = {},
                                        readOnly = true,
                                        singleLine = true,
                                        label = {
                                            Text(
                                                when (selectedScope) {
                                                    HistoricalTxScope.PURCHASE -> "Nasabah / Penjual"
                                                    HistoricalTxScope.SALE -> "Pembeli"
                                                    HistoricalTxScope.ALL -> "Nasabah / Pihak"
                                                }
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Person,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        trailingIcon = {
                                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = partyMenuExpanded)
                                        },
                                        modifier = Modifier
                                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                            .fillMaxWidth()
                                            .testTag("historical_party_dropdown")
                                    )
                                    ExposedDropdownMenu(
                                        expanded = partyMenuExpanded,
                                        onDismissRequest = { partyMenuExpanded = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Semua Nasabah", fontWeight = FontWeight.SemiBold) },
                                            onClick = {
                                                selectedParty = null
                                                partyMenuExpanded = false
                                            }
                                        )
                                        partyOptions.forEach { name ->
                                            DropdownMenuItem(
                                                text = { Text(name) },
                                                onClick = {
                                                    selectedParty = name
                                                    partyMenuExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (stackDropdownsInLeftPane) {
                                commodityDropdown(Modifier.fillMaxWidth())
                                partyDropdown(Modifier.fillMaxWidth())
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    commodityDropdown(Modifier.weight(1f))
                                    partyDropdown(Modifier.weight(1f))
                                }
                            }

                            // Rentang Waktu Preset Chips
                            Text(
                                text = "RENTANG WAKTU (TIMELINE)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (useSplitPane) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    HistoricalTimePreset.entries.forEach { preset ->
                                        FilterChip(
                                            selected = selectedPreset == preset,
                                            onClick = { selectedPreset = preset },
                                            label = { Text(preset.label) },
                                            modifier = Modifier.testTag("historical_preset_${preset.name.lowercase()}")
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    HistoricalTimePreset.entries.forEach { preset ->
                                        FilterChip(
                                            selected = selectedPreset == preset,
                                            onClick = { selectedPreset = preset },
                                            label = { Text(preset.label) },
                                            modifier = Modifier.testTag("historical_preset_${preset.name.lowercase()}")
                                        )
                                    }
                                }
                            }

                            if (selectedPreset == HistoricalTimePreset.CUSTOM) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { showStartPicker = true },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("historical_custom_start_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CalendarMonth,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Dari: ${dateShortFormatter.format(Date(customStartMillis))}",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontSize = 12.sp
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { showEndPicker = true },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("historical_custom_end_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CalendarMonth,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Sampai: ${dateShortFormatter.format(Date(customEndMillis))}",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
        }

        // Hero Summary Totals Card
        val heroSummaryCardBlock: @Composable () -> Unit = {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.13f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), MaterialTheme.shapes.large)
                            .testTag("historical_summary_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                    Icon(
                                        imageVector = Icons.Filled.Analytics,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "TOTAL HISTORIS (${selectedScope.label.uppercase()})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = "${summary.transactionCount} nota",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }

                            Text(
                                text = listOfNotNull(
                                    selectedCommodity ?: "Semua Hasil Bumi",
                                    selectedParty ?: "Semua Nasabah",
                                    rangeDisplay
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = "TOTAL BERAT",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "${Formatters.formatWeightPlain(summary.totalWeightKg)} kg",
                                            style = TabularNumericStyle.copy(
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("historical_total_weight_text")
                                        )
                                    }
                                }
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.weight(1.25f)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = "TOTAL HARGA",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = Formatters.formatRupiah(summary.totalAmount),
                                            style = TabularNumericStyle.copy(
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = MaterialTheme.colorScheme.secondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("historical_total_amount_text")
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Rata-Rata Harga / Kg",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${Formatters.formatRupiah(summary.avgPricePerKg)} / kg",
                                    style = TabularNumericStyle.copy(
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
        }

        val emptyHistoryCard: @Composable () -> Unit = {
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
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Scale,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "Tidak ada transaksi pada filter ini",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Coba ubah rentang waktu (misalnya 3 Bln / 12 Bln / Semua) atau ganti pilihan Hasil Bumi dan Nasabah.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        val historyHeaderRow: @Composable () -> Unit = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RIWAYAT TRANSAKSI (${summary.items.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Ketuk nota untuk lihat/cetak",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        ProvideMenuLayoutScale(MenuLayoutScope.REKAP_HISTORIS) { menuSpec ->
            val spacingDp = (10f * menuSpec.paddingFactor).dp
            val leftWeight = menuSpec.safeSplitRatio
            val rightWeight = (1f - leftWeight).coerceAtLeast(0.32f)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .scaffoldImeContentPadding(innerPadding),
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
                                .weight(leftWeight)
                                .widthIn(min = 290.dp, max = 500.dp)
                                .fillMaxHeight()
                                .verticalScroll(leftFilterScrollState),
                            verticalArrangement = Arrangement.spacedBy(spacingDp)
                        ) {
                            filterCardBlock()
                            heroSummaryCardBlock()
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .weight(rightWeight)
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
                                verticalArrangement = Arrangement.spacedBy(spacingDp)
                            ) {
                                historyHeaderRow()
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    contentPadding = PaddingValues(bottom = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(spacingDp)
                                ) {
                                    if (summary.items.isEmpty()) {
                                        item { emptyHistoryCard() }
                                    } else {
                                        items(
                                            items = summary.items,
                                            key = { it.id }
                                        ) { record ->
                                            HistoricalRecordRowCard(
                                                record = record,
                                                onClick = {
                                                    if (record.isPurchase) {
                                                        dialogPurchase = record.purchase
                                                    } else {
                                                        dialogSale = record.sale
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = adaptive.maxContentWidth),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(spacingDp)
                    ) {
                        item { filterCardBlock() }
                        if (menuSpec.summaryOnTop) {
                            item { heroSummaryCardBlock() }
                        }
                        item { historyHeaderRow() }
                        if (summary.items.isEmpty()) {
                            item { emptyHistoryCard() }
                        } else {
                            items(
                                items = summary.items,
                                key = { it.id }
                            ) { record ->
                                HistoricalRecordRowCard(
                                    record = record,
                                    onClick = {
                                        if (record.isPurchase) {
                                            dialogPurchase = record.purchase
                                        } else {
                                            dialogSale = record.sale
                                        }
                                    }
                                )
                            }
                        }
                        if (!menuSpec.summaryOnTop) {
                            item { heroSummaryCardBlock() }
                        }
                    }
                }
            }
        }
    }

    if (showStartPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = customStartMillis)
        DatePickerDialog(
            onDismissRequest = { showStartPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { customStartMillis = it }
                        showStartPicker = false
                    }
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStartPicker = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (showEndPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = customEndMillis)
        DatePickerDialog(
            onDismissRequest = { showEndPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { customEndMillis = it }
                        showEndPicker = false
                    }
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndPicker = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = state)
        }
    }

    val activePurchase = dialogPurchase
    if (activePurchase != null) {
        val detailHistory = remember(activePurchase.transaction, debtEntries) {
            ReceiptDataBuilder.buildPurchasePaymentHistory(activePurchase.transaction, debtEntries)
        }
        val detailBalance = remember(activePurchase.transaction.sellerName, partySummaries) {
            ReceiptDataBuilder.resolvePartyNetBalance(
                ContactType.SUPPLIER,
                activePurchase.transaction.sellerName,
                partySummaries
            )
        }
        TransactionDetailDialog(
            item = activePurchase,
            profile = businessProfile,
            paymentHistory = detailHistory,
            partyNetBalance = detailBalance,
            onDismiss = { dialogPurchase = null },
            onPrintNota = { pendingPrintPurchase = activePurchase },
            onSharePng = {
                ReceiptExporter.shareReceiptPngToWhatsApp(
                    context = context,
                    transaction = activePurchase.transaction,
                    profile = businessProfile,
                    paymentHistory = detailHistory,
                    partyNetBalance = detailBalance
                )
            },
            onDeleteClick = {
                dialogPurchase = null
                pendingDeletePurchase = activePurchase.transaction
            }
        )
    }

    val activeSale = dialogSale
    if (activeSale != null) {
        val saleHistory = remember(activeSale.sale, debtEntries) {
            ReceiptDataBuilder.buildSalePaymentHistory(activeSale.sale, debtEntries)
        }
        val saleBalance = remember(activeSale.sale.buyerName, partySummaries) {
            ReceiptDataBuilder.resolvePartyNetBalance(
                ContactType.BUYER,
                activeSale.sale.buyerName,
                partySummaries
            )
        }
        SaleDetailDialog(
            item = activeSale,
            paymentHistory = saleHistory,
            partyNetBalance = saleBalance,
            onDismiss = { dialogSale = null },
            onPrintNota = { pendingPrintSale = activeSale },
            onDeleteClick = {
                dialogSale = null
                pendingDeleteSale = activeSale.sale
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
        val printHistory = remember(printSale.sale, debtEntries) {
            ReceiptDataBuilder.buildSalePaymentHistory(printSale.sale, debtEntries)
        }
        val printBalance = remember(printSale.sale.buyerName, partySummaries) {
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
                    paymentHistory = printHistory,
                    partyNetBalance = printBalance
                )
            },
            onPrintViaSystemService = {
                ThermalReceiptPrinter.printSaleViaAndroidService(
                    context = context,
                    sale = printSale.sale,
                    profile = businessProfile,
                    paymentHistory = printHistory,
                    partyNetBalance = printBalance
                )
            },
            onDismiss = { pendingPrintSale = null }
        )
    }

    val deletePurchase = pendingDeletePurchase
    if (deletePurchase != null) {
        AdminPinDeleteConfirmDialog(
            appViewModel = appViewModel,
            itemTitle = "Hapus Nota Pembelian?",
            itemDescription = "${deletePurchase.sellerName.ifBlank { "Tanpa Nama" }} • ${deletePurchase.commodityName} (${Formatters.formatWeightPlain(deletePurchase.netWeightKg)} kg • ${Formatters.formatRupiah(deletePurchase.totalPrice)})",
            onDismiss = { pendingDeletePurchase = null },
            onDeleteAuthorized = {
                appViewModel.deleteTransaction(deletePurchase.id)
                pendingDeletePurchase = null
            }
        )
    }

    val deleteSale = pendingDeleteSale
    if (deleteSale != null) {
        AdminPinDeleteConfirmDialog(
            appViewModel = appViewModel,
            itemTitle = "Hapus Nota Penjualan?",
            itemDescription = "${deleteSale.buyerName.ifBlank { "Tanpa Nama" }} • ${deleteSale.commodityName} (${Formatters.formatWeightPlain(deleteSale.actualSoldKg)} kg • ${Formatters.formatRupiah(deleteSale.totalRevenue)})",
            onDismiss = { pendingDeleteSale = null },
            onDeleteAuthorized = {
                appViewModel.deleteSale(deleteSale.id)
                pendingDeleteSale = null
            }
        )
    }
}

@Composable
private fun HistoricalRecordRowCard(
    record: HistoricalRecordItem,
    onClick: () -> Unit
) {
    val badgeColor = if (record.isPurchase) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.secondary
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("historical_record_${record.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = badgeColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (record.isPurchase) "BELI" else "JUAL",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            fontWeight = FontWeight.Bold,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = record.partyName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${record.commodityName} • ${Formatters.formatDateTime(record.dateMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${Formatters.formatWeightPlain(record.weightKg)} kg × ${Formatters.formatRupiah(record.pricePerKg)} • ${record.paymentSummary}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Formatters.formatRupiah(record.totalAmount),
                    style = TabularNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                    color = badgeColor
                )
                Text(
                    text = "${Formatters.formatWeightPlain(record.weightKg)} kg",
                    style = TabularNumericStyle.copy(fontSize = 11.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
