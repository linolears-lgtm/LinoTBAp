package com.example.ui.screens.customers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.example.data.model.DebtActionMode
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.PaymentMethod
import com.example.data.model.SalesTransaction
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.WeighingTransaction
import com.example.domain.CommodityRules
import com.example.domain.Formatters
import com.example.domain.MultiAccountFinancialSnapshot
import com.example.domain.NoteAllocationMode
import com.example.domain.PartyBalanceCalculator
import com.example.domain.PartyLedgerSummary
import com.example.domain.PlannedNoteAllocation
import com.example.domain.TransferDetailFormatter
import com.example.ui.components.CurrencyVisualTransformation
import com.example.ui.components.InlineSignedBalanceChip
import com.example.ui.components.KeyboardAwareFormDialog
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.screens.ledger.AccountPickerDropdown
import com.example.ui.theme.TabularNumericStyle
import kotlin.math.abs

@Composable
fun DebtMovementDialog(
    party: PartyLedgerSummary,
    allPurchases: List<WeighingTransaction>,
    allSales: List<SalesTransaction>,
    defaultActionMode: DebtActionMode,
    accountSnapshot: MultiAccountFinancialSnapshot = MultiAccountFinancialSnapshot(),
    allStorePurchases: List<StorePurchase> = emptyList(),
    allStoreSales: List<StoreSale> = emptyList(),
    defaultSourceModule: String = "HASIL_BUMI",
    onDismiss: () -> Unit,
    onSave: (DebtLedgerEntry, List<PlannedNoteAllocation>) -> Unit
) {
    var actionMode by remember(party.key, defaultActionMode) { mutableStateOf(defaultActionMode) }
    var selectedMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var selectedCashAccountId by remember(accountSnapshot.defaultCashAccount?.account?.id) {
        mutableStateOf(
            accountSnapshot.defaultCashAccount?.account?.id
                ?: accountSnapshot.cashAccounts.firstOrNull()?.account?.id.orEmpty()
        )
    }
    var selectedBankAccountId by remember(accountSnapshot.defaultBankAccount?.account?.id) {
        mutableStateOf(
            accountSnapshot.defaultBankAccount?.account?.id
                ?: accountSnapshot.bankAccounts.firstOrNull()?.account?.id.orEmpty()
        )
    }
    var counterpartyBankName by remember(party.key, party.savedContact?.bankName) {
        mutableStateOf(party.savedContact?.bankName.orEmpty())
    }
    var counterpartyAccountNumber by remember(party.key, party.savedContact?.bankAccountNumber) {
        mutableStateOf(party.savedContact?.bankAccountNumber.orEmpty())
    }
    var counterpartyAccountHolder by remember(party.key, party.savedContact?.bankAccountHolder) {
        mutableStateOf(
            party.savedContact?.bankAccountHolder?.ifBlank { party.name } ?: party.name
        )
    }
    var amountInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var allocationMode by remember { mutableStateOf(NoteAllocationMode.AUTO_OLDEST) }
    var selectedManualIds by remember(party.key) { mutableStateOf(setOf<String>()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val activeCashAccount = remember(accountSnapshot.cashAccounts, selectedCashAccountId) {
        accountSnapshot.cashAccounts.firstOrNull { it.account.id == selectedCashAccountId }
            ?: accountSnapshot.defaultCashAccount
            ?: accountSnapshot.cashAccounts.firstOrNull()
    }
    val activeBankAccount = remember(accountSnapshot.bankAccounts, selectedBankAccountId) {
        accountSnapshot.bankAccounts.firstOrNull { it.account.id == selectedBankAccountId }
            ?: accountSnapshot.defaultBankAccount
            ?: accountSnapshot.bankAccounts.firstOrNull()
    }
    val activeAccountLabel = if (selectedMethod == PaymentMethod.BANK) {
        activeBankAccount?.account?.name?.ifBlank { selectedMethod.label } ?: selectedMethod.label
    } else {
        activeCashAccount?.account?.name?.ifBlank { selectedMethod.label } ?: selectedMethod.label
    }
    val bankTransferDetail = remember(
        selectedMethod,
        actionMode,
        activeBankAccount,
        counterpartyBankName,
        counterpartyAccountNumber,
        counterpartyAccountHolder
    ) {
        if (selectedMethod != PaymentMethod.BANK) ""
        else if (actionMode == DebtActionMode.BAYAR) {
            TransferDetailFormatter.buildPurchaseTransferDetail(
                warehouseBank = activeBankAccount?.account,
                customerBankName = counterpartyBankName,
                customerAccountNumber = counterpartyAccountNumber,
                customerAccountHolder = counterpartyAccountHolder
            )
        } else {
            TransferDetailFormatter.buildSaleTransferDetail(
                warehouseBank = activeBankAccount?.account,
                customerBankName = counterpartyBankName,
                customerAccountNumber = counterpartyAccountNumber,
                customerAccountHolder = counterpartyAccountHolder
            )
        }
    }

    val unpaidCandidates = remember(party.key, actionMode, allPurchases, allSales, allStorePurchases, allStoreSales) {
        PartyBalanceCalculator.buildUnpaidNoteCandidates(
            party = party,
            actionMode = actionMode,
            purchases = allPurchases,
            sales = allSales,
            storePurchases = allStorePurchases,
            storeSales = allStoreSales
        )
    }

    // Keep manual selection initialized to all open notes when switching action mode
    LaunchedEffect(unpaidCandidates) {
        selectedManualIds = unpaidCandidates.map { it.noteId }.toSet()
    }

    val parsedAmount = remember(amountInput) { CommodityRules.parseDecimalInput(amountInput) }

    val allocationPlan = remember(
        actionMode,
        parsedAmount,
        party.netBalance,
        unpaidCandidates,
        allocationMode,
        selectedManualIds
    ) {
        PartyBalanceCalculator.computeNoteAllocationPlan(
            actionMode = actionMode,
            amount = parsedAmount,
            currentNetBalance = party.netBalance,
            candidates = unpaidCandidates,
            allocationMode = allocationMode,
            selectedManualIds = selectedManualIds
        )
    }

    val allocationById = remember(allocationPlan) {
        allocationPlan.allocations.associateBy { it.note.noteId }
    }

    // Quick "Lunas" fills the exact amount needed to clear selected notes (in manual mode) or net balance
    val quickFullAmount = remember(actionMode, party.netBalance, allocationMode, unpaidCandidates, selectedManualIds) {
        if (unpaidCandidates.isNotEmpty() && allocationMode == NoteAllocationMode.MANUAL) {
            unpaidCandidates
                .filter { it.noteId in selectedManualIds }
                .sumOf { it.currentUnpaid }
        } else {
            when (actionMode) {
                DebtActionMode.BAYAR -> if (party.netBalance < -0.5) abs(party.netBalance) else 0.0
                DebtActionMode.TERIMA -> if (party.netBalance > 0.5) party.netBalance else 0.0
            }
        }
    }

    val cs = MaterialTheme.colorScheme

    KeyboardAwareFormDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ReceiptLong,
                    contentDescription = null,
                    tint = cs.secondary,
                    modifier = Modifier.size(26.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Catat Bayar / Terima",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${party.name} (${party.contactType.shortBadge})",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Saldo saat ini:",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                        InlineSignedBalanceChip(netBalance = party.netBalance, fontSize = 11.sp)
                    }
                }
            }
        },
        buttons = {
            TextButton(onClick = onDismiss) { Text("Batal") }
            Button(
                onClick = {
                    val amount = CommodityRules.parseDecimalInput(amountInput)
                    if (amount <= 0.0) {
                        errorText = "Masukkan nominal lebih dari Rp 0."
                        return@Button
                    }
                    val storedType = PartyBalanceCalculator.resolveStoredEntryType(
                        actionMode = actionMode,
                        currentNetBalance = party.netBalance,
                        allocatedToNotesTotal = allocationPlan.totalAllocatedToNotes
                    )
                    val autoNote = noteInput.trim().ifBlank {
                        buildString {
                            if (allocationPlan.allocations.isNotEmpty()) {
                                val paidCount = allocationPlan.allocations.count { it.willBecomePaid }
                                append(
                                    if (paidCount == allocationPlan.allocations.size) {
                                        "Pelunasan $paidCount nota"
                                    } else {
                                        "Cicilan ${allocationPlan.allocations.size} nota"
                                    }
                                )
                                if (allocationPlan.excessAmount > 0.5) {
                                    append(
                                        if (actionMode == DebtActionMode.BAYAR) {
                                            " + Kasbon ${Formatters.formatRupiah(allocationPlan.excessAmount)}"
                                        } else {
                                            " + Titipan ${Formatters.formatRupiah(allocationPlan.excessAmount)}"
                                        }
                                    )
                                }
                            } else {
                                append(
                                    if (actionMode == DebtActionMode.BAYAR) {
                                        "Bayar keluar"
                                    } else {
                                        "Terima masuk"
                                    }
                                )
                            }
                        }.take(160)
                    }

                    val chosenAccount = if (selectedMethod == PaymentMethod.BANK) activeBankAccount else activeCashAccount
                    val resolvedSourceModule = when {
                        allocationPlan.allocations.isNotEmpty() && allocationPlan.allocations.all { it.note.isStoreModule } -> "TOKO_BARANG"
                        allocationPlan.allocations.isNotEmpty() && allocationPlan.allocations.none { it.note.isStoreModule } -> "HASIL_BUMI"
                        else -> defaultSourceModule
                    }
                    onSave(
                        DebtLedgerEntry(
                            contactType = party.contactType.name,
                            contactName = party.name,
                            entryType = storedType.name,
                            paymentMethod = selectedMethod.name,
                            accountId = chosenAccount?.account?.id.orEmpty(),
                            accountName = chosenAccount?.account?.name.orEmpty(),
                            bankTransferDetail = bankTransferDetail,
                            amount = amount,
                            entryDateMillis = System.currentTimeMillis(),
                            note = autoNote,
                            sourceModule = resolvedSourceModule
                        ),
                        allocationPlan.allocations
                    )
                },
                modifier = Modifier.testTag("save_debt_entry_button")
            ) {
                Text("Simpan", fontWeight = FontWeight.Bold)
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
                Text(
                    text = "PILIH AKSI MUTASI",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isBayarSelected = actionMode == DebtActionMode.BAYAR
                    val isTerimaSelected = actionMode == DebtActionMode.TERIMA

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isBayarSelected) cs.primaryContainer else cs.surfaceContainerHigh,
                        border = BorderStroke(
                            width = if (isBayarSelected) 2.dp else 1.dp,
                            color = if (isBayarSelected) cs.primary else cs.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                actionMode = DebtActionMode.BAYAR
                                errorText = null
                            }
                            .testTag("debt_action_bayar")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ArrowUpward,
                                    contentDescription = null,
                                    tint = if (isBayarSelected) cs.onPrimaryContainer else cs.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Bayar (+)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isBayarSelected) cs.onPrimaryContainer else cs.onSurface
                                )
                            }
                            Text(
                                text = "Uang keluar • Kas (−)",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (isBayarSelected) cs.onPrimaryContainer.copy(alpha = 0.85f) else cs.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isTerimaSelected) cs.errorContainer else cs.surfaceContainerHigh,
                        border = BorderStroke(
                            width = if (isTerimaSelected) 2.dp else 1.dp,
                            color = if (isTerimaSelected) cs.error else cs.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                actionMode = DebtActionMode.TERIMA
                                errorText = null
                            }
                            .testTag("debt_action_terima")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ArrowDownward,
                                    contentDescription = null,
                                    tint = if (isTerimaSelected) cs.onErrorContainer else cs.error,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Terima (−)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isTerimaSelected) cs.onErrorContainer else cs.onSurface
                                )
                            }
                            Text(
                                text = "Uang masuk • Kas (+)",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (isTerimaSelected) cs.onErrorContainer.copy(alpha = 0.85f) else cs.onSurfaceVariant
                            )
                        }
                    }
                }

                // Cash account selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedMethod == PaymentMethod.CASH,
                        onClick = { selectedMethod = PaymentMethod.CASH },
                        label = { Text("Kas Tunai", fontSize = 12.sp) },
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
                        label = { Text("Kas Bank", fontSize = 12.sp) },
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

                // Specific Cash or Bank Account selector
                if (selectedMethod == PaymentMethod.CASH && accountSnapshot.cashAccounts.isNotEmpty()) {
                    AccountPickerDropdown(
                        label = if (actionMode == DebtActionMode.BAYAR) "Keluar dari Akun Kas Tunai" else "Masuk ke Akun Kas Tunai",
                        accounts = accountSnapshot.cashAccounts,
                        selectedAccountId = activeCashAccount?.account?.id.orEmpty(),
                        onSelect = { selectedCashAccountId = it.account.id },
                        testTagPrefix = "debt_cash_account"
                    )
                } else if (selectedMethod == PaymentMethod.BANK) {
                    if (accountSnapshot.bankAccounts.isNotEmpty()) {
                        AccountPickerDropdown(
                            label = if (actionMode == DebtActionMode.BAYAR) "Rekening Bank Gudang (Pengirim)" else "Rekening Bank Gudang (Penerima)",
                            accounts = accountSnapshot.bankAccounts,
                            selectedAccountId = activeBankAccount?.account?.id.orEmpty(),
                            onSelect = { selectedBankAccountId = it.account.id },
                            testTagPrefix = "debt_bank_account"
                        )
                    }

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = cs.surfaceContainerHigh,
                        border = BorderStroke(1.dp, cs.tertiary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (actionMode == DebtActionMode.BAYAR) {
                                    "REKENING TUJUAN (${party.name.uppercase()})"
                                } else {
                                    "REKENING PENGIRIM (${party.name.uppercase()})"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.tertiary,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedTextField(
                                value = counterpartyBankName,
                                onValueChange = { counterpartyBankName = it.take(80) },
                                label = { Text("Nama Bank Lawan") },
                                placeholder = { Text("Contoh: BANK BRI / BNI / MANDIRI") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewOnFocus()
                                    .testTag("debt_counterparty_bank_name")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = counterpartyAccountNumber,
                                    onValueChange = { counterpartyAccountNumber = it.take(60) },
                                    label = { Text("No. Rekening") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    textStyle = TabularNumericStyle.copy(fontSize = 13.sp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .bringIntoViewOnFocus()
                                        .testTag("debt_counterparty_bank_number")
                                )
                                OutlinedTextField(
                                    value = counterpartyAccountHolder,
                                    onValueChange = { counterpartyAccountHolder = it.take(100) },
                                    label = { Text("Atas Nama") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .bringIntoViewOnFocus()
                                        .testTag("debt_counterparty_bank_holder")
                                )
                            }
                            if (bankTransferDetail.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = cs.tertiaryContainer.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Ket. Nota: $bankTransferDetail",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.error
                    )
                }

                OutlinedTextField(
                    value = amountInput,
                    onValueChange = {
                        amountInput = CommodityRules.sanitizeCurrencyInput(it, 15)
                        errorText = null
                    },
                    label = {
                        Text(if (actionMode == DebtActionMode.BAYAR) "Nominal Bayar (Rp) *" else "Nominal Terima (Rp) *")
                    },
                    prefix = { Text("Rp ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = CurrencyVisualTransformation,
                    textStyle = TabularNumericStyle.copy(fontSize = 16.sp),
                    trailingIcon = if (quickFullAmount > 0.5) {
                        {
                            TextButton(
                                onClick = {
                                    amountInput = Formatters.formatCurrencyForInput(quickFullAmount)
                                    errorText = null
                                },
                                modifier = Modifier.testTag("debt_quick_lunas_button")
                            ) {
                                Text("Lunas", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewOnFocus()
                        .testTag("debt_amount_input")
                )

                // Unpaid Note Allocation Panel (appears whenever open unpaid notes match direction)
                if (unpaidCandidates.isNotEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = cs.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, cs.outlineVariant, MaterialTheme.shapes.medium)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "SANDINGKAN KE NOTA BELUM LUNAS (${unpaidCandidates.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.secondary,
                                fontWeight = FontWeight.Bold
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                NoteAllocationMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = allocationMode == mode,
                                        onClick = { allocationMode = mode },
                                        label = { Text(mode.label, fontSize = 11.sp, maxLines = 1) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("debt_alloc_mode_${mode.name.lowercase()}")
                                    )
                                }
                            }

                            unpaidCandidates.forEach { note ->
                                val planned = allocationById[note.noteId]
                                val isChecked = if (allocationMode == NoteAllocationMode.AUTO_OLDEST) {
                                    planned != null
                                } else {
                                    note.noteId in selectedManualIds
                                }

                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (planned != null) {
                                        cs.primaryContainer.copy(alpha = 0.45f)
                                    } else {
                                        cs.surfaceContainerHigh
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (planned != null) cs.primary.copy(alpha = 0.6f) else cs.outlineVariant.copy(alpha = 0.6f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(enabled = allocationMode == NoteAllocationMode.MANUAL) {
                                            selectedManualIds = if (note.noteId in selectedManualIds) {
                                                selectedManualIds - note.noteId
                                            } else {
                                                selectedManualIds + note.noteId
                                            }
                                        }
                                        .testTag("debt_unpaid_note_${note.noteId}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = if (allocationMode == NoteAllocationMode.MANUAL) {
                                                { checked ->
                                                    selectedManualIds = if (checked) {
                                                        selectedManualIds + note.noteId
                                                    } else {
                                                        selectedManualIds - note.noteId
                                                    }
                                                }
                                            } else null,
                                            modifier = Modifier.size(28.dp)
                                        )

                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = if (note.isStoreModule) cs.tertiaryContainer else cs.secondaryContainer
                                                ) {
                                                    Text(
                                                        text = if (note.isStoreModule) "Toko" else "Hasil Bumi",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                                        color = if (note.isStoreModule) cs.onTertiaryContainer else cs.onSecondaryContainer,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                    )
                                                }
                                                Text(
                                                    text = "${Formatters.formatDateTime(note.dateMillis)} • ${note.commodityName}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            Text(
                                                text = "Sisa nota: ${Formatters.formatRupiah(note.currentUnpaid)}",
                                                style = TabularNumericStyle.copy(fontSize = 11.sp),
                                                color = cs.onSurfaceVariant
                                            )
                                            if (planned != null) {
                                                val statusText = if (planned.willBecomePaid) {
                                                    "Dipotong ${Formatters.formatRupiah(planned.allocatedAmount)} • AKAN LUNAS"
                                                } else {
                                                    "Dipotong ${Formatters.formatRupiah(planned.allocatedAmount)} • Sisa ${Formatters.formatRupiah(planned.remainingAfter)}"
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    if (planned.willBecomePaid) {
                                                        Icon(
                                                            imageVector = Icons.Filled.CheckCircle,
                                                            contentDescription = null,
                                                            tint = cs.primary,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                    }
                                                    Text(
                                                        text = statusText,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold
                                                        ),
                                                        color = if (planned.willBecomePaid) cs.onPrimaryContainer else cs.secondary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (parsedAmount > 0.5 && allocationPlan.excessAmount > 0.5) {
                                val excessBg = if (actionMode == DebtActionMode.BAYAR) cs.primaryContainer else cs.errorContainer
                                val excessFg = if (actionMode == DebtActionMode.BAYAR) cs.onPrimaryContainer else cs.onErrorContainer
                                val excessDesc = if (actionMode == DebtActionMode.BAYAR) {
                                    "Kelebihan +${Formatters.formatRupiah(allocationPlan.excessAmount)} → otomatis masuk Piutang / Kasbon (+)"
                                } else {
                                    "Kelebihan −${Formatters.formatRupiah(allocationPlan.excessAmount)} → otomatis masuk Utang Kita / Titipan (−)"
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = excessBg,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = excessDesc,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = excessFg,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val infoBg = if (actionMode == DebtActionMode.BAYAR) cs.primaryContainer.copy(alpha = 0.65f) else cs.errorContainer.copy(alpha = 0.65f)
                    val infoFg = if (actionMode == DebtActionMode.BAYAR) cs.onPrimaryContainer else cs.onErrorContainer
                    val infoMessage = if (actionMode == DebtActionMode.BAYAR) {
                        if (party.contactType == ContactType.SUPPLIER) {
                            "Semua nota pembelian sudah lunas. Pembayaran ini otomatis menambah saldo (+) Piutang / Kasbon nasabah."
                        } else {
                            "Pembayaran keluar ini mengurangi utang/titipan kita atau menambah saldo (+) Piutang."
                        }
                    } else {
                        if (party.contactType == ContactType.BUYER) {
                            "Semua nota penjualan sudah lunas. Penerimaan ini otomatis masuk saldo (−) Utang Kita / Titipan Bos."
                        } else {
                            "Penerimaan masuk ini melunasi kasbon nasabah atau menambah saldo (−) Utang Kita."
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = infoBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = infoMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = infoFg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }

                // Live Before -> After Signed Balance Simulation
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, cs.outlineVariant, MaterialTheme.shapes.medium)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "SIMULASI PERUBAHAN SALDO (${activeAccountLabel.uppercase()})",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = cs.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            InlineSignedBalanceChip(
                                netBalance = allocationPlan.balanceBefore,
                                fontSize = 11.sp
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Menjadi",
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            InlineSignedBalanceChip(
                                netBalance = allocationPlan.balanceAfter,
                                fontSize = 11.sp
                            )
                        }
                        if (parsedAmount > 0.5) {
                            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                            val cashEffect = if (actionMode == DebtActionMode.BAYAR) {
                                "$activeAccountLabel berkurang ${Formatters.formatRupiah(parsedAmount)}"
                            } else {
                                "$activeAccountLabel bertambah ${Formatters.formatRupiah(parsedAmount)}"
                            }
                            Text(
                                text = cashEffect,
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it.take(160) },
                    label = { Text("Catatan Singkat (Opsional)") },
                    placeholder = {
                        Text(
                            if (actionMode == DebtActionMode.BAYAR) {
                                "Misal: Pelunasan nota / Kasbon panen"
                            } else {
                                "Misal: Transfer bos / Bayar kasbon"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewOnFocus()
                        .testTag("debt_note_input")
                )
        }
    }
}
