package com.example.ui.screens.receiptdesign

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.WebAsset
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ReceiptCanvasElement
import com.example.data.model.ReceiptDesignConfig
import com.example.data.model.ReceiptDesignPreset
import com.example.data.model.ReceiptElementAlign
import com.example.data.model.ReceiptElementType
import com.example.data.model.ReceiptSectionZone
import com.example.data.model.ReceiptThemeMode
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.util.ReceiptImageHelper
import com.example.util.ReceiptSampleMode
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.launch
import java.util.UUID

private enum class InspectorTab(val label: String, val icon: ImageVector) {
    ELEMENTS("Elemen", Icons.Filled.Layers),
    HEADER("Header", Icons.Filled.WebAsset),
    COLORS("Warna", Icons.Filled.ColorLens),
    FOOTER("Footer", Icons.Filled.ViewAgenda)
}

private enum class SaveActivationTarget(val label: String) {
    HASIL_BUMI("Hasil Bumi"),
    STORE("Mode Toko"),
    BOTH("Keduanya")
}

/**
 * Unified Settings Tab: Receipt Design Studio for both Mode Hasil Bumi & Mode Toko.
 * Features explicit 3-zone (HEADER / MIDDLE Auto-Expand / FOOTER Auto-Push) free-form X/Y
 * placement, independent ready-to-use defaults per mode, and multi-preset Cloud Firestore sync.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptDesignStudioTab(
    appViewModel: AppViewModel
) {
    val adaptive = LocalAdaptiveLayout.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()
    val allPresets by appViewModel.allReceiptPresets.collectAsStateWithLifecycle()
    val activeHasilBumiPreset by appViewModel.activeReceiptPreset.collectAsStateWithLifecycle()
    val activeHasilBumiId by appViewModel.activeReceiptTemplateId.collectAsStateWithLifecycle()
    val activeStorePreset by appViewModel.activeStoreReceiptPreset.collectAsStateWithLifecycle()
    val activeStoreId by appViewModel.activeStoreReceiptTemplateId.collectAsStateWithLifecycle()
    val isOnline by appViewModel.isOnline.collectAsStateWithLifecycle()

    var editingPreset by remember { mutableStateOf(activeHasilBumiPreset) }
    var hasUnsavedChanges by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var isEncodingImage by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    var selectedElementId by remember { mutableStateOf<String?>("party_name") }
    var sampleMode by remember { mutableStateOf(ReceiptSampleMode.TIMBANG) }
    var manyItemsSimulation by rememberSaveable { mutableStateOf(false) }
    var snapToGrid by remember { mutableStateOf(true) }
    var inspectorTabIndex by rememberSaveable { mutableIntStateOf(0) }

    val undoStack = remember { mutableStateListOf<ReceiptDesignPreset>() }

    var showSaveAsDialog by remember { mutableStateOf(false) }
    var saveAsNameInput by remember { mutableStateOf("") }
    var saveAsTarget by remember { mutableStateOf(SaveActivationTarget.BOTH) }
    var presetPendingDelete by remember { mutableStateOf<ReceiptDesignPreset?>(null) }

    // Keep editor synced when first loaded and no local edits exist
    LaunchedEffect(activeHasilBumiPreset.id, activeHasilBumiPreset.cloudSaved) {
        if (!hasUnsavedChanges && editingPreset.id == activeHasilBumiPreset.id) {
            editingPreset = activeHasilBumiPreset
        }
    }

    fun pushUndoSnapshot() {
        undoStack.add(editingPreset)
        if (undoStack.size > 25) undoStack.removeAt(0)
    }

    fun updateEditing(recordUndo: Boolean = true, transform: (ReceiptDesignPreset) -> ReceiptDesignPreset) {
        if (recordUndo) pushUndoSnapshot()
        editingPreset = transform(editingPreset)
        hasUnsavedChanges = true
        feedbackMessage = null
    }

    // Zero-permission Android Photo Picker launchers (Google Play compliant)
    val pickHeaderLogoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isEncodingImage = true
                ReceiptImageHelper.encodeUriToBase64(context, uri)
                    .onSuccess { b64 ->
                        updateEditing { prev ->
                            val updatedEls = prev.config.elements.map { el ->
                                if (el.type == ReceiptElementType.HEADER_LOGO) el.copy(visible = true) else el
                            }
                            prev.copy(
                                headerLogoBase64 = b64,
                                config = prev.config.copy(elements = updatedEls)
                            )
                        }
                        selectedElementId = "header_logo"
                        feedbackMessage = "Logo Header berhasil dimuat. Ketuk Simpan / Terapkan untuk sinkron Cloud."
                    }
                    .onFailure { err ->
                        feedbackMessage = "Gagal memuat logo: ${err.localizedMessage ?: "Format tidak didukung"}"
                    }
                isEncodingImage = false
            }
        }
    }

    val pickFooterImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isEncodingImage = true
                ReceiptImageHelper.encodeUriToBase64(context, uri)
                    .onSuccess { b64 ->
                        updateEditing { prev ->
                            val updatedEls = prev.config.elements.map { el ->
                                if (el.type == ReceiptElementType.FOOTER_IMAGE) el.copy(visible = true) else el
                            }
                            prev.copy(
                                footerImageBase64 = b64,
                                config = prev.config.copy(elements = updatedEls)
                            )
                        }
                        selectedElementId = "footer_image"
                        feedbackMessage = "Gambar/Stempel Footer berhasil dimuat. Ketuk Simpan / Terapkan untuk sinkron Cloud."
                    }
                    .onFailure { err ->
                        feedbackMessage = "Gagal memuat gambar footer: ${err.localizedMessage ?: "Format tidak didukung"}"
                    }
                isEncodingImage = false
            }
        }
    }

    fun saveAndOrActivate(forHasilBumi: Boolean, forStore: Boolean) {
        val targetDesc = when {
            forHasilBumi && forStore -> "Mode Hasil Bumi & Mode Toko"
            forStore -> "Mode Toko"
            forHasilBumi -> "Mode Hasil Bumi"
            else -> "Cloud"
        }

        if (!hasUnsavedChanges && (forHasilBumi || forStore)) {
            appViewModel.activateReceiptPreset(
                preset = editingPreset,
                forHasilBumi = forHasilBumi,
                forStore = forStore
            )
            feedbackMessage = "Preset \"${editingPreset.name}\" aktif untuk $targetDesc di semua perangkat."
            return
        }

        isSaving = true
        val presetToSave = if (!editingPreset.cloudSaved && editingPreset.id.startsWith("builtin_")) {
            editingPreset.copy(
                id = "",
                builtInKey = editingPreset.builtInKey,
                sortOrder = allPresets.size
            )
        } else {
            editingPreset
        }
        appViewModel.saveReceiptPreset(
            preset = presetToSave,
            activateForHasilBumi = forHasilBumi,
            activateForStore = forStore,
            onComplete = { savedId ->
                editingPreset = editingPreset.copy(id = savedId, cloudSaved = true)
                hasUnsavedChanges = false
                isSaving = false
                feedbackMessage = if (forHasilBumi || forStore) {
                    "Tersimpan & aktif untuk $targetDesc di semua perangkat."
                } else {
                    "Perubahan preset berhasil disimpan ke Cloud."
                }
            },
            onError = { err ->
                isSaving = false
                feedbackMessage = err
            }
        )
    }

    val canvasSection: @Composable (Modifier) -> Unit = { mod ->
        ReceiptCanvasStage(
            preset = editingPreset,
            businessProfile = businessProfile,
            sampleMode = sampleMode,
            manyItemsSimulation = manyItemsSimulation,
            selectedElementId = selectedElementId,
            snapToGrid = snapToGrid,
            canUndo = undoStack.isNotEmpty(),
            onSampleModeChange = { sampleMode = it },
            onToggleManyItems = { manyItemsSimulation = !manyItemsSimulation },
            onSelectElement = { selectedElementId = it },
            onDragStartSnapshot = { pushUndoSnapshot() },
            onMoveElement = { elementId, newZone, newX, newY ->
                updateEditing(
                    recordUndo = false,
                    transform = { prev ->
                        prev.copy(
                            config = prev.config.copy(
                                elements = prev.config.elements.map { el ->
                                    if (el.id == elementId) {
                                        el.copy(zone = newZone, xPercent = newX, yUnits = newY)
                                    } else {
                                        el
                                    }
                                }
                            )
                        )
                    }
                )
            },
            onToggleSnap = { snapToGrid = !snapToGrid },
            onUndo = {
                if (undoStack.isNotEmpty()) {
                    editingPreset = undoStack.removeAt(undoStack.lastIndex)
                    hasUnsavedChanges = true
                }
            },
            onAutoTidy = {
                updateEditing { prev ->
                    prev.copy(
                        config = prev.config.copy(
                            elements = ReceiptDesignConfig.autoTidyElements(
                                prev.config.elements,
                                prev.config.headerHeightUnits
                            )
                        )
                    )
                }
            },
            modifier = mod
        )
    }

    val inspectorSection: @Composable (Modifier) -> Unit = { mod ->
        Column(
            modifier = mod,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Dual-Mode Preset Selector & Cloud Sync Card
            PresetManagerCard(
                allPresets = allPresets,
                activeHasilBumiPreset = activeHasilBumiPreset,
                activeHasilBumiId = activeHasilBumiId,
                activeStorePreset = activeStorePreset,
                activeStoreId = activeStoreId,
                editingPreset = editingPreset,
                hasUnsavedChanges = hasUnsavedChanges,
                isSaving = isSaving || isEncodingImage,
                isOnline = isOnline,
                feedbackMessage = feedbackMessage,
                onSelectPreset = { picked ->
                    editingPreset = picked
                    hasUnsavedChanges = false
                    undoStack.clear()
                    feedbackMessage = null
                },
                onQuickInspectMode = { mode ->
                    val target = if (mode == ReceiptThemeMode.STORE) activeStorePreset else activeHasilBumiPreset
                    editingPreset = target
                    hasUnsavedChanges = false
                    undoStack.clear()
                    sampleMode = if (mode == ReceiptThemeMode.STORE) {
                        if (sampleMode.themeMode == ReceiptThemeMode.STORE) sampleMode else ReceiptSampleMode.TOKO_INVOICE
                    } else {
                        if (sampleMode.themeMode == ReceiptThemeMode.HASIL_BUMI) sampleMode else ReceiptSampleMode.TIMBANG
                    }
                    feedbackMessage = "Mengedit tema aktif ${mode.shortLabel}: ${target.name}"
                },
                onSaveOnly = {
                    val keepHB = matchesPresetId(editingPreset, activeHasilBumiId)
                    val keepStore = matchesPresetId(editingPreset, activeStoreId)
                    saveAndOrActivate(
                        forHasilBumi = keepHB,
                        forStore = keepStore
                    )
                },
                onActivateForHasilBumi = { saveAndOrActivate(forHasilBumi = true, forStore = false) },
                onActivateForStore = { saveAndOrActivate(forHasilBumi = false, forStore = true) },
                onActivateForBoth = { saveAndOrActivate(forHasilBumi = true, forStore = true) },
                onOpenSaveAsNew = {
                    saveAsNameInput = "${editingPreset.name} (Salinan)".take(60)
                    saveAsTarget = if (sampleMode.themeMode == ReceiptThemeMode.STORE) {
                        SaveActivationTarget.STORE
                    } else {
                        SaveActivationTarget.HASIL_BUMI
                    }
                    showSaveAsDialog = true
                },
                onRequestDelete = { target ->
                    if (target.cloudSaved && !target.id.startsWith("builtin_")) {
                        presetPendingDelete = target
                    }
                }
            )

            // 4-Tab Property Inspector
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SecondaryTabRow(
                        selectedTabIndex = inspectorTabIndex,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        InspectorTab.entries.forEachIndexed { idx, tab ->
                            Tab(
                                selected = inspectorTabIndex == idx,
                                onClick = { inspectorTabIndex = idx },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("receipt_inspector_tab_${tab.name.lowercase()}"),
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(tab.icon, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Text(tab.label, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            )
                        }
                    }

                    Box(modifier = Modifier.padding(12.dp)) {
                        when (InspectorTab.entries.getOrElse(inspectorTabIndex) { InspectorTab.ELEMENTS }) {
                            InspectorTab.ELEMENTS -> ElementsInspectorPanel(
                                config = editingPreset.config,
                                selectedElementId = selectedElementId,
                                onSelectElement = { selectedElementId = it },
                                onUpdateElement = { updated ->
                                    updateEditing { prev ->
                                        prev.copy(
                                            config = prev.config.copy(
                                                elements = prev.config.elements.map { if (it.id == updated.id) updated else it }
                                            )
                                        )
                                    }
                                },
                                onAddCustomText = {
                                    if (editingPreset.config.elements.size >= 22) {
                                        feedbackMessage = "Maksimal 22 elemen per kanvas nota."
                                    } else {
                                        val newId = "custom_${UUID.randomUUID().toString().take(6)}"
                                        val newEl = ReceiptCanvasElement(
                                            id = newId,
                                            type = ReceiptElementType.CUSTOM_TEXT,
                                            zone = ReceiptSectionZone.MIDDLE,
                                            xPercent = 0.08f,
                                            yUnits = 24f,
                                            widthPercent = 0.84f,
                                            alignment = ReceiptElementAlign.CENTER,
                                            bold = true,
                                            customLabel = "Info Tambahan / Rekening",
                                            zOrder = 15
                                        )
                                        updateEditing { prev ->
                                            prev.copy(config = prev.config.copy(elements = prev.config.elements + newEl))
                                        }
                                        selectedElementId = newId
                                    }
                                },
                                onDeleteCustomElement = { delId ->
                                    updateEditing { prev ->
                                        prev.copy(
                                            config = prev.config.copy(
                                                elements = prev.config.elements.filterNot { it.id == delId }
                                            )
                                        )
                                    }
                                    selectedElementId = editingPreset.config.elements.firstOrNull()?.id
                                }
                            )

                            InspectorTab.HEADER -> HeaderInspectorPanel(
                                preset = editingPreset,
                                onUpdateConfig = { newCfg -> updateEditing { it.copy(config = newCfg) } },
                                onPickHeaderLogo = {
                                    pickHeaderLogoLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onClearHeaderLogo = {
                                    updateEditing { it.copy(headerLogoBase64 = "") }
                                }
                            )

                            InspectorTab.COLORS -> ColorsInspectorPanel(
                                config = editingPreset.config,
                                onUpdateConfig = { newCfg -> updateEditing { it.copy(config = newCfg) } }
                            )

                            InspectorTab.FOOTER -> FooterInspectorPanel(
                                preset = editingPreset,
                                onUpdateConfig = { newCfg -> updateEditing { it.copy(config = newCfg) } },
                                onPickFooterImage = {
                                    pickFooterImageLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onClearFooterImage = {
                                    updateEditing { it.copy(footerImageBase64 = "") }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Responsive Layout: Split Studio on Tablets / Landscape, Vertical Flow on Phones
    if (adaptive.isNavigationRailVisible) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(0.50f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
            ) {
                canvasSection(Modifier.fillMaxWidth())
                Spacer(Modifier.height(24.dp))
            }
            Column(
                modifier = Modifier
                    .weight(0.50f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
            ) {
                inspectorSection(Modifier.fillMaxWidth())
                Spacer(Modifier.height(24.dp))
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            canvasSection(Modifier.fillMaxWidth())
            inspectorSection(Modifier.fillMaxWidth())
            Spacer(Modifier.height(32.dp))
        }
    }

    // Save As New Preset Dialog with Target Mode Selection
    if (showSaveAsDialog) {
        AlertDialog(
            onDismissRequest = { showSaveAsDialog = false },
            title = { Text("Simpan Sebagai Preset Baru") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Preset baru akan tersinkronisasi otomatis ke Cloud untuk semua perangkat & staf.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = saveAsNameInput,
                        onValueChange = { saveAsNameInput = it.take(60) },
                        label = { Text("Nama Preset Tema") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("receipt_save_as_name_input")
                    )
                    Text(
                        text = "Langsung aktifkan untuk:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SaveActivationTarget.entries.forEach { target ->
                            FilterChip(
                                selected = saveAsTarget == target,
                                onClick = { saveAsTarget = target },
                                label = { Text(target.label, fontSize = 11.5.sp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanName = saveAsNameInput.trim().ifBlank { "Tema Nota Kustom" }
                        showSaveAsDialog = false
                        isSaving = true
                        val copyPreset = editingPreset.copy(
                            id = "",
                            name = cleanName,
                            builtInKey = "",
                            cloudSaved = false,
                            createdAt = null,
                            sortOrder = allPresets.size
                        )
                        val actHB = saveAsTarget == SaveActivationTarget.HASIL_BUMI || saveAsTarget == SaveActivationTarget.BOTH
                        val actStore = saveAsTarget == SaveActivationTarget.STORE || saveAsTarget == SaveActivationTarget.BOTH
                        appViewModel.saveReceiptPreset(
                            preset = copyPreset,
                            activateForHasilBumi = actHB,
                            activateForStore = actStore,
                            onComplete = { savedId ->
                                editingPreset = copyPreset.copy(id = savedId, cloudSaved = true)
                                hasUnsavedChanges = false
                                isSaving = false
                                feedbackMessage = "Preset \"$cleanName\" disimpan & aktif untuk ${saveAsTarget.label}."
                            },
                            onError = { err ->
                                isSaving = false
                                feedbackMessage = err
                            }
                        )
                    },
                    modifier = Modifier.testTag("receipt_confirm_save_as_button")
                ) {
                    Text("Simpan & Aktifkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveAsDialog = false }) { Text("Batal") }
            }
        )
    }

    // Delete Custom Preset Confirmation
    presetPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { presetPendingDelete = null },
            title = { Text("Hapus Preset Nota?") },
            text = { Text("Preset \"${target.name}\" akan dihapus dari Cloud dan tidak bisa dikembalikan.") },
            confirmButton = {
                Button(
                    onClick = {
                        presetPendingDelete = null
                        appViewModel.deleteReceiptPreset(target.id) {
                            editingPreset = activeHasilBumiPreset
                            hasUnsavedChanges = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { presetPendingDelete = null }) { Text("Batal") }
            }
        )
    }
}

private fun matchesPresetId(preset: ReceiptDesignPreset, activeId: String): Boolean =
    activeId.isNotBlank() && (preset.id == activeId || (preset.builtInKey.isNotBlank() && preset.builtInKey == activeId))

@Composable
private fun PresetManagerCard(
    allPresets: List<ReceiptDesignPreset>,
    activeHasilBumiPreset: ReceiptDesignPreset,
    activeHasilBumiId: String,
    activeStorePreset: ReceiptDesignPreset,
    activeStoreId: String,
    editingPreset: ReceiptDesignPreset,
    hasUnsavedChanges: Boolean,
    isSaving: Boolean,
    isOnline: Boolean,
    feedbackMessage: String?,
    onSelectPreset: (ReceiptDesignPreset) -> Unit,
    onQuickInspectMode: (ReceiptThemeMode) -> Unit,
    onSaveOnly: () -> Unit,
    onActivateForHasilBumi: () -> Unit,
    onActivateForStore: () -> Unit,
    onActivateForBoth: () -> Unit,
    onOpenSaveAsNew: () -> Unit,
    onRequestDelete: (ReceiptDesignPreset) -> Unit
) {
    val isEditingActiveHB = matchesPresetId(editingPreset, activeHasilBumiId)
    val isEditingActiveStore = matchesPresetId(editingPreset, activeStoreId)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        imageVector = Icons.Filled.CloudDone,
                        contentDescription = null,
                        tint = if (isOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Studio Tema Nota (Siap Pakai)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = if (isOnline) "Sinkron Cloud Aktif" else "Offline (Cache Lokal)",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                )
            }

            // Active Preset Status Summary for Mode Hasil Bumi & Mode Toko (Ready-to-use defaults!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ActiveModeSlotPill(
                    icon = Icons.Filled.Agriculture,
                    modeLabel = "Aktif Hasil Bumi",
                    presetName = activeHasilBumiPreset.name,
                    isBeingEdited = isEditingActiveHB,
                    onClick = { onQuickInspectMode(ReceiptThemeMode.HASIL_BUMI) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("receipt_active_slot_hasil_bumi")
                )
                ActiveModeSlotPill(
                    icon = Icons.Filled.Storefront,
                    modeLabel = "Aktif Mode Toko",
                    presetName = activeStorePreset.name,
                    isBeingEdited = isEditingActiveStore,
                    onClick = { onQuickInspectMode(ReceiptThemeMode.STORE) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("receipt_active_slot_store")
                )
            }

            // Horizontal Preset Chips (Built-in + Cloud Custom Presets)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                allPresets.forEach { preset ->
                    val isSelected = preset.id == editingPreset.id
                    val isHB = matchesPresetId(preset, activeHasilBumiId)
                    val isStore = matchesPresetId(preset, activeStoreId)
                    val activeTag = when {
                        isHB && isStore -> " • HB+Toko"
                        isHB -> " • HB"
                        isStore -> " • Toko"
                        else -> ""
                    }
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectPreset(preset) },
                        leadingIcon = if (isHB || isStore) {
                            {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = "Aktif",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        label = {
                            Text(
                                text = "${preset.name}$activeTag",
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("receipt_preset_chip_${preset.id}")
                    )
                }
            }

            // Dual-Mode Activation Row ("Terapkan Preset Ini Ke:")
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (hasUnsavedChanges) {
                        "Simpan & terapkan \"${editingPreset.name}\" ke:"
                    } else {
                        "Terapkan \"${editingPreset.name}\" ke mode:"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ModeApplyButton(
                        label = if (isEditingActiveHB && !hasUnsavedChanges) "Hasil Bumi ✓" else "Hasil Bumi",
                        isPrimary = isEditingActiveHB && !hasUnsavedChanges,
                        enabled = !isSaving,
                        onClick = onActivateForHasilBumi,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("receipt_activate_hasil_bumi_button")
                    )
                    ModeApplyButton(
                        label = if (isEditingActiveStore && !hasUnsavedChanges) "Mode Toko ✓" else "Mode Toko",
                        isPrimary = isEditingActiveStore && !hasUnsavedChanges,
                        enabled = !isSaving,
                        onClick = onActivateForStore,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("receipt_activate_store_button")
                    )
                    ModeApplyButton(
                        label = if (isEditingActiveHB && isEditingActiveStore && !hasUnsavedChanges) "Keduanya ✓" else "Keduanya",
                        isPrimary = isEditingActiveHB && isEditingActiveStore && !hasUnsavedChanges,
                        enabled = !isSaving,
                        onClick = onActivateForBoth,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("receipt_activate_both_button")
                    )
                }
            }

            // Save / Duplicate / Delete Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (hasUnsavedChanges) {
                    Button(
                        onClick = onSaveOnly,
                        enabled = !isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("receipt_save_activate_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Save,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isSaving) "Menyimpan..." else "Simpan Perubahan",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenSaveAsNew,
                    enabled = !isSaving,
                    modifier = Modifier
                        .let { if (!hasUnsavedChanges) it.weight(1f) else it }
                        .heightIn(min = 48.dp)
                        .testTag("receipt_save_as_new_button")
                ) {
                    Icon(
                        imageVector = if (hasUnsavedChanges) Icons.Filled.Add else Icons.Filled.ContentCopy,
                        contentDescription = "Simpan sebagai preset baru",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Simpan Preset Baru", fontSize = 12.sp)
                }

                if (editingPreset.cloudSaved && !editingPreset.id.startsWith("builtin_")) {
                    IconButton(
                        onClick = { onRequestDelete(editingPreset) },
                        enabled = !isSaving,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("receipt_delete_preset_button")
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Hapus Preset",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (!feedbackMessage.isNullOrBlank()) {
                Text(
                    text = feedbackMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun ActiveModeSlotPill(
    icon: ImageVector,
    modeLabel: String,
    presetName: String,
    isBeingEdited: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isBeingEdited) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isBeingEdited) 1.5.dp else 1.dp,
            color = if (isBeingEdited) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = modeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = presetName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ModeApplyButton(
    label: String,
    isPrimary: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (isPrimary) {
        Button(
            onClick = onClick,
            enabled = enabled,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            modifier = modifier.heightIn(min = 44.dp)
        ) {
            Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            modifier = modifier.heightIn(min = 44.dp)
        ) {
            Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
