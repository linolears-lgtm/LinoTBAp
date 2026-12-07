package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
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
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import com.example.data.model.DeductionType
import com.example.data.model.SyncedTransaction
import com.example.data.model.UiState
import com.example.data.model.WeighingTransaction
import com.example.domain.Formatters
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.WhatsAppGreen
import com.example.util.ReceiptExporter
import com.example.viewmodel.AppViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RiwayatScreen(
    appViewModel: AppViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val transactionsState by appViewModel.transactionsState.collectAsStateWithLifecycle()
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()

    var selectedDetail by remember { mutableStateOf<SyncedTransaction?>(null) }
    var pendingDelete by remember { mutableStateOf<WeighingTransaction?>(null) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Riwayat Transaksi",
                            style = MaterialTheme.typography.titleLarge
                        )
                        val count = (transactionsState as? UiState.Success)?.data?.size ?: 0
                        Text(
                            text = "$count nota tersimpan (terbaru di atas)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("riwayat_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali"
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
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (val state = transactionsState) {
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
                    if (state.data.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Belum Ada Riwayat Transaksi",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Nota timbang yang Anda simpan akan muncul otomatis di daftar ini.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 680.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(
                                items = state.data,
                                key = { item -> item.transaction.id.ifBlank { "${item.transaction.transactionDateMillis}_${item.transaction.sellerName}" } }
                            ) { syncedItem ->
                                TransactionHistoryCard(
                                    item = syncedItem,
                                    onClick = { selectedDetail = syncedItem },
                                    onDeleteClick = { pendingDelete = syncedItem.transaction }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Detail Modal Dialog
    val detailItem = selectedDetail
    if (detailItem != null) {
        TransactionDetailDialog(
            item = detailItem,
            profile = businessProfile,
            onDismiss = { selectedDetail = null },
            onSharePng = {
                ReceiptExporter.shareReceiptPngToWhatsApp(context, detailItem.transaction, businessProfile)
            },
            onShareText = {
                ReceiptExporter.shareTextToWhatsApp(context, detailItem.transaction, businessProfile)
            },
            onDeleteClick = {
                selectedDetail = null
                pendingDelete = detailItem.transaction
            }
        )
    }

    // Delete Confirmation Dialog
    val toDelete = pendingDelete
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Hapus Transaksi Permanen?") },
            text = {
                Text(
                    "Nota milik ${toDelete.sellerName} (${toDelete.commodityName}, ${Formatters.formatRupiah(toDelete.totalPrice)}) akan dihapus permanen dari perangkat dan cloud."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        appViewModel.deleteTransaction(toDelete.id)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_tx_button")
                ) {
                    Text("Hapus Permanen")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun TransactionHistoryCard(
    item: SyncedTransaction,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val tx = item.transaction
    val syncColor = if (item.pendingSync) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("history_item_card")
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
                Text(
                    text = Formatters.formatDateTime(tx.transactionDateMillis),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = syncColor.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (item.pendingSync) Icons.Filled.CloudSync else Icons.Filled.CloudDone,
                                contentDescription = if (item.pendingSync) "Antre Sinkron" else "Tersinkron",
                                tint = syncColor,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (item.pendingSync) "Antre Sinkron" else "Tersinkron",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = syncColor
                            )
                        }
                    }

                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("delete_history_item_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus Transaksi",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tx.sellerName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${tx.commodityName} • ${tx.weights.size} kotak • ${tx.sackCount} karung",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Text(
                    text = Formatters.formatRupiah(tx.totalPrice),
                    style = TabularNumericStyle.copy(fontSize = 16.sp),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Bruto: ${Formatters.formatKg(tx.grossWeightKg)}",
                    style = TabularNumericStyle.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Netto: ${Formatters.formatKg(tx.netWeightKg)}",
                    style = TabularNumericStyle.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "@ ${Formatters.formatRupiah(tx.pricePerKg)}",
                    style = TabularNumericStyle.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TransactionDetailDialog(
    item: SyncedTransaction,
    profile: BusinessProfile,
    onDismiss: () -> Unit,
    onSharePng: () -> Unit,
    onShareText: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val tx = item.transaction

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = tx.sellerName,
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "${tx.commodityName} • ${Formatters.formatDateTime(tx.transactionDateMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DetailRow("Berat Bruto", Formatters.formatKg(tx.grossWeightKg))
                        DetailRow("Jumlah Karung", "${tx.sackCount} karung")
                        val dedLabel = if (tx.resolvedDeductionType() == DeductionType.PERCENT) {
                            "Potongan (${Formatters.formatWeightPlain(tx.deductionValue)}%)"
                        } else {
                            "Potongan (Kg)"
                        }
                        DetailRow(dedLabel, "- ${Formatters.formatKg(tx.deductionKg)}")
                        DetailRow("Berat Netto", Formatters.formatKg(tx.netWeightKg), highlight = true)
                        DetailRow("Harga / Kg", Formatters.formatRupiah(tx.pricePerKg))
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                        DetailRow(
                            "TOTAL HARGA",
                            Formatters.formatRupiah(tx.totalPrice),
                            highlight = true,
                            valueColor = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Text(
                    text = "Rincian ${tx.weights.size} Kotak Timbangan:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val entries = tx.weights.indices.map { i ->
                    val cellNo = tx.weightCellIndices.getOrElse(i) { (i + 1).toLong() }
                    "#${cellNo}: ${Formatters.formatWeightPlain(tx.weights[i])} kg"
                }
                entries.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowItems.forEach { text ->
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = text,
                                    style = TabularNumericStyle.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
                                )
                            }
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                Button(
                    onClick = onSharePng,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WhatsAppGreen,
                        contentColor = Color(0xFF042612)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("detail_share_png_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Image,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Bagikan Gambar Nota ke WA", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onShareText,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("detail_share_text_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Kirim Ringkasan Teks ke WA")
                }

                if (profile.businessName.isNotBlank()) {
                    Text(
                        text = "Header struk: ${profile.businessName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDeleteClick,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Hapus")
            }
        }
    )
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
    highlight: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = if (highlight) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = TabularNumericStyle.copy(
                fontSize = if (highlight) 14.sp else 13.sp,
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium
            ),
            color = valueColor
        )
    }
}
