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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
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
import com.example.data.model.AccountBalanceSummary
import com.example.data.model.CashJournalEntry
import com.example.data.model.CashJournalType
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialAccountType
import com.example.data.model.PaymentMethod
import com.example.data.model.UiState
import com.example.domain.AccountBalanceCalculator
import com.example.domain.CashMutationCategory
import com.example.domain.CashMutationRow
import com.example.domain.Formatters
import com.example.domain.SpecificAccountMutationReport
import com.example.ui.components.AdminPinDeleteConfirmDialog
import com.example.ui.components.scaffoldImeContentPadding
import com.example.ui.components.screenScaffoldInsets
import com.example.ui.screens.ledger.CashJournalEntryDialog
import com.example.ui.screens.ledger.FinancialAccountEditorDialog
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
    val financialAccounts by appViewModel.financialAccounts.collectAsStateWithLifecycle()
    val multiAccountSnapshot by appViewModel.multiAccountSnapshot.collectAsStateWithLifecycle()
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

    var activeCategoryType by remember(initialAccount) {
        mutableStateOf(
            if (initialAccount == PaymentMethod.BANK) FinancialAccountType.BANK else FinancialAccountType.CASH
        )
    }
    // null = Semua gabungan dalam kategori aktif
    var selectedAccountId by remember { mutableStateOf<String?>(null) }
    var selectedMutationCategory by remember { mutableStateOf(CashMutationCategory.ALL) }

    var dialogInitialType by remember { mutableStateOf(CashJournalType.ACCOUNT_TRANSFER) }
    var dialogInitialFromId by remember { mutableStateOf<String?>(null) }
    var dialogInitialToId by remember { mutableStateOf<String?>(null) }
    var showJournalDialog by remember { mutableStateOf(false) }
    var editingJournal by remember { mutableStateOf<CashJournalEntry?>(null) }
    var deletingJournal by remember { mutableStateOf<CashJournalEntry?>(null) }

    var showAccountEditor by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<FinancialAccount?>(null) }
    var deletingAccount by remember { mutableStateOf<FinancialAccount?>(null) }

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

    val categoryAccounts = remember(activeCategoryType, multiAccountSnapshot) {
        when (activeCategoryType) {
            FinancialAccountType.CASH -> multiAccountSnapshot.cashAccounts
            FinancialAccountType.BANK -> multiAccountSnapshot.bankAccounts
            FinancialAccountType.STAFF_ECERAN -> multiAccountSnapshot.staffEceranAccounts
        }
    }

    // Clear selectedAccountId if it no longer belongs to the current category
    LaunchedEffect(activeCategoryType, categoryAccounts) {
        if (selectedAccountId != null && categoryAccounts.none { it.account.id == selectedAccountId }) {
            selectedAccountId = null
        }
    }

    val report by produceState(
        initialValue = SpecificAccountMutationReport(
            title = "Semua ${activeCategoryType.label}",
            subtitle = "",
            filterAccountId = selectedAccountId,
            filterType = activeCategoryType,
            initialBalance = 0.0,
            totalIn = 0.0,
            totalOut = 0.0,
            finalBalance = when (activeCategoryType) {
                FinancialAccountType.CASH -> multiAccountSnapshot.totalCashBalance
                FinancialAccountType.BANK -> multiAccountSnapshot.totalBankBalance
                FinancialAccountType.STAFF_ECERAN -> multiAccountSnapshot.totalStaffEceranBalance
            },
            rowsNewestFirst = emptyList()
        ),
        selectedAccountId,
        activeCategoryType,
        financialAccounts,
        profile,
        allTransactions,
        allSales,
        allExpenses,
        debtEntries,
        allJournals
    ) {
        value = withContext(Dispatchers.Default) {
            AccountBalanceCalculator.buildMutationsReport(
                filterAccountId = selectedAccountId,
                filterType = activeCategoryType,
                storedAccounts = financialAccounts,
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

    val displayedRows = remember(report.rowsNewestFirst, selectedMutationCategory) {
        if (selectedMutationCategory == CashMutationCategory.ALL) {
            report.rowsNewestFirst
        } else {
            report.rowsNewestFirst.filter { it.category == selectedMutationCategory }
        }
    }

    val adaptive = LocalAdaptiveLayout.current
    val activeAccent = when (activeCategoryType) {
        FinancialAccountType.CASH -> MaterialTheme.colorScheme.primary
        FinancialAccountType.BANK -> MaterialTheme.colorScheme.tertiary
        FinancialAccountType.STAFF_ECERAN -> MaterialTheme.colorScheme.secondary
    }

    Scaffold(
        contentWindowInsets = screenScaffoldInsets(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Akun & Mutasi Kas",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${report.title} • ${report.rowsNewestFirst.size} mutasi",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
                actions = {
                    if (activeCategoryType != FinancialAccountType.STAFF_ECERAN) {
                        TextButton(
                            onClick = {
                                editingAccount = null
                                showAccountEditor = true
                            },
                            modifier = Modifier.testTag("mutation_add_account_topbar_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Tambah Akun",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (activeCategoryType == FinancialAccountType.BANK) "+ Bank" else "+ Kas")
                        }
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
                    dialogInitialType = CashJournalType.ACCOUNT_TRANSFER
                    dialogInitialFromId = selectedAccountId
                    dialogInitialToId = null
                    showJournalDialog = true
                },
                icon = { Icon(Icons.Filled.SwapHoriz, contentDescription = null) },
                text = { Text("Pindah / Jurnal") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("mutation_add_journal_fab")
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .scaffoldImeContentPadding(innerPadding),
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
                // 1. Category Switcher (Kas Tunai, Kas Bank, optional Kas Eceran)
                item(key = "mutation_category_switcher", contentType = "switcher") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AccountSwitchTile(
                            title = "Kas Tunai",
                            subtitle = "${multiAccountSnapshot.cashAccounts.size} akun",
                            balance = multiAccountSnapshot.totalCashBalance,
                            icon = Icons.Filled.Payments,
                            selected = activeCategoryType == FinancialAccountType.CASH,
                            accent = MaterialTheme.colorScheme.primary,
                            onClick = {
                                activeCategoryType = FinancialAccountType.CASH
                                selectedAccountId = null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mutation_switch_cash")
                        )
                        AccountSwitchTile(
                            title = "Kas Bank",
                            subtitle = "${multiAccountSnapshot.bankAccounts.size} bank",
                            balance = multiAccountSnapshot.totalBankBalance,
                            icon = Icons.Filled.AccountBalance,
                            selected = activeCategoryType == FinancialAccountType.BANK,
                            accent = MaterialTheme.colorScheme.tertiary,
                            onClick = {
                                activeCategoryType = FinancialAccountType.BANK
                                selectedAccountId = null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mutation_switch_bank")
                        )
                        if (multiAccountSnapshot.staffEceranAccounts.isNotEmpty()) {
                            AccountSwitchTile(
                                title = "Kas Eceran",
                                subtitle = "${multiAccountSnapshot.staffEceranAccounts.size} staf",
                                balance = multiAccountSnapshot.totalStaffEceranBalance,
                                icon = Icons.Filled.Person,
                                selected = activeCategoryType == FinancialAccountType.STAFF_ECERAN,
                                accent = MaterialTheme.colorScheme.secondary,
                                onClick = {
                                    activeCategoryType = FinancialAccountType.STAFF_ECERAN
                                    selectedAccountId = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mutation_switch_staff_eceran")
                            )
                        }
                    }
                }

                // 2. Per-Account Selector Strip (Individual Accounts only — top tiles show combined total & reset filter)
                item(key = "mutation_account_strip", contentType = "account_strip") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "DAFTAR ${activeCategoryType.label.uppercase()} (${categoryAccounts.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (categoryAccounts.size > 2) {
                                    Text(
                                        text = "Geser →",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = activeAccent
                                    )
                                }
                            }
                            if (activeCategoryType != FinancialAccountType.STAFF_ECERAN) {
                                Text(
                                    text = "+ Tambah",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = activeAccent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            editingAccount = null
                                            showAccountEditor = true
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                        .testTag("mutation_add_account_inline")
                                )
                            }
                        }

                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mutation_account_horizontal_strip"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(end = 12.dp, top = 2.dp, bottom = 2.dp)
                        ) {
                            items(categoryAccounts, key = { it.account.id }) { summary ->
                                val isSelected = selectedAccountId == summary.account.id
                                IndividualAccountCard(
                                    summary = summary,
                                    selected = isSelected,
                                    accent = activeAccent,
                                    onSelect = {
                                        selectedAccountId = if (isSelected) null else summary.account.id
                                    },
                                    onEdit = {
                                        editingAccount = summary.account
                                        showAccountEditor = true
                                    },
                                    onSetDefault = {
                                        appViewModel.setDefaultQuickPayAccount(summary.account)
                                    }
                                )
                            }
                        }
                    }
                }

                // 3. Selected Scope Summary & Quick Actions Card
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
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "SALDO AKHIR • ${report.title.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = Formatters.formatRupiah(report.finalBalance),
                                    style = TabularNumericStyle.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                                    color = if (report.finalBalance < 0.0) MaterialTheme.colorScheme.error else activeAccent,
                                    modifier = Modifier.testTag("mutation_final_balance")
                                )
                                if (report.subtitle.isNotBlank()) {
                                    Text(
                                        text = report.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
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
                                        dialogInitialType = CashJournalType.ACCOUNT_TRANSFER
                                        dialogInitialFromId = if (activeCategoryType == FinancialAccountType.STAFF_ECERAN) {
                                            multiAccountSnapshot.defaultCashAccount?.account?.id
                                        } else {
                                            selectedAccountId
                                        }
                                        dialogInitialToId = if (activeCategoryType == FinancialAccountType.STAFF_ECERAN) {
                                            selectedAccountId ?: categoryAccounts.firstOrNull()?.account?.id
                                        } else {
                                            null
                                        }
                                        showJournalDialog = true
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("mutation_quick_transfer")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SwapHoriz,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (activeCategoryType == FinancialAccountType.STAFF_ECERAN) "Isi Kas Eceran" else "Pindah Saldo",
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        editingJournal = null
                                        dialogInitialType = CashJournalType.INCOME_OTHER
                                        dialogInitialFromId = null
                                        dialogInitialToId = selectedAccountId
                                        showJournalDialog = true
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("mutation_quick_income_other")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Savings,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Catat Pemasukan", fontSize = 12.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // 4. Mutation Category Filter Chips
                item(key = "mutation_category_chips", contentType = "filters") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        items(CashMutationCategory.entries, key = { it.name }) { cat ->
                            val count = categoryCounts[cat] ?: 0
                            FilterChip(
                                selected = selectedMutationCategory == cat,
                                onClick = { selectedMutationCategory = cat },
                                label = { Text("${cat.label} ($count)", fontSize = 12.sp) },
                                modifier = Modifier.testTag("mutation_filter_${cat.name}")
                            )
                        }
                    }
                }

                // 5. Mutation History List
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
                                    text = if (selectedMutationCategory == CashMutationCategory.ALL) {
                                        "Belum ada mutasi pada ${report.title}"
                                    } else {
                                        "Tidak ada mutasi kategori ${selectedMutationCategory.label}"
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Gunakan Pindah Saldo antar Kas/Bank/Eceran atau Catat Pemasukan untuk bunga, bonus, modal, dan koreksi saldo.",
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

                // 6. Initial Balance Anchor Row
                if (selectedMutationCategory == CashMutationCategory.ALL) {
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
                                        text = "Saldo Awal • ${report.title}",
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

    if (showAccountEditor) {
        val currentTarget = editingAccount
        val sameTypeCount = categoryAccounts.size
        val allowDelete = currentTarget != null &&
            currentTarget.resolvedType() != FinancialAccountType.STAFF_ECERAN &&
            sameTypeCount > 1

        FinancialAccountEditorDialog(
            existing = currentTarget,
            initialType = if (activeCategoryType == FinancialAccountType.BANK) {
                FinancialAccountType.BANK
            } else {
                FinancialAccountType.CASH
            },
            canDelete = allowDelete,
            onDismiss = {
                showAccountEditor = false
                editingAccount = null
            },
            onSave = { account ->
                appViewModel.saveFinancialAccount(account) {
                    showAccountEditor = false
                    editingAccount = null
                }
            },
            onDelete = { acc ->
                showAccountEditor = false
                editingAccount = null
                deletingAccount = acc
            }
        )
    }

    val deleteAccTarget = deletingAccount
    if (deleteAccTarget != null) {
        AdminPinDeleteConfirmDialog(
            appViewModel = appViewModel,
            itemTitle = "Hapus Akun \"${deleteAccTarget.name}\"?",
            itemDescription = "Menghapus akun akan mengalihkan riwayat lama yang merujuk akun ini ke akun default kategori terkait. Lanjutkan?",
            onDismiss = { deletingAccount = null },
            onDeleteAuthorized = {
                appViewModel.deleteFinancialAccount(deleteAccTarget)
                if (selectedAccountId == deleteAccTarget.id) selectedAccountId = null
                deletingAccount = null
            }
        )
    }

    if (showJournalDialog) {
        CashJournalEntryDialog(
            existing = editingJournal,
            initialType = dialogInitialType,
            initialAccount = if (activeCategoryType == FinancialAccountType.BANK) PaymentMethod.BANK else PaymentMethod.CASH,
            currentCashBalance = financialSummary.currentCashBalance,
            currentBankBalance = financialSummary.currentBankBalance,
            accountSnapshot = multiAccountSnapshot,
            initialFromAccountId = dialogInitialFromId,
            initialToAccountId = dialogInitialToId,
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
                        onComplete = { showJournalDialog = false }
                    )
                }
            }
        )
    }

    val deleteTarget = deletingJournal
    if (deleteTarget != null) {
        AdminPinDeleteConfirmDialog(
            appViewModel = appViewModel,
            itemTitle = "Hapus Jurnal Kas?",
            itemDescription = "Hapus \"${deleteTarget.resolvedEntryType().title}\" sebesar ${Formatters.formatRupiah(deleteTarget.amount)}? Saldo akun terkait akan otomatis disesuaikan kembali.",
            onDismiss = { deletingJournal = null },
            onDeleteAuthorized = {
                appViewModel.deleteCashJournal(
                    entryId = deleteTarget.id,
                    label = deleteTarget.resolvedEntryType().shortLabel
                )
                deletingJournal = null
            }
        )
    }
}

@Composable
private fun IndividualAccountCard(
    summary: AccountBalanceSummary,
    selected: Boolean,
    accent: Color,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onSetDefault: () -> Unit
) {
    val acc = summary.account
    val isStaff = acc.resolvedType() == FinancialAccountType.STAFF_ECERAN

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .width(168.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onSelect)
            .testTag("account_card_${acc.id}")
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (acc.defaultQuickPay) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accent.copy(alpha = 0.18f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = "Default Cepat",
                                tint = accent,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = "DEFAULT",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                color = accent
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (isStaff) "KAS KARYAWAN" else acc.resolvedType().label.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "Ubah Nama / Edit Akun",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(onClick = onEdit)
                        .padding(2.dp)
                        .testTag("edit_account_${acc.id}")
                )
            }

            Text(
                text = acc.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = Formatters.formatRupiah(summary.currentBalance),
                style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                color = if (summary.currentBalance < 0.0) MaterialTheme.colorScheme.error else accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val metaLine = when {
                acc.accountNumber.isNotBlank() -> buildString {
                    append(acc.accountNumber)
                    if (acc.accountHolderName.isNotBlank()) append(" • ${acc.accountHolderName}")
                }
                isStaff && acc.linkedStaffName.isNotBlank() -> "Pegangan ${acc.linkedStaffName}"
                !acc.defaultQuickPay && !isStaff -> "Jadikan Default"
                else -> "Siap dipakai nota"
            }

            if (!acc.defaultQuickPay && !isStaff && acc.accountNumber.isBlank()) {
                Text(
                    text = "★ Jadikan Default Cepat",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    color = accent,
                    modifier = Modifier
                        .clickable(onClick = onSetDefault)
                        .testTag("set_default_${acc.id}")
                )
            } else {
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AccountSwitchTile(
    title: String,
    subtitle: String,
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = Formatters.formatRupiah(balance),
                style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                color = if (balance < 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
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

    val isInternalNeutral = row.amountIn > 0.0 && row.amountOut > 0.0 &&
        kotlin.math.abs(row.amountIn - row.amountOut) < 0.0001
    val amountColor = when {
        isInternalNeutral -> MaterialTheme.colorScheme.secondary
        row.isInflow -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
    }
    val amountText = when {
        isInternalNeutral -> "⇄ ${Formatters.formatRupiah(row.amountIn)}"
        row.isInflow -> "+${Formatters.formatRupiah(row.amountIn)}"
        else -> "-${Formatters.formatRupiah(row.amountOut)}"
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
                            maxLines = 3,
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
