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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DeductionType
import com.example.data.model.UiState
import com.example.domain.Formatters
import com.example.ui.components.EditableComboBox
import com.example.ui.components.PrintReceiptOptionsDialog
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.util.ThermalReceiptPrinter
import com.example.viewmodel.AppViewModel
import com.example.viewmodel.SalesViewModel
import java.util.Calendar
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalesScreen(
    appViewModel: AppViewModel,
    salesViewModel: SalesViewModel,
    onNavigateBack: () -> Unit,
    onOpenNota300ForSale: () -> Unit = {},
    onWeighingDraftConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val adaptive = LocalAdaptiveLayout.current
    val state by salesViewModel.uiState.collectAsStateWithLifecycle()
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()
    val savedBuyers by appViewModel.savedBuyers.collectAsStateWithLifecycle()
    val savedCommodities by appViewModel.savedCommodities.collectAsStateWithLifecycle()
    val transactionsState by appViewModel.transactionsState.collectAsStateWithLifecycle()
    val salesState by appViewModel.salesState.collectAsStateWithLifecycle()

    val purchases = (transactionsState as? UiState.Success)?.data?.map { it.transaction }.orEmpty()
    val existingSales = (salesState as? UiState.Success)?.data?.map { it.sale }.orEmpty()

    LaunchedEffect(purchases, existingSales, savedCommodities) {
        salesViewModel.syncInventoryData(
            purchases = purchases,
            sales = existingSales,
            defaultCommodity = savedCommodities.firstOrNull()
        )
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Penjualan (FIFO)",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Hitung modal FIFO, penyusutan, & kas masuk",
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
                                .testTag("sales_back_button")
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
                        onClick = { showResetConfirm = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("sales_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = "Bersihkan Form",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = adaptive.maxContentWidth),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.errorMessage != null) {
                    item(key = "sales_error_banner") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                // 1. Tanggal, Pembeli (terpisah dari Penjual), & Jenis Barang
                item(key = "sales_header_card") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                MaterialTheme.shapes.large
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "TANGGAL PENJUALAN",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = Formatters.formatDateTime(state.saleDateMillis),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showDatePicker = true },
                                    modifier = Modifier
                                        .height(44.dp)
                                        .testTag("sales_change_date_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CalendarMonth,
                                        contentDescription = "Ubah Tanggal",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Ubah")
                                }
                            }

                            if (adaptive.useTwoColumnCards) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        EditableComboBox(
                                            label = "Nama Pembeli (Nasabah Pembeli)",
                                            value = state.buyerName,
                                            onValueChange = { salesViewModel.updateBuyerName(it) },
                                            suggestions = savedBuyers,
                                            placeholder = "Ketik atau pilih nama pembeli...",
                                            testTagPrefix = "buyer_combobox",
                                            supportingText = "Daftar pembeli terpisah dari penjual"
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        EditableComboBox(
                                            label = "Jenis Barang",
                                            value = state.commodityName,
                                            onValueChange = { salesViewModel.updateCommodityName(it) },
                                            suggestions = savedCommodities,
                                            placeholder = "Pilih barang yang dijual...",
                                            testTagPrefix = "sales_commodity_combobox",
                                            supportingText = "Sisa stok FIFO tersedia: ${Formatters.formatKg(state.availableStockKg)}"
                                        )
                                    }
                                }
                            } else {
                                EditableComboBox(
                                    label = "Nama Pembeli (Nasabah Pembeli)",
                                    value = state.buyerName,
                                    onValueChange = { salesViewModel.updateBuyerName(it) },
                                    suggestions = savedBuyers,
                                    placeholder = "Ketik atau pilih nama pembeli...",
                                    testTagPrefix = "buyer_combobox",
                                    supportingText = "Daftar pembeli tersimpan terpisah dari daftar penjual"
                                )

                                EditableComboBox(
                                    label = "Jenis Barang",
                                    value = state.commodityName,
                                    onValueChange = { salesViewModel.updateCommodityName(it) },
                                    suggestions = savedCommodities,
                                    placeholder = "Pilih barang yang dijual...",
                                    testTagPrefix = "sales_commodity_combobox",
                                    supportingText = "Sisa stok FIFO tersedia: ${Formatters.formatKg(state.availableStockKg)}"
                                )
                            }
                        }
                    }
                }

                // 2. Berat Stok vs Berat Jual Asli & Selisih (Penyusutan / Kelebihan)
                item(key = "sales_weight_card") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                MaterialTheme.shapes.large
                            )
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
                                Text(
                                    text = "DATA BERAT & SELISIH STOK",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                if (state.attachedWeighingDraft == null) {
                                    TextButton(
                                        onClick = onOpenNota300ForSale,
                                        modifier = Modifier.testTag("sales_open_nota300_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.GridView,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Timbang via Nota 300", fontSize = 12.sp)
                                    }
                                }
                            }

                            val attachedDraft = state.attachedWeighingDraft
                            if (attachedDraft != null) {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f),
                                            MaterialTheme.shapes.medium
                                        )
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
                                            Text(
                                                text = if (attachedDraft.sourceDraftId != null) {
                                                    "LAMPIRAN DRAF TIMBANG 300"
                                                } else {
                                                    "LAMPIRAN TIMBANGAN NOTA 300"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                            Text(
                                                text = "${attachedDraft.weights.size} ktk • ${attachedDraft.sackCount} krg",
                                                style = TabularNumericStyle.copy(fontSize = 12.sp),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        if (attachedDraft.sourceDraftId != null) {
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = "Draf Karyawan • otomatis terhapus dari antrean saat disimpan",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.tertiary,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                        SalesSummaryRow("Bruto Timbangan", Formatters.formatKg(attachedDraft.grossWeightKg))
                                        if (attachedDraft.autoSackDeductionKg > 0.0) {
                                            SalesSummaryRow(
                                                "Pot. Karung Otomatis",
                                                "-${Formatters.formatKg(attachedDraft.autoSackDeductionKg)}"
                                            )
                                        }

                                        // Inline Potongan Lanjutan Admin (% atau Kg)
                                        HorizontalDivider(
                                            modifier = Modifier.padding(vertical = 4.dp),
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                        )
                                        Text(
                                            text = "POTONGAN LANJUTAN (OPSIONAL — ADMIN)",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            FilterChip(
                                                selected = state.attachedDeductionType == DeductionType.PERCENT,
                                                onClick = { salesViewModel.updateAttachedDeductionType(DeductionType.PERCENT) },
                                                label = { Text("%", fontSize = 12.sp) },
                                                modifier = Modifier.testTag("sales_attached_ded_percent")
                                            )
                                            FilterChip(
                                                selected = state.attachedDeductionType == DeductionType.KG,
                                                onClick = { salesViewModel.updateAttachedDeductionType(DeductionType.KG) },
                                                label = { Text("Kg", fontSize = 12.sp) },
                                                modifier = Modifier.testTag("sales_attached_ded_kg")
                                            )
                                            OutlinedTextField(
                                                value = state.attachedDeductionInput,
                                                onValueChange = { salesViewModel.updateAttachedDeductionInput(it) },
                                                label = {
                                                    Text(
                                                        if (state.attachedDeductionType == DeductionType.PERCENT) {
                                                            "Pot. (%)"
                                                        } else {
                                                            "Pot. (Kg)"
                                                        }
                                                    )
                                                },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                textStyle = TabularNumericStyle.copy(fontSize = 14.sp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("sales_attached_ded_input")
                                            )
                                        }

                                        if (attachedDraft.deductionKg > 0.0) {
                                            SalesSummaryRow(
                                                "Potongan Lanjutan",
                                                "-${Formatters.formatKg(attachedDraft.deductionKg)}"
                                            )
                                        }
                                        SalesSummaryRow("Netto Hasil Timbang", Formatters.formatKg(attachedDraft.netWeightKg))
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = onOpenNota300ForSale,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(42.dp)
                                                    .testTag("sales_edit_nota300_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Edit,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Ubah Timbangan", fontSize = 12.sp)
                                            }
                                            OutlinedButton(
                                                onClick = { salesViewModel.detachWeighingDraft() },
                                                modifier = Modifier
                                                    .height(42.dp)
                                                    .testTag("sales_detach_nota300_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Close,
                                                    contentDescription = "Lepas Lampiran",
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Lepas", fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = state.stockSoldInput,
                                    onValueChange = { salesViewModel.updateStockSoldInput(it) },
                                    label = { Text("Jual Stok (Kg)") },
                                    supportingText = { Text("Acuan potong stok & FIFO") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    textStyle = TabularNumericStyle.copy(fontSize = 15.sp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sales_stock_sold_input")
                                )

                                OutlinedTextField(
                                    value = state.actualSoldInput,
                                    onValueChange = { salesViewModel.updateActualSoldInput(it) },
                                    label = { Text("Berat Jual Asli (Kg)") },
                                    supportingText = { Text("Netto asli dibayar pembeli") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    textStyle = TabularNumericStyle.copy(fontSize = 15.sp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sales_actual_sold_input")
                                )
                            }

                            // Automatic Shrinkage / Surplus Variance Display
                            if (state.stockSoldKg > 0.0 || state.actualSoldKg > 0.0) {
                                val variance = state.varianceKg
                                val isShrink = variance < -0.0001
                                val isSurplus = variance > 0.0001
                                val bgColor = when {
                                    isShrink -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                                    isSurplus -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                                val accentColor = when {
                                    isShrink -> MaterialTheme.colorScheme.error
                                    isSurplus -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                val title = when {
                                    isShrink -> "Penyusutan (Kurang): ${Formatters.formatSignedKg(variance)}"
                                    isSurplus -> "Kelebihan (Lebih): ${Formatters.formatSignedKg(variance)}"
                                    else -> "Selisih Berat: 0 kg (Pas)"
                                }

                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = bgColor,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isShrink) Icons.Filled.TrendingDown else Icons.Filled.TrendingUp,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column {
                                            Text(
                                                text = title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = accentColor
                                            )
                                            Text(
                                                text = "Tercatat otomatis di laporan; stok tetap dipotong sesuai Jual Stok (${Formatters.formatKg(state.stockSoldKg)}).",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            if (state.fifoResult.shortageKg > 0.0001) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.WarningAmber,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Jual Stok melebihi sisa stok pembelian tercatat sebesar ${Formatters.formatKg(state.fifoResult.shortageKg)}.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Harga Jual, Rincian Modal FIFO & Estimasi Keuntungan
                item(key = "sales_fifo_card") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                MaterialTheme.shapes.large
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "HARGA JUAL & PERHITUNGAN MODAL FIFO",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )

                            OutlinedTextField(
                                value = state.sellPricePerKgInput,
                                onValueChange = { salesViewModel.updateSellPriceInput(it) },
                                label = { Text("Harga Jual / Kg (Rp)") },
                                prefix = { Text("Rp ") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                textStyle = TabularNumericStyle.copy(fontSize = 16.sp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sales_price_input")
                            )

                            if (state.fifoResult.consumedLayers.isNotEmpty()) {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "RINCIAN MODAL FIFO (FIRST-IN FIRST-OUT)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                        state.fifoResult.consumedLayers.forEach { tier ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "${Formatters.formatWeightPlain(tier.usedKg)} kg × ${Formatters.formatRupiah(tier.pricePerKg)}",
                                                    style = TabularNumericStyle.copy(fontSize = 12.sp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = Formatters.formatRupiah(tier.cost),
                                                    style = TabularNumericStyle.copy(fontSize = 12.sp),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            SalesSummaryRow("Total Omzet (Berat Asli × Harga)", Formatters.formatRupiah(state.totalRevenue))
                            SalesSummaryRow("Total Modal FIFO", Formatters.formatRupiah(state.fifoCostTotal))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (state.profitAmount >= 0.0) "Keuntungan Bersih" else "Rugi Penjualan",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = Formatters.formatRupiah(state.profitAmount),
                                    style = TabularNumericStyle.copy(fontSize = 18.sp),
                                    color = if (state.profitAmount >= 0.0) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    }
                                )
                            }
                        }
                    }
                }

                // 4. Penerimaan Pembayaran (Kas Tunai / Kas Bank / Piutang Pembeli)
                item(key = "sales_payment_card") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                MaterialTheme.shapes.large
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "PENERIMAAN PEMBAYARAN (KAS MASUK)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val isFullCash = state.totalRevenue > 0.0 &&
                                    state.bankReceived == 0.0 &&
                                    abs(state.cashReceived - state.totalRevenue) < 1.0
                                val isFullBank = state.totalRevenue > 0.0 &&
                                    state.cashReceived == 0.0 &&
                                    abs(state.bankReceived - state.totalRevenue) < 1.0
                                val isPiutang = state.totalRevenue > 0.0 && state.totalReceived == 0.0

                                FilterChip(
                                    selected = isFullCash,
                                    onClick = { salesViewModel.receiveFullCash() },
                                    label = { Text("Lunas Tunai", fontSize = 11.sp) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Payments,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("sales_full_cash_chip")
                                )
                                FilterChip(
                                    selected = isFullBank,
                                    onClick = { salesViewModel.receiveFullBank() },
                                    label = { Text("Lunas Bank", fontSize = 11.sp) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.AccountBalance,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("sales_full_bank_chip")
                                )
                                FilterChip(
                                    selected = isPiutang,
                                    onClick = { salesViewModel.clearReceipts() },
                                    label = { Text("Piutang", fontSize = 11.sp) },
                                    modifier = Modifier.testTag("sales_unpaid_chip")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = state.cashReceivedInput,
                                    onValueChange = { salesViewModel.updateCashReceivedInput(it) },
                                    label = { Text("Masuk Kas Tunai") },
                                    prefix = { Text("Rp ") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    textStyle = TabularNumericStyle.copy(fontSize = 14.sp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sales_cash_received_input")
                                )
                                OutlinedTextField(
                                    value = state.bankReceivedInput,
                                    onValueChange = { salesViewModel.updateBankReceivedInput(it) },
                                    label = { Text("Masuk Kas Bank") },
                                    prefix = { Text("Rp ") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    textStyle = TabularNumericStyle.copy(fontSize = 14.sp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sales_bank_received_input")
                                )
                            }

                            if (state.totalRevenue > 0.0) {
                                val (bg, fg, label) = when {
                                    state.overpaidAmount > 1.0 -> Triple(
                                        MaterialTheme.colorScheme.errorContainer,
                                        MaterialTheme.colorScheme.onErrorContainer,
                                        "Nominal diterima lebih ${Formatters.formatRupiah(state.overpaidAmount)} dari omzet"
                                    )
                                    state.unpaidAmount > 0.5 -> Triple(
                                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                        MaterialTheme.colorScheme.secondary,
                                        "Sisa Piutang dari Pembeli: ${Formatters.formatRupiah(state.unpaidAmount)}"
                                    )
                                    else -> Triple(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                        MaterialTheme.colorScheme.primary,
                                        "Status Pembayaran Pembeli: Lunas"
                                    )
                                }
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = bg,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = fg,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Save CTA
                item(key = "sales_save_button_item") {
                    Button(
                        onClick = {
                            salesViewModel.saveSale(
                                onWeighingDraftConsumed = onWeighingDraftConsumed
                            ) { sale, sourceDraftId ->
                                appViewModel.saveSalesTransaction(sale, sourceDraftId = sourceDraftId)
                            }
                        },
                        enabled = !state.isSaving,
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_sale_button")
                    ) {
                        if (state.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Menyimpan Penjualan...")
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Save,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Simpan Transaksi Penjualan", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                item(key = "sales_bottom_spacer") { Spacer(modifier = Modifier.height(20.dp)) }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = state.saleDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedUtc = datePickerState.selectedDateMillis
                        if (pickedUtc != null) {
                            val currentCal = Calendar.getInstance().apply { timeInMillis = state.saleDateMillis }
                            val pickedCal = Calendar.getInstance().apply { timeInMillis = pickedUtc }
                            val merged = Calendar.getInstance().apply {
                                set(Calendar.YEAR, pickedCal.get(Calendar.YEAR))
                                set(Calendar.MONTH, pickedCal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, pickedCal.get(Calendar.DAY_OF_MONTH))
                                set(Calendar.HOUR_OF_DAY, currentCal.get(Calendar.HOUR_OF_DAY))
                                set(Calendar.MINUTE, currentCal.get(Calendar.MINUTE))
                                set(Calendar.SECOND, 0)
                            }
                            salesViewModel.updateDate(merged.timeInMillis)
                        }
                        showDatePicker = false
                    }
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            }
        ) { DatePicker(state = datePickerState) }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Bersihkan Form Penjualan?") },
            text = { Text("Seluruh data input penjualan yang sedang diketik akan dihapus.") },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        salesViewModel.resetForm()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Bersihkan") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Batal") }
            }
        )
    }

    var showPrintSaleOptions by remember { mutableStateOf(false) }

    val saved = state.savedSale
    if (saved != null) {
        AlertDialog(
            onDismissRequest = {
                showPrintSaleOptions = false
                salesViewModel.dismissSavedDialog(resetAfter = false)
            },
            icon = {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Tersimpan",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = { Text("Penjualan Tersimpan!") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${saved.buyerName} • ${saved.commodityName}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Jual Stok: ${Formatters.formatKg(saved.stockSoldKg)} | Berat Asli: ${Formatters.formatKg(saved.actualSoldKg)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Selisih: ${Formatters.formatSignedKg(saved.varianceKg)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (saved.varianceKg < 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Omzet: ${Formatters.formatRupiah(saved.totalRevenue)} | Modal FIFO: ${Formatters.formatRupiah(saved.fifoCostTotal)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Keuntungan: ${Formatters.formatRupiah(saved.profitAmount)}",
                        style = TabularNumericStyle.copy(fontSize = 16.sp),
                        color = if (saved.profitAmount >= 0.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    val paySummary = buildList {
                        if (saved.cashReceived > 0.5) add("Tunai ${Formatters.formatRupiah(saved.cashReceived)}")
                        if (saved.bankReceived > 0.5) add("Bank ${Formatters.formatRupiah(saved.bankReceived)}")
                        if (saved.unpaidAmount > 0.5) add("Piutang ${Formatters.formatRupiah(saved.unpaidAmount)}")
                    }.joinToString(" • ")
                    if (paySummary.isNotEmpty()) {
                        Text(
                            text = paySummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (saved.unpaidAmount > 0.5) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                    Button(
                        onClick = { showPrintSaleOptions = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sales_print_nota_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Print,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Print Nota Penjualan (RawBT / Sistem)", fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPrintSaleOptions = false
                        salesViewModel.dismissSavedDialog(resetAfter = true)
                    },
                    modifier = Modifier.testTag("sales_new_entry_button")
                ) {
                    Text("Input Penjualan Baru")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPrintSaleOptions = false
                        salesViewModel.dismissSavedDialog(resetAfter = true)
                        onNavigateBack()
                    }
                ) {
                    Text("Ke Dasbor")
                }
            }
        )

        if (showPrintSaleOptions) {
            PrintReceiptOptionsDialog(
                title = "Print Nota Penjualan",
                onExportToRawBtApp = {
                    ThermalReceiptPrinter.exportSaleImageToSystem(context, saved, businessProfile)
                },
                onPrintViaSystemService = {
                    ThermalReceiptPrinter.printSaleViaAndroidService(context, saved, businessProfile)
                },
                onDismiss = { showPrintSaleOptions = false }
            )
        }
    }
}

@Composable
private fun SalesSummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = TabularNumericStyle.copy(fontSize = 14.sp),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
