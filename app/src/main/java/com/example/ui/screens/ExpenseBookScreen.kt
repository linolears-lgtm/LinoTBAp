package com.example.ui.screens

import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ExpenseEntry
import com.example.data.model.FinancialAccountType
import com.example.data.model.PaymentMethod
import com.example.data.model.SyncedExpenseEntry
import com.example.data.model.UiState
import com.example.domain.CommodityRules
import com.example.domain.Formatters
import com.example.domain.GlobalPeriodMode
import com.example.domain.GlobalReportCalculator
import com.example.domain.MultiAccountFinancialSnapshot
import com.example.ui.components.AdminPinDeleteConfirmDialog
import com.example.ui.components.CurrencyVisualTransformation
import com.example.ui.components.EditableComboBox
import com.example.ui.components.KeyboardAwareFormDialog
import com.example.ui.components.bringIntoViewOnFocus
import com.example.data.model.MenuLayoutScope
import com.example.ui.components.ProvideMenuLayoutScale
import com.example.ui.components.scaffoldImeContentPadding
import com.example.ui.components.screenScaffoldInsets
import com.example.ui.screens.ledger.AccountPickerDropdown
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.viewmodel.AppViewModel
import java.util.Calendar
import java.util.Locale

private enum class ExpenseFilterPeriod(val label: String) {
    MONTHLY("Bulanan"),
    MULTI_MONTH("Multi-Bulan"),
    YEARLY("Tahunan"),
    ALL("Semua")
}

private enum class ExpenseMethodFilter(val label: String) {
    ALL("Semua"),
    CASH("Kas Tunai"),
    BANK("Kas Bank")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseBookScreen(
    appViewModel: AppViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToGlobalReport: () -> Unit = {}
) {
    val expensesState by appViewModel.expensesState.collectAsStateWithLifecycle()
    val savedExpenseCategories by appViewModel.savedExpenseCategories.collectAsStateWithLifecycle()
    val financialSummary by appViewModel.financialSummary.collectAsStateWithLifecycle()
    val multiAccountSnapshot by appViewModel.multiAccountSnapshot.collectAsStateWithLifecycle()
    val statusBanner by appViewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        appViewModel.clearStatusBanner()
    }

    val nowCal = remember { Calendar.getInstance() }
    val currentYear = nowCal.get(Calendar.YEAR)
    val currentMonth = nowCal.get(Calendar.MONTH)

    var periodMode by remember { mutableStateOf(ExpenseFilterPeriod.MONTHLY) }
    var singleMonth by remember { mutableIntStateOf(currentMonth) }
    var singleYear by remember { mutableIntStateOf(currentYear) }
    var startMonth by remember { mutableIntStateOf((currentMonth - 2).coerceAtLeast(0)) }
    var startYear by remember { mutableIntStateOf(currentYear) }
    var endMonth by remember { mutableIntStateOf(currentMonth) }
    var endYear by remember { mutableIntStateOf(currentYear) }
    var yearlyYear by remember { mutableIntStateOf(currentYear) }

    var selectedCategoryFilter by remember { mutableStateOf<String?>(null) }
    var categoryDropdownOpen by remember { mutableStateOf(false) }
    var methodFilter by remember { mutableStateOf(ExpenseMethodFilter.ALL) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<ExpenseEntry?>(null) }
    var deletingExpense by remember { mutableStateOf<ExpenseEntry?>(null) }

    val allSyncedExpenses = remember(expensesState) {
        (expensesState as? UiState.Success)?.data.orEmpty()
    }

    val yearOptions = remember(allSyncedExpenses, currentYear) {
        val cal = Calendar.getInstance()
        val years = mutableSetOf<Int>()
        allSyncedExpenses.forEach {
            cal.timeInMillis = it.expense.expenseDateMillis
            years.add(cal.get(Calendar.YEAR))
        }
        for (y in (currentYear - 4)..(currentYear + 1)) years.add(y)
        years.sortedDescending()
    }

    val periodBounds = remember(
        periodMode,
        singleMonth,
        singleYear,
        startMonth,
        startYear,
        endMonth,
        endYear,
        yearlyYear
    ) {
        when (periodMode) {
            ExpenseFilterPeriod.MONTHLY -> GlobalReportCalculator.computePeriodBounds(
                mode = GlobalPeriodMode.MONTHLY,
                singleMonth = singleMonth,
                singleYear = singleYear,
                startMonth = startMonth,
                startYear = startYear,
                endMonth = endMonth,
                endYear = endYear,
                yearlyYear = yearlyYear
            )

            ExpenseFilterPeriod.MULTI_MONTH -> GlobalReportCalculator.computePeriodBounds(
                mode = GlobalPeriodMode.MULTI_MONTH,
                singleMonth = singleMonth,
                singleYear = singleYear,
                startMonth = startMonth,
                startYear = startYear,
                endMonth = endMonth,
                endYear = endYear,
                yearlyYear = yearlyYear
            )

            ExpenseFilterPeriod.YEARLY -> GlobalReportCalculator.computePeriodBounds(
                mode = GlobalPeriodMode.YEARLY,
                singleMonth = singleMonth,
                singleYear = singleYear,
                startMonth = startMonth,
                startYear = startYear,
                endMonth = endMonth,
                endYear = endYear,
                yearlyYear = yearlyYear
            )

            ExpenseFilterPeriod.ALL -> null
        }
    }

    val filteredExpenses = remember(
        allSyncedExpenses,
        periodBounds,
        selectedCategoryFilter,
        methodFilter
    ) {
        allSyncedExpenses.filter { synced ->
            val exp = synced.expense
            val matchPeriod = periodBounds == null ||
                exp.expenseDateMillis in periodBounds.startMillis..periodBounds.endMillis
            val matchCategory = selectedCategoryFilter == null ||
                exp.categoryName.equals(selectedCategoryFilter, ignoreCase = true)
            val matchMethod = when (methodFilter) {
                ExpenseMethodFilter.ALL -> true
                ExpenseMethodFilter.CASH -> exp.resolvedPaymentMethod() == PaymentMethod.CASH
                ExpenseMethodFilter.BANK -> exp.resolvedPaymentMethod() == PaymentMethod.BANK
            }
            matchPeriod && matchCategory && matchMethod
        }
    }

    val filteredTotal = remember(filteredExpenses) {
        filteredExpenses.sumOf { it.expense.amount.coerceAtLeast(0.0) }
    }
    val filteredCashTotal = remember(filteredExpenses) {
        filteredExpenses
            .filter { it.expense.resolvedPaymentMethod() == PaymentMethod.CASH }
            .sumOf { it.expense.amount.coerceAtLeast(0.0) }
    }
    val filteredBankTotal = remember(filteredExpenses) {
        filteredExpenses
            .filter { it.expense.resolvedPaymentMethod() == PaymentMethod.BANK }
            .sumOf { it.expense.amount.coerceAtLeast(0.0) }
    }

    val adaptive = LocalAdaptiveLayout.current

    Scaffold(
        contentWindowInsets = screenScaffoldInsets(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Buku Pengeluaran",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${filteredExpenses.size} catatan • ${Formatters.formatRupiah(filteredTotal)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                },
                navigationIcon = {
                    if (!adaptive.isNavigationRailVisible) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("expense_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali"
                            )
                        }
                    }
                },
                actions = {
                    TextButton(
                        onClick = onNavigateToGlobalReport,
                        modifier = Modifier.testTag("expense_open_global_report_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Assessment,
                            contentDescription = "Laporan Global",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Neraca", fontSize = 12.sp)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateDialog = true },
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Catat Pengeluaran"
                    )
                },
                text = { Text("Catat Pengeluaran", fontWeight = FontWeight.SemiBold) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_expense_fab")
            )
        }
    ) { innerPadding ->
        ProvideMenuLayoutScale(MenuLayoutScope.DRAFT_EXPENSE) { menuSpec ->
            val spacingDp = (12f * menuSpec.paddingFactor).dp
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .scaffoldImeContentPadding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                when (val state = expensesState) {
                    is UiState.Loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    is UiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    is UiState.Success -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = adaptive.maxContentWidth),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 14.dp,
                                bottom = 92.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(spacingDp)
                        ) {
                        // Summary Card
                        item(key = "expense_summary_card", contentType = "summary") {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        MaterialTheme.shapes.large
                                    )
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
                                                text = periodBounds?.label?.uppercase(Locale("id", "ID"))
                                                    ?: "SEMUA PERIODE",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = Formatters.formatRupiah(filteredTotal),
                                                style = TabularNumericStyle.copy(fontSize = 22.sp),
                                                color = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.testTag("expense_filtered_total")
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = "${filteredExpenses.size} transaksi",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        ExpenseMiniSummaryBox(
                                            title = "Keluar Kas Tunai",
                                            amount = filteredCashTotal,
                                            subLabel = "Sisa kas: ${Formatters.formatRupiah(financialSummary.currentCashBalance)}",
                                            icon = Icons.Filled.Payments,
                                            accent = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        ExpenseMiniSummaryBox(
                                            title = "Keluar Kas Bank",
                                            amount = filteredBankTotal,
                                            subLabel = "Sisa bank: ${Formatters.formatRupiah(financialSummary.currentBankBalance)}",
                                            icon = Icons.Filled.AccountBalance,
                                            accent = MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        // Filter Card
                        item(key = "expense_filter_card", contentType = "filter") {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        MaterialTheme.shapes.large
                                    )
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "FILTER PERIODE & PERUNTUKAN",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        ExpenseFilterPeriod.entries.forEach { mode ->
                                            FilterChip(
                                                selected = periodMode == mode,
                                                onClick = { periodMode = mode },
                                                label = {
                                                    Text(
                                                        text = mode.label,
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("expense_period_${mode.name}")
                                            )
                                        }
                                    }

                                    when (periodMode) {
                                        ExpenseFilterPeriod.MONTHLY -> {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                IconButton(
                                                    onClick = {
                                                        if (singleMonth == 0) {
                                                            singleMonth = 11
                                                            singleYear -= 1
                                                        } else {
                                                            singleMonth -= 1
                                                        }
                                                    },
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .testTag("expense_prev_month")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                                        contentDescription = "Bulan Sebelumnya"
                                                    )
                                                }
                                                Box(modifier = Modifier.weight(1f)) {
                                                    ExpenseMonthYearRow(
                                                        selectedMonth = singleMonth,
                                                        selectedYear = singleYear,
                                                        years = yearOptions,
                                                        onMonthChange = { singleMonth = it },
                                                        onYearChange = { singleYear = it }
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        if (singleMonth == 11) {
                                                            singleMonth = 0
                                                            singleYear += 1
                                                        } else {
                                                            singleMonth += 1
                                                        }
                                                    },
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .testTag("expense_next_month")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                        contentDescription = "Bulan Berikutnya"
                                                    )
                                                }
                                            }
                                        }

                                        ExpenseFilterPeriod.MULTI_MONTH -> {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = {
                                                        val cal = Calendar.getInstance()
                                                        endYear = cal.get(Calendar.YEAR)
                                                        endMonth = cal.get(Calendar.MONTH)
                                                        cal.add(Calendar.MONTH, -2)
                                                        startYear = cal.get(Calendar.YEAR)
                                                        startMonth = cal.get(Calendar.MONTH)
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                ) { Text("3 Bln Terakhir", fontSize = 11.sp) }
                                                OutlinedButton(
                                                    onClick = {
                                                        val cal = Calendar.getInstance()
                                                        endYear = cal.get(Calendar.YEAR)
                                                        endMonth = cal.get(Calendar.MONTH)
                                                        cal.add(Calendar.MONTH, -5)
                                                        startYear = cal.get(Calendar.YEAR)
                                                        startMonth = cal.get(Calendar.MONTH)
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                ) { Text("6 Bln Terakhir", fontSize = 11.sp) }
                                            }
                                            if (adaptive.useTwoColumnCards) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Dari Bulan / Tahun",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                        Spacer(modifier = Modifier.height(4.dp))
                                                        ExpenseMonthYearRow(
                                                            selectedMonth = startMonth,
                                                            selectedYear = startYear,
                                                            years = yearOptions,
                                                            onMonthChange = { startMonth = it },
                                                            onYearChange = { startYear = it }
                                                        )
                                                    }
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Sampai Bulan / Tahun",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                        Spacer(modifier = Modifier.height(4.dp))
                                                        ExpenseMonthYearRow(
                                                            selectedMonth = endMonth,
                                                            selectedYear = endYear,
                                                            years = yearOptions,
                                                            onMonthChange = { endMonth = it },
                                                            onYearChange = { endYear = it }
                                                        )
                                                    }
                                                }
                                            } else {
                                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(
                                                        text = "Dari Bulan / Tahun",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    ExpenseMonthYearRow(
                                                        selectedMonth = startMonth,
                                                        selectedYear = startYear,
                                                        years = yearOptions,
                                                        onMonthChange = { startMonth = it },
                                                        onYearChange = { startYear = it }
                                                    )
                                                    Text(
                                                        text = "Sampai Bulan / Tahun",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    ExpenseMonthYearRow(
                                                        selectedMonth = endMonth,
                                                        selectedYear = endYear,
                                                        years = yearOptions,
                                                        onMonthChange = { endMonth = it },
                                                        onYearChange = { endYear = it }
                                                    )
                                                }
                                            }
                                        }

                                        ExpenseFilterPeriod.YEARLY -> {
                                            ExpenseYearDropdown(
                                                selectedYear = yearlyYear,
                                                years = yearOptions,
                                                onYearChange = { yearlyYear = it }
                                            )
                                        }

                                        ExpenseFilterPeriod.ALL -> Unit
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        ExposedDropdownMenuBox(
                                            expanded = categoryDropdownOpen,
                                            onExpandedChange = {
                                                if (savedExpenseCategories.isNotEmpty()) {
                                                    categoryDropdownOpen = it
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            OutlinedTextField(
                                                value = selectedCategoryFilter ?: "Semua Peruntukan",
                                                onValueChange = {},
                                                readOnly = true,
                                                label = { Text("Peruntukan") },
                                                trailingIcon = {
                                                    ExposedDropdownMenuDefaults.TrailingIcon(
                                                        expanded = categoryDropdownOpen
                                                    )
                                                },
                                                singleLine = true,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
                                                    .testTag("expense_filter_category_dropdown")
                                            )
                                            ExposedDropdownMenu(
                                                expanded = categoryDropdownOpen,
                                                onDismissRequest = { categoryDropdownOpen = false }
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("Semua Peruntukan") },
                                                    onClick = {
                                                        selectedCategoryFilter = null
                                                        categoryDropdownOpen = false
                                                    }
                                                )
                                                savedExpenseCategories.forEach { cat ->
                                                    DropdownMenuItem(
                                                        text = { Text(cat) },
                                                        onClick = {
                                                            selectedCategoryFilter = cat
                                                            categoryDropdownOpen = false
                                                        }
                                                    )
                                                }
                                            }
                                        }

                                        if (selectedCategoryFilter != null) {
                                            IconButton(
                                                onClick = { selectedCategoryFilter = null },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("expense_clear_category_filter")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Close,
                                                    contentDescription = "Hapus filter peruntukan",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ExpenseMethodFilter.entries.forEach { mf ->
                                            FilterChip(
                                                selected = methodFilter == mf,
                                                onClick = { methodFilter = mf },
                                                label = { Text(mf.label, fontSize = 11.sp) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("expense_method_filter_${mf.name}")
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // List Header
                        item(key = "expense_list_header", contentType = "section_header") {
                            Text(
                                text = "DAFTAR CATATAN PENGELUARAN (${filteredExpenses.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }

                        if (filteredExpenses.isEmpty()) {
                            item(key = "expense_empty_card", contentType = "empty_box") {
                                Surface(
                                    shape = MaterialTheme.shapes.large,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant,
                                            MaterialTheme.shapes.large
                                        )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ReceiptLong,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(38.dp)
                                        )
                                        Text(
                                            text = if (allSyncedExpenses.isEmpty()) {
                                                "Belum ada catatan pengeluaran"
                                            } else {
                                                "Tidak ada pengeluaran sesuai filter"
                                            },
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = "Catat gaji karyawan, beli bensin, biaya operasional, dll. Nama peruntukan otomatis diingat untuk input berikutnya.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Button(
                                            onClick = { showCreateDialog = true },
                                            modifier = Modifier.testTag("empty_add_expense_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Catat Pengeluaran")
                                        }
                                    }
                                }
                            }
                        } else if (adaptive.useTwoColumnCards) {
                            val pairs = filteredExpenses.chunked(2)
                            items(
                                items = pairs,
                                key = { pair -> "exp_pair_${pair.first().expense.id.ifBlank { pair.first().expense.expenseDateMillis.toString() }}" },
                                contentType = { "expense_pair_card" }
                            ) { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        ExpenseItemCard(
                                            synced = pair[0],
                                            onEdit = { editingExpense = pair[0].expense },
                                            onDelete = { deletingExpense = pair[0].expense }
                                        )
                                    }
                                    if (pair.size > 1) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            ExpenseItemCard(
                                                synced = pair[1],
                                                onEdit = { editingExpense = pair[1].expense },
                                                onDelete = { deletingExpense = pair[1].expense }
                                            )
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        } else {
                            items(
                                items = filteredExpenses,
                                key = { it.expense.id.ifBlank { "${it.expense.expenseDateMillis}_${it.expense.categoryName}" } },
                                contentType = { "expense_card" }
                            ) { synced ->
                                ExpenseItemCard(
                                    synced = synced,
                                    onEdit = { editingExpense = synced.expense },
                                    onDelete = { deletingExpense = synced.expense }
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }

    if (showCreateDialog) {
        ExpenseFormDialog(
            initialEntry = null,
            savedCategories = savedExpenseCategories,
            accountSnapshot = multiAccountSnapshot,
            onDismiss = { showCreateDialog = false },
            onSubmit = { newEntry ->
                appViewModel.saveExpense(
                    entry = newEntry,
                    onComplete = { showCreateDialog = false }
                )
            }
        )
    }

    editingExpense?.let { target ->
        ExpenseFormDialog(
            initialEntry = target,
            savedCategories = savedExpenseCategories,
            accountSnapshot = multiAccountSnapshot,
            onDismiss = { editingExpense = null },
            onSubmit = { updatedEntry ->
                appViewModel.updateExpense(
                    entry = updatedEntry,
                    onComplete = { editingExpense = null }
                )
            }
        )
    }

    deletingExpense?.let { target ->
        AdminPinDeleteConfirmDialog(
            appViewModel = appViewModel,
            itemTitle = "Hapus Catatan Pengeluaran?",
            itemDescription = "Pengeluaran \"${target.categoryName}\" sebesar ${Formatters.formatRupiah(target.amount)} (${target.resolvedPaymentMethod().label}) akan dihapus dan saldo kas otomatis dikembalikan.",
            onDismiss = { deletingExpense = null },
            onDeleteAuthorized = {
                appViewModel.deleteExpense(target.id, target.categoryName)
                deletingExpense = null
            }
        )
    }
}

@Composable
private fun ExpenseMiniSummaryBox(
    title: String,
    amount: Double,
    subLabel: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = Formatters.formatRupiah(amount),
                style = TabularNumericStyle.copy(fontSize = 14.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ExpenseItemCard(
    synced: SyncedExpenseEntry,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val exp = synced.expense
    val method = exp.resolvedPaymentMethod()
    val methodAccent = if (method == PaymentMethod.CASH) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.tertiary
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
            .testTag("expense_card_${exp.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = exp.categoryName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = Formatters.formatDateTime(exp.expenseDateMillis),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = methodAccent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = exp.accountName.ifBlank { method.label },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = methodAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Icon(
                            imageVector = if (synced.pendingSync) Icons.Filled.CloudUpload else Icons.Filled.CloudDone,
                            contentDescription = if (synced.pendingSync) "Menunggu sinkronisasi" else "Tersinkron",
                            tint = if (synced.pendingSync) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(
                    text = "-${Formatters.formatRupiah(exp.amount)}",
                    style = TabularNumericStyle.copy(fontSize = 15.sp),
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (exp.note.isNotBlank()) {
                Text(
                    text = exp.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("edit_expense_${exp.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Edit pengeluaran",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit", fontSize = 12.sp)
                }
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.testTag("delete_expense_${exp.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Hapus pengeluaran",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Hapus", fontSize = 12.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpenseFormDialog(
    initialEntry: ExpenseEntry?,
    savedCategories: List<String>,
    accountSnapshot: MultiAccountFinancialSnapshot,
    onDismiss: () -> Unit,
    onSubmit: (ExpenseEntry) -> Unit
) {
    val isEdit = initialEntry != null
    val availableAccounts = remember(accountSnapshot) {
        accountSnapshot.cashAccounts + accountSnapshot.bankAccounts + accountSnapshot.staffEceranAccounts
    }
    var categoryName by remember(initialEntry) {
        mutableStateOf(initialEntry?.categoryName.orEmpty())
    }
    var amountInput by remember(initialEntry) {
        mutableStateOf(
            if (initialEntry != null && initialEntry.amount > 0.0) {
                Formatters.formatCurrencyForInput(initialEntry.amount)
            } else {
                ""
            }
        )
    }
    var selectedAccountId by remember(initialEntry, availableAccounts) {
        val initId = initialEntry?.accountId?.takeIf { id -> availableAccounts.any { it.account.id == id } }
            ?: if (initialEntry?.resolvedPaymentMethod() == PaymentMethod.BANK) {
                accountSnapshot.defaultBankAccount?.account?.id
            } else {
                accountSnapshot.defaultCashAccount?.account?.id
            }
            ?: availableAccounts.firstOrNull()?.account?.id.orEmpty()
        mutableStateOf(initId)
    }
    val selectedAccount = remember(availableAccounts, selectedAccountId) {
        availableAccounts.firstOrNull { it.account.id == selectedAccountId } ?: availableAccounts.firstOrNull()
    }
    var selectedMethod by remember(initialEntry, selectedAccount) {
        mutableStateOf(
            when (selectedAccount?.account?.resolvedType()) {
                FinancialAccountType.BANK -> PaymentMethod.BANK
                FinancialAccountType.CASH, FinancialAccountType.STAFF_ECERAN -> PaymentMethod.CASH
                null -> initialEntry?.resolvedPaymentMethod() ?: PaymentMethod.CASH
            }
        )
    }
    var expenseDateMillis by remember(initialEntry) {
        mutableLongStateOf(initialEntry?.expenseDateMillis ?: System.currentTimeMillis())
    }
    var noteInput by remember(initialEntry) {
        mutableStateOf(initialEntry?.note.orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    KeyboardAwareFormDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEdit) "Edit Pengeluaran" else "Catat Pengeluaran",
                style = MaterialTheme.typography.titleLarge
            )
        },
        buttons = {
            TextButton(onClick = onDismiss) { Text("Batal") }
            Button(
                onClick = {
                    val cleanCategory = categoryName.trim()
                    val parsedAmount = CommodityRules.parseDecimalInput(amountInput)
                    when {
                        cleanCategory.isEmpty() -> {
                            validationError = "Peruntukan / kategori pengeluaran wajib diisi."
                        }
                        parsedAmount <= 0.0 -> {
                            validationError = "Nominal pengeluaran harus lebih dari Rp 0."
                        }
                        else -> {
                            val resolvedMethod = when (selectedAccount?.account?.resolvedType()) {
                                FinancialAccountType.BANK -> PaymentMethod.BANK
                                FinancialAccountType.CASH, FinancialAccountType.STAFF_ECERAN -> PaymentMethod.CASH
                                null -> selectedMethod
                            }
                            val entry = ExpenseEntry(
                                id = initialEntry?.id.orEmpty(),
                                userId = initialEntry?.userId.orEmpty(),
                                categoryName = cleanCategory.take(120),
                                amount = parsedAmount,
                                paymentMethod = resolvedMethod.name,
                                accountId = selectedAccount?.account?.id.orEmpty(),
                                accountName = selectedAccount?.account?.name.orEmpty(),
                                note = noteInput.trim().take(300),
                                expenseDateMillis = expenseDateMillis,
                                createdAt = initialEntry?.createdAt,
                                updatedAt = initialEntry?.updatedAt
                            )
                            onSubmit(entry)
                        }
                    }
                },
                modifier = Modifier.testTag("save_expense_button")
            ) {
                Text(
                    text = if (isEdit) "Simpan Perubahan" else "Simpan",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Date picker button
            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("expense_date_picker_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.DateRange,
                    contentDescription = "Pilih Tanggal",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Waktu: ${Formatters.formatDateTime(expenseDateMillis)}")
            }

            // Remembered custom category combobox
            EditableComboBox(
                label = "Peruntukan / Kategori",
                value = categoryName,
                onValueChange = {
                    categoryName = it
                    validationError = null
                },
                suggestions = savedCategories,
                placeholder = "Mis. Gaji Karyawan-A, Beli Bensin...",
                testTagPrefix = "expense_category_combobox",
                supportingText = "Peruntukan baru otomatis diingat untuk input berikutnya"
            )

            // Amount input
            OutlinedTextField(
                value = amountInput,
                onValueChange = {
                    amountInput = CommodityRules.sanitizeCurrencyInput(it, maxLength = 15)
                    validationError = null
                },
                label = { Text("Nominal Pengeluaran (Rp)") },
                prefix = { Text("Rp ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                visualTransformation = CurrencyVisualTransformation,
                textStyle = TabularNumericStyle.copy(fontSize = 16.sp),
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewOnFocus()
                    .testTag("expense_amount_input")
            )

            // Payment source selector (multi-account Cash / Bank / Staff Eceran)
            if (availableAccounts.isNotEmpty()) {
                AccountPickerDropdown(
                    label = "Sumber Dana (Potong Saldo Akun)",
                    accounts = availableAccounts,
                    selectedAccountId = selectedAccount?.account?.id.orEmpty(),
                    onSelect = { picked ->
                        selectedAccountId = picked.account.id
                        selectedMethod = if (picked.account.resolvedType() == FinancialAccountType.BANK) {
                            PaymentMethod.BANK
                        } else {
                            PaymentMethod.CASH
                        }
                    },
                    testTagPrefix = "expense_account_picker"
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Sumber Dana (Potong Saldo)",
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
                            modifier = Modifier
                                .weight(1f)
                                .testTag("expense_method_cash")
                        )
                        FilterChip(
                            selected = selectedMethod == PaymentMethod.BANK,
                            onClick = { selectedMethod = PaymentMethod.BANK },
                            label = { Text("Kas Bank") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("expense_method_bank")
                        )
                    }
                }
            }

            // Optional Note
            OutlinedTextField(
                value = noteInput,
                onValueChange = { noteInput = it.take(300) },
                label = { Text("Catatan / Keterangan (Opsional)") },
                placeholder = { Text("Mis. Pembayaran minggu ke-2, isi solar mobil...") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewOnFocus()
                    .testTag("expense_note_input")
            )

            if (!validationError.isNullOrBlank()) {
                Text(
                    text = validationError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = expenseDateMillis
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { picked ->
                            val prevCal = Calendar.getInstance().apply { timeInMillis = expenseDateMillis }
                            val pickedCal = Calendar.getInstance().apply { timeInMillis = picked }
                            pickedCal.set(Calendar.HOUR_OF_DAY, prevCal.get(Calendar.HOUR_OF_DAY))
                            pickedCal.set(Calendar.MINUTE, prevCal.get(Calendar.MINUTE))
                            pickedCal.set(Calendar.SECOND, prevCal.get(Calendar.SECOND))
                            expenseDateMillis = pickedCal.timeInMillis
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpenseMonthYearRow(
    selectedMonth: Int,
    selectedYear: Int,
    years: List<Int>,
    onMonthChange: (Int) -> Unit,
    onYearChange: (Int) -> Unit
) {
    val months = GlobalReportCalculator.fullMonthNames
    var monthExpanded by remember { mutableStateOf(false) }
    var yearExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ExposedDropdownMenuBox(
            expanded = monthExpanded,
            onExpandedChange = { monthExpanded = it },
            modifier = Modifier.weight(1.3f)
        ) {
            OutlinedTextField(
                value = months.getOrElse(selectedMonth) { "Januari" },
                onValueChange = {},
                readOnly = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = monthExpanded) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
            )
            ExposedDropdownMenu(
                expanded = monthExpanded,
                onDismissRequest = { monthExpanded = false }
            ) {
                months.forEachIndexed { idx, label ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            onMonthChange(idx)
                            monthExpanded = false
                        }
                    )
                }
            }
        }

        ExposedDropdownMenuBox(
            expanded = yearExpanded,
            onExpandedChange = { yearExpanded = it },
            modifier = Modifier.weight(1f)
        ) {
            OutlinedTextField(
                value = selectedYear.toString(),
                onValueChange = {},
                readOnly = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = yearExpanded) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
            )
            ExposedDropdownMenu(
                expanded = yearExpanded,
                onDismissRequest = { yearExpanded = false }
            ) {
                years.forEach { yr ->
                    DropdownMenuItem(
                        text = { Text(yr.toString()) },
                        onClick = {
                            onYearChange(yr)
                            yearExpanded = false
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpenseYearDropdown(
    selectedYear: Int,
    years: List<Int>,
    onYearChange: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = "Tahun $selectedYear (Jan – Des)",
            onValueChange = {},
            readOnly = true,
            label = { Text("Pilih Tahun") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
                .testTag("expense_year_dropdown")
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            years.forEach { yr ->
                DropdownMenuItem(
                    text = { Text("Tahun $yr (Jan – Des)") },
                    onClick = {
                        onYearChange(yr)
                        expanded = false
                    }
                )
            }
        }
    }
}
