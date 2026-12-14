package com.example.ui.screens.store

import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Palette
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BusinessProfile
import com.example.data.model.DeliveryNote
import com.example.data.model.ReceiptThemeMode
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.StoreStockAdjustment
import com.example.data.model.StoreStockAdjustmentType
import com.example.data.model.TeamOrder
import com.example.domain.DeliveryNoteDeductionHelper
import com.example.domain.Formatters
import com.example.ui.components.DocumentationPhotoPickerCard
import com.example.ui.components.FullScreenPhotoViewerDialog
import com.example.ui.components.StyledReceiptPreviewCard
import com.example.ui.theme.TabularNumericStyle
import com.example.util.ReceiptDocumentPayload
import com.example.util.ReceiptExporter

sealed class StoreInvoiceInspectTarget {
    data class Sale(val sale: StoreSale) : StoreInvoiceInspectTarget()
    data class Purchase(val purchase: StorePurchase) : StoreInvoiceInspectTarget()
    data class Adjustment(val adjustment: StoreStockAdjustment) : StoreInvoiceInspectTarget()
}

/**
 * Detailed Invoice / Voucher Inspector modal opened from Historical Stock Ledger rows,
 * POS History, or Purchasing History.
 */
@Composable
fun StoreInvoiceDetailDialog(
    target: StoreInvoiceInspectTarget,
    isStaffRole: Boolean,
    canAdminWrite: Boolean,
    profile: BusinessProfile = BusinessProfile(),
    deliveryNotes: List<DeliveryNote> = emptyList(),
    teamOrders: List<TeamOrder> = emptyList(),
    onDismiss: () -> Unit,
    onPrintSaleReceipt: (StoreSale) -> Unit = {},
    onOpenDeliveryNote: (StoreSale) -> Unit = {},
    onForwardSaleToStaff: ((StoreSale) -> Unit)? = null,
    onDeleteSale: (StoreSale) -> Unit = {},
    onDeletePurchase: (StorePurchase) -> Unit = {},
    onDeleteAdjustment: (StoreStockAdjustment) -> Unit = {},
    onUpdateSalePhoto: ((saleId: String, fileName: String) -> Unit)? = null,
    onReprintDeliveryNote: ((DeliveryNote) -> Unit)? = null,
    onDownloadDoPhoto: (suspend (fileName: String, driveFileId: String) -> Result<Boolean>)? = null,
    onRequireUpgrade: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var viewingDeliveryPhotoNote by remember { mutableStateOf<DeliveryNote?>(null) }
    var showStyledPreview by remember(target) { mutableStateOf(false) }

    val styledPayload = remember(target, profile, isStaffRole) {
        when (target) {
            is StoreInvoiceInspectTarget.Sale -> ReceiptDocumentPayload.fromStoreSale(target.sale, profile)
            is StoreInvoiceInspectTarget.Purchase -> ReceiptDocumentPayload.fromStorePurchase(target.purchase, profile)
            is StoreInvoiceInspectTarget.Adjustment -> ReceiptDocumentPayload.fromStoreStockAdjustment(
                adjustment = target.adjustment,
                profile = profile,
                hideFifoCost = isStaffRole
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = when (target) {
                        is StoreInvoiceInspectTarget.Sale -> "Detail Nota Penjualan"
                        is StoreInvoiceInspectTarget.Purchase -> "Detail Pembelian Stok"
                        is StoreInvoiceInspectTarget.Adjustment -> {
                            if (target.adjustment.resolvedType() == StoreStockAdjustmentType.MANUFACTURE) {
                                "Detail Manufaktur / Rubah Satuan"
                            } else {
                                "Detail Lapor Hilang / Rusak Stok"
                            }
                        }
                    },
                    fontWeight = FontWeight.Bold
                )
                val voucherSub = when (target) {
                    is StoreInvoiceInspectTarget.Sale -> "${target.sale.orderNumber} • ${Formatters.formatDateTime(target.sale.saleDateMillis)}"
                    is StoreInvoiceInspectTarget.Purchase -> "${target.purchase.voucherNumber.ifBlank { "BLI" }} • ${Formatters.formatDateTime(target.purchase.purchaseDateMillis)}"
                    is StoreInvoiceInspectTarget.Adjustment -> "${target.adjustment.voucherNumber.ifBlank { "ADJ" }} • ${Formatters.formatDateTime(target.adjustment.adjustmentDateMillis)}"
                }
                Text(
                    text = voucherSub,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !showStyledPreview,
                        onClick = { showStyledPreview = false },
                        label = { Text("Detail Data", fontSize = 12.sp) },
                        modifier = Modifier.testTag("store_detail_tab_data")
                    )
                    FilterChip(
                        selected = showStyledPreview,
                        onClick = { showStyledPreview = true },
                        leadingIcon = {
                            Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(15.dp))
                        },
                        label = { Text("Preview Desain Nota", fontSize = 12.sp) },
                        modifier = Modifier.testTag("store_detail_tab_preview")
                    )
                }

                if (showStyledPreview) {
                    StyledReceiptPreviewCard(
                        payload = styledPayload,
                        contentDescription = "Preview Desain Nota Mode Toko",
                        themeMode = ReceiptThemeMode.STORE
                    )
                    Button(
                        onClick = {
                            val res = when (target) {
                                is StoreInvoiceInspectTarget.Sale -> ReceiptExporter.shareStoreSalePngToWhatsApp(
                                    context = context,
                                    sale = target.sale,
                                    profile = profile
                                )
                                is StoreInvoiceInspectTarget.Purchase -> ReceiptExporter.shareStorePurchasePngToWhatsApp(
                                    context = context,
                                    purchase = target.purchase,
                                    profile = profile
                                )
                                is StoreInvoiceInspectTarget.Adjustment -> ReceiptExporter.shareStoreAdjustmentPngToWhatsApp(
                                    context = context,
                                    adjustment = target.adjustment,
                                    profile = profile,
                                    hideFifoCost = isStaffRole
                                )
                            }
                            res.onFailure { err ->
                                Toast.makeText(
                                    context,
                                    err.message ?: "Gagal membagikan gambar nota",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("store_detail_preview_share_png_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when (target) {
                                is StoreInvoiceInspectTarget.Sale -> "Kirim Gambar Nota Penjualan (WA)"
                                is StoreInvoiceInspectTarget.Purchase -> "Kirim Gambar Nota Pembelian (WA)"
                                is StoreInvoiceInspectTarget.Adjustment -> "Kirim Gambar Voucher Stok (WA)"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                    }
                } else when (target) {
                    is StoreInvoiceInspectTarget.Sale -> {
                        val s = target.sale
                        DetailKeyValRow("Pelanggan", s.customerName)
                        if (s.customerAddress.isNotBlank()) DetailKeyValRow("Alamat", s.customerAddress)
                        if (s.customerPhone.isNotBlank()) DetailKeyValRow("HP / WA", s.customerPhone)
                        DetailKeyValRow("Status", s.resolvedApprovalStatus().label)
                        if (s.createdByName.isNotBlank()) DetailKeyValRow("Kasir", s.createdByName)

                        HorizontalDivider()
                        Text("Rincian Barang (${s.items.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        s.items.forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.productName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            text = "${Formatters.formatWeightPlain(item.qty)} ${item.unit} × ${Formatters.formatRupiah(item.unitPrice)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = Formatters.formatRupiah(item.subtotal),
                                        style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        HorizontalDivider()
                        if (kotlin.math.abs(s.roundingAdjustment) >= 0.5) {
                            val rawSub = if (s.subtotalBeforeRounding > 0.5) s.subtotalBeforeRounding else (s.totalAmount - s.roundingAdjustment)
                            DetailKeyValRow("Subtotal Barang", Formatters.formatRupiah(rawSub))
                            DetailKeyValRow("Pembulatan", Formatters.formatSignedRupiah(s.roundingAdjustment))
                        }
                        DetailKeyValRow("Total Nota", Formatters.formatRupiah(s.totalAmount), boldValue = true)
                        if (s.paymentAllocations.isNotEmpty()) {
                            s.paymentAllocations.forEach { alloc ->
                                if (alloc.amount > 0.5) {
                                    val prefix = if (alloc.isBank) "Transfer" else "Tunai"
                                    DetailKeyValRow("$prefix (${alloc.accountName})", Formatters.formatRupiah(alloc.amount))
                                }
                            }
                        } else {
                            if (s.cashReceived > 0.5) DetailKeyValRow("Bayar Tunai (${s.cashAccountName.ifBlank { "Kas" }})", Formatters.formatRupiah(s.cashReceived))
                            if (s.bankReceived > 0.5) DetailKeyValRow("Transfer Bank (${s.bankAccountName.ifBlank { "Bank" }})", Formatters.formatRupiah(s.bankReceived))
                        }
                        if (s.cashTendered > 0.5) {
                            DetailKeyValRow("Uang Diterima (Tunai)", Formatters.formatRupiah(s.cashTendered))
                            DetailKeyValRow("Kembalian", Formatters.formatRupiah(s.cashChange), boldValue = true)
                        }
                        if (s.bankTransferDetail.isNotBlank()) DetailKeyValRow("Rincian Rekening", s.bankTransferDetail)
                        if (s.noteOffsets.isNotEmpty()) {
                            s.noteOffsets.forEach { off ->
                                DetailKeyValRow(
                                    label = "Potong Nota (${off.counterpartLabel.ifBlank { "Nota" }})",
                                    value = "-${Formatters.formatRupiah(off.amount)}",
                                    boldValue = true
                                )
                            }
                        }
                        if (s.settledAmount > 0.5) {
                            DetailKeyValRow("Bayar Susulan", Formatters.formatRupiah(s.settledAmount))
                        }
                        if (s.unpaidAmount > 0.5) DetailKeyValRow("Sisa Piutang", Formatters.formatRupiah(s.unpaidAmount), isError = true)
                        if (!isStaffRole && s.fifoCostTotal > 0.5) {
                            DetailKeyValRow("Modal Pokok FIFO", Formatters.formatRupiah(s.fifoCostTotal))
                        }
                        if (s.note.isNotBlank()) DetailKeyValRow("Catatan", s.note)

                        val dnSummary = remember(s, deliveryNotes, teamOrders) {
                            DeliveryNoteDeductionHelper.summarizeForSale(s, deliveryNotes, teamOrders)
                        }
                        if (s.deferredDelivery) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "MODE TUNDA ANTAR (D/O) • Penjualan telah dibukukan (FIFO), pengantaran dapat dilakukan bertahap/parsial lewat Nota Antaran D/O.",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        DetailKeyValRow(
                            label = if (s.deferredDelivery) "Antaran D/O" else "Surat Jalan",
                            value = dnSummary.deliveryStatusBadge
                        )
                        if (dnSummary.hasForwardedStaffOrders) {
                            DetailKeyValRow(
                                "Forward Karyawan",
                                "${dnSummary.matchingForwardedOrders.size} tugas (${Formatters.formatWeightPlain(dnSummary.totalForwardedItemQty)} unit diteruskan)"
                            )
                        }

                        if (s.deferredDelivery || s.hasDocumentationPhoto) {
                            var localSalePhoto by remember(s.id, s.documentationPhotoFileName) {
                                mutableStateOf(s.documentationPhotoFileName)
                            }
                            DocumentationPhotoPickerCard(
                                title = "Foto Dokumentasi Tunda Antar (D/O)",
                                subtitle = "1 foto utama bukti nota/titip barang",
                                photoFileName = localSalePhoto,
                                driveFileId = s.documentationPhotoDriveFileId,
                                filePrefix = "do_sale",
                                readOnly = onUpdateSalePhoto == null,
                                onPhotoSelected = { newName ->
                                    localSalePhoto = newName
                                    onUpdateSalePhoto?.invoke(s.id, newName)
                                },
                                onRemovePhoto = {
                                    localSalePhoto = ""
                                    onUpdateSalePhoto?.invoke(s.id, "")
                                },
                                onDownloadFromDrive = onDownloadDoPhoto,
                                testTagPrefix = "detail_sale_do_photo"
                            )
                        }

                        if (dnSummary.matchingDeliveryNotes.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = if (s.deferredDelivery) "Riwayat Nota Antaran D/O (${dnSummary.matchingDeliveryNotes.size})" else "Riwayat Surat Jalan (${dnSummary.matchingDeliveryNotes.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                dnSummary.matchingDeliveryNotes.forEach { dn ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 7.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = dn.deliveryNumber.ifBlank { "SJ" } + if (dn.deferredDeliveryOrder) " (D/O)" else "",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "${Formatters.formatDateTime(dn.deliveryDateMillis)} • ${dn.items.size} item",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                if (dn.hasDocumentationPhoto) {
                                                    TextButton(onClick = { viewingDeliveryPhotoNote = dn }) {
                                                        Text("Foto", fontSize = 11.sp)
                                                    }
                                                }
                                                if (onReprintDeliveryNote != null) {
                                                    TextButton(onClick = {
                                                        onDismiss()
                                                        onReprintDeliveryNote(dn)
                                                    }) {
                                                        Text("Cetak", fontSize = 11.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onPrintSaleReceipt(s)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Print Nota", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onOpenDeliveryNote(s)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(if (s.deferredDelivery) "Antar D/O" else "Surat Jalan", fontSize = 12.sp)
                            }
                        }

                        if (!isStaffRole && onForwardSaleToStaff != null) {
                            OutlinedButton(
                                onClick = {
                                    if (!canAdminWrite) {
                                        onRequireUpgrade("Meneruskan daftar barang ke karyawan memerlukan langganan aktif.")
                                    } else {
                                        onDismiss()
                                        onForwardSaleToStaff(s)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Forward ke Checklist Karyawan (Tanpa Harga)", fontSize = 12.sp)
                            }
                        }
                    }

                    is StoreInvoiceInspectTarget.Purchase -> {
                        val p = target.purchase
                        DetailKeyValRow("Supplier", p.supplierName)
                        HorizontalDivider()
                        Text("Barang Dibeli (${p.items.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        p.items.forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.productName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            text = "${Formatters.formatWeightPlain(item.qty)} ${item.unit} × ${Formatters.formatRupiah(item.buyPrice)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = Formatters.formatRupiah(item.subtotal),
                                        style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                        HorizontalDivider()
                        DetailKeyValRow("Total Pembelian", Formatters.formatRupiah(p.totalAmount), boldValue = true)
                        if (p.paymentAllocations.isNotEmpty()) {
                            p.paymentAllocations.forEach { alloc ->
                                if (alloc.amount > 0.5) {
                                    val prefix = if (alloc.isBank) "Transfer" else "Tunai"
                                    DetailKeyValRow("$prefix (${alloc.accountName})", Formatters.formatRupiah(alloc.amount))
                                }
                            }
                        } else {
                            if (p.cashPaid > 0.5) DetailKeyValRow("Bayar Tunai (${p.cashAccountName.ifBlank { "Kas" }})", Formatters.formatRupiah(p.cashPaid))
                            if (p.bankPaid > 0.5) DetailKeyValRow("Transfer Bank (${p.bankAccountName.ifBlank { "Bank" }})", Formatters.formatRupiah(p.bankPaid))
                        }
                        if (p.noteOffsets.isNotEmpty()) {
                            p.noteOffsets.forEach { off ->
                                DetailKeyValRow(
                                    label = "Potong Nota (${off.counterpartLabel.ifBlank { "Nota" }})",
                                    value = "-${Formatters.formatRupiah(off.amount)}",
                                    boldValue = true
                                )
                            }
                        }
                        if (p.settledAmount > 0.5) {
                            DetailKeyValRow("Bayar Susulan", Formatters.formatRupiah(p.settledAmount))
                        }
                        if (p.unpaidAmount > 0.5) DetailKeyValRow("Utang ke Supplier", Formatters.formatRupiah(p.unpaidAmount), isError = true)
                        if (p.note.isNotBlank()) DetailKeyValRow("Catatan / Faktur", p.note)

                        Button(
                            onClick = {
                                ReceiptExporter.shareStorePurchasePngToWhatsApp(
                                    context = context,
                                    purchase = p,
                                    profile = profile
                                ).onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        err.message ?: "Gagal membagikan gambar nota pembelian",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("store_purchase_share_png_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Kirim Gambar Nota Pembelian (WA)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    is StoreInvoiceInspectTarget.Adjustment -> {
                        val adj = target.adjustment
                        val isManufacture = adj.resolvedType() == StoreStockAdjustmentType.MANUFACTURE
                        DetailKeyValRow("Tipe", if (isManufacture) "Manufaktur / Rubah Satuan" else "Lapor Hilang / Rusak Stok")
                        DetailKeyValRow("Barang Sumber (Keluar)", "${adj.sourceProductName} (${Formatters.formatWeightPlain(adj.sourceQty)} ${adj.sourceUnit})")
                        if (!isStaffRole) {
                            DetailKeyValRow("Total Modal FIFO Keluar", Formatters.formatRupiah(adj.totalFifoCost), boldValue = true)
                        }
                        if (isManufacture) {
                            DetailKeyValRow("Barang Hasil (Masuk)", "${adj.targetProductName} (${Formatters.formatWeightPlain(adj.targetQty)} ${adj.targetUnit})")
                            if (!isStaffRole) {
                                DetailKeyValRow("Modal Baru / ${adj.targetUnit}", Formatters.formatRupiah(adj.targetDerivedUnitCost), boldValue = true)
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Otomatis masuk Beban Kerugian / Hilang Stok di Laporan Laba Rugi (non-kas, Neraca tetap seimbang).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        if (adj.reason.isNotBlank()) DetailKeyValRow("Keterangan", adj.reason)

                        Button(
                            onClick = {
                                ReceiptExporter.shareStoreAdjustmentPngToWhatsApp(
                                    context = context,
                                    adjustment = adj,
                                    profile = profile,
                                    hideFifoCost = isStaffRole
                                ).onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        err.message ?: "Gagal membagikan gambar voucher",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("store_adjustment_share_png_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Kirim Gambar Voucher (WA)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            if (!isStaffRole) {
                TextButton(
                    onClick = {
                        if (!canAdminWrite) {
                            onRequireUpgrade("Menghapus transaksi memerlukan langganan aktif.")
                        } else {
                            confirmDelete = true
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Hapus")
                }
            }
        }
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hapus Transaksi Ini?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Riwayat stok FIFO dan laporan keuangan akan otomatis menyesuaikan setelah transaksi dihapus.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDismiss()
                        when (target) {
                            is StoreInvoiceInspectTarget.Sale -> onDeleteSale(target.sale)
                            is StoreInvoiceInspectTarget.Purchase -> onDeletePurchase(target.purchase)
                            is StoreInvoiceInspectTarget.Adjustment -> onDeleteAdjustment(target.adjustment)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Ya, Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Batal") }
            }
        )
    }

    viewingDeliveryPhotoNote?.let { dn ->
        FullScreenPhotoViewerDialog(
            title = "Foto Bukti ${dn.deliveryNumber.ifBlank { "Nota Antaran D/O" }}",
            photoFileName = dn.documentationPhotoFileName,
            driveFileId = dn.documentationPhotoDriveFileId,
            onDownloadFromDrive = onDownloadDoPhoto,
            onDismiss = { viewingDeliveryPhotoNote = null }
        )
    }
}

@Composable
private fun DetailKeyValRow(
    label: String,
    value: String,
    boldValue: Boolean = false,
    isError: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = if (boldValue) {
                TabularNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold)
            } else {
                MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
            },
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.55f)
        )
    }
}
