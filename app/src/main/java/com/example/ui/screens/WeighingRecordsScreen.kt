package com.example.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.BusinessProfile
import com.example.data.model.SyncedWeighingRecord
import com.example.data.model.UiState
import com.example.data.model.WeighingRecord
import com.example.domain.Formatters
import com.example.ui.components.bringIntoViewOnFocusWithMargin
import com.example.ui.components.scaffoldImeContentPadding
import com.example.ui.components.screenScaffoldInsets
import com.example.ui.screens.riwayat.EmptyDetailPanePlaceholder
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.WhatsAppGreen
import com.example.viewmodel.AppViewModel
import java.util.Calendar

private enum class WeighingRecordFilter(val label: String) {
    ALL("Semua"),
    TODAY("Hari Ini"),
    LAST_7("7 Hari"),
    LAST_30("30 Hari"),
    NOTA_30("Nota 30"),
    NOTA_300("Nota 300")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeighingRecordsScreen(
    appViewModel: AppViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val adaptive = LocalAdaptiveLayout.current
    val recordsState by appViewModel.weighingRecordsState.collectAsStateWithLifecycle()
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()
    val statusBanner by appViewModel.statusBanner.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(WeighingRecordFilter.ALL) }
    var selectedRecordId by remember { mutableStateOf<String?>(null) }
    var dialogRecord by remember { mutableStateOf<SyncedWeighingRecord?>(null) }
    var pendingDeleteRecord by remember { mutableStateOf<WeighingRecord?>(null) }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            appViewModel.clearStatusBanner()
        }
    }

    val allRecords = (recordsState as? UiState.Success)?.data.orEmpty()
    val nowMillis = remember(allRecords.size) { System.currentTimeMillis() }
    val startOfTodayMillis = remember(nowMillis) {
        Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val filteredRecords = remember(allRecords, searchQuery, activeFilter, startOfTodayMillis, nowMillis) {
        val q = searchQuery.trim().lowercase()
        allRecords.filter { synced ->
            val rec = synced.record
            val matchesFilter = when (activeFilter) {
                WeighingRecordFilter.ALL -> true
                WeighingRecordFilter.TODAY -> rec.recordDateMillis >= startOfTodayMillis
                WeighingRecordFilter.LAST_7 -> rec.recordDateMillis >= nowMillis - 7L * 86_400_000L
                WeighingRecordFilter.LAST_30 -> rec.recordDateMillis >= nowMillis - 30L * 86_400_000L
                WeighingRecordFilter.NOTA_30 -> rec.gridCapacity <= 30L
                WeighingRecordFilter.NOTA_300 -> rec.gridCapacity > 30L
            }
            val matchesQuery = q.isEmpty() ||
                rec.partyName.lowercase().contains(q) ||
                rec.commodityName.lowercase().contains(q) ||
                rec.note.lowercase().contains(q) ||
                rec.sourceDeviceName.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    val totalNetKg = remember(filteredRecords) { filteredRecords.sumOf { it.record.netWeightKg } }
    val totalSacks = remember(filteredRecords) { filteredRecords.sumOf { it.record.sackCount } }

    Scaffold(
        contentWindowInsets = screenScaffoldInsets(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Riwayat Timbang",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Arsip penimbangan non-buku besar • Tanpa harga/keuangan",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    if (!adaptive.isNavigationRailVisible) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("weighing_records_back_button")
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
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .scaffoldImeContentPadding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari nama penyetor, barang, atau catatan...") },
                    leadingIcon = { Icon(imageVector = Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewOnFocusWithMargin()
                        .testTag("weighing_records_search_input")
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(WeighingRecordFilter.entries) { filter ->
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            label = { Text(filter.label, fontSize = 12.sp) },
                            modifier = Modifier.testTag("weighing_records_filter_${filter.name.lowercase()}")
                        )
                    }
                }

                // Price-Free KPI Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WeighingKpiChip(
                        label = "TOTAL NOTA",
                        value = "${filteredRecords.size}",
                        accent = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                    WeighingKpiChip(
                        label = "TOTAL KARUNG",
                        value = "$totalSacks krg",
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    WeighingKpiChip(
                        label = "TOTAL NETTO",
                        value = Formatters.formatKg(totalNetKg),
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1.3f)
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                when (val state = recordsState) {
                    UiState.Loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    is UiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    is UiState.Success -> {
                        if (filteredRecords.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Scale,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = if (allRecords.isEmpty()) "Belum Ada Riwayat Timbang" else "Tidak Ada Hasil",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Simpan hasil Nota 30, Nota 300, atau draf karyawan dengan tombol \"Simpan ke Riwayat Timbang (Tanpa Buku Besar)\" untuk mencatat berat tanpa memengaruhi keuangan.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else if (adaptive.useListDetail) {
                            val activeItem = filteredRecords.firstOrNull { it.record.id == selectedRecordId }
                                ?: filteredRecords.firstOrNull()
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = adaptive.maxContentWidth)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(0.45f)
                                        .fillMaxHeight(),
                                    contentPadding = PaddingValues(bottom = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(filteredRecords, key = { it.record.id.ifBlank { "${it.record.recordDateMillis}" } }) { item ->
                                        WeighingRecordListCard(
                                            item = item,
                                            isSelected = item.record.id == activeItem?.record?.id,
                                            onClick = { selectedRecordId = item.record.id }
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(0.55f)
                                        .fillMaxHeight()
                                ) {
                                    if (activeItem != null) {
                                        Surface(
                                            shape = MaterialTheme.shapes.large,
                                            color = MaterialTheme.colorScheme.surfaceContainer,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(16.dp)
                                                    .verticalScroll(rememberScrollState()),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                WeighingRecordDetailContent(
                                                    record = activeItem.record,
                                                    profile = businessProfile,
                                                    onShareSlip = { shareWeighingRecordText(context, activeItem.record, businessProfile) },
                                                    onDelete = { pendingDeleteRecord = activeItem.record }
                                                )
                                            }
                                        }
                                    } else {
                                        EmptyDetailPanePlaceholder(
                                            title = "Pilih Catatan Timbang",
                                            subtitle = "Ketuk salah satu catatan di sebelah kiri untuk melihat rincian berat."
                                        )
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = adaptive.maxContentWidth),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(filteredRecords, key = { it.record.id.ifBlank { "${it.record.recordDateMillis}" } }) { item ->
                                    WeighingRecordListCard(
                                        item = item,
                                        isSelected = false,
                                        onClick = { dialogRecord = item }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val openDialog = dialogRecord
    if (openDialog != null && !adaptive.useListDetail) {
        AlertDialog(
            onDismissRequest = { dialogRecord = null },
            title = {
                Column {
                    Text(
                        text = openDialog.record.partyName.ifBlank { "Tanpa Nama" },
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${openDialog.record.commodityName} • Nota ${openDialog.record.gridCapacity}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WeighingRecordDetailContent(
                        record = openDialog.record,
                        profile = businessProfile,
                        onShareSlip = { shareWeighingRecordText(context, openDialog.record, businessProfile) },
                        onDelete = {
                            dialogRecord = null
                            pendingDeleteRecord = openDialog.record
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { dialogRecord = null }) {
                    Text("Tutup")
                }
            }
        )
    }

    val deleteTarget = pendingDeleteRecord
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteRecord = null },
            title = { Text("Hapus Riwayat Timbang?") },
            text = {
                Text(
                    "Catatan timbang \"${deleteTarget.partyName}\" (${deleteTarget.commodityName}, Netto ${Formatters.formatKg(deleteTarget.netWeightKg)}) akan dihapus permanen."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        appViewModel.deleteWeighingRecord(deleteTarget.id)
                        pendingDeleteRecord = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_weighing_record_button")
                ) {
                    Text("Ya, Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteRecord = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun WeighingKpiChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = accent.copy(alpha = 0.12f),
        modifier = modifier.border(1.dp, accent.copy(alpha = 0.35f), MaterialTheme.shapes.medium)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = TabularNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun WeighingRecordListCard(
    item: SyncedWeighingRecord,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val rec = item.record
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .border(if (isSelected) 1.5.dp else 1.dp, borderColor, MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("weighing_record_card_${rec.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = if (rec.gridCapacity <= 30L) "NOTA 30" else "NOTA 300",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = Formatters.formatDateTime(rec.recordDateMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (item.pendingSync) Icons.Filled.CloudSync else Icons.Filled.CloudDone,
                    contentDescription = if (item.pendingSync) "Menunggu sinkron" else "Tersinkron",
                    tint = if (item.pendingSync) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rec.partyName.ifBlank { "Penyetor Tanpa Nama" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${rec.commodityName} • ${rec.sackCount} krg • ${rec.weights.size} kotak",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Formatters.formatKg(rec.netWeightKg),
                        style = TabularNumericStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Bruto ${Formatters.formatKg(rec.grossWeightKg)}",
                        style = TabularNumericStyle.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (rec.note.isNotBlank()) {
                Text(
                    text = "Catatan: ${rec.note}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun WeighingRecordDetailContent(
    record: WeighingRecord,
    profile: BusinessProfile,
    onShareSlip: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "${profile.businessName.ifBlank { "Gudang" }} • RIWAYAT TIMBANG (NON-BUKU BESAR)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${record.partyName.ifBlank { "Penyetor" }} — ${record.commodityName}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = Formatters.formatDateTime(record.recordDateMillis),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (record.sourceDeviceName.isNotBlank()) {
                Text(
                    text = "Sumber: ${record.sourceDeviceName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (record.note.isNotBlank()) {
                Text(
                    text = "Catatan: ${record.note}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RecordMetricRow("Jumlah Kotak", "${record.weights.size} kotak")
            RecordMetricRow("Jumlah Karung", "${record.sackCount} karung")
            RecordMetricRow("Berat Bruto", Formatters.formatKg(record.grossWeightKg), bold = true)
            if (record.autoSackDeductionKg > 0.0) {
                RecordMetricRow(
                    "Pot. Karung (${Formatters.formatWeightPlain(record.sackTarePerSackKg)} kg/krg)",
                    "- ${Formatters.formatKg(record.autoSackDeductionKg)}",
                    valueColor = MaterialTheme.colorScheme.error
                )
            }
            if (record.moistureDeductionKg > 0.0) {
                RecordMetricRow(
                    "Pot. Kadar Air",
                    "- ${Formatters.formatKg(record.moistureDeductionKg)}",
                    valueColor = MaterialTheme.colorScheme.error
                )
            }
            if (record.dirtDeductionKg > 0.0) {
                RecordMetricRow(
                    "Pot. Kotoran",
                    "- ${Formatters.formatKg(record.dirtDeductionKg)}",
                    valueColor = MaterialTheme.colorScheme.error
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            RecordMetricRow(
                label = "BERAT NETTO",
                value = Formatters.formatKg(record.netWeightKg),
                bold = true,
                valueColor = MaterialTheme.colorScheme.primary
            )
        }
    }

    Text(
        text = "RINCIAN KOTAK TIMBANGAN (${record.weights.size})",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val entries = record.weights.indices.map { idx ->
            val boxNo = record.weightCellIndices.getOrElse(idx) { (idx + 1).toLong() }
            "#${boxNo}: ${Formatters.formatWeightPlain(record.weights[idx])}"
        }
        entries.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                row.forEach { text ->
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = text,
                            style = TabularNumericStyle.copy(fontSize = 11.sp),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            maxLines = 1
                        )
                    }
                }
                repeat(3 - row.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    Button(
        onClick = onShareSlip,
        colors = ButtonDefaults.buttonColors(
            containerColor = WhatsAppGreen,
            contentColor = Color(0xFF042612)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("weighing_record_share_button")
    ) {
        Icon(imageVector = Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Bagikan Slip Timbang (Tanpa Harga)", fontWeight = FontWeight.Bold)
    }

    OutlinedButton(
        onClick = onDelete,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("weighing_record_delete_button")
    ) {
        Icon(imageVector = Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Hapus Catatan")
    }
}

@Composable
private fun RecordMetricRow(
    label: String,
    value: String,
    bold: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = TabularNumericStyle.copy(
                fontSize = if (bold) 14.sp else 13.sp,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold
            ),
            color = valueColor
        )
    }
}

fun buildWeighingRecordSlipText(record: WeighingRecord, profile: BusinessProfile): String = buildString {
    appendLine("SLIP TIMBANG GUDANG (TANPA HARGA)")
    appendLine(profile.businessName.ifBlank { "Nota Timbang" })
    appendLine("--------------------------------")
    appendLine("Tanggal  : ${Formatters.formatDateTime(record.recordDateMillis)}")
    appendLine("Penyetor : ${record.partyName.ifBlank { "-" }}")
    appendLine("Barang   : ${record.commodityName}")
    appendLine("Kotak    : ${record.weights.size} kotak • ${record.sackCount} karung")
    appendLine("Bruto    : ${Formatters.formatKg(record.grossWeightKg)}")
    if (record.autoSackDeductionKg > 0.0) {
        appendLine("Pot. Krg : -${Formatters.formatKg(record.autoSackDeductionKg)}")
    }
    if (record.moistureDeductionKg > 0.0) {
        appendLine("Pot. Air : -${Formatters.formatKg(record.moistureDeductionKg)}")
    }
    if (record.dirtDeductionKg > 0.0) {
        appendLine("Pot. Ktr : -${Formatters.formatKg(record.dirtDeductionKg)}")
    }
    appendLine("NETTO    : ${Formatters.formatKg(record.netWeightKg)}")
    if (record.note.isNotBlank()) {
        appendLine("Catatan  : ${record.note}")
    }
    if (record.weights.isNotEmpty()) {
        appendLine("--------------------------------")
        val listText = record.weights.indices.joinToString(", ") { i ->
            val no = record.weightCellIndices.getOrElse(i) { (i + 1).toLong() }
            "#$no:${Formatters.formatWeightPlain(record.weights[i])}"
        }
        appendLine("Rincian: $listText")
    }
}

fun shareWeighingRecordText(context: Context, record: WeighingRecord, profile: BusinessProfile) {
    val text = buildWeighingRecordSlipText(record, profile)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Slip Timbang ${record.commodityName} - ${record.partyName}")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Bagikan Slip Timbang"))
}
