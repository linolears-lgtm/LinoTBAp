package com.example.ui.screens.customers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.data.model.DebtEntryType
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.PaymentMethod
import com.example.data.model.SyncedSale
import com.example.data.model.SyncedTransaction
import com.example.domain.CommodityRules
import com.example.domain.Formatters
import com.example.domain.PartyLedgerSummary
import com.example.ui.theme.TabularNumericStyle
import kotlin.math.roundToLong

@Composable
fun PartySummaryCard(
    party: PartyLedgerSummary,
    showRoleBadge: Boolean,
    highlightMode: PartyHighlightMode,
    isSelected: Boolean = false,
    onCardClick: () -> Unit,
    onRecordMovementClick: () -> Unit
) {
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .border(if (isSelected) 2.dp else 1.dp, borderColor, MaterialTheme.shapes.large)
            .clickable(onClick = onCardClick)
            .testTag("party_card_${party.contactType.name}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = party.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (showRoleBadge) {
                            val badgeColor = if (party.contactType == ContactType.SUPPLIER) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.tertiary
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = badgeColor.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = party.contactType.shortBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = badgeColor,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    if (party.address.isNotBlank() || party.phone.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (party.address.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.LocationOn,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = party.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (party.phone.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Phone,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = party.phone,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = if (party.savedContact == null) {
                                "Dari transaksi • Ketuk untuk lengkapi desa/telepon"
                            } else {
                                "${party.transactionCount} nota tercatat"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                when (highlightMode) {
                    PartyHighlightMode.RECEIVABLE_ONLY -> {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "PIUTANG",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = Formatters.formatRupiah(party.currentReceivable),
                                style = TabularNumericStyle.copy(fontSize = 15.sp),
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    PartyHighlightMode.PAYABLE_ONLY -> {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "UTANG KITA",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = Formatters.formatRupiah(party.currentPayable),
                                style = TabularNumericStyle.copy(fontSize = 15.sp),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    PartyHighlightMode.BOTH -> {
                        if (party.currentReceivable <= 0.5 && party.currentPayable <= 0.5) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            ) {
                                Text(
                                    text = "Lunas",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (highlightMode == PartyHighlightMode.BOTH &&
                (party.currentReceivable > 0.5 || party.currentPayable > 0.5)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (party.currentReceivable > 0.5) {
                        BalanceMiniChip(
                            label = "Piutang",
                            value = Formatters.formatRupiah(party.currentReceivable),
                            accent = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (party.currentPayable > 0.5) {
                        BalanceMiniChip(
                            label = "Utang Kita",
                            value = Formatters.formatRupiah(party.currentPayable),
                            accent = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${party.transactionCount} nota • ${party.debtEntryCount} cicilan/kasbon",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = onRecordMovementClick,
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("party_quick_debt_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.SwapHoriz,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Bayar / Kasbon", fontSize = 11.sp)
                }
            }
        }
    }
}

enum class PartyHighlightMode {
    BOTH,
    RECEIVABLE_ONLY,
    PAYABLE_ONLY
}

@Composable
private fun BalanceMiniChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = accent.copy(alpha = 0.12f),
        modifier = modifier.border(1.dp, accent.copy(alpha = 0.35f), MaterialTheme.shapes.small)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = TabularNumericStyle.copy(fontSize = 12.sp),
                color = accent,
                maxLines = 1
            )
        }
    }
}

@Composable
fun CustomerCreateDialog(
    initialType: ContactType,
    onDismiss: () -> Unit,
    onSave: (CustomerContact) -> Unit
) {
    var selectedType by remember(initialType) { mutableStateOf(initialType) }
    var name by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var initialReceivableInput by remember { mutableStateOf("") }
    var initialPayableInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Catatan Customer", style = MaterialTheme.typography.titleLarge) },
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
                    ContactType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.label, fontSize = 11.sp, maxLines = 1) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("create_contact_type_${type.name}")
                        )
                    }
                }

                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(100)
                        errorText = null
                    },
                    label = { Text("Nama Langganan *") },
                    placeholder = { Text("Contoh: Pak Hasan / CV. Sumber Rempah") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contact_name_input")
                )

                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.take(160) },
                    label = { Text("Alamat / Desa (Opsional)") },
                    placeholder = { Text("Contoh: Desa Sukamaju") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contact_address_input")
                )

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.take(30) },
                    label = { Text("Nomor Telepon / WA (Opsional)") },
                    placeholder = { Text("08xxxxxxxxxx") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contact_phone_input")
                )

                OutlinedTextField(
                    value = initialReceivableInput,
                    onValueChange = { initialReceivableInput = CommodityRules.sanitizeDecimalString(it, 15) },
                    label = { Text("Saldo Piutang Awal (Orang Utang ke Kita)") },
                    prefix = { Text("Rp ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = TabularNumericStyle.copy(fontSize = 14.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contact_initial_receivable_input")
                )

                OutlinedTextField(
                    value = initialPayableInput,
                    onValueChange = { initialPayableInput = CommodityRules.sanitizeDecimalString(it, 15) },
                    label = { Text("Saldo Utang Awal (Kita Utang ke Orang)") },
                    prefix = { Text("Rp ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = TabularNumericStyle.copy(fontSize = 14.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contact_initial_payable_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        errorText = "Nama langganan wajib diisi."
                        return@Button
                    }
                    onSave(
                        CustomerContact(
                            contactType = selectedType.name,
                            name = trimmed,
                            address = address.trim(),
                            phone = phone.trim(),
                            initialReceivable = CommodityRules.parseDecimalInput(initialReceivableInput),
                            initialPayable = CommodityRules.parseDecimalInput(initialPayableInput)
                        )
                    )
                },
                modifier = Modifier.testTag("save_new_contact_button")
            ) {
                Text("Simpan", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerDetailDialog(
    party: PartyLedgerSummary,
    partyPurchases: List<SyncedTransaction>,
    partySales: List<SyncedSale>,
    partyDebtEntries: List<DebtLedgerEntry>,
    onDismiss: () -> Unit,
    onSaveProfile: (CustomerContact) -> Unit,
    onDeleteProfile: (CustomerContact) -> Unit,
    onOpenDebtMovement: () -> Unit,
    onOpenPurchaseDetail: (SyncedTransaction) -> Unit,
    onOpenSaleDetail: (SyncedSale) -> Unit,
    onDeleteDebtEntry: (DebtLedgerEntry) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var name by remember(party.key, party.name) { mutableStateOf(party.name) }
    var address by remember(party.key, party.address) { mutableStateOf(party.address) }
    var phone by remember(party.key, party.phone) { mutableStateOf(party.phone) }
    var initialReceivableInput by remember(party.key, party.initialReceivable) {
        mutableStateOf(
            if (party.initialReceivable > 0.0) party.initialReceivable.roundToLong().toString() else ""
        )
    }
    var initialPayableInput by remember(party.key, party.initialPayable) {
        mutableStateOf(
            if (party.initialPayable > 0.0) party.initialPayable.roundToLong().toString() else ""
        )
    }
    var errorText by remember(party.key) { mutableStateOf<String?>(null) }

    val totalHistoryCount = partyPurchases.size + partySales.size + partyDebtEntries.size

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = party.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = party.contactType.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Profil & Saldo", fontSize = 12.sp) },
                        modifier = Modifier.testTag("customer_detail_tab_profile")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Riwayat ($totalHistoryCount)", fontSize = 12.sp) },
                        modifier = Modifier.testTag("customer_detail_tab_history")
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (selectedTab == 0) {
                        // Balance Breakdown Summary Card
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "RINGKASAN SALDO SAAT INI",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                BalanceRow(
                                    label = "Sisa Piutang (Orang Utang ke Kita)",
                                    value = Formatters.formatRupiah(party.currentReceivable),
                                    accent = MaterialTheme.colorScheme.secondary,
                                    bold = true
                                )
                                if (party.initialReceivable > 0.5 || party.transactionReceivable > 0.5 ||
                                    party.totalKasbonGiven > 0.5 || party.totalReceivablePaid > 0.5
                                ) {
                                    Text(
                                        text = "Awal ${Formatters.formatRupiah(party.initialReceivable)} + Nota ${Formatters.formatRupiah(party.transactionReceivable)} + Kasbon ${Formatters.formatRupiah(party.totalKasbonGiven)} − Bayar ${Formatters.formatRupiah(party.totalReceivablePaid)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                                BalanceRow(
                                    label = "Sisa Utang Kita (Kita Utang ke Orang)",
                                    value = Formatters.formatRupiah(party.currentPayable),
                                    accent = MaterialTheme.colorScheme.error,
                                    bold = true
                                )
                                if (party.initialPayable > 0.5 || party.transactionPayable > 0.5 ||
                                    party.totalLoanReceived > 0.5 || party.totalPayablePaid > 0.5
                                ) {
                                    Text(
                                        text = "Awal ${Formatters.formatRupiah(party.initialPayable)} + Nota ${Formatters.formatRupiah(party.transactionPayable)} + Pinjaman ${Formatters.formatRupiah(party.totalLoanReceived)} − Bayar ${Formatters.formatRupiah(party.totalPayablePaid)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Spacer(modifier = Modifier.height(2.dp))
                                Button(
                                    onClick = onOpenDebtMovement,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondary,
                                        contentColor = MaterialTheme.colorScheme.onSecondary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .testTag("detail_record_debt_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SwapHoriz,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Catat Cicilan / Kasbon (Kas Tunai/Bank)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }

                        Text(
                            text = "EDIT PROFIL & SALDO AWAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (errorText != null) {
                            Text(
                                text = errorText.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        OutlinedTextField(
                            value = name,
                            onValueChange = {
                                name = it.take(100)
                                errorText = null
                            },
                            label = { Text("Nama Langganan") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_contact_name_input")
                        )
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it.take(160) },
                            label = { Text("Alamat / Desa") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_contact_address_input")
                        )
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it.take(30) },
                            label = { Text("Nomor Telepon / WA") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_contact_phone_input")
                        )
                        OutlinedTextField(
                            value = initialReceivableInput,
                            onValueChange = { initialReceivableInput = CommodityRules.sanitizeDecimalString(it, 15) },
                            label = { Text("Saldo Piutang Awal (Rp)") },
                            prefix = { Text("Rp ") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = TabularNumericStyle.copy(fontSize = 14.sp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_contact_receivable_input")
                        )
                        OutlinedTextField(
                            value = initialPayableInput,
                            onValueChange = { initialPayableInput = CommodityRules.sanitizeDecimalString(it, 15) },
                            label = { Text("Saldo Utang Awal (Rp)") },
                            prefix = { Text("Rp ") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = TabularNumericStyle.copy(fontSize = 14.sp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_contact_payable_input")
                        )
                    } else {
                        // Filtered Transaction & Debt History for ONLY this customer's name
                        if (totalHistoryCount == 0) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Belum ada riwayat nota maupun cicilan/kasbon untuk ${party.name}.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        } else {
                            if (partyPurchases.isNotEmpty()) {
                                Text(
                                    text = "RIWAYAT NOTA PEMBELIAN (${partyPurchases.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                partyPurchases.forEach { synced ->
                                    val tx = synced.transaction
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MaterialTheme.shapes.medium)
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                                            .clickable { onOpenPurchaseDetail(synced) }
                                            .testTag("customer_history_purchase_item")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${tx.commodityName} • Netto ${Formatters.formatKg(tx.netWeightKg)}",
                                                    style = MaterialTheme.typography.titleSmall
                                                )
                                                Text(
                                                    text = "${Formatters.formatDateTime(tx.transactionDateMillis)} • Ketuk untuk lihat / print",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = Formatters.formatRupiah(tx.totalPrice),
                                                    style = TabularNumericStyle.copy(fontSize = 13.sp),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                if (tx.unpaidAmount > 0.5) {
                                                    Text(
                                                        text = "Utang ${Formatters.formatRupiah(tx.unpaidAmount)}",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (partySales.isNotEmpty()) {
                                Text(
                                    text = "RIWAYAT NOTA PENJUALAN (${partySales.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                                partySales.forEach { synced ->
                                    val sale = synced.sale
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MaterialTheme.shapes.medium)
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                                            .clickable { onOpenSaleDetail(synced) }
                                            .testTag("customer_history_sale_item")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${sale.commodityName} • ${Formatters.formatKg(sale.actualSoldKg)}",
                                                    style = MaterialTheme.typography.titleSmall
                                                )
                                                Text(
                                                    text = "${Formatters.formatDateTime(sale.saleDateMillis)} • Ketuk untuk lihat / print",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = Formatters.formatRupiah(sale.totalRevenue),
                                                    style = TabularNumericStyle.copy(fontSize = 13.sp),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                if (sale.unpaidAmount > 0.5) {
                                                    Text(
                                                        text = "Piutang ${Formatters.formatRupiah(sale.unpaidAmount)}",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                        color = MaterialTheme.colorScheme.secondary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (partyDebtEntries.isNotEmpty()) {
                                Text(
                                    text = "RIWAYAT CICILAN & KASBON (${partyDebtEntries.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                partyDebtEntries.forEach { entry ->
                                    val type = entry.resolvedEntryType()
                                    val method = entry.resolvedPaymentMethod()
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${type.shortLabel} (${method.label})",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (type.affectsReceivable) {
                                                        MaterialTheme.colorScheme.secondary
                                                    } else {
                                                        MaterialTheme.colorScheme.error
                                                    }
                                                )
                                                Text(
                                                    text = buildString {
                                                        append(Formatters.formatDateShort(entry.entryDateMillis))
                                                        if (entry.note.isNotBlank()) {
                                                            append(" • ")
                                                            append(entry.note)
                                                        }
                                                    },
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                text = Formatters.formatRupiah(entry.amount),
                                                style = TabularNumericStyle.copy(fontSize = 13.sp),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            IconButton(
                                                onClick = { onDeleteDebtEntry(entry) },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.DeleteOutline,
                                                    contentDescription = "Hapus Mutasi",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(18.dp)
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
        },
        confirmButton = {
            if (selectedTab == 0) {
                Button(
                    onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isEmpty()) {
                            errorText = "Nama langganan wajib diisi."
                            return@Button
                        }
                        val existing = party.savedContact
                        val updated = (existing ?: CustomerContact()).copy(
                            contactType = party.contactType.name,
                            name = trimmed,
                            address = address.trim(),
                            phone = phone.trim(),
                            initialReceivable = CommodityRules.parseDecimalInput(initialReceivableInput),
                            initialPayable = CommodityRules.parseDecimalInput(initialPayableInput)
                        )
                        onSaveProfile(updated)
                    },
                    modifier = Modifier.testTag("save_edit_contact_button")
                ) {
                    Text("Simpan Profil", fontWeight = FontWeight.Bold)
                }
            } else {
                TextButton(onClick = onDismiss) { Text("Tutup") }
            }
        },
        dismissButton = {
            if (selectedTab == 0 && party.savedContact != null) {
                Row {
                    TextButton(
                        onClick = { onDeleteProfile(party.savedContact) },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Hapus")
                    }
                    TextButton(onClick = onDismiss) { Text("Batal") }
                }
            } else if (selectedTab == 0) {
                TextButton(onClick = onDismiss) { Text("Tutup") }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerDetailPane(
    party: PartyLedgerSummary,
    partyPurchases: List<SyncedTransaction>,
    partySales: List<SyncedSale>,
    partyDebtEntries: List<DebtLedgerEntry>,
    onSaveProfile: (CustomerContact) -> Unit,
    onDeleteProfile: (CustomerContact) -> Unit,
    onOpenDebtMovement: () -> Unit,
    onOpenPurchaseDetail: (SyncedTransaction) -> Unit,
    onOpenSaleDetail: (SyncedSale) -> Unit,
    onDeleteDebtEntry: (DebtLedgerEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var name by remember(party.key, party.name) { mutableStateOf(party.name) }
    var address by remember(party.key, party.address) { mutableStateOf(party.address) }
    var phone by remember(party.key, party.phone) { mutableStateOf(party.phone) }
    var initialReceivableInput by remember(party.key, party.initialReceivable) {
        mutableStateOf(
            if (party.initialReceivable > 0.0) party.initialReceivable.roundToLong().toString() else ""
        )
    }
    var initialPayableInput by remember(party.key, party.initialPayable) {
        mutableStateOf(
            if (party.initialPayable > 0.0) party.initialPayable.roundToLong().toString() else ""
        )
    }
    var errorText by remember(party.key) { mutableStateOf<String?>(null) }

    val totalHistoryCount = partyPurchases.size + partySales.size + partyDebtEntries.size

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxSize()
            .testTag("customer_detail_pane")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = party.name,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = party.contactType.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                if (party.savedContact != null) {
                    IconButton(
                        onClick = { onDeleteProfile(party.savedContact) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("pane_delete_contact_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus Profil Langganan",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Profil & Saldo", fontSize = 12.sp) },
                    modifier = Modifier.testTag("customer_detail_tab_profile")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Riwayat ($totalHistoryCount)", fontSize = 12.sp) },
                    modifier = Modifier.testTag("customer_detail_tab_history")
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (selectedTab == 0) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "RINGKASAN SALDO SAAT INI",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            BalanceRow(
                                label = "Sisa Piutang (Orang Utang ke Kita)",
                                value = Formatters.formatRupiah(party.currentReceivable),
                                accent = MaterialTheme.colorScheme.secondary,
                                bold = true
                            )
                            if (party.initialReceivable > 0.5 || party.transactionReceivable > 0.5 ||
                                party.totalKasbonGiven > 0.5 || party.totalReceivablePaid > 0.5
                            ) {
                                Text(
                                    text = "Awal ${Formatters.formatRupiah(party.initialReceivable)} + Nota ${Formatters.formatRupiah(party.transactionReceivable)} + Kasbon ${Formatters.formatRupiah(party.totalKasbonGiven)} − Bayar ${Formatters.formatRupiah(party.totalReceivablePaid)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                            BalanceRow(
                                label = "Sisa Utang Kita (Kita Utang ke Orang)",
                                value = Formatters.formatRupiah(party.currentPayable),
                                accent = MaterialTheme.colorScheme.error,
                                bold = true
                            )
                            if (party.initialPayable > 0.5 || party.transactionPayable > 0.5 ||
                                party.totalLoanReceived > 0.5 || party.totalPayablePaid > 0.5
                            ) {
                                Text(
                                    text = "Awal ${Formatters.formatRupiah(party.initialPayable)} + Nota ${Formatters.formatRupiah(party.transactionPayable)} + Pinjaman ${Formatters.formatRupiah(party.totalLoanReceived)} − Bayar ${Formatters.formatRupiah(party.totalPayablePaid)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(modifier = Modifier.height(2.dp))
                            Button(
                                onClick = onOpenDebtMovement,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("detail_record_debt_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SwapHoriz,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Catat Cicilan / Kasbon (Kas Tunai/Bank)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }

                    Text(
                        text = "EDIT PROFIL & SALDO AWAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (errorText != null) {
                        Text(
                            text = errorText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it.take(100)
                            errorText = null
                        },
                        label = { Text("Nama Langganan") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_contact_name_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it.take(160) },
                            label = { Text("Alamat / Desa") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("edit_contact_address_input")
                        )
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it.take(30) },
                            label = { Text("Nomor Telepon / WA") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("edit_contact_phone_input")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = initialReceivableInput,
                            onValueChange = { initialReceivableInput = CommodityRules.sanitizeDecimalString(it, 15) },
                            label = { Text("Saldo Piutang Awal (Rp)") },
                            prefix = { Text("Rp ") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = TabularNumericStyle.copy(fontSize = 14.sp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("edit_contact_receivable_input")
                        )
                        OutlinedTextField(
                            value = initialPayableInput,
                            onValueChange = { initialPayableInput = CommodityRules.sanitizeDecimalString(it, 15) },
                            label = { Text("Saldo Utang Awal (Rp)") },
                            prefix = { Text("Rp ") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = TabularNumericStyle.copy(fontSize = 14.sp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("edit_contact_payable_input")
                        )
                    }

                    Button(
                        onClick = {
                            val trimmed = name.trim()
                            if (trimmed.isEmpty()) {
                                errorText = "Nama langganan wajib diisi."
                                return@Button
                            }
                            val existing = party.savedContact
                            val updated = (existing ?: CustomerContact()).copy(
                                contactType = party.contactType.name,
                                name = trimmed,
                                address = address.trim(),
                                phone = phone.trim(),
                                initialReceivable = CommodityRules.parseDecimalInput(initialReceivableInput),
                                initialPayable = CommodityRules.parseDecimalInput(initialPayableInput)
                            )
                            onSaveProfile(updated)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_edit_contact_button")
                    ) {
                        Text("Simpan Perubahan Profil", fontWeight = FontWeight.Bold)
                    }
                } else {
                    if (totalHistoryCount == 0) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Belum ada riwayat nota maupun cicilan/kasbon untuk ${party.name}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        if (partyPurchases.isNotEmpty()) {
                            Text(
                                text = "RIWAYAT NOTA PEMBELIAN (${partyPurchases.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            partyPurchases.forEach { synced ->
                                val tx = synced.transaction
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.medium)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                                        .clickable { onOpenPurchaseDetail(synced) }
                                        .testTag("customer_history_purchase_item")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${tx.commodityName} • Netto ${Formatters.formatKg(tx.netWeightKg)}",
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = "${Formatters.formatDateTime(tx.transactionDateMillis)} • Ketuk untuk lihat / print",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = Formatters.formatRupiah(tx.totalPrice),
                                                style = TabularNumericStyle.copy(fontSize = 13.sp),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            if (tx.unpaidAmount > 0.5) {
                                                Text(
                                                    text = "Utang ${Formatters.formatRupiah(tx.unpaidAmount)}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (partySales.isNotEmpty()) {
                            Text(
                                text = "RIWAYAT NOTA PENJUALAN (${partySales.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            partySales.forEach { synced ->
                                val sale = synced.sale
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.medium)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                                        .clickable { onOpenSaleDetail(synced) }
                                        .testTag("customer_history_sale_item")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${sale.commodityName} • ${Formatters.formatKg(sale.actualSoldKg)}",
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = "${Formatters.formatDateTime(sale.saleDateMillis)} • Ketuk untuk lihat / print",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = Formatters.formatRupiah(sale.totalRevenue),
                                                style = TabularNumericStyle.copy(fontSize = 13.sp),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (sale.unpaidAmount > 0.5) {
                                                Text(
                                                    text = "Piutang ${Formatters.formatRupiah(sale.unpaidAmount)}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.secondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (partyDebtEntries.isNotEmpty()) {
                            Text(
                                text = "RIWAYAT CICILAN & KASBON (${partyDebtEntries.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            partyDebtEntries.forEach { entry ->
                                val type = entry.resolvedEntryType()
                                val method = entry.resolvedPaymentMethod()
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${type.shortLabel} (${method.label})",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (type.affectsReceivable) {
                                                    MaterialTheme.colorScheme.secondary
                                                } else {
                                                    MaterialTheme.colorScheme.error
                                                }
                                            )
                                            Text(
                                                text = buildString {
                                                    append(Formatters.formatDateShort(entry.entryDateMillis))
                                                    if (entry.note.isNotBlank()) {
                                                        append(" • ")
                                                        append(entry.note)
                                                    }
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = Formatters.formatRupiah(entry.amount),
                                            style = TabularNumericStyle.copy(fontSize = 13.sp),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        IconButton(
                                            onClick = { onDeleteDebtEntry(entry) },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Hapus Mutasi",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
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
    }
}

@Composable
fun DebtMovementDialog(
    party: PartyLedgerSummary,
    defaultEntryType: DebtEntryType,
    onDismiss: () -> Unit,
    onSave: (DebtLedgerEntry) -> Unit
) {
    var selectedType by remember(party.key, defaultEntryType) { mutableStateOf(defaultEntryType) }
    var selectedMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var amountInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val quickFullAmount = when (selectedType) {
        DebtEntryType.RECEIVE_RECEIVABLE -> party.currentReceivable
        DebtEntryType.PAY_PAYABLE -> party.currentPayable
        else -> 0.0
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.ReceiptLong,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Column {
                Text("Catat Cicilan / Kasbon", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "${party.name} (${party.contactType.shortBadge})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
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
                Text(
                    text = "JENIS MUTASI",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedType == DebtEntryType.RECEIVE_RECEIVABLE,
                            onClick = { selectedType = DebtEntryType.RECEIVE_RECEIVABLE },
                            label = { Text("Bayar Piutang", fontSize = 11.sp) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("debt_type_receive_receivable")
                        )
                        FilterChip(
                            selected = selectedType == DebtEntryType.GIVE_KASBON,
                            onClick = { selectedType = DebtEntryType.GIVE_KASBON },
                            label = { Text("Beri Kasbon", fontSize = 11.sp) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("debt_type_give_kasbon")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedType == DebtEntryType.PAY_PAYABLE,
                            onClick = { selectedType = DebtEntryType.PAY_PAYABLE },
                            label = { Text("Bayar Utang", fontSize = 11.sp) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("debt_type_pay_payable")
                        )
                        FilterChip(
                            selected = selectedType == DebtEntryType.RECEIVE_LOAN,
                            onClick = { selectedType = DebtEntryType.RECEIVE_LOAN },
                            label = { Text("Terima Pinjaman", fontSize = 11.sp) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("debt_type_receive_loan")
                        )
                    }
                }

                // Live explanation banner
                val effectText = when (selectedType) {
                    DebtEntryType.RECEIVE_RECEIVABLE -> "Piutang berkurang • ${selectedMethod.label} BERTAMBAH"
                    DebtEntryType.GIVE_KASBON -> "Piutang bertambah • ${selectedMethod.label} BERKURANG"
                    DebtEntryType.PAY_PAYABLE -> "Utang kita berkurang • ${selectedMethod.label} BERKURANG"
                    DebtEntryType.RECEIVE_LOAN -> "Utang kita bertambah • ${selectedMethod.label} BERTAMBAH"
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = effectText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selectedType.isCashInflow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }

                Text(
                    text = "SUMBER / TUJUAN KAS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedMethod == PaymentMethod.CASH,
                        onClick = { selectedMethod = PaymentMethod.CASH },
                        label = { Text("Kas Tunai") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Payments,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("debt_method_cash")
                    )
                    FilterChip(
                        selected = selectedMethod == PaymentMethod.BANK,
                        onClick = { selectedMethod = PaymentMethod.BANK },
                        label = { Text("Kas Bank") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.AccountBalance,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("debt_method_bank")
                    )
                }

                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                OutlinedTextField(
                    value = amountInput,
                    onValueChange = {
                        amountInput = CommodityRules.sanitizeDecimalString(it, 15)
                        errorText = null
                    },
                    label = { Text("Nominal (Rp) *") },
                    prefix = { Text("Rp ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = TabularNumericStyle.copy(fontSize = 16.sp),
                    trailingIcon = if (quickFullAmount > 0.5) {
                        {
                            TextButton(
                                onClick = {
                                    amountInput = quickFullAmount.roundToLong().toString()
                                    errorText = null
                                }
                            ) {
                                Text("Lunas", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debt_amount_input")
                )

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it.take(160) },
                    label = { Text("Catatan Singkat (Opsional)") },
                    placeholder = { Text("Misal: Cicilan tahap 1 / Panjar panen") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debt_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = CommodityRules.parseDecimalInput(amountInput)
                    if (amount <= 0.0) {
                        errorText = "Masukkan nominal lebih dari Rp 0."
                        return@Button
                    }
                    onSave(
                        DebtLedgerEntry(
                            contactType = party.contactType.name,
                            contactName = party.name,
                            entryType = selectedType.name,
                            paymentMethod = selectedMethod.name,
                            amount = amount,
                            entryDateMillis = System.currentTimeMillis(),
                            note = noteInput.trim()
                        )
                    )
                },
                modifier = Modifier.testTag("save_debt_entry_button")
            ) {
                Text("Simpan Mutasi", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun BalanceRow(
    label: String,
    value: String,
    accent: Color,
    bold: Boolean = false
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
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = TabularNumericStyle.copy(
                fontSize = if (bold) 14.sp else 12.sp,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
            ),
            color = accent
        )
    }
}
