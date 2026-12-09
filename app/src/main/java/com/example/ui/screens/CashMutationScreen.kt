package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CashJournalEntry
import com.example.data.model.CashJournalType
import com.example.data.model.PaymentMethod
import com.example.data.model.UiState
import com.example.domain.CashAccountMutationReport
import com.example.domain.CashMutationCalculator
import com.example.domain.CashMutationCategory
import com.example.domain.CashMutationRow
import com.example.domain.Formatters
import com.example.ui.screens.ledger.CashJournalEntryDialog
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashMutationScreen(
    appViewModel: AppViewModel,
    initialAccount: PaymentMethod = PaymentMethod.CASH,
    onNavigateBack: () -> Unit
) {
    val profile by appViewModel.businessProfile.collectAsStateWithLifecycle()
    val transactionsState by appViewModel.transactionsState.collectAsStateWithLifecycle()
    val salesState by appViewModel.salesState.collectAsStateWithLifecycle()
    val expensesState by appViewModel.expensesState.collectAsStateWithLifecycle()
    val debtEntries by appViewModel.debtEntries.collectAsStateWithLifecycle()
    val cashJournalsState by appViewModel.cashJournalsState.collectAsStateWithLifecycle()
    val financialSummary by appViewModel.financialSummary.collectAsStateWithLifecycle()
    val statusBanner by appViewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        appViewModel.clearStatusBanner()
    }

    var activeAccount by remember(initialAccount) { mutableStateOf(initialAccount) }
    var selectedCategory by remember { mutableStateOf(CashMutationCategory.ALL) }
    var dialogInitialType by remember { mutableStateOf(CashJournalType.BANK_TO_CASH) }
    var showJournalDialog by remember { mutableStateOf(false) }
    var editingJournal by remember { mutableStateOf<CashJournalEntry?>(null) }
    var deletingJournal by remember { mutableStateOf<CashJournalEntry?>(null) }

    val allTransactions = remember(transactionsState) {
        (transactionsState as? UiState.Success)?.data?.map { it.transaction }.orEmpty()
    }
    val allSales = remember(salesState) {
        (salesState as? UiState.Success)?.data?.map { it.sale }.orEmpty()
    }
    val allExpenses = remember(expensesState) {
        (expensesState as? UiState.Success)?.data?.map { it.expense }.orEmpty()
    }
    val allJournals = remember(cashJournalsState) {
        (cashJournalsState as? UiState.Success)?.data?.map { it.entry }.orEmpty()
    }

    val report by produceState(
        initialValue = CashAccountMutationReport(
            account = activeAccount,
            initialBalance = if (activeAccount == PaymentMethod.CASH) profile.initialCashBalance else profile.initialBankBalance,
            totalIn = 0.0,
            totalOut = 0.0,
            finalBalance = if (activeAccount == PaymentMethod.CASH) financialSummary.currentCashBalance else financialSummary.currentBankBalance,
            rowsNewestFirst = emptyList()
        ),
        activeAccount,
        profile,
        allTransactions,
        allSales,
        allExpenses,
        debtEntries,
        allJournals
    ) {
        value = withContext(Dispatchers.Default) {
            CashMutationCalculator.buildAccountMutations(
                account = activeAccount,
                profile = profile,
                purchases = allTransactions,
                sales = allSales,
                expenses = allExpenses,
                debtEntries = debtEntries,
                cashJournals = allJournals
            )
        }
    }

    val categoryCounts = remember(report.rowsNewestFirst) {
        buildMap {
            put(CashMutationCategory.ALL, report.rowsNewestFirst.size)
            CashMutationCategory.entries
                .filter { it != CashMutationCategory.ALL }
                .forEach { cat ->
                    put(cat, report.rowsNewestFirst.count { it.category == cat })
                }
        }
    }

    // Filter AFTER runningBalance has been calculated chronologically across all movements
    val displayedRows = remember(report.rowsNewestFirst, selectedCategory) {
        if (selectedCategory == CashMutationCategory.ALL) {
            report.rowsNewestFirst
        } else {
            report.rowsNewestFirst.filter { it.category == selectedCategory }
        }
    }

    val adaptive = LocalAdaptiveLayout.current
    val activeAccent = if (activeAccount == PaymentMethod.CASH) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.tertiary
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (activeAccount == PaymentMethod.CASH) "Mutasi Kas Tunai" else "Mutasi Kas Bank",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${report.rowsNewestFirst.size} mutasi tercatat • Saldo berjalan lengkap",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("cash_mutation_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingJournal = null
                    dialogInitialType = if (activeAccount == PaymentMethod.CASH) {
                        CashJournalType.BANK_TO_CASH
                    } else {
                        CashJournalType.CASH_TO_BANK
                    }
                    showJournalDialog = true
                },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Catat Jurnal") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("mutation_add_journal_fab")
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = adaptive.maxContentWidth),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 88.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Account Switcher (Kas Tunai <-> Kas Bank)
                item(key = "mutation_account_switcher", contentType = "switcher") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AccountSwitchTile(
                            title = "Kas Tunai",
                            balance = financialSummary.currentCashBalance,
                            icon = Icons.Filled.Payments,
                            selected = activeAccount == PaymentMethod.CASH,
                            accent = MaterialTheme.colorScheme.primary,
                            onClick = { activeAccount = PaymentMethod.CASH },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mutation_switch_cash")
                        )
                        AccountSwitchTile(
                            title = "Kas Bank",
                            balance = financialSummary.currentBankBalance,
                            icon = Icons.Filled.AccountBalance,
                            selected = activeAccount == PaymentMethod.BANK,
                            accent = MaterialTheme.colorScheme.tertiary,
                            onClick = { activeAccount = PaymentMethod.BANK },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mutation_switch_bank")
                        )
                    }
                }

                // 2. Account Summary & Quick Transfer Card
                item(key = "mutation_summary_card", contentType = "summary") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, activeAccent.copy(alpha = 0.45f), MaterialTheme.shapes.large)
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
                                Column {
                                    Text(
                                        text = "SALDO AKHIR ${activeAccount.label.uppercase()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = Formatters.formatRupiah(report.finalBalance),
                                        style = TabularNumericStyle.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                                        color = if (report.finalBalance < 0.0) MaterialTheme.colorScheme.error else activeAccent,
                                        modifier = Modifier.testTag("mutation_final_balance")
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SummaryMiniPill(
                                    label = "Saldo Awal",
                                    value = Formatters.formatRupiah(report.initialBalance),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                SummaryMiniPill(
                                    label = "Total Masuk",
                                    value = "+${Formatters.formatRupiah(report.totalIn)}",
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                SummaryMiniPill(
                                    label = "Total Keluar",
                                    value = "-${Formatters.formatRupiah(report.totalOut)}",
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        editingJournal = null
                                        dialogInitialType = CashJournalType.BANK_TO_CASH
                                        showJournalDialog = true
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("mutation_quick_bank_to_cash")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SwapHoriz,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Bank → Tunai", fontSize = 12.sp, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        editingJournal = null
                                        dialogInitialType = CashJournalType.CASH_TO_BANK
                                        showJournalDialog = true
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("mutation_quick_cash_to_bank")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SwapHoriz,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Tunai → Bank", fontSize = 12.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // 3. Category Filter Chips
                item(key = "mutation_category_chips", contentType = "filters") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        items(CashMutationCategory.entries, key = { it.name }) { cat ->
                            val count = categoryCounts[cat] ?: 0
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = {
                                    Text(
                                        text = "${cat.label} ($count)",
                                        fontSize = 12.sp
                                    )
                                },
                                modifier = Modifier.testTag("mutation_filter_${cat.name}")
                            )
                        }
                    }
                }

                // 4. Mutation History List
                if (displayedRows.isEmpty()) {
                    item(key = "mutation_empty_state", contentType = "empty") {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SwapHoriz,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = if (selectedCategory == CashMutationCategory.ALL) {
                                        "Belum ada mutasi pada ${activeAccount.label}"
                                    } else {
                                        "Tidak ada mutasi kategori ${selectedCategory.label}"
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Catat pindah kas (Bank ↔ Tunai), tambah/tarik modal, atau koreksi saldo lewat tombol Catat Jurnal.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = displayedRows,
                        key = { it.id },
                        contentType = { "mutation_row" }
                    ) { row ->
                        CashMutationRowCard(
                            row = row,
                            onEditJournal = { journal ->
                                editingJournal = journal
                                showJournalDialog = true
                            },
                            onDeleteJournal = { journal ->
                                deletingJournal = journal
                            }
                        )
                    }
                }

                // 5. Initial Balance Anchor Row (when viewing ALL)
                if (selectedCategory == CashMutationCategory.ALL) {
                    item(key = "mutation_initial_anchor", contentType = "anchor") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                    MaterialTheme.shapes.medium
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Saldo Awal ${activeAccount.label}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Titik awal perhitungan saldo berjalan",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = Formatters.formatRupiah(report.initialBalance),
                                    style = TabularNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                    color = activeAccent
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showJournalDialog) {
        CashJournalEntryDialog(
            existing = editingJournal,
            initialType = dialogInitialType,
            initialAccount = activeAccount,
            currentCashBalance = financialSummary.currentCashBalance,
            currentBankBalance = financialSummary.currentBankBalance,
            onDismiss = {
                showJournalDialog = false
                editingJournal = null
            },
            onSave = { entry ->
                val target = editingJournal
                if (target != null) {
                    appViewModel.updateCashJournal(
                        entry = entry.copy(id = target.id, userId = target.userId),
                        onComplete = {
                            showJournalDialog = false
                            editingJournal = null
                        }
                    )
                } else {
                    appViewModel.saveCashJournal(
                        entry = entry,
                        onComplete = {
                            showJournalDialog = false
                        }
                    )
                }
            }
        )
    }

    val deleteTarget = deletingJournal
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { deletingJournal = null },
            title = { Text("Hapus Jurnal Kas?") },
            text = {
                Text(
                    text = "Hapus \"${deleteTarget.resolvedEntryType().title}\" sebesar ${Formatters.formatRupiah(deleteTarget.amount)}? Saldo Kas Tunai / Kas Bank akan otomatis disesuaikan kembali.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        appViewModel.deleteCashJournal(
                            entryId = deleteTarget.id,
                            label = deleteTarget.resolvedEntryType().shortLabel
                        )
                        deletingJournal = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_journal_button")
                ) {
                    Text("Hapus", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingJournal = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun AccountSwitchTile(
    title: String,
    balance: Double,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = Formatters.formatRupiah(balance),
                style = TabularNumericStyle.copy(fontSize = 14.sp),
                color = if (balance < 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SummaryMiniPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = TabularNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CashMutationRowCard(
    row: CashMutationRow,
    onEditJournal: (CashJournalEntry) -> Unit,
    onDeleteJournal: (CashJournalEntry) -> Unit
) {
    val badgeColor = when (row.category) {
        CashMutationCategory.JOURNAL -> MaterialTheme.colorScheme.secondary
        CashMutationCategory.SALES -> MaterialTheme.colorScheme.primary
        CashMutationCategory.PURCHASE -> MaterialTheme.colorScheme.tertiary
        CashMutationCategory.EXPENSE -> MaterialTheme.colorScheme.error
        CashMutationCategory.DEBT -> MaterialTheme.colorScheme.secondary
        CashMutationCategory.ALL -> MaterialTheme.colorScheme.primary
    }

    val amountColor = if (row.isInflow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    val amountText = if (row.isInflow) {
        "+${Formatters.formatRupiah(row.amountIn)}"
    } else {
        "-${Formatters.formatRupiah(row.amountOut)}"
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeColor.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = row.category.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = Formatters.formatDateTime(row.dateMillis),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = row.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (row.subtitle.isNotBlank()) {
                        Text(
                            text = row.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = amountText,
                        style = TabularNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                        color = amountColor
                    )
                    Text(
                        text = "Saldo: ${Formatters.formatRupiah(row.runningBalance)}",
                        style = TabularNumericStyle.copy(fontSize = 11.sp),
                        color = if (row.runningBalance < 0.0) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            val journal = row.sourceJournal
            if (journal != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { onEditJournal(journal) },
                        modifier = Modifier.testTag("edit_journal_${journal.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit Jurnal",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit", fontSize = 12.sp)
                    }
                    TextButton(
                        onClick = { onDeleteJournal(journal) },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("delete_journal_${journal.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Hapus Jurnal",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Hapus", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
