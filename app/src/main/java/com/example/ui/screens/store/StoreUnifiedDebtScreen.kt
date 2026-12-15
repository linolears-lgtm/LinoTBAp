package com.example.ui.screens.store

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.unit.dp
import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.data.model.DebtActionMode
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.SalesTransaction
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.WeighingTransaction
import com.example.domain.Formatters
import com.example.domain.StoreFilterEngine
import com.example.domain.UnifiedDebtFilterState
import com.example.domain.UnifiedDebtModuleFilter
import com.example.domain.UnifiedDebtSortOption
import com.example.data.model.MenuLayoutScope
import com.example.domain.UnifiedDebtStatusFilter
import com.example.domain.UnifiedDebtTypeFilter
import com.example.ui.components.ProvideMenuLayoutScale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreUnifiedDebtScreen(
    contacts: List<CustomerContact>,
    hasilBumiPurchases: List<WeighingTransaction>,
    hasilBumiSales: List<SalesTransaction>,
    storeSales: List<StoreSale>,
    storePurchases: List<StorePurchase>,
    debtEntries: List<DebtLedgerEntry>,
    canAdminWrite: Boolean,
    onRequireUpgrade: (String) -> Unit,
    onOpenCustomerPayment: (
        contactName: String,
        contactType: ContactType,
        initialActionMode: DebtActionMode
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var filterState by remember { mutableStateOf(UnifiedDebtFilterState()) }
    var filterExpanded by remember { mutableStateOf(false) }

    val items = remember(
        contacts, hasilBumiPurchases, hasilBumiSales, storeSales, storePurchases, debtEntries, filterState
    ) {
        StoreFilterEngine.buildUnifiedDebtList(
            contacts = contacts,
            hasilBumiPurchases = hasilBumiPurchases,
            hasilBumiSales = hasilBumiSales,
            storeSales = storeSales,
            storePurchases = storePurchases,
            debtEntries = debtEntries,
            filter = filterState
        )
    }

    val totalReceivable = items.filter { it.isReceivable }.sumOf { it.outstandingAmount }
    val totalPayable = items.filter { !it.isReceivable }.sumOf { it.outstandingAmount }

    ProvideMenuLayoutScale(MenuLayoutScope.CUSTOMERS_DEBT) { menuSpec ->
        val spacingDp = (8f * menuSpec.paddingFactor).dp

        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(spacingDp)
        ) {
        // Summary KPI Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("Total Piutang", style = MaterialTheme.typography.labelSmall)
                    Text(
                        text = Formatters.formatRupiah(totalReceivable),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("Total Utang", style = MaterialTheme.typography.labelSmall)
                    Text(
                        text = Formatters.formatRupiah(totalPayable),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        // Info Banner: Filter View -> Routes to Unified Customer History Payment System
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Tampilan filter utang & piutang belum terbayar. Ketuk Bayar / Terima untuk langsung membuka sistem pembayaran & potong nota di Catatan Langganan.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
            )
        }

        // Compact Search + Collapsible Multi-Filter
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = filterState.searchQuery,
                onValueChange = { filterState = filterState.copy(searchQuery = it) },
                placeholder = { Text("Cari nama pelanggan / supplier...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (filterState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { filterState = filterState.copy(searchQuery = "") }) {
                            Icon(Icons.Default.Close, contentDescription = "Hapus")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("unified_debt_search_input")
            )
            val badge = filterState.activeExtraFilterCount
            BadgedBox(badge = { if (badge > 0) Badge { Text("$badge") } }) {
                FilterChip(
                    selected = filterExpanded || badge > 0,
                    onClick = { filterExpanded = !filterExpanded },
                    leadingIcon = { Icon(Icons.Default.FilterList, contentDescription = "Filter Utang Piutang") },
                    label = { Text("Filter") },
                    modifier = Modifier.testTag("unified_debt_filter_toggle")
                )
            }
        }

        AnimatedVisibility(visible = filterExpanded) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Filter Utang Piutang Terpadu", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { filterState = filterState.reset() }) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reset")
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UnifiedDebtModuleFilter.entries.forEach { m ->
                            FilterChip(
                                selected = filterState.moduleFilter == m,
                                onClick = { filterState = filterState.copy(moduleFilter = m) },
                                label = { Text(m.label) }
                            )
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UnifiedDebtTypeFilter.entries.forEach { t ->
                            FilterChip(
                                selected = filterState.typeFilter == t,
                                onClick = { filterState = filterState.copy(typeFilter = t) },
                                label = { Text(t.label) }
                            )
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UnifiedDebtStatusFilter.entries.forEach { s ->
                            FilterChip(
                                selected = filterState.statusFilter == s,
                                onClick = { filterState = filterState.copy(statusFilter = s) },
                                label = { Text(s.label) }
                            )
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UnifiedDebtSortOption.entries.forEach { sort ->
                            FilterChip(
                                selected = filterState.sortOption == sort,
                                onClick = { filterState = filterState.copy(sortOption = sort) },
                                label = { Text(sort.label) }
                            )
                        }
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(spacingDp)
        ) {
            if (items.isEmpty()) {
                item {
                    Text(
                        text = "Tidak ada data utang/piutang sesuai filter.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            } else {
                items(items, key = { "${it.sourceModule}|${it.isReceivable}|${it.contactName}" }) { item ->
                    Card(shape = RoundedCornerShape(14.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.contactName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (item.sourceModule == "TOKO_BARANG") {
                                                MaterialTheme.colorScheme.tertiaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            }
                                        ) {
                                            Text(
                                                text = "[${item.moduleLabel}]",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (item.isReceivable) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
                                        ) {
                                            Text(
                                                text = if (item.isReceivable) "Piutang" else "Utang",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = if (item.isPaid) "LUNAS" else Formatters.formatRupiah(item.outstandingAmount),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (item.isPaid) MaterialTheme.colorScheme.primary
                                        else if (item.isReceivable) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.error
                                    )
                                    if (item.settledAmount > 0.5) {
                                        Text(
                                            text = "Terbayar: ${Formatters.formatRupiah(item.settledAmount)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            if (!item.isPaid) {
                                OutlinedButton(
                                    onClick = {
                                        if (!canAdminWrite) {
                                            onRequireUpgrade("Mencatat cicilan/pelunasan utang piutang memerlukan langganan aktif.")
                                        } else {
                                            onOpenCustomerPayment(
                                                item.contactName,
                                                item.contactType,
                                                if (item.isReceivable) DebtActionMode.TERIMA else DebtActionMode.BAYAR
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("unified_debt_route_pay_${item.contactName.lowercase().replace(" ", "_")}")
                                ) {
                                    Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (item.isReceivable) "Terima Piutang di Catatan Langganan" else "Bayar Utang di Catatan Langganan"
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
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
