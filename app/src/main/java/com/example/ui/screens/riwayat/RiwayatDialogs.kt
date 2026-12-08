package com.example.ui.screens.riwayat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BusinessProfile
import com.example.data.model.DeductionType
import com.example.data.model.SyncedSale
import com.example.data.model.SyncedTransaction
import com.example.domain.Formatters
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.WhatsAppGreen

@Composable
fun TransactionDetailDialog(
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
                    text = "${tx.commodityName} • Nota ${tx.gridCapacity} • ${Formatters.formatDateTime(tx.transactionDateMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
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
                        RiwayatDetailRow("Berat Bruto", Formatters.formatKg(tx.grossWeightKg))
                        RiwayatDetailRow("Jumlah Karung", "${tx.sackCount} karung")
                        if (tx.autoSackDeductionKg > 0.0) {
                            RiwayatDetailRow(
                                "Pot. Karung (${Formatters.formatWeightPlain(tx.sackTarePerSackKg)} kg/krg)",
                                "- ${Formatters.formatKg(tx.autoSackDeductionKg)}"
                            )
                        }
                        val dedLabel = if (tx.resolvedDeductionType() == DeductionType.PERCENT) {
                            "Potongan (${Formatters.formatWeightPlain(tx.deductionValue)}%)"
                        } else {
                            "Potongan (Kg)"
                        }
                        RiwayatDetailRow(dedLabel, "- ${Formatters.formatKg(tx.deductionKg)}")
                        RiwayatDetailRow("Berat Netto", Formatters.formatKg(tx.netWeightKg), highlight = true)
                        RiwayatDetailRow("Harga / Kg", Formatters.formatRupiah(tx.pricePerKg))
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                        RiwayatDetailRow(
                            "TOTAL HARGA",
                            Formatters.formatRupiah(tx.totalPrice),
                            highlight = true,
                            valueColor = MaterialTheme.colorScheme.primary
                        )
                        if (tx.cashPaid > 0.0 || tx.bankPaid > 0.0 || tx.unpaidAmount > 0.0) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                            if (tx.cashPaid > 0.0) {
                                RiwayatDetailRow("Bayar Kas Tunai", Formatters.formatRupiah(tx.cashPaid))
                            }
                            if (tx.bankPaid > 0.0) {
                                RiwayatDetailRow("Bayar Kas Bank", Formatters.formatRupiah(tx.bankPaid))
                            }
                            if (tx.unpaidAmount > 0.0) {
                                RiwayatDetailRow(
                                    "Sisa Hutang",
                                    Formatters.formatRupiah(tx.unpaidAmount),
                                    highlight = true,
                                    valueColor = MaterialTheme.colorScheme.error
                                )
                            }
                        }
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
            TextButton(onClick = onDismiss) { Text("Tutup") }
        },
        dismissButton = {
            TextButton(
                onClick = onDeleteClick,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) { Text("Hapus") }
        }
    )
}

@Composable
fun SaleDetailDialog(
    item: SyncedSale,
    onDismiss: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val sale = item.sale

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = sale.buyerName,
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "${sale.commodityName} • ${Formatters.formatDateTime(sale.saleDateMillis)}",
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
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        RiwayatDetailRow("Jual Stok (FIFO)", Formatters.formatKg(sale.stockSoldKg))
                        RiwayatDetailRow("Berat Jual Asli", Formatters.formatKg(sale.actualSoldKg))
                        RiwayatDetailRow(
                            "Selisih Berat",
                            Formatters.formatSignedKg(sale.varianceKg),
                            highlight = true,
                            valueColor = when {
                                sale.varianceKg < -0.0001 -> MaterialTheme.colorScheme.error
                                sale.varianceKg > 0.0001 -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                        RiwayatDetailRow("Harga Jual / Kg", Formatters.formatRupiah(sale.sellPricePerKg))
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                        RiwayatDetailRow("Total Omzet", Formatters.formatRupiah(sale.totalRevenue), highlight = true)
                        RiwayatDetailRow("Total Modal FIFO", Formatters.formatRupiah(sale.fifoCostTotal))
                        RiwayatDetailRow(
                            "Keuntungan",
                            Formatters.formatRupiah(sale.profitAmount),
                            highlight = true,
                            valueColor = if (sale.profitAmount >= 0.0) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                        RiwayatDetailRow("Masuk Kas Tunai", Formatters.formatRupiah(sale.cashReceived))
                        RiwayatDetailRow("Masuk Kas Bank", Formatters.formatRupiah(sale.bankReceived))
                        if (sale.unpaidAmount > 0.0) {
                            RiwayatDetailRow(
                                "Sisa Piutang",
                                Formatters.formatRupiah(sale.unpaidAmount),
                                highlight = true,
                                valueColor = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }

                if (sale.fifoBreakdownSummary.isNotBlank()) {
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
                                text = "RINCIAN MODAL FIFO",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = sale.fifoBreakdownSummary,
                                style = TabularNumericStyle.copy(fontSize = 12.sp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        },
        dismissButton = {
            TextButton(
                onClick = onDeleteClick,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) { Text("Hapus") }
        }
    )
}

@Composable
private fun RiwayatDetailRow(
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
