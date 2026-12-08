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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SalesTransaction
import com.example.domain.Formatters
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import java.util.Calendar
import java.util.Locale

private enum class ProfitPeriodMode(val label: String) {
    LAST_3_MONTHS("3 Bulan"),
    LAST_6_MONTHS("6 Bulan"),
    LAST_12_MONTHS("12 Bulan"),
    CUSTOM("Kustom")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerProfitTab(
    sales: List<SalesTransaction>,
    availableCommodities: List<String>
) {
    val nowCal = remember { Calendar.getInstance() }
    val currentYear = nowCal.get(Calendar.YEAR)
    val currentMonth = nowCal.get(Calendar.MONTH)

    var periodMode by remember { mutableStateOf(ProfitPeriodMode.LAST_3_MONTHS) }
    var startMonth by remember { mutableIntStateOf(0) }
    var startYear by remember { mutableIntStateOf(currentYear) }
    var endMonth by remember { mutableIntStateOf(currentMonth) }
    var endYear by remember { mutableIntStateOf(currentYear) }

    // null = Global (Semua Komoditas)
    var selectedCommodity by remember { mutableStateOf<String?>(null) }
    var commodityDropdownOpen by remember { mutableStateOf(false) }

    val yearOptions = remember(sales, currentYear) {
        val years = sales.map {
            Calendar.getInstance().apply { timeInMillis = it.saleDateMillis }.get(Calendar.YEAR)
        }.toMutableSet()
        for (y in (currentYear - 4)..(currentYear + 1)) years.add(y)
        years.sortedDescending()
    }

    val commodityOptions = remember(sales, availableCommodities) {
        val map = linkedMapOf<String, String>()
        sales.forEach { s ->
            val key = s.commodityName.trim().lowercase(Locale("id", "ID"))
            if (key.isNotEmpty() && key !in map) map[key] = s.commodityName.trim()
        }
        availableCommodities.forEach { name ->
            val key = name.trim().lowercase(Locale("id", "ID"))
            if (key.isNotEmpty() && key !in map) map[key] = name.trim()
        }
        map.values.sortedBy { it.lowercase(Locale("id", "ID")) }
    }

    val (rangeStartMillis, rangeEndMillis) = remember(
        periodMode,
        startMonth,
        startYear,
        endMonth,
        endYear
    ) {
        computePeriodBounds(periodMode, startMonth, startYear, endMonth, endYear)
    }

    val filteredSales = remember(sales, rangeStartMillis, rangeEndMillis, selectedCommodity) {
        sales.filter { sale ->
            val inPeriod = sale.saleDateMillis in rangeStartMillis..rangeEndMillis
            val inScope = selectedCommodity == null ||
                sale.commodityName.equals(selectedCommodity, ignoreCase = true)
            inPeriod && inScope
        }
    }

    val totalRevenue = remember(filteredSales) { filteredSales.sumOf { it.totalRevenue } }
    val totalFifoCost = remember(filteredSales) { filteredSales.sumOf { it.fifoCostTotal } }
    val totalProfit = remember(filteredSales) { filteredSales.sumOf { it.profitAmount } }
    val totalVarianceKg = remember(filteredSales) { filteredSales.sumOf { it.varianceKg } }
    val totalStockSoldKg = remember(filteredSales) { filteredSales.sumOf { it.stockSoldKg } }
    val totalActualSoldKg = remember(filteredSales) { filteredSales.sumOf { it.actualSoldKg } }
    val marginPct = if (totalRevenue > 0.0) (totalProfit / totalRevenue) * 100.0 else 0.0

    val adaptive = LocalAdaptiveLayout.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = adaptive.maxContentWidth),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Filter Card: Period & Global / Commodity Scope
        item(key = "profit_filter_card") {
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
                        text = "RENTANG WAKTU KEUNTUNGAN (FIFO)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ProfitPeriodMode.entries.forEach { mode ->
                            FilterChip(
                                selected = periodMode == mode,
                                onClick = { periodMode = mode },
                                label = { Text(mode.label, fontSize = 11.sp) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profit_period_${mode.name}")
                            )
                        }
                    }

                    if (periodMode == ProfitPeriodMode.CUSTOM) {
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

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    ExposedDropdownMenuBox(
                        expanded = commodityDropdownOpen,
                        onExpandedChange = { commodityDropdownOpen = it }
                    ) {
                        OutlinedTextField(
                            value = selectedCommodity ?: "Global (Semua Komoditas)",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Cakupan Komoditas") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = commodityDropdownOpen) },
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
                }
            }
        }

        // Profit KPI Cards
        item(key = "profit_kpi_cards") {
            if (adaptive.isExpanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProfitMetricBox(
                        label = "Keuntungan Bersih",
                        value = Formatters.formatRupiah(totalProfit),
                        subtitle = "Margin ${Formatters.formatWeightPlain(marginPct)}%",
                        accent = if (totalProfit >= 0.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    ProfitMetricBox(
                        label = "Akumulasi Selisih",
                        value = Formatters.formatSignedKg(totalVarianceKg),
                        subtitle = when {
                            totalVarianceKg < -0.0001 -> "Total Penyusutan"
                            totalVarianceKg > 0.0001 -> "Total Kelebihan"
                            else -> "Seimbang (Pas)"
                        },
                        accent = when {
                            totalVarianceKg < -0.0001 -> MaterialTheme.colorScheme.error
                            totalVarianceKg > 0.0001 -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.weight(1f)
                    )
                    ProfitMetricBox(
                        label = "Total Omzet Jual",
                        value = Formatters.formatRupiah(totalRevenue),
                        subtitle = "Berat asli ${Formatters.formatKg(totalActualSoldKg)}",
                        accent = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    ProfitMetricBox(
                        label = "Total Modal FIFO",
                        value = Formatters.formatRupiah(totalFifoCost),
                        subtitle = "Jual stok ${Formatters.formatKg(totalStockSoldKg)}",
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ProfitMetricBox(
                            label = "Keuntungan Bersih",
                            value = Formatters.formatRupiah(totalProfit),
                            subtitle = "Margin ${Formatters.formatWeightPlain(marginPct)}%",
                            accent = if (totalProfit >= 0.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        ProfitMetricBox(
                            label = "Akumulasi Selisih",
                            value = Formatters.formatSignedKg(totalVarianceKg),
                            subtitle = when {
                                totalVarianceKg < -0.0001 -> "Total Penyusutan"
                                totalVarianceKg > 0.0001 -> "Total Kelebihan"
                                else -> "Seimbang (Pas)"
                            },
                            accent = when {
                                totalVarianceKg < -0.0001 -> MaterialTheme.colorScheme.error
                                totalVarianceKg > 0.0001 -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ProfitMetricBox(
                            label = "Total Omzet Jual",
                            value = Formatters.formatRupiah(totalRevenue),
                            subtitle = "Berat asli ${Formatters.formatKg(totalActualSoldKg)}",
                            accent = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        ProfitMetricBox(
                            label = "Total Modal FIFO",
                            value = Formatters.formatRupiah(totalFifoCost),
                            subtitle = "Jual stok ${Formatters.formatKg(totalStockSoldKg)}",
                            accent = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item(key = "profit_list_header") {
            Text(
                text = "RINCIAN PENJUALAN PERIODE INI (${filteredSales.size} TRANSAKSI)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (filteredSales.isEmpty()) {
            item(key = "profit_empty") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Belum ada data penjualan pada rentang waktu dan komoditas yang dipilih.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else if (adaptive.useTwoColumnCards) {
            val pairedSales = filteredSales.chunked(2)
            items(pairedSales, key = { pair -> "profit_pair_${pair.first().id.ifBlank { pair.first().saleDateMillis.toString() }}" }) { pair ->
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
            items(filteredSales, key = { it.id.ifBlank { "${it.saleDateMillis}_${it.buyerName}" } }) { sale ->
                ProfitSaleRowCard(sale = sale)
            }
        }

        item(key = "profit_bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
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
                    text = "FIFO: ${sale.fifoBreakdownSummary}",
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
    title: String,
    selectedMonth: Int,
    selectedYear: Int,
    years: List<Int>,
    onMonthChange: (Int) -> Unit,
    onYearChange: (Int) -> Unit
) {
    val months = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember"
    )
    var monthExpanded by remember { mutableStateOf(false) }
    var yearExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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

private fun computePeriodBounds(
    mode: ProfitPeriodMode,
    startMonth: Int,
    startYear: Int,
    endMonth: Int,
    endYear: Int
): Pair<Long, Long> {
    if (mode != ProfitPeriodMode.CUSTOM) {
        val monthsBack = when (mode) {
            ProfitPeriodMode.LAST_3_MONTHS -> 3
            ProfitPeriodMode.LAST_6_MONTHS -> 6
            ProfitPeriodMode.LAST_12_MONTHS -> 12
            ProfitPeriodMode.CUSTOM -> 3
        }
        val endCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        val startCal = Calendar.getInstance().apply {
            add(Calendar.MONTH, -(monthsBack - 1))
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return startCal.timeInMillis to endCal.timeInMillis
    }

    val rawStart = Calendar.getInstance().apply {
        set(Calendar.YEAR, startYear)
        set(Calendar.MONTH, startMonth.coerceIn(0, 11))
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val rawEnd = Calendar.getInstance().apply {
        set(Calendar.YEAR, endYear)
        set(Calendar.MONTH, endMonth.coerceIn(0, 11))
        set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis

    return if (rawStart <= rawEnd) rawStart to rawEnd else rawEnd to rawStart
}
