package com.example.ui.screens.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.SalesTransaction
import com.example.data.model.WeighingTransaction
import com.example.domain.CommodityHistoryTypeFilter
import com.example.domain.CommodityStockHistoryEngine
import com.example.domain.CommodityStockLedgerRow
import com.example.domain.Formatters
import com.example.ui.theme.TabularNumericStyle
import java.util.Calendar
import kotlin.math.abs

/**
 * Full-screen adaptive Historical Stock Ledger modal for a single Hasil Bumi commodity,
 * modeled after Mode Toko's StoreStockHistoryScreen with FIFO KPIs, filters (date range,
 * party search, transaction type), chronological ledger table, and tap-to-inspect details.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommodityStockHistoryDialog(
    commodityName: String,
    purchases: List<WeighingTransaction>,
    sales: List<SalesTransaction>,
    onDismiss: () -> Unit
) {
    val summary = remember(commodityName, purchases, sales) {
        CommodityStockHistoryEngine.buildLedger(commodityName, purchases, sales)
    }

    var startMillis by remember { mutableStateOf<Long?>(null) }
    var endMillis by remember { mutableStateOf<Long?>(null) }
    var partyQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf(CommodityHistoryTypeFilter.ALL) }
    var showDateRangeDialog by remember { mutableStateOf(false) }
    var inspectedRow by remember { mutableStateOf<CommodityStockLedgerRow?>(null) }

    val filteredRows = remember(summary.rows, startMillis, endMillis, partyQuery, typeFilter) {
        CommodityStockHistoryEngine.filterRows(
            rows = summary.rows,
            startDateMillis = startMillis?.let { toDayStartMillis(it) },
            endDateMillis = endMillis?.let { toDayEndMillis(it) },
            partyQuery = partyQuery,
            typeFilter = typeFilter
        )
    }

    val filteredInKg = remember(filteredRows) { filteredRows.sumOf { it.inKg } }
    val filteredOutKg = remember(filteredRows) { filteredRows.sumOf { it.outStockKg } }
    val filteredVarianceKg = remember(filteredRows) { filteredRows.sumOf { it.varianceKg } }

    val tableHScroll = rememberScrollState()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
                .testTag("commodity_stock_history_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header + KPIs + Filters
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Inventory2,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Histori Stok • ${summary.commodityName}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${summary.rows.size} mutasi FIFO • Ketuk baris untuk rincian nota",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("commodity_history_close_btn")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Tutup")
                            }
                        }

                        // 2x2 KPI Strip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CommodityKpiBox(
                                label = "Sisa Stok FIFO",
                                value = Formatters.formatKg(summary.closingStockKg),
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            CommodityKpiBox(
                                label = "Nilai Modal FIFO",
                                value = Formatters.formatRupiah(summary.closingInventoryValueRp),
                                accent = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CommodityKpiBox(
                                label = "Modal Rata-Rata / Kg",
                                value = Formatters.formatRupiah(summary.weightedAvgCostPerKg),
                                accent = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.weight(1f)
                            )
                            CommodityKpiBox(
                                label = "Akumulasi Selisih",
                                value = Formatters.formatSignedKg(summary.totalVarianceKg),
                                accent = when {
                                    summary.totalVarianceKg < -0.0001 -> MaterialTheme.colorScheme.error
                                    summary.totalVarianceKg > 0.0001 -> Color(0xFF15803D)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Search + Date Range Filter
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = partyQuery,
                                onValueChange = { partyQuery = it },
                                placeholder = { Text("Cari penjual / buyer...", fontSize = 12.sp) },
                                leadingIcon = {
                                    Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                trailingIcon = {
                                    if (partyQuery.isNotEmpty()) {
                                        IconButton(onClick = { partyQuery = "" }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Filled.Close, contentDescription = "Hapus", modifier = Modifier.size(15.dp))
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("commodity_history_search_input")
                            )

                            OutlinedButton(
                                onClick = { showDateRangeDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp),
                                modifier = Modifier.testTag("commodity_history_date_btn")
                            ) {
                                Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (startMillis != null && endMillis != null) {
                                        "${Formatters.formatDateShort(startMillis!!)}–${Formatters.formatDateShort(endMillis!!)}"
                                    } else "Tanggal",
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                            if (startMillis != null || endMillis != null) {
                                IconButton(
                                    onClick = {
                                        startMillis = null
                                        endMillis = null
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Reset tanggal", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }

                        // Filter Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CommodityHistoryTypeFilter.entries.forEach { filter ->
                                FilterChip(
                                    selected = typeFilter == filter,
                                    onClick = { typeFilter = filter },
                                    label = { Text(filter.label, fontSize = 11.sp) },
                                    modifier = Modifier.testTag("commodity_history_chip_${filter.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Horizontal scrollable table header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .horizontalScroll(tableHScroll)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Tanggal", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.width(84.dp))
                    Text("Tipe", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.width(64.dp))
                    Text("Penjual / Buyer", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.width(126.dp))
                    Text("Harga/Kg", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(86.dp))
                    Text("Masuk", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(74.dp))
                    Text("Keluar", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(74.dp))
                    Text("Selisih", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(72.dp))
                    Text("Saldo", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(82.dp))
                }
                HorizontalDivider()

                // Chronological rows
                if (filteredRows.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Tidak ada riwayat mutasi sesuai filter.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        items(filteredRows, key = { it.stableKey }) { row ->
                            val typeBg = if (row.isPurchase) {
                                Color(0xFFDCFCE7)
                            } else {
                                Color(0xFFFEF3C7)
                            }
                            val typeFg = if (row.isPurchase) {
                                Color(0xFF166534)
                            } else {
                                Color(0xFF92400E)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { inspectedRow = row }
                                    .horizontalScroll(tableHScroll)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = Formatters.formatDateShort(row.dateMillis),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.width(84.dp)
                                )
                                Box(modifier = Modifier.width(64.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = typeBg
                                    ) {
                                        Text(
                                            text = if (row.isPurchase) "BELI" else "JUAL",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = typeFg,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = row.partyName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.width(126.dp)
                                )
                                Text(
                                    text = Formatters.formatRupiah(row.pricePerKg),
                                    style = TabularNumericStyle.copy(fontSize = 11.sp),
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(86.dp)
                                )
                                Text(
                                    text = if (row.inKg > 0.0001) "+${Formatters.formatWeightPlain(row.inKg)}" else "-",
                                    style = TabularNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                    color = if (row.inKg > 0.0001) Color(0xFF15803D) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(74.dp)
                                )
                                Text(
                                    text = if (row.outStockKg > 0.0001) "-${Formatters.formatWeightPlain(row.outStockKg)}" else "-",
                                    style = TabularNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                    color = if (row.outStockKg > 0.0001) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(74.dp)
                                )
                                Text(
                                    text = if (row.hasVariance) Formatters.formatSignedKg(row.varianceKg) else "-",
                                    style = TabularNumericStyle.copy(fontSize = 11.sp),
                                    color = when {
                                        row.varianceKg < -0.0001 -> MaterialTheme.colorScheme.error
                                        row.varianceKg > 0.0001 -> Color(0xFF15803D)
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(72.dp)
                                )
                                Text(
                                    text = "${Formatters.formatWeightPlain(row.runningStockKg)} kg",
                                    style = TabularNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.ExtraBold),
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(82.dp)
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }

                // Bottom sticky totals bar
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Total Filter (${filteredRows.size} baris)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Masuk ${Formatters.formatKg(filteredInKg)} • Keluar ${Formatters.formatKg(filteredOutKg)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Selisih Filter",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.formatSignedKg(filteredVarianceKg),
                                style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                color = if (filteredVarianceKg < -0.0001) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDateRangeDialog) {
        val rangeState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = startMillis,
            initialSelectedEndDateMillis = endMillis
        )
        DatePickerDialog(
            onDismissRequest = { showDateRangeDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        startMillis = rangeState.selectedStartDateMillis
                        endMillis = rangeState.selectedEndDateMillis ?: rangeState.selectedStartDateMillis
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
                        text = "Rentang Tanggal Histori Stok",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 20.dp, top = 16.dp)
                    )
                },
                modifier = Modifier.height(460.dp)
            )
        }
    }

    inspectedRow?.let { row ->
        AlertDialog(
            onDismissRequest = { inspectedRow = null },
            title = {
                Text(
                    text = if (row.isPurchase) "Rincian Nota Pembelian" else "Rincian Nota Penjualan",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Tanggal: ${Formatters.formatDateTime(row.dateMillis)}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "${if (row.isPurchase) "Penjual" else "Pembeli"}: ${row.partyName}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text("Barang: ${summary.commodityName}", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    if (row.isPurchase) {
                        val tx = row.sourcePurchase
                        Text("Berat Bruto: ${Formatters.formatKg(tx?.grossWeightKg ?: row.inKg)}")
                        if ((tx?.sackCount ?: 0L) > 0L) {
                            Text("Jumlah Karung: ${tx?.sackCount} karung")
                        }
                        Text("Berat Netto Masuk: ${Formatters.formatKg(row.inKg)}", fontWeight = FontWeight.Bold)
                        Text("Harga Beli / Kg: ${Formatters.formatRupiah(row.pricePerKg)}")
                        Text("Total Beli: ${Formatters.formatRupiah(row.totalRp)}", fontWeight = FontWeight.Bold)
                        if (tx != null && tx.unpaidAmount > 0.5) {
                            Text(
                                "Sisa Utang Nota: ${Formatters.formatRupiah(tx.unpaidAmount)}",
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        val sale = row.sourceSale
                        Text("Stok Keluar Gudang: ${Formatters.formatKg(row.outStockKg)}", fontWeight = FontWeight.Bold)
                        Text("Berat Asli Jual: ${Formatters.formatKg(row.actualSoldKg)}")
                        if (abs(row.varianceKg) > 0.0001) {
                            Text(
                                "Selisih (Susut/Lebih): ${Formatters.formatSignedKg(row.varianceKg)}",
                                color = if (row.varianceKg < 0.0) MaterialTheme.colorScheme.error else Color(0xFF15803D),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text("Harga Jual / Kg: ${Formatters.formatRupiah(row.pricePerKg)}")
                        Text("Total Omzet: ${Formatters.formatRupiah(row.totalRp)}", fontWeight = FontWeight.Bold)
                        Text("Modal Pokok FIFO: ${Formatters.formatRupiah(row.fifoCostRp)}")
                        if (sale != null) {
                            Text(
                                "Laba Kotor: ${Formatters.formatRupiah(sale.profitAmount)}",
                                color = if (sale.profitAmount >= 0.0) Color(0xFF15803D) else MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                            if (sale.fifoBreakdownSummary.isNotBlank()) {
                                Text(
                                    "Batch FIFO: ${sale.fifoBreakdownSummary}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    HorizontalDivider()
                    Text(
                        "Saldo Stok Setelah Mutasi: ${Formatters.formatKg(row.runningStockKg)}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectedRow = null }) { Text("Tutup") }
            }
        )
    }
}

@Composable
private fun CommodityKpiBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(12.dp)),
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.08f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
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
                style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun toDayStartMillis(millis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

private fun toDayEndMillis(millis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }
    return cal.timeInMillis
}
