package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.domain.Formatters
import com.example.domain.PriceChangeReminder

/**
 * Seller/Customer EditableComboBox paired with a "+ Tambah Orang" (PersonAdd) button
 * matching Mode Toko's UX so new Hasil Bumi customers can be created inline.
 */
@Composable
fun SellerComboBoxWithQuickAdd(
    label: String,
    value: String,
    suggestions: List<String>,
    onValueChange: (String) -> Unit,
    placeholder: String,
    testTagPrefix: String,
    onQuickAddClick: () -> Unit,
    showQuickAdd: Boolean = true,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(modifier = Modifier.weight(1f)) {
            EditableComboBox(
                label = label,
                value = value,
                onValueChange = onValueChange,
                suggestions = suggestions,
                placeholder = placeholder,
                testTagPrefix = testTagPrefix
            )
        }
        if (showQuickAdd) {
            OutlinedButton(
                onClick = onQuickAddClick,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .height(54.dp)
                    .testTag("${testTagPrefix}_quick_add_customer_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.PersonAdd,
                    contentDescription = "Tambah Nasabah Baru",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * One-time reminder card shown when a recorded customer's last recorded price differs
 * from the latest cash non-member (tanpa nama) buying price for the same commodity.
 */
@Composable
fun PriceChangeReminderBanner(
    reminder: PriceChangeReminder?,
    onUseLatestCashPrice: (PriceChangeReminder) -> Unit,
    onUseCustomerLastPrice: (PriceChangeReminder) -> Unit,
    onDismiss: (PriceChangeReminder) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = reminder != null, modifier = modifier) {
        val item = reminder ?: return@AnimatedVisibility
        val cs = MaterialTheme.colorScheme
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = cs.secondaryContainer.copy(alpha = 0.72f),
            border = BorderStroke(1.2.dp, cs.secondary.copy(alpha = 0.75f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("price_change_reminder_banner")
        ) {
            Column(
                modifier = Modifier.padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.WarningAmber,
                        contentDescription = "Pengingat Perubahan Harga",
                        tint = cs.secondary,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Perubahan Harga — ${item.commodityName}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSecondaryContainer
                        )
                        Text(
                            text = "Harga beli tunai terbaru ${Formatters.formatRupiah(item.latestCashPrice)}/kg, berbeda dari harga terakhir ${item.sellerName} (${Formatters.formatRupiah(item.customerLastPrice)}/kg).",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSecondaryContainer.copy(alpha = 0.9f)
                        )
                    }
                    IconButton(
                        onClick = { onDismiss(item) },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("price_reminder_dismiss_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Tutup Pengingat",
                            tint = cs.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { onUseLatestCashPrice(item) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("price_reminder_use_cash_btn")
                    ) {
                        Text(
                            text = "Pakai Tunai (${Formatters.formatRupiah(item.latestCashPrice)})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = { onUseCustomerLastPrice(item) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("price_reminder_use_customer_btn")
                    ) {
                        Text(
                            text = "Harga Lama (${Formatters.formatRupiah(item.customerLastPrice)})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Quick inline dialog to create a new Hasil Bumi customer profile (ContactType.SUPPLIER)
 * directly from Nota Eceran, Nota 30, or Nota 300.
 */
@Composable
fun QuickAddHasilBumiCustomerDialog(
    initialName: String = "",
    onDismiss: () -> Unit,
    onSave: (CustomerContact) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName.trim()) }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var bankName by remember { mutableStateOf("") }
    var bankAccountNumber by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Tambah Profil Nasabah Baru", fontWeight = FontWeight.Bold)
                Text(
                    text = "Tersimpan ke Catatan Customer & langsung dipilih di nota",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(100)
                        errorText = null
                    },
                    label = { Text("Nama Nasabah / Penjual *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_add_hb_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.take(30) },
                    label = { Text("No. HP / WhatsApp (Opsional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_add_hb_phone_input")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.take(160) },
                    label = { Text("Alamat (Opsional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_add_hb_address_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = bankName,
                        onValueChange = { bankName = it.take(60) },
                        label = { Text("Bank (Ops.)") },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                    OutlinedTextField(
                        value = bankAccountNumber,
                        onValueChange = { bankAccountNumber = it.take(40) },
                        label = { Text("No. Rekening") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1.1f)
                    )
                }
                errorText?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        errorText = "Nama nasabah wajib diisi."
                        return@Button
                    }
                    onSave(
                        CustomerContact(
                            contactType = ContactType.SUPPLIER.name,
                            name = trimmed,
                            phone = phone.trim(),
                            address = address.trim(),
                            bankName = bankName.trim(),
                            bankAccountNumber = bankAccountNumber.trim(),
                            bankAccountHolder = if (bankAccountNumber.isNotBlank()) trimmed else ""
                        )
                    )
                },
                modifier = Modifier.testTag("quick_add_hb_save_btn")
            ) {
                Text("Simpan & Pilih", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
