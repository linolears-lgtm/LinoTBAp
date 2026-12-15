package com.example.ui.screens.nota

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BusinessProfile
import com.example.data.model.DeductionType
import com.example.data.model.FinancialAccount
import com.example.data.model.MenuFieldRegistry
import com.example.data.model.MenuLayoutScope
import com.example.data.model.StaffDraftKind
import com.example.data.model.WeighingDraft
import com.example.data.model.WeighingTransaction
import com.example.domain.CommodityRules
import com.example.domain.Formatters
import com.example.domain.MultiAccountFinancialSnapshot
import com.example.domain.PaymentAllocationHelper
import com.example.domain.PaymentFlowSelection
import com.example.domain.ThousandRoundingMode
import com.example.ui.components.CurrencyVisualTransformation
import com.example.ui.components.LocalWorkspaceLayout
import com.example.ui.components.MultiAccountPaymentSection
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.screens.ledger.CompactAccountChipRow
import com.example.ui.screens.ledger.CounterpartyBankTransferCard
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.WhatsAppGreen
import com.example.viewmodel.NotaUiState
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CollapsibleSummaryDock(
    state: NotaUiState,
    onToggleExpanded: () -> Unit,
    onDeductionTypeChange: (DeductionType) -> Unit,
    onDeductionInputChange: (String) -> Unit,
    onPriceInputChange: (String) -> Unit,
    onRoundingModeChange: (ThousandRoundingMode) -> Unit,
    onCashPaidChange: (String) -> Unit,
    onBankPaidChange: (String) -> Unit,
    onPayFullCash: () -> Unit,
    onPayFullBank: () -> Unit,
    onClearPayments: () -> Unit,
    onSaveClick: () -> Unit,
    onSendToSalesClick: (() -> Unit)? = null,
    onSaveToWeighingRecordsClick: (() -> Unit)? = null,
    isDraftOnlyMode: Boolean = false,
    isWeighingOnlyMode: Boolean = false,
    availableBalanceOffset: Double = 0.0,
    onBalanceOffsetChange: (String) -> Unit = {},
    onApplyMaxBalanceOffset: () -> Unit = {},
    onClearBalanceOffset: () -> Unit = {},
    accountSnapshot: MultiAccountFinancialSnapshot = MultiAccountFinancialSnapshot(),
    onSelectCashAccount: (FinancialAccount) -> Unit = {},
    onSelectBankAccount: (FinancialAccount) -> Unit = {},
    onCounterpartyBankChange: (String, String, String) -> Unit = { _, _, _ -> },
    onAddPaymentRow: (List<FinancialAccount>) -> Unit = {},
    onUpdatePaymentRowAccount: (Int, FinancialAccount, List<FinancialAccount>) -> Unit = { _, _, _ -> },
    onUpdatePaymentRowAmount: (Int, String, List<FinancialAccount>) -> Unit = { _, _, _ -> },
    onFillPaymentRowRemaining: (Int, List<FinancialAccount>) -> Unit = { _, _ -> },
    onRemovePaymentRow: (Int, List<FinancialAccount>) -> Unit = { _, _ -> },
    isCompactKeyboardMode: Boolean = false,
    onDockFocusChanged: (Boolean) -> Unit = {},
    isSidePanel: Boolean = false,
    modifier: Modifier = Modifier
) {
    val adaptive = LocalAdaptiveLayout.current
    val dockScrollState = rememberScrollState()
    val hideFinancialFields = isDraftOnlyMode || isWeighingOnlyMode
    val effectivelyExpanded = isSidePanel || state.summaryExpanded

    LaunchedEffect(state.highlightPaymentSelection, effectivelyExpanded) {
        if (state.highlightPaymentSelection && effectivelyExpanded) {
            dockScrollState.animateScrollTo(dockScrollState.maxValue)
        }
    }

    LaunchedEffect(state.highlightPriceInput, effectivelyExpanded) {
        if (state.highlightPriceInput && effectivelyExpanded) {
            dockScrollState.animateScrollTo(0)
        }
    }

    val panelShape = if (isSidePanel) {
        RoundedCornerShape(18.dp)
    } else {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = if (isSidePanel) 3.dp else 6.dp,
        shadowElevation = if (isSidePanel) 2.dp else 8.dp,
        shape = panelShape,
        modifier = modifier
            .then(
                if (isSidePanel) {
                    Modifier.fillMaxHeight()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .navigationBarsPadding()
                }
            )
            .onFocusChanged { focusState ->
                onDockFocusChanged(focusState.hasFocus)
            }
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = panelShape
            )
    ) {
        Box(
            modifier = if (isSidePanel) Modifier.fillMaxHeight() else Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (!isSidePanel && isCompactKeyboardMode) {
                // Compact 1-row bar while typing in the weighing grid: subtotal + Save CTA
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = adaptive.maxContentWidth)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("compact_keyboard_summary_bar"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.small)
                            .clickable(onClick = onToggleExpanded)
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = if (hideFinancialFields) {
                                    "${Formatters.formatKg(state.weightAfterSackKg)} • ${state.sackCount} krg"
                                } else {
                                    "${Formatters.formatKg(state.netWeightKg)} • ${state.sackCount} krg"
                                },
                                style = TabularNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!hideFinancialFields) {
                                Text(
                                    text = Formatters.formatRupiah(state.totalPrice),
                                    style = TabularNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Filled.ExpandLess,
                            contentDescription = "Buka Rincian Potongan & Harga",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Button(
                        onClick = if (isWeighingOnlyMode && onSaveToWeighingRecordsClick != null) onSaveToWeighingRecordsClick else onSaveClick,
                        enabled = !state.isSaving,
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(42.dp)
                            .testTag("compact_save_transaction_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = when {
                                state.editingStaffDraft != null -> "Simpan Ubah"
                                isDraftOnlyMode -> "Simpan Draf"
                                isWeighingOnlyMode -> "Simpan Timbang"
                                else -> "Simpan"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
            Column(
                modifier = if (isSidePanel) {
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .padding(14.dp)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = adaptive.maxContentWidth)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                },
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            if (isSidePanel) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                            RoundedCornerShape(14.dp)
                        )
                        .testTag("toggle_summary_panel")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (hideFinancialFields) {
                                    if (state.autoSackDeductionKg > 0.0) "NETTO PASCA KARUNG" else "TOTAL TIMBANGAN"
                                } else {
                                    "TOTAL HARGA NOTA"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "${Formatters.formatKg(if (hideFinancialFields) state.grossWeightKg else state.netWeightKg)} • ${state.sackCount} krg",
                                style = TabularNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Text(
                            text = if (hideFinancialFields) {
                                Formatters.formatKg(state.weightAfterSackKg)
                            } else {
                                Formatters.formatRupiah(state.totalPrice)
                            },
                            style = TabularNumericStyle.copy(fontSize = 24.sp, fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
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
                        if (hideFinancialFields) {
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
            }

            AnimatedVisibility(
                visible = effectivelyExpanded,
                modifier = if (isSidePanel) Modifier.weight(1f) else Modifier
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (isSidePanel) Modifier.fillMaxHeight() else Modifier.heightIn(max = 320.dp))
                        .verticalScroll(dockScrollState),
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
                            label = if (hideFinancialFields) "Pot. Karung" else "Potongan",
                            value = Formatters.formatKg(
                                if (hideFinancialFields) state.autoSackDeductionKg else state.deductionKg + state.autoSackDeductionKg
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

                    if (hideFinancialFields) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = when {
                                    isWeighingOnlyMode ->
                                        "Mode Timbang Saja Aktif: disimpan ke Riwayat Timbang (Tanpa Buku Besar / Tanpa Harga)."
                                    state.isCompactThirtyMode ->
                                        "Mode Draf Nota 30: hanya mencatat timbangan & potongan karung. Potongan lanjutan dan harga dilengkapi oleh Admin."
                                    else ->
                                        "Mode Draf Nota 300: hanya mencatat timbangan & potongan karung. Potongan lanjutan, harga, dan pembelian/penjualan diisi oleh Admin."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    } else {
                    if (!isSidePanel && adaptive.useTwoColumnCards) {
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
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal,
                                        imeAction = ImeAction.Next
                                    ),
                                    textStyle = TabularNumericStyle.copy(fontSize = 14.sp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .bringIntoViewOnFocus()
                                        .testTag("deduction_value_input")
                                )
                            }

                            OutlinedTextField(
                                value = state.pricePerKgInput,
                                onValueChange = onPriceInputChange,
                                label = { Text("Harga / Kilo (Rp)") },
                                prefix = { Text("Rp ") },
                                isError = state.highlightPriceInput,
                                supportingText = if (state.highlightPriceInput) {
                                    { Text("Wajib isi harga per kilo", color = MaterialTheme.colorScheme.error) }
                                } else {
                                    null
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next
                                ),
                                visualTransformation = CurrencyVisualTransformation,
                                textStyle = TabularNumericStyle.copy(fontSize = 15.sp),
                                modifier = Modifier
                                    .weight(1f)
                                    .bringIntoViewOnFocus()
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
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next
                                ),
                                textStyle = TabularNumericStyle.copy(fontSize = 14.sp),
                                modifier = Modifier
                                    .weight(1f)
                                    .bringIntoViewOnFocus()
                                    .testTag("deduction_value_input")
                            )
                        }

                        val ntLayout = LocalWorkspaceLayout.current.menuSpec(MenuLayoutScope.NOTA_TIMBANG)
                        val ntPriceSpec = ntLayout.fieldSpec(MenuFieldRegistry.NT_PRICE_PER_KG)
                        val ntRoundingSpec = ntLayout.fieldSpec(MenuFieldRegistry.NT_ROUNDING)
                        val ntRoundingVisible = ntLayout.isFieldVisible(MenuFieldRegistry.NT_ROUNDING)
                        val ntPriceLabel = ntLayout.resolvedLabel(MenuFieldRegistry.NT_PRICE_PER_KG, "Harga / Kilo (Rp)")
                        val ntRoundingLabel = ntLayout.resolvedLabel(
                            MenuFieldRegistry.NT_ROUNDING,
                            "PEMBULATAN RIBUAN (NOTA KE NASABAH)"
                        )
                        val priceAndRoundingSideBySide = ntRoundingVisible && ntRoundingSpec.sameRowAsPrev

                        val renderNtPriceField: @Composable (Boolean) -> Unit = { compact ->
                            OutlinedTextField(
                                value = state.pricePerKgInput,
                                onValueChange = onPriceInputChange,
                                label = if (ntPriceLabel.isNotBlank()) ({ Text(ntPriceLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }) else null,
                                prefix = { Text("Rp ") },
                                isError = state.highlightPriceInput,
                                supportingText = if (state.highlightPriceInput) {
                                    { Text("Wajib isi harga", color = MaterialTheme.colorScheme.error) }
                                } else {
                                    null
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next
                                ),
                                visualTransformation = CurrencyVisualTransformation,
                                textStyle = TabularNumericStyle.copy(fontSize = if (compact) 14.sp else 15.sp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewOnFocus()
                                    .testTag("price_per_kg_input")
                            )
                        }

                        val renderNtRoundingBlock: @Composable (Boolean) -> Unit = { compact ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = if (state.needsRoundingWarning) {
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                } else {
                                    Color.Transparent
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (state.needsRoundingWarning) {
                                            Modifier.border(
                                                1.5.dp,
                                                MaterialTheme.colorScheme.secondary,
                                                MaterialTheme.shapes.medium
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                Column(
                                    modifier = if (state.needsRoundingWarning) Modifier.padding(8.dp) else Modifier,
                                    verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp)
                                ) {
                                    if (ntRoundingLabel.isNotBlank()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (state.needsRoundingWarning) {
                                                Icon(
                                                    imageVector = Icons.Filled.WarningAmber,
                                                    contentDescription = "Saran Pembulatan",
                                                    tint = MaterialTheme.colorScheme.secondary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                            Text(
                                                text = if (compact) ntRoundingLabel.take(18).uppercase() else ntRoundingLabel.uppercase(),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = if (state.needsRoundingWarning) FontWeight.Bold else FontWeight.Medium
                                                ),
                                                color = if (state.needsRoundingWarning) {
                                                    MaterialTheme.colorScheme.secondary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (state.needsRoundingWarning && !compact) {
                                        Text(
                                            text = "Total (${Formatters.formatRupiah(state.subtotalBeforeRounding)}) memiliki nominal ratusan/satuan rupiah. Pilih Bulat Bawah atau Bulat Atas — pilihan akan diingat otomatis di nota berikutnya.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        ThousandRoundingMode.entries.forEach { mode ->
                                            val lbl = if (compact) {
                                                when (mode) {
                                                    ThousandRoundingMode.NONE -> "Asli"
                                                    ThousandRoundingMode.DOWN -> "↓Bwh"
                                                    ThousandRoundingMode.UP -> "↑Ats"
                                                }
                                            } else mode.shortLabel
                                            FilterChip(
                                                selected = state.roundingMode == mode,
                                                onClick = { onRoundingModeChange(mode) },
                                                label = { Text(lbl, fontSize = 11.sp) },
                                                modifier = Modifier.testTag("nota_rounding_${mode.name.lowercase()}_chip")
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (priceAndRoundingSideBySide) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(modifier = Modifier.weight(ntPriceSpec.safeWidthPercent)) {
                                    renderNtPriceField(true)
                                }
                                Box(modifier = Modifier.weight(ntRoundingSpec.safeWidthPercent)) {
                                    renderNtRoundingBlock(true)
                                }
                            }
                        } else {
                            if (ntPriceSpec.safeWidthPercent >= 0.96f) {
                                renderNtPriceField(false)
                            } else {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Box(modifier = Modifier.weight(ntPriceSpec.safeWidthPercent)) {
                                        renderNtPriceField(true)
                                    }
                                    Spacer(modifier = Modifier.weight((1f - ntPriceSpec.safeWidthPercent).coerceAtLeast(0.05f)))
                                }
                            }
                        }
                    }

                    if (!LocalWorkspaceLayout.current.menuSpec(MenuLayoutScope.NOTA_TIMBANG).let {
                            it.isFieldVisible(MenuFieldRegistry.NT_ROUNDING) && it.fieldSpec(MenuFieldRegistry.NT_ROUNDING).sameRowAsPrev
                        } && LocalWorkspaceLayout.current.menuSpec(MenuLayoutScope.NOTA_TIMBANG).isFieldVisible(MenuFieldRegistry.NT_ROUNDING)
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Thousand rounding option (smart warning only when subtotal has sub-thousand digits)
                        val ntRoundLblStandalone = LocalWorkspaceLayout.current.menuSpec(MenuLayoutScope.NOTA_TIMBANG)
                            .resolvedLabel(MenuFieldRegistry.NT_ROUNDING, "PEMBULATAN RIBUAN (NOTA KE NASABAH)")
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (state.needsRoundingWarning) {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                            } else {
                                Color.Transparent
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (state.needsRoundingWarning) {
                                        Modifier.border(
                                            1.5.dp,
                                            MaterialTheme.colorScheme.secondary,
                                            MaterialTheme.shapes.medium
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            Column(
                                modifier = if (state.needsRoundingWarning) Modifier.padding(10.dp) else Modifier,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (ntRoundLblStandalone.isNotBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (state.needsRoundingWarning) {
                                            Icon(
                                                imageVector = Icons.Filled.WarningAmber,
                                                contentDescription = "Saran Pembulatan",
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Text(
                                            text = ntRoundLblStandalone.uppercase(),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (state.needsRoundingWarning) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (state.needsRoundingWarning) {
                                                MaterialTheme.colorScheme.secondary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                                if (state.needsRoundingWarning) {
                                    Text(
                                        text = "Total (${Formatters.formatRupiah(state.subtotalBeforeRounding)}) memiliki nominal ratusan/satuan rupiah. Pilih Bulat Bawah atau Bulat Atas — pilihan akan diingat otomatis di nota berikutnya.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    ThousandRoundingMode.entries.forEach { mode ->
                                        FilterChip(
                                            selected = state.roundingMode == mode,
                                            onClick = { onRoundingModeChange(mode) },
                                            label = { Text(mode.shortLabel, fontSize = 11.sp) },
                                            modifier = Modifier.testTag("nota_rounding_${mode.name.lowercase()}_chip")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (abs(state.roundingAdjustment) >= 0.5) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Subtotal Asli",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = Formatters.formatRupiah(state.subtotalBeforeRounding),
                                        style = TabularNumericStyle.copy(fontSize = 12.sp),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Pembulatan (${state.roundingMode.shortLabel})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    Text(
                                        text = Formatters.formatSignedRupiah(state.roundingAdjustment),
                                        style = TabularNumericStyle.copy(fontSize = 12.sp),
                                        color = if (state.roundingAdjustment < 0.0) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Potong Saldo / Kasbon offset when seller has active positive (+) balance
                    if (availableBalanceOffset > 0.5 || state.balanceOffset > 0.5) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                                    MaterialTheme.shapes.medium
                                )
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "POTONG SALDO / KASBON",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    if (availableBalanceOffset > 0.5) {
                                        Text(
                                            text = "Tersedia: +${Formatters.formatRupiah(availableBalanceOffset)}",
                                            style = TabularNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = state.balanceOffsetInput,
                                        onValueChange = onBalanceOffsetChange,
                                        label = { Text("Nominal Potong Saldo") },
                                        prefix = { Text("Rp ") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Decimal,
                                            imeAction = ImeAction.Next
                                        ),
                                        visualTransformation = CurrencyVisualTransformation,
                                        textStyle = TabularNumericStyle.copy(fontSize = 13.sp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .bringIntoViewOnFocus()
                                            .testTag("nota_balance_offset_input")
                                    )
                                    if (availableBalanceOffset > 0.5) {
                                        Button(
                                            onClick = onApplyMaxBalanceOffset,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("nota_apply_max_offset_button")
                                        ) {
                                            Text("Maks", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (state.balanceOffset > 0.5) {
                                        OutlinedButton(
                                            onClick = onClearBalanceOffset,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("nota_clear_offset_button")
                                        ) {
                                            Text("0", fontSize = 12.sp)
                                        }
                                    }
                                }
                                if (state.balanceOffset > 0.5) {
                                    Text(
                                        text = "Sisa dibayar tunai/bank: ${Formatters.formatRupiah(state.remainingAfterOffset)}",
                                        style = TabularNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }

                    // Mandatory explicit payment flow selection (no pre-selected default)
                    val paymentHighlight = state.highlightPaymentSelection
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (paymentHighlight) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                        } else {
                            Color.Transparent
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (paymentHighlight) {
                                    Modifier.border(
                                        2.dp,
                                        MaterialTheme.colorScheme.error,
                                        MaterialTheme.shapes.medium
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .testTag("nota_payment_selection_section")
                    ) {
                        Column(
                            modifier = if (paymentHighlight) Modifier.padding(10.dp) else Modifier,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (paymentHighlight) {
                                    Icon(
                                        imageVector = Icons.Filled.WarningAmber,
                                        contentDescription = "Wajib Pilih Pembayaran",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = if (paymentHighlight) {
                                        "WAJIB PILIH ALUR PEMBAYARAN KE PENJUAL"
                                    } else {
                                        "ALUR PEMBAYARAN KE PENJUAL (WAJIB PILIH)"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (paymentHighlight) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (paymentHighlight) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }

                            if (paymentHighlight) {
                                Text(
                                    text = "Pilih Lunas Tunai, Lunas Bank, Belum Bayar Penuh, atau ketik nominal bayar sebagian terlebih dahulu.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }

                            val allActiveAccounts = (accountSnapshot.cashAccounts + accountSnapshot.staffEceranAccounts + accountSnapshot.bankAccounts).map { it.account }
                            val displayDrafts = PaymentAllocationHelper.deriveDisplayDrafts(
                                explicitDrafts = state.paymentDrafts,
                                cashAmount = state.cashPaid,
                                bankAmount = state.bankPaid,
                                selectedCashAccountId = state.selectedCashAccountId,
                                selectedBankAccountId = state.selectedBankAccountId,
                                paymentSelection = state.paymentSelection,
                                allAccounts = allActiveAccounts,
                                idPrefix = "nota_dock"
                            )
                            val displayPaySummary = PaymentAllocationHelper.summarize(displayDrafts, state.remainingAfterOffset)

                            MultiAccountPaymentSection(
                                drafts = displayDrafts,
                                summary = displayPaySummary,
                                targetInvoiceAmount = state.remainingAfterOffset,
                                availableAccounts = allActiveAccounts,
                                isOutgoingPayment = true,
                                allowUnpaid = true,
                                unpaidLabel = "Belum Bayar Penuh (Sisa Utang)",
                                creditChipLabel = "Belum Bayar Penuh",
                                counterpartyBankTitle = "Rekening Tujuan Penjual (Bisa Diubah)",
                                counterpartyBankName = state.counterpartyBankName,
                                counterpartyAccountNumber = state.counterpartyAccountNumber,
                                counterpartyAccountHolder = state.counterpartyAccountHolder,
                                transferPreview = state.bankTransferDetail,
                                onCounterpartyBankChange = onCounterpartyBankChange,
                                onSelectFullCash = onPayFullCash,
                                onSelectFullBank = onPayFullBank,
                                onSelectUnpaid = onClearPayments,
                                onUpdateRowAccount = { idx, acc ->
                                    onUpdatePaymentRowAccount(idx, acc, allActiveAccounts)
                                },
                                onUpdateRowAmount = { idx, digits ->
                                    onUpdatePaymentRowAmount(idx, digits, allActiveAccounts)
                                },
                                onFillRowRemaining = { idx ->
                                    onFillPaymentRowRemaining(idx, allActiveAccounts)
                                },
                                onAddPaymentRow = { onAddPaymentRow(allActiveAccounts) },
                                onRemovePaymentRow = { idx ->
                                    onRemovePaymentRow(idx, allActiveAccounts)
                                },
                                explicitUnpaidSelected = state.paymentSelection == PaymentFlowSelection.NOT_FULLY_PAID,
                                isSelectionPending = state.paymentSelection == PaymentFlowSelection.UNSELECTED,
                                testTagPrefix = "nota_multi_pay"
                            )
                        }
                    }

                    if (state.totalPrice > 0.0) {
                        val offsetNote = if (state.balanceOffset > 0.5) {
                            " • Potong Saldo ${Formatters.formatRupiah(state.balanceOffset)}"
                        } else {
                            ""
                        }
                        val (statusBg, statusFg, statusLabel) = when {
                            state.overpaidAmount > 1.0 -> Triple(
                                MaterialTheme.colorScheme.errorContainer,
                                MaterialTheme.colorScheme.onErrorContainer,
                                "Pembayaran lebih ${Formatters.formatRupiah(state.overpaidAmount)} dari total harga"
                            )
                            !state.isPaymentFlowResolved -> Triple(
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                                MaterialTheme.colorScheme.onErrorContainer,
                                "Alur pembayaran belum dipilih — pilih Lunas Tunai, Lunas Bank, atau Belum Bayar Penuh"
                            )
                            state.unpaidAmount > 0.5 -> Triple(
                                MaterialTheme.colorScheme.errorContainer,
                                MaterialTheme.colorScheme.onErrorContainer,
                                "Belum Bayar Penuh (Sisa: −${Formatters.formatRupiah(state.unpaidAmount)})$offsetNote"
                            )
                            else -> Triple(
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.colorScheme.onPrimaryContainer,
                                "Status Pembayaran: Lunas$offsetNote"
                            )
                        }
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = statusBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = statusFg,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    }
                }
            }

            if (isWeighingOnlyMode && onSaveToWeighingRecordsClick != null) {
                Button(
                    onClick = onSaveToWeighingRecordsClick,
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
                        .testTag("save_weighing_record_primary_button")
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
                            contentDescription = "Simpan ke Riwayat Timbang",
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Simpan ke Riwayat Timbang", fontWeight = FontWeight.Bold)
                    }
                }
            } else if (isDraftOnlyMode) {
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
                    val draftButtonLabel = when {
                        state.editingStaffDraft != null -> "Simpan Perubahan"
                        state.isCompactThirtyMode -> "Simpan Draf Nota 30"
                        else -> "Simpan Draf Nota 300"
                    }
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
                            contentDescription = draftButtonLabel,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(draftButtonLabel, fontWeight = FontWeight.Bold)
                    }
                }
            } else if (onSendToSalesClick != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                contentDescription = "Kirim ke Penjualan",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Kirim ke Jual", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }

                    if (onSaveToWeighingRecordsClick != null) {
                        OutlinedButton(
                            onClick = onSaveToWeighingRecordsClick,
                            enabled = !state.isSaving,
                            shape = MaterialTheme.shapes.medium,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .testTag("save_weighing_record_secondary_button")
                        ) {
                            Text(
                                text = "Simpan ke Riwayat Timbang (Tanpa Buku Besar)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    if (onSaveToWeighingRecordsClick != null) {
                        OutlinedButton(
                            onClick = onSaveToWeighingRecordsClick,
                            enabled = !state.isSaving,
                            shape = MaterialTheme.shapes.medium,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .testTag("save_weighing_record_secondary_button")
                        ) {
                            Text(
                                text = "Simpan ke Riwayat Timbang (Tanpa Buku Besar)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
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
                        val rounding = CommodityRules.resolveRoundingBreakdown(
                            rawSubtotal = transaction.netWeightKg * transaction.pricePerKg,
                            finalTotal = transaction.totalPrice
                        )
                        if (rounding.hasRounding) {
                            Text(
                                text = "Subtotal: ${Formatters.formatRupiah(rounding.rawSubtotal)} | Pembulatan: ${Formatters.formatSignedRupiah(rounding.roundingAdjustment)}",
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
                            if (transaction.settledAmount > 0.5) add("Potong Saldo ${Formatters.formatRupiah(transaction.settledAmount)}")
                            if (transaction.cashPaid > 0.0) add("Tunai ${Formatters.formatRupiah(transaction.cashPaid)}")
                            if (transaction.bankPaid > 0.0) add("Bank ${Formatters.formatRupiah(transaction.bankPaid)}")
                            if (transaction.unpaidAmount > 0.0) add("Belum Bayar ${Formatters.formatRupiah(transaction.unpaidAmount)}")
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
    onFinishAndClear: () -> Unit,
    onKeepEditing: () -> Unit,
    wasEdit: Boolean = false,
    onEditSavedDraft: (() -> Unit)? = null
) {
    val kind = draft.resolvedDraftKind()
    val dialogTitle = when {
        wasEdit -> "Perubahan Nota Tersimpan"
        kind == StaffDraftKind.ECERAN -> "Nota Eceran Tersimpan!"
        kind == StaffDraftKind.NOTA_30 -> "Draf Nota 30 Tersimpan!"
        else -> "Draf Nota 300 Tersimpan!"
    }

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
                text = dialogTitle,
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
                            text = "${profile.businessName.ifBlank { "Nota Timbang" }} • ${kind.label}",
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
                        if (kind == StaffDraftKind.ECERAN) {
                            Text(
                                text = "Bruto ${Formatters.formatKg(draft.grossWeightKg)} | Netto ${Formatters.formatKg(draft.effectiveNetWeightKg())}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (draft.autoSackDeductionKg > 0.0) {
                                Text(
                                    text = "Pot. Kemasan: -${Formatters.formatKg(draft.autoSackDeductionKg)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            Text(
                                text = Formatters.formatRupiah(draft.totalPrice),
                                style = TabularNumericStyle.copy(fontSize = 18.sp),
                                color = MaterialTheme.colorScheme.primary
                            )
                            val paySummary = buildList {
                                if (draft.settledAmount > 0.5) add("Potong Saldo ${Formatters.formatRupiah(draft.settledAmount)}")
                                if (draft.cashPaid > 0.0) add("Tunai ${Formatters.formatRupiah(draft.cashPaid)}")
                                if (draft.bankPaid > 0.0) add("Bank ${Formatters.formatRupiah(draft.bankPaid)}")
                                if (draft.unpaidAmount > 0.0) add("Belum Bayar ${Formatters.formatRupiah(draft.unpaidAmount)}")
                            }.joinToString(" • ")
                            if (paySummary.isNotEmpty()) {
                                Text(
                                    text = paySummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (draft.unpaidAmount > 0.0) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        } else {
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
                    Text(
                        text = if (kind == StaffDraftKind.ECERAN) {
                            "Print Nota (RawBT / Print Service)"
                        } else {
                            "Print Slip Timbang (RawBT / Print Service)"
                        },
                        fontWeight = FontWeight.Bold
                    )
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
                    Text(
                        text = if (kind == StaffDraftKind.ECERAN) {
                            "Bagikan Gambar Nota ke WhatsApp"
                        } else {
                            "Bagikan Gambar Slip ke WhatsApp"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }

                if (onEditSavedDraft != null && draft.canBeEditedByStaff()) {
                    OutlinedButton(
                        onClick = onEditSavedDraft,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("edit_saved_draft_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Edit Nota", fontWeight = FontWeight.SemiBold)
                    }
                }

                Button(
                    onClick = onFinishAndClear,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("finish_and_clear_draft_button")
                ) {
                    Text(
                        text = if (kind == StaffDraftKind.ECERAN) "Selesai & Nota Baru" else "Selesai & Timbang Baru",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {}
    )
}
