package com.example.ui.screens.ledger

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AccountBalanceSummary
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialAccountType
import com.example.domain.AccountBalanceCalculator
import com.example.domain.CommodityRules
import com.example.domain.Formatters
import com.example.ui.components.CurrencyVisualTransformation
import com.example.ui.components.KeyboardAwareFormDialog
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.theme.TabularNumericStyle

/**
 * Dialog for creating, renaming, or editing a Cash or Bank financial account.
 */
@Composable
fun FinancialAccountEditorDialog(
    existing: FinancialAccount? = null,
    initialType: FinancialAccountType = FinancialAccountType.CASH,
    canDelete: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (FinancialAccount) -> Unit,
    onDelete: ((FinancialAccount) -> Unit)? = null
) {
    val isEditing = existing != null
    val isVirtualDefault = existing?.id == AccountBalanceCalculator.DEFAULT_CASH_ACCOUNT_ID ||
        existing?.id == AccountBalanceCalculator.DEFAULT_BANK_ACCOUNT_ID

    var accountType by remember(existing, initialType) {
        mutableStateOf(
            existing?.resolvedType() ?: if (initialType == FinancialAccountType.STAFF_ECERAN) {
                FinancialAccountType.CASH
            } else {
                initialType
            }
        )
    }
    var nameInput by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var bankNameInput by remember(existing) { mutableStateOf(existing?.bankName.orEmpty()) }
    var accountNumberInput by remember(existing) { mutableStateOf(existing?.accountNumber.orEmpty()) }
    var accountHolderInput by remember(existing) { mutableStateOf(existing?.accountHolderName.orEmpty()) }
    var initialBalanceInput by remember(existing) {
        mutableStateOf(
            if (existing != null && existing.initialBalance > 0.0) {
                Formatters.formatCurrencyForInput(existing.initialBalance)
            } else {
                ""
            }
        )
    }
    var defaultQuickPay by remember(existing) {
        mutableStateOf(existing?.defaultQuickPay ?: false)
    }

    val isBank = accountType == FinancialAccountType.BANK
    val isStaffWallet = accountType == FinancialAccountType.STAFF_ECERAN
    val parsedInitial = CommodityRules.parseDecimalInput(initialBalanceInput).coerceAtLeast(0.0)
    val cleanName = nameInput.trim().ifBlank { bankNameInput.trim() }

    KeyboardAwareFormDialog(
        onDismissRequest = onDismiss,
        title = when {
            isEditing -> "Edit / Ubah Nama Akun"
            isBank -> "Tambah Rekening Bank"
            else -> "Tambah Akun Kas Tunai"
        },
        headerLeading = {
            Icon(
                imageVector = if (isBank) Icons.Filled.AccountBalance else Icons.Filled.Payments,
                contentDescription = null,
                tint = if (isBank) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
            )
        },
        actions = {
            if (canDelete && existing != null && !isVirtualDefault && onDelete != null) {
                TextButton(
                    onClick = { onDelete(existing) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("financial_account_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Hapus Akun",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Hapus")
                }
            }
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
            Button(
                onClick = {
                    val resolvedBankName = if (isBank) {
                        bankNameInput.trim().ifBlank { cleanName }
                    } else {
                        ""
                    }
                    val model = FinancialAccount(
                        id = existing?.id.orEmpty(),
                        userId = existing?.userId.orEmpty(),
                        name = cleanName.take(80),
                        accountType = accountType.name,
                        bankName = resolvedBankName.take(80),
                        accountNumber = if (isBank) accountNumberInput.trim().take(60) else "",
                        accountHolderName = if (isBank) accountHolderInput.trim().take(100) else "",
                        initialBalance = parsedInitial,
                        defaultQuickPay = if (isStaffWallet) false else defaultQuickPay,
                        linkedStaffId = existing?.linkedStaffId.orEmpty(),
                        linkedStaffName = existing?.linkedStaffName.orEmpty(),
                        archived = existing?.archived ?: false,
                        sortOrder = existing?.sortOrder ?: 0L
                    )
                    onSave(model)
                },
                enabled = cleanName.isNotEmpty(),
                modifier = Modifier.testTag("financial_account_save_button")
            ) {
                Text(if (isEditing) "Simpan Perubahan" else "Tambah Akun", fontWeight = FontWeight.Bold)
            }
        }
    ) {
        if (!isEditing) {
            Text(
                text = "JENIS AKUN",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AccountCategorySelectTile(
                    label = "Kas Tunai",
                    subtitle = "Brankas / Uang Kecil",
                    icon = Icons.Filled.Payments,
                    selected = accountType == FinancialAccountType.CASH,
                    accent = MaterialTheme.colorScheme.primary,
                    onClick = { accountType = FinancialAccountType.CASH },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("account_type_CASH")
                )
                AccountCategorySelectTile(
                    label = "Kas Bank",
                    subtitle = "BRI / Mandiri / BNI",
                    icon = Icons.Filled.AccountBalance,
                    selected = accountType == FinancialAccountType.BANK,
                    accent = MaterialTheme.colorScheme.tertiary,
                    onClick = { accountType = FinancialAccountType.BANK },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("account_type_BANK")
                )
            }
        }

        OutlinedTextField(
            value = nameInput,
            onValueChange = { if (it.length <= 80) nameInput = it },
            label = {
                Text(
                    when {
                        isBank -> "Nama Tampilan Akun Bank *"
                        isStaffWallet -> "Nama Kas Eceran *"
                        else -> "Nama Akun Kas Tunai *"
                    }
                )
            },
            placeholder = {
                Text(
                    if (isBank) "Contoh: BANK BRI Utama / Mandiri Operasional"
                    else "Contoh: Kas Brankas / Kas Tunai Uang Kecil"
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("financial_account_name_input")
        )

        if (isBank) {
            OutlinedTextField(
                value = bankNameInput,
                onValueChange = { if (it.length <= 80) bankNameInput = it },
                label = { Text("Nama Bank (untuk keterangan nota)") },
                placeholder = { Text("Contoh: BANK BRI / BANK MANDIRI / BANK BNI") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewOnFocus()
                    .testTag("financial_account_bank_name_input")
            )
            OutlinedTextField(
                value = accountNumberInput,
                onValueChange = { if (it.length <= 60) accountNumberInput = it },
                label = { Text("Nomor Rekening") },
                placeholder = { Text("Contoh: 012398128") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next
                ),
                textStyle = TabularNumericStyle.copy(fontSize = 15.sp),
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewOnFocus()
                    .testTag("financial_account_number_input")
            )
            OutlinedTextField(
                value = accountHolderInput,
                onValueChange = { if (it.length <= 100) accountHolderInput = it },
                label = { Text("Atas Nama Rekening") },
                placeholder = { Text("Contoh: ACO") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewOnFocus()
                    .testTag("financial_account_holder_input")
            )
        }

        OutlinedTextField(
            value = initialBalanceInput,
            onValueChange = { initialBalanceInput = CommodityRules.sanitizeCurrencyInput(it, maxLength = 15) },
            label = { Text("Saldo Awal Akun (Rp)") },
            prefix = { Text("Rp ") },
            supportingText = {
                Text(
                    if (parsedInitial > 0.0) Formatters.formatRupiah(parsedInitial)
                    else "Isi 0 jika saldo awal berasal dari Pindah Saldo"
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done
            ),
            visualTransformation = CurrencyVisualTransformation,
            textStyle = TabularNumericStyle.copy(fontSize = 16.sp),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("financial_account_initial_balance_input")
        )

        if (!isStaffWallet) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Default Pembayaran Cepat",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = if (isBank) {
                                "Otomatis dipilih saat pembayaran metode Bank di pembuatan nota."
                            } else {
                                "Otomatis dipilih saat pembayaran metode Tunai di pembuatan nota."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = defaultQuickPay,
                        onCheckedChange = { defaultQuickPay = it },
                        modifier = Modifier.testTag("financial_account_default_switch")
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountCategorySelectTile(
    label: String,
    subtitle: String,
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
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface
                )
            }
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

/**
 * Reusable dropdown selector for choosing a specific financial account (Cash, Bank, or Staff Eceran)
 * with live balance display.
 */
@Composable
fun AccountPickerDropdown(
    label: String,
    accounts: List<AccountBalanceSummary>,
    selectedAccountId: String,
    onSelect: (AccountBalanceSummary) -> Unit,
    modifier: Modifier = Modifier,
    excludedAccountId: String? = null,
    testTagPrefix: String = "account_picker"
) {
    var expanded by remember { mutableStateOf(false) }
    val selectable = remember(accounts, excludedAccountId) {
        if (excludedAccountId.isNullOrBlank()) accounts
        else accounts.filter { it.account.id != excludedAccountId }
    }
    val selected = accounts.firstOrNull { it.account.id == selectedAccountId }
        ?: selectable.firstOrNull()
        ?: accounts.firstOrNull()

    val accent = when (selected?.account?.resolvedType()) {
        FinancialAccountType.BANK -> MaterialTheme.colorScheme.tertiary
        FinancialAccountType.STAFF_ECERAN -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }

    Box(modifier = modifier.fillMaxWidth()) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable(enabled = selectable.isNotEmpty()) { expanded = true }
                .testTag("${testTagPrefix}_trigger")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = accountTypeIcon(selected?.account?.resolvedType() ?: FinancialAccountType.CASH),
                        contentDescription = label,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = selected?.account?.name ?: "Belum ada akun",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (selected != null) {
                            val bankMeta = selected.account.accountNumber.trim().let { num ->
                                if (num.isNotEmpty()) "NoRek $num • " else ""
                            }
                            Text(
                                text = "${bankMeta}Saldo: ${Formatters.formatRupiah(selected.currentBalance)}",
                                style = TabularNumericStyle.copy(fontSize = 11.sp),
                                color = if (selected.currentBalance < 0.0) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = "Pilih Akun",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.fillMaxWidth(0.86f)
        ) {
            selectable.forEachIndexed { idx, summary ->
                val itemType = summary.account.resolvedType()
                val itemAccent = when (itemType) {
                    FinancialAccountType.BANK -> MaterialTheme.colorScheme.tertiary
                    FinancialAccountType.STAFF_ECERAN -> MaterialTheme.colorScheme.secondary
                    FinancialAccountType.CASH -> MaterialTheme.colorScheme.primary
                }
                val isCurrent = summary.account.id == selected?.account?.id
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(
                            imageVector = accountTypeIcon(itemType),
                            contentDescription = null,
                            tint = itemAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (isCurrent) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Terpilih",
                                tint = itemAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = summary.account.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (summary.account.defaultQuickPay) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = itemAccent.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "Default",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                            color = itemAccent,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            val subtitleText = buildString {
                                append(itemType.label)
                                if (summary.account.accountNumber.isNotBlank()) {
                                    append(" • ")
                                    append(summary.account.accountNumber)
                                }
                                append(" • ")
                                append(Formatters.formatRupiah(summary.currentBalance))
                            }
                            Text(
                                text = subtitleText,
                                style = TabularNumericStyle.copy(fontSize = 11.sp),
                                color = if (summary.currentBalance < 0.0) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(summary)
                    },
                    modifier = Modifier.testTag("${testTagPrefix}_option_${summary.account.id}")
                )
                if (idx < selectable.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            }
        }
    }
}

/**
 * Compact horizontal chip picker for quickly switching between Cash or Bank accounts on Nota forms.
 */
@Composable
fun CompactAccountChipRow(
    title: String,
    accounts: List<AccountBalanceSummary>,
    selectedAccountId: String,
    accent: Color,
    onSelect: (AccountBalanceSummary) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "compact_account"
) {
    if (accounts.isEmpty()) return
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            items(accounts, key = { it.account.id }) { summary ->
                val isSelected = summary.account.id == selectedAccountId
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (isSelected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onSelect(summary) }
                        .testTag("${testTagPrefix}_${summary.account.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = summary.account.name,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            if (summary.account.defaultQuickPay) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = "Default",
                                    tint = accent,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                        Text(
                            text = Formatters.formatRupiah(summary.currentBalance),
                            style = TabularNumericStyle.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

fun accountTypeIcon(type: FinancialAccountType): androidx.compose.ui.graphics.vector.ImageVector =
    when (type) {
        FinancialAccountType.CASH -> Icons.Filled.Payments
        FinancialAccountType.BANK -> Icons.Filled.AccountBalance
        FinancialAccountType.STAFF_ECERAN -> Icons.Filled.Person
    }

/**
 * Compact editable counterparty bank account block + live transfer explanation preview
 * ("BANK A NoRek ... Atas Nama ... ke BANK B NoRek ... Atas Nama ...") shown on Nota & Sales forms
 * whenever Bank payment is active.
 */
@Composable
fun CounterpartyBankTransferCard(
    title: String,
    bankName: String,
    accountNumber: String,
    accountHolder: String,
    onBankNameChange: (String) -> Unit,
    onAccountNumberChange: (String) -> Unit,
    onAccountHolderChange: (String) -> Unit,
    transferPreview: String,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "counterparty_bank"
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = cs.surfaceContainerHigh,
        border = BorderStroke(1.dp, cs.tertiary.copy(alpha = 0.4f)),
        modifier = modifier.fillMaxWidth()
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
                    imageVector = Icons.Filled.AccountBalance,
                    contentDescription = null,
                    tint = cs.tertiary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.tertiary,
                    fontWeight = FontWeight.Bold
                )
            }
            OutlinedTextField(
                value = bankName,
                onValueChange = { onBankNameChange(it.take(80)) },
                label = { Text("Nama Bank Lawan") },
                placeholder = { Text("Contoh: BANK BRI / BNI / MANDIRI") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewOnFocus()
                    .testTag("${testTagPrefix}_name")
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
                    textStyle = TabularNumericStyle.copy(fontSize = 13.sp),
                    modifier = Modifier
                        .weight(1f)
                        .bringIntoViewOnFocus()
                        .testTag("${testTagPrefix}_number")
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
                        .testTag("${testTagPrefix}_holder")
                )
            }
            if (transferPreview.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = cs.tertiaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Keterangan Transfer Nota:\n$transferPreview",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}
