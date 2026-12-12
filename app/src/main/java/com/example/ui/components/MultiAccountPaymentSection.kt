package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialAccountType
import com.example.domain.Formatters
import com.example.domain.PaymentAllocationDraft
import com.example.domain.PaymentAllocationHelper
import com.example.domain.PaymentAllocationSummary
import com.example.ui.theme.TabularNumericStyle
import kotlin.math.roundToLong

/**
 * Reusable Dynamic Multi-Account Payment Builder ("+ Tambah Metode Bayar") shared across
 * Mode Toko (Kasir Jual & Beli Stok) and Mode Hasil Bumi (Nota 30/300/Eceran & Penjualan).
 * Enforces sum <= invoiceTotal with live remaining unpaid / overpaid status and optional
 * Sandingkan Rekening counterparty bank details for Bank rows.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiAccountPaymentSection(
    drafts: List<PaymentAllocationDraft>,
    summary: PaymentAllocationSummary,
    targetInvoiceAmount: Double,
    availableAccounts: List<FinancialAccount>,
    isOutgoingPayment: Boolean,
    allowUnpaid: Boolean = true,
    unpaidLabel: String = if (isOutgoingPayment) "Masuk Utang ke Supplier" else "Masuk Piutang Pelanggan",
    creditChipLabel: String = if (isOutgoingPayment) "Tempo / Utang" else "Tempo / Piutang",
    counterpartyBankTitle: String = if (isOutgoingPayment) {
        "Sandingkan Rekening Tujuan (Opsional)"
    } else {
        "Sandingkan Rekening Pengirim (Opsional)"
    },
    counterpartyBankName: String = "",
    counterpartyAccountNumber: String = "",
    counterpartyAccountHolder: String = "",
    transferPreview: String = "",
    onCounterpartyBankChange: ((String, String, String) -> Unit)? = null,
    onSelectFullCash: () -> Unit,
    onSelectFullBank: () -> Unit,
    onSelectUnpaid: () -> Unit,
    onUpdateRowAccount: (index: Int, account: FinancialAccount) -> Unit,
    onUpdateRowAmount: (index: Int, digits: String) -> Unit,
    onFillRowRemaining: (index: Int) -> Unit,
    onAddPaymentRow: () -> Unit,
    onRemovePaymentRow: (index: Int) -> Unit,
    explicitUnpaidSelected: Boolean? = null,
    isSelectionPending: Boolean = false,
    hideAccountPickerForStaff: Boolean = false,
    testTagPrefix: String = "multi_pay",
    modifier: Modifier = Modifier
) {
    val activeAccounts = remember(availableAccounts) {
        availableAccounts.filter { !it.archived }
    }
    val hasBankAmount = summary.bankTotal > 0.5 || drafts.any { it.isBank }

    val isFullCashSelected = !isSelectionPending && drafts.size == 1 && !drafts.first().isBank && summary.isFullyPaid
    val isFullBankSelected = !isSelectionPending && drafts.size == 1 && drafts.first().isBank && summary.isFullyPaid
    val isUnpaidSelected = explicitUnpaidSelected ?: (!isSelectionPending && summary.totalPaid <= 0.5 && targetInvoiceAmount > 0.5)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Quick preset chips
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = isFullCashSelected,
                onClick = onSelectFullCash,
                label = { Text("Lunas Tunai", fontSize = 12.sp) },
                leadingIcon = {
                    Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(15.dp))
                },
                modifier = Modifier.testTag("${testTagPrefix}_full_cash_chip")
            )
            FilterChip(
                selected = isFullBankSelected,
                onClick = onSelectFullBank,
                label = { Text("Lunas Bank", fontSize = 12.sp) },
                leadingIcon = {
                    Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(15.dp))
                },
                modifier = Modifier.testTag("${testTagPrefix}_full_bank_chip")
            )
            FilterChip(
                selected = isUnpaidSelected,
                enabled = allowUnpaid,
                onClick = onSelectUnpaid,
                label = { Text(creditChipLabel, fontSize = 12.sp) },
                modifier = Modifier.testTag("${testTagPrefix}_credit_chip")
            )
        }

        // Dynamic payment allocation rows
        drafts.forEachIndexed { idx, row ->
            var dropdownExpanded by remember(row.id) { mutableStateOf(false) }
            val otherRowsTotal = drafts.filterIndexed { i, _ -> i != idx }.sumOf { it.amount }
            val maxAllowedForRow = (targetInvoiceAmount - otherRowsTotal).coerceAtLeast(0.0)

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = if (summary.isOverpaid) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        shape = RoundedCornerShape(12.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!hideAccountPickerForStaff && activeAccounts.isNotEmpty()) {
                            ExposedDropdownMenuBox(
                                expanded = dropdownExpanded,
                                onExpandedChange = { dropdownExpanded = it },
                                modifier = Modifier.weight(1f)
                            ) {
                                OutlinedTextField(
                                    value = row.accountName,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Metode #${idx + 1}") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (row.isBank) Icons.Default.AccountBalance else Icons.Default.Payments,
                                            contentDescription = null,
                                            tint = if (row.isBank) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    trailingIcon = {
                                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded)
                                    },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
                                        .testTag("${testTagPrefix}_account_dropdown_$idx")
                                )
                                ExposedDropdownMenu(
                                    expanded = dropdownExpanded,
                                    onDismissRequest = { dropdownExpanded = false }
                                ) {
                                    activeAccounts.forEach { acc ->
                                        val isBankAcc = acc.resolvedType() == FinancialAccountType.BANK
                                        DropdownMenuItem(
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (isBankAcc) Icons.Default.AccountBalance else Icons.Default.Payments,
                                                    contentDescription = null,
                                                    tint = if (isBankAcc) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            text = {
                                                Column {
                                                    Text(acc.name, fontWeight = FontWeight.SemiBold)
                                                    val sub = acc.displaySubtitle().ifBlank { acc.resolvedType().label }
                                                    Text(
                                                        text = sub,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            },
                                            onClick = {
                                                onUpdateRowAccount(idx, acc)
                                                dropdownExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            // Staff mode simple toggle between Tunai & Bank
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = !row.isBank,
                                    onClick = {
                                        onUpdateRowAccount(
                                            idx,
                                            FinancialAccount(
                                                id = "default_cash_main",
                                                name = "Kas Tunai",
                                                accountType = FinancialAccountType.CASH.name
                                            )
                                        )
                                    },
                                    label = { Text("Tunai", fontSize = 12.sp) }
                                )
                                FilterChip(
                                    selected = row.isBank,
                                    onClick = {
                                        onUpdateRowAccount(
                                            idx,
                                            FinancialAccount(
                                                id = "default_bank_main",
                                                name = "Transfer Bank",
                                                accountType = FinancialAccountType.BANK.name
                                            )
                                        )
                                    },
                                    label = { Text("Bank", fontSize = 12.sp) }
                                )
                            }
                        }

                        if (drafts.size > 1) {
                            IconButton(
                                onClick = { onRemovePaymentRow(idx) },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("${testTagPrefix}_remove_row_$idx")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Hapus metode bayar",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = row.amountText,
                            onValueChange = { raw ->
                                onUpdateRowAmount(idx, raw.filter(Char::isDigit))
                            },
                            label = { Text("Nominal ${if (row.isBank) "Transfer" else "Tunai"}") },
                            prefix = { Text("Rp ") },
                            visualTransformation = CurrencyVisualTransformation,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            isError = summary.isOverpaid,
                            textStyle = TabularNumericStyle.copy(fontSize = 14.sp),
                            modifier = Modifier
                                .weight(1f)
                                .bringIntoViewOnFocus()
                                .testTag("${testTagPrefix}_amount_input_$idx")
                        )

                        if (maxAllowedForRow > 0.5 && kotlin.math.abs(row.amount - maxAllowedForRow) > 1.0) {
                            TextButton(
                                onClick = { onFillRowRemaining(idx) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("${testTagPrefix}_fill_remaining_$idx")
                            ) {
                                Text(
                                    text = "Penuhi\n${Formatters.formatRupiah(maxAllowedForRow.roundToLong().toDouble())}",
                                    fontSize = 11.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // "+ Tambah Metode Bayar" CTA
        if (drafts.size < 8) {
            OutlinedButton(
                onClick = onAddPaymentRow,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_add_method_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Tambah Metode Bayar (Pecah Kas / Multi-Bank)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Optional Sandingkan Rekening when any Bank row is present
        if (hasBankAmount && onCounterpartyBankChange != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.SwapHoriz,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = counterpartyBankTitle,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = counterpartyBankName,
                            onValueChange = {
                                onCounterpartyBankChange(it, counterpartyAccountNumber, counterpartyAccountHolder)
                            },
                            label = { Text("Nama Bank") },
                            singleLine = true,
                            modifier = Modifier.weight(0.9f)
                        )
                        OutlinedTextField(
                            value = counterpartyAccountNumber,
                            onValueChange = {
                                onCounterpartyBankChange(counterpartyBankName, it, counterpartyAccountHolder)
                            },
                            label = { Text("No. Rekening") },
                            singleLine = true,
                            modifier = Modifier.weight(1.1f)
                        )
                    }
                    OutlinedTextField(
                        value = counterpartyAccountHolder,
                        onValueChange = {
                            onCounterpartyBankChange(counterpartyBankName, counterpartyAccountNumber, it)
                        },
                        label = { Text("Atas Nama Rekening") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (transferPreview.isNotBlank()) {
                        Text(
                            text = transferPreview,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Live validation & payment balance strip
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = when {
                summary.isOverpaid -> MaterialTheme.colorScheme.errorContainer
                summary.remainingUnpaid > 1.0 -> if (!allowUnpaid) {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                }
                else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (summary.isOverpaid) {
                        Icon(
                            Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = when {
                            summary.isOverpaid -> "Melebihi nilai nota! Kurangi nominal."
                            summary.remainingUnpaid > 1.0 -> if (!allowUnpaid) {
                                "Kurang Bayar (Wajib Lunas)"
                            } else {
                                unpaidLabel
                            }
                            targetInvoiceAmount <= 0.5 -> "Belum ada nominal nota"
                            else -> "Status Pembayaran: LUNAS"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (summary.isOverpaid || (!allowUnpaid && summary.remainingUnpaid > 1.0)) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
                Text(
                    text = Formatters.formatRupiah(
                        when {
                            summary.isOverpaid -> summary.overpaidAmount
                            summary.remainingUnpaid > 1.0 -> summary.remainingUnpaid
                            else -> summary.totalPaid
                        }
                    ),
                    style = TabularNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.ExtraBold),
                    color = if (summary.isOverpaid || (!allowUnpaid && summary.remainingUnpaid > 1.0)) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }
        }
    }
}
