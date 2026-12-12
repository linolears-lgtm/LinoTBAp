package com.example.ui.screens.ledger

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CashJournalEntry
import com.example.data.model.CashJournalType
import com.example.data.model.PaymentMethod
import com.example.data.model.SalesTransaction
import com.example.data.model.WeighingTransaction
import com.example.domain.CommodityRules
import com.example.domain.Formatters
import com.example.domain.MultiAccountFinancialSnapshot
import androidx.compose.ui.text.input.ImeAction
import com.example.ui.components.CurrencyVisualTransformation
import com.example.ui.components.KeyboardAwareFormDialog
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.viewmodel.FinancialSummary
import java.util.Locale

private data class CustomerFinanceRow(
    val customerName: String,
    val txCount: Int,
    val totalValue: Double,
    val cashAmount: Double,
    val bankAmount: Double,
    val unpaidAmount: Double
)

@Composable
fun LedgerFinanceTab(
    summary: FinancialSummary,
    accountSnapshot: MultiAccountFinancialSnapshot = MultiAccountFinancialSnapshot(),
    purchases: List<WeighingTransaction>,
    sales: List<SalesTransaction>,
    cashJournals: List<CashJournalEntry> = emptyList(),
    onSaveInitialBalances: (Double, Double) -> Unit,
    onOpenExpenseBook: () -> Unit = {},
    onOpenCashMutation: (PaymentMethod) -> Unit = {},
    onSaveCashJournal: (CashJournalEntry) -> Unit = {}
) {
    var showInitialBalanceDialog by remember { mutableStateOf(false) }
    var showJournalDialog by remember { mutableStateOf(false) }
    var journalInitialType by remember { mutableStateOf(CashJournalType.ACCOUNT_TRANSFER) }

    val sellerRows = remember(purchases) {
        purchases
            .groupBy { it.sellerName.trim().lowercase(Locale("id", "ID")) }
            .values
            .mapNotNull { list ->
                val display = list.firstOrNull()?.sellerName?.trim().orEmpty()
                if (display.isEmpty()) return@mapNotNull null
                CustomerFinanceRow(
                    customerName = display,
                    txCount = list.size,
                    totalValue = list.sumOf { it.totalPrice },
                    cashAmount = list.sumOf { it.cashPaid },
                    bankAmount = list.sumOf { it.bankPaid },
                    unpaidAmount = list.sumOf { it.unpaidAmount }
                )
            }
            .sortedWith(compareByDescending<CustomerFinanceRow> { it.unpaidAmount }.thenByDescending { it.totalValue })
    }

    val buyerRows = remember(sales) {
        sales
            .groupBy { it.buyerName.trim().lowercase(Locale("id", "ID")) }
            .values
            .mapNotNull { list ->
                val display = list.firstOrNull()?.buyerName?.trim().orEmpty()
                if (display.isEmpty()) return@mapNotNull null
                CustomerFinanceRow(
                    customerName = display,
                    txCount = list.size,
                    totalValue = list.sumOf { it.totalRevenue },
                    cashAmount = list.sumOf { it.cashReceived },
                    bankAmount = list.sumOf { it.bankReceived },
                    unpaidAmount = list.sumOf { it.unpaidAmount }
                )
            }
            .sortedWith(compareByDescending<CustomerFinanceRow> { it.unpaidAmount }.thenByDescending { it.totalValue })
    }

    val adaptive = LocalAdaptiveLayout.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = adaptive.maxContentWidth),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Cash & Bank live balances card
        item(key = "finance_balances_card") {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SALDO KAS TUNAI & KAS BANK",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        OutlinedButton(
                            onClick = { showInitialBalanceDialog = true },
                            modifier = Modifier
                                .height(40.dp)
                                .testTag("edit_initial_balances_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Atur Saldo Awal",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Saldo Awal", fontSize = 12.sp)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CashBalanceBox(
                            title = "Kas Tunai",
                            currentBalance = summary.currentCashBalance,
                            initialBalance = summary.initialCashBalance,
                            cashIn = summary.totalCashInSales + summary.totalDebtCashIn + summary.totalJournalCashIn,
                            cashOut = summary.totalCashOutPurchases + summary.totalDebtCashOut + summary.totalCashOutExpenses + summary.totalJournalCashOut,
                            icon = Icons.Filled.Payments,
                            accent = MaterialTheme.colorScheme.primary,
                            onClick = { onOpenCashMutation(PaymentMethod.CASH) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("finance_cash_box")
                        )
                        CashBalanceBox(
                            title = "Kas Bank",
                            currentBalance = summary.currentBankBalance,
                            initialBalance = summary.initialBankBalance,
                            cashIn = summary.totalBankInSales + summary.totalDebtBankIn + summary.totalJournalBankIn,
                            cashOut = summary.totalBankOutPurchases + summary.totalDebtBankOut + summary.totalBankOutExpenses + summary.totalJournalBankOut,
                            icon = Icons.Filled.AccountBalance,
                            accent = MaterialTheme.colorScheme.tertiary,
                            onClick = { onOpenCashMutation(PaymentMethod.BANK) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("finance_bank_box")
                        )
                    }

                    if (accountSnapshot.allAccountSummaries.size > 2 || accountSnapshot.staffEceranAccounts.isNotEmpty()) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "RINCIAN SALDO PER AKUN (${accountSnapshot.allAccountSummaries.size})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                accountSnapshot.allAccountSummaries.forEach { accSummary ->
                                    val acc = accSummary.account
                                    val targetMethod = if (acc.resolvedType() == com.example.data.model.FinancialAccountType.BANK) {
                                        PaymentMethod.BANK
                                    } else {
                                        PaymentMethod.CASH
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MaterialTheme.shapes.extraSmall)
                                            .clickable { onOpenCashMutation(targetMethod) }
                                            .padding(vertical = 3.dp, horizontal = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = acc.displayTitle() + if (acc.defaultQuickPay) " ★" else "",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val subtitle = acc.displaySubtitle()
                                            if (subtitle.isNotBlank()) {
                                                Text(
                                                    text = subtitle,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Text(
                                            text = Formatters.formatRupiah(accSummary.currentBalance),
                                            style = TabularNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                            color = if (accSummary.currentBalance < 0.0) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Jurnal Kas, Pindah Saldo & Catat Pemasukan Action Strip
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                MaterialTheme.shapes.medium
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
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
                                    Icon(
                                        imageVector = Icons.Filled.SwapHoriz,
                                        contentDescription = "Jurnal Kas & Pindah Saldo",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Pindah Saldo & Jurnal Kas",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (cashJournals.isEmpty()) {
                                                "Ketuk kartu kas di atas untuk kelola akun & mutasi"
                                            } else {
                                                "${cashJournals.size} jurnal tercatat • Ketuk kartu kas untuk mutasi"
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Button(
                                    onClick = {
                                        journalInitialType = CashJournalType.ACCOUNT_TRANSFER
                                        showJournalDialog = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .height(38.dp)
                                        .testTag("finance_add_journal_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SwapHoriz,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Pindah Saldo", fontSize = 12.sp)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        journalInitialType = CashJournalType.INCOME_OTHER
                                        showJournalDialog = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .testTag("finance_quick_income_other")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Savings,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Catat Pemasukan", fontSize = 11.sp, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        journalInitialType = CashJournalType.CAPITAL_IN
                                        showJournalDialog = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .testTag("finance_quick_capital_topup")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Tambah Modal", fontSize = 11.sp, maxLines = 1)
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DebtSummaryChip(
                            label = "Total Utang (${summary.activePayablePartyCount} orang)",
                            amount = summary.totalPayableToSellers,
                            accent = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        DebtSummaryChip(
                            label = "Total Piutang (${summary.activeReceivablePartyCount} orang)",
                            amount = summary.totalReceivableFromBuyers,
                            accent = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ReceiptLong,
                                    contentDescription = "Total Pengeluaran",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "Total Pengeluaran Operasional",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = Formatters.formatRupiah(summary.totalExpenses),
                                        style = TabularNumericStyle.copy(fontSize = 14.sp),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    Text(
                                        text = "Tunai ${Formatters.formatRupiah(summary.totalCashOutExpenses)} • Bank ${Formatters.formatRupiah(summary.totalBankOutExpenses)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            TextButton(
                                onClick = onOpenExpenseBook,
                                modifier = Modifier.testTag("finance_open_expenses_button")
                            ) {
                                Text("Buka Buku", fontSize = 12.sp)
                            }
                        }
                    }

                    if (summary.totalOtherIncome > 0.5) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.11f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Savings,
                                        contentDescription = "Pemasukan Lain",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Total Pemasukan Lain (Bunga/Bonus/dll)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = Formatters.formatRupiah(summary.totalOtherIncome),
                                            style = TabularNumericStyle.copy(fontSize = 14.sp),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        journalInitialType = CashJournalType.INCOME_OTHER
                                        showJournalDialog = true
                                    }
                                ) {
                                    Text("+ Catat", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sellers financial ledger
        item(key = "finance_sellers_header") {
            Text(
                text = "KEUANGAN NASABAH PENJUAL (PEMBELIAN)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (sellerRows.isEmpty()) {
            item(key = "finance_sellers_empty") {
                EmptyFinanceCard("Belum ada transaksi pembelian tercatat.")
            }
        } else if (adaptive.useTwoColumnCards) {
            val pairedSellers = sellerRows.chunked(2)
            items(pairedSellers, key = { pair -> "seller_pair_${pair.first().customerName}" }) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        CustomerFinanceCard(
                            row = pair[0],
                            unpaidLabel = "Sisa Hutang",
                            unpaidAccent = MaterialTheme.colorScheme.error
                        )
                    }
                    if (pair.size > 1) {
                        Box(modifier = Modifier.weight(1f)) {
                            CustomerFinanceCard(
                                row = pair[1],
                                unpaidLabel = "Sisa Hutang",
                                unpaidAccent = MaterialTheme.colorScheme.error
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        } else {
            items(sellerRows, key = { "seller_${it.customerName}" }) { row ->
                CustomerFinanceCard(
                    row = row,
                    unpaidLabel = "Sisa Hutang",
                    unpaidAccent = MaterialTheme.colorScheme.error
                )
            }
        }

        // Buyers financial ledger
        item(key = "finance_buyers_header") {
            Text(
                text = "KEUANGAN NASABAH PEMBELI (PENJUALAN)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (buyerRows.isEmpty()) {
            item(key = "finance_buyers_empty") {
                EmptyFinanceCard("Belum ada transaksi penjualan tercatat.")
            }
        } else if (adaptive.useTwoColumnCards) {
            val pairedBuyers = buyerRows.chunked(2)
            items(pairedBuyers, key = { pair -> "buyer_pair_${pair.first().customerName}" }) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        CustomerFinanceCard(
                            row = pair[0],
                            unpaidLabel = "Sisa Piutang",
                            unpaidAccent = MaterialTheme.colorScheme.secondary
                        )
                    }
                    if (pair.size > 1) {
                        Box(modifier = Modifier.weight(1f)) {
                            CustomerFinanceCard(
                                row = pair[1],
                                unpaidLabel = "Sisa Piutang",
                                unpaidAccent = MaterialTheme.colorScheme.secondary
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        } else {
            items(buyerRows, key = { "buyer_${it.customerName}" }) { row ->
                CustomerFinanceCard(
                    row = row,
                    unpaidLabel = "Sisa Piutang",
                    unpaidAccent = MaterialTheme.colorScheme.secondary
                )
            }
        }

        item(key = "finance_bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showInitialBalanceDialog) {
        InitialBalanceDialog(
            initialCash = summary.initialCashBalance,
            initialBank = summary.initialBankBalance,
            onDismiss = { showInitialBalanceDialog = false },
            onSave = { cash, bank ->
                onSaveInitialBalances(cash, bank)
                showInitialBalanceDialog = false
            }
        )
    }

    if (showJournalDialog) {
        CashJournalEntryDialog(
            initialType = journalInitialType,
            initialAccount = PaymentMethod.CASH,
            currentCashBalance = summary.currentCashBalance,
            currentBankBalance = summary.currentBankBalance,
            accountSnapshot = accountSnapshot,
            onDismiss = { showJournalDialog = false },
            onSave = { entry ->
                onSaveCashJournal(entry)
                showJournalDialog = false
            }
        )
    }
}

@Composable
private fun CashBalanceBox(
    title: String,
    currentBalance: Double,
    initialBalance: Double,
    cashIn: Double,
    cashOut: Double,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .border(1.dp, accent.copy(alpha = 0.35f), MaterialTheme.shapes.medium)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Lihat mutasi $title",
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = Formatters.formatRupiah(currentBalance),
                style = TabularNumericStyle.copy(fontSize = 15.sp),
                color = if (currentBalance < 0.0) MaterialTheme.colorScheme.error else accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Awal: ${Formatters.formatRupiah(initialBalance)}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "+${Formatters.formatRupiah(cashIn)} / -${Formatters.formatRupiah(cashOut)}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Lihat mutasi",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                color = accent
            )
        }
    }
}

@Composable
private fun DebtSummaryChip(
    label: String,
    amount: Double,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = accent.copy(alpha = 0.12f),
        modifier = modifier.border(1.dp, accent.copy(alpha = 0.35f), MaterialTheme.shapes.small)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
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
                text = Formatters.formatRupiah(amount),
                style = TabularNumericStyle.copy(fontSize = 14.sp),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CustomerFinanceCard(
    row: CustomerFinanceRow,
    unpaidLabel: String,
    unpaidAccent: Color
) {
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.customerName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${row.txCount} transaksi • Total ${Formatters.formatRupiah(row.totalValue)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (row.unpaidAmount > 0.5) {
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = unpaidAccent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "$unpaidLabel: ${Formatters.formatRupiah(row.unpaidAmount)}",
                            style = TabularNumericStyle.copy(fontSize = 11.sp),
                            color = unpaidAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    ) {
                        Text(
                            text = "Lunas",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Tunai: ${Formatters.formatRupiah(row.cashAmount)}",
                    style = TabularNumericStyle.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Bank: ${Formatters.formatRupiah(row.bankAmount)}",
                    style = TabularNumericStyle.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EmptyFinanceCard(message: String) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun InitialBalanceDialog(
    initialCash: Double,
    initialBank: Double,
    onDismiss: () -> Unit,
    onSave: (Double, Double) -> Unit
) {
    var cashInput by remember(initialCash) {
        mutableStateOf(Formatters.formatCurrencyForInput(initialCash))
    }
    var bankInput by remember(initialBank) {
        mutableStateOf(Formatters.formatCurrencyForInput(initialBank))
    }

    KeyboardAwareFormDialog(
        onDismissRequest = onDismiss,
        title = "Atur Saldo Kas Awal",
        subtitle = "Saldo awal menjadi dasar perhitungan Kas Tunai dan Kas Bank.",
        actions = {
            TextButton(onClick = onDismiss) { Text("Batal") }
            Button(
                onClick = {
                    onSave(
                        CommodityRules.parseDecimalInput(cashInput),
                        CommodityRules.parseDecimalInput(bankInput)
                    )
                },
                modifier = Modifier.testTag("save_initial_balances_button")
            ) {
                Text("Simpan", fontWeight = FontWeight.Bold)
            }
        }
    ) {
        Text(
            text = "Setiap pembelian, penjualan, cicilan, jurnal kas, dan pengeluaran otomatis mengurangi atau menambah saldo.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = cashInput,
            onValueChange = { cashInput = CommodityRules.sanitizeCurrencyInput(it, maxLength = 15) },
            label = { Text("Saldo Kas Tunai Awal (Rp)") },
            prefix = { Text("Rp ") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next
            ),
            visualTransformation = CurrencyVisualTransformation,
            textStyle = TabularNumericStyle.copy(fontSize = 15.sp),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("initial_cash_input")
        )
        OutlinedTextField(
            value = bankInput,
            onValueChange = { bankInput = CommodityRules.sanitizeCurrencyInput(it, maxLength = 15) },
            label = { Text("Saldo Kas Bank Awal (Rp)") },
            prefix = { Text("Rp ") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done
            ),
            visualTransformation = CurrencyVisualTransformation,
            textStyle = TabularNumericStyle.copy(fontSize = 15.sp),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("initial_bank_input")
        )
    }
}
