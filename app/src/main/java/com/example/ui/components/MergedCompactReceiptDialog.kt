package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BusinessProfile
import com.example.domain.Formatters
import com.example.domain.MergedWeighingReceiptData
import com.example.domain.ReceiptDataBuilder
import com.example.util.ReceiptDocumentPayload
import com.example.util.ReceiptExporter
import com.example.util.ThermalReceiptPrinter

/**
 * Receipt preview and print/share dialog for merged weighing receipts (Nota Gabungan)
 * matching regular Nota Timbang header (Business + Tanggal + Penjual) and footer
 * (Total Harga + Pembayaran + History Bayar + Saldo Nasabah), with numbered multi-line items
 * and right-aligned item subtotals.
 */
@Composable
fun MergedCompactReceiptDialog(
    merged: MergedWeighingReceiptData,
    profile: BusinessProfile,
    partyNetBalance: Double? = null,
    primaryCloseLabel: String = "Tutup",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val balanceFooter = ReceiptDataBuilder.buildPartyBalanceFooter(partyNetBalance)
    var showStyledPreview by remember { mutableStateOf(true) }
    val styledPayload = remember(merged, profile, partyNetBalance) {
        ReceiptDocumentPayload.fromMergedReceipt(
            merged = merged,
            profile = profile,
            partyNetBalance = partyNetBalance
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = merged.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${merged.sellerName} • ${merged.lines.size} item timbangan",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = showStyledPreview,
                        onClick = { showStyledPreview = true },
                        label = { Text("Desain Nota", fontSize = 12.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("merged_preview_mode_styled")
                    )
                    FilterChip(
                        selected = !showStyledPreview,
                        onClick = { showStyledPreview = false },
                        label = { Text("Thermal B&W", fontSize = 12.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("merged_preview_mode_thermal")
                    )
                }

                if (showStyledPreview) {
                    StyledReceiptPreviewCard(
                        payload = styledPayload,
                        contentDescription = "Preview Desain Nota Gabungan"
                    )
                } else {
                // High-contrast thermal paper preview card
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        // Business Header (matching Nota Timbang biasa)
                        Text(
                            text = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }.uppercase(),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.Black,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (profile.businessAddress.isNotBlank()) {
                            Text(
                                text = profile.businessAddress,
                                fontSize = 10.sp,
                                color = Color(0xFF334155),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (profile.businessPhone.isNotBlank()) {
                            Text(
                                text = "Telp/WA: ${profile.businessPhone}",
                                fontSize = 10.sp,
                                color = Color(0xFF334155),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Text(
                            text = merged.title.uppercase(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        HorizontalDivider(color = Color.Black.copy(alpha = 0.55f))

                        // Meta: Tanggal + Penjual ONLY
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Tanggal", fontSize = 10.5.sp, color = Color(0xFF334155))
                            Text(
                                text = Formatters.formatDateTime(merged.receiptDateMillis),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = Color.Black
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Penjual", fontSize = 10.5.sp, color = Color(0xFF334155))
                            Text(
                                text = merged.sellerName,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black
                            )
                        }
                        HorizontalDivider(color = Color.Black.copy(alpha = 0.35f))

                        // Middle: Numbered multi-line items with right-aligned subtotal
                        merged.lines.forEachIndexed { idx, line ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = line.titleLine,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.Black
                                )
                                line.detailLines.forEach { detail ->
                                    Text(
                                        text = detail,
                                        fontSize = 10.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color(0xFF1E293B),
                                        modifier = Modifier.padding(start = 10.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = line.netPriceLine,
                                        fontSize = 10.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color(0xFF111827),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = line.subtotalText,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.Black,
                                        textAlign = TextAlign.End
                                    )
                                }
                            }
                            if (idx < merged.lines.lastIndex) {
                                HorizontalDivider(color = Color.Black.copy(alpha = 0.14f))
                            }
                        }

                        // Footer starting at TOTAL HARGA + PEMBAYARAN + History Bayar
                        HorizontalDivider(color = Color.Black.copy(alpha = 0.65f))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, Color.Black),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "TOTAL HARGA",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.Black
                                )
                                Text(
                                    text = Formatters.formatRupiah(merged.grandTotal),
                                    fontSize = 13.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.Black
                                )
                            }
                        }

                        Text(
                            text = "PEMBAYARAN",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Status", fontSize = 10.5.sp, color = Color(0xFF334155))
                            Text(
                                text = merged.resolvePaymentStatusLabel(),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black
                            )
                        }

                        if (merged.paymentHistory.isNotEmpty()) {
                            Text(
                                text = "Riwayat Pembayaran:",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF334155)
                            )
                            merged.paymentHistory.forEach { item ->
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = Formatters.formatDateTime(item.dateMillis),
                                        fontSize = 9.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color(0xFF475569)
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = item.label,
                                            fontSize = 10.sp,
                                            color = Color.Black,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = Formatters.formatRupiah(item.amount),
                                            fontSize = 10.5.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.Black
                                        )
                                    }
                                    if (item.detail.isNotBlank()) {
                                        Text(
                                            text = "Transfer: ${item.detail}",
                                            fontSize = 9.5.sp,
                                            color = Color(0xFF475569)
                                        )
                                    }
                                }
                            }
                        } else {
                            if (merged.totalSettled > 0.5) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Potong Saldo", fontSize = 10.5.sp, color = Color(0xFF334155))
                                    Text(
                                        Formatters.formatRupiah(merged.totalSettled),
                                        fontSize = 10.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color.Black
                                    )
                                }
                            }
                            if (merged.totalCashPaid > 0.5) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Bayar Tunai", fontSize = 10.5.sp, color = Color(0xFF334155))
                                    Text(
                                        Formatters.formatRupiah(merged.totalCashPaid),
                                        fontSize = 10.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color.Black
                                    )
                                }
                            }
                            if (merged.totalBankPaid > 0.5) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Bayar Bank", fontSize = 10.5.sp, color = Color(0xFF334155))
                                    Text(
                                        Formatters.formatRupiah(merged.totalBankPaid),
                                        fontSize = 10.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color.Black
                                    )
                                }
                            }
                        }

                        if (merged.totalUnpaid > 0.5) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Sisa Belum Bayar", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                                Text(
                                    text = Formatters.formatRupiah(merged.totalUnpaid),
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.Black
                                )
                            }
                        }

                        if (balanceFooter != null) {
                            HorizontalDivider(color = Color.Black.copy(alpha = 0.25f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(balanceFooter.label, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                                Text(
                                    text = Formatters.formatRupiah(balanceFooter.amount),
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.Black
                                )
                            }
                        }

                        HorizontalDivider(color = Color.Black.copy(alpha = 0.45f))
                        Text(
                            text = "Terima kasih atas kerja samanya.",
                            fontSize = 10.sp,
                            color = Color(0xFF334155),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                }

                // Print & Share Actions
                Button(
                    onClick = {
                        ThermalReceiptPrinter.exportMergedCompactToSystem(
                            context = context,
                            merged = merged,
                            profile = profile,
                            partyNetBalance = partyNetBalance
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("merged_receipt_print_rawbt_btn")
                ) {
                    Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Print Thermal (RawBT / App Print)", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        ThermalReceiptPrinter.printMergedCompactViaAndroidService(
                            context = context,
                            merged = merged,
                            profile = profile,
                            partyNetBalance = partyNetBalance
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("merged_receipt_print_android_btn")
                ) {
                    Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Cetak via Layanan Print Android")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            ReceiptExporter.shareMergedCompactPngToWhatsApp(
                                context = context,
                                merged = merged,
                                profile = profile,
                                partyNetBalance = partyNetBalance
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("merged_receipt_share_png_btn")
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Gambar WA", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            ReceiptExporter.shareMergedCompactTextToWhatsApp(
                                context = context,
                                merged = merged,
                                profile = profile,
                                partyNetBalance = partyNetBalance
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("merged_receipt_share_text_btn")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Teks WA", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("merged_receipt_close_btn")
            ) {
                Text(primaryCloseLabel, fontWeight = FontWeight.Bold)
            }
        }
    )
}
