package com.example.ui.screens.store

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalMall
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppWidgetRegistry
import com.example.data.model.BusinessProfile
import com.example.data.model.FinancialAccountType
import com.example.data.model.PaymentMethod
import com.example.data.model.RegisteredWidgetMeta
import com.example.data.model.StoreProduct
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.WidgetHostTarget
import com.example.data.model.WorkspaceLayoutConfig
import com.example.domain.CommodityStockSummary
import com.example.domain.Formatters
import com.example.domain.MultiAccountFinancialSnapshot
import com.example.domain.StoreProductLedgerSummary
import com.example.domain.UnifiedDebtItem
import com.example.ui.components.AddOnWidgetCardContent
import com.example.ui.components.LocalWorkspaceLayout
import com.example.ui.components.NewWidgetDiscoveryBanner
import com.example.ui.components.ScaledWidgetSlot
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.StoreCoralError
import com.example.ui.theme.StoreCyanTertiary
import com.example.ui.theme.StoreSkyPrimary
import com.example.ui.theme.StoreTealSecondary
import com.example.ui.theme.TabularNumericStyle
import com.example.viewmodel.FinancialSummary

/**
 * Bright Sky-Blue & Fresh Teal Mode Toko Home Dashboard.
 * Mirrors Dashboard Hasil Bumi's clean button-driven layout while clearly differentiating
 * Mode Toko with a daylight color palette and combined Hasil Bumi + Toko financial previews.
 */
@Composable
fun StoreDashboardScreen(
    profile: BusinessProfile,
    isStaffRole: Boolean,
    financialSummary: FinancialSummary,
    multiAccountSnapshot: MultiAccountFinancialSnapshot,
    unifiedDebts: List<UnifiedDebtItem>,
    products: List<StoreProduct>,
    stockSummaries: Map<String, StoreProductLedgerSummary>,
    sales: List<StoreSale>,
    purchases: List<StorePurchase> = emptyList(),
    pendingSalesCount: Int,
    contactCount: Int,
    onOpenPos: () -> Unit,
    onOpenPurchasing: () -> Unit,
    onOpenSalesHistory: () -> Unit = {},
    onOpenPurchaseHistory: () -> Unit = {},
    onOpenStockBook: () -> Unit,
    onOpenUnifiedDebt: () -> Unit,
    onOpenReviewQueue: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenCashMutation: (PaymentMethod) -> Unit = {},
    onOpenLedgerFinance: () -> Unit = {},
    onOpenLedgerReport: () -> Unit = {},
    onOpenNonOperational: () -> Unit = {},
    commodityStocks: List<CommodityStockSummary> = emptyList(),
    unseenAddOnWidgets: List<RegisteredWidgetMeta> = emptyList(),
    onPlaceAddOnWidget: (widgetId: String, host: WidgetHostTarget) -> Unit = { _, _ -> },
    onDismissAddOnWidget: (widgetId: String) -> Unit = {}
) {
    val adaptive = LocalAdaptiveLayout.current
    val workspaceLayout = LocalWorkspaceLayout.current

    val storeDashboardRows = remember(workspaceLayout, isStaffRole) {
        val staffAllowedIds = setOf(
            AppWidgetRegistry.ST_POS_CARD,
            AppWidgetRegistry.ST_STOCK_BOOK
        )
        val filtered = workspaceLayout
            .visibleWidgetsForHost(WidgetHostTarget.DASHBOARD_STORE)
            .filter { spec ->
                !isStaffRole ||
                    spec.widgetId in staffAllowedIds ||
                    AppWidgetRegistry.find(spec.widgetId)?.isAddOnDiscovery == true
            }
        WorkspaceLayoutConfig.chunkIntoGridRows(filtered)
    }

    val combinedReceivable = remember(unifiedDebts) {
        unifiedDebts.filter { it.isReceivable }.sumOf { it.outstandingAmount }
    }
    val combinedReceivableCount = remember(unifiedDebts) {
        unifiedDebts.count { it.isReceivable }
    }
    val combinedPayable = remember(unifiedDebts) {
        unifiedDebts.filter { !it.isReceivable }.sumOf { it.outstandingAmount }
    }
    val combinedPayableCount = remember(unifiedDebts) {
        unifiedDebts.count { !it.isReceivable }
    }
    val totalStockValue = remember(stockSummaries) {
        stockSummaries.values.sumOf { it.closingInventoryValue }
    }
    val lowStockCount = remember(products, stockSummaries) {
        products.count { prod ->
            val qty = stockSummaries[prod.id]?.closingQty ?: prod.stockQty
            qty <= 5.0
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = adaptive.maxContentWidth),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header Greeting Strip
                item(key = "store_dash_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.businessName.ifBlank { "Toko & Kasir Barang" },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isStaffRole) {
                                    "Mode Kasir Karyawan • Kirim nota ke Admin"
                                } else {
                                    "Beranda Mode Toko • Sinkron Kas, Bank & Utang Terpadu"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "MODE TOKO",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // New Developer Widget Discovery Notification Banner (Admin only)
                if (!isStaffRole && unseenAddOnWidgets.isNotEmpty()) {
                    item(key = "store_dash_new_widget_banner") {
                        NewWidgetDiscoveryBanner(
                            unseenWidgets = unseenAddOnWidgets,
                            onPlaceWidget = onPlaceAddOnWidget,
                            onDismissWidget = onDismissAddOnWidget
                        )
                    }
                }

                // Dynamic User-Customizable Mode Toko Dashboard Grid
                storeDashboardRows.forEachIndexed { rowIdx, rowWidgets ->
                    val rowKey = "st_row_${rowIdx}_" + rowWidgets.joinToString("_") { it.widgetId }
                    item(key = rowKey) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            rowWidgets.forEach { spec ->
                                ScaledWidgetSlot(
                                    sizeScale = spec.sizeScale,
                                    modifier = Modifier.weight(spec.span.units.toFloat())
                                ) {
                                    when (spec.widgetId) {
                                        AppWidgetRegistry.ST_CASH_CARD -> {
                                            StoreVibrantStatCard(
                                                title = "KAS TUNAI",
                                                subtitle = "${financialSummary.cashAccountCount} akun • Ketuk kelola & mutasi",
                                                amount = financialSummary.currentCashBalance,
                                                icon = Icons.Filled.Payments,
                                                gradientColors = listOf(StoreSkyPrimary, Color(0xFF38BDF8)),
                                                tag = "store_dash_cash_card",
                                                onClick = { onOpenCashMutation(PaymentMethod.CASH) },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        AppWidgetRegistry.ST_BANK_CARD -> {
                                            StoreVibrantStatCard(
                                                title = "KAS BANK",
                                                subtitle = "${financialSummary.bankAccountCount} bank • Ketuk kelola & mutasi",
                                                amount = financialSummary.currentBankBalance,
                                                icon = Icons.Filled.AccountBalance,
                                                gradientColors = listOf(StoreCyanTertiary, StoreTealSecondary),
                                                tag = "store_dash_bank_card",
                                                onClick = { onOpenCashMutation(PaymentMethod.BANK) },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        AppWidgetRegistry.ST_RECEIVABLE_CARD -> {
                                            StoreVibrantStatCard(
                                                title = "TOTAL PIUTANG",
                                                subtitle = "$combinedReceivableCount orang • Gabungan",
                                                amount = combinedReceivable,
                                                icon = Icons.Filled.ArrowDownward,
                                                gradientColors = listOf(Color(0xFF0F766E), Color(0xFF14B8A6)),
                                                tag = "store_dash_receivable_card",
                                                onClick = onOpenUnifiedDebt,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        AppWidgetRegistry.ST_PAYABLE_CARD -> {
                                            StoreVibrantStatCard(
                                                title = "TOTAL UTANG",
                                                subtitle = "$combinedPayableCount orang • Gabungan",
                                                amount = combinedPayable,
                                                icon = Icons.Filled.ArrowUpward,
                                                gradientColors = listOf(Color(0xFFEA580C), StoreCoralError),
                                                tag = "store_dash_payable_card",
                                                onClick = onOpenUnifiedDebt,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        AppWidgetRegistry.ST_POS_CARD -> {
                                            StoreBigActionTile(
                                                title = "Kasir Penjualan",
                                                subtitle = "Buat nota jual & struk",
                                                badge = "${sales.size} nota",
                                                icon = Icons.Filled.PointOfSale,
                                                accent = StoreSkyPrimary,
                                                tag = "store_menu_pos_card",
                                                onClick = onOpenPos,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        AppWidgetRegistry.ST_PURCHASE_CARD -> {
                                            StoreBigActionTile(
                                                title = "Beli Stok",
                                                subtitle = "Supplier & masuk FIFO",
                                                badge = "Belanja",
                                                icon = Icons.Filled.LocalMall,
                                                accent = StoreTealSecondary,
                                                tag = "store_menu_purchase_card",
                                                onClick = onOpenPurchasing,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        AppWidgetRegistry.ST_SALES_HISTORY -> {
                                            StoreCompactHistoryTile(
                                                title = "Riwayat Penjualan",
                                                badge = "${sales.size} nota",
                                                icon = Icons.Filled.ReceiptLong,
                                                accent = StoreSkyPrimary,
                                                tag = "store_menu_sales_history_card",
                                                onClick = onOpenSalesHistory,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        AppWidgetRegistry.ST_PURCHASE_HISTORY -> {
                                            StoreCompactHistoryTile(
                                                title = "Riwayat Beli Stok",
                                                badge = "${purchases.size} faktur",
                                                icon = Icons.Filled.History,
                                                accent = StoreTealSecondary,
                                                tag = "store_menu_purchase_history_card",
                                                onClick = onOpenPurchaseHistory,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        AppWidgetRegistry.ST_REVIEW_STRIP -> {
                                            val hasPending = pendingSalesCount > 0
                                            val accent = if (hasPending) Color(0xFFD97706) else MaterialTheme.colorScheme.onSurfaceVariant
                                            Surface(
                                                shape = MaterialTheme.shapes.medium,
                                                color = if (hasPending) Color(0xFFFEF3C7) else MaterialTheme.colorScheme.surface,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(MaterialTheme.shapes.medium)
                                                    .border(
                                                        1.dp,
                                                        if (hasPending) Color(0xFFF59E0B) else MaterialTheme.colorScheme.outlineVariant,
                                                        MaterialTheme.shapes.medium
                                                    )
                                                    .clickable(onClick = onOpenReviewQueue)
                                                    .testTag("store_menu_review_card")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.DoneAll,
                                                        contentDescription = "Review Karyawan Toko",
                                                        tint = accent,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Review Penjualan Karyawan",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Text(
                                                            text = "Setujui massal nota kasir karyawan toko",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Surface(
                                                        shape = RoundedCornerShape(50),
                                                        color = if (hasPending) Color(0xFFF59E0B) else MaterialTheme.colorScheme.surfaceContainerHigh
                                                    ) {
                                                        Text(
                                                            text = if (hasPending) "$pendingSalesCount review" else "0 antrean",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (hasPending) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                                        )
                                                    }
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }

                                        AppWidgetRegistry.ST_STOCK_BOOK -> {
                                            if (isStaffRole) {
                                                StoreBigActionTile(
                                                    title = "Cek Buku Stok",
                                                    subtitle = "Lihat sisa & harga jual",
                                                    badge = "${products.size} item",
                                                    icon = Icons.Filled.Inventory2,
                                                    accent = StoreTealSecondary,
                                                    tag = "store_menu_stock_card",
                                                    onClick = onOpenStockBook,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            } else {
                                                val stockDesc = buildString {
                                                    append("Nilai stok FIFO ${Formatters.formatRupiah(totalStockValue)}")
                                                    if (lowStockCount > 0) append(" • $lowStockCount stok menipis")
                                                    append(" • Riwayat, Manufaktur & Lapor Hilang")
                                                }
                                                StoreCleanMenuCard(
                                                    title = "Buku Stok & Manufaktur",
                                                    description = stockDesc,
                                                    trailingBadge = "${products.size} barang",
                                                    icon = Icons.Filled.Inventory2,
                                                    accent = StoreSkyPrimary,
                                                    tag = "store_menu_stock_card",
                                                    onClick = onOpenStockBook
                                                )
                                            }
                                        }

                                        AppWidgetRegistry.ST_DEBT_BOOK -> {
                                            StoreCleanMenuCard(
                                                title = "Buku Utang & Piutang Terpadu",
                                                description = "Kelola piutang pelanggan & utang supplier gabungan Hasil Bumi dan Toko",
                                                trailingBadge = "${unifiedDebts.size} aktif",
                                                icon = Icons.Filled.AccountBalanceWallet,
                                                accent = StoreTealSecondary,
                                                tag = "store_menu_debt_card",
                                                onClick = onOpenUnifiedDebt
                                            )
                                        }

                                        AppWidgetRegistry.ST_CONTACTS -> {
                                            StoreCleanMenuCard(
                                                title = "Pelanggan & Supplier Toko",
                                                description = "Database nasabah terpadu, bayar/terima, potong nota & riwayat lengkap",
                                                trailingBadge = "$contactCount kontak",
                                                icon = Icons.Filled.People,
                                                accent = StoreCyanTertiary,
                                                tag = "store_menu_contacts_card",
                                                onClick = onOpenContacts
                                            )
                                        }

                                        AppWidgetRegistry.ST_LEDGER_FINANCE -> {
                                            StoreCompactHistoryTile(
                                                title = "Laporan Kas",
                                                badge = "Keuangan & Saldo",
                                                icon = Icons.Filled.Assessment,
                                                accent = StoreSkyPrimary,
                                                tag = "store_shortcut_ledger_finance",
                                                onClick = onOpenLedgerFinance,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        AppWidgetRegistry.ST_NON_OPS -> {
                                            StoreCompactHistoryTile(
                                                title = "Non-Ops",
                                                badge = "CAPEX & Prive",
                                                icon = Icons.Filled.Savings,
                                                accent = StoreTealSecondary,
                                                tag = "store_shortcut_non_operational",
                                                onClick = onOpenNonOperational,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        AppWidgetRegistry.ST_GLOBAL_REPORT -> {
                                            StoreCleanMenuCard(
                                                title = "Laba Rugi & Neraca Usaha",
                                                description = "Laporan keuangan global & stok gudang dalam tema terang Mode Toko",
                                                trailingBadge = "Laporan",
                                                icon = Icons.Filled.TrendingUp,
                                                accent = StoreCyanTertiary,
                                                tag = "store_shortcut_ledger_report",
                                                onClick = onOpenLedgerReport
                                            )
                                        }

                                        else -> {
                                            AddOnWidgetCardContent(
                                                spec = spec,
                                                commodityStocks = commodityStocks,
                                                onOpenBukuBesar = onOpenLedgerReport
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "store_dash_spacer") {
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        // Clean Docked Quick Action Bottom Bar (inspired by screenshot bottom bar)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isStaffRole) {
                    OutlinedButton(
                        onClick = onOpenPurchasing,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("store_bottom_quick_purchase")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocalMall,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Beli Stok", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                Button(
                    onClick = onOpenPos,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .testTag("store_bottom_quick_pos")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PointOfSale,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Buat Nota Jual", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun StoreVibrantStatCard(
    title: String,
    subtitle: String,
    amount: Double,
    icon: ImageVector,
    gradientColors: List<Color>,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.horizontalGradient(gradientColors))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 12.dp)
            .testTag(tag)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = Formatters.formatRupiah(amount),
                style = TabularNumericStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = Color.White.copy(alpha = 0.86f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StoreBigActionTile(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StoreCompactHistoryTile(
    title: String,
    badge: String,
    icon: ImageVector,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(15.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        modifier = modifier
            .clip(RoundedCornerShape(15.dp))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(15.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accent.copy(alpha = 0.13f)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StoreCleanMenuCard(
    title: String,
    description: String,
    trailingBadge: String,
    icon: ImageVector,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accent.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = trailingBadge,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Buka $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
