package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.BusinessProfile
import com.example.data.model.DeductionType
import com.example.data.model.WeighingTransaction
import com.example.domain.CommodityRules
import com.example.domain.Formatters
import com.example.ui.components.EditableComboBox
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.WhatsAppGreen
import com.example.util.ReceiptExporter
import com.example.util.VoiceAction
import com.example.util.VoiceInputController
import com.example.viewmodel.AppViewModel
import com.example.viewmodel.NotaUiState
import com.example.viewmodel.NotaViewModel
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotaTimbangScreen(
    appViewModel: AppViewModel,
    notaViewModel: NotaViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val state by notaViewModel.uiState.collectAsStateWithLifecycle()
    val savedSellers by appViewModel.savedSellers.collectAsStateWithLifecycle()
    val savedCommodities by appViewModel.savedCommodities.collectAsStateWithLifecycle()
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()

    var showDatePicker by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val voiceController = remember(context) {
        VoiceInputController(
            context = context,
            onListeningChanged = { listening -> notaViewModel.setVoiceListening(listening) },
            onPartialText = { partial -> notaViewModel.setVoiceStatus("Mendengar: \"$partial\"") },
            onAction = { action ->
                when (action) {
                    is VoiceAction.Numbers -> notaViewModel.applyVoiceNumbers(action.values)
                    VoiceAction.Undo -> notaViewModel.applyVoiceUndo()
                    is VoiceAction.Unrecognized -> notaViewModel.setVoiceStatus(
                        "Tidak dikenali: \"${action.rawText}\". Ucapkan angka atau 'hapus'."
                    )
                }
            },
            onError = { err -> notaViewModel.setVoiceStatus(err) }
        )
    }

    DisposableEffect(voiceController) {
        onDispose { voiceController.destroyRecognizer() }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceController.startListening()
        } else {
            notaViewModel.setVoiceStatus("Izin mikrofon ditolak. Aktifkan izin untuk menggunakan input suara.")
        }
    }

    fun triggerVoiceInput() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            voiceController.startListening()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Nota Timbang",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${state.filledCount} / ${NotaUiState.TOTAL_CELLS} kotak terisi",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("nota_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { triggerVoiceInput() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("voice_input_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (state.isListeningVoice) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (state.isListeningVoice) Icons.Filled.MicOff else Icons.Filled.Mic,
                                contentDescription = "Input Suara Timbangan",
                                tint = if (state.isListeningVoice) {
                                    MaterialTheme.colorScheme.onError
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = { showResetConfirm = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("reset_form_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = "Bersihkan Form",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            CollapsibleSummaryDock(
                state = state,
                onToggleExpanded = { notaViewModel.toggleSummaryExpanded() },
                onDeductionTypeChange = { notaViewModel.updateDeductionType(it) },
                onDeductionInputChange = { notaViewModel.updateDeductionInput(it) },
                onPriceInputChange = { notaViewModel.updatePricePerKgInput(it) },
                onSaveClick = {
                    notaViewModel.saveTransaction { tx ->
                        appViewModel.saveWeighingTransaction(tx)
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Voice dictation live feedback banner
                item {
                    AnimatedVisibility(visible = state.isListeningVoice || state.voiceStatusMessage != null) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (state.isListeningVoice) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    if (state.isListeningVoice) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                    },
                                    MaterialTheme.shapes.medium
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Mic,
                                        contentDescription = null,
                                        tint = if (state.isListeningVoice) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = state.voiceStatusMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (!state.isListeningVoice) {
                                    TextButton(onClick = { notaViewModel.setVoiceStatus(null) }) {
                                        Text("Tutup")
                                    }
                                }
                            }
                        }
                    }
                }

                // Inline error message banner
                if (state.errorMessage != null) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                // Header Form Card (Tanggal, Penjual, Barang)
                item {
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
                            // Date & Time Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "TANGGAL & WAKTU TRANSAKSI",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = Formatters.formatDateTime(state.transactionDateMillis),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showDatePicker = true },
                                    modifier = Modifier
                                        .height(44.dp)
                                        .testTag("change_date_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CalendarMonth,
                                        contentDescription = "Ubah Tanggal",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Ubah")
                                }
                            }

                            EditableComboBox(
                                label = "Nama Penjual / Pelanggan",
                                value = state.sellerName,
                                onValueChange = { notaViewModel.updateSellerName(it) },
                                suggestions = savedSellers,
                                placeholder = "Ketik atau pilih nama penjual...",
                                testTagPrefix = "seller_combobox"
                            )

                            EditableComboBox(
                                label = "Jenis Barang",
                                value = state.commodityName,
                                onValueChange = { notaViewModel.updateCommodityName(it) },
                                suggestions = savedCommodities,
                                placeholder = "Pilih atau ketik komoditas...",
                                testTagPrefix = "commodity_combobox",
                                supportingText = "Batas 1 karung: <= ${Formatters.formatWeightPlain(state.sackThresholdKg)} kg (lebih dari itu dihitung 2 karung)"
                            )
                        }
                    }
                }

                // Grid Header Instruction
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "GRID TIMBANGAN (VERTIKAL PER KOLOM)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Terbuka: 1–${state.visibleCellCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                // Weighing Blocks (5 Rows x 3 Columns = 15 cells per block, vertical fill per column)
                items(
                    count = state.visibleBlocks,
                    key = { blockIdx -> "weighing_block_$blockIdx" }
                ) { blockIdx ->
                    WeighingBlockCard(
                        blockIndex = blockIdx,
                        cells = state.cells,
                        onCellValueChange = { idx, text -> notaViewModel.updateCell(idx, text) }
                    )
                }

                // Expansion Controls
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!state.isAllExpanded) {
                            Button(
                                onClick = { notaViewModel.openMoreBlocks() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("open_45_more_button")
                            ) {
                                Text("Buka 45 Kotak Lagi", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        OutlinedButton(
                            onClick = { notaViewModel.toggleShowAllBlocks() },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("toggle_all_blocks_button")
                        ) {
                            Icon(
                                imageVector = if (state.isAllExpanded) Icons.Filled.UnfoldLess else Icons.Filled.UnfoldMore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (state.isAllExpanded) "Ciutkan (45)" else "Tampilkan Semua")
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    // Native Date Picker Dialog
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = state.transactionDateMillis
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedUtcMillis = datePickerState.selectedDateMillis
                        if (pickedUtcMillis != null) {
                            val currentCal = Calendar.getInstance().apply {
                                timeInMillis = state.transactionDateMillis
                            }
                            val pickedCal = Calendar.getInstance().apply {
                                timeInMillis = pickedUtcMillis
                            }
                            val merged = Calendar.getInstance().apply {
                                set(Calendar.YEAR, pickedCal.get(Calendar.YEAR))
                                set(Calendar.MONTH, pickedCal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, pickedCal.get(Calendar.DAY_OF_MONTH))
                                set(Calendar.HOUR_OF_DAY, currentCal.get(Calendar.HOUR_OF_DAY))
                                set(Calendar.MINUTE, currentCal.get(Calendar.MINUTE))
                                set(Calendar.SECOND, 0)
                            }
                            notaViewModel.updateDate(merged.timeInMillis)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Batal")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // Reset / Clear Confirmation Dialog
    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Bersihkan Form Nota?") },
            text = {
                Text("Seluruh angka timbangan, potongan, dan harga yang sedang diisi akan dihapus dari layar.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        notaViewModel.resetForm()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_reset_button")
                ) {
                    Text("Ya, Bersihkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }

    // Save Success + WhatsApp PNG / Text Share Dialog
    val savedTx = state.savedTransaction
    if (savedTx != null) {
        SaveSuccessDialog(
            transaction = savedTx,
            profile = businessProfile,
            onSharePng = {
                ReceiptExporter.shareReceiptPngToWhatsApp(context, savedTx, businessProfile)
            },
            onShareText = {
                ReceiptExporter.shareTextToWhatsApp(context, savedTx, businessProfile)
            },
            onFinishAndClear = {
                notaViewModel.dismissSavedDialog(resetAfter = true)
            },
            onKeepEditing = {
                notaViewModel.dismissSavedDialog(resetAfter = false)
            }
        )
    }
}

@Composable
private fun WeighingBlockCard(
    blockIndex: Int,
    cells: List<String>,
    onCellValueChange: (Int, String) -> Unit
) {
    val startBox = blockIndex * NotaUiState.CELLS_PER_BLOCK + 1
    val endBox = startBox + NotaUiState.CELLS_PER_BLOCK - 1

    // Column subtotals (each column has 5 vertical cells)
    val colSubtotals = (0 until NotaUiState.COLS_PER_BLOCK).map { col ->
        var sum = 0.0
        for (row in 0 until NotaUiState.ROWS_PER_BLOCK) {
            val cellIdx = blockIndex * NotaUiState.CELLS_PER_BLOCK + col * NotaUiState.ROWS_PER_BLOCK + row
            sum += CommodityRules.parseDecimalInput(cells[cellIdx])
        }
        sum
    }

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
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "BLOK ${blockIndex + 1} • KOTAK $startBox–$endBox",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val blockTotal = colSubtotals.sum()
                if (blockTotal > 0.0) {
                    Text(
                        text = Formatters.formatKg(blockTotal),
                        style = TabularNumericStyle.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            // 5 Rows x 3 Columns with vertical fill order per column
            for (row in 0 until NotaUiState.ROWS_PER_BLOCK) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (col in 0 until NotaUiState.COLS_PER_BLOCK) {
                        val cellIndex =
                            blockIndex * NotaUiState.CELLS_PER_BLOCK +
                                col * NotaUiState.ROWS_PER_BLOCK +
                                row
                        WeighingCellInput(
                            boxNumber = cellIndex + 1,
                            value = cells[cellIndex],
                            onValueChange = { onCellValueChange(cellIndex, it) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(top = 2.dp)
            )

            // Column Subtotal Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                colSubtotals.forEachIndexed { colIdx, subtotal ->
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = "Sub K${colIdx + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.formatWeightPlain(subtotal),
                                style = TabularNumericStyle.copy(fontSize = 13.sp),
                                color = if (subtotal > 0.0) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeighingCellInput(
    boxNumber: Int,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isFilled = value.isNotEmpty()
    val borderColor = if (isFilled) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val bgColor = if (isFilled) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Box(
        modifier = modifier
            .height(48.dp)
            .clip(MaterialTheme.shapes.small)
            .background(bgColor)
            .border(1.dp, borderColor, MaterialTheme.shapes.small)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = "$boxNumber",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
            modifier = Modifier.align(Alignment.TopStart)
        )

        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TabularNumericStyle.copy(
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomEnd)
                .padding(top = 12.dp)
                .testTag("weight_cell_$boxNumber"),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = "0",
                            style = TabularNumericStyle.copy(
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            )
                        )
                    }
                    innerTextField()
                }
            }
        )
    }
}

@Composable
private fun CollapsibleSummaryDock(
    state: NotaUiState,
    onToggleExpanded: () -> Unit,
    onDeductionTypeChange: (DeductionType) -> Unit,
    onDeductionInputChange: (String) -> Unit,
    onPriceInputChange: (String) -> Unit,
    onSaveClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Always-visible collapsible header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable(onClick = onToggleExpanded)
                    .padding(vertical = 4.dp)
                    .testTag("toggle_summary_panel"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "NETTO / KARUNG",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${Formatters.formatKg(state.netWeightKg)} • ${state.sackCount} krg",
                            style = TabularNumericStyle.copy(fontSize = 14.sp),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Column {
                        Text(
                            text = "TOTAL HARGA",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = Formatters.formatRupiah(state.totalPrice),
                            style = TabularNumericStyle.copy(fontSize = 16.sp),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Icon(
                    imageVector = if (state.summaryExpanded) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                    contentDescription = if (state.summaryExpanded) "Ciutkan Ringkasan" else "Perluas Ringkasan",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = state.summaryExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Metric strip: Bruto, Karung, Potongan Kg, Netto
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SummaryChipMetric(
                            label = "Bruto",
                            value = Formatters.formatKg(state.grossWeightKg),
                            accent = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryChipMetric(
                            label = "Karung",
                            value = "${state.sackCount} krg",
                            accent = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(0.8f)
                        )
                        SummaryChipMetric(
                            label = "Potongan",
                            value = Formatters.formatKg(state.deductionKg),
                            accent = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Potongan (% / Kg) Radio + Input
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onDeductionTypeChange(DeductionType.PERCENT) }
                                .padding(end = 6.dp)
                                .testTag("deduction_percent_radio")
                        ) {
                            RadioButton(
                                selected = state.deductionType == DeductionType.PERCENT,
                                onClick = { onDeductionTypeChange(DeductionType.PERCENT) }
                            )
                            Text("%", style = MaterialTheme.typography.labelLarge)
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onDeductionTypeChange(DeductionType.KG) }
                                .padding(end = 6.dp)
                                .testTag("deduction_kg_radio")
                        ) {
                            RadioButton(
                                selected = state.deductionType == DeductionType.KG,
                                onClick = { onDeductionTypeChange(DeductionType.KG) }
                            )
                            Text("Kg", style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedTextField(
                            value = state.deductionInput,
                            onValueChange = onDeductionInputChange,
                            label = {
                                Text(if (state.deductionType == DeductionType.PERCENT) "Potongan (%)" else "Potongan (Kg)")
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = TabularNumericStyle.copy(fontSize = 14.sp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("deduction_value_input")
                        )
                    }

                    // Harga / Kg Input
                    OutlinedTextField(
                        value = state.pricePerKgInput,
                        onValueChange = onPriceInputChange,
                        label = { Text("Harga / Kilo (Rp)") },
                        prefix = { Text("Rp ") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = TabularNumericStyle.copy(fontSize = 15.sp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("price_per_kg_input")
                    )
                }
            }

            // Primary Save Button
            Button(
                onClick = onSaveClick,
                enabled = !state.isSaving,
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_transaction_button")
            ) {
                if (state.isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Menyimpan...")
                } else {
                    Icon(
                        imageVector = Icons.Filled.Save,
                        contentDescription = "Simpan Transaksi",
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Simpan Transaksi", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SummaryChipMetric(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = TabularNumericStyle.copy(fontSize = 13.sp),
                color = accent,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SaveSuccessDialog(
    transaction: WeighingTransaction,
    profile: BusinessProfile,
    onSharePng: () -> Unit,
    onShareText: () -> Unit,
    onFinishAndClear: () -> Unit,
    onKeepEditing: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        icon = {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Tersimpan",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        },
        title = {
            Text(
                text = "Transaksi Tersimpan!",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = profile.businessName.ifBlank { "Nota Timbang" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "${transaction.sellerName} • ${transaction.commodityName}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Bruto ${Formatters.formatKg(transaction.grossWeightKg)} | Netto ${Formatters.formatKg(transaction.netWeightKg)} | ${transaction.sackCount} karung",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = Formatters.formatRupiah(transaction.totalPrice),
                            style = TabularNumericStyle.copy(fontSize = 18.sp),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Button(
                    onClick = onSharePng,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WhatsAppGreen,
                        contentColor = Color(0xFF042612)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("share_png_whatsapp_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Image,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Bagikan Gambar Nota ke WhatsApp", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onShareText,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("share_text_whatsapp_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Kirim Ringkasan Teks ke WhatsApp")
                }

                Button(
                    onClick = onFinishAndClear,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("finish_and_clear_button")
                ) {
                    Text("Selesai & Bersihkan Form", fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {},
        dismissButton = {}
    )
}
