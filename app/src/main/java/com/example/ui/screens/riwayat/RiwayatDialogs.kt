package com.example.ui.screens.riwayat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BusinessProfile
import com.example.data.model.DeductionType
import com.example.data.model.SyncedSale
import com.example.data.model.SyncedTransaction
import com.example.domain.CommodityRules
import com.example.domain.Formatters
import com.example.domain.ReceiptDataBuilder
import com.example.domain.ReceiptPaymentHistoryItem
import com.example.ui.components.StyledReceiptPreviewCard
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.WhatsAppGreen
import com.example.util.ReceiptDocumentPayload

@Composable
fun TransactionDetailDialog(
    item: SyncedTransaction,
    profile: BusinessProfile,
    onDismiss: () -> Unit,
    onPrintNota: () -> Unit = {},
    onSharePng: () -> Unit,
    onDeleteClick: () -> Unit = {},
    canDelete: Boolean = true,
    paymentHistory: List<ReceiptPaymentHistoryItem> = emptyList(),
    partyNetBalance: Double? = null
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
                TransactionDetailBody(
                    item = item,
                    profile = profile,
                    paymentHistory = paymentHistory,
                    partyNetBalance = partyNetBalance,
                    onPrintNota = onPrintNota,
                    onSharePng = onSharePng
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        },
        dismissButton = {
            if (canDelete) {
                TextButton(
                    onClick = onDeleteClick,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Hapus") }
            }
        }
    )
}

@Composable
fun TransactionDetailPane(
    item: SyncedTransaction,
    profile: BusinessProfile,
    onPrintNota: () -> Unit = {},
    onSharePng: () -> Unit,
    onDeleteClick: () -> Unit = {},
    canDelete: Boolean = true,
    paymentHistory: List<ReceiptPaymentHistoryItem> = emptyList(),
    partyNetBalance: Double? = null,
    modifier: Modifier = Modifier
) {
    val tx = item.transaction

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxSize()
            .testTag("transaction_detail_pane")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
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
                if (canDelete) {
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("detail_pane_delete_tx_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus Pembelian",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TransactionDetailBody(
                    item = item,
                    profile = profile,
                    paymentHistory = paymentHistory,
                    partyNetBalance = partyNetBalance,
                    onPrintNota = onPrintNota,
                    onSharePng = onSharePng
                )
            }
        }
    }
}

@Composable
private fun TransactionDetailBody(
    item: SyncedTransaction,
    profile: BusinessProfile,
    paymentHistory: List<ReceiptPaymentHistoryItem>,
    partyNetBalance: Double?,
    onPrintNota: () -> Unit,
    onSharePng: () -> Unit
) {
    val tx = item.transaction
    var showStyledPreview by remember(tx.id) { mutableStateOf(false) }
    val styledPayload = remember(tx, profile, paymentHistory, partyNetBalance) {
        ReceiptDocumentPayload.fromWeighingTransaction(
            transaction = tx,
            profile = profile,
            paymentHistory = paymentHistory,
            partyNetBalance = partyNetBalance
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = !showStyledPreview,
            onClick = { showStyledPreview = false },
            label = { Text("Ringkasan", fontSize = 12.sp) },
            modifier = Modifier
                .weight(1f)
                .testTag("tx_detail_mode_summary")
        )
        FilterChip(
            selected = showStyledPreview,
            onClick = { showStyledPreview = true },
            label = { Text("Preview Nota", fontSize = 12.sp) },
            modifier = Modifier
                .weight(1f)
                .testTag("tx_detail_mode_styled_preview")
        )
    }

    if (showStyledPreview) {
        StyledReceiptPreviewCard(
            payload = styledPayload,
            contentDescription = "Preview Desain Nota Timbang"
        )
    } else {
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
            val txRounding = CommodityRules.resolveRoundingBreakdown(
                rawSubtotal = tx.netWeightKg * tx.pricePerKg,
                finalTotal = tx.totalPrice
            )
            if (txRounding.hasRounding) {
                RiwayatDetailRow("Subtotal", Formatters.formatRupiah(txRounding.rawSubtotal))
                RiwayatDetailRow(
                    "Pembulatan",
                    Formatters.formatSignedRupiah(txRounding.roundingAdjustment),
                    valueColor = if (txRounding.roundingAdjustment < 0.0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.secondary
                    }
                )
            }
            RiwayatDetailRow(
                "TOTAL HARGA",
                Formatters.formatRupiah(tx.totalPrice),
                highlight = true,
                valueColor = MaterialTheme.colorScheme.primary
            )
            if (paymentHistory.isNotEmpty()) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                Text(
                    text = "RIWAYAT PEMBAYARAN NOTA",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                paymentHistory.forEach { ph ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ph.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = Formatters.formatDateTime(ph.dateMillis),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = Formatters.formatRupiah(ph.amount),
                                style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (ph.detail.isNotBlank()) {
                            Text(
                                text = ph.detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
                if (tx.unpaidAmount > 0.5) {
                    RiwayatDetailRow(
                        "Sisa Belum Bayar",
                        "−${Formatters.formatRupiah(tx.unpaidAmount)}",
                        highlight = true,
                        valueColor = MaterialTheme.colorScheme.error
                    )
                }
            } else if (tx.settledAmount > 0.5 || tx.cashPaid > 0.0 || tx.bankPaid > 0.0 || tx.unpaidAmount > 0.0) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                if (tx.settledAmount > 0.5) {
                    RiwayatDetailRow(
                        "Potong Saldo / Pelunasan",
                        Formatters.formatRupiah(tx.settledAmount),
                        valueColor = MaterialTheme.colorScheme.secondary
                    )
                }
                if (tx.cashPaid > 0.0) {
                    val cashLbl = if (tx.cashAccountName.isNotBlank()) "Tunai (${tx.cashAccountName})" else "Bayar Kas Tunai"
                    RiwayatDetailRow(cashLbl, Formatters.formatRupiah(tx.cashPaid))
                }
                if (tx.bankPaid > 0.0) {
                    val bankLbl = if (tx.bankAccountName.isNotBlank()) "Bank (${tx.bankAccountName})" else "Bayar Kas Bank"
                    RiwayatDetailRow(bankLbl, Formatters.formatRupiah(tx.bankPaid))
                    if (tx.bankTransferDetail.isNotBlank()) {
                        Text(
                            text = tx.bankTransferDetail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
                if (tx.unpaidAmount > 0.5) {
                    RiwayatDetailRow(
                        "Sisa Belum Bayar",
                        "−${Formatters.formatRupiah(tx.unpaidAmount)}",
                        highlight = true,
                        valueColor = MaterialTheme.colorScheme.error
                    )
                }
            }
            val balanceFooter = ReceiptDataBuilder.buildPartyBalanceFooter(partyNetBalance)
            if (balanceFooter != null) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                RiwayatDetailRow(
                    label = "${balanceFooter.label} (Total Nasabah)",
                    value = Formatters.formatRupiah(balanceFooter.amount),
                    highlight = true,
                    valueColor = if (balanceFooter.isCustomerDebt) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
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
    }

    Button(
        onClick = onPrintNota,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = MaterialTheme.colorScheme.onSecondary
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("detail_print_nota_button")
    ) {
        Icon(
            imageVector = Icons.Filled.Print,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Print Ulang Nota (RawBT / Sistem)", fontWeight = FontWeight.Bold)
    }

    Button(
        onClick = onSharePng,
        colors = ButtonDefaults.buttonColors(
            containerColor = WhatsAppGreen,
            contentColor = Color(0xFF042612)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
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

    if (profile.businessName.isNotBlank()) {
        Text(
            text = "Header struk: ${profile.businessName}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun SaleDetailDialog(
    item: SyncedSale,
    onDismiss: () -> Unit,
    onPrintNota: () -> Unit = {},
    onDeleteClick: () -> Unit,
    paymentHistory: List<ReceiptPaymentHistoryItem> = emptyList(),
    partyNetBalance: Double? = null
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
                SaleDetailBody(
                    item = item,
                    paymentHistory = paymentHistory,
                    partyNetBalance = partyNetBalance,
                    onPrintNota = onPrintNota
                )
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
fun SaleDetailPane(
    item: SyncedSale,
    onPrintNota: () -> Unit = {},
    onDeleteClick: () -> Unit,
    paymentHistory: List<ReceiptPaymentHistoryItem> = emptyList(),
    partyNetBalance: Double? = null,
    modifier: Modifier = Modifier
) {
    val sale = item.sale

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxSize()
            .testTag("sale_detail_pane")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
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
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("detail_pane_delete_sale_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Hapus Penjualan",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SaleDetailBody(
                    item = item,
                    paymentHistory = paymentHistory,
                    partyNetBalance = partyNetBalance,
                    onPrintNota = onPrintNota
                )
            }
        }
    }
}

@Composable
private fun SaleDetailBody(
    item: SyncedSale,
    paymentHistory: List<ReceiptPaymentHistoryItem>,
    partyNetBalance: Double?,
    onPrintNota: () -> Unit
) {
    val sale = item.sale

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            RiwayatDetailRow("Jual Stok", Formatters.formatKg(sale.stockSoldKg))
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
            val saleRounding = CommodityRules.resolveRoundingBreakdown(
                rawSubtotal = sale.actualSoldKg * sale.sellPricePerKg,
                finalTotal = sale.totalRevenue
            )
            if (saleRounding.hasRounding) {
                RiwayatDetailRow("Subtotal", Formatters.formatRupiah(saleRounding.rawSubtotal))
                RiwayatDetailRow(
                    "Pembulatan",
                    Formatters.formatSignedRupiah(saleRounding.roundingAdjustment),
                    valueColor = if (saleRounding.roundingAdjustment < 0.0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.secondary
                    }
                )
            }
            RiwayatDetailRow("Total Omzet", Formatters.formatRupiah(sale.totalRevenue), highlight = true)
            RiwayatDetailRow("Total Modal Pokok", Formatters.formatRupiah(sale.fifoCostTotal))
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
            if (paymentHistory.isNotEmpty()) {
                Text(
                    text = "RIWAYAT PEMBAYARAN NOTA",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                paymentHistory.forEach { ph ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ph.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = Formatters.formatDateTime(ph.dateMillis),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = Formatters.formatRupiah(ph.amount),
                                style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (ph.detail.isNotBlank()) {
                            Text(
                                text = ph.detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
                if (sale.unpaidAmount > 0.5) {
                    RiwayatDetailRow(
                        "Sisa Belum Bayar",
                        "+${Formatters.formatRupiah(sale.unpaidAmount)}",
                        highlight = true,
                        valueColor = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                if (sale.settledAmount > 0.5) {
                    RiwayatDetailRow(
                        "Potong Saldo / Pelunasan",
                        Formatters.formatRupiah(sale.settledAmount),
                        valueColor = MaterialTheme.colorScheme.secondary
                    )
                }
                val cashLbl = if (sale.cashAccountName.isNotBlank()) "Tunai (${sale.cashAccountName})" else "Masuk Kas Tunai"
                val bankLbl = if (sale.bankAccountName.isNotBlank()) "Bank (${sale.bankAccountName})" else "Masuk Kas Bank"
                RiwayatDetailRow(cashLbl, Formatters.formatRupiah(sale.cashReceived))
                RiwayatDetailRow(bankLbl, Formatters.formatRupiah(sale.bankReceived))
                if (sale.bankTransferDetail.isNotBlank()) {
                    Text(
                        text = sale.bankTransferDetail,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                if (sale.unpaidAmount > 0.5) {
                    RiwayatDetailRow(
                        "Sisa Belum Bayar",
                        "+${Formatters.formatRupiah(sale.unpaidAmount)}",
                        highlight = true,
                        valueColor = MaterialTheme.colorScheme.primary
                    )
                }
            }
            val saleBalanceFooter = ReceiptDataBuilder.buildPartyBalanceFooter(partyNetBalance)
            if (saleBalanceFooter != null) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                RiwayatDetailRow(
                    label = "${saleBalanceFooter.label} (Total Buyer)",
                    value = Formatters.formatRupiah(saleBalanceFooter.amount),
                    highlight = true,
                    valueColor = if (saleBalanceFooter.isCustomerDebt) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }
        }
    }

    if (sale.hasWeighingDetails) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "RINCIAN TIMBANGAN NOTA 300 (${sale.weights.size} KOTAK)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                RiwayatDetailRow("Berat Bruto", Formatters.formatKg(sale.grossWeightKg))
                RiwayatDetailRow("Jumlah Karung", "${sale.sackCount} karung")
                if (sale.autoSackDeductionKg > 0.0) {
                    val perSack = Formatters.formatWeightPlain(sale.sackTarePerSackKg)
                    RiwayatDetailRow(
                        "Pot. Karung ($perSack kg/krg)",
                        "-${Formatters.formatKg(sale.autoSackDeductionKg)}",
                        valueColor = MaterialTheme.colorScheme.error
                    )
                }
                if (sale.deductionKg > 0.0) {
                    val dedLabel = if (sale.resolvedDeductionType() == DeductionType.PERCENT) {
                        "Potongan (${Formatters.formatWeightPlain(sale.deductionValue)}%)"
                    } else {
                        "Potongan (${Formatters.formatWeightPlain(sale.deductionValue)} kg)"
                    }
                    RiwayatDetailRow(
                        dedLabel,
                        "-${Formatters.formatKg(sale.deductionKg)}",
                        valueColor = MaterialTheme.colorScheme.error
                    )
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )

                sale.weights.chunked(3).forEachIndexed { rowIdx, rowWeights ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowWeights.forEachIndexed { colIdx, w ->
                            val globalIdx = rowIdx * 3 + colIdx
                            val boxNo = sale.weightCellIndices.getOrElse(globalIdx) { (globalIdx + 1).toLong() }
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "#$boxNo",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = Formatters.formatWeightPlain(w),
                                        style = TabularNumericStyle.copy(fontSize = 12.sp),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                        repeat(3 - rowWeights.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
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
                    text = "RINCIAN MODAL STOK",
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

    Button(
        onClick = onPrintNota,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = MaterialTheme.colorScheme.onSecondary
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("sale_detail_print_nota_button")
    ) {
        Icon(
            imageVector = Icons.Filled.Print,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Print Ulang Nota Penjualan", fontWeight = FontWeight.Bold)
    }
}

@Composable
fun EmptyDetailPanePlaceholder(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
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
