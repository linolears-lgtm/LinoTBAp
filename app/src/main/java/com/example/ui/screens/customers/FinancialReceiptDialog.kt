package com.example.ui.screens.customers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BusinessProfile
import com.example.data.model.DebtLedgerEntry
import com.example.domain.Formatters
import com.example.domain.LinkedNoteAllocationDetail
import com.example.domain.ReceiptDataBuilder
import com.example.ui.components.MutationDirectionBadge
import com.example.ui.components.StyledReceiptPreviewCard
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.WhatsAppGreen
import com.example.util.ReceiptDocumentPayload

@Composable
fun FinancialMutationReceiptDialog(
    entry: DebtLedgerEntry,
    profile: BusinessProfile,
    linkedNotes: List<LinkedNoteAllocationDetail>,
    partyNetBalance: Double?,
    onDismiss: () -> Unit,
    onPrintReceipt: () -> Unit,
    onSharePng: () -> Unit,
    onDeleteEntry: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    val isBayar = entry.resolvedEntryType().isBayar
    val hasLinked = linkedNotes.isNotEmpty()
    val balanceFooter = ReceiptDataBuilder.buildPartyBalanceFooter(partyNetBalance)

    val docTitle = when {
        hasLinked && isBayar -> "Bukti Pembayaran Nota"
        hasLinked && !isBayar -> "Bukti Penerimaan Nota"
        isBayar -> "Tanda Kirim / Bayar"
        else -> "Tanda Terima"
    }
    var showStyledPreview by remember { mutableStateOf(true) }
    val styledPayload = remember(entry, profile, linkedNotes, partyNetBalance) {
        ReceiptDocumentPayload.fromFinancialMutation(
            entry = entry,
            profile = profile,
            linkedNotes = linkedNotes,
            partyNetBalance = partyNetBalance
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.ReceiptLong,
                contentDescription = null,
                tint = cs.secondary,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = docTitle,
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "${entry.contactName} • ${Formatters.formatDateTime(entry.entryDateMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
                            .testTag("financial_preview_mode_styled")
                    )
                    FilterChip(
                        selected = !showStyledPreview,
                        onClick = { showStyledPreview = false },
                        label = { Text("Detail Mutasi", fontSize = 12.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("financial_preview_mode_detail")
                    )
                }

                if (showStyledPreview) {
                    StyledReceiptPreviewCard(
                        payload = styledPayload,
                        contentDescription = "Preview Desain $docTitle"
                    )
                } else {
                // Header & Nominal card
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = cs.surfaceContainer,
                    border = BorderStroke(1.dp, cs.outlineVariant),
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
                            MutationDirectionBadge(isBayar = isBayar)
                            Text(
                                text = entry.accountName.ifBlank { entry.resolvedPaymentMethod().label },
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        ReceiptMetaLine("Waktu", Formatters.formatDateTime(entry.entryDateMillis))
                        ReceiptMetaLine(if (isBayar) "Kepada" else "Dari", entry.contactName)
                        if (entry.bankTransferDetail.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = cs.tertiaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "KETERANGAN TRANSFER BANK",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = cs.onTertiaryContainer
                                    )
                                    Text(
                                        text = entry.bankTransferDetail,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = cs.onTertiaryContainer
                                    )
                                }
                            }
                        }
                        if (entry.note.isNotBlank()) {
                            ReceiptMetaLine("Catatan", entry.note)
                        }

                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isBayar) "NOMINAL BAYAR" else "NOMINAL TERIMA",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = cs.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.formatRupiah(entry.amount),
                                style = TabularNumericStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                                color = if (isBayar) cs.primary else cs.error
                            )
                        }
                    }
                }

                // Linked note miniature duplicate(s) OR remittance notice
                if (hasLinked) {
                    val datesJoined = linkedNotes.joinToString(", ") {
                        Formatters.formatDateShort(it.summary.dateMillis)
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = cs.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isBayar) {
                                "Pembayaran untuk nota tanggal $datesJoined"
                            } else {
                                "Penerimaan untuk nota tanggal $datesJoined"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = cs.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }

                    Text(
                        text = "DUPLIKASI RINGKAS NOTA TERTAUT (${linkedNotes.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )

                    linkedNotes.forEach { detail ->
                        val note = detail.summary
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = cs.surfaceContainerLow,
                            border = BorderStroke(1.dp, cs.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("linked_mini_note_${note.noteId}")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (note.isPurchase) "NOTA TIMBANG" else "NOTA PENJUALAN",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = cs.primary
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (note.isPaidOff) cs.primaryContainer else cs.errorContainer
                                    ) {
                                        Text(
                                            text = note.statusLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (note.isPaidOff) cs.onPrimaryContainer else cs.onErrorContainer,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                ReceiptMetaLine("Tanggal Nota", Formatters.formatDateTime(note.dateMillis))
                                ReceiptMetaLine("Barang", note.commodityName)
                                ReceiptMetaLine("Berat Netto", Formatters.formatKg(note.netWeightKg))
                                ReceiptMetaLine("Harga / Kg", Formatters.formatRupiah(note.pricePerKg))
                                ReceiptMetaLine("Total Nota", Formatters.formatRupiah(note.totalAmount), bold = true)
                                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                                ReceiptMetaLine(
                                    label = "Dialokasikan dari transaksi ini",
                                    value = Formatters.formatRupiah(detail.allocatedAmount),
                                    bold = true,
                                    valueColor = cs.primary
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = cs.surfaceContainerHigh,
                        border = BorderStroke(1.dp, cs.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isBayar) {
                                "Tanda Kirim / Bukti Pembayaran non-nota (panjar / kasbon / titipan). Tidak tertaut ke nota tertentu."
                            } else {
                                "Tanda Terima dana non-nota (titipan / pelunasan umum). Tidak tertaut ke nota tertentu."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // Current party balance footer
                if (balanceFooter != null) {
                    val bg = if (balanceFooter.isCustomerDebt) cs.errorContainer else cs.primaryContainer
                    val fg = if (balanceFooter.isCustomerDebt) cs.onErrorContainer else cs.onPrimaryContainer
                    val stroke = if (balanceFooter.isCustomerDebt) cs.error else cs.primary
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bg, RoundedCornerShape(10.dp))
                            .border(1.dp, stroke.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${balanceFooter.label} :",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = fg
                        )
                        Text(
                            text = Formatters.formatRupiah(balanceFooter.amount),
                            style = TabularNumericStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                            color = fg
                        )
                    }
                }
                }

                // Print / Share buttons
                Button(
                    onClick = onPrintReceipt,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.secondary,
                        contentColor = cs.onSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("financial_receipt_print_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Print,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Print Bukti (RawBT / Sistem)", fontWeight = FontWeight.Bold)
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
                        .testTag("financial_receipt_share_png_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Image,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Kirim Gambar Bukti ke WA", fontWeight = FontWeight.Bold)
                }

                if (profile.businessName.isNotBlank()) {
                    Text(
                        text = "Header bukti: ${profile.businessName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        },
        dismissButton = {
            if (onDeleteEntry != null) {
                TextButton(
                    onClick = onDeleteEntry,
                    colors = ButtonDefaults.textButtonColors(contentColor = cs.error)
                ) {
                    Text("Hapus")
                }
            }
        }
    )
}

@Composable
private fun ReceiptMetaLine(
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
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f)
        )
        Text(
            text = value,
            style = TabularNumericStyle.copy(
                fontSize = 12.sp,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
            ),
            color = valueColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
