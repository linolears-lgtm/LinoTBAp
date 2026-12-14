package com.example.ui.screens.customers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalMall
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.StoreApprovalStatus
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.SyncedSale
import com.example.data.model.SyncedTransaction
import com.example.data.model.WeighingTransaction
import com.example.domain.CombinedCustomerBalance
import com.example.domain.CommodityRules
import com.example.domain.Formatters
import com.example.domain.UnifiedCustomerHistoryBuilder
import com.example.domain.UnifiedCustomerHistoryEntry
import com.example.domain.UnifiedHistoryFilter
import com.example.ui.components.CurrencyVisualTransformation
import com.example.ui.components.KeyboardAwareFormDialog
import com.example.ui.components.MutationDirectionBadge
import com.example.ui.components.NetBalancePill
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.theme.StoreSkyPrimary
import com.example.ui.theme.StoreTealSecondary
import com.example.ui.theme.TabularNumericStyle
import kotlin.math.abs

/**
 * Ledger-First Customer & Supplier Unified History panel.
 * Displays combined Saldo (Hasil Bumi + Toko POS) and merges ALL transactions from both modes
 * into one interactive chronological view. Editing profile is strictly triggered via the explicit
 * "Edit Profil" button.
 */
@Composable
fun UnifiedCustomerHistoryContent(
    partyName: String,
    contactType: ContactType,
    combinedBalance: CombinedCustomerBalance,
    entries: List<UnifiedCustomerHistoryEntry>,
    onEditProfileClick: () -> Unit,
    onOpenDebtMovement: (() -> Unit)? = null,
    canCrossNoteOffset: Boolean = false,
    onOpenCrossNoteOffset: (() -> Unit)? = null,
    onOpenHasilBumiPurchase: (SyncedTransaction) -> Unit,
    onOpenHasilBumiSale: (SyncedSale) -> Unit,
    onOpenStoreSale: (StoreSale) -> Unit,
    onOpenStorePurchase: (StorePurchase) -> Unit,
    onOpenDebtEntry: (DebtLedgerEntry) -> Unit,
    onDeleteDebtEntry: ((DebtLedgerEntry) -> Unit)? = null,
    onRequestDeleteHistoryEntry: ((UnifiedCustomerHistoryEntry) -> Unit)? = null,
    onMergePrintPurchases: ((List<WeighingTransaction>) -> Unit)? = null,
    floatingShortcuts: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    var activeFilter by remember(partyName) { mutableStateOf(UnifiedHistoryFilter.ALL) }
    var isMergeSelectionMode by remember(partyName) { mutableStateOf(false) }
    var selectedMergeIds by remember(partyName) { mutableStateOf(setOf<String>()) }

    val mergeEligiblePurchases = remember(entries) {
        entries
            .filterIsInstance<UnifiedCustomerHistoryEntry.HasilBumiPurchase>()
            .map { it.synced.transaction }
            .filter { it.gridCapacity <= 30L && it.id.isNotBlank() }
    }
    val mergeEligibleIdSet = remember(mergeEligiblePurchases) {
        mergeEligiblePurchases.map { it.id }.toSet()
    }
    val canOfferMergePrint = onMergePrintPurchases != null && mergeEligiblePurchases.size >= 2

    val filteredEntries = remember(entries, activeFilter) {
        UnifiedCustomerHistoryBuilder.filterHistory(entries, activeFilter)
    }

    val hbCount = remember(entries) { entries.count { !it.isStoreModule && !it.isFinanceMutation } }
    val posCount = remember(entries) { entries.count { it.isStoreModule && !it.isFinanceMutation } }
    val finCount = remember(entries) { entries.count { it.isFinanceMutation } }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
        // Header + Combined Saldo + Explicit Edit Profil button
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = cs.surfaceContainerHigh,
            border = BorderStroke(1.dp, cs.outlineVariant),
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
                            text = partyName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${contactType.label} • ${entries.size} riwayat gabungan",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    NetBalancePill(
                        netBalance = combinedBalance.totalNet,
                        amountFontSize = 13.sp,
                        compactZeroAsBadgeOnly = false
                    )
                }

                // Breakdown strip if balances exist across modules
                if (abs(combinedBalance.hasilBumiNet) > 0.5 || abs(combinedBalance.storeNet) > 0.5) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ModuleBalanceChip(
                            label = "Hasil Bumi",
                            net = combinedBalance.hasilBumiNet,
                            modifier = Modifier.weight(1f)
                        )
                        ModuleBalanceChip(
                            label = "Toko / POS",
                            net = combinedBalance.storeNet,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onEditProfileClick,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("customer_history_edit_profile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit Profil",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Edit Profil", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                    }

                    if (onOpenDebtMovement != null) {
                        Button(
                            onClick = onOpenDebtMovement,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = cs.secondary,
                                contentColor = cs.onSecondary
                            ),
                            modifier = Modifier
                                .weight(1.1f)
                                .height(42.dp)
                                .testTag("customer_history_debt_movement_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapHoriz,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Bayar / Terima", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }

                if (canCrossNoteOffset && onOpenCrossNoteOffset != null) {
                    Button(
                        onClick = onOpenCrossNoteOffset,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cs.tertiary,
                            contentColor = cs.onTertiary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .testTag("customer_history_cross_offset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SwapHoriz,
                            contentDescription = "Potong Nota Antar Transaksi",
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Potong Nota (Saling Potong Utang & Piutang)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Filter Chips: Semua / Hasil Bumi / Toko POS / Keuangan + Gabung Print toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (canOfferMergePrint) {
                FilterChip(
                    selected = isMergeSelectionMode,
                    onClick = {
                        if (isMergeSelectionMode) {
                            isMergeSelectionMode = false
                            selectedMergeIds = emptySet()
                        } else {
                            isMergeSelectionMode = true
                            selectedMergeIds = emptySet()
                            activeFilter = UnifiedHistoryFilter.HASIL_BUMI
                        }
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isMergeSelectionMode) Icons.Filled.Close else Icons.Filled.Print,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = if (isMergeSelectionMode) "Batal Gabung" else "Gabung Print",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    },
                    modifier = Modifier.testTag("unified_history_merge_print_toggle")
                )
            }

            UnifiedHistoryFilter.entries.forEach { f ->
                val count = when (f) {
                    UnifiedHistoryFilter.ALL -> entries.size
                    UnifiedHistoryFilter.HASIL_BUMI -> hbCount
                    UnifiedHistoryFilter.TOKO_POS -> posCount
                    UnifiedHistoryFilter.FINANCE -> finCount
                }
                FilterChip(
                    selected = activeFilter == f,
                    onClick = { activeFilter = f },
                    label = { Text("${f.label} ($count)", fontSize = 11.sp, maxLines = 1) },
                    modifier = Modifier.testTag("unified_history_filter_${f.name}")
                )
            }
        }

        if (isMergeSelectionMode) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.primaryContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pilih min. 2 Nota Eceran / Nota 30 (${selectedMergeIds.size} dipilih)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            selectedMergeIds = if (selectedMergeIds.size == mergeEligibleIdSet.size) {
                                emptySet()
                            } else {
                                mergeEligibleIdSet
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("merge_print_select_all_btn")
                    ) {
                        Text(
                            text = if (selectedMergeIds.size == mergeEligibleIdSet.size) "Kosongkan" else "Pilih Semua",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Combined Transaction List
        if (filteredEntries.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cs.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "Belum ada riwayat transaksi untuk kategori ini.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        } else {
            val bottomListPad = when {
                isMergeSelectionMode -> 12.dp
                floatingShortcuts != null -> 92.dp
                else -> 16.dp
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = bottomListPad)
            ) {
                items(filteredEntries, key = { it.stableKey }) { item ->
                    val purchaseTx = (item as? UnifiedCustomerHistoryEntry.HasilBumiPurchase)?.synced?.transaction
                    val isEligibleForMerge = purchaseTx != null && purchaseTx.id in mergeEligibleIdSet
                    val isSelectedForMerge = purchaseTx != null && purchaseTx.id in selectedMergeIds

                    UnifiedHistoryEntryCard(
                        entry = item,
                        isMergeSelectionMode = isMergeSelectionMode,
                        isEligibleForMerge = isEligibleForMerge,
                        isSelectedForMerge = isSelectedForMerge,
                        onToggleMergeSelection = {
                            if (purchaseTx != null && isEligibleForMerge) {
                                selectedMergeIds = if (purchaseTx.id in selectedMergeIds) {
                                    selectedMergeIds - purchaseTx.id
                                } else {
                                    selectedMergeIds + purchaseTx.id
                                }
                            }
                        },
                        onOpenHasilBumiPurchase = onOpenHasilBumiPurchase,
                        onOpenHasilBumiSale = onOpenHasilBumiSale,
                        onOpenStoreSale = onOpenStoreSale,
                        onOpenStorePurchase = onOpenStorePurchase,
                        onOpenDebtEntry = onOpenDebtEntry,
                        onDeleteDebtEntry = onDeleteDebtEntry,
                        onRequestDeleteHistoryEntry = onRequestDeleteHistoryEntry
                    )
                }
            }
        }

        // Bottom Merge-Print Action Bar when selection mode is active
        if (isMergeSelectionMode && onMergePrintPurchases != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cs.surfaceContainerHighest,
                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.45f)),
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            isMergeSelectionMode = false
                            selectedMergeIds = emptySet()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("merge_print_cancel_btn")
                    ) {
                        Text("Batal", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            val selectedList = mergeEligiblePurchases
                                .filter { it.id in selectedMergeIds }
                                .sortedBy { it.transactionDateMillis }
                            if (selectedList.size >= 2) {
                                isMergeSelectionMode = false
                                selectedMergeIds = emptySet()
                                onMergePrintPurchases(selectedList)
                            }
                        },
                        enabled = selectedMergeIds.size >= 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("merge_print_confirm_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Print,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Print Gabungan (${selectedMergeIds.size} Nota)",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        }

        // Floating quick-action shortcuts anchored to bottom-right while browsing history
        if (!isMergeSelectionMode && floatingShortcuts != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 4.dp, bottom = 6.dp)
            ) {
                floatingShortcuts()
            }
        }
    }
}

@Composable
private fun ModuleBalanceChip(
    label: String,
    net: Double,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = cs.onSurfaceVariant
            )
            val prefix = when {
                net > 0.5 -> "+"
                net < -0.5 -> "−"
                else -> ""
            }
            val color = when {
                net > 0.5 -> cs.primary
                net < -0.5 -> cs.error
                else -> cs.onSurfaceVariant
            }
            Text(
                text = if (abs(net) <= 0.5) "Lunas" else "$prefix${Formatters.formatRupiah(abs(net))}",
                style = TabularNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun UnifiedHistoryEntryCard(
    entry: UnifiedCustomerHistoryEntry,
    isMergeSelectionMode: Boolean = false,
    isEligibleForMerge: Boolean = false,
    isSelectedForMerge: Boolean = false,
    onToggleMergeSelection: () -> Unit = {},
    onOpenHasilBumiPurchase: (SyncedTransaction) -> Unit,
    onOpenHasilBumiSale: (SyncedSale) -> Unit,
    onOpenStoreSale: (StoreSale) -> Unit,
    onOpenStorePurchase: (StorePurchase) -> Unit,
    onOpenDebtEntry: (DebtLedgerEntry) -> Unit,
    onDeleteDebtEntry: ((DebtLedgerEntry) -> Unit)?,
    onRequestDeleteHistoryEntry: ((UnifiedCustomerHistoryEntry) -> Unit)?
) {
    val cs = MaterialTheme.colorScheme
    val dimAlpha = if (isMergeSelectionMode && !isEligibleForMerge) 0.48f else 1f

    when (entry) {
        is UnifiedCustomerHistoryEntry.HasilBumiPurchase -> {
            val tx = entry.synced.transaction
            val notaTypeLabel = when {
                tx.gridCapacity <= 1L -> "Eceran"
                tx.gridCapacity <= 30L -> "Nota 30"
                else -> "Nota 300"
            }
            val badges = buildList {
                add(notaTypeLabel to cs.secondary)
                if (tx.noteOffsets.isNotEmpty()) add("Potong Nota" to cs.tertiary)
            }
            HistoryRowShell(
                moduleLabel = "Hasil Bumi • Beli",
                moduleAccent = cs.primary,
                extraBadges = badges,
                title = "${tx.commodityName} • Netto ${Formatters.formatKg(tx.netWeightKg)}",
                dateLine = if (isMergeSelectionMode && isEligibleForMerge) {
                    "${Formatters.formatDateTime(tx.transactionDateMillis)} • Ketuk untuk gabung print"
                } else {
                    "${Formatters.formatDateTime(tx.transactionDateMillis)} • Ketuk lihat nota"
                },
                amountText = Formatters.formatRupiah(tx.totalPrice),
                statusText = if (tx.unpaidAmount > 0.5) "Sisa −${Formatters.formatRupiah(tx.unpaidAmount)}" else "Lunas",
                isUnpaid = tx.unpaidAmount > 0.5,
                unpaidIsReceivable = false,
                testTag = "unified_hist_hb_purchase_${tx.id}",
                showMergeCheckbox = isMergeSelectionMode && isEligibleForMerge,
                isMergeSelected = isSelectedForMerge,
                cardAlpha = dimAlpha,
                onClick = {
                    if (isMergeSelectionMode) {
                        if (isEligibleForMerge) onToggleMergeSelection()
                    } else {
                        onOpenHasilBumiPurchase(entry.synced)
                    }
                },
                onDeleteClick = if (isMergeSelectionMode) null else onRequestDeleteHistoryEntry?.let { cb -> { cb(entry) } }
            )
        }

        is UnifiedCustomerHistoryEntry.HasilBumiSale -> {
            val sale = entry.synced.sale
            val badges = buildList {
                if (sale.noteOffsets.isNotEmpty()) add("Potong Nota" to cs.tertiary)
            }
            HistoryRowShell(
                moduleLabel = "Hasil Bumi • Jual",
                moduleAccent = cs.tertiary,
                extraBadges = badges,
                title = "${sale.commodityName} • ${Formatters.formatKg(sale.actualSoldKg)}",
                dateLine = "${Formatters.formatDateTime(sale.saleDateMillis)} • Ketuk lihat nota",
                amountText = Formatters.formatRupiah(sale.totalRevenue),
                statusText = if (sale.unpaidAmount > 0.5) "Piutang +${Formatters.formatRupiah(sale.unpaidAmount)}" else "Lunas",
                isUnpaid = sale.unpaidAmount > 0.5,
                unpaidIsReceivable = true,
                testTag = "unified_hist_hb_sale_${sale.id}",
                cardAlpha = dimAlpha,
                onClick = { if (!isMergeSelectionMode) onOpenHasilBumiSale(entry.synced) },
                onDeleteClick = if (isMergeSelectionMode) null else onRequestDeleteHistoryEntry?.let { cb -> { cb(entry) } }
            )
        }

        is UnifiedCustomerHistoryEntry.StoreSaleEntry -> {
            val sale = entry.sale
            val statusLabel = when {
                sale.resolvedApprovalStatus() == StoreApprovalStatus.PENDING -> "Menunggu Review"
                sale.unpaidAmount > 0.5 -> "Piutang +${Formatters.formatRupiah(sale.unpaidAmount)}"
                else -> "Lunas"
            }
            val badges = buildList {
                if (sale.deferredDelivery) add("Tunda Antar D/O" to Color(0xFFD97706))
                if (sale.noteOffsets.isNotEmpty()) add("Potong Nota" to cs.tertiary)
            }
            HistoryRowShell(
                moduleLabel = "Toko POS • Jual",
                moduleAccent = StoreSkyPrimary,
                extraBadges = badges,
                title = "${sale.orderNumber.ifBlank { "Nota Toko" }} • ${sale.items.size} item",
                dateLine = "${Formatters.formatDateTime(sale.saleDateMillis)} • Ketuk lihat invoice",
                amountText = Formatters.formatRupiah(sale.totalAmount),
                statusText = statusLabel,
                isUnpaid = sale.unpaidAmount > 0.5,
                unpaidIsReceivable = true,
                testTag = "unified_hist_pos_sale_${sale.id}",
                cardAlpha = dimAlpha,
                onClick = { if (!isMergeSelectionMode) onOpenStoreSale(sale) },
                onDeleteClick = if (isMergeSelectionMode) null else onRequestDeleteHistoryEntry?.let { cb -> { cb(entry) } }
            )
        }

        is UnifiedCustomerHistoryEntry.StorePurchaseEntry -> {
            val p = entry.purchase
            val badges = buildList {
                if (p.noteOffsets.isNotEmpty()) add("Potong Nota" to cs.tertiary)
            }
            HistoryRowShell(
                moduleLabel = "Toko POS • Beli Stok",
                moduleAccent = StoreTealSecondary,
                extraBadges = badges,
                title = "${p.voucherNumber.ifBlank { "Faktur Stok" }} • ${p.items.size} item",
                dateLine = "${Formatters.formatDateTime(p.purchaseDateMillis)} • Ketuk lihat faktur",
                amountText = Formatters.formatRupiah(p.totalAmount),
                statusText = if (p.unpaidAmount > 0.5) "Utang −${Formatters.formatRupiah(p.unpaidAmount)}" else "Lunas",
                isUnpaid = p.unpaidAmount > 0.5,
                unpaidIsReceivable = false,
                testTag = "unified_hist_pos_purchase_${p.id}",
                cardAlpha = dimAlpha,
                onClick = { if (!isMergeSelectionMode) onOpenStorePurchase(p) },
                onDeleteClick = if (isMergeSelectionMode) null else onRequestDeleteHistoryEntry?.let { cb -> { cb(entry) } }
            )
        }

        is UnifiedCustomerHistoryEntry.DebtMutation -> {
            val d = entry.entry
            val type = d.resolvedEntryType()
            val method = d.resolvedPaymentMethod()
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.surfaceContainerHigh,
                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(dimAlpha)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { if (!isMergeSelectionMode) onOpenDebtEntry(d) }
                    .testTag("unified_hist_debt_${d.id}")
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
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (d.isStoreModule) StoreSkyPrimary.copy(alpha = 0.14f) else cs.primary.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = if (d.isStoreModule) "Toko POS" else "Hasil Bumi",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = if (d.isStoreModule) StoreSkyPrimary else cs.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = d.accountName.ifBlank { method.label },
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = buildString {
                                append(Formatters.formatDateTime(d.entryDateMillis))
                                if (d.note.isNotBlank()) {
                                    append(" • ")
                                    append(d.note)
                                }
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = cs.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (type.isBayar) "+${Formatters.formatRupiah(d.amount)}" else "−${Formatters.formatRupiah(d.amount)}",
                        style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        color = if (type.isBayar) cs.primary else cs.error
                    )
                    if (onDeleteDebtEntry != null) {
                        IconButton(
                            onClick = { onDeleteDebtEntry(d) },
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
}

@Composable
private fun HistoryRowShell(
    moduleLabel: String,
    moduleAccent: Color,
    extraBadges: List<Pair<String, Color>> = emptyList(),
    title: String,
    dateLine: String,
    amountText: String,
    statusText: String,
    isUnpaid: Boolean,
    unpaidIsReceivable: Boolean,
    testTag: String,
    showMergeCheckbox: Boolean = false,
    isMergeSelected: Boolean = false,
    cardAlpha: Float = 1f,
    onClick: () -> Unit,
    onDeleteClick: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isMergeSelected) cs.primaryContainer.copy(alpha = 0.42f) else cs.surfaceContainer,
        border = BorderStroke(
            width = if (isMergeSelected) 1.5.dp else 1.dp,
            color = if (isMergeSelected) cs.primary else cs.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(cardAlpha)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (showMergeCheckbox) 4.dp else 12.dp, end = if (onDeleteClick != null) 4.dp else 12.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showMergeCheckbox) {
                Checkbox(
                    checked = isMergeSelected,
                    onCheckedChange = { onClick() },
                    modifier = Modifier.testTag("${testTag}_merge_checkbox")
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = moduleAccent.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = moduleLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            fontWeight = FontWeight.Bold,
                            color = moduleAccent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    extraBadges.forEach { (badgeLabel, badgeColor) ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = badgeColor.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                fontWeight = FontWeight.Bold,
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = dateLine,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = amountText,
                    style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    color = cs.onSurface
                )
                val statusBg = when {
                    !isUnpaid -> cs.surfaceContainerHighest
                    unpaidIsReceivable -> cs.primaryContainer
                    else -> cs.errorContainer
                }
                val statusFg = when {
                    !isUnpaid -> cs.onSurfaceVariant
                    unpaidIsReceivable -> cs.onPrimaryContainer
                    else -> cs.onErrorContainer
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusBg
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                        color = statusFg,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            if (onDeleteClick != null) {
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("${testTag}_delete_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Hapus di Daftar Riwayat",
                        tint = cs.error,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

/**
 * Full-height modal wrapper for [UnifiedCustomerHistoryContent] used on Phones and Mode POS Contacts.
 */
@Composable
fun UnifiedCustomerHistoryDialog(
    partyName: String,
    contactType: ContactType,
    combinedBalance: CombinedCustomerBalance,
    entries: List<UnifiedCustomerHistoryEntry>,
    onDismiss: () -> Unit,
    onEditProfileClick: () -> Unit,
    onOpenDebtMovement: (() -> Unit)? = null,
    canCrossNoteOffset: Boolean = false,
    onOpenCrossNoteOffset: (() -> Unit)? = null,
    onOpenHasilBumiPurchase: (SyncedTransaction) -> Unit,
    onOpenHasilBumiSale: (SyncedSale) -> Unit,
    onOpenStoreSale: (StoreSale) -> Unit,
    onOpenStorePurchase: (StorePurchase) -> Unit,
    onOpenDebtEntry: (DebtLedgerEntry) -> Unit,
    onDeleteDebtEntry: ((DebtLedgerEntry) -> Unit)? = null,
    onRequestDeleteHistoryEntry: ((UnifiedCustomerHistoryEntry) -> Unit)? = null,
    onMergePrintPurchases: ((List<WeighingTransaction>) -> Unit)? = null,
    floatingShortcuts: (@Composable () -> Unit)? = null
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(min = 380.dp, max = 680.dp)
                .testTag("unified_customer_history_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    UnifiedCustomerHistoryContent(
                        partyName = partyName,
                        contactType = contactType,
                        combinedBalance = combinedBalance,
                        entries = entries,
                        onEditProfileClick = onEditProfileClick,
                        onOpenDebtMovement = onOpenDebtMovement,
                        canCrossNoteOffset = canCrossNoteOffset,
                        onOpenCrossNoteOffset = onOpenCrossNoteOffset,
                        onOpenHasilBumiPurchase = onOpenHasilBumiPurchase,
                        onOpenHasilBumiSale = onOpenHasilBumiSale,
                        onOpenStoreSale = onOpenStoreSale,
                        onOpenStorePurchase = onOpenStorePurchase,
                        onOpenDebtEntry = onOpenDebtEntry,
                        onDeleteDebtEntry = onDeleteDebtEntry,
                        onRequestDeleteHistoryEntry = onRequestDeleteHistoryEntry,
                        onMergePrintPurchases = onMergePrintPurchases,
                        floatingShortcuts = floatingShortcuts
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("unified_customer_history_close_button")
                    ) {
                        Text("Tutup", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Dedicated Profile Editor Dialog — ONLY opened when the user explicitly clicks "Edit Profil".
 */
@Composable
fun CustomerEditProfileDialog(
    initialContact: CustomerContact?,
    fallbackName: String,
    fallbackContactType: ContactType,
    isStoreMode: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (CustomerContact) -> Unit,
    onDelete: ((CustomerContact) -> Unit)? = null
) {
    val base = initialContact ?: CustomerContact(
        contactType = fallbackContactType.name,
        storeContactType = if (isStoreMode) fallbackContactType.name else "",
        name = fallbackName
    )
    val initialNet = base.initialReceivable - base.initialPayable

    var name by remember(base.id, base.name) { mutableStateOf(base.name) }
    var selectedType by remember(base.id, base.contactType, base.storeContactType, isStoreMode, fallbackContactType) {
        mutableStateOf(
            if (isStoreMode) {
                base.explicitStoreContactType() ?: fallbackContactType
            } else {
                base.resolvedContactType()
            }
        )
    }
    var address by remember(base.id, base.address) { mutableStateOf(base.address) }
    var phone by remember(base.id, base.phone) { mutableStateOf(base.phone) }
    var bankName by remember(base.id, base.bankName) { mutableStateOf(base.bankName) }
    var bankAccountNumber by remember(base.id, base.bankAccountNumber) { mutableStateOf(base.bankAccountNumber) }
    var bankAccountHolder by remember(base.id, base.bankAccountHolder) { mutableStateOf(base.bankAccountHolder) }
    var isPositiveInitial by remember(base.id, initialNet) { mutableStateOf(initialNet >= 0.0) }
    var initialAmountInput by remember(base.id, initialNet) {
        mutableStateOf(Formatters.formatCurrencyForInput(abs(initialNet)))
    }
    var errorText by remember(base.id) { mutableStateOf<String?>(null) }

    KeyboardAwareFormDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    if (isStoreMode) "Edit Profil Kontak Toko" else "Edit Profil Nasabah / Supplier",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = if (isStoreMode) {
                        "Tag kategori ini khusus Mode Toko (tag Hasil Bumi tetap terpisah)"
                    } else {
                        "Tag kategori ini khusus Hasil Bumi (tag Mode Toko tetap terpisah)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        buttons = {
            if (initialContact != null && onDelete != null) {
                TextButton(
                    onClick = { onDelete(initialContact) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Hapus")
                }
            }
            TextButton(onClick = onDismiss) { Text("Batal") }
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        errorText = "Nama wajib diisi."
                        return@Button
                    }
                    val parsedInitial = CommodityRules.parseDecimalInput(initialAmountInput)
                    val updatedContactType = if (isStoreMode) {
                        // Never overwrite existing Hasil Bumi tag when editing from Mode Toko
                        if (initialContact != null) base.contactType else selectedType.name
                    } else {
                        selectedType.name
                    }
                    val updatedStoreContactType = if (isStoreMode) {
                        selectedType.name
                    } else {
                        // Never overwrite existing Mode Toko tag when editing from Hasil Bumi
                        base.storeContactType
                    }
                    onSave(
                        base.copy(
                            contactType = updatedContactType,
                            storeContactType = updatedStoreContactType,
                            name = trimmed,
                            address = address.trim(),
                            phone = phone.trim(),
                            bankName = bankName.trim(),
                            bankAccountNumber = bankAccountNumber.trim(),
                            bankAccountHolder = bankAccountHolder.trim(),
                            initialReceivable = if (isPositiveInitial) parsedInitial else 0.0,
                            initialPayable = if (!isPositiveInitial) parsedInitial else 0.0
                        )
                    )
                },
                modifier = Modifier.testTag("edit_profile_dialog_save_button")
            ) {
                Text("Simpan Profil", fontWeight = FontWeight.Bold)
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
                if (isStoreMode) {
                    FilterChip(
                        selected = selectedType == ContactType.BUYER,
                        onClick = { selectedType = ContactType.BUYER },
                        label = { Text("Pelanggan Toko", fontSize = 11.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("edit_profile_store_type_buyer")
                    )
                    FilterChip(
                        selected = selectedType == ContactType.SUPPLIER,
                        onClick = { selectedType = ContactType.SUPPLIER },
                        label = { Text("Supplier Toko", fontSize = 11.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("edit_profile_store_type_supplier")
                    )
                } else {
                    FilterChip(
                        selected = selectedType == ContactType.SUPPLIER,
                        onClick = { selectedType = ContactType.SUPPLIER },
                        label = { Text("Supplier / Nasabah", fontSize = 11.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("edit_profile_hb_type_supplier")
                    )
                    FilterChip(
                        selected = selectedType == ContactType.BUYER,
                        onClick = { selectedType = ContactType.BUYER },
                        label = { Text("Pelanggan / Buyer", fontSize = 11.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("edit_profile_hb_type_buyer")
                    )
                }
            }

            errorText?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it.take(100)
                    errorText = null
                },
                label = { Text("Nama Langganan / Supplier") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewOnFocus()
                    .testTag("edit_profile_name_input")
            )
            OutlinedTextField(
                value = address,
                onValueChange = { address = it.take(160) },
                label = { Text("Alamat / Desa") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewOnFocus()
                    .testTag("edit_profile_address_input")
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
                    .testTag("edit_profile_phone_input")
            )

            // Bank section
            val cs = MaterialTheme.colorScheme
            Surface(
                shape = RoundedCornerShape(12.dp),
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
                            text = "REKENING BANK (OPSIONAL)",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.tertiary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedTextField(
                        value = bankName,
                        onValueChange = { bankName = it.take(80) },
                        label = { Text("Nama Bank") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().bringIntoViewOnFocus()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = bankAccountNumber,
                            onValueChange = { bankAccountNumber = it.take(60) },
                            label = { Text("No. Rekening") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f).bringIntoViewOnFocus()
                        )
                        OutlinedTextField(
                            value = bankAccountHolder,
                            onValueChange = { bankAccountHolder = it.take(100) },
                            label = { Text("Atas Nama") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).bringIntoViewOnFocus()
                        )
                    }
                }
            }

            // Initial Balance section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = isPositiveInitial,
                    onClick = { isPositiveInitial = true },
                    label = { Text("+ Piutang Awal", fontSize = 11.sp) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = !isPositiveInitial,
                    onClick = { isPositiveInitial = false },
                    label = { Text("− Utang Awal", fontSize = 11.sp) },
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = initialAmountInput,
                onValueChange = { initialAmountInput = CommodityRules.sanitizeCurrencyInput(it, 15) },
                label = { Text(if (isPositiveInitial) "Nominal Piutang Awal (+)" else "Nominal Utang Awal (−)") },
                prefix = { Text(if (isPositiveInitial) "+Rp " else "−Rp ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                visualTransformation = CurrencyVisualTransformation,
                textStyle = TabularNumericStyle.copy(fontSize = 14.sp),
                modifier = Modifier.fillMaxWidth().bringIntoViewOnFocus()
            )
        }
    }
}
