package com.example.ui.screens.ledger

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AccountBalanceSummary
import com.example.data.model.CashJournalAccount
import com.example.data.model.CashJournalEntry
import com.example.data.model.CashJournalType
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialAccountType
import com.example.data.model.PaymentMethod
import com.example.domain.AccountBalanceCalculator
import com.example.domain.CommodityRules
import com.example.domain.Formatters
import com.example.domain.MultiAccountFinancialSnapshot
import com.example.ui.components.CurrencyVisualTransformation
import com.example.ui.components.KeyboardAwareFormDialog
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.theme.TabularNumericStyle
import java.util.Calendar

private val INCOME_OTHER_PRESETS = listOf(
    "Bunga Bank",
    "Bonus Bank",
    "Jasa Giro",
    "Cashback / Rabat",
    "Pemasukan Lain"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashJournalEntryDialog(
    existing: CashJournalEntry? = null,
    initialType: CashJournalType = CashJournalType.ACCOUNT_TRANSFER,
    initialAccount: PaymentMethod = PaymentMethod.CASH,
    currentCashBalance: Double,
    currentBankBalance: Double,
    accountSnapshot: MultiAccountFinancialSnapshot = MultiAccountFinancialSnapshot(),
    initialFromAccountId: String? = null,
    initialToAccountId: String? = null,
    onDismiss: () -> Unit,
    onSave: (CashJournalEntry) -> Unit
) {
    // Build effective active account list even when called without snapshot
    val activeAccounts = remember(accountSnapshot, currentCashBalance, currentBankBalance) {
        val fromSnapshot = (accountSnapshot.cashAccounts + accountSnapshot.bankAccounts + accountSnapshot.staffEceranAccounts)
            .distinctBy { it.account.id }
        if (fromSnapshot.isNotEmpty()) {
            fromSnapshot
        } else {
            listOf(
                AccountBalanceSummary(
                    account = FinancialAccount(
                        id = AccountBalanceCalculator.DEFAULT_CASH_ACCOUNT_ID,
                        name = "Kas Tunai Utama",
                        accountType = FinancialAccountType.CASH.name,
                        defaultQuickPay = true
                    ),
                    currentBalance = currentCashBalance
                ),
                AccountBalanceSummary(
                    account = FinancialAccount(
                        id = AccountBalanceCalculator.DEFAULT_BANK_ACCOUNT_ID,
                        name = "Kas Bank Utama",
                        accountType = FinancialAccountType.BANK.name,
                        bankName = "Kas Bank Utama",
                        defaultQuickPay = true
                    ),
                    currentBalance = currentBankBalance
                )
            )
        }
    }

    val defaultCash = remember(activeAccounts, accountSnapshot) {
        accountSnapshot.defaultCashAccount
            ?: activeAccounts.firstOrNull { it.account.resolvedType() == FinancialAccountType.CASH }
            ?: activeAccounts.first()
    }
    val defaultBank = remember(activeAccounts, accountSnapshot) {
        accountSnapshot.defaultBankAccount
            ?: activeAccounts.firstOrNull { it.account.resolvedType() == FinancialAccountType.BANK }
            ?: activeAccounts.last()
    }

    // Normalize legacy BANK_TO_CASH / CASH_TO_BANK to ACCOUNT_TRANSFER in the unified UI
    val initialNormalizedType = remember(existing, initialType) {
        val raw = existing?.resolvedEntryType() ?: initialType
        if (raw == CashJournalType.BANK_TO_CASH || raw == CashJournalType.CASH_TO_BANK) {
            CashJournalType.ACCOUNT_TRANSFER
        } else {
            raw
        }
    }

    var selectedType by remember(existing, initialNormalizedType) {
        mutableStateOf(initialNormalizedType)
    }

    var fromAccountId by remember(existing, initialType, initialFromAccountId, activeAccounts) {
        val initialId = when {
            existing != null && existing.fromAccountId.isNotBlank() -> existing.fromAccountId
            existing?.resolvedEntryType() == CashJournalType.BANK_TO_CASH -> defaultBank.account.id
            existing?.resolvedEntryType() == CashJournalType.CASH_TO_BANK -> defaultCash.account.id
            !initialFromAccountId.isNullOrBlank() -> initialFromAccountId
            initialType == CashJournalType.BANK_TO_CASH -> defaultBank.account.id
            initialType == CashJournalType.CASH_TO_BANK -> defaultCash.account.id
            initialAccount == PaymentMethod.BANK -> defaultBank.account.id
            else -> defaultCash.account.id
        }
        mutableStateOf(initialId)
    }

    var toAccountId by remember(existing, initialType, initialToAccountId, activeAccounts) {
        val initialId = when {
            existing != null && existing.toAccountId.isNotBlank() -> existing.toAccountId
            existing?.resolvedEntryType() == CashJournalType.BANK_TO_CASH -> defaultCash.account.id
            existing?.resolvedEntryType() == CashJournalType.CASH_TO_BANK -> defaultBank.account.id
            !initialToAccountId.isNullOrBlank() -> initialToAccountId
            initialType == CashJournalType.BANK_TO_CASH -> defaultCash.account.id
            initialType == CashJournalType.CASH_TO_BANK -> defaultBank.account.id
            initialType == CashJournalType.ACCOUNT_TRANSFER && fromAccountId == defaultCash.account.id -> defaultBank.account.id
            initialType == CashJournalType.ACCOUNT_TRANSFER -> defaultCash.account.id
            initialAccount == PaymentMethod.BANK -> defaultBank.account.id
            else -> defaultCash.account.id
        }
        mutableStateOf(initialId)
    }

    var singleAccountId by remember(existing, initialAccount, initialToAccountId, initialFromAccountId, activeAccounts) {
        val initId = when {
            existing != null && existing.toAccountId.isNotBlank() -> existing.toAccountId
            existing != null && existing.fromAccountId.isNotBlank() -> existing.fromAccountId
            existing != null && existing.resolvedAccount() == CashJournalAccount.BANK -> defaultBank.account.id
            !initialToAccountId.isNullOrBlank() -> initialToAccountId
            !initialFromAccountId.isNullOrBlank() -> initialFromAccountId
            initialAccount == PaymentMethod.BANK -> defaultBank.account.id
            else -> defaultCash.account.id
        }
        mutableStateOf(initId)
    }

    var incomeCategory by remember(existing) {
        mutableStateOf(existing?.incomeCategory?.ifBlank { "Bunga Bank" } ?: "Bunga Bank")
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

    val resolvedFromSummary = activeAccounts.firstOrNull { it.account.id == fromAccountId } ?: defaultCash
    val resolvedToSummary = activeAccounts.firstOrNull { it.account.id == toAccountId }
        ?: activeAccounts.firstOrNull { it.account.id != resolvedFromSummary.account.id }
        ?: defaultBank
    val resolvedSingleSummary = activeAccounts.firstOrNull { it.account.id == singleAccountId } ?: defaultCash

    val isTransfer = selectedType.isTransfer
    val isSingleOutflow = selectedType == CashJournalType.OWNER_DRAW || selectedType == CashJournalType.ADJUSTMENT_OUT
    val isValidTransferPair = !isTransfer || (resolvedFromSummary.account.id != resolvedToSummary.account.id)

    fun mapAccountScope(acc: FinancialAccount): CashJournalAccount = when (acc.resolvedType()) {
        FinancialAccountType.BANK -> CashJournalAccount.BANK
        FinancialAccountType.STAFF_ECERAN -> CashJournalAccount.STAFF_ECERAN
        FinancialAccountType.CASH -> CashJournalAccount.CASH
    }

    val previewEntry = remember(
        selectedType,
        resolvedFromSummary,
        resolvedToSummary,
        resolvedSingleSummary,
        parsedAmount,
        entryDateMillis,
        noteInput,
        incomeCategory,
        existing
    ) {
        when {
            isTransfer -> CashJournalEntry(
                id = existing?.id.orEmpty(),
                userId = existing?.userId.orEmpty(),
                entryDateMillis = entryDateMillis,
                entryType = CashJournalType.ACCOUNT_TRANSFER.name,
                account = CashJournalAccount.BOTH.name,
                fromAccountId = resolvedFromSummary.account.id,
                fromAccountName = resolvedFromSummary.account.name,
                toAccountId = resolvedToSummary.account.id,
                toAccountName = resolvedToSummary.account.name,
                amount = parsedAmount,
                note = noteInput.trim().take(160)
            )
            isSingleOutflow -> CashJournalEntry(
                id = existing?.id.orEmpty(),
                userId = existing?.userId.orEmpty(),
                entryDateMillis = entryDateMillis,
                entryType = selectedType.name,
                account = mapAccountScope(resolvedSingleSummary.account).name,
                fromAccountId = resolvedSingleSummary.account.id,
                fromAccountName = resolvedSingleSummary.account.name,
                amount = parsedAmount,
                note = noteInput.trim().take(160)
            )
            else -> CashJournalEntry(
                id = existing?.id.orEmpty(),
                userId = existing?.userId.orEmpty(),
                entryDateMillis = entryDateMillis,
                entryType = selectedType.name,
                account = mapAccountScope(resolvedSingleSummary.account).name,
                toAccountId = resolvedSingleSummary.account.id,
                toAccountName = resolvedSingleSummary.account.name,
                incomeCategory = if (selectedType == CashJournalType.INCOME_OTHER) incomeCategory.trim().take(60) else "",
                amount = parsedAmount,
                note = noteInput.trim().take(160)
            )
        }
    }

    // Compute exact per-account balance previews (reversing old entry impact when editing)
    fun oldImpactForAccount(accountId: String): Double {
        val old = existing ?: return 0.0
        val oldType = old.resolvedEntryType()
        val oldFrom = old.fromAccountId.ifBlank {
            if (oldType == CashJournalType.BANK_TO_CASH) defaultBank.account.id else defaultCash.account.id
        }
        val oldTo = old.toAccountId.ifBlank {
            if (oldType == CashJournalType.BANK_TO_CASH) defaultCash.account.id
            else if (old.resolvedAccount() == CashJournalAccount.BANK) defaultBank.account.id
            else defaultCash.account.id
        }
        return when (oldType) {
            CashJournalType.BANK_TO_CASH,
            CashJournalType.CASH_TO_BANK,
            CashJournalType.ACCOUNT_TRANSFER -> {
                var d = 0.0
                if (accountId == oldFrom) d -= old.amount
                if (accountId == oldTo) d += old.amount
                d
            }
            CashJournalType.INCOME_OTHER,
            CashJournalType.CAPITAL_IN,
            CashJournalType.ADJUSTMENT_IN -> if (accountId == oldTo) old.amount else 0.0
            CashJournalType.OWNER_DRAW,
            CashJournalType.ADJUSTMENT_OUT -> if (accountId == oldFrom) -old.amount else 0.0
        }
    }

    val dialogTitle = when {
        existing != null -> "Edit Jurnal Kas"
        selectedType == CashJournalType.INCOME_OTHER -> "Catat Pemasukan Lain"
        selectedType == CashJournalType.ACCOUNT_TRANSFER -> "Pindah Saldo Antar Akun"
        else -> "Catat Jurnal Kas"
    }

    KeyboardAwareFormDialog(
        onDismissRequest = onDismiss,
        title = dialogTitle,
        headerLeading = {
            Icon(
                imageVector = if (selectedType == CashJournalType.INCOME_OTHER) Icons.Filled.Savings else Icons.Filled.SwapHoriz,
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
                enabled = parsedAmount > 0.0 && isValidTransferPair,
                modifier = Modifier.testTag("cash_journal_save_button")
            ) {
                Text(
                    text = if (existing != null) "Perbarui" else "Simpan Jurnal",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    ) {
        // Section 1: Pemasukan Lain & Pindah Saldo
        Text(
            text = "PEMASUKAN LAIN & PINDAH SALDO",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            JournalTypeOptionTile(
                title = "Pemasukan Lain",
                subtitle = "Bunga / Bonus / dll",
                selected = selectedType == CashJournalType.INCOME_OTHER,
                accent = MaterialTheme.colorScheme.primary,
                onClick = { selectedType = CashJournalType.INCOME_OTHER },
                modifier = Modifier
                    .weight(1f)
                    .testTag("journal_type_INCOME_OTHER")
            )
            JournalTypeOptionTile(
                title = "Pindah Saldo",
                subtitle = "Antar Kas / Bank / Eceran",
                selected = selectedType == CashJournalType.ACCOUNT_TRANSFER,
                accent = MaterialTheme.colorScheme.tertiary,
                onClick = {
                    selectedType = CashJournalType.ACCOUNT_TRANSFER
                    if (fromAccountId == toAccountId && activeAccounts.size > 1) {
                        toAccountId = activeAccounts.first { it.account.id != fromAccountId }.account.id
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("journal_type_ACCOUNT_TRANSFER")
            )
        }

        // Section 2: Modal / Prive & Koreksi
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

        // Preset category chips for INCOME_OTHER
        if (selectedType == CashJournalType.INCOME_OTHER) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Pemasukan Lain otomatis menambah saldo akun terpilih dan tercermin pada Laba Rugi serta Posisi Neraca Usaha.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(INCOME_OTHER_PRESETS, key = { it }) { preset ->
                    FilterChip(
                        selected = incomeCategory.equals(preset, ignoreCase = true),
                        onClick = { incomeCategory = preset },
                        label = { Text(preset, fontSize = 12.sp) },
                        modifier = Modifier.testTag("income_preset_$preset")
                    )
                }
            }
        }

        // Account selectors
        if (isTransfer) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AccountPickerDropdown(
                    label = "DARI AKUN (SUMBER)",
                    accounts = activeAccounts,
                    selectedAccountId = resolvedFromSummary.account.id,
                    onSelect = { picked ->
                        fromAccountId = picked.account.id
                        if (toAccountId == picked.account.id) {
                            activeAccounts.firstOrNull { it.account.id != picked.account.id }?.let {
                                toAccountId = it.account.id
                            }
                        }
                    },
                    testTagPrefix = "journal_from_account"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    IconButton(
                        onClick = {
                            val tmp = fromAccountId
                            fromAccountId = toAccountId
                            toAccountId = tmp
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("journal_swap_accounts_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SwapVert,
                            contentDescription = "Tukar Akun Asal dan Tujuan",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                AccountPickerDropdown(
                    label = "KE AKUN (TUJUAN)",
                    accounts = activeAccounts,
                    selectedAccountId = resolvedToSummary.account.id,
                    excludedAccountId = resolvedFromSummary.account.id,
                    onSelect = { picked -> toAccountId = picked.account.id },
                    testTagPrefix = "journal_to_account"
                )
                if (!isValidTransferPair) {
                    Text(
                        text = "Akun asal dan tujuan harus berbeda.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        } else {
            AccountPickerDropdown(
                label = if (isSingleOutflow) "KELUAR DARI AKUN" else "MASUK KE AKUN",
                accounts = activeAccounts,
                selectedAccountId = resolvedSingleSummary.account.id,
                onSelect = { picked -> singleAccountId = picked.account.id },
                testTagPrefix = "journal_single_account"
            )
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
                        CashJournalType.INCOME_OTHER -> "Contoh: Bunga tabungan BRI bulan ini / Bonus transaksi"
                        CashJournalType.ACCOUNT_TRANSFER,
                        CashJournalType.BANK_TO_CASH,
                        CashJournalType.CASH_TO_BANK -> "Contoh: Isi Kas Eceran Budi / Tarik tunai dari BRI ke Brankas"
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

        // Live Balance Impact Preview for the exact affected account(s)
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
                if (isTransfer) {
                    val baseFrom = resolvedFromSummary.currentBalance - oldImpactForAccount(resolvedFromSummary.account.id)
                    val baseTo = resolvedToSummary.currentBalance - oldImpactForAccount(resolvedToSummary.account.id)
                    PreviewBalanceLine(
                        label = "Dari: ${resolvedFromSummary.account.name}",
                        projected = baseFrom - parsedAmount,
                        delta = -parsedAmount
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    PreviewBalanceLine(
                        label = "Ke: ${resolvedToSummary.account.name}",
                        projected = baseTo + parsedAmount,
                        delta = parsedAmount
                    )
                } else {
                    val baseSingle = resolvedSingleSummary.currentBalance - oldImpactForAccount(resolvedSingleSummary.account.id)
                    val delta = if (isSingleOutflow) -parsedAmount else parsedAmount
                    PreviewBalanceLine(
                        label = resolvedSingleSummary.account.name,
                        projected = baseSingle + delta,
                        delta = delta
                    )
                }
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
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
