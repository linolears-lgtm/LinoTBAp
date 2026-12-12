package com.example.ui.screens.store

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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.StoreProduct
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.StoreStockAdjustment
import com.example.domain.Formatters
import com.example.domain.StoreHistoryTypeFilter
import com.example.domain.StoreLedgerTxType
import com.example.domain.StoreProductLedgerSummary
import com.example.domain.StoreStockHistoryFilter
import com.example.domain.StoreStockLedgerEngine
import com.example.domain.StoreStockLedgerRow
import com.example.ui.theme.StoreCoralError
import com.example.ui.theme.StoreSkyPrimary
import com.example.ui.theme.StoreTealSecondary
import com.example.ui.theme.TabularNumericStyle
import java.util.Calendar

/**
 * Historical Stock Ledger (Buku Historikal Stok Barang) for Mode Toko.
 * Modeled on the user's screen recording:
 * - Product header with Closing Stock, Weighted-Average Modal, Closing FIFO Valuation & PIN-protected Opening Stock button
 * - Filters: Date Range, Customer/Supplier search, and Transaction Type (Jual, Beli, Lapor Hilang, Manufaktur)
 * - Chronological table: Tanggal | Tipe | Nasabah/Ket | No. Nota (clickable) | Harga | Masuk | Keluar | Saldo Akhir
 * - Bottom sticky Totals & Closing Valuation bar
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreStockHistoryScreen(
    product: StoreProduct,
    summary: StoreProductLedgerSummary?,
    sales: List<StoreSale>,
    purchases: List<StorePurchase>,
    adjustments: List<StoreStockAdjustment>,
    isStaffRole: Boolean,
    onRequestEditOpeningStock: (StoreProduct) -> Unit,
    onInspectInvoice: (StoreInvoiceInspectTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    var startMillis by remember { mutableStateOf<Long?>(null) }
    var endMillis by remember { mutableStateOf<Long?>(null) }
    var partyQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf(StoreHistoryTypeFilter.ALL) }
    var showDateRangeDialog by remember { mutableStateOf(false) }

    val allRows = summary?.rows.orEmpty()
    val filteredRows = remember(allRows, startMillis, endMillis, partyQuery, typeFilter) {
        val startBound = startMillis?.let { toStartOfDay(it) }
        val endBound = endMillis?.let { toEndOfDay(it) }
        StoreStockLedgerEngine.filterRows(
            rows = allRows,
            filter = StoreStockHistoryFilter(
                startDateMillis = startBound,
                endDateMillis = endBound,
                partyQuery = partyQuery,
                typeFilter = typeFilter
            )
        )
    }

    val totalIn = remember(filteredRows) { filteredRows.sumOf { it.inQty } }
    val totalOut = remember(filteredRows) { filteredRows.sumOf { it.outQty } }
    val closingQty = summary?.closingQty ?: product.stockQty
    val avgModal = summary?.weightedAverageUnitCost ?: product.referenceBuyPrice
    val closingValue = summary?.closingInventoryValue ?: (closingQty.coerceAtLeast(0.0) * avgModal)

    val tableHScroll = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Product Summary Header Card
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = product.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Satuan: ${product.unit} • Harga Jual: ${Formatters.formatRupiah(product.referenceSellPrice)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!isStaffRole) {
                        OutlinedButton(
                            onClick = { onRequestEditOpeningStock(product) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("stock_history_edit_opening_pin_btn")
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stok Awal (PIN)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // KPI Metrics Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StockHistoryKpiPill(
                        label = "Stok Akhir",
                        value = "${Formatters.formatWeightPlain(closingQty)} ${product.unit}",
                        accent = StoreSkyPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (!isStaffRole) {
                        StockHistoryKpiPill(
                            label = "Modal Rata-Rata",
                            value = Formatters.formatRupiah(avgModal),
                            accent = StoreTealSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        StockHistoryKpiPill(
                            label = "Nilai FIFO",
                            value = Formatters.formatRupiah(closingValue),
                            accent = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Filters: Date Range + Party Search + Type Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = partyQuery,
                        onValueChange = { partyQuery = it },
                        placeholder = { Text("Filter nasabah / nota...", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        trailingIcon = {
                            if (partyQuery.isNotEmpty()) {
                                IconButton(onClick = { partyQuery = "" }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Hapus", modifier = Modifier.size(15.dp))
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stock_history_party_filter")
                    )

                    OutlinedButton(
                        onClick = { showDateRangeDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp),
                        modifier = Modifier.testTag("stock_history_date_filter_btn")
                    ) {
                        Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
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
                            Icon(Icons.Default.Close, contentDescription = "Hapus filter tanggal", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                // Transaction Type Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StoreHistoryTypeFilter.entries.forEach { tf ->
                        FilterChip(
                            selected = typeFilter == tf,
                            onClick = { typeFilter = tf },
                            label = { Text(tf.label, fontSize = 12.sp) },
                            modifier = Modifier.testTag("stock_history_type_${tf.name}")
                        )
                    }
                }
            }
        }

        // Scrollable Chronological Table
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .horizontalScroll(tableHScroll)
        ) {
            Column(modifier = Modifier.width(if (isStaffRole) 640.dp else 760.dp)) {
                // Table Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TableHeaderCell("Tanggal", 88.dp)
                    TableHeaderCell("Tipe", 94.dp)
                    TableHeaderCell("Nasabah / Ket", 160.dp)
                    TableHeaderCell("No. Nota", 98.dp)
                    if (!isStaffRole) {
                        TableHeaderCell("Harga/Modal", 104.dp, TextAlign.End)
                    }
                    TableHeaderCell("Masuk", 68.dp, TextAlign.End)
                    TableHeaderCell("Keluar", 68.dp, TextAlign.End)
                    TableHeaderCell("Saldo", 72.dp, TextAlign.End)
                }

                if (filteredRows.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (allRows.isEmpty()) "Belum ada riwayat pergerakan stok untuk barang ini." else "Tidak ada transaksi sesuai filter.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(filteredRows, key = { it.rowId }) { row ->
                            StockLedgerTableRow(
                                row = row,
                                hideCost = isStaffRole,
                                onClick = {
                                    resolveInvoiceTarget(row, sales, purchases, adjustments)?.let { target ->
                                        onInspectInvoice(target)
                                    }
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }

        // Sticky Bottom Totals & Closing Valuation Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "TOTAL FILTER (${filteredRows.size} baris)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Masuk: +${Formatters.formatWeightPlain(totalIn)}",
                            style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                            color = StoreTealSecondary
                        )
                        Text(
                            text = "Keluar: -${Formatters.formatWeightPlain(totalOut)}",
                            style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                            color = StoreCoralError
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "SALDO AKHIR",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${Formatters.formatWeightPlain(closingQty)} ${product.unit}",
                        style = TabularNumericStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold),
                        color = StoreSkyPrimary
                    )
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
                        text = "Pilih Rentang Tanggal Riwayat",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 20.dp, top = 16.dp)
                    )
                },
                modifier = Modifier.height(450.dp)
            )
        }
    }
}

@Composable
private fun StockHistoryKpiPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.10f),
        modifier = modifier.border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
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

@Composable
private fun TableHeaderCell(
    text: String,
    widthDp: androidx.compose.ui.unit.Dp,
    align: TextAlign = TextAlign.Start
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        textAlign = align,
        maxLines = 1,
        modifier = Modifier
            .width(widthDp)
            .padding(horizontal = 4.dp)
    )
}

@Composable
private fun StockLedgerTableRow(
    row: StoreStockLedgerRow,
    hideCost: Boolean,
    onClick: () -> Unit
) {
    val isClickable = row.txType != StoreLedgerTxType.OPENING
    val typeBadgeColor = when (row.txType) {
        StoreLedgerTxType.OPENING -> Color(0xFF475569)
        StoreLedgerTxType.PURCHASE -> StoreTealSecondary
        StoreLedgerTxType.SALE -> StoreSkyPrimary
        StoreLedgerTxType.STOCK_LOSS -> StoreCoralError
        StoreLedgerTxType.MANUFACTURE_OUT -> Color(0xFFD97706)
        StoreLedgerTxType.MANUFACTURE_IN -> Color(0xFF0891B2)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(enabled = isClickable, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = Formatters.formatDateShort(row.dateMillis),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            modifier = Modifier
                .width(88.dp)
                .padding(horizontal = 4.dp)
        )
        Box(
            modifier = Modifier
                .width(94.dp)
                .padding(horizontal = 4.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = typeBadgeColor.copy(alpha = 0.13f)
            ) {
                Text(
                    text = row.txType.shortLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.Bold,
                    color = typeBadgeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Column(
            modifier = Modifier
                .width(160.dp)
                .padding(horizontal = 4.dp)
        ) {
            Text(
                text = row.particulars,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (row.note.isNotBlank()) {
                Text(
                    text = row.note,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            text = row.voucherNo,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = if (isClickable) FontWeight.Bold else FontWeight.Normal,
                textDecoration = if (isClickable) TextDecoration.Underline else TextDecoration.None
            ),
            color = if (isClickable) StoreSkyPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .width(98.dp)
                .padding(horizontal = 4.dp)
        )
        if (!hideCost) {
            val priceDisplay = if (row.txType == StoreLedgerTxType.SALE && row.rate > 0.0) {
                Formatters.formatRupiah(row.rate)
            } else {
                Formatters.formatRupiah(row.fifoCostRate)
            }
            Text(
                text = priceDisplay,
                style = TabularNumericStyle.copy(fontSize = 12.sp),
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier
                    .width(104.dp)
                    .padding(horizontal = 4.dp)
            )
        }
        Text(
            text = if (row.inQty > 0.0001) "+${Formatters.formatWeightPlain(row.inQty)}" else "-",
            style = TabularNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
            color = if (row.inQty > 0.0001) StoreTealSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier
                .width(68.dp)
                .padding(horizontal = 4.dp)
        )
        Text(
            text = if (row.outQty > 0.0001) "-${Formatters.formatWeightPlain(row.outQty)}" else "-",
            style = TabularNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
            color = if (row.outQty > 0.0001) StoreCoralError else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier
                .width(68.dp)
                .padding(horizontal = 4.dp)
        )
        Text(
            text = Formatters.formatWeightPlain(row.closingQty),
            style = TabularNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier
                .width(72.dp)
                .padding(horizontal = 4.dp)
        )
    }
}

private fun resolveInvoiceTarget(
    row: StoreStockLedgerRow,
    sales: List<StoreSale>,
    purchases: List<StorePurchase>,
    adjustments: List<StoreStockAdjustment>
): StoreInvoiceInspectTarget? {
    return when (row.txType) {
        StoreLedgerTxType.SALE -> sales.firstOrNull { it.id == row.referenceId }?.let { StoreInvoiceInspectTarget.Sale(it) }
        StoreLedgerTxType.PURCHASE -> purchases.firstOrNull { it.id == row.referenceId }?.let { StoreInvoiceInspectTarget.Purchase(it) }
        StoreLedgerTxType.STOCK_LOSS,
        StoreLedgerTxType.MANUFACTURE_OUT,
        StoreLedgerTxType.MANUFACTURE_IN -> adjustments.firstOrNull { it.id == row.referenceId }?.let { StoreInvoiceInspectTarget.Adjustment(it) }
        StoreLedgerTxType.OPENING -> null
    }
}

private fun toStartOfDay(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun toEndOfDay(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 23)
    set(Calendar.MINUTE, 59)
    set(Calendar.SECOND, 59)
    set(Calendar.MILLISECOND, 999)
}.timeInMillis
