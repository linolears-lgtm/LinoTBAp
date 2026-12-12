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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.SwapHoriz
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.SyncedSale
import com.example.data.model.SyncedTransaction
import com.example.domain.CommodityRules
import com.example.domain.Formatters
import com.example.domain.PartyLedgerSummary
import com.example.ui.components.CurrencyVisualTransformation
import com.example.ui.components.KeyboardAwareFormDialog
import com.example.ui.components.MutationDirectionBadge
import com.example.ui.components.NetBalancePill
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.theme.TabularNumericStyle
import kotlin.math.abs

enum class PartyHighlightMode {
    BOTH,
    RECEIVABLE_ONLY,
    PAYABLE_ONLY
}

@Composable
fun PartySummaryCard(
    party: PartyLedgerSummary,
    showRoleBadge: Boolean,
    highlightMode: PartyHighlightMode,
    isSelected: Boolean = false,
    overrideNetBalance: Double? = null,
    overrideEntryCount: Int? = null,
    onCardClick: () -> Unit,
    onRecordMovementClick: () -> Unit,
    onEditProfileClick: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    val borderColor = if (isSelected) cs.primary else cs.outlineVariant
    val containerColor = if (isSelected) {
        cs.primaryContainer.copy(alpha = 0.25f)
    } else {
        cs.surfaceContainer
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
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = party.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (showRoleBadge) {
                            val badgeColor = if (party.contactType == ContactType.SUPPLIER) {
                                cs.primary
                            } else {
                                cs.tertiary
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

                    val displayCount = overrideEntryCount ?: (party.transactionCount + party.debtEntryCount)
                    Text(
                        text = if (displayCount > 0) {
                            "$displayCount riwayat • Ketuk nama untuk lihat riwayat"
                        } else {
                            "Ketuk nama untuk lihat riwayat transaksi"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Single high-contrast signed balance pill (+ green Piutang, − red Utang Kita, neutral Lunas)
                val displayNet = when {
                    overrideNetBalance != null -> overrideNetBalance
                    highlightMode == PartyHighlightMode.RECEIVABLE_ONLY -> party.currentReceivable
                    highlightMode == PartyHighlightMode.PAYABLE_ONLY -> -party.currentPayable
                    else -> party.netBalance
                }
                NetBalancePill(
                    netBalance = displayNet,
                    amountFontSize = 13.sp,
                    compactZeroAsBadgeOnly = true
                )
            }

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.55f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onEditProfileClick != null) {
                    OutlinedButton(
                        onClick = onEditProfileClick,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("party_edit_profile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit Profil",
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit Profil", fontSize = 11.sp, maxLines = 1)
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                OutlinedButton(
                    onClick = onRecordMovementClick,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp),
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
                    Text("Bayar / Terima", fontSize = 11.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun InitialSignedBalanceEditor(
    isPositiveInitial: Boolean,
    amountInput: String,
    onDirectionChange: (Boolean) -> Unit,
    onAmountChange: (String) -> Unit,
    testTagPrefix: String
) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "SALDO AWAL (OPSIONAL)",
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isPositiveInitial) cs.primaryContainer else cs.surfaceContainerHigh,
                border = BorderStroke(
                    width = if (isPositiveInitial) 1.5.dp else 1.dp,
                    color = if (isPositiveInitial) cs.primary else cs.outlineVariant
                ),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onDirectionChange(true) }
                    .testTag("${testTagPrefix}_initial_plus")
            ) {
                Text(
                    text = "+ Piutang Awal",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (isPositiveInitial) cs.onPrimaryContainer else cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (!isPositiveInitial) cs.errorContainer else cs.surfaceContainerHigh,
                border = BorderStroke(
                    width = if (!isPositiveInitial) 1.5.dp else 1.dp,
                    color = if (!isPositiveInitial) cs.error else cs.outlineVariant
                ),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onDirectionChange(false) }
                    .testTag("${testTagPrefix}_initial_minus")
            ) {
                Text(
                    text = "− Utang Awal",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (!isPositiveInitial) cs.onErrorContainer else cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                )
            }
        }

        OutlinedTextField(
            value = amountInput,
            onValueChange = { onAmountChange(CommodityRules.sanitizeCurrencyInput(it, 15)) },
            label = {
                Text(
                    if (isPositiveInitial) {
                        "Nominal Piutang Awal (+) (Orang Utang ke Kita)"
                    } else {
                        "Nominal Utang Awal (−) (Kita Utang ke Orang)"
                    }
                )
            },
            prefix = { Text(if (isPositiveInitial) "+Rp " else "−Rp ") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            visualTransformation = CurrencyVisualTransformation,
            textStyle = TabularNumericStyle.copy(fontSize = 14.sp),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("${testTagPrefix}_initial_amount_input")
        )
    }
}

@Composable
private fun CustomerBankEditorSection(
    bankName: String,
    accountNumber: String,
    accountHolder: String,
    onBankNameChange: (String) -> Unit,
    onAccountNumberChange: (String) -> Unit,
    onAccountHolderChange: (String) -> Unit,
    testTagPrefix: String
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = cs.surfaceContainerHigh,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.8f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AccountBalance,
                    contentDescription = null,
                    tint = cs.tertiary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "REKENING BANK UTAMA (OPSIONAL)",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.tertiary,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "Otomatis tampil di keterangan transfer nota saat pembayaran metode Bank (tetap bisa diubah saat buat nota).",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = cs.onSurfaceVariant
            )
            OutlinedTextField(
                value = bankName,
                onValueChange = { onBankNameChange(it.take(80)) },
                label = { Text("Nama Bank") },
                placeholder = { Text("Contoh: BANK BRI / BANK BNI / MANDIRI") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewOnFocus()
                    .testTag("${testTagPrefix}_bank_name_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = accountNumber,
                    onValueChange = { onAccountNumberChange(it.take(60)) },
                    label = { Text("No. Rekening") },
                    placeholder = { Text("2139128") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = TabularNumericStyle.copy(fontSize = 14.sp),
                    modifier = Modifier
                        .weight(1f)
                        .bringIntoViewOnFocus()
                        .testTag("${testTagPrefix}_bank_number_input")
                )
                OutlinedTextField(
                    value = accountHolder,
                    onValueChange = { onAccountHolderChange(it.take(100)) },
                    label = { Text("Atas Nama") },
                    placeholder = { Text("BUDI") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .bringIntoViewOnFocus()
                        .testTag("${testTagPrefix}_bank_holder_input")
                )
            }
        }
    }
}

@Composable
fun CustomerCreateDialog(
    initialType: ContactType,
    existingContacts: List<CustomerContact> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (CustomerContact) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isVoiceEnabled = remember(context) {
        com.example.util.SecureKeyStore(context).isVoiceAssistantEnabled()
    }
    var selectedType by remember(initialType) { mutableStateOf(initialType) }
    var name by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var bankName by remember { mutableStateOf("") }
    var bankAccountNumber by remember { mutableStateOf("") }
    var bankAccountHolder by remember { mutableStateOf("") }
    var voiceAlias by remember { mutableStateOf("") }
    var voiceSignature by remember { mutableStateOf("") }
    var isPositiveInitial by remember { mutableStateOf(true) }
    var initialAmountInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val similarityWarning = remember(name, voiceAlias, voiceSignature, existingContacts) {
        com.example.domain.CustomerSimilarityGuard.checkSimilarity(
            candidateName = name,
            candidateVoiceAlias = voiceAlias,
            candidateAcousticVector = com.example.domain.CustomerSimilarityGuard.parseAcousticSignature(voiceSignature),
            existingContacts = existingContacts
        )
    }

    KeyboardAwareFormDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Catatan Customer", style = MaterialTheme.typography.titleLarge) },
        buttons = {
            TextButton(onClick = onDismiss) { Text("Batal") }
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        errorText = "Nama langganan wajib diisi."
                        return@Button
                    }
                    if (isVoiceEnabled && voiceSignature.isBlank()) {
                        errorText = "Mode Suara aktif: wajib menekan 'Rekam Panggilan Suara Nasabah' terlebih dahulu."
                        return@Button
                    }
                    if (isVoiceEnabled && similarityWarning != null) {
                        errorText = similarityWarning.message
                        return@Button
                    }
                    val parsedInitial = CommodityRules.parseDecimalInput(initialAmountInput)
                    onSave(
                        CustomerContact(
                            contactType = selectedType.name,
                            name = trimmed,
                            address = address.trim(),
                            phone = phone.trim(),
                            bankName = bankName.trim(),
                            bankAccountNumber = bankAccountNumber.trim(),
                            bankAccountHolder = bankAccountHolder.trim(),
                            voiceAlias = voiceAlias.trim(),
                            voiceSignature = voiceSignature.trim(),
                            initialReceivable = if (isPositiveInitial) parsedInitial else 0.0,
                            initialPayable = if (!isPositiveInitial) parsedInitial else 0.0
                        )
                    )
                },
                modifier = Modifier.testTag("save_new_contact_button")
            ) {
                Text("Simpan", fontWeight = FontWeight.Bold)
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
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
                    .bringIntoViewOnFocus()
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
                    .bringIntoViewOnFocus()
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
                    .bringIntoViewOnFocus()
                    .testTag("contact_phone_input")
            )

            CustomerVoiceCalibrationSection(
                isVoiceFeatureEnabled = isVoiceEnabled,
                voiceAlias = voiceAlias,
                voiceSignature = voiceSignature,
                similarityWarning = similarityWarning,
                onVoiceAliasChange = {
                    voiceAlias = it
                    errorText = null
                },
                onVoiceSignatureCaptured = {
                    voiceSignature = it
                    errorText = null
                },
                testTagPrefix = "contact"
            )

            CustomerBankEditorSection(
                bankName = bankName,
                accountNumber = bankAccountNumber,
                accountHolder = bankAccountHolder,
                onBankNameChange = { bankName = it },
                onAccountNumberChange = { bankAccountNumber = it },
                onAccountHolderChange = { bankAccountHolder = it },
                testTagPrefix = "contact"
            )

            InitialSignedBalanceEditor(
                isPositiveInitial = isPositiveInitial,
                amountInput = initialAmountInput,
                onDirectionChange = { isPositiveInitial = it },
                onAmountChange = { initialAmountInput = it },
                testTagPrefix = "contact"
            )
        }
    }
}

@Composable
private fun PartyBalanceOverviewCard(
    party: PartyLedgerSummary,
    onOpenDebtMovement: () -> Unit,
    buttonHeightDp: Int = 44
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = cs.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, cs.outlineVariant, MaterialTheme.shapes.medium)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SALDO BERSIH SAAT INI",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                    Text(
                        text = when {
                            party.isReceivable -> "Orang berutang ke kita (Piutang/Kasbon)"
                            party.isPayable -> "Kita berutang ke orang (Utang/Titipan)"
                            else -> "Tidak ada sisa utang maupun piutang"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = cs.onSurfaceVariant
                    )
                }
                NetBalancePill(
                    netBalance = party.netBalance,
                    amountFontSize = 14.sp
                )
            }

            if (party.unpaidNoteCount > 0) {
                Text(
                    text = "Nota belum lunas: ${party.unpaidNoteCount} nota (${Formatters.formatRupiah(party.openUnpaidNoteTotal)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.secondary
                )
            }

            val initialNet = party.initialReceivable - party.initialPayable
            if (abs(initialNet) > 0.5 || party.totalBayarOut > 0.5 || party.totalTerimaIn > 0.5) {
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                Text(
                    text = buildString {
                        if (abs(initialNet) > 0.5) {
                            append("Awal ${Formatters.formatSignedRupiah(initialNet)} • ")
                        }
                        append("Bayar (+) ${Formatters.formatRupiah(party.totalBayarOut)}")
                        append(" • Terima (−) ${Formatters.formatRupiah(party.totalTerimaIn)}")
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = cs.onSurfaceVariant
                )
            }

            Button(
                onClick = onOpenDebtMovement,
                colors = ButtonDefaults.buttonColors(
                    containerColor = cs.secondary,
                    contentColor = cs.onSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(buttonHeightDp.dp)
                    .testTag("detail_record_debt_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.SwapHoriz,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Catat Bayar / Terima (Kas Tunai/Bank)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun PartyHistoryTabContent(
    party: PartyLedgerSummary,
    partyPurchases: List<SyncedTransaction>,
    partySales: List<SyncedSale>,
    partyDebtEntries: List<DebtLedgerEntry>,
    onOpenPurchaseDetail: (SyncedTransaction) -> Unit,
    onOpenSaleDetail: (SyncedSale) -> Unit,
    onOpenDebtEntryDetail: (DebtLedgerEntry) -> Unit,
    onDeleteDebtEntry: (DebtLedgerEntry) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val noteCount = partyPurchases.size + partySales.size
    val financeCount = partyDebtEntries.size
    var historySubTab by remember(party.key) { mutableIntStateOf(0) }

    // Separated sub-tabs: Riwayat Nota vs Riwayat Keuangan
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = historySubTab == 0,
            onClick = { historySubTab = 0 },
            label = { Text("Riwayat Nota ($noteCount)", fontSize = 12.sp, maxLines = 1) },
            modifier = Modifier
                .weight(1f)
                .testTag("customer_history_subtab_notes")
        )
        FilterChip(
            selected = historySubTab == 1,
            onClick = { historySubTab = 1 },
            label = { Text("Riwayat Keuangan ($financeCount)", fontSize = 12.sp, maxLines = 1) },
            modifier = Modifier
                .weight(1f)
                .testTag("customer_history_subtab_finance")
        )
    }

    if (historySubTab == 0) {
        if (noteCount == 0) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = cs.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Belum ada riwayat nota untuk ${party.name}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
            return
        }

        if (partyPurchases.isNotEmpty()) {
            Text(
                text = "RIWAYAT NOTA PEMBELIAN (${partyPurchases.size})",
                style = MaterialTheme.typography.labelSmall,
                color = cs.primary
            )
            partyPurchases.forEach { synced ->
                val tx = synced.transaction
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = cs.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .border(1.dp, cs.outlineVariant, MaterialTheme.shapes.medium)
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
                                color = cs.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = Formatters.formatRupiah(tx.totalPrice),
                                style = TabularNumericStyle.copy(fontSize = 13.sp),
                                color = cs.onSurface
                            )
                            if (tx.unpaidAmount > 0.5) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = cs.errorContainer
                                ) {
                                    Text(
                                        text = "Belum Lunas −${Formatters.formatRupiah(tx.unpaidAmount)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                        color = cs.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = cs.surfaceContainerHighest
                                ) {
                                    Text(
                                        text = if (tx.settledAmount > 0.5) "Lunas (Potong/Cicil)" else "Lunas",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                        color = cs.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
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
                color = cs.tertiary
            )
            partySales.forEach { synced ->
                val sale = synced.sale
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = cs.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .border(1.dp, cs.outlineVariant, MaterialTheme.shapes.medium)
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
                                color = cs.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = Formatters.formatRupiah(sale.totalRevenue),
                                style = TabularNumericStyle.copy(fontSize = 13.sp),
                                color = cs.onSurface
                            )
                            if (sale.unpaidAmount > 0.5) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = cs.primaryContainer
                                ) {
                                    Text(
                                        text = "Belum Lunas +${Formatters.formatRupiah(sale.unpaidAmount)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                        color = cs.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = cs.surfaceContainerHighest
                                ) {
                                    Text(
                                        text = if (sale.settledAmount > 0.5) "Lunas (Potong/Cicil)" else "Lunas",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                        color = cs.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        if (partyDebtEntries.isEmpty()) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = cs.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Belum ada riwayat keuangan (Bayar / Terima) untuk ${party.name}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
            return
        }

        Text(
            text = "RIWAYAT KEUANGAN — KETUK UNTUK BUKTI BAYAR / TERIMA",
            style = MaterialTheme.typography.labelSmall,
            color = cs.secondary
        )
        partyDebtEntries.forEach { entry ->
            val type = entry.resolvedEntryType()
            val method = entry.resolvedPaymentMethod()
            val linkedCount = entry.parsedNoteAllocations().size
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = cs.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .border(1.dp, cs.outlineVariant.copy(alpha = 0.7f), MaterialTheme.shapes.medium)
                    .clickable { onOpenDebtEntryDetail(entry) }
                    .testTag("customer_history_finance_item_${entry.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MutationDirectionBadge(isBayar = type.isBayar)
                            Text(
                                text = entry.accountName.ifBlank { method.label },
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (linkedCount > 0) cs.secondaryContainer else cs.surfaceContainerHighest
                            ) {
                                Text(
                                    text = if (linkedCount > 0) "Tertaut $linkedCount Nota" else "Tanda Kirim/Terima",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                    color = if (linkedCount > 0) cs.onSecondaryContainer else cs.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (entry.bankTransferDetail.isNotBlank()) {
                            Text(
                                text = entry.bankTransferDetail,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = cs.tertiary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = buildString {
                                append(Formatters.formatDateTime(entry.entryDateMillis))
                                if (entry.note.isNotBlank()) {
                                    append(" • ")
                                    append(entry.note)
                                }
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = cs.onSurfaceVariant
                        )
                    }
                    Text(
                        text = if (type.isBayar) {
                            "+${Formatters.formatRupiah(entry.amount)}"
                        } else {
                            "−${Formatters.formatRupiah(entry.amount)}"
                        },
                        style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        color = if (type.isBayar) cs.onPrimaryContainer else cs.onErrorContainer
                    )
                    IconButton(
                        onClick = { onDeleteDebtEntry(entry) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus Mutasi",
                            tint = cs.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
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
    onOpenDebtEntryDetail: (DebtLedgerEntry) -> Unit = {},
    onDeleteDebtEntry: (DebtLedgerEntry) -> Unit
) {
    val initialNet = party.initialReceivable - party.initialPayable
    var selectedTab by remember { mutableIntStateOf(0) }
    var name by remember(party.key, party.name) { mutableStateOf(party.name) }
    var address by remember(party.key, party.address) { mutableStateOf(party.address) }
    var phone by remember(party.key, party.phone) { mutableStateOf(party.phone) }
    var bankName by remember(party.key, party.savedContact?.bankName) {
        mutableStateOf(party.savedContact?.bankName.orEmpty())
    }
    var bankAccountNumber by remember(party.key, party.savedContact?.bankAccountNumber) {
        mutableStateOf(party.savedContact?.bankAccountNumber.orEmpty())
    }
    var bankAccountHolder by remember(party.key, party.savedContact?.bankAccountHolder) {
        mutableStateOf(party.savedContact?.bankAccountHolder.orEmpty())
    }
    var isPositiveInitial by remember(party.key, initialNet) { mutableStateOf(initialNet >= 0.0) }
    var initialAmountInput by remember(party.key, initialNet) {
        mutableStateOf(Formatters.formatCurrencyForInput(abs(initialNet)))
    }
    var errorText by remember(party.key) { mutableStateOf<String?>(null) }

    val totalHistoryCount = partyPurchases.size + partySales.size + partyDebtEntries.size

    KeyboardAwareFormDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            }
        },
        buttons = {
            if (selectedTab == 0 && party.savedContact != null) {
                TextButton(
                    onClick = { onDeleteProfile(party.savedContact) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Hapus")
                }
            }
            TextButton(onClick = onDismiss) { Text(if (selectedTab == 0) "Batal" else "Tutup") }
            if (selectedTab == 0) {
                Button(
                    onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isEmpty()) {
                            errorText = "Nama langganan wajib diisi."
                            return@Button
                        }
                        val parsedInitial = CommodityRules.parseDecimalInput(initialAmountInput)
                        val existing = party.savedContact
                        val updated = (existing ?: CustomerContact()).copy(
                            contactType = party.contactType.name,
                            name = trimmed,
                            address = address.trim(),
                            phone = phone.trim(),
                            bankName = bankName.trim(),
                            bankAccountNumber = bankAccountNumber.trim(),
                            bankAccountHolder = bankAccountHolder.trim(),
                            initialReceivable = if (isPositiveInitial) parsedInitial else 0.0,
                            initialPayable = if (!isPositiveInitial) parsedInitial else 0.0
                        )
                        onSaveProfile(updated)
                    },
                    modifier = Modifier.testTag("save_edit_contact_button")
                ) {
                    Text("Simpan Profil", fontWeight = FontWeight.Bold)
                }
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectedTab == 0) {
                PartyBalanceOverviewCard(
                    party = party,
                    onOpenDebtMovement = onOpenDebtMovement,
                    buttonHeightDp = 44
                )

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
                        .bringIntoViewOnFocus()
                        .testTag("edit_contact_name_input")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.take(160) },
                    label = { Text("Alamat / Desa") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewOnFocus()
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
                        .bringIntoViewOnFocus()
                        .testTag("edit_contact_phone_input")
                )
                CustomerBankEditorSection(
                    bankName = bankName,
                    accountNumber = bankAccountNumber,
                    accountHolder = bankAccountHolder,
                    onBankNameChange = { bankName = it },
                    onAccountNumberChange = { bankAccountNumber = it },
                    onAccountHolderChange = { bankAccountHolder = it },
                    testTagPrefix = "edit_contact"
                )
                InitialSignedBalanceEditor(
                    isPositiveInitial = isPositiveInitial,
                    amountInput = initialAmountInput,
                    onDirectionChange = { isPositiveInitial = it },
                    onAmountChange = { initialAmountInput = it },
                    testTagPrefix = "edit_contact"
                )
            } else {
                PartyHistoryTabContent(
                    party = party,
                    partyPurchases = partyPurchases,
                    partySales = partySales,
                    partyDebtEntries = partyDebtEntries,
                    onOpenPurchaseDetail = onOpenPurchaseDetail,
                    onOpenSaleDetail = onOpenSaleDetail,
                    onOpenDebtEntryDetail = onOpenDebtEntryDetail,
                    onDeleteDebtEntry = onDeleteDebtEntry
                )
            }
        }
    }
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
    onOpenDebtEntryDetail: (DebtLedgerEntry) -> Unit = {},
    onDeleteDebtEntry: (DebtLedgerEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val initialNet = party.initialReceivable - party.initialPayable
    var selectedTab by remember { mutableIntStateOf(0) }
    var name by remember(party.key, party.name) { mutableStateOf(party.name) }
    var address by remember(party.key, party.address) { mutableStateOf(party.address) }
    var phone by remember(party.key, party.phone) { mutableStateOf(party.phone) }
    var bankName by remember(party.key, party.savedContact?.bankName) {
        mutableStateOf(party.savedContact?.bankName.orEmpty())
    }
    var bankAccountNumber by remember(party.key, party.savedContact?.bankAccountNumber) {
        mutableStateOf(party.savedContact?.bankAccountNumber.orEmpty())
    }
    var bankAccountHolder by remember(party.key, party.savedContact?.bankAccountHolder) {
        mutableStateOf(party.savedContact?.bankAccountHolder.orEmpty())
    }
    var isPositiveInitial by remember(party.key, initialNet) { mutableStateOf(initialNet >= 0.0) }
    var initialAmountInput by remember(party.key, initialNet) {
        mutableStateOf(Formatters.formatCurrencyForInput(abs(initialNet)))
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
                    PartyBalanceOverviewCard(
                        party = party,
                        onOpenDebtMovement = onOpenDebtMovement,
                        buttonHeightDp = 48
                    )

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
                            .bringIntoViewOnFocus()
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
                                .bringIntoViewOnFocus()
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
                                .bringIntoViewOnFocus()
                                .testTag("edit_contact_phone_input")
                        )
                    }

                    CustomerBankEditorSection(
                        bankName = bankName,
                        accountNumber = bankAccountNumber,
                        accountHolder = bankAccountHolder,
                        onBankNameChange = { bankName = it },
                        onAccountNumberChange = { bankAccountNumber = it },
                        onAccountHolderChange = { bankAccountHolder = it },
                        testTagPrefix = "pane_edit_contact"
                    )

                    InitialSignedBalanceEditor(
                        isPositiveInitial = isPositiveInitial,
                        amountInput = initialAmountInput,
                        onDirectionChange = { isPositiveInitial = it },
                        onAmountChange = { initialAmountInput = it },
                        testTagPrefix = "edit_contact"
                    )

                    Button(
                        onClick = {
                            val trimmed = name.trim()
                            if (trimmed.isEmpty()) {
                                errorText = "Nama langganan wajib diisi."
                                return@Button
                            }
                            val parsedInitial = CommodityRules.parseDecimalInput(initialAmountInput)
                            val existing = party.savedContact
                            val updated = (existing ?: CustomerContact()).copy(
                                contactType = party.contactType.name,
                                name = trimmed,
                                address = address.trim(),
                                phone = phone.trim(),
                                bankName = bankName.trim(),
                                bankAccountNumber = bankAccountNumber.trim(),
                                bankAccountHolder = bankAccountHolder.trim(),
                                initialReceivable = if (isPositiveInitial) parsedInitial else 0.0,
                                initialPayable = if (!isPositiveInitial) parsedInitial else 0.0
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
                    PartyHistoryTabContent(
                        party = party,
                        partyPurchases = partyPurchases,
                        partySales = partySales,
                        partyDebtEntries = partyDebtEntries,
                        onOpenPurchaseDetail = onOpenPurchaseDetail,
                        onOpenSaleDetail = onOpenSaleDetail,
                        onOpenDebtEntryDetail = onOpenDebtEntryDetail,
                        onDeleteDebtEntry = onDeleteDebtEntry
                    )
                }
            }
        }
    }
}
