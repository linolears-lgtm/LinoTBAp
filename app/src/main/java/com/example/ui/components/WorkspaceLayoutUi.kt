package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.WorkspaceLayoutHolder
import com.example.data.model.AppWidgetRegistry
import com.example.data.model.RegisteredWidgetMeta
import com.example.data.model.WidgetHostTarget
import com.example.data.model.WidgetPlacementSpec
import com.example.data.model.WidgetSizeScale
import com.example.data.model.WorkspaceLayoutConfig
import com.example.domain.CommodityStockSummary
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToLong

val LocalWorkspaceLayout = compositionLocalOf { WorkspaceLayoutConfig.defaultConfig() }

@Composable
fun ProvideWorkspaceLayout(
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(context) {
        WorkspaceLayoutHolder.ensureInitialized(context)
    }
    val activeConfig by WorkspaceLayoutHolder.activeConfig.collectAsStateWithLifecycle()
    CompositionLocalProvider(LocalWorkspaceLayout provides activeConfig) {
        content()
    }
}

/**
 * Applies a widget's configured [WidgetSizeScale] cleanly via LocalDensity font scaling
 * while keeping minimum 48.dp touch target accessibility intact.
 */
@Composable
fun ScaledWidgetSlot(
    sizeScale: WidgetSizeScale,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, sizeScale) {
        Density(
            density = baseDensity.density,
            fontScale = (baseDensity.fontScale * sizeScale.factor).coerceIn(0.75f, 1.55f)
        )
    }
    androidx.compose.foundation.layout.Box(
        modifier = modifier.heightIn(min = (48f * sizeScale.factor).coerceAtLeast(48f).dp)
    ) {
        CompositionLocalProvider(LocalDensity provides scaledDensity) {
            content()
        }
    }
}

/**
 * Applies a menu scope's configured font scale via LocalDensity so every text and numeric table
 * inside that menu respects the user's MenuLayoutSpec cleanly.
 */
@Composable
fun ProvideMenuLayoutScale(
    scope: com.example.data.model.MenuLayoutScope,
    content: @Composable (com.example.data.model.MenuLayoutSpec) -> Unit
) {
    val menuSpec = LocalWorkspaceLayout.current.menuSpec(scope)
    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, menuSpec.safeFontScale) {
        Density(
            density = baseDensity.density,
            fontScale = (baseDensity.fontScale * menuSpec.safeFontScale).coerceIn(0.75f, 1.50f)
        )
    }
    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        content(menuSpec)
    }
}

private fun formatRpCompact(value: Double): String {
    val nf = NumberFormat.getNumberInstance(Locale("id", "ID"))
    return "Rp ${nf.format(value.roundToLong())}"
}

private fun formatKgCompact(kg: Double): String {
    val rounded = ((kg * 10.0).roundToLong()) / 10.0
    return if (rounded % 1.0 == 0.0) {
        val nf = NumberFormat.getNumberInstance(Locale("id", "ID"))
        "${nf.format(rounded.toLong())} kg"
    } else {
        String.format(Locale("id", "ID"), "%,.1f kg", rounded)
    }
}

/**
 * Non-intrusive top discovery banner shown when developer ships a new widget in [AppWidgetRegistry].
 * Explains data source & displayed data and lets user place it on any Dashboard or Menu.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewWidgetDiscoveryBanner(
    unseenWidgets: List<RegisteredWidgetMeta>,
    onPlaceWidget: (widgetId: String, host: WidgetHostTarget) -> Unit,
    onDismissWidget: (widgetId: String) -> Unit,
    onOpenLayoutStudio: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val widget = unseenWidgets.firstOrNull() ?: return
    var showPlacementDialog by remember(widget.id) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("new_widget_discovery_banner")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = "Widget baru tersedia",
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Widget Baru: ${widget.title}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Pilih sendiri posisi penempatannya di Dashboard atau Menu",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                            maxLines = 2
                        )
                    }
                }
                IconButton(
                    onClick = { onDismissWidget(widget.id) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("new_widget_banner_dismiss")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Tutup notifikasi widget baru",
                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { showPlacementDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("new_widget_banner_place_button")
                ) {
                    Text("Lihat Alur & Pasang", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        onDismissWidget(widget.id)
                        onOpenLayoutStudio()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("new_widget_banner_studio_button")
                ) {
                    Text("Atur Nanti", maxLines = 1)
                }
            }
        }
    }

    if (showPlacementDialog) {
        var selectedHost by remember { mutableStateOf(WidgetHostTarget.DASHBOARD_HASIL_BUMI) }
        AlertDialog(
            onDismissRequest = { showPlacementDialog = false },
            title = { Text(widget.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Alur Sumber Data:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = widget.dataSourceFlow,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "Data yang Ditampilkan:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = widget.displayedDataSummary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    Text(
                        text = "Mau ditaruh di mana?",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        widget.supportedHosts.forEach { target ->
                            FilterChip(
                                selected = selectedHost == target,
                                onClick = { selectedHost = target },
                                label = { Text(target.shortLabel) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPlaceWidget(widget.id, selectedHost)
                        showPlacementDialog = false
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("new_widget_dialog_confirm")
                ) {
                    Text("Pasang Sekarang")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onDismissWidget(widget.id)
                        showPlacementDialog = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Simpan Dulu")
                }
            }
        )
    }
}

/**
 * First built-in discoverable Add-On Widget: Monitoring Stok Hasil Bumi.
 * Reads live FIFO commodity stock summaries from AppViewModel without changing app color palettes.
 */
@Composable
fun MonitoringStokHasilBumiWidgetCard(
    commodityStocks: List<CommodityStockSummary>,
    sizeScale: WidgetSizeScale = WidgetSizeScale.NORMAL,
    onOpenDetail: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val scale = sizeScale.factor
    val activeStocks = remember(commodityStocks) {
        commodityStocks.sortedByDescending { it.remainingStockKg }
    }
    val totalKg = remember(activeStocks) { activeStocks.sumOf { it.remainingStockKg.coerceAtLeast(0.0) } }
    val totalValueRp = remember(activeStocks) { activeStocks.sumOf { it.inventoryValueRp.coerceAtLeast(0.0) } }
    val lowStockCount = remember(activeStocks) {
        activeStocks.count { it.remainingStockKg > 0.0 && it.remainingStockKg <= 50.0 }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (onOpenDetail != null) Modifier.clickable { onOpenDetail() } else Modifier
            )
            .testTag("widget_addon_hb_stock_monitor")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding((14f * scale).dp),
            verticalArrangement = Arrangement.spacedBy((8f * scale).dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Inventory,
                            contentDescription = "Monitoring Stok Hasil Bumi",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(7.dp)
                                .size((18f * scale).dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Monitoring Stok Hasil Bumi",
                            fontSize = (14f * scale).sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${activeStocks.size} komoditas • Real-time FIFO",
                            fontSize = (11f * scale).sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
                if (onOpenDetail != null) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Buka rincian stok",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Summary KPI Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(
                            text = "Total Stok Gudang",
                            fontSize = (10.5f * scale).sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatKgCompact(totalKg),
                            fontSize = (15f * scale).sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(
                            text = "Nilai Modal Stok",
                            fontSize = (10.5f * scale).sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatRpCompact(totalValueRp),
                            fontSize = (14f * scale).sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (lowStockCount > 0) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = "Stok menipis",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "$lowStockCount komoditas stok menipis (<= 50 kg)",
                            fontSize = (11f * scale).sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            if (activeStocks.isEmpty()) {
                Text(
                    text = "Belum ada transaksi timbang komoditas. Stok otomatis terisi dari Nota Timbang.",
                    fontSize = (11.5f * scale).sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    activeStocks.take(4).forEach { stock ->
                        val avgPrice = if (stock.remainingStockKg > 0.01) {
                            stock.inventoryValueRp / stock.remainingStockKg
                        } else 0.0
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stock.commodityName,
                                    fontSize = (12.5f * scale).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (avgPrice > 1.0) {
                                    Text(
                                        text = "Modal rata-rata ${formatRpCompact(avgPrice)}/kg",
                                        fontSize = (10.5f * scale).sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = formatKgCompact(stock.remainingStockKg),
                                    fontSize = (12.5f * scale).sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (stock.remainingStockKg <= 50.0) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                                Text(
                                    text = formatRpCompact(stock.inventoryValueRp),
                                    fontSize = (10.5f * scale).sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (activeStocks.size > 4) {
                        Text(
                            text = "+${activeStocks.size - 4} komoditas lainnya di Buku Besar",
                            fontSize = (11f * scale).sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

/**
 * Central renderer for all registered Add-On Discovery widgets.
 * Future developer-created widgets add 1 branch here matching their [AppWidgetRegistry] ID.
 */
@Composable
fun AddOnWidgetCardContent(
    spec: WidgetPlacementSpec,
    commodityStocks: List<CommodityStockSummary>,
    onOpenBukuBesar: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    when (spec.widgetId) {
        AppWidgetRegistry.ADDON_HB_STOCK_MONITOR -> MonitoringStokHasilBumiWidgetCard(
            commodityStocks = commodityStocks,
            sizeScale = spec.sizeScale,
            onOpenDetail = onOpenBukuBesar,
            modifier = modifier
        )
    }
}

/**
 * Drop-in host for non-dashboard menus (Buku Besar, Riwayat, Buku Stok, Pelanggan)
 * so any Add-On widget placed there by the user renders automatically.
 */
@Composable
fun PlacedAddOnWidgetsHost(
    hostTarget: WidgetHostTarget,
    commodityStocks: List<CommodityStockSummary>,
    onOpenBukuBesar: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val layout = LocalWorkspaceLayout.current
    val placed = remember(layout, hostTarget) { layout.placedAddOnWidgetsForHost(hostTarget) }
    if (placed.isEmpty()) return

    val rows = remember(placed) { WorkspaceLayoutConfig.chunkIntoGridRows(placed) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        rows.forEach { rowWidgets ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowWidgets.forEach { spec ->
                    AddOnWidgetCardContent(
                        spec = spec,
                        commodityStocks = commodityStocks,
                        onOpenBukuBesar = onOpenBukuBesar,
                        modifier = Modifier.weight(spec.span.units.toFloat())
                    )
                }
            }
        }
    }
}
