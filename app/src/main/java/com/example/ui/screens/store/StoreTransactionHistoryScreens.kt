package com.example.ui.screens.store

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LocalMall
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DeliveryNote
import com.example.data.model.StoreApprovalStatus
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.TeamOrder
import com.example.data.model.MenuLayoutScope
import com.example.domain.DeliveryNoteDeductionHelper
import com.example.domain.Formatters
import com.example.ui.components.ProvideMenuLayoutScale
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.StoreCoralError
import com.example.ui.theme.StoreSkyPrimary
import com.example.ui.theme.StoreTealSecondary
import com.example.ui.theme.TabularNumericStyle

private enum class StoreSaleHistoryFilter(val label: String) {
    ALL("Semua"),
    APPROVED("Disetujui"),
    PENDING("Menunggu Review"),
    UNPAID("Belum Lunas"),
    DEFERRED_DO("Tunda Antar D/O")
}

private enum class StorePurchaseHistoryFilter(val label: String) {
    ALL("Semua"),
    PAID("Lunas"),
    UNPAID("Utang Supplier")
}

@Composable
fun StoreSalesHistoryScreen(
    sales: List<StoreSale>,
    deliveryNotes: List<DeliveryNote>,
    teamOrders: List<TeamOrder>,
    canAdminWrite: Boolean,
    onInspectSale: (StoreSale) -> Unit,
    onPrintReceipt: (StoreSale) -> Unit,
    onOpenDeliveryNote: (StoreSale) -> Unit,
    onForwardToStaff: ((StoreSale) -> Unit)? = null,
    onRequestDeleteSale: ((StoreSale) -> Unit)? = null,
    initialSearchQuery: String = "",
    autoTriggerDeleteSaleId: String? = null,
    onConsumeAutoTriggerDelete: () -> Unit = {},
    onRequireUpgrade: (String) -> Unit = {}
) {
    val adaptive = LocalAdaptiveLayout.current
    var searchQuery by remember(initialSearchQuery) { mutableStateOf(initialSearchQuery) }
    var filter by remember { mutableStateOf(StoreSaleHistoryFilter.ALL) }

    LaunchedEffect(autoTriggerDeleteSaleId, sales) {
        val targetId = autoTriggerDeleteSaleId?.trim().orEmpty()
        if (targetId.isEmpty()) return@LaunchedEffect
        val matched = sales.firstOrNull { it.id == targetId }
        if (matched != null) {
            if (searchQuery.isBlank()) {
                searchQuery = matched.orderNumber.ifBlank { matched.customerName }
            }
            onRequestDeleteSale?.invoke(matched)
            onConsumeAutoTriggerDelete()
        }
    }

    val filteredSales = remember(sales, searchQuery, filter) {
        val q = searchQuery.trim().lowercase()
        sales
            .filter { sale ->
                val matchesFilter = when (filter) {
                    StoreSaleHistoryFilter.ALL -> true
                    StoreSaleHistoryFilter.APPROVED -> sale.resolvedApprovalStatus() == StoreApprovalStatus.APPROVED
                    StoreSaleHistoryFilter.PENDING -> sale.resolvedApprovalStatus() == StoreApprovalStatus.PENDING
                    StoreSaleHistoryFilter.UNPAID -> sale.unpaidAmount > 0.5
                    StoreSaleHistoryFilter.DEFERRED_DO -> sale.deferredDelivery
                }
                val matchesQuery = q.isEmpty() ||
                    sale.customerName.lowercase().contains(q) ||
                    sale.orderNumber.lowercase().contains(q) ||
                    sale.items.any { it.productName.lowercase().contains(q) }
                matchesFilter && matchesQuery
            }
            .sortedByDescending { it.saleDateMillis }
    }

    val totalValue = remember(filteredSales) { filteredSales.sumOf { it.totalAmount } }

    ProvideMenuLayoutScale(MenuLayoutScope.STORE_HISTORY) { menuSpec ->
        val spacingDp = (10f * menuSpec.paddingFactor).dp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = adaptive.maxContentWidth),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(spacingDp)
            ) {
            item(key = "sales_history_summary") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, StoreSkyPrimary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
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
                                text = "Total ${filteredSales.size} Nota Penjualan",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = Formatters.formatRupiah(totalValue),
                                style = TabularNumericStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold),
                                color = StoreSkyPrimary
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ReceiptLong,
                            contentDescription = null,
                            tint = StoreSkyPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            item(key = "sales_history_search") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari nama pelanggan, nomor nota, atau barang...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Hapus pencarian")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("store_sales_history_search")
                )
            }

            item(key = "sales_history_filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StoreSaleHistoryFilter.entries.forEach { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(f.label, fontSize = 12.sp) }
                        )
                    }
                }
            }

            if (filteredSales.isEmpty()) {
                item(key = "sales_history_empty") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ReceiptLong,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "Belum ada riwayat penjualan toko",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Transaksi dari Kasir Penjualan akan otomatis muncul di sini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredSales, key = { it.id }) { sale ->
                    val dnSummary = remember(sale, deliveryNotes, teamOrders) {
                        DeliveryNoteDeductionHelper.summarizeForSale(sale, deliveryNotes, teamOrders)
                    }
                    val isPending = sale.resolvedApprovalStatus() == StoreApprovalStatus.PENDING
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                            .clickable { onInspectSale(sale) }
                            .testTag("store_sale_history_card_${sale.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = sale.orderNumber.ifBlank { "Nota Toko" },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = StoreSkyPrimary
                                        )
                                        if (isPending) {
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = Color(0xFFFEF3C7)
                                            ) {
                                                Text(
                                                    text = "MENUNGGU",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFFD97706),
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        if (sale.deferredDelivery) {
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = Color(0xFFFEF3C7)
                                            ) {
                                                Text(
                                                    text = "TUNDA ANTAR D/O",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFFB45309),
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = sale.customerName.ifBlank { "Pendatang / Tunai" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${Formatters.formatDateTime(sale.saleDateMillis)} • ${sale.items.size} item",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = Formatters.formatRupiah(sale.totalAmount),
                                        style = TabularNumericStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold),
                                        color = StoreSkyPrimary
                                    )
                                    Text(
                                        text = if (sale.unpaidAmount > 0.5) {
                                            "Piutang ${Formatters.formatRupiah(sale.unpaidAmount)}"
                                        } else {
                                            "Lunas"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (sale.unpaidAmount > 0.5) StoreCoralError else StoreTealSecondary
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (dnSummary.totalPrintCount > 0) {
                                        StoreTealSecondary.copy(alpha = 0.14f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                ) {
                                    Text(
                                        text = dnSummary.deliveryStatusBadge,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (dnSummary.totalPrintCount > 0) StoreTealSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                if (dnSummary.hasForwardedStaffOrders) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = StoreSkyPrimary.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = "Forward Karyawan (${dnSummary.matchingForwardedOrders.size})",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.SemiBold,
                                            color = StoreSkyPrimary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onPrintReceipt(sale) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Nota", fontSize = 11.sp, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { onOpenDeliveryNote(sale) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.LocalShipping, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (sale.deferredDelivery) "Antar D/O" else "Surat Jalan", fontSize = 11.sp, maxLines = 1)
                                }
                                if (onForwardToStaff != null) {
                                    OutlinedButton(
                                        onClick = {
                                            if (!canAdminWrite) {
                                                onRequireUpgrade("Meneruskan nota ke karyawan memerlukan langganan aktif.")
                                            } else {
                                                onForwardToStaff(sale)
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Forward", fontSize = 11.sp, maxLines = 1)
                                    }
                                }
                                if (onRequestDeleteSale != null) {
                                    IconButton(
                                        onClick = {
                                            if (!canAdminWrite) {
                                                onRequireUpgrade("Menghapus transaksi memerlukan langganan aktif.")
                                            } else {
                                                onRequestDeleteSale(sale)
                                            }
                                        },
                                        modifier = Modifier
                                            .size(40.dp)
                                            .testTag("store_sale_history_delete_${sale.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Hapus Nota Penjualan",
                                            tint = StoreCoralError,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
        }
    }
}

@Composable
fun StorePurchaseHistoryScreen(
    purchases: List<StorePurchase>,
    onInspectPurchase: (StorePurchase) -> Unit,
    canAdminWrite: Boolean = true,
    onRequestDeletePurchase: ((StorePurchase) -> Unit)? = null,
    initialSearchQuery: String = "",
    autoTriggerDeletePurchaseId: String? = null,
    onConsumeAutoTriggerDelete: () -> Unit = {},
    onRequireUpgrade: (String) -> Unit = {}
) {
    val adaptive = LocalAdaptiveLayout.current
    var searchQuery by remember(initialSearchQuery) { mutableStateOf(initialSearchQuery) }
    var filter by remember { mutableStateOf(StorePurchaseHistoryFilter.ALL) }

    LaunchedEffect(autoTriggerDeletePurchaseId, purchases) {
        val targetId = autoTriggerDeletePurchaseId?.trim().orEmpty()
        if (targetId.isEmpty()) return@LaunchedEffect
        val matched = purchases.firstOrNull { it.id == targetId }
        if (matched != null) {
            if (searchQuery.isBlank()) {
                searchQuery = matched.voucherNumber.ifBlank { matched.supplierName }
            }
            onRequestDeletePurchase?.invoke(matched)
            onConsumeAutoTriggerDelete()
        }
    }

    val filteredPurchases = remember(purchases, searchQuery, filter) {
        val q = searchQuery.trim().lowercase()
        purchases
            .filter { p ->
                val matchesFilter = when (filter) {
                    StorePurchaseHistoryFilter.ALL -> true
                    StorePurchaseHistoryFilter.PAID -> p.unpaidAmount <= 0.5
                    StorePurchaseHistoryFilter.UNPAID -> p.unpaidAmount > 0.5
                }
                val matchesQuery = q.isEmpty() ||
                    p.supplierName.lowercase().contains(q) ||
                    p.voucherNumber.lowercase().contains(q) ||
                    p.items.any { it.productName.lowercase().contains(q) }
                matchesFilter && matchesQuery
            }
            .sortedByDescending { it.purchaseDateMillis }
    }

    val totalValue = remember(filteredPurchases) { filteredPurchases.sumOf { it.totalAmount } }

    ProvideMenuLayoutScale(MenuLayoutScope.STORE_HISTORY) { menuSpec ->
        val spacingDp = (10f * menuSpec.paddingFactor).dp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = adaptive.maxContentWidth),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(spacingDp)
            ) {
            item(key = "purchase_history_summary") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StoreTealSecondary.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, StoreTealSecondary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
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
                                text = "Total ${filteredPurchases.size} Faktur Beli Stok",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = Formatters.formatRupiah(totalValue),
                                style = TabularNumericStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold),
                                color = StoreTealSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.LocalMall,
                            contentDescription = null,
                            tint = StoreTealSecondary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            item(key = "purchase_history_search") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari nama supplier, nomor faktur, atau barang...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Hapus pencarian")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("store_purchase_history_search")
                )
            }

            item(key = "purchase_history_filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StorePurchaseHistoryFilter.entries.forEach { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(f.label, fontSize = 12.sp) }
                        )
                    }
                }
            }

            if (filteredPurchases.isEmpty()) {
                item(key = "purchase_history_empty") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocalMall,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "Belum ada riwayat pembelian stok",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Transaksi dari Beli Stok Supplier akan otomatis tercatat di sini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredPurchases, key = { it.id }) { purchase ->
                    val itemsPreview = remember(purchase.items) {
                        purchase.items.take(2).joinToString(", ") {
                            "${it.productName} (${Formatters.formatWeightPlain(it.qty)} ${it.unit})"
                        } + if (purchase.items.size > 2) " +${purchase.items.size - 2} lainnya" else ""
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                            .clickable { onInspectPurchase(purchase) }
                            .testTag("store_purchase_history_card_${purchase.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = purchase.voucherNumber.ifBlank { "Faktur Beli" },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = StoreTealSecondary
                                    )
                                    Text(
                                        text = purchase.supplierName.ifBlank { "Supplier" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${Formatters.formatDateTime(purchase.purchaseDateMillis)} • ${purchase.items.size} item",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = Formatters.formatRupiah(purchase.totalAmount),
                                            style = TabularNumericStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold),
                                            color = StoreTealSecondary
                                        )
                                        Text(
                                            text = if (purchase.unpaidAmount > 0.5) {
                                                "Utang ${Formatters.formatRupiah(purchase.unpaidAmount)}"
                                            } else {
                                                "Lunas"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (purchase.unpaidAmount > 0.5) StoreCoralError else StoreTealSecondary
                                        )
                                    }
                                    if (onRequestDeletePurchase != null) {
                                        IconButton(
                                            onClick = {
                                                if (!canAdminWrite) {
                                                    onRequireUpgrade("Menghapus faktur pembelian memerlukan langganan aktif.")
                                                } else {
                                                    onRequestDeletePurchase(purchase)
                                                }
                                            },
                                            modifier = Modifier
                                                .size(40.dp)
                                                .testTag("store_purchase_history_delete_${purchase.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Hapus Faktur Beli Stok",
                                                tint = StoreCoralError,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (itemsPreview.isNotBlank()) {
                                Text(
                                    text = itemsPreview,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
        }
    }
}
