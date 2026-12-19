package com.example.ui.screens.store

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MenuLayoutScope
import com.example.data.model.StoreProduct
import com.example.data.model.WidgetHostTarget
import com.example.domain.CommodityStockSummary
import com.example.domain.Formatters
import com.example.domain.StockAvailabilityFilter
import com.example.domain.StockFilterState
import com.example.domain.StockNumericFilterMode
import com.example.domain.StockSortOption
import com.example.domain.StoreFilterEngine
import com.example.domain.StoreProductLedgerSummary
import com.example.domain.StoreStockLedgerEngine
import com.example.ui.components.CurrencyVisualTransformation
import com.example.ui.components.PlacedAddOnWidgetsHost
import com.example.ui.components.ProvideMenuLayoutScale
import com.example.ui.theme.StoreCoralError
import com.example.ui.theme.StoreSkyPrimary
import com.example.ui.theme.StoreTealSecondary
import com.example.ui.theme.TabularNumericStyle
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val UNIT_SUGGESTIONS = listOf("zak", "pcs", "buah", "dus", "kg", "liter", "karung", "ikat")

private enum class StoreStockDisplayMode(val label: String) {
    BOOK_FIFO("Stok Pembukuan"),
    PHYSICAL_WAREHOUSE("Stok Fisik (+ Belum Diantar)"),
    PENDING_DO_ONLY("Ada D/O Belum Antar")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreStockViewerScreen(
    products: List<StoreProduct>,
    stockSummaries: Map<String, StoreProductLedgerSummary> = emptyMap(),
    availableUnits: List<String> = UNIT_SUGGESTIONS,
    hbCommodityStocks: List<CommodityStockSummary> = emptyList(),
    isStaffRole: Boolean,
    canAdminWrite: Boolean,
    onRequireUpgrade: (String) -> Unit,
    onOpenProductHistory: (StoreProduct) -> Unit,
    onRequestEditOpeningStock: (StoreProduct) -> Unit,
    onSaveProduct: (StoreProduct) -> Unit,
    onDeleteProduct: (String) -> Unit,
    onAddUnit: ((String) -> Unit)? = null,
    onRenameUnit: ((oldUnit: String, newUnit: String) -> Unit)? = null,
    onRecordStockLoss: (product: StoreProduct, qtyLost: Double, note: String) -> Unit,
    onRecordManufacture: (
        sourceProduct: StoreProduct,
        sourceQty: Double,
        targetProduct: StoreProduct,
        targetQty: Double,
        note: String
    ) -> Unit,
    onLoadProductPhoto: (suspend (StoreProduct) -> Bitmap?)? = null,
    onLoadProductPhotoBase64: (suspend (StoreProduct) -> String)? = null,
    modifier: Modifier = Modifier
) {
    var filterState by remember { mutableStateOf(StockFilterState()) }
    var stockDisplayMode by remember { mutableStateOf(StoreStockDisplayMode.BOOK_FIFO) }
    var filterExpanded by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<StoreProduct?>(null) }
    var showProductDialog by remember { mutableStateOf(false) }
    var deleteConfirmProduct by remember { mutableStateOf<StoreProduct?>(null) }
    var showManufactureDialog by remember { mutableStateOf(false) }
    var showStockLossDialog by remember { mutableStateOf(false) }
    var showManageUnitsDialog by remember { mutableStateOf(false) }

    val pendingDoProductCount = remember(stockSummaries) {
        stockSummaries.values.count { it.pendingDeferredDeliveryQty > 0.0001 }
    }

    // Apply live FIFO closing stock (or Physical Warehouse stock = FIFO + undelivered D/O) for filtering/sorting
    val liveProducts = remember(products, stockSummaries, stockDisplayMode) {
        products.map { p ->
            val sum = stockSummaries[p.id]
            val effectiveQty = when (stockDisplayMode) {
                StoreStockDisplayMode.BOOK_FIFO -> sum?.closingQty ?: p.stockQty
                StoreStockDisplayMode.PHYSICAL_WAREHOUSE,
                StoreStockDisplayMode.PENDING_DO_ONLY -> sum?.physicalStockQty ?: p.stockQty
            }
            p.copy(stockQty = effectiveQty)
        }.let { list ->
            if (stockDisplayMode == StoreStockDisplayMode.PENDING_DO_ONLY) {
                list.filter { (stockSummaries[it.id]?.pendingDeferredDeliveryQty ?: 0.0) > 0.0001 }
            } else {
                list
            }
        }
    }

    val filteredProducts = remember(liveProducts, filterState) {
        StoreFilterEngine.filterAndSortProducts(liveProducts, filterState)
    }

    ProvideMenuLayoutScale(MenuLayoutScope.STORE_STOCK) { menuSpec ->
        val spacingDp = (8f * menuSpec.paddingFactor).dp
        val cardColumns = menuSpec.gridColumns.coerceIn(1, 3)

        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(spacingDp)
        ) {
        // Admin Top Quick Action Row: + Barang Baru, Manufaktur/Rubah Satuan, Lapor Hilang
        if (!isStaffRole) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (!canAdminWrite) {
                            onRequireUpgrade("Menambah Master Barang baru memerlukan langganan aktif.")
                        } else {
                            editingProduct = null
                            showProductDialog = true
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("store_add_product_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Barang Baru", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        if (!canAdminWrite) {
                            onRequireUpgrade("Manufaktur / Rubah Satuan memerlukan langganan aktif.")
                        } else {
                            showManufactureDialog = true
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("store_open_manufacture_btn")
                ) {
                    Icon(Icons.Default.Transform, contentDescription = null, modifier = Modifier.size(16.dp), tint = StoreTealSecondary)
                    Spacer(Modifier.width(4.dp))
                    Text("Manufaktur / Rubah Satuan", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StoreTealSecondary)
                }

                if (onAddUnit != null && onRenameUnit != null) {
                    OutlinedButton(
                        onClick = {
                            if (!canAdminWrite) {
                                onRequireUpgrade("Mengelola satuan barang memerlukan langganan aktif.")
                            } else {
                                showManageUnitsDialog = true
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("store_manage_units_btn")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = StoreSkyPrimary)
                        Spacer(Modifier.width(4.dp))
                        Text("Kelola Satuan", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StoreSkyPrimary)
                    }
                }

                OutlinedButton(
                    onClick = {
                        if (!canAdminWrite) {
                            onRequireUpgrade("Lapor Hilang Stok memerlukan langganan aktif.")
                        } else {
                            showStockLossDialog = true
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("store_open_loss_btn")
                ) {
                    Icon(Icons.Default.ReportProblem, contentDescription = null, modifier = Modifier.size(16.dp), tint = StoreCoralError)
                    Spacer(Modifier.width(4.dp))
                    Text("Lapor Hilang", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StoreCoralError)
                }
            }
        }

        // Compact Search + Collapsible Filter & Sort Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = filterState.searchQuery,
                onValueChange = { filterState = filterState.copy(searchQuery = it) },
                placeholder = { Text("Cari nama barang / satuan...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Cari") },
                trailingIcon = {
                    if (filterState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { filterState = filterState.copy(searchQuery = "") }) {
                            Icon(Icons.Default.Close, contentDescription = "Hapus pencarian")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("store_stock_search_input")
            )

            val badgeCount = filterState.activeExtraFilterCount
            BadgedBox(
                badge = {
                    if (badgeCount > 0) {
                        Badge { Text("$badgeCount") }
                    }
                }
            ) {
                FilterChip(
                    selected = filterExpanded || badgeCount > 0,
                    onClick = { filterExpanded = !filterExpanded },
                    leadingIcon = { Icon(Icons.Default.FilterList, contentDescription = "Filter & Sortir") },
                    label = { Text("Filter") },
                    modifier = Modifier.testTag("store_stock_filter_toggle")
                )
            }
        }

        // Collapsible Multi-Filter Panel
        AnimatedVisibility(visible = filterExpanded) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Sortir & Filter Stok", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        TextButton(
                            onClick = { filterState = filterState.reset() },
                            modifier = Modifier.testTag("store_stock_reset_filter")
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reset Filter")
                        }
                    }

                    Text("Urutkan:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StockSortOption.entries.forEach { opt ->
                            FilterChip(
                                selected = filterState.sortOption == opt,
                                onClick = { filterState = filterState.copy(sortOption = opt) },
                                label = { Text(opt.label) }
                            )
                        }
                    }

                    Text("Ketersediaan:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StockAvailabilityFilter.entries.forEach { av ->
                            FilterChip(
                                selected = filterState.availability == av,
                                onClick = { filterState = filterState.copy(availability = av) },
                                label = { Text(av.label) }
                            )
                        }
                    }

                    Text("Filter Stok Numerik:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StockNumericFilterMode.entries.forEach { mode ->
                            FilterChip(
                                selected = filterState.numericMode == mode,
                                onClick = { filterState = filterState.copy(numericMode = mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                    if (filterState.numericMode != StockNumericFilterMode.NONE) {
                        OutlinedTextField(
                            value = filterState.numericThreshold,
                            onValueChange = { filterState = filterState.copy(numericThreshold = it) },
                            label = { Text("Batas Angka Stok (N)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("store_stock_numeric_threshold")
                        )
                    }
                }
            }
        }

        // Stock Mode Filter Strip: Stok Pembukuan (FIFO) vs Stok Fisik Gudang (+ Belum Diantar D/O)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = stockDisplayMode == StoreStockDisplayMode.BOOK_FIFO,
                onClick = { stockDisplayMode = StoreStockDisplayMode.BOOK_FIFO },
                label = { Text("Stok Pembukuan", fontSize = 11.sp) },
                modifier = Modifier.testTag("store_stock_mode_book")
            )
            FilterChip(
                selected = stockDisplayMode == StoreStockDisplayMode.PHYSICAL_WAREHOUSE,
                onClick = { stockDisplayMode = StoreStockDisplayMode.PHYSICAL_WAREHOUSE },
                label = {
                    Text(
                        text = if (pendingDoProductCount > 0) {
                            "Stok Fisik (+ Belum Diantar)"
                        } else {
                            "Stok Fisik Gudang"
                        },
                        fontSize = 11.sp
                    )
                },
                modifier = Modifier.testTag("store_stock_mode_physical")
            )
            FilterChip(
                selected = stockDisplayMode == StoreStockDisplayMode.PENDING_DO_ONLY,
                onClick = { stockDisplayMode = StoreStockDisplayMode.PENDING_DO_ONLY },
                label = {
                    Text(
                        text = if (pendingDoProductCount > 0) {
                            "Ada D/O Belum Antar ($pendingDoProductCount)"
                        } else {
                            "Ada D/O Belum Antar"
                        },
                        fontSize = 11.sp
                    )
                },
                modifier = Modifier.testTag("store_stock_mode_pending_do")
            )
        }

        // Summary strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = when (stockDisplayMode) {
                    StoreStockDisplayMode.BOOK_FIFO -> "${filteredProducts.size}/${products.size} barang • Pembukuan FIFO"
                    StoreStockDisplayMode.PHYSICAL_WAREHOUSE -> "${filteredProducts.size}/${products.size} barang • Hitung Fisik Gudang (+ D/O)"
                    StoreStockDisplayMode.PENDING_DO_ONLY -> "${filteredProducts.size} barang masih ada titipan D/O belum diantar"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!isStaffRole) {
                val totalAssetValue = stockSummaries.values.sumOf { it.closingInventoryValue }
                Text(
                    text = "FIFO: ${Formatters.formatRupiah(totalAssetValue)}",
                    style = TabularNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (filteredProducts.isEmpty()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(spacingDp)
            ) {
                item(key = "store_stock_addon_widgets_empty") {
                    PlacedAddOnWidgetsHost(
                        hostTarget = WidgetHostTarget.MENU_STOCK_TOKO,
                        commodityStocks = hbCommodityStocks
                    )
                }
                item(key = "store_stock_empty_msg") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.Inventory2,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (products.isEmpty()) "Belum ada barang di Buku Stok Toko." else "Tidak ada barang sesuai filter.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            val productRows = remember(filteredProducts, cardColumns) {
                filteredProducts.chunked(cardColumns)
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(spacingDp)
            ) {
                item(key = "store_stock_addon_widgets") {
                    PlacedAddOnWidgetsHost(
                        hostTarget = WidgetHostTarget.MENU_STOCK_TOKO,
                        commodityStocks = hbCommodityStocks
                    )
                }
                if (cardColumns <= 1) {
                    items(filteredProducts, key = { it.id.ifBlank { it.name } }) { product ->
                        val rawProduct = products.firstOrNull { it.id == product.id } ?: product
                        val sum = stockSummaries[product.id]
                        StoreProductCard(
                            product = rawProduct,
                            summary = sum,
                            displayMode = stockDisplayMode,
                            isStaffRole = isStaffRole,
                            onOpenHistory = { onOpenProductHistory(rawProduct) },
                            onEdit = {
                                if (!canAdminWrite) {
                                    onRequireUpgrade("Mengubah data Master Barang memerlukan langganan aktif.")
                                } else {
                                    editingProduct = rawProduct
                                    showProductDialog = true
                                }
                            },
                            onDelete = {
                                if (!canAdminWrite) {
                                    onRequireUpgrade("Menghapus Master Barang memerlukan langganan aktif.")
                                } else {
                                    deleteConfirmProduct = rawProduct
                                }
                            }
                        )
                    }
                } else {
                    items(
                        items = productRows,
                        key = { row -> row.joinToString("|") { it.id.ifBlank { it.name } } }
                    ) { rowProducts ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacingDp)
                        ) {
                            rowProducts.forEach { product ->
                                val rawProduct = products.firstOrNull { it.id == product.id } ?: product
                                val sum = stockSummaries[product.id]
                                Box(modifier = Modifier.weight(1f)) {
                                    StoreProductCard(
                                        product = rawProduct,
                                        summary = sum,
                                        displayMode = stockDisplayMode,
                                        isStaffRole = isStaffRole,
                                        onLoadProductPhoto = onLoadProductPhoto,
                                        onOpenHistory = { onOpenProductHistory(rawProduct) },
                                        onEdit = {
                                            if (!canAdminWrite) {
                                                onRequireUpgrade("Mengubah data Master Barang memerlukan langganan aktif.")
                                            } else {
                                                editingProduct = rawProduct
                                                showProductDialog = true
                                            }
                                        },
                                        onDelete = {
                                            if (!canAdminWrite) {
                                                onRequireUpgrade("Menghapus Master Barang memerlukan langganan aktif.")
                                            } else {
                                                deleteConfirmProduct = rawProduct
                                            }
                                        }
                                    )
                                }
                            }
                            repeat(cardColumns - rowProducts.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (showProductDialog) {
        StoreProductFormDialog(
            initial = editingProduct,
            currentClosingQty = editingProduct?.let { stockSummaries[it.id]?.closingQty ?: it.stockQty },
            availableUnits = availableUnits,
            onLoadProductPhotoBase64 = onLoadProductPhotoBase64,
            onOpenManageUnits = if (!isStaffRole && onAddUnit != null && onRenameUnit != null) {
                { showManageUnitsDialog = true }
            } else null,
            onDismiss = { showProductDialog = false },
            onRequestEditOpeningStockWithPin = { prod ->
                showProductDialog = false
                onRequestEditOpeningStock(prod)
            },
            onSave = { prod ->
                onSaveProduct(prod)
                showProductDialog = false
            }
        )
    }

    if (showManageUnitsDialog && onAddUnit != null && onRenameUnit != null) {
        ManageStoreUnitsDialog(
            units = availableUnits,
            products = products,
            onAddUnit = onAddUnit,
            onRenameUnit = onRenameUnit,
            onDismiss = { showManageUnitsDialog = false }
        )
    }

    if (showManufactureDialog) {
        StoreManufactureDialog(
            products = products,
            stockSummaries = stockSummaries,
            onDismiss = { showManufactureDialog = false },
            onConfirm = { src, srcQty, tgt, tgtQty, note ->
                onRecordManufacture(src, srcQty, tgt, tgtQty, note)
                showManufactureDialog = false
            }
        )
    }

    if (showStockLossDialog) {
        StoreStockLossDialog(
            products = products,
            stockSummaries = stockSummaries,
            onDismiss = { showStockLossDialog = false },
            onConfirm = { prod, qtyLost, note ->
                onRecordStockLoss(prod, qtyLost, note)
                showStockLossDialog = false
            }
        )
    }

    deleteConfirmProduct?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmProduct = null },
            title = { Text("Hapus Barang?", fontWeight = FontWeight.Bold) },
            text = { Text("Barang '${target.name}' akan dihapus dari Master Barang Toko.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProduct(target.id)
                        deleteConfirmProduct = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmProduct = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun StoreProductCard(
    product: StoreProduct,
    summary: StoreProductLedgerSummary?,
    displayMode: StoreStockDisplayMode,
    isStaffRole: Boolean,
    onLoadProductPhoto: (suspend (StoreProduct) -> Bitmap?)? = null,
    onOpenHistory: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val decodedPhoto by produceState<Bitmap?>(
        initialValue = null,
        key1 = product.id,
        key2 = product.hasPhoto,
        key3 = product.photoBase64
    ) {
        value = if (onLoadProductPhoto != null) {
            onLoadProductPhoto(product)
        } else if (product.photoBase64.isNotBlank()) {
            withContext(Dispatchers.IO) { decodeProductPhoto(product.photoBase64) }
        } else {
            null
        }
    }
    val bookQty = summary?.closingQty ?: product.stockQty
    val pendingDoQty = summary?.pendingDeferredDeliveryQty ?: 0.0
    val physicalQty = bookQty + pendingDoQty
    val primaryQty = if (displayMode == StoreStockDisplayMode.BOOK_FIFO) bookQty else physicalQty
    val primaryStockPrefix = if (displayMode == StoreStockDisplayMode.BOOK_FIFO) "Stok" else "Fisik"
    val avgModal = summary?.weightedAverageUnitCost ?: product.referenceBuyPrice
    val stockDisplay = Formatters.formatWeightPlain(primaryQty)
    val isOutOfStock = primaryQty <= 0.0001

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenHistory)
            .testTag("store_product_card_${product.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                val photoBitmap = decodedPhoto
                if (photoBitmap != null) {
                    Image(
                        bitmap = photoBitmap.asImageBitmap(),
                        contentDescription = product.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Inventory2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = product.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = StoreSkyPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Lihat Riwayat Stok",
                        tint = StoreSkyPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isOutOfStock) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "$primaryStockPrefix: $stockDisplay ${product.unit}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isOutOfStock) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = "Jual: ${Formatters.formatRupiah(product.referenceSellPrice)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (pendingDoQty > 0.0001) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f)
                    ) {
                        val doInfo = if (displayMode == StoreStockDisplayMode.BOOK_FIFO) {
                            "Belum antar D/O: +${Formatters.formatWeightPlain(pendingDoQty)} ${product.unit} • Fisik: ${Formatters.formatWeightPlain(physicalQty)}"
                        } else {
                            "Pembukuan: ${Formatters.formatWeightPlain(bookQty)} ${product.unit} • Titip D/O: +${Formatters.formatWeightPlain(pendingDoQty)}"
                        }
                        Text(
                            text = doInfo,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                // Staff role strictly hides cost/modal; Admin sees Weighted-Average Modal (FIFO lots)
                if (!isStaffRole) {
                    Text(
                        text = "Modal Rata-Rata: ${Formatters.formatRupiah(avgModal)} / ${product.unit}",
                        style = MaterialTheme.typography.labelSmall,
                        color = StoreTealSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (!isStaffRole) {
                Column {
                    IconButton(onClick = onEdit, modifier = Modifier.size(38.dp).testTag("store_edit_product_${product.id}")) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Barang", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(38.dp).testTag("store_delete_product_${product.id}")) {
                        Icon(Icons.Default.Delete, contentDescription = "Hapus Barang", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun StoreProductFormDialog(
    initial: StoreProduct?,
    currentClosingQty: Double?,
    availableUnits: List<String> = UNIT_SUGGESTIONS,
    onLoadProductPhotoBase64: (suspend (StoreProduct) -> String)? = null,
    onOpenManageUnits: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onRequestEditOpeningStockWithPin: (StoreProduct) -> Unit,
    onSave: (StoreProduct) -> Unit
) {
    val isEditing = initial != null
    val context = LocalContext.current
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var unit by remember { mutableStateOf(initial?.unit ?: "pcs") }
    var openingStockText by remember {
        mutableStateOf(
            if (initial != null) Formatters.formatInputDecimal(initial.openingStockQty) else "0"
        )
    }
    var buyPriceText by remember {
        mutableStateOf(
            (initial?.openingUnitCost?.takeIf { it > 0 } ?: initial?.referenceBuyPrice?.takeIf { it > 0 })
                ?.roundToLong()?.toString().orEmpty()
        )
    }
    var sellPriceText by remember {
        mutableStateOf(initial?.referenceSellPrice?.takeIf { it > 0 }?.roundToLong()?.toString().orEmpty())
    }
    var photoBase64 by remember { mutableStateOf(initial?.photoBase64.orEmpty()) }
    var photoTouched by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(initial?.id, initial?.hasPhoto) {
        if (initial != null && photoBase64.isEmpty() && initial.hasPhoto && !photoTouched && onLoadProductPhotoBase64 != null) {
            val loaded = onLoadProductPhotoBase64(initial)
            if (!photoTouched && loaded.isNotBlank()) {
                photoBase64 = loaded
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            encodeCompressedProductPhoto(context, uri)?.let { encoded ->
                photoTouched = true
                photoBase64 = encoded
            }
        }
    }
    val decodedPreview = remember(photoBase64) { decodeProductPhoto(photoBase64) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (!isEditing) "Tambah Master Barang" else "Edit Master Barang",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (decodedPreview != null) {
                            Image(
                                bitmap = decodedPreview.asImageBitmap(),
                                contentDescription = "Foto Barang",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Pilih Foto")
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("store_product_pick_photo_btn")
                        ) { Text(if (photoBase64.isEmpty()) "Pilih Foto" else "Ganti Foto") }
                        if (photoBase64.isNotEmpty()) {
                            TextButton(onClick = {
                                photoTouched = true
                                photoBase64 = ""
                            }) {
                                Text("Hapus Foto", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Barang *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("store_product_name_input")
                )

                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it },
                    label = { Text("Satuan (contoh: dus, kg, zak, pcs) *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("store_product_unit_input")
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    availableUnits.forEach { sug ->
                        AssistChip(
                            onClick = { unit = sug },
                            label = { Text(sug) },
                            modifier = Modifier.testTag("store_unit_chip_$sug")
                        )
                    }
                    if (onOpenManageUnits != null) {
                        AssistChip(
                            onClick = onOpenManageUnits,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Kelola Satuan",
                                    modifier = Modifier.size(14.dp)
                                )
                            },
                            label = { Text("Kelola / +", fontWeight = FontWeight.Bold) },
                            modifier = Modifier.testTag("store_product_manage_units_chip")
                        )
                    }
                }

                // Opening Stock: Editable on CREATE, Blacked Out / Locked on EDIT with PIN button!
                if (!isEditing) {
                    OutlinedTextField(
                        value = openingStockText,
                        onValueChange = { openingStockText = it },
                        label = { Text("Stok Awal (hanya diisi saat pembuatan)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("store_product_stock_input")
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = "${Formatters.formatWeightPlain(initial!!.openingStockQty)} ${initial.unit} (Stok Sementara: ${Formatters.formatWeightPlain(currentClosingQty ?: initial.stockQty)})",
                            onValueChange = {},
                            enabled = false,
                            readOnly = true,
                            label = { Text("Stok Awal (Terkunci — Ikuti Riwayat FIFO)") },
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            colors = OutlinedTextFieldDefaults.colors(
                                disabledContainerColor = Color(0xFF1E293B),
                                disabledTextColor = Color(0xFF94A3B8),
                                disabledLabelColor = Color(0xFFCBD5E1),
                                disabledLeadingIconColor = Color(0xFF94A3B8),
                                disabledBorderColor = Color(0xFF334155)
                            ),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("store_product_stock_locked_input")
                        )
                        OutlinedButton(
                            onClick = { onRequestEditOpeningStockWithPin(initial) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("store_product_unlock_opening_pin_btn")
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ubah Stok Awal (Butuh PIN Admin)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }

                OutlinedTextField(
                    value = buyPriceText,
                    onValueChange = { buyPriceText = it.filter(Char::isDigit) },
                    label = { Text(if (!isEditing) "Harga Modal Awal / Referensi Beli (Rp)" else "Harga Beli Referensi (Rp)") },
                    prefix = { Text("Rp ") },
                    visualTransformation = CurrencyVisualTransformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("store_product_buy_price_input")
                )

                OutlinedTextField(
                    value = sellPriceText,
                    onValueChange = { sellPriceText = it.filter(Char::isDigit) },
                    label = { Text("Harga Jual Referensi / Umum (Rp)") },
                    prefix = { Text("Rp ") },
                    visualTransformation = CurrencyVisualTransformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("store_product_sell_price_input")
                )

                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    val cleanUnit = unit.trim().ifBlank { "pcs" }
                    if (cleanName.isEmpty()) {
                        errorMsg = "Nama barang wajib diisi."
                        return@Button
                    }
                    val openingQtyVal = openingStockText.trim().replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    val buyVal = buyPriceText.filter(Char::isDigit).toDoubleOrNull() ?: 0.0
                    val sellVal = sellPriceText.filter(Char::isDigit).toDoubleOrNull() ?: 0.0
                    val nextProduct = if (!isEditing) {
                        StoreProduct(
                            name = cleanName,
                            unit = cleanUnit,
                            stockQty = openingQtyVal,
                            openingStockQty = openingQtyVal,
                            openingUnitCost = buyVal,
                            openingStockDateMillis = System.currentTimeMillis(),
                            referenceBuyPrice = buyVal,
                            referenceSellPrice = sellVal,
                            photoBase64 = photoBase64
                        )
                    } else {
                        initial!!.copy(
                            name = cleanName,
                            unit = cleanUnit,
                            referenceBuyPrice = buyVal,
                            referenceSellPrice = sellVal,
                            photoBase64 = photoBase64,
                            hasPhoto = photoBase64.isNotBlank() || (initial.hasPhoto && !photoTouched)
                        )
                    }
                    onSave(nextProduct)
                },
                modifier = Modifier.testTag("store_product_save_button")
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

/**
 * Manufaktur / Rubah Satuan Dialog (e.g. Paku 7 / Dus -> Paku 7 / Kg).
 * Calculates exact FIFO cost consumed from source product and derives target unit modal automatically.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StoreManufactureDialog(
    products: List<StoreProduct>,
    stockSummaries: Map<String, StoreProductLedgerSummary>,
    onDismiss: () -> Unit,
    onConfirm: (StoreProduct, Double, StoreProduct, Double, String) -> Unit
) {
    var sourceProduct by remember { mutableStateOf<StoreProduct?>(products.firstOrNull()) }
    var targetProduct by remember { mutableStateOf<StoreProduct?>(products.getOrNull(1)) }
    var sourceExpanded by remember { mutableStateOf(false) }
    var targetExpanded by remember { mutableStateOf(false) }
    var sourceQtyText by remember { mutableStateOf("1") }
    var targetQtyText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val srcQty = sourceQtyText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val tgtQty = targetQtyText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val srcSummary = sourceProduct?.let { stockSummaries[it.id] }
    val estimatedFifoCost = remember(sourceProduct, srcSummary, srcQty) {
        val prod = sourceProduct ?: return@remember 0.0
        if (srcQty <= 0.0) return@remember 0.0
        StoreStockLedgerEngine.estimateFifoOutflow(
            summary = srcSummary,
            fallbackUnitCost = prod.referenceBuyPrice,
            qty = srcQty
        ).totalFifoCost
    }
    val derivedTargetUnitCost = if (tgtQty > 0.0001) estimatedFifoCost / tgtQty else 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Manufaktur / Rubah Satuan", fontWeight = FontWeight.Bold)
                Text(
                    text = "Contoh: Paku 7 / Dus → Paku 7 / Kg (Modal FIFO otomatis terhitung)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = sourceExpanded,
                    onExpandedChange = { sourceExpanded = it }
                ) {
                    OutlinedTextField(
                        value = sourceProduct?.let { "${it.name} (${it.unit})" } ?: "Pilih Barang Sumber",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Barang Sumber (Keluar)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sourceExpanded) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
                    )
                    ExposedDropdownMenu(
                        expanded = sourceExpanded,
                        onDismissRequest = { sourceExpanded = false }
                    ) {
                        products.forEach { p ->
                            val q = stockSummaries[p.id]?.closingQty ?: p.stockQty
                            DropdownMenuItem(
                                text = { Text("${p.name} (${Formatters.formatWeightPlain(q)} ${p.unit})") },
                                onClick = {
                                    sourceProduct = p
                                    sourceExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = sourceQtyText,
                    onValueChange = { sourceQtyText = it },
                    label = { Text("Jumlah Sumber Diubah (${sourceProduct?.unit ?: "satuan"})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                ExposedDropdownMenuBox(
                    expanded = targetExpanded,
                    onExpandedChange = { targetExpanded = it }
                ) {
                    OutlinedTextField(
                        value = targetProduct?.let { "${it.name} (${it.unit})" } ?: "Pilih Barang Tujuan",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Barang Tujuan / Hasil (Masuk)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = targetExpanded) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
                    )
                    ExposedDropdownMenu(
                        expanded = targetExpanded,
                        onDismissRequest = { targetExpanded = false }
                    ) {
                        products.filter { it.id != sourceProduct?.id }.forEach { p ->
                            val q = stockSummaries[p.id]?.closingQty ?: p.stockQty
                            DropdownMenuItem(
                                text = { Text("${p.name} (${Formatters.formatWeightPlain(q)} ${p.unit})") },
                                onClick = {
                                    targetProduct = p
                                    targetExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = targetQtyText,
                    onValueChange = { targetQtyText = it },
                    label = { Text("Hasil Jadi (${targetProduct?.unit ?: "satuan"}) *") },
                    placeholder = { Text("Misal: 25") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Live FIFO Cost Derivation Preview
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "PERHITUNGAN MODAL FIFO OTOMATIS",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "Nilai Modal Dipindahkan: ${Formatters.formatRupiah(estimatedFifoCost)}",
                            style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Modal Baru per ${targetProduct?.unit ?: "satuan"}: ${Formatters.formatRupiah(derivedTargetUnitCost)}",
                            style = TabularNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.ExtraBold),
                            color = StoreTealSecondary
                        )
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Catatan (Opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val src = sourceProduct
                    val tgt = targetProduct
                    if (src == null || tgt == null) {
                        errorMsg = "Pilih barang sumber dan barang tujuan terlebih dahulu."
                        return@Button
                    }
                    if (src.id == tgt.id) {
                        errorMsg = "Barang sumber dan barang tujuan tidak boleh sama."
                        return@Button
                    }
                    if (srcQty <= 0.0 || tgtQty <= 0.0) {
                        errorMsg = "Masukkan jumlah sumber dan hasil yang lebih dari 0."
                        return@Button
                    }
                    onConfirm(src, srcQty, tgt, tgtQty, noteText.trim())
                },
                modifier = Modifier.testTag("store_manufacture_confirm_btn")
            ) { Text("Proses Manufaktur", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

/**
 * Lapor Hilang / Rusak Stok Dialog.
 * Automatically posts the exact FIFO cost value as Beban Kerugian Stok in Laba Rugi.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StoreStockLossDialog(
    products: List<StoreProduct>,
    stockSummaries: Map<String, StoreProductLedgerSummary>,
    onDismiss: () -> Unit,
    onConfirm: (StoreProduct, Double, String) -> Unit
) {
    var selectedProduct by remember { mutableStateOf<StoreProduct?>(products.firstOrNull()) }
    var expanded by remember { mutableStateOf(false) }
    var qtyText by remember { mutableStateOf("1") }
    var reasonText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val qty = qtyText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val prodSummary = selectedProduct?.let { stockSummaries[it.id] }
    val estimatedLossValue = remember(selectedProduct, prodSummary, qty) {
        val prod = selectedProduct ?: return@remember 0.0
        if (qty <= 0.0) return@remember 0.0
        StoreStockLedgerEngine.estimateFifoOutflow(
            summary = prodSummary,
            fallbackUnitCost = prod.referenceBuyPrice,
            qty = qty
        ).totalFifoCost
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lapor Hilang / Rusak Stok", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedProduct?.let { "${it.name} (${it.unit})" } ?: "Pilih Barang",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Barang Hilang / Rusak") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        products.forEach { p ->
                            val q = stockSummaries[p.id]?.closingQty ?: p.stockQty
                            DropdownMenuItem(
                                text = { Text("${p.name} (Sisa ${Formatters.formatWeightPlain(q)} ${p.unit})") },
                                onClick = {
                                    selectedProduct = p
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text("Jumlah Hilang / Rusak (${selectedProduct?.unit ?: "satuan"})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = reasonText,
                    onValueChange = { reasonText = it },
                    label = { Text("Alasan / Keterangan *") },
                    placeholder = { Text("Misal: Rusak kena air / hilang gudang") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "NILAI BEBAN KERUGIAN (FIFO)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = Formatters.formatRupiah(estimatedLossValue),
                            style = TabularNumericStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold),
                            color = StoreCoralError
                        )
                        Text(
                            text = "Otomatis tercatat sebagai beban kerugian di Laporan Laba Rugi & mengurangi nilai stok Neraca tanpa memotong Kas/Bank.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }

                errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val prod = selectedProduct
                    if (prod == null) {
                        errorMsg = "Pilih barang terlebih dahulu."
                        return@Button
                    }
                    if (qty <= 0.0) {
                        errorMsg = "Jumlah hilang harus lebih dari 0."
                        return@Button
                    }
                    onConfirm(prod, qty, reasonText.trim().ifBlank { "Hilang / Rusak Stok" })
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("store_loss_confirm_btn")
            ) { Text("Catat Kerugian Stok", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun ManageStoreUnitsDialog(
    units: List<String>,
    products: List<StoreProduct>,
    onAddUnit: (String) -> Unit,
    onRenameUnit: (oldUnit: String, newUnit: String) -> Unit,
    onDismiss: () -> Unit
) {
    var newUnitInput by remember { mutableStateOf("") }
    var addError by remember { mutableStateOf<String?>(null) }
    var renamingTarget by remember { mutableStateOf<String?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var renameError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Kelola Satuan Barang Toko", fontWeight = FontWeight.Bold)
                Text(
                    text = "Tambah satuan baru atau ganti nama satuan yang sudah ada.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newUnitInput,
                        onValueChange = {
                            newUnitInput = it.take(30)
                            addError = null
                        },
                        label = { Text("Satuan baru (mis. sak, botol)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("store_unit_new_input")
                    )
                    Button(
                        onClick = {
                            val clean = newUnitInput.trim()
                            if (clean.isEmpty()) {
                                addError = "Nama satuan wajib diisi."
                            } else if (units.any { it.equals(clean, ignoreCase = true) }) {
                                addError = "Satuan '$clean' sudah ada."
                            } else {
                                onAddUnit(clean)
                                newUnitInput = ""
                                addError = null
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                        modifier = Modifier.testTag("store_unit_add_confirm_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Tambah Satuan", modifier = Modifier.size(18.dp))
                    }
                }
                addError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(units, key = { it.lowercase() }) { unit ->
                        val usageCount = products.count {
                            it.unit.trim().equals(unit.trim(), ignoreCase = true)
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = unit,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (usageCount > 0) "Dipakai $usageCount barang" else "Belum dipakai barang",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        renamingTarget = unit
                                        renameInput = unit
                                        renameError = null
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("store_unit_rename_btn_$unit")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Ganti nama satuan $unit",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("store_manage_units_close_btn")
            ) {
                Text("Selesai", fontWeight = FontWeight.Bold)
            }
        }
    )

    val targetUnit = renamingTarget
    if (targetUnit != null) {
        val affectedCount = products.count {
            it.unit.trim().equals(targetUnit.trim(), ignoreCase = true)
        }
        AlertDialog(
            onDismissRequest = { renamingTarget = null },
            title = { Text("Ganti Nama Satuan", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (affectedCount > 0) {
                            "Mengganti \"$targetUnit\" akan otomatis memperbarui satuan pada $affectedCount barang yang memakainya."
                        } else {
                            "Ubah sebutan satuan \"$targetUnit\" menjadi nama baru."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = renameInput,
                        onValueChange = {
                            renameInput = it.take(30)
                            renameError = null
                        },
                        label = { Text("Nama Satuan Baru *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("store_unit_rename_input")
                    )
                    renameError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = renameInput.trim()
                        if (clean.isEmpty()) {
                            renameError = "Nama satuan baru wajib diisi."
                        } else if (!clean.equals(targetUnit, ignoreCase = true) &&
                            units.any { it.equals(clean, ignoreCase = true) }
                        ) {
                            renameError = "Satuan '$clean' sudah ada di daftar."
                        } else {
                            onRenameUnit(targetUnit, clean)
                            renamingTarget = null
                        }
                    },
                    modifier = Modifier.testTag("store_unit_rename_confirm_btn")
                ) {
                    Text("Simpan", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingTarget = null }) { Text("Batal") }
            }
        )
    }
}

internal fun decodeProductPhoto(base64: String): Bitmap? {
    if (base64.isBlank()) return null
    return runCatching {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}

private const val MAX_PRODUCT_PHOTO_BASE64_CHARS = 65_000

private fun encodeCompressedProductPhoto(context: Context, uri: Uri): String? = runCatching {
    val input = context.contentResolver.openInputStream(uri) ?: return null
    val original = input.use { BitmapFactory.decodeStream(it) } ?: return null

    fun downscale(source: Bitmap, maxDim: Int): Bitmap {
        val scale = minOf(maxDim.toFloat() / source.width, maxDim.toFloat() / source.height, 1f)
        return if (scale < 1f) {
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).roundToInt().coerceAtLeast(1),
                (source.height * scale).roundToInt().coerceAtLeast(1),
                true
            )
        } else {
            source
        }
    }

    fun tryEncodeWithinLimit(bitmap: Bitmap, qualities: List<Int>): String? {
        val baos = ByteArrayOutputStream()
        for (quality in qualities) {
            baos.reset()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            if (encoded.length <= MAX_PRODUCT_PHOTO_BASE64_CHARS) {
                return encoded
            }
        }
        return null
    }

    val scaled256 = downscale(original, 256)
    val primaryResult = tryEncodeWithinLimit(scaled256, listOf(72, 60, 50, 40, 32))
    if (primaryResult != null) {
        if (scaled256 !== original) scaled256.recycle()
        original.recycle()
        return@runCatching primaryResult
    }

    val scaled160 = downscale(scaled256, 160)
    val fallbackResult = tryEncodeWithinLimit(scaled160, listOf(55, 42, 32))
    if (scaled160 !== scaled256 && scaled160 !== original) scaled160.recycle()
    if (scaled256 !== original) scaled256.recycle()
    original.recycle()
    fallbackResult
}.getOrNull()
