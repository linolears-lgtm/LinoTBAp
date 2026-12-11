package com.example.ui.screens.ledger

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.ImeAction
import com.example.data.model.CashJournalAccount
import com.example.data.model.CashJournalEntry
import com.example.data.model.CashJournalType
import com.example.data.model.PaymentMethod
import com.example.domain.CommodityRules
import com.example.domain.Formatters
import com.example.ui.components.CurrencyVisualTransformation
import com.example.ui.components.KeyboardAwareFormDialog
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.theme.TabularNumericStyle
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashJournalEntryDialog(
    existing: CashJournalEntry? = null,
    initialType: CashJournalType = CashJournalType.BANK_TO_CASH,
    initialAccount: PaymentMethod = PaymentMethod.CASH,
    currentCashBalance: Double,
    currentBankBalance: Double,
    onDismiss: () -> Unit,
    onSave: (CashJournalEntry) -> Unit
) {
    var selectedType by remember(existing, initialType) {
        mutableStateOf(existing?.resolvedEntryType() ?: initialType)
    }
    var selectedAccount by remember(existing, initialAccount) {
        val defaultAcc = when {
            existing != null && !existing.resolvedEntryType().isTransfer -> existing.resolvedAccount()
            initialAccount == PaymentMethod.BANK -> CashJournalAccount.BANK
            else -> CashJournalAccount.CASH
        }
        mutableStateOf(defaultAcc)
    }
    var amountInput by remember(existing) {
        mutableStateOf(
            if (existing != null && existing.amount > 0.0) {
                Formatters.formatCurrencyForInput(existing.amount)
            } else {
                ""
            }
        )
    }
    var entryDateMillis by remember(existing) {
        mutableLongStateOf(existing?.entryDateMillis ?: System.currentTimeMillis())
    }
    var noteInput by remember(existing) {
        mutableStateOf(existing?.note.orEmpty())
    }
    var showDatePicker by remember { mutableStateOf(false) }

    val parsedAmount = CommodityRules.parseDecimalInput(amountInput).coerceAtLeast(0.0)
    val effectiveAccount = if (selectedType.isTransfer) {
        CashJournalAccount.BOTH
    } else if (selectedAccount == CashJournalAccount.BANK) {
        CashJournalAccount.BANK
    } else {
        CashJournalAccount.CASH
    }

    val previewEntry = remember(selectedType, effectiveAccount, parsedAmount, entryDateMillis, noteInput, existing) {
        CashJournalEntry(
            id = existing?.id.orEmpty(),
            userId = existing?.userId.orEmpty(),
            entryDateMillis = entryDateMillis,
            entryType = selectedType.name,
            account = effectiveAccount.name,
            amount = parsedAmount,
            note = noteInput.trim().take(160)
        )
    }

    // Subtract old impact if editing so preview reflects real post-save balances
    val baseCash = currentCashBalance - (existing?.cashDelta() ?: 0.0)
    val baseBank = currentBankBalance - (existing?.bankDelta() ?: 0.0)
    val newCashDelta = previewEntry.cashDelta()
    val newBankDelta = previewEntry.bankDelta()
    val projectedCash = baseCash + newCashDelta
    val projectedBank = baseBank + newBankDelta

    KeyboardAwareFormDialog(
        onDismissRequest = onDismiss,
        title = if (existing != null) "Edit Jurnal Kas" else "Catat Jurnal Kas",
        headerLeading = {
            Icon(
                imageVector = Icons.Filled.SwapHoriz,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        actions = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
            Button(
                onClick = { onSave(previewEntry) },
                enabled = parsedAmount > 0.0,
                modifier = Modifier.testTag("cash_journal_save_button")
            ) {
                Text(
                    text = if (existing != null) "Perbarui" else "Simpan Jurnal",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    ) {
                // Section 1: Pindah Saldo Kas <-> Bank
                Text(
                    text = "PINDAH SALDO (NETRAL LABA & ASET)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    JournalTypeOptionTile(
                        title = "Bank → Tunai",
                        subtitle = "Tarik Tunai",
                        selected = selectedType == CashJournalType.BANK_TO_CASH,
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = { selectedType = CashJournalType.BANK_TO_CASH },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("journal_type_BANK_TO_CASH")
                    )
                    JournalTypeOptionTile(
                        title = "Tunai → Bank",
                        subtitle = "Setor Bank",
                        selected = selectedType == CashJournalType.CASH_TO_BANK,
                        accent = MaterialTheme.colorScheme.tertiary,
                        onClick = { selectedType = CashJournalType.CASH_TO_BANK },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("journal_type_CASH_TO_BANK")
                    )
                }

                // Section 2: Modal & Koreksi
                Text(
                    text = "MODAL / PRIVE & KOREKSI SALDO",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        JournalTypeOptionTile(
                            title = "Tambah Modal",
                            subtitle = "Saldo (+)",
                            selected = selectedType == CashJournalType.CAPITAL_IN,
                            accent = MaterialTheme.colorScheme.primary,
                            onClick = { selectedType = CashJournalType.CAPITAL_IN },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("journal_type_CAPITAL_IN")
                        )
                        JournalTypeOptionTile(
                            title = "Tarik / Prive",
                            subtitle = "Saldo (−)",
                            selected = selectedType == CashJournalType.OWNER_DRAW,
                            accent = MaterialTheme.colorScheme.error,
                            onClick = { selectedType = CashJournalType.OWNER_DRAW },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("journal_type_OWNER_DRAW")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        JournalTypeOptionTile(
                            title = "Koreksi (+)",
                            subtitle = "Selisih Lebih",
                            selected = selectedType == CashJournalType.ADJUSTMENT_IN,
                            accent = MaterialTheme.colorScheme.secondary,
                            onClick = { selectedType = CashJournalType.ADJUSTMENT_IN },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("journal_type_ADJUSTMENT_IN")
                        )
                        JournalTypeOptionTile(
                            title = "Koreksi (−)",
                            subtitle = "Selisih Kurang",
                            selected = selectedType == CashJournalType.ADJUSTMENT_OUT,
                            accent = MaterialTheme.colorScheme.error,
                            onClick = { selectedType = CashJournalType.ADJUSTMENT_OUT },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("journal_type_ADJUSTMENT_OUT")
                        )
                    }
                }

                // Account picker for non-transfer types
                if (!selectedType.isTransfer) {
                    Text(
                        text = "PILIH REKENING KAS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AccountOptionButton(
                            label = "Kas Tunai",
                            icon = Icons.Filled.Payments,
                            selected = effectiveAccount == CashJournalAccount.CASH,
                            accent = MaterialTheme.colorScheme.primary,
                            onClick = { selectedAccount = CashJournalAccount.CASH },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("journal_account_CASH")
                        )
                        AccountOptionButton(
                            label = "Kas Bank",
                            icon = Icons.Filled.AccountBalance,
                            selected = effectiveAccount == CashJournalAccount.BANK,
                            accent = MaterialTheme.colorScheme.tertiary,
                            onClick = { selectedAccount = CashJournalAccount.BANK },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("journal_account_BANK")
                        )
                    }
                }

                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = CommodityRules.sanitizeCurrencyInput(it, maxLength = 15) },
                    label = { Text("Nominal (Rp)") },
                    prefix = { Text("Rp ") },
                    supportingText = if (parsedAmount > 0.0) {
                        { Text(Formatters.formatRupiah(parsedAmount)) }
                    } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    visualTransformation = CurrencyVisualTransformation,
                    textStyle = TabularNumericStyle.copy(fontSize = 16.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewOnFocus()
                        .testTag("cash_journal_amount_input")
                )

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("cash_journal_date_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CalendarToday,
                        contentDescription = "Pilih Tanggal Jurnal",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Waktu: ${Formatters.formatDateTime(entryDateMillis)}")
                }

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { if (it.length <= 160) noteInput = it },
                    label = { Text("Catatan / Keterangan (Opsional)") },
                    placeholder = {
                        Text(
                            when (selectedType) {
                                CashJournalType.BANK_TO_CASH -> "Contoh: Tarik ATM BRI untuk beli barang"
                                CashJournalType.CASH_TO_BANK -> "Contoh: Setor tunai ke rekening BRI"
                                CashJournalType.CAPITAL_IN -> "Contoh: Tambahan modal belanja panen"
                                CashJournalType.OWNER_DRAW -> "Contoh: Ambil keperluan pribadi pemilik"
                                CashJournalType.ADJUSTMENT_IN -> "Contoh: Koreksi hitung fisik kas"
                                CashJournalType.ADJUSTMENT_OUT -> "Contoh: Koreksi selisih kas fisik"
                            }
                        )
                    },
                    maxLines = 2,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewOnFocus()
                        .testTag("cash_journal_note_input")
                )

                // Live Balance Impact Preview
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "PRATINJAU SALDO SETELAH DISIMPAN",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        PreviewBalanceLine(
                            label = "Kas Tunai",
                            projected = projectedCash,
                            delta = newCashDelta
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        PreviewBalanceLine(
                            label = "Kas Bank",
                            projected = projectedBank,
                            delta = newBankDelta
                        )
                    }
                }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = entryDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { pickedDate ->
                            val currentCal = Calendar.getInstance().apply { timeInMillis = entryDateMillis }
                            val pickedCal = Calendar.getInstance().apply { timeInMillis = pickedDate }
                            pickedCal.set(Calendar.HOUR_OF_DAY, currentCal.get(Calendar.HOUR_OF_DAY))
                            pickedCal.set(Calendar.MINUTE, currentCal.get(Calendar.MINUTE))
                            pickedCal.set(Calendar.SECOND, currentCal.get(Calendar.SECOND))
                            entryDateMillis = pickedCal.timeInMillis
                        }
                        showDatePicker = false
                    }
                ) { Text("Pilih", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun JournalTypeOptionTile(
    title: String,
    subtitle: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AccountOptionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .height(48.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PreviewBalanceLine(
    label: String,
    projected: Double,
    delta: Double
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (kotlin.math.abs(delta) > 0.0001) {
                val sign = if (delta > 0.0) "+" else "-"
                val color = if (delta > 0.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                Text(
                    text = "$sign${Formatters.formatRupiah(kotlin.math.abs(delta))}",
                    style = TabularNumericStyle.copy(fontSize = 11.sp),
                    color = color
                )
            }
        }
        Text(
            text = Formatters.formatRupiah(projected),
            style = TabularNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
            color = if (projected < 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
}
