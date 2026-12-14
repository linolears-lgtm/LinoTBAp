package com.example.ui.screens.store

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ReceiptActiveThemeHolder
import com.example.data.model.BusinessProfile
import com.example.data.model.CustomerContact
import com.example.data.model.CustomerExtraAddress
import com.example.util.ReceiptCanvasRenderer
import com.example.util.ReceiptDocumentPayload
import com.example.data.model.DeliveryNote
import com.example.data.model.DeliveryNoteItem
import com.example.data.model.IntercomTargetOption
import com.example.data.model.StoreSale
import com.example.data.model.TeamOrder
import com.example.data.model.TeamOrderItem
import com.example.domain.DeliveryNoteDeductionHelper
import com.example.domain.Formatters
import com.example.ui.components.DocumentationPhotoPickerCard
import com.example.ui.components.FullScreenPhotoViewerDialog
import com.example.util.StorePrintStyle
import com.example.util.StoreThermalPrinter
import com.example.util.ThermalPaperWidth
import java.util.UUID

/**
 * Dialog for forwarding selected items from a Mode Toko Sales Invoice to Staff Checklists
 * (STRICTLY price-free!). Forwarded items are immediately deducted from remaining Surat Jalan
 * quantities and surfaced as a reminder whenever a Delivery Note is created or printed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForwardSaleToStaffDialog(
    sale: StoreSale,
    staffTargets: List<IntercomTargetOption>,
    existingDeliveryNotes: List<DeliveryNote> = emptyList(),
    existingForwardedOrders: List<TeamOrder> = emptyList(),
    onDismiss: () -> Unit,
    onConfirmForward: (items: List<TeamOrderItem>, targetMemberIds: List<String>, note: String) -> Unit
) {
    val summary = remember(sale, existingDeliveryNotes, existingForwardedOrders) {
        DeliveryNoteDeductionHelper.summarizeForSale(sale, existingDeliveryNotes, existingForwardedOrders)
    }

    val selectedFlags = remember(sale.id) {
        mutableStateMapOf<Int, Boolean>().apply {
            summary.itemBreakdowns.forEachIndexed { idx, b ->
                put(idx, b.remainingForDeliveryQty > 0.0001)
            }
        }
    }
    val qtyInputs = remember(sale.id) {
        mutableStateMapOf<Int, String>().apply {
            summary.itemBreakdowns.forEachIndexed { idx, b ->
                val defaultQty = if (b.remainingForDeliveryQty > 0.0001) b.remainingForDeliveryQty else b.orderedQty
                put(idx, Formatters.formatInputDecimal(defaultQty))
            }
        }
    }
    var selectedTargetIds by remember { mutableStateOf(emptySet<String>()) } // empty = ALL
    var noteText by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 720.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Forward ke Karyawan",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Forward ke Checklist Karyawan",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${sale.orderNumber} • ${sale.customerName} (Tanpa Harga)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Daftar barang dikirim tanpa nominal harga ke HP Karyawan. Jumlah yang di-forward otomatis dipotong dari sisa Surat Jalan & diingatkan saat cetak Surat Jalan.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Text(
                    text = "1. Tujuan Karyawan",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedTargetIds.isEmpty(),
                        onClick = { selectedTargetIds = emptySet() },
                        label = { Text("Semua Karyawan") },
                        modifier = Modifier.testTag("forward_target_all_chip")
                    )
                    staffTargets.forEach { target ->
                        val isSelected = target.id in selectedTargetIds
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedTargetIds = if (isSelected) {
                                    selectedTargetIds - target.id
                                } else {
                                    selectedTargetIds + target.id
                                }
                            },
                            label = { Text(target.label) }
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    text = "2. Pilih Barang & Jumlah untuk Disiapkan (Tanpa Harga)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                summary.itemBreakdowns.forEachIndexed { idx, b ->
                    val checked = selectedFlags[idx] == true
                    val qtyText = qtyInputs[idx].orEmpty()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { selectedFlags[idx] = it },
                            modifier = Modifier.testTag("forward_item_checkbox_$idx")
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = b.productName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            val detailParts = buildList {
                                add("Nota: ${Formatters.formatWeightPlain(b.orderedQty)} ${b.unit}")
                                if (b.alreadyDeliveredQty > 0.0001) {
                                    add("SJ: ${Formatters.formatWeightPlain(b.alreadyDeliveredQty)}")
                                }
                                if (b.forwardedToStaffQty > 0.0001) {
                                    add("Sudah Forward: ${Formatters.formatWeightPlain(b.forwardedToStaffQty)}")
                                }
                            }
                            Text(
                                text = detailParts.joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyInputs[idx] = it },
                            enabled = checked,
                            singleLine = true,
                            label = { Text(b.unit, fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .width(92.dp)
                                .testTag("forward_item_qty_$idx")
                        )
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Instruksi untuk Karyawan (Opsional)") },
                    placeholder = { Text("Mis. Siapkan di pintu gudang depan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                errorMessage?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) { Text("Batal") }
                    Button(
                        onClick = {
                            val chosen = mutableListOf<TeamOrderItem>()
                            summary.itemBreakdowns.forEachIndexed { idx, b ->
                                if (selectedFlags[idx] == true) {
                                    val qty = qtyInputs[idx]?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
                                    if (qty <= 0.0) {
                                        errorMessage = "Jumlah '${b.productName}' harus lebih dari 0."
                                        return@Button
                                    }
                                    if (qty > b.orderedQty + 0.0001) {
                                        errorMessage = "Jumlah '${b.productName}' melebihi jumlah di nota."
                                        return@Button
                                    }
                                    val qtyLabel = "${Formatters.formatWeightPlain(qty)} ${b.unit}".trim()
                                    chosen += TeamOrderItem(
                                        id = "fwd_${UUID.randomUUID().toString().take(8)}",
                                        name = b.productName,
                                        qtyText = qtyLabel,
                                        productId = b.productId,
                                        qtyNumeric = qty,
                                        unit = b.unit
                                    )
                                }
                            }
                            if (chosen.isEmpty()) {
                                errorMessage = "Centang minimal 1 barang untuk diteruskan ke karyawan."
                                return@Button
                            }
                            errorMessage = null
                            val targets = if (selectedTargetIds.isEmpty()) listOf("ALL") else selectedTargetIds.toList()
                            onConfirmForward(chosen, targets, noteText.trim())
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("forward_confirm_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Kirim ke Karyawan")
                    }
                }
            }
        }
    }
}

/**
 * Dialog for creating a Full or Partial Delivery Note (Surat Jalan) with ZERO prices,
 * immediate deduction of Staff-forwarded items & prior Surat Jalan,
 * existing Surat Jalan print-count status & instant reprint, and pre-print Staff reminder.
 */
@Composable
fun PartialDeliveryDialog(
    sale: StoreSale,
    customerContact: CustomerContact?,
    createdByName: String,
    existingDeliveryNotes: List<DeliveryNote> = emptyList(),
    forwardedOrders: List<TeamOrder> = emptyList(),
    onReprintExistingDeliveryNote: (DeliveryNote) -> Unit = {},
    onDownloadDoPhoto: (suspend (fileName: String, driveFileId: String) -> Result<Boolean>)? = null,
    onDismiss: () -> Unit,
    onSaveExtraAddress: (CustomerContact, CustomerExtraAddress) -> Unit,
    onConfirmDeliveryNote: (DeliveryNote) -> Unit
) {
    val deliverySummary = remember(sale, existingDeliveryNotes, forwardedOrders) {
        DeliveryNoteDeductionHelper.summarizeForSale(sale, existingDeliveryNotes, forwardedOrders)
    }

    val selectedFlags = remember(sale.id, deliverySummary) {
        mutableStateMapOf<Int, Boolean>().apply {
            deliverySummary.itemBreakdowns.forEachIndexed { idx, b ->
                put(idx, b.remainingForDeliveryQty > 0.0001)
            }
        }
    }
    val qtyInputs = remember(sale.id, deliverySummary) {
        mutableStateMapOf<Int, String>().apply {
            deliverySummary.itemBreakdowns.forEachIndexed { idx, b ->
                val initial = b.remainingForDeliveryQty
                put(idx, if (initial > 0.0001) Formatters.formatInputDecimal(initial) else "0")
            }
        }
    }

    val savedExtraAddresses = remember(customerContact) {
        customerContact?.parsedExtraAddresses().orEmpty()
    }
    val primaryAddress = customerContact?.address?.ifBlank { sale.customerAddress } ?: sale.customerAddress
    val primaryPhone = customerContact?.phone?.ifBlank { sale.customerPhone } ?: sale.customerPhone

    // 0 = primary address, 1..N = saved extra addresses, -1 = new custom address
    var selectedAddrOption by remember { mutableStateOf(if (primaryAddress.isNotBlank()) 0 else -1) }
    var customLabel by remember { mutableStateOf("") }
    var customRecipient by remember { mutableStateOf(sale.customerName) }
    var customAddress by remember { mutableStateOf("") }
    var customPhone by remember { mutableStateOf(primaryPhone) }
    var saveToProfile by remember { mutableStateOf(customerContact != null && customerContact.id.isNotBlank()) }
    var deliveryNoteText by remember { mutableStateOf("") }
    var deliveryPhotoFileName by remember { mutableStateOf("") }
    var viewingPhotoNote by remember { mutableStateOf<DeliveryNote?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pendingNoteForForwardConfirm by remember { mutableStateOf<DeliveryNote?>(null) }

    val isDoSale = sale.deferredDelivery
    val docTitleLabel = if (isDoSale) "Nota Antaran D/O" else "Surat Jalan"
    val forwardReminderText = remember(deliverySummary) { deliverySummary.buildForwardReminderText() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 760.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.LocalShipping,
                            contentDescription = "Surat Jalan",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "$docTitleLabel (Tanpa Harga)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Order ${sale.orderNumber} • ${sale.customerName}" + if (isDoSale) " • Tunda Antar" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                // Existing Delivery Notes status + print counter + instant reprint + photo view
                if (deliverySummary.matchingDeliveryNotes.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .testTag("sj_existing_notes_section")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Riwayat $docTitleLabel Nota Ini (${deliverySummary.deliveryNoteCount}x • Total Cetak ${deliverySummary.totalPrintCount}x)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            deliverySummary.matchingDeliveryNotes.forEach { existingDn ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = existingDn.deliveryNumber.ifBlank { "SJ" } +
                                                if (existingDn.deferredDeliveryOrder) " (D/O)" else "",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        val printBadge = if (existingDn.printCount > 0) {
                                            "Sudah Dicetak ${existingDn.printCount}x"
                                        } else {
                                            "Belum Pernah Dicetak"
                                        }
                                        Text(
                                            text = "${Formatters.formatDateTime(existingDn.deliveryDateMillis)} • $printBadge",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (existingDn.printCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (existingDn.hasDocumentationPhoto) {
                                            OutlinedButton(
                                                onClick = { viewingPhotoNote = existingDn },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                modifier = Modifier.testTag("sj_view_photo_btn_${existingDn.id}")
                                            ) {
                                                Text("Foto", fontSize = 11.sp)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { onReprintExistingDeliveryNote(existingDn) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("sj_reprint_existing_btn_${existingDn.id}")
                                        ) {
                                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (existingDn.printCount > 0) "Cetak Ulang" else "Cetak", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Pengingat Persiapan Karyawan banner (when items were forwarded to Staff)
                if (deliverySummary.hasForwardedStaffOrders) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .testTag("sj_staff_forward_reminder_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "Pengingat Persiapan Karyawan",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "Pengingat Persiapan Karyawan",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = forwardReminderText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                Text(
                    text = "1. Pilih Barang & Jumlah Kirim (Otomatis Potong SJ & Forward)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                deliverySummary.itemBreakdowns.forEachIndexed { idx, b ->
                    val checked = selectedFlags[idx] == true
                    val qtyText = qtyInputs[idx].orEmpty()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChk ->
                                selectedFlags[idx] = isChk
                                if (isChk && (qtyInputs[idx]?.replace(',', '.')?.toDoubleOrNull() ?: 0.0) <= 0.0) {
                                    qtyInputs[idx] = Formatters.formatInputDecimal(
                                        b.remainingForDeliveryQty.takeIf { it > 0.0001 } ?: b.orderedQty
                                    )
                                }
                            },
                            modifier = Modifier.testTag("sj_item_checkbox_$idx")
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = b.productName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Nota: ${Formatters.formatWeightPlain(b.orderedQty)} ${b.unit} • Sisa SJ: ${Formatters.formatWeightPlain(b.remainingForDeliveryQty)} ${b.unit}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (b.alreadyDeliveredQty > 0.0001 || b.forwardedToStaffQty > 0.0001) {
                                val tags = buildList {
                                    if (b.alreadyDeliveredQty > 0.0001) add("Terkirim SJ: ${Formatters.formatWeightPlain(b.alreadyDeliveredQty)}")
                                    if (b.forwardedToStaffQty > 0.0001) add("Forward Tim: ${Formatters.formatWeightPlain(b.forwardedToStaffQty)}")
                                }
                                Text(
                                    text = tags.joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyInputs[idx] = it },
                            enabled = checked,
                            singleLine = true,
                            label = { Text(b.unit, fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .width(92.dp)
                                .testTag("sj_item_qty_$idx")
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    text = "2. Alamat & Kontak Pengiriman",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                if (primaryAddress.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedAddrOption = 0 }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedAddrOption == 0,
                            onClick = { selectedAddrOption = 0 }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Alamat Utama (${sale.customerName})", fontWeight = FontWeight.SemiBold)
                            Text(primaryAddress, style = MaterialTheme.typography.bodySmall)
                            if (primaryPhone.isNotBlank()) {
                                Text("HP: $primaryPhone", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                savedExtraAddresses.forEachIndexed { idx, extra ->
                    val optId = idx + 1
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedAddrOption = optId }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedAddrOption == optId,
                            onClick = { selectedAddrOption = optId }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = extra.label.ifBlank { "Alamat Tambahan #$optId" } +
                                    if (extra.recipientName.isNotBlank()) " • ${extra.recipientName}" else "",
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(extra.address, style = MaterialTheme.typography.bodySmall)
                            if (extra.phone.isNotBlank()) {
                                Text("HP: ${extra.phone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedAddrOption = -1 }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selectedAddrOption == -1,
                        onClick = { selectedAddrOption = -1 },
                        modifier = Modifier.testTag("sj_custom_address_radio")
                    )
                    Icon(
                        imageVector = Icons.Default.AddLocationAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Kirim ke Alamat / Kontak Lain", fontWeight = FontWeight.SemiBold)
                }

                if (selectedAddrOption == -1) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customLabel,
                            onValueChange = { customLabel = it },
                            label = { Text("Label Lokasi (contoh: Proyek A / Cabang)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = customRecipient,
                            onValueChange = { customRecipient = it },
                            label = { Text("Nama Penerima / PIC *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = customAddress,
                            onValueChange = { customAddress = it },
                            label = { Text("Alamat Tujuan Lengkap *") },
                            minLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sj_custom_address_input")
                        )
                        OutlinedTextField(
                            value = customPhone,
                            onValueChange = { customPhone = it },
                            label = { Text("No. HP Penerima") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (customerContact != null && customerContact.id.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = saveToProfile, onCheckedChange = { saveToProfile = it })
                                Text(
                                    text = "Simpan otomatis ke profil ${customerContact.name}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = deliveryNoteText,
                    onValueChange = { deliveryNoteText = it },
                    label = { Text("Catatan Supir / Pengiriman (Opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                DocumentationPhotoPickerCard(
                    title = if (isDoSale) {
                        "3. Foto Bukti Pengantaran / Nota Tangan D/O (Opsional)"
                    } else {
                        "3. Foto Bukti Pengiriman (Opsional)"
                    },
                    subtitle = "1 foto utama per antaran/parsial (tersimpan lokal & backup Google Drive)",
                    photoFileName = deliveryPhotoFileName,
                    filePrefix = if (isDoSale) "do_antar" else "sj_antar",
                    onPhotoSelected = { deliveryPhotoFileName = it },
                    onRemovePhoto = { deliveryPhotoFileName = "" },
                    onDownloadFromDrive = onDownloadDoPhoto,
                    testTagPrefix = "sj_delivery_photo"
                )

                errorMessage?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Batal")
                    }
                    Button(
                        onClick = {
                            val chosenItems = mutableListOf<DeliveryNoteItem>()
                            var isPartial = false
                            sale.items.forEachIndexed { idx, item ->
                                if (selectedFlags[idx] == true) {
                                    val qty = qtyInputs[idx]?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
                                    if (qty <= 0.0) {
                                        errorMessage = "Jumlah kirim '${item.productName}' harus lebih dari 0."
                                        return@Button
                                    }
                                    if (qty > item.qty + 0.0001) {
                                        errorMessage = "Jumlah kirim '${item.productName}' melebihi jumlah order."
                                        return@Button
                                    }
                                    if (qty < item.qty - 0.0001) isPartial = true
                                    chosenItems += DeliveryNoteItem(
                                        productId = item.productId,
                                        productName = item.productName,
                                        unit = item.unit,
                                        orderedQty = item.qty,
                                        deliveredQty = qty
                                    )
                                } else {
                                    isPartial = true
                                }
                            }
                            if (chosenItems.isEmpty()) {
                                errorMessage = "Centang minimal 1 barang untuk dikirim."
                                return@Button
                            }

                            val (recipient, address, phone) = when {
                                selectedAddrOption == 0 -> Triple(sale.customerName, primaryAddress, primaryPhone)
                                selectedAddrOption > 0 && selectedAddrOption <= savedExtraAddresses.size -> {
                                    val ex = savedExtraAddresses[selectedAddrOption - 1]
                                    Triple(ex.recipientName.ifBlank { sale.customerName }, ex.address, ex.phone)
                                }
                                else -> Triple(customRecipient.trim(), customAddress.trim(), customPhone.trim())
                            }

                            if (address.isBlank()) {
                                errorMessage = "Alamat tujuan Surat Jalan wajib diisi."
                                return@Button
                            }
                            if (selectedAddrOption == -1 && saveToProfile && customerContact != null && customerContact.id.isNotBlank()) {
                                onSaveExtraAddress(
                                    customerContact,
                                    CustomerExtraAddress(
                                        label = customLabel.trim().ifBlank { "Alamat Kirim" },
                                        recipientName = recipient.ifBlank { sale.customerName },
                                        address = address,
                                        phone = phone
                                    )
                                )
                            }

                            errorMessage = null
                            val builtNote = DeliveryNote(
                                saleId = sale.id.ifBlank { sale.orderNumber },
                                deliveryDateMillis = System.currentTimeMillis(),
                                customerName = sale.customerName,
                                recipientName = recipient.ifBlank { sale.customerName },
                                destinationAddress = address,
                                recipientPhone = phone,
                                items = chosenItems,
                                partialDelivery = isPartial,
                                deferredDeliveryOrder = isDoSale,
                                documentationPhotoFileName = deliveryPhotoFileName,
                                createdByName = createdByName,
                                note = deliveryNoteText.trim(),
                                forwardedDeductionNote = if (deliverySummary.hasForwardedStaffOrders) forwardReminderText else ""
                            )

                            if (deliverySummary.hasForwardedStaffOrders) {
                                pendingNoteForForwardConfirm = builtNote
                            } else {
                                onConfirmDeliveryNote(builtNote)
                            }
                        },
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("sj_confirm_create_button")
                    ) {
                        Text(if (isDoSale) "Buat Nota Antaran D/O" else "Buat & Preview SJ")
                    }
                }
            }
        }
    }

    viewingPhotoNote?.let { dn ->
        FullScreenPhotoViewerDialog(
            title = "Foto Bukti ${dn.deliveryNumber.ifBlank { docTitleLabel }}",
            photoFileName = dn.documentationPhotoFileName,
            driveFileId = dn.documentationPhotoDriveFileId,
            onDownloadFromDrive = onDownloadDoPhoto,
            onDismiss = { viewingPhotoNote = null }
        )
    }

    pendingNoteForForwardConfirm?.let { readyNote ->
        AlertDialog(
            onDismissRequest = { pendingNoteForForwardConfirm = null },
            icon = { Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
            title = { Text("Pengingat Barang Forward Karyawan", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = forwardReminderText,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Pastikan jumlah Surat Jalan baru ini tidak ganda dengan barang yang sudah disiapkan karyawan.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val confirmed = readyNote
                        pendingNoteForForwardConfirm = null
                        onConfirmDeliveryNote(confirmed)
                    },
                    modifier = Modifier.testTag("sj_forward_reminder_proceed_btn")
                ) {
                    Text("Ya, Lanjutkan Buat SJ")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingNoteForForwardConfirm = null }) { Text("Periksa Lagi") }
            }
        )
    }
}

/**
 * Dual-Format Preview & Print Dialog for POS Invoices and Nota Antaran (Surat Jalan).
 * Supports Clean Graphic Card (default) and Pure Monochrome Thermal BW (58mm / 80mm),
 * editable Catatan Tambahan before print/share, 4-line auto-cutter white feed space,
 * and live Delivery Note print counter tracking.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreMonochromePreviewDialog(
    title: String,
    profile: BusinessProfile,
    sale: StoreSale? = null,
    deliveryNote: DeliveryNote? = null,
    recipientPhone: String = "",
    onRecordDeliveryNotePrinted: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    remember(context) {
        ReceiptActiveThemeHolder.ensureInitialized(context)
        true
    }
    val activeReceiptPreset by ReceiptActiveThemeHolder.activeStorePreset.collectAsStateWithLifecycle()
    var useStyledDesign by remember { mutableStateOf(true) }
    var printStyle by remember { mutableStateOf(StorePrintStyle.GRAPHIC_CARD) }
    var paperWidth by remember { mutableStateOf(ThermalPaperWidth.MM_58) }
    var customExtraNote by remember(sale?.id, deliveryNote?.id) { mutableStateOf("") }
    var livePrintCount by remember(deliveryNote?.id, deliveryNote?.printCount) {
        mutableIntStateOf(deliveryNote?.printCount ?: 0)
    }

    val recordPrintIfDeliveryNote: () -> Unit = {
        if (deliveryNote != null && deliveryNote.id.isNotBlank()) {
            livePrintCount += 1
            onRecordDeliveryNotePrinted?.invoke(deliveryNote.id)
        }
    }

    val lines = remember(sale, deliveryNote, profile, paperWidth, customExtraNote) {
        when {
            deliveryNote != null -> StoreThermalPrinter.buildDeliveryNoteTextLines(
                note = deliveryNote,
                profile = profile,
                widthChars = paperWidth.charsPerLine,
                customExtraNote = customExtraNote
            )
            sale != null -> StoreThermalPrinter.buildStoreSaleTextLines(
                sale = sale,
                profile = profile,
                widthChars = paperWidth.charsPerLine,
                customExtraNote = customExtraNote
            )
            else -> emptyList()
        }
    }

    val styledPayload = remember(sale, deliveryNote, profile, customExtraNote) {
        when {
            deliveryNote != null -> ReceiptDocumentPayload.fromDeliveryNote(
                note = deliveryNote,
                profile = profile,
                customExtraNote = customExtraNote
            )
            sale != null -> ReceiptDocumentPayload.fromStoreSale(
                sale = sale,
                profile = profile,
                customExtraNote = customExtraNote
            )
            else -> null
        }
    }

    val thermalPreviewBitmap: Bitmap? = remember(sale, deliveryNote, profile, paperWidth, printStyle, customExtraNote) {
        when {
            deliveryNote != null -> StoreThermalPrinter.renderDeliveryNoteBitmap(
                note = deliveryNote,
                profile = profile,
                paperWidth = paperWidth,
                style = printStyle,
                customExtraNote = customExtraNote
            )
            sale != null -> StoreThermalPrinter.renderStoreSaleBitmap(
                sale = sale,
                profile = profile,
                paperWidth = paperWidth,
                style = printStyle,
                customExtraNote = customExtraNote
            )
            else -> null
        }
    }

    val styledPreviewBitmap: Bitmap? = remember(styledPayload, activeReceiptPreset, useStyledDesign) {
        if (useStyledDesign && styledPayload != null) {
            ReceiptCanvasRenderer.render(styledPayload, activeReceiptPreset).bitmap
        } else {
            null
        }
    }

    DisposableEffect(styledPreviewBitmap) {
        onDispose {
            if (styledPreviewBitmap != null && !styledPreviewBitmap.isRecycled) {
                styledPreviewBitmap.recycle()
            }
        }
    }

    val previewBitmap: Bitmap? = if (useStyledDesign) styledPreviewBitmap ?: thermalPreviewBitmap else thermalPreviewBitmap

    val filePrefix = if (deliveryNote != null) "nota_antaran" else "invoice_toko"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 780.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (deliveryNote != null) Icons.Default.LocalShipping else Icons.Default.ReceiptLong,
                            contentDescription = title,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = when {
                                    useStyledDesign -> "Desain Nota Toko: ${activeReceiptPreset.name}"
                                    printStyle == StorePrintStyle.GRAPHIC_CARD -> "Format Kartu Bersih • +5 baris spasi auto-cutter"
                                    else -> "Format Thermal BW (${paperWidth.label}) • +5 baris spasi auto-cutter"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                // Delivery Note print counter & staff-forward reminder badges
                if (deliveryNote != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (livePrintCount > 0) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sj_preview_print_counter_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (livePrintCount > 0) Icons.Default.CheckCircle else Icons.Default.Print,
                                contentDescription = null,
                                tint = if (livePrintCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (livePrintCount > 0) {
                                    "Status Nota Antaran: Sudah Dicetak ${livePrintCount}x"
                                } else {
                                    "Status Nota Antaran: Belum Pernah Dicetak"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (livePrintCount > 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }

                    if (deliveryNote.forwardedDeductionNote.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = deliveryNote.forwardedDeductionNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }

                // Format style selector: Desain Nota vs Kartu Bersih vs Thermal BW
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = useStyledDesign,
                        onClick = { useStyledDesign = true },
                        label = { Text("Desain Nota", fontSize = 12.sp) },
                        modifier = Modifier.testTag("print_style_STYLED_DESIGN")
                    )
                    StorePrintStyle.entries.forEach { st ->
                        FilterChip(
                            selected = !useStyledDesign && printStyle == st,
                            onClick = {
                                useStyledDesign = false
                                printStyle = st
                            },
                            label = { Text(st.label, fontSize = 12.sp) },
                            modifier = Modifier.testTag("print_style_${st.name}")
                        )
                    }
                }

                // Paper Width selector (58mm / 80mm) when in Thermal BW mode
                if (!useStyledDesign && printStyle == StorePrintStyle.THERMAL_BW) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThermalPaperWidth.entries.forEach { pw ->
                            FilterChip(
                                selected = paperWidth == pw,
                                onClick = { paperWidth = pw },
                                label = { Text("Kertas ${pw.label}") },
                                modifier = Modifier.testTag("thermal_width_${pw.name}")
                            )
                        }
                    }
                }

                // Editable Catatan Tambahan (live-updates preview and print output)
                OutlinedTextField(
                    value = customExtraNote,
                    onValueChange = { customExtraNote = it.take(240) },
                    label = { Text("Catatan Tambahan di Cetak (Opsional)") },
                    placeholder = { Text("Contoh: Antar sebelum jam 5 sore / hubungi penerima") },
                    minLines = 1,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("print_custom_extra_note_input")
                )

                // Live Preview Surface (shows full 4-line auto-cutter white bottom space)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White, RoundedCornerShape(8.dp))
                        .border(BorderStroke(1.5.dp, Color(0xFF94A3B8)), RoundedCornerShape(8.dp))
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = "Preview Cetak $title",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = lines.joinToString("\n"),
                            color = Color.Black,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }

                // 3 Print & Share Channels
                Button(
                    onClick = {
                        // Bluetooth thermal printing always uses crisp monochrome thermal bitmap
                        val bmp = thermalPreviewBitmap ?: return@Button
                        StoreThermalPrinter.printViaRawBt(context, lines, bmp, filePrefix, printStyle)
                            .onSuccess { recordPrintIfDeliveryNote() }
                            .onFailure { Toast.makeText(context, it.message ?: "Gagal membuka RawBT", Toast.LENGTH_SHORT).show() }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("print_rawbt_button")
                ) {
                    Icon(Icons.Default.Print, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (printStyle == StorePrintStyle.GRAPHIC_CARD) {
                            "Print Kartu Bersih via RawBT"
                        } else {
                            "Print Thermal BW via RawBT (${paperWidth.label})"
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val bmp = previewBitmap ?: return@OutlinedButton
                            StoreThermalPrinter.printViaAndroidPrintService(context, bmp, "${filePrefix}_${System.currentTimeMillis()}")
                                .onSuccess { recordPrintIfDeliveryNote() }
                                .onFailure { Toast.makeText(context, it.message ?: "Gagal mencetak", Toast.LENGTH_SHORT).show() }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("print_system_button")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Print System", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            StoreThermalPrinter.shareTextViaWhatsApp(context, lines, recipientPhone)
                                .onFailure { Toast.makeText(context, it.message ?: "Gagal kirim WhatsApp", Toast.LENGTH_SHORT).show() }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("share_whatsapp_text_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Kirim WA", maxLines = 1)
                    }
                }

                OutlinedButton(
                    onClick = {
                        val cleanShareBitmap = if (useStyledDesign && styledPayload != null) {
                            ReceiptCanvasRenderer.render(styledPayload, activeReceiptPreset).bitmap
                        } else {
                            // Render clean bitmap without 5-line auto-cutter feed so WhatsApp image stays neat
                            when {
                                deliveryNote != null -> StoreThermalPrinter.renderDeliveryNoteBitmap(
                                    note = deliveryNote,
                                    profile = profile,
                                    paperWidth = paperWidth,
                                    style = printStyle,
                                    customExtraNote = customExtraNote,
                                    includeAutoCutterFeed = false
                                )
                                sale != null -> StoreThermalPrinter.renderStoreSaleBitmap(
                                    sale = sale,
                                    profile = profile,
                                    paperWidth = paperWidth,
                                    style = printStyle,
                                    customExtraNote = customExtraNote,
                                    includeAutoCutterFeed = false
                                )
                                else -> null
                            }
                        } ?: return@OutlinedButton
                        try {
                            StoreThermalPrinter.shareMonochromeImage(context, cleanShareBitmap, filePrefix, "Kirim Gambar $title")
                                .onFailure { Toast.makeText(context, it.message ?: "Gagal membagikan gambar", Toast.LENGTH_SHORT).show() }
                        } finally {
                            cleanShareBitmap.recycle()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("share_receipt_image_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (useStyledDesign) {
                            "Share Gambar (Desain Nota)"
                        } else {
                            "Share Gambar (${printStyle.label})"
                        }
                    )
                }
            }
        }
    }
}
