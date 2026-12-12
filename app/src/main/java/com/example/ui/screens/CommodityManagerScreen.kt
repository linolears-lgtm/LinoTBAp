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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.input.ImeAction
import com.example.data.model.CommodityConfig
import com.example.domain.CommodityRules
import com.example.domain.Formatters
import com.example.ui.components.KeyboardAwareFormDialog
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.components.scaffoldImeContentPadding
import com.example.ui.components.screenScaffoldInsets
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.viewmodel.AppViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommodityManagerScreen(
    appViewModel: AppViewModel,
    onNavigateBack: () -> Unit,
    embedded: Boolean = false
) {
    val adaptive = LocalAdaptiveLayout.current
    val commodities by appViewModel.commodityConfigs.collectAsStateWithLifecycle()
    val statusBanner by appViewModel.statusBanner.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var editingItem by remember { mutableStateOf<CommodityConfig?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<CommodityConfig?>(null) }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        appViewModel.clearStatusBanner()
    }

    Scaffold(
        contentWindowInsets = if (embedded) WindowInsets(0, 0, 0, 0) else screenScaffoldInsets(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (!embedded) {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "Kelola Jenis Barang",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "${commodities.size} komoditas aktif",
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
                                    .testTag("commodity_manager_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Kembali"
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Tambah Barang"
                    )
                },
                text = { Text("Tambah Barang", fontWeight = FontWeight.Bold) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_commodity_fab")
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
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "commodity_info_header") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                MaterialTheme.shapes.medium
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Inventory2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Atur batas berat prediksi per karung dan potongan karung otomatis (opsional). Jika potongan karung dikosongkan, berat tidak akan dipotong otomatis.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (adaptive.useTwoColumnCards) {
                    items(
                        items = commodities.chunked(2),
                        key = { pair -> pair.joinToString("_") { it.id.ifBlank { it.name } } }
                    ) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            pair.forEach { item ->
                                Box(modifier = Modifier.weight(1f)) {
                                    CommodityConfigCard(
                                        config = item,
                                        canDelete = commodities.size > 1,
                                        onEdit = { editingItem = item },
                                        onDelete = { deleteCandidate = item }
                                    )
                                }
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    items(
                        items = commodities,
                        key = { it.id.ifBlank { it.name } }
                    ) { item ->
                        CommodityConfigCard(
                            config = item,
                            canDelete = commodities.size > 1,
                            onEdit = { editingItem = item },
                            onDelete = { deleteCandidate = item }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        CommodityEditDialog(
            initial = null,
            onDismiss = { showAddDialog = false },
            onSave = { newConfig ->
                appViewModel.saveCommodityConfig(newConfig) {
                    showAddDialog = false
                }
            }
        )
    }

    val currentEdit = editingItem
    if (currentEdit != null) {
        CommodityEditDialog(
            initial = currentEdit,
            onDismiss = { editingItem = null },
            onSave = { updated ->
                appViewModel.saveCommodityConfig(updated) {
                    editingItem = null
                }
            }
        )
    }

    val toDelete = deleteCandidate
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Hapus Jenis Barang?") },
            text = {
                Text("Jenis barang \"${toDelete.name}\" akan dihapus dari daftar pilihan. Transaksi lama tetap aman dan tidak berubah.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        appViewModel.deleteCommodityConfig(toDelete)
                        deleteCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_commodity_button")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun CommodityConfigCard(
    config: CommodityConfig,
    canDelete: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant,
                MaterialTheme.shapes.medium
            )
            .testTag("commodity_card_${config.name}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = config.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Batas 1 karung: <= ${Formatters.formatWeightPlain(config.sackThresholdKg)} kg (> batas = 2 karung)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (config.autoSackTareKg > 0.0) {
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                    ) {
                        Text(
                            text = "Potongan karung otomatis: ${Formatters.formatWeightPlain(config.autoSackTareKg)} kg / karung",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                } else {
                    Text(
                        text = "Potongan karung otomatis: Tidak aktif (kosong)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("edit_commodity_${config.name}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Ubah ${config.name}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                if (canDelete) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("delete_commodity_${config.name}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus ${config.name}",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommodityEditDialog(
    initial: CommodityConfig?,
    onDismiss: () -> Unit,
    onSave: (CommodityConfig) -> Unit
) {
    var nameInput by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var thresholdInput by remember(initial) {
        mutableStateOf(
            if (initial != null) Formatters.formatInputDecimal(initial.sackThresholdKg)
            else "80"
        )
    }
    var tareInput by remember(initial) {
        mutableStateOf(
            if (initial != null && initial.autoSackTareKg > 0.0) {
                initial.autoSackTareKg.toString()
            } else {
                ""
            }
        )
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    KeyboardAwareFormDialog(
        onDismissRequest = onDismiss,
        title = if (initial == null) "Tambah Jenis Barang" else "Ubah Jenis Barang",
        actions = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
            Button(
                onClick = {
                    val cleanName = nameInput.trim()
                    val threshold = CommodityRules.parseDecimalInput(thresholdInput)
                    val tare = CommodityRules.parseDecimalInput(tareInput)
                    when {
                        cleanName.isEmpty() -> {
                            validationError = "Nama barang wajib diisi."
                        }
                        threshold <= 0.0 || threshold > 10000.0 -> {
                            validationError = "Batas berat per karung harus lebih dari 0 dan maksimal 10.000 kg."
                        }
                        tare < 0.0 || tare > 50.0 -> {
                            validationError = "Potongan karung otomatis harus antara 0 sampai 50 kg."
                        }
                        else -> {
                            onSave(
                                (initial ?: CommodityConfig()).copy(
                                    name = cleanName,
                                    sackThresholdKg = threshold,
                                    autoSackTareKg = tare
                                )
                            )
                        }
                    }
                },
                modifier = Modifier.testTag("save_commodity_button")
            ) {
                Text("Simpan", fontWeight = FontWeight.Bold)
            }
        }
    ) {
        OutlinedTextField(
            value = nameInput,
            onValueChange = {
                nameInput = it.take(80)
                validationError = null
            },
            label = { Text("Nama Barang") },
            placeholder = { Text("Contoh: Cengkeh, Kopra, Pala") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("commodity_name_input")
        )

        OutlinedTextField(
            value = thresholdInput,
            onValueChange = {
                thresholdInput = CommodityRules.sanitizeDecimalString(it)
                validationError = null
            },
            label = { Text("Batas Berat 1 Karung (Kg)") },
            supportingText = { Text("Berat > batas ini otomatis dihitung 2 karung") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next
            ),
            textStyle = TabularNumericStyle.copy(fontSize = 15.sp),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("commodity_threshold_input")
        )

        OutlinedTextField(
            value = tareInput,
            onValueChange = {
                tareInput = CommodityRules.sanitizeDecimalString(it)
                validationError = null
            },
            label = { Text("Potongan Karung Otomatis (Kg/krg)") },
            placeholder = { Text("Opsional, misal 0.2 (kosongkan jika tidak perlu)") },
            supportingText = {
                Text("Jika diisi, otomatis memotong bruto per karung sebelum potongan % / kg")
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done
            ),
            textStyle = TabularNumericStyle.copy(fontSize = 15.sp),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("commodity_tare_input")
        )

        if (validationError != null) {
            Text(
                text = validationError.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
