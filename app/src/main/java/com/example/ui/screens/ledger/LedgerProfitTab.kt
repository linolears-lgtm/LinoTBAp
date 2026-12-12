package com.example.ui.screens.ledger

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BusinessProfile
import com.example.data.model.CashJournalEntry
import com.example.data.model.CustomerContact
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.ExpenseEntry
import com.example.data.model.FinancialAccount
import com.example.data.model.SalesTransaction
import com.example.data.model.WeighingTransaction
import androidx.compose.foundation.clickable
import com.example.domain.CommodityStockSummary
import com.example.domain.ExpenseCategoryBreakdown
import com.example.domain.FifoCalculator
import com.example.domain.Formatters
import kotlin.math.abs
import com.example.domain.GlobalBalanceSheet
import com.example.domain.GlobalFinancialReport
import com.example.domain.GlobalIncomeStatement
import com.example.domain.GlobalPeriodMode
import com.example.domain.GlobalReportCalculator
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerProfitTab(
    profile: BusinessProfile,
    contacts: List<CustomerContact>,
    purchases: List<WeighingTransaction>,
    sales: List<SalesTransaction>,
    debtEntries: List<DebtLedgerEntry>,
    expenses: List<ExpenseEntry>,
    cashJournals: List<CashJournalEntry> = emptyList(),
    financialAccounts: List<FinancialAccount> = emptyList(),
    nonOperationalEntries: List<com.example.data.model.NonOperationalEntry> = emptyList(),
    storeProducts: List<com.example.data.model.StoreProduct> = emptyList(),
    storeSales: List<com.example.data.model.StoreSale> = emptyList(),
    storePurchases: List<com.example.data.model.StorePurchase> = emptyList(),
    storeStockAdjustments: List<com.example.data.model.StoreStockAdjustment> = emptyList(),
    hasStaffEceranAccounts: Boolean = false,
    availableCommodities: List<String>,
    onOpenExpenseBook: () -> Unit = {}
) {
    val nowCal = remember { Calendar.getInstance() }
    val currentYear = nowCal.get(Calendar.YEAR)
    val currentMonth = nowCal.get(Calendar.MONTH)

    var periodMode by remember { mutableStateOf(GlobalPeriodMode.MONTHLY) }
    var singleMonth by remember { mutableIntStateOf(currentMonth) }
    var singleYear by remember { mutableIntStateOf(currentYear) }
    var startMonth by remember { mutableIntStateOf((currentMonth - 2).coerceAtLeast(0)) }
    var startYear by remember { mutableIntStateOf(currentYear) }
    var endMonth by remember { mutableIntStateOf(currentMonth) }
    var endYear by remember { mutableIntStateOf(currentYear) }
    var yearlyYear by remember { mutableIntStateOf(currentYear) }

    // null = Global (Semua Komoditas)
    var selectedCommodity by remember { mutableStateOf<String?>(null) }
    var commodityDropdownOpen by remember { mutableStateOf(false) }
    var inspectedStockCommodity by remember { mutableStateOf<String?>(null) }

    val yearOptions = remember(purchases, sales, expenses, currentYear) {
        val cal = Calendar.getInstance()
        val years = mutableSetOf<Int>()
        purchases.forEach {
            cal.timeInMillis = it.transactionDateMillis
            years.add(cal.get(Calendar.YEAR))
        }
        sales.forEach {
            cal.timeInMillis = it.saleDateMillis
            years.add(cal.get(Calendar.YEAR))
        }
        expenses.forEach {
            cal.timeInMillis = it.expenseDateMillis
            years.add(cal.get(Calendar.YEAR))
        }
        for (y in (currentYear - 4)..(currentYear + 1)) years.add(y)
        years.sortedDescending()
    }

    val commodityOptions = remember(sales, availableCommodities) {
        val localeId = Locale("id", "ID")
        val map = linkedMapOf<String, String>()
        sales.forEach { s ->
            val key = s.commodityName.trim().lowercase(localeId)
            if (key.isNotEmpty() && key !in map) map[key] = s.commodityName.trim()
        }
        availableCommodities.forEach { name ->
            val key = name.trim().lowercase(localeId)
            if (key.isNotEmpty() && key !in map) map[key] = name.trim()
        }
        map.values.sortedBy { it.lowercase(localeId) }
    }

    val bounds = remember(
        periodMode,
        singleMonth,
        singleYear,
        startMonth,
        startYear,
        endMonth,
        endYear,
        yearlyYear
    ) {
        GlobalReportCalculator.computePeriodBounds(
            mode = periodMode,
            singleMonth = singleMonth,
            singleYear = singleYear,
            startMonth = startMonth,
            startYear = startYear,
            endMonth = endMonth,
            endYear = endYear,
            yearlyYear = yearlyYear
        )
    }

    val report by produceState(
        initialValue = GlobalFinancialReport(
            periodLabel = bounds.label,
            rangeStartMillis = bounds.startMillis,
            rangeEndMillis = bounds.endMillis,
            incomeStatement = GlobalIncomeStatement(),
            balanceSheet = GlobalBalanceSheet(),
            expenseBreakdown = emptyList(),
            periodSales = emptyList(),
            periodExpenses = emptyList()
        ),
        bounds,
        profile,
        contacts,
        purchases,
        sales,
        debtEntries,
        expenses,
        cashJournals,
        financialAccounts,
        nonOperationalEntries,
        storeProducts,
        storeSales,
        storePurchases,
        storeStockAdjustments,
        selectedCommodity
    ) {
        value = withContext(Dispatchers.Default) {
            GlobalReportCalculator.calculate(
                bounds = bounds,
                profile = profile,
                contacts = contacts,
                purchases = purchases,
                sales = sales,
                debtEntries = debtEntries,
                expenses = expenses,
                cashJournals = cashJournals,
                selectedCommodity = selectedCommodity,
                financialAccounts = financialAccounts,
                nonOperationalEntries = nonOperationalEntries,
                storeProducts = storeProducts,
                storeSales = storeSales,
                storePurchases = storePurchases,
                storeStockAdjustments = storeStockAdjustments
            )
        }
    }

    val income = report.incomeStatement
    val balanceSheet = report.balanceSheet
    val expenseBreakdown = report.expenseBreakdown
    val filteredSales = report.periodSales

    val neracaCommodityStocks = remember(purchases, sales, report.rangeEndMillis) {
        val asOfPurchases = purchases.filter { it.transactionDateMillis <= report.rangeEndMillis }
        val asOfSales = sales.filter { it.saleDateMillis <= report.rangeEndMillis }
        FifoCalculator.computeAllCommodityStocks(asOfPurchases, asOfSales)
    }

    val adaptive = LocalAdaptiveLayout.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = adaptive.maxContentWidth),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Period & Scope Filter Card
        item(key = "global_filter_card", contentType = "filter") {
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
                        text = "FILTER PERIODE LAPORAN GLOBAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlobalPeriodMode.entries.forEach { mode ->
                            FilterChip(
                                selected = periodMode == mode,
                                onClick = { periodMode = mode },
                                label = {
                                    Text(
                                        text = mode.label,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("global_period_${mode.name}")
                            )
                        }
                    }

                    when (periodMode) {
                        GlobalPeriodMode.MONTHLY -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        if (singleMonth == 0) {
                                            singleMonth = 11
                                            singleYear -= 1
                                        } else {
                                            singleMonth -= 1
                                        }
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("global_prev_month")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = "Bulan Sebelumnya"
                                    )
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    MonthYearSelectorRow(
                                        title = null,
                                        selectedMonth = singleMonth,
                                        selectedYear = singleYear,
                                        years = yearOptions,
                                        onMonthChange = { singleMonth = it },
                                        onYearChange = { singleYear = it }
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (singleMonth == 11) {
                                            singleMonth = 0
                                            singleYear += 1
                                        } else {
                                            singleMonth += 1
                                        }
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("global_next_month")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "Bulan Berikutnya"
                                    )
                                }
                            }
                        }

                        GlobalPeriodMode.MULTI_MONTH -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val cal = Calendar.getInstance()
                                        endYear = cal.get(Calendar.YEAR)
                                        endMonth = cal.get(Calendar.MONTH)
                                        cal.add(Calendar.MONTH, -2)
                                        startYear = cal.get(Calendar.YEAR)
                                        startMonth = cal.get(Calendar.MONTH)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("global_preset_3m")
                                ) { Text("3 Bln Terakhir", fontSize = 11.sp) }
                                OutlinedButton(
                                    onClick = {
                                        val cal = Calendar.getInstance()
                                        endYear = cal.get(Calendar.YEAR)
                                        endMonth = cal.get(Calendar.MONTH)
                                        cal.add(Calendar.MONTH, -5)
                                        startYear = cal.get(Calendar.YEAR)
                                        startMonth = cal.get(Calendar.MONTH)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("global_preset_6m")
                                ) { Text("6 Bln Terakhir", fontSize = 11.sp) }
                            }

                            if (adaptive.useTwoColumnCards) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        MonthYearSelectorRow(
                                            title = "Dari Bulan / Tahun",
                                            selectedMonth = startMonth,
                                            selectedYear = startYear,
                                            years = yearOptions,
                                            onMonthChange = { startMonth = it },
                                            onYearChange = { startYear = it }
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        MonthYearSelectorRow(
                                            title = "Sampai Bulan / Tahun",
                                            selectedMonth = endMonth,
                                            selectedYear = endYear,
                                            years = yearOptions,
                                            onMonthChange = { endMonth = it },
                                            onYearChange = { endYear = it }
                                        )
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MonthYearSelectorRow(
                                        title = "Dari Bulan / Tahun",
                                        selectedMonth = startMonth,
                                        selectedYear = startYear,
                                        years = yearOptions,
                                        onMonthChange = { startMonth = it },
                                        onYearChange = { startYear = it }
                                    )
                                    MonthYearSelectorRow(
                                        title = "Sampai Bulan / Tahun",
                                        selectedMonth = endMonth,
                                        selectedYear = endYear,
                                        years = yearOptions,
                                        onMonthChange = { endMonth = it },
                                        onYearChange = { endYear = it }
                                    )
                                }
                            }
                        }

                        GlobalPeriodMode.YEARLY -> {
                            YearSelectorDropdown(
                                selectedYear = yearlyYear,
                                years = yearOptions,
                                onYearChange = { yearlyYear = it }
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    ExposedDropdownMenuBox(
                        expanded = commodityDropdownOpen,
                        onExpandedChange = { commodityDropdownOpen = it }
                    ) {
                        OutlinedTextField(
                            value = selectedCommodity ?: "Global (Semua Komoditas)",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Cakupan Komoditas Penjualan") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = commodityDropdownOpen)
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
                                .testTag("profit_scope_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = commodityDropdownOpen,
                            onDismissRequest = { commodityDropdownOpen = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Global (Semua Komoditas)") },
                                onClick = {
                                    selectedCommodity = null
                                    commodityDropdownOpen = false
                                }
                            )
                            commodityOptions.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option) },
                                    onClick = {
                                        selectedCommodity = option
                                        commodityDropdownOpen = false
                                    }
                                )
                            }
                        }
                    }

                    if (selectedCommodity != null) {
                        Text(
                            text = "Catatan: Omzet & Modal Pokok difilter untuk $selectedCommodity. Beban Pengeluaran & Neraca tetap menampilkan posisi global usaha.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        // 2. Hero KPI Summary Row (4-col on wide tablet, 2x2 on portrait/phone)
        item(key = "global_kpi_cards", contentType = "kpi") {
            if (adaptive.useFourColumnKpi) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlobalKpiRowItems(income = income, modifier = Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ProfitMetricBox(
                            label = "Laba / Rugi Bersih",
                            value = Formatters.formatRupiah(income.netProfit),
                            subtitle = "Margin bersih ${Formatters.formatWeightPlain(income.netMarginPct)}%",
                            accent = if (income.netProfit >= 0.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        ProfitMetricBox(
                            label = "Laba Kotor",
                            value = Formatters.formatRupiah(income.grossProfit),
                            subtitle = "Margin kotor ${Formatters.formatWeightPlain(income.grossMarginPct)}%",
                            accent = if (income.grossProfit >= 0.0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ProfitMetricBox(
                            label = "Total Pengeluaran",
                            value = Formatters.formatRupiah(income.totalExpenses),
                            subtitle = "${income.expenseCount} catatan beban",
                            accent = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        ProfitMetricBox(
                            label = "Akumulasi Selisih",
                            value = Formatters.formatSignedKg(income.totalVarianceKg),
                            subtitle = when {
                                income.totalVarianceKg < -0.0001 -> "Total Penyusutan"
                                income.totalVarianceKg > 0.0001 -> "Total Kelebihan"
                                else -> "Seimbang (Pas)"
                            },
                            accent = when {
                                income.totalVarianceKg < -0.0001 -> MaterialTheme.colorScheme.error
                                income.totalVarianceKg > 0.0001 -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 3 & 4. Laporan Laba Rugi & Posisi Neraca (side-by-side on wide tablet, stacked on portrait/phone)
        if (adaptive.useThreeColumnCards) {
            item(key = "global_statements_side_by_side", contentType = "statements_split") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(modifier = Modifier.weight(0.46f)) {
                        IncomeStatementCard(
                            periodLabel = report.periodLabel,
                            income = income
                        )
                    }
                    Box(modifier = Modifier.weight(0.54f)) {
                        BalanceSheetCard(
                            asOfDateMillis = report.rangeEndMillis,
                            balanceSheet = balanceSheet,
                            commodityStocks = neracaCommodityStocks,
                            hasStaffEceranAccounts = hasStaffEceranAccounts,
                            useTwoColumns = false,
                            onClickCommodityStock = { inspectedStockCommodity = it }
                        )
                    }
                }
            }
        } else {
            item(key = "global_income_statement_card", contentType = "statement") {
                IncomeStatementCard(
                    periodLabel = report.periodLabel,
                    income = income
                )
            }

            item(key = "global_balance_sheet_card", contentType = "balance_sheet") {
                BalanceSheetCard(
                    asOfDateMillis = report.rangeEndMillis,
                    balanceSheet = balanceSheet,
                    commodityStocks = neracaCommodityStocks,
                    hasStaffEceranAccounts = hasStaffEceranAccounts,
                    useTwoColumns = adaptive.useTwoColumnCards,
                    onClickCommodityStock = { inspectedStockCommodity = it }
                )
            }
        }

        // 5. Section C: Rekap Pengeluaran per Peruntukan (%)
        item(key = "global_expense_breakdown_header", contentType = "section_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "REKAP PENGELUARAN PER PERUNTUKAN (${expenseBreakdown.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onOpenExpenseBook,
                    modifier = Modifier.testTag("global_open_expense_book_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ReceiptLong,
                        contentDescription = "Buka Buku Pengeluaran",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Kelola / Catat", fontSize = 12.sp)
                }
            }
        }

        if (expenseBreakdown.isEmpty()) {
            item(key = "global_expense_breakdown_empty", contentType = "empty_box") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Belum ada pengeluaran pada periode ${report.periodLabel}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onOpenExpenseBook,
                            modifier = Modifier.testTag("global_empty_add_expense_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Catat Pengeluaran")
                        }
                    }
                }
            }
        } else if (adaptive.useTwoColumnCards) {
            val paired = expenseBreakdown.withIndex().toList().chunked(2)
            items(
                items = paired,
                key = { pair -> "exp_bd_pair_${pair.first().value.categoryName}" },
                contentType = { "expense_breakdown_pair" }
            ) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        ExpenseBreakdownRowCard(
                            rank = pair[0].index + 1,
                            item = pair[0].value
                        )
                    }
                    if (pair.size > 1) {
                        Box(modifier = Modifier.weight(1f)) {
                            ExpenseBreakdownRowCard(
                                rank = pair[1].index + 1,
                                item = pair[1].value
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        } else {
            items(
                items = expenseBreakdown.withIndex().toList(),
                key = { "exp_bd_${it.value.categoryName}" },
                contentType = { "expense_breakdown" }
            ) { indexed ->
                ExpenseBreakdownRowCard(
                    rank = indexed.index + 1,
                    item = indexed.value
                )
            }
        }

        // 6. Section D: Rincian Penjualan Periode Ini
        item(key = "profit_list_header", contentType = "section_header") {
            Text(
                text = "RINCIAN PENJUALAN PERIODE INI (${filteredSales.size} TRANSAKSI)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (filteredSales.isEmpty()) {
            item(key = "profit_empty", contentType = "empty_box") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Belum ada data penjualan pada periode ${report.periodLabel}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else if (adaptive.useTwoColumnCards) {
            val pairedSales = filteredSales.chunked(2)
            items(
                items = pairedSales,
                key = { pair -> "profit_pair_${pair.first().id.ifBlank { pair.first().saleDateMillis.toString() }}" },
                contentType = { "sale_row_pair" }
            ) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        ProfitSaleRowCard(sale = pair[0])
                    }
                    if (pair.size > 1) {
                        Box(modifier = Modifier.weight(1f)) {
                            ProfitSaleRowCard(sale = pair[1])
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        } else {
            items(
                items = filteredSales,
                key = { it.id.ifBlank { "${it.saleDateMillis}_${it.buyerName}" } },
                contentType = { "sale_row" }
            ) { sale ->
                ProfitSaleRowCard(sale = sale)
            }
        }

        item(key = "profit_bottom_spacer", contentType = "spacer") { Spacer(modifier = Modifier.height(16.dp)) }
    }

    inspectedStockCommodity?.let { targetCommodity ->
        CommodityStockHistoryDialog(
            commodityName = targetCommodity,
            purchases = purchases,
            sales = sales,
            onDismiss = { inspectedStockCommodity = null }
        )
    }
}

@Composable
private fun GlobalKpiRowItems(
    income: GlobalIncomeStatement,
    modifier: Modifier = Modifier
) {
    ProfitMetricBox(
        label = "Laba / Rugi Bersih",
        value = Formatters.formatRupiah(income.netProfit),
        subtitle = "Margin bersih ${Formatters.formatWeightPlain(income.netMarginPct)}%",
        accent = if (income.netProfit >= 0.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        modifier = modifier
    )
    ProfitMetricBox(
        label = "Laba Kotor",
        value = Formatters.formatRupiah(income.grossProfit),
        subtitle = "Margin kotor ${Formatters.formatWeightPlain(income.grossMarginPct)}%",
        accent = if (income.grossProfit >= 0.0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
        modifier = modifier
    )
    ProfitMetricBox(
        label = "Total Pengeluaran",
        value = Formatters.formatRupiah(income.totalExpenses),
        subtitle = "${income.expenseCount} catatan beban",
        accent = MaterialTheme.colorScheme.error,
        modifier = modifier
    )
    ProfitMetricBox(
        label = "Akumulasi Selisih",
        value = Formatters.formatSignedKg(income.totalVarianceKg),
        subtitle = when {
            income.totalVarianceKg < -0.0001 -> "Total Penyusutan"
            income.totalVarianceKg > 0.0001 -> "Total Kelebihan"
            else -> "Seimbang (Pas)"
        },
        accent = when {
            income.totalVarianceKg < -0.0001 -> MaterialTheme.colorScheme.error
            income.totalVarianceKg > 0.0001 -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = modifier
    )
}

@Composable
private fun IncomeStatementCard(
    periodLabel: String,
    income: GlobalIncomeStatement
) {
    val netAccent = if (income.netProfit >= 0.0) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.error
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
            .testTag("global_income_statement_card")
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
                    Icon(
                        imageVector = Icons.Filled.TrendingUp,
                        contentDescription = "Laporan Laba Rugi",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "LAPORAN LABA RUGI",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = periodLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            StatementRow(
                label = "Omzet Penjualan (${income.salesCount} nota)",
                subLabel = "Berat asli ${Formatters.formatKg(income.totalActualSoldKg)}",
                value = Formatters.formatRupiah(income.totalRevenue),
                valueColor = MaterialTheme.colorScheme.onSurface
            )
            StatementRow(
                label = "(−) Modal Pokok",
                subLabel = "Jual stok ${Formatters.formatKg(income.totalStockSoldKg)}",
                value = "-${Formatters.formatRupiah(income.totalFifoCost)}",
                valueColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StatementRow(
                label = "= Laba Kotor Penjualan",
                subLabel = "Margin kotor ${Formatters.formatWeightPlain(income.grossMarginPct)}%",
                value = Formatters.formatRupiah(income.grossProfit),
                valueColor = if (income.grossProfit >= 0.0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                isBold = true
            )
            StatementRow(
                label = "(+) Pemasukan Lain (${income.otherIncomeCount} entri)",
                subLabel = "Bunga / bonus / lain • Tunai ${Formatters.formatRupiah(income.cashOtherIncome)} • Bank ${Formatters.formatRupiah(income.bankOtherIncome)}",
                value = "+${Formatters.formatRupiah(income.otherIncome)}",
                valueColor = MaterialTheme.colorScheme.primary
            )
            StatementRow(
                label = "(−) Total Beban Pengeluaran (${income.expenseCount} catatan)",
                subLabel = "Tunai ${Formatters.formatRupiah(income.cashExpenses)} • Bank ${Formatters.formatRupiah(income.bankExpenses)}",
                value = "-${Formatters.formatRupiah(income.totalExpenses)}",
                valueColor = MaterialTheme.colorScheme.error
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = netAccent.copy(alpha = 0.12f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, netAccent.copy(alpha = 0.35f), MaterialTheme.shapes.medium)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (income.netProfit >= 0.0) "LABA BERSIH USAHA" else "RUGI BERSIH USAHA",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = netAccent
                        )
                        Text(
                            text = "Margin bersih ${Formatters.formatWeightPlain(income.netMarginPct)}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = Formatters.formatRupiah(income.netProfit),
                        style = TabularNumericStyle.copy(fontSize = 18.sp),
                        color = netAccent,
                        modifier = Modifier.testTag("global_net_profit_value")
                    )
                }
            }

            Text(
                text = "Info Pembelian Periode Ini: ${Formatters.formatRupiah(income.totalPurchasesRp)} (${income.purchaseCount} nota masuk stok)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun BalanceSheetCard(
    asOfDateMillis: Long,
    balanceSheet: GlobalBalanceSheet,
    commodityStocks: List<CommodityStockSummary>,
    hasStaffEceranAccounts: Boolean,
    useTwoColumns: Boolean,
    onClickCommodityStock: (String) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
            .testTag("global_balance_sheet_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountBalance,
                            contentDescription = "Posisi Neraca",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "POSISI NERACA USAHA",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    Text(
                        text = "Saldo kumulatif per akhir ${Formatters.formatDateShort(asOfDateMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Seimbang",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Seimbang",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (useTwoColumns) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    AssetsColumnBox(
                        balanceSheet = balanceSheet,
                        commodityStocks = commodityStocks,
                        hasStaffEceranAccounts = hasStaffEceranAccounts,
                        onClickCommodityStock = onClickCommodityStock,
                        modifier = Modifier.weight(1f)
                    )
                    LiabilitiesEquityColumnBox(
                        balanceSheet = balanceSheet,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AssetsColumnBox(
                        balanceSheet = balanceSheet,
                        commodityStocks = commodityStocks,
                        hasStaffEceranAccounts = hasStaffEceranAccounts,
                        onClickCommodityStock = onClickCommodityStock,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LiabilitiesEquityColumnBox(balanceSheet = balanceSheet, modifier = Modifier.fillMaxWidth())
                }
            }

            // Dedicated Module 2 Non-Operational & Personal Summary with Show/Hide Toggle
            var showNonOpDetail by remember { mutableStateOf(true) }
            val hasNonOpData = balanceSheet.fixedAssetsCapex > 0.5 ||
                balanceSheet.ownerDrawPriveCumulative > 0.5 ||
                balanceSheet.personalFromBusinessCashCumulative > 0.5 ||
                balanceSheet.personalWalletTotalPeriod > 0.5
            if (hasNonOpData) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "RINGKASAN NON-OPERASIONAL & PRIBADI",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.secondary
                            )
                            TextButton(
                                onClick = { showNonOpDetail = !showNonOpDetail },
                                modifier = Modifier.testTag("neraca_toggle_nonop_summary")
                            ) {
                                Text(if (showNonOpDetail) "Sembunyikan" else "Tampilkan")
                            }
                        }
                        if (showNonOpDetail) {
                            StatementRow(
                                label = "Total Aset Tetap (CAPEX)",
                                subLabel = "Periode ini: ${Formatters.formatRupiah(balanceSheet.capexAddedPeriod)}",
                                value = Formatters.formatRupiah(balanceSheet.fixedAssetsCapex),
                                valueColor = MaterialTheme.colorScheme.primary
                            )
                            StatementRow(
                                label = "Total Prive / Tarik Keuntungan",
                                subLabel = "Periode ini: ${Formatters.formatRupiah(balanceSheet.ownerDrawPrivePeriod)}",
                                value = Formatters.formatRupiah(
                                    balanceSheet.ownerDrawPriveCumulative + balanceSheet.personalFromBusinessCashCumulative
                                ),
                                valueColor = MaterialTheme.colorScheme.error
                            )
                            StatementRow(
                                label = "Rekap Pengeluaran Pribadi (Dompet Pribadi)",
                                subLabel = "Di luar Kas/Bank & Laba Bersih usaha",
                                value = Formatters.formatRupiah(balanceSheet.personalWalletTotalPeriod),
                                valueColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssetsColumnBox(
    balanceSheet: GlobalBalanceSheet,
    commodityStocks: List<CommodityStockSummary>,
    hasStaffEceranAccounts: Boolean,
    onClickCommodityStock: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expandInventoryDetail by remember { mutableStateOf(true) }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "ASET (AKTIVA)",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            StatementRow(
                label = "Kas Tunai",
                value = Formatters.formatRupiah(balanceSheet.cashBalance),
                valueColor = if (balanceSheet.cashBalance < 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            StatementRow(
                label = "Kas Bank",
                value = Formatters.formatRupiah(balanceSheet.bankBalance),
                valueColor = if (balanceSheet.bankBalance < 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            if (hasStaffEceranAccounts || abs(balanceSheet.staffEceranBalance) > 0.01) {
                StatementRow(
                    label = "Kas Eceran Karyawan",
                    subLabel = "Uang pegangan belanja eceran",
                    value = Formatters.formatRupiah(balanceSheet.staffEceranBalance),
                    valueColor = if (balanceSheet.staffEceranBalance < 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = commodityStocks.isNotEmpty()) {
                            expandInventoryDetail = !expandInventoryDetail
                        }
                        .testTag("neraca_inventory_toggle_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        StatementRow(
                            label = "Nilai Stok Gudang",
                            subLabel = if (commodityStocks.isNotEmpty()) {
                                "Sisa ${Formatters.formatKg(balanceSheet.inventoryTotalKg)} • Ketuk komoditas untuk histori"
                            } else {
                                "Sisa ${Formatters.formatKg(balanceSheet.inventoryTotalKg)}"
                            },
                            value = Formatters.formatRupiah(balanceSheet.inventoryValueFifo),
                            valueColor = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                if (expandInventoryDetail && commodityStocks.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, top = 2.dp, bottom = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        commodityStocks.forEach { stock ->
                            val varianceSign = if (stock.totalVarianceKg >= 0) "+" else ""
                            val varianceColor = when {
                                stock.totalVarianceKg < -0.0001 -> MaterialTheme.colorScheme.error
                                stock.totalVarianceKg > 0.0001 -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onClickCommodityStock(stock.commodityName) }
                                    .testTag("neraca_stock_item_${stock.commodityName.lowercase().replace(" ", "_")}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stock.commodityName,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Sisa ${Formatters.formatKg(stock.remainingStockKg)} • Selisih $varianceSign${Formatters.formatKg(stock.totalVarianceKg)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = varianceColor
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = Formatters.formatRupiah(stock.inventoryValueRp),
                                            style = TabularNumericStyle.copy(fontSize = 11.sp),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = "Lihat histori stok ${stock.commodityName}",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (balanceSheet.storeInventoryValue > 0.5) {
                StatementRow(
                    label = "Nilai Stok Barang Toko",
                    value = Formatters.formatRupiah(balanceSheet.storeInventoryValue),
                    valueColor = MaterialTheme.colorScheme.onSurface
                )
            }
            StatementRow(
                label = "Piutang Usaha",
                value = Formatters.formatRupiah(balanceSheet.receivableBalance),
                valueColor = MaterialTheme.colorScheme.secondary
            )
            if (balanceSheet.fixedAssetsCapex > 0.5) {
                StatementRow(
                    label = "Aset Tetap (CAPEX)",
                    subLabel = "Investasi aset non-operasional",
                    value = Formatters.formatRupiah(balanceSheet.fixedAssetsCapex),
                    valueColor = MaterialTheme.colorScheme.primary
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            StatementRow(
                label = "TOTAL ASET",
                value = Formatters.formatRupiah(balanceSheet.totalAssets),
                valueColor = MaterialTheme.colorScheme.primary,
                isBold = true
            )
        }
    }
}

@Composable
private fun LiabilitiesEquityColumnBox(
    balanceSheet: GlobalBalanceSheet,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "KEWAJIBAN & EKUITAS (PASIVA)",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.tertiary
            )
            StatementRow(
                label = "Utang Usaha",
                value = Formatters.formatRupiah(balanceSheet.payableBalance),
                valueColor = if (balanceSheet.payableBalance > 0.5) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            StatementRow(
                label = "Modal Awal Bersih",
                value = Formatters.formatRupiah(balanceSheet.initialNetEquity),
                valueColor = MaterialTheme.colorScheme.onSurface
            )
            StatementRow(
                label = "Pemasukan Lain Kumulatif",
                subLabel = "Bunga / bonus / pemasukan lain",
                value = Formatters.formatRupiah(balanceSheet.otherIncomeCumulative),
                valueColor = if (balanceSheet.otherIncomeCumulative > 0.5) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            StatementRow(
                label = "Laba Ditahan Operasional",
                value = Formatters.formatRupiah(balanceSheet.retainedEarningsOperational),
                valueColor = if (balanceSheet.retainedEarningsOperational >= 0.0) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                }
            )
            val totalPriveAll = balanceSheet.ownerDrawPriveCumulative + balanceSheet.personalFromBusinessCashCumulative
            if (totalPriveAll > 0.5) {
                StatementRow(
                    label = "Prive / Tarik Keuntungan",
                    subLabel = "Termasuk pengeluaran pribadi dari kas usaha",
                    value = "−${Formatters.formatRupiah(totalPriveAll)}",
                    valueColor = MaterialTheme.colorScheme.error
                )
            }
            StatementRow(
                label = "Ekuitas Bersih (Aset − Utang)",
                value = Formatters.formatRupiah(balanceSheet.netEquity),
                valueColor = MaterialTheme.colorScheme.tertiary,
                isBold = true
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            StatementRow(
                label = "TOTAL KEWAJIBAN & EKUITAS",
                value = Formatters.formatRupiah(balanceSheet.totalLiabilitiesAndEquity),
                valueColor = MaterialTheme.colorScheme.tertiary,
                isBold = true
            )
        }
    }
}

@Composable
private fun StatementRow(
    label: String,
    value: String,
    valueColor: Color,
    subLabel: String? = null,
    isBold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = if (isBold) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                fontWeight = if (isBold) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isBold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subLabel.isNullOrBlank()) {
                Text(
                    text = subLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = TabularNumericStyle.copy(
                fontSize = if (isBold) 14.sp else 13.sp,
                fontWeight = if (isBold) FontWeight.Bold else FontWeight.Medium
            ),
            color = valueColor
        )
    }
}

@Composable
private fun ExpenseBreakdownRowCard(
    rank: Int,
    item: ExpenseCategoryBreakdown
) {
    val fraction = (item.percentage / 100.0).toFloat().coerceIn(0f, 1f)
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "#$rank",
                            style = TabularNumericStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.categoryName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${item.entryCount} transaksi • Tunai ${Formatters.formatRupiah(item.cashAmount)} • Bank ${Formatters.formatRupiah(item.bankAmount)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Formatters.formatRupiah(item.totalAmount),
                        style = TabularNumericStyle.copy(fontSize = 14.sp),
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = "${Formatters.formatWeightPlain(item.percentage)}%",
                        style = TabularNumericStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            LinearProgressIndicator(
                progress = { fraction },
                color = MaterialTheme.colorScheme.error,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
            )
        }
    }
}

@Composable
private fun ProfitSaleRowCard(sale: SalesTransaction) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${sale.buyerName} • ${sale.commodityName}",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = Formatters.formatDateTime(sale.saleDateMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = Formatters.formatRupiah(sale.profitAmount),
                    style = TabularNumericStyle.copy(fontSize = 15.sp),
                    color = if (sale.profitAmount >= 0.0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }
            Text(
                text = "Stok ${Formatters.formatKg(sale.stockSoldKg)} → Asli ${Formatters.formatKg(sale.actualSoldKg)} (Selisih ${Formatters.formatSignedKg(sale.varianceKg)})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (sale.fifoBreakdownSummary.isNotBlank()) {
                Text(
                    text = "Rincian Modal: ${sale.fifoBreakdownSummary}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MonthYearSelectorRow(
    title: String?,
    selectedMonth: Int,
    selectedYear: Int,
    years: List<Int>,
    onMonthChange: (Int) -> Unit,
    onYearChange: (Int) -> Unit
) {
    val months = GlobalReportCalculator.fullMonthNames
    var monthExpanded by remember { mutableStateOf(false) }
    var yearExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ExposedDropdownMenuBox(
                expanded = monthExpanded,
                onExpandedChange = { monthExpanded = it },
                modifier = Modifier.weight(1.3f)
            ) {
                OutlinedTextField(
                    value = months.getOrElse(selectedMonth) { "Januari" },
                    onValueChange = {},
                    readOnly = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = monthExpanded) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
                )
                ExposedDropdownMenu(
                    expanded = monthExpanded,
                    onDismissRequest = { monthExpanded = false }
                ) {
                    months.forEachIndexed { idx, label ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                onMonthChange(idx)
                                monthExpanded = false
                            }
                        )
                    }
                }
            }

            ExposedDropdownMenuBox(
                expanded = yearExpanded,
                onExpandedChange = { yearExpanded = it },
                modifier = Modifier.weight(1f)
            ) {
                OutlinedTextField(
                    value = selectedYear.toString(),
                    onValueChange = {},
                    readOnly = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = yearExpanded) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
                )
                ExposedDropdownMenu(
                    expanded = yearExpanded,
                    onDismissRequest = { yearExpanded = false }
                ) {
                    years.forEach { yr ->
                        DropdownMenuItem(
                            text = { Text(yr.toString()) },
                            onClick = {
                                onYearChange(yr)
                                yearExpanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YearSelectorDropdown(
    selectedYear: Int,
    years: List<Int>,
    onYearChange: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = "Tahun $selectedYear (Jan – Des)",
            onValueChange = {},
            readOnly = true,
            label = { Text("Pilih Tahun") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
                .testTag("global_year_dropdown")
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            years.forEach { yr ->
                DropdownMenuItem(
                    text = { Text("Tahun $yr (Jan – Des)") },
                    onClick = {
                        onYearChange(yr)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun ProfitMetricBox(
    label: String,
    value: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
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
