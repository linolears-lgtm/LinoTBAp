package com.example.ui.screens.ledger

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AccountBalanceSummary
import com.example.data.model.NonOperationalEntry
import com.example.data.model.NonOperationalFundingSource
import com.example.data.model.NonOperationalType
import com.example.domain.CommodityRules
import com.example.domain.Formatters
import com.example.domain.MultiAccountFinancialSnapshot
import com.example.ui.components.CurrencyVisualTransformation
import com.example.ui.components.KeyboardAwareFormDialog
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.theme.TabularNumericStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NonOperationalTab(
    entries: List<NonOperationalEntry>,
    multiAccountSnapshot: MultiAccountFinancialSnapshot,
    canWrite: Boolean,
    onRequireUpgrade: (String) -> Unit,
    onSaveEntry: (NonOperationalEntry) -> Unit,
    onDeleteEntry: (NonOperationalEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    var filterType by remember { mutableStateOf<NonOperationalType?>(null) }
    var showPersonalSummary by remember { mutableStateOf(true) }
    var activeDialogType by remember { mutableStateOf<NonOperationalType?>(null) }

    val totalCapex = remember(entries) {
        entries.filter { it.resolvedType() == NonOperationalType.CAPEX }.sumOf { it.amount }
    }
    val totalPrive = remember(entries) {
        entries.filter { it.isEffectivePrive }.sumOf { it.amount }
    }
    val totalPersonalWallet = remember(entries) {
        entries.filter { it.resolvedType() == NonOperationalType.PERSONAL && !it.affectsBusinessAccounts }.sumOf { it.amount }
    }

    val visibleEntries = remember(entries, filterType, showPersonalSummary) {
        entries.filter { entry ->
            val matchType = filterType == null || entry.resolvedType() == filterType
            val allowPersonal = showPersonalSummary || entry.resolvedType() != NonOperationalType.PERSONAL || entry.affectsBusinessAccounts
            matchType && allowPersonal
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("non_operational_tab_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "nonop_summary_header") {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "KEUANGAN NON-OPERASIONAL",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Terpisah dari Laba Rugi usaha • Tercatat otomatis di Neraca & Kas/Bank.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showPersonalSummary = !showPersonalSummary },
                            modifier = Modifier.testTag("nonop_toggle_personal_visibility")
                        ) {
                            Icon(
                                imageVector = if (showPersonalSummary) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                contentDescription = if (showPersonalSummary) "Sembunyikan Pribadi" else "Tampilkan Pribadi"
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NonOpMetricTile(
                            label = "Aset Tetap (CAPEX)",
                            amount = totalCapex,
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        NonOpMetricTile(
                            label = "Total Prive / Tarik",
                            amount = totalPrive,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (showPersonalSummary) {
                        NonOpMetricTile(
                            label = "Pengeluaran Pribadi (Dompet Pribadi • Di Luar Kas Usaha)",
                            amount = totalPersonalWallet,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = {
                                if (canWrite) activeDialogType = NonOperationalType.CAPEX
                                else onRequireUpgrade("Mode Read-Only aktif. Berlangganan untuk mencatat Investasi / CAPEX.")
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("nonop_add_capex_button")
                        ) {
                            Icon(Icons.Filled.BusinessCenter, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Catat Aset / CAPEX", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                if (canWrite) activeDialogType = NonOperationalType.PRIVE
                                else onRequireUpgrade("Mode Read-Only aktif. Berlangganan untuk mencatat Prive.")
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("nonop_add_prive_button")
                        ) {
                            Icon(Icons.Filled.Savings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Tarik Prive")
                        }
                        OutlinedButton(
                            onClick = {
                                if (canWrite) activeDialogType = NonOperationalType.PERSONAL
                                else onRequireUpgrade("Mode Read-Only aktif. Berlangganan untuk mencatat Pengeluaran Pribadi.")
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("nonop_add_personal_button")
                        ) {
                            Icon(Icons.Filled.PersonOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pengeluaran Pribadi")
                        }
                    }
                }
            }
        }

        item(key = "nonop_filters") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = filterType == null,
                    onClick = { filterType = null },
                    label = { Text("Semua (${entries.size})", fontSize = 12.sp) },
                    modifier = Modifier.testTag("nonop_filter_all")
                )
                NonOperationalType.entries.forEach { t ->
                    FilterChip(
                        selected = filterType == t,
                        onClick = { filterType = t },
                        label = { Text(t.shortLabel, fontSize = 12.sp) },
                        modifier = Modifier.testTag("nonop_filter_${t.name.lowercase()}")
                    )
                }
            }
        }

        if (visibleEntries.isEmpty()) {
            item(key = "nonop_empty") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "Belum ada catatan Non-Operasional",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Catat pembelian aset (CAPEX), tarik keuntungan (Prive), atau pengeluaran pribadi tanpa mengotori Laba Bersih usaha.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(visibleEntries, key = { it.id.ifBlank { "${it.entryDateMillis}_${it.title}" } }) { item ->
                NonOperationalEntryCard(
                    entry = item,
                    onDelete = {
                        if (canWrite) onDeleteEntry(item)
                        else onRequireUpgrade("Mode Read-Only aktif. Berlangganan untuk menghapus catatan.")
                    }
                )
            }
        }
    }

    activeDialogType?.let { initialType ->
        NonOperationalEntryDialog(
            initialType = initialType,
            multiAccountSnapshot = multiAccountSnapshot,
            onDismiss = { activeDialogType = null },
            onSave = { entry ->
                onSaveEntry(entry)
                activeDialogType = null
            }
        )
    }
}

@Composable
private fun NonOpMetricTile(
    label: String,
    amount: Double,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.85f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = Formatters.formatRupiah(amount),
                style = TabularNumericStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NonOperationalEntryCard(
    entry: NonOperationalEntry,
    onDelete: () -> Unit
) {
    val type = entry.resolvedType()
    val source = entry.resolvedFundingSource()
    val badgeBg = when (type) {
        NonOperationalType.CAPEX -> MaterialTheme.colorScheme.primaryContainer
        NonOperationalType.PRIVE -> MaterialTheme.colorScheme.secondaryContainer
        NonOperationalType.PERSONAL -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val badgeFg = when (type) {
        NonOperationalType.CAPEX -> MaterialTheme.colorScheme.onPrimaryContainer
        NonOperationalType.PRIVE -> MaterialTheme.colorScheme.onSecondaryContainer
        NonOperationalType.PERSONAL -> MaterialTheme.colorScheme.onTertiaryContainer
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("nonop_entry_card_${entry.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(shape = MaterialTheme.shapes.extraSmall, color = badgeBg) {
                        Text(
                            text = type.shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (entry.assetCategory.isNotBlank()) {
                        Text(
                            text = entry.assetCategory,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = Formatters.formatDateShort(entry.entryDateMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val sourceSummary = when (source) {
                    NonOperationalFundingSource.PERSONAL_WALLET -> "Dompet Pribadi (Tidak potong Kas/Laba Usaha)"
                    else -> {
                        val acc = entry.accountName.ifBlank { source.label }
                        if (type == NonOperationalType.PERSONAL) {
                            "$acc • Otomatis dicatat sebagai Prive"
                        } else {
                            "Sumber: $acc"
                        }
                    }
                }
                Text(
                    text = sourceSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (entry.note.isNotBlank()) {
                    Text(
                        text = entry.note,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Formatters.formatRupiah(entry.amount),
                    style = TabularNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.error
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Hapus Catatan",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NonOperationalEntryDialog(
    initialType: NonOperationalType = NonOperationalType.CAPEX,
    multiAccountSnapshot: MultiAccountFinancialSnapshot,
    onDismiss: () -> Unit,
    onSave: (NonOperationalEntry) -> Unit
) {
    var entryType by remember { mutableStateOf(initialType) }
    var title by remember { mutableStateOf("") }
    var assetCategory by remember { mutableStateOf("Peralatan") }
    var amountInput by remember { mutableStateOf("") }
    var fundingSource by remember {
        mutableStateOf(
            if (initialType == NonOperationalType.PERSONAL) NonOperationalFundingSource.PERSONAL_WALLET
            else NonOperationalFundingSource.CASH
        )
    }
    var selectedAccount by remember(multiAccountSnapshot, fundingSource) {
        val defaultAcc: AccountBalanceSummary? = when (fundingSource) {
            NonOperationalFundingSource.BANK -> multiAccountSnapshot.defaultBankAccount ?: multiAccountSnapshot.bankAccounts.firstOrNull()
            NonOperationalFundingSource.CASH -> multiAccountSnapshot.defaultCashAccount ?: multiAccountSnapshot.cashAccounts.firstOrNull()
            NonOperationalFundingSource.PERSONAL_WALLET -> null
        }
        mutableStateOf(defaultAcc)
    }
    var note by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val assetCategories = listOf("Kendaraan", "Tanah/Bangunan", "Peralatan", "Renovasi", "Lainnya")

    KeyboardAwareFormDialog(
        onDismissRequest = onDismiss,
        title = "Catat Keuangan Non-Operasional",
        subtitle = "Terpisah dari Laba Bersih • Tercermin otomatis di Neraca & Kas/Bank",
        actions = {
            TextButton(onClick = onDismiss) { Text("Batal") }
            Button(
                onClick = {
                    val amount = CommodityRules.parseDecimalInput(amountInput)
                    val cleanTitle = title.trim().ifBlank {
                        when (entryType) {
                            NonOperationalType.PRIVE -> "Tarik Keuntungan (Prive)"
                            NonOperationalType.PERSONAL -> "Pengeluaran Pribadi"
                            NonOperationalType.CAPEX -> ""
                        }
                    }
                    if (cleanTitle.isEmpty()) {
                        errorMessage = "Nama aset / keterangan wajib diisi."
                        return@Button
                    }
                    if (amount <= 0.0) {
                        errorMessage = "Nominal harus lebih dari Rp 0."
                        return@Button
                    }
                    onSave(
                        NonOperationalEntry(
                            entryDateMillis = System.currentTimeMillis(),
                            entryType = entryType.name,
                            title = cleanTitle,
                            assetCategory = if (entryType == NonOperationalType.CAPEX) assetCategory else "",
                            fundingSource = fundingSource.name,
                            accountId = if (fundingSource.affectsBusinessCash) selectedAccount?.account?.id.orEmpty() else "",
                            accountName = if (fundingSource.affectsBusinessCash) {
                                selectedAccount?.account?.name.orEmpty().ifBlank { fundingSource.label }
                            } else {
                                "Dompet Pribadi"
                            },
                            amount = amount,
                            note = note.trim()
                        )
                    )
                },
                modifier = Modifier.testTag("nonop_dialog_save_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Simpan", fontWeight = FontWeight.Bold)
            }
        }
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            NonOperationalType.entries.forEach { t ->
                FilterChip(
                    selected = entryType == t,
                    onClick = {
                        entryType = t
                        if (t != NonOperationalType.PERSONAL && fundingSource == NonOperationalFundingSource.PERSONAL_WALLET) {
                            fundingSource = NonOperationalFundingSource.CASH
                        }
                    },
                    label = { Text(t.shortLabel, fontSize = 12.sp) },
                    modifier = Modifier.testTag("nonop_type_${t.name.lowercase()}")
                )
            }
        }

        if (entryType == NonOperationalType.CAPEX) {
            Text(
                text = "Kategori Aset Tetap",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                assetCategories.forEach { cat ->
                    FilterChip(
                        selected = assetCategory == cat,
                        onClick = { assetCategory = cat },
                        label = { Text(cat, fontSize = 12.sp) }
                    )
                }
            }
        }

        OutlinedTextField(
            value = title,
            onValueChange = {
                title = it.take(120)
                errorMessage = null
            },
            label = {
                Text(
                    when (entryType) {
                        NonOperationalType.CAPEX -> "Nama Aset (cth: Mobil Pickup L300)"
                        NonOperationalType.PRIVE -> "Keperluan Tarik Prive"
                        NonOperationalType.PERSONAL -> "Jenis Pengeluaran Pribadi"
                    }
                )
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("nonop_title_input")
        )

        OutlinedTextField(
            value = amountInput,
            onValueChange = {
                amountInput = CommodityRules.sanitizeCurrencyInput(it, maxLength = 15)
                errorMessage = null
            },
            label = { Text("Nominal (Rp)") },
            prefix = { Text("Rp ") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Next
            ),
            visualTransformation = CurrencyVisualTransformation,
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("nonop_amount_input")
        )

        Text(
            text = "Sumber Dana",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val allowedSources = if (entryType == NonOperationalType.PERSONAL) {
                NonOperationalFundingSource.entries
            } else {
                listOf(NonOperationalFundingSource.CASH, NonOperationalFundingSource.BANK)
            }
            allowedSources.forEach { src ->
                FilterChip(
                    selected = fundingSource == src,
                    onClick = { fundingSource = src },
                    label = {
                        Text(
                            when (src) {
                                NonOperationalFundingSource.CASH -> "Kas Tunai"
                                NonOperationalFundingSource.BANK -> "Saldo Bank"
                                NonOperationalFundingSource.PERSONAL_WALLET -> "Dompet Pribadi"
                            },
                            fontSize = 12.sp
                        )
                    },
                    modifier = Modifier.testTag("nonop_source_${src.name.lowercase()}")
                )
            }
        }

        if (fundingSource == NonOperationalFundingSource.CASH && multiAccountSnapshot.cashAccounts.isNotEmpty()) {
            CompactAccountChipRow(
                title = "Pilih Akun Kas Tunai",
                accounts = multiAccountSnapshot.cashAccounts,
                selectedAccountId = selectedAccount?.account?.id.orEmpty(),
                accent = MaterialTheme.colorScheme.primary,
                onSelect = { selectedAccount = it },
                testTagPrefix = "nonop_cash_acc"
            )
        } else if (fundingSource == NonOperationalFundingSource.BANK && multiAccountSnapshot.bankAccounts.isNotEmpty()) {
            CompactAccountChipRow(
                title = "Pilih Akun Bank",
                accounts = multiAccountSnapshot.bankAccounts,
                selectedAccountId = selectedAccount?.account?.id.orEmpty(),
                accent = MaterialTheme.colorScheme.secondary,
                onSelect = { selectedAccount = it },
                testTagPrefix = "nonop_bank_acc"
            )
        }

        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = when {
                    entryType == NonOperationalType.CAPEX ->
                        "Dampak Akuntansi: Kas/Bank berkurang, Aset Tetap di Neraca bertambah. Laba Bersih usaha TIDAK terpotong."
                    entryType == NonOperationalType.PRIVE ->
                        "Dampak Akuntansi: Kas/Bank & Ekuitas berkurang sebagai Prive Pemilik. Laba Bersih usaha TIDAK terpotong."
                    fundingSource == NonOperationalFundingSource.PERSONAL_WALLET ->
                        "Dampak Akuntansi: Hanya catatan pribadi. TIDAK memengaruhi Kas/Bank, Laba Rugi, maupun Neraca usaha."
                    else ->
                        "Dampak Akuntansi: Karena memakai Kas/Bank Usaha, transaksi ini otomatis dicatat sebagai Prive (tanpa memotong Laba Bersih)."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(10.dp)
            )
        }

        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(240) },
            label = { Text("Catatan (Opsional)") },
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("nonop_note_input")
        )

        errorMessage?.let { err ->
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
