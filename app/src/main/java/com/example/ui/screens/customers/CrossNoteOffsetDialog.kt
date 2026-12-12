package com.example.ui.screens.customers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.CrossNoteOffsetEngine
import com.example.domain.CrossNoteOffsetPlan
import com.example.domain.Formatters
import com.example.domain.OffsettableNote
import com.example.ui.components.CurrencyVisualTransformation

/**
 * Interactive bidirectional "Potong Nota" modal allowing the user to partially or fully offset
 * an unpaid Payable note (e.g. Hasil Bumi Clove purchase) against an unpaid Receivable note
 * (e.g. Store Cement sale) for the same customer. Both notes record counterpart references
 * without touching Cash/Bank balances.
 */
@Composable
fun CrossNoteOffsetDialog(
    partyName: String,
    payableCandidates: List<OffsettableNote>,
    receivableCandidates: List<OffsettableNote>,
    isSaving: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmOffset: (CrossNoteOffsetPlan) -> Unit
) {
    var selectedPayableId by remember(payableCandidates) {
        mutableStateOf(payableCandidates.firstOrNull()?.id.orEmpty())
    }
    var selectedReceivableId by remember(receivableCandidates) {
        mutableStateOf(receivableCandidates.firstOrNull()?.id.orEmpty())
    }

    val selectedPayable = remember(payableCandidates, selectedPayableId) {
        payableCandidates.firstOrNull { it.id == selectedPayableId } ?: payableCandidates.firstOrNull()
    }
    val selectedReceivable = remember(receivableCandidates, selectedReceivableId) {
        receivableCandidates.firstOrNull { it.id == selectedReceivableId } ?: receivableCandidates.firstOrNull()
    }

    val maxAllowed = remember(selectedPayable, selectedReceivable) {
        if (selectedPayable != null && selectedReceivable != null) {
            CrossNoteOffsetEngine.maxOffsetAmount(selectedPayable, selectedReceivable)
        } else 0.0
    }

    var amountDigits by remember(selectedPayableId, selectedReceivableId) {
        mutableStateOf(
            if (maxAllowed > 0.5) kotlin.math.round(maxAllowed).toLong().toString() else ""
        )
    }
    var noteInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val parsedAmount = amountDigits.toDoubleOrNull() ?: 0.0

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 720.dp)
                .testTag("cross_note_offset_dialog"),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CompareArrows,
                                contentDescription = "Potong Nota",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Saling Potong Nota",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = partyName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = { if (!isSaving) onDismiss() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Potong sebagian atau lunas antara nota Utang Kita (mis. Cengkeh) dan Piutang Nasabah (mis. Belanja Semen). Otomatis tampil di cetakan kedua nota tanpa mengubah saldo Kas/Bank.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Section 1: Select Payable note (Utang Kita ke Nasabah)
                    Text(
                        text = "1. Pilih Nota Utang Kita (Hasil Bumi / Beli Stok)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    payableCandidates.forEach { item ->
                        val isSelected = item.id == selectedPayable?.id
                        OffsetCandidateRow(
                            item = item,
                            isSelected = isSelected,
                            accentColor = Color(0xFF047857),
                            onClick = {
                                selectedPayableId = item.id
                                errorText = null
                                if (selectedReceivable != null) {
                                    val newMax = CrossNoteOffsetEngine.maxOffsetAmount(item, selectedReceivable)
                                    amountDigits = if (newMax > 0.5) kotlin.math.round(newMax).toLong().toString() else ""
                                }
                            }
                        )
                    }

                    HorizontalDivider()

                    // Section 2: Select Receivable note (Piutang / Belanja Nasabah)
                    Text(
                        text = "2. Pilih Nota Piutang Nasabah (Belanja Toko / Jual)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFB45309)
                    )
                    receivableCandidates.forEach { item ->
                        val isSelected = item.id == selectedReceivable?.id
                        OffsetCandidateRow(
                            item = item,
                            isSelected = isSelected,
                            accentColor = Color(0xFFD97706),
                            onClick = {
                                selectedReceivableId = item.id
                                errorText = null
                                if (selectedPayable != null) {
                                    val newMax = CrossNoteOffsetEngine.maxOffsetAmount(selectedPayable, item)
                                    amountDigits = if (newMax > 0.5) kotlin.math.round(newMax).toLong().toString() else ""
                                }
                            }
                        )
                    }

                    HorizontalDivider()

                    // Section 3: Offset Amount
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "3. Nominal Potong Nota",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedButton(
                            onClick = {
                                if (maxAllowed > 0.5) {
                                    amountDigits = kotlin.math.round(maxAllowed).toLong().toString()
                                    errorText = null
                                }
                            },
                            modifier = Modifier.testTag("offset_quick_max_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Maks (${Formatters.formatRupiah(maxAllowed)})", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    OutlinedTextField(
                        value = amountDigits,
                        onValueChange = { raw ->
                            amountDigits = raw.filter { it.isDigit() }.take(14)
                            errorText = null
                        },
                        label = { Text("Nominal Dipotong (Rp)") },
                        prefix = { Text("Rp ") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        visualTransformation = CurrencyVisualTransformation,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("offset_amount_input"),
                        shape = RoundedCornerShape(14.dp)
                    )

                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it.take(160) },
                        label = { Text("Catatan Potongan (Opsional)") },
                        placeholder = { Text("Mis. Potong belanja semen di nota cengkeh") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("offset_note_input"),
                        shape = RoundedCornerShape(14.dp)
                    )

                    // Live preview of remaining amounts on both notes
                    if (selectedPayable != null && selectedReceivable != null && parsedAmount > 0.5 && parsedAmount <= maxAllowed + 0.5) {
                        val payAfter = (selectedPayable.currentUnpaid - parsedAmount).coerceAtLeast(0.0).let { if (it <= 0.5) 0.0 else it }
                        val recAfter = (selectedReceivable.currentUnpaid - parsedAmount).coerceAtLeast(0.0).let { if (it <= 0.5) 0.0 else it }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Pratinjau Sisa Setelah Potong Nota:",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        text = selectedPayable.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (payAfter <= 0.5) "LUNAS" else "Sisa ${Formatters.formatRupiah(payAfter)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (payAfter <= 0.5) Color(0xFF15803D) else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        text = selectedReceivable.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (recAfter <= 0.5) "LUNAS" else "Sisa ${Formatters.formatRupiah(recAfter)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (recAfter <= 0.5) Color(0xFF15803D) else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    errorText?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { if (!isSaving) onDismiss() },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Batal")
                    }
                    Button(
                        onClick = {
                            val p = selectedPayable
                            val r = selectedReceivable
                            if (p == null || r == null) {
                                errorText = "Pilih kedua nota yang akan saling dipotong."
                                return@Button
                            }
                            val planResult = CrossNoteOffsetEngine.createPlan(
                                payable = p,
                                receivable = r,
                                requestedAmount = parsedAmount,
                                note = noteInput
                            )
                            planResult.onSuccess { plan ->
                                onConfirmOffset(plan)
                            }.onFailure { err ->
                                errorText = err.message ?: "Nominal potong nota tidak valid."
                            }
                        },
                        enabled = !isSaving && selectedPayable != null && selectedReceivable != null && parsedAmount > 0.5,
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp)
                            .testTag("offset_confirm_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("Terapkan Potong Nota", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun OffsetCandidateRow(
    item: OffsettableNote,
    isSelected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("offset_candidate_${item.id}"),
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) accentColor.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (isSelected) 1.8.dp else 1.dp,
            color = if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.ReceiptLong,
                contentDescription = null,
                tint = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.kind.badgeLabel} • ${item.subtitle}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Formatters.formatRupiah(item.currentUnpaid),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = accentColor
                )
                Text(
                    text = "Belum Lunas",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
