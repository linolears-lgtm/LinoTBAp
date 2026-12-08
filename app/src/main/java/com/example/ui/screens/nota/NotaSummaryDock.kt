package com.example.ui.screens.nota

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BusinessProfile
import com.example.data.model.DeductionType
import com.example.data.model.WeighingDraft
import com.example.data.model.WeighingTransaction
import com.example.domain.Formatters
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.WhatsAppGreen
import com.example.viewmodel.NotaUiState

@Composable
fun CollapsibleSummaryDock(
    state: NotaUiState,
    onToggleExpanded: () -> Unit,
    onDeductionTypeChange: (DeductionType) -> Unit,
    onDeductionInputChange: (String) -> Unit,
    onPriceInputChange: (String) -> Unit,
    onCashPaidChange: (String) -> Unit,
    onBankPaidChange: (String) -> Unit,
    onPayFullCash: () -> Unit,
    onPayFullBank: () -> Unit,
    onClearPayments: () -> Unit,
    onSaveClick: () -> Unit,
    onSendToSalesClick: (() -> Unit)? = null,
    isDraftOnlyMode: Boolean = false
) {
    val adaptive = LocalAdaptiveLayout.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
            )
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = adaptive.maxContentWidth)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable(onClick = onToggleExpanded)
                    .padding(vertical = 4.dp)
                    .testTag("toggle_summary_panel"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isDraftOnlyMode) {
                        Column {
                            Text(
                                text = "BRUTO / KARUNG",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${Formatters.formatKg(state.grossWeightKg)} • ${state.sackCount} krg",
                                style = TabularNumericStyle.copy(fontSize = 14.sp),
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Column {
                            Text(
                                text = if (state.autoSackDeductionKg > 0.0) "NETTO PASCA KARUNG" else "TOTAL TIMBANGAN",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.formatKg(state.weightAfterSackKg),
                                style = TabularNumericStyle.copy(fontSize = 16.sp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        Column {
                            Text(
                                text = "NETTO / KARUNG",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${Formatters.formatKg(state.netWeightKg)} • ${state.sackCount} krg",
                                style = TabularNumericStyle.copy(fontSize = 14.sp),
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Column {
                            Text(
                                text = "TOTAL HARGA",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.formatRupiah(state.totalPrice),
                                style = TabularNumericStyle.copy(fontSize = 16.sp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Icon(
                    imageVector = if (state.summaryExpanded) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                    contentDescription = if (state.summaryExpanded) "Ciutkan Ringkasan" else "Perluas Ringkasan",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = state.summaryExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SummaryChipMetric(
                            label = "Bruto",
                            value = Formatters.formatKg(state.grossWeightKg),
                            accent = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryChipMetric(
                            label = "Karung",
                            value = "${state.sackCount} krg",
                            accent = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(0.75f)
                        )
                        SummaryChipMetric(
                            label = if (isDraftOnlyMode) "Pot. Karung" else "Potongan",
                            value = Formatters.formatKg(
                                if (isDraftOnlyMode) state.autoSackDeductionKg else state.deductionKg + state.autoSackDeductionKg
                            ),
                            accent = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Show automatic sack tare calculation transparently when configured for commodity
                    if (state.sackTarePerSackKg > 0.0) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Pot. Karung Otomatis (${state.sackCount} × ${Formatters.formatWeightPlain(state.sackTarePerSackKg)} kg)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = "-${Formatters.formatKg(state.autoSackDeductionKg)}",
                                    style = TabularNumericStyle.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    if (isDraftOnlyMode) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Mode Draf Timbang 300: hanya mencatat timbangan & potongan karung. Potongan lanjutan, harga, dan pembelian/penjualan diisi oleh Admin.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    } else {
                    if (adaptive.useTwoColumnCards) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.weight(1.1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable { onDeductionTypeChange(DeductionType.PERCENT) }
                                        .padding(end = 2.dp)
                                        .testTag("deduction_percent_radio")
                                ) {
                                    RadioButton(
                                        selected = state.deductionType == DeductionType.PERCENT,
                                        onClick = { onDeductionTypeChange(DeductionType.PERCENT) }
                                    )
                                    Text("%", style = MaterialTheme.typography.labelLarge)
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable { onDeductionTypeChange(DeductionType.KG) }
                                        .padding(end = 2.dp)
                                        .testTag("deduction_kg_radio")
                                ) {
                                    RadioButton(
                                        selected = state.deductionType == DeductionType.KG,
                                        onClick = { onDeductionTypeChange(DeductionType.KG) }
                                    )
                                    Text("Kg", style = MaterialTheme.typography.labelLarge)
                                }

                                OutlinedTextField(
                                    value = state.deductionInput,
                                    onValueChange = onDeductionInputChange,
                                    label = {
                                        Text(if (state.deductionType == DeductionType.PERCENT) "Potongan (%)" else "Potongan (Kg)")
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    textStyle = TabularNumericStyle.copy(fontSize = 14.sp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("deduction_value_input")
                                )
                            }

                            OutlinedTextField(
                                value = state.pricePerKgInput,
                                onValueChange = onPriceInputChange,
                                label = { Text("Harga / Kilo (Rp)") },
                                prefix = { Text("Rp ") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                textStyle = TabularNumericStyle.copy(fontSize = 15.sp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("price_per_kg_input")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { onDeductionTypeChange(DeductionType.PERCENT) }
                                    .padding(end = 4.dp)
                                    .testTag("deduction_percent_radio")
                            ) {
                                RadioButton(
                                    selected = state.deductionType == DeductionType.PERCENT,
                                    onClick = { onDeductionTypeChange(DeductionType.PERCENT) }
                                )
                                Text("%", style = MaterialTheme.typography.labelLarge)
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { onDeductionTypeChange(DeductionType.KG) }
                                    .padding(end = 4.dp)
                                    .testTag("deduction_kg_radio")
                            ) {
                                RadioButton(
                                    selected = state.deductionType == DeductionType.KG,
                                    onClick = { onDeductionTypeChange(DeductionType.KG) }
                                )
                                Text("Kg", style = MaterialTheme.typography.labelLarge)
                            }

                            OutlinedTextField(
                                value = state.deductionInput,
                                onValueChange = onDeductionInputChange,
                                label = {
                                    Text(if (state.deductionType == DeductionType.PERCENT) "Potongan (%)" else "Potongan (Kg)")
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                textStyle = TabularNumericStyle.copy(fontSize = 14.sp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("deduction_value_input")
                            )
                        }

                        OutlinedTextField(
                            value = state.pricePerKgInput,
                            onValueChange = onPriceInputChange,
                            label = { Text("Harga / Kilo (Rp)") },
                            prefix = { Text("Rp ") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = TabularNumericStyle.copy(fontSize = 15.sp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("price_per_kg_input")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Payment split: Kas Tunai / Kas Bank / Sisa Hutang
                    Text(
                        text = "PEMBAYARAN KE PENJUAL (KAS TUNAI / BANK)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isFullCash = state.totalPrice > 0.0 &&
                            state.bankPaid == 0.0 &&
                            kotlin.math.abs(state.cashPaid - state.totalPrice) < 1.0
                        val isFullBank = state.totalPrice > 0.0 &&
                            state.cashPaid == 0.0 &&
                            kotlin.math.abs(state.bankPaid - state.totalPrice) < 1.0
                        val isUnpaid = state.totalPrice > 0.0 && state.totalPaid == 0.0

                        FilterChip(
                            selected = isFullCash,
                            onClick = onPayFullCash,
                            label = { Text("Lunas Tunai", fontSize = 11.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Payments,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            },
                            modifier = Modifier.testTag("pay_full_cash_chip")
                        )
                        FilterChip(
                            selected = isFullBank,
                            onClick = onPayFullBank,
                            label = { Text("Lunas Bank", fontSize = 11.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.AccountBalance,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            },
                            modifier = Modifier.testTag("pay_full_bank_chip")
                        )
                        FilterChip(
                            selected = isUnpaid,
                            onClick = onClearPayments,
                            label = { Text("Hutang", fontSize = 11.sp) },
                            modifier = Modifier.testTag("pay_unpaid_chip")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = state.cashPaidInput,
                            onValueChange = onCashPaidChange,
                            label = { Text("Kas Tunai") },
                            prefix = { Text("Rp ") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = TabularNumericStyle.copy(fontSize = 13.sp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cash_paid_input")
                        )
                        OutlinedTextField(
                            value = state.bankPaidInput,
                            onValueChange = onBankPaidChange,
                            label = { Text("Kas Bank") },
                            prefix = { Text("Rp ") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = TabularNumericStyle.copy(fontSize = 13.sp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bank_paid_input")
                        )
                    }

                    if (state.totalPrice > 0.0) {
                        val (statusBg, statusFg, statusLabel) = when {
                            state.overpaidAmount > 1.0 -> Triple(
                                MaterialTheme.colorScheme.errorContainer,
                                MaterialTheme.colorScheme.onErrorContainer,
                                "Pembayaran lebih ${Formatters.formatRupiah(state.overpaidAmount)} dari total harga"
                            )
                            state.unpaidAmount > 0.5 -> Triple(
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                MaterialTheme.colorScheme.error,
                                "Sisa Hutang ke Penjual: ${Formatters.formatRupiah(state.unpaidAmount)}"
                            )
                            else -> Triple(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                MaterialTheme.colorScheme.primary,
                                "Status Pembayaran: Lunas"
                            )
                        }
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = statusBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = statusFg,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    }
                }
            }

            if (isDraftOnlyMode) {
                Button(
                    onClick = onSaveClick,
                    enabled = !state.isSaving,
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_draft_300_button")
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Menyimpan Draf...")
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = "Simpan Draf Timbang 300",
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Simpan Draf Timbang 300", fontWeight = FontWeight.Bold)
                    }
                }
            } else if (onSendToSalesClick != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onSaveClick,
                        enabled = !state.isSaving,
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("save_transaction_button")
                    ) {
                        if (state.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Menyimpan...", fontSize = 13.sp)
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Save,
                                contentDescription = "Simpan Pembelian",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Simpan Beli", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }

                    Button(
                        onClick = onSendToSalesClick,
                        enabled = !state.isSaving,
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1.1f)
                            .height(50.dp)
                            .testTag("nota300_send_to_sales_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PointOfSale,
                            contentDescription = "Kirim ke Penjualan FIFO",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Kirim ke Jual", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            } else {
                Button(
                    onClick = onSaveClick,
                    enabled = !state.isSaving,
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_transaction_button")
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Menyimpan...")
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = "Simpan Transaksi",
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Simpan Transaksi", fontWeight = FontWeight.Bold)
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun SummaryChipMetric(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = TabularNumericStyle.copy(fontSize = 13.sp),
                color = accent,
                maxLines = 1
            )
        }
    }
}

@Composable
fun SaveSuccessDialog(
    transaction: WeighingTransaction,
    profile: BusinessProfile,
    onPrintNota: () -> Unit,
    onSharePng: () -> Unit,
    onShareText: () -> Unit,
    onFinishAndClear: () -> Unit,
    onKeepEditing: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        icon = {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Tersimpan",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        },
        title = {
            Text(
                text = "Transaksi Tersimpan!",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = profile.businessName.ifBlank { "Nota Timbang" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "${transaction.sellerName} • ${transaction.commodityName}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Bruto ${Formatters.formatKg(transaction.grossWeightKg)} | Netto ${Formatters.formatKg(transaction.netWeightKg)} | ${transaction.sackCount} karung",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (transaction.autoSackDeductionKg > 0.0) {
                            Text(
                                text = "Pot. Karung Otomatis: -${Formatters.formatKg(transaction.autoSackDeductionKg)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Text(
                            text = Formatters.formatRupiah(transaction.totalPrice),
                            style = TabularNumericStyle.copy(fontSize = 18.sp),
                            color = MaterialTheme.colorScheme.primary
                        )
                        val paySummary = buildList {
                            if (transaction.cashPaid > 0.0) add("Tunai ${Formatters.formatRupiah(transaction.cashPaid)}")
                            if (transaction.bankPaid > 0.0) add("Bank ${Formatters.formatRupiah(transaction.bankPaid)}")
                            if (transaction.unpaidAmount > 0.0) add("Hutang ${Formatters.formatRupiah(transaction.unpaidAmount)}")
                        }.joinToString(" • ")
                        if (paySummary.isNotEmpty()) {
                            Text(
                                text = paySummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (transaction.unpaidAmount > 0.0) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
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
                        .testTag("print_nota_after_save_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Print,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Print Nota (RawBT / Print Service)", fontWeight = FontWeight.Bold)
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
                        .testTag("share_png_whatsapp_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Image,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Bagikan Gambar Nota ke WhatsApp", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onShareText,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("share_text_whatsapp_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Kirim Ringkasan Teks ke WhatsApp")
                }

                Button(
                    onClick = onFinishAndClear,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("finish_and_clear_button")
                ) {
                    Text("Selesai & Bersihkan Form", fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {},
        dismissButton = {}
    )
}

@Composable
fun SaveDraftSuccessDialog(
    draft: WeighingDraft,
    profile: BusinessProfile,
    onPrintSlip: () -> Unit,
    onSharePng: () -> Unit,
    onShareText: () -> Unit,
    onFinishAndClear: () -> Unit,
    onKeepEditing: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        icon = {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Draf Tersimpan",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        },
        title = {
            Text(
                text = "Draf Timbang 300 Tersimpan!",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${profile.businessName.ifBlank { "Nota Timbang" }} • Masuk Antrean Admin",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "${draft.partyName} • ${draft.commodityName}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (draft.note.isNotBlank()) {
                            Text(
                                text = "Catatan: ${draft.note}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${draft.weights.size} kotak • ${draft.sackCount} karung • Bruto ${Formatters.formatKg(draft.grossWeightKg)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (draft.autoSackDeductionKg > 0.0) {
                            Text(
                                text = "Pot. Karung Otomatis: -${Formatters.formatKg(draft.autoSackDeductionKg)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Text(
                            text = "${if (draft.autoSackDeductionKg > 0.0) "Netto Pasca Karung: " else "Total: "}${Formatters.formatKg(draft.netAfterSackKg)}",
                            style = TabularNumericStyle.copy(fontSize = 17.sp),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Potongan lanjutan & harga akan dilengkapi Admin.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Button(
                    onClick = onPrintSlip,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("print_draft_after_save_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Print,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Print Slip Timbang (RawBT / Print Service)", fontWeight = FontWeight.Bold)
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
                        .testTag("share_draft_png_whatsapp_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Image,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Bagikan Gambar Slip ke WhatsApp", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onShareText,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("share_draft_text_whatsapp_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Kirim Teks Timbangan ke WhatsApp")
                }

                Button(
                    onClick = onFinishAndClear,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("finish_and_clear_draft_button")
                ) {
                    Text("Selesai & Timbang Baru", fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {},
        dismissButton = {}
    )
}
