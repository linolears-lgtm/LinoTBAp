package com.example.ui.screens.receiptdesign

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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
import com.example.util.ReceiptCanvasRenderer
import com.example.util.ReceiptDocumentPayload
import com.example.util.ReceiptImageHelper
import com.example.util.ReceiptSampleMode
import com.example.util.RenderedReceiptResult
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

private const val RECEIPT_STUDIO_PREFS = "receipt_design_studio_prefs"
private const val KEY_HAS_SEEN_EDITOR_INTRO = "has_seen_editor_intro_v1"

private enum class EditorIntroTarget {
    SELECTED_ELEMENT_DRAG,
    SELECTED_ELEMENT_RESIZE,
    TOOLBAR_AND_DOUBLE_TAP,
    INSPECTOR_PANEL,
    SUBTAB_AND_SAVE
}

private data class EditorIntroStep(
    val title: String,
    val description: String,
    val target: EditorIntroTarget
)

private val editorIntroSteps = listOf(
    EditorIntroStep(
        title = "Ketuk & Geser Elemen Bebas",
        description = "Ketuk elemen mana saja di pratinjau nota untuk memilihnya, lalu seret bebas ke zona Header, Middle, atau Footer.",
        target = EditorIntroTarget.SELECTED_ELEMENT_DRAG
    ),
    EditorIntroStep(
        title = "Resize Langsung X/Y di Preview",
        description = "Tarik pil kiri/kanan untuk ubah lebar, pil bawah untuk skala teks, atau 4 titik sudut untuk resize XY. Isi di dalam otomatis menyesuaikan.",
        target = EditorIntroTarget.SELECTED_ELEMENT_RESIZE
    ),
    EditorIntroStep(
        title = "Double Tap, Undo & Rapikan",
        description = "Ketuk 2x elemen terpilih untuk langsung melompat ke Opsi Edit di bawah. Gunakan Undo, Snap Grid, atau Rapikan Otomatis di bar ini.",
        target = EditorIntroTarget.TOOLBAR_AND_DOUBLE_TAP
    ),
    EditorIntroStep(
        title = "Opsi Edit, Upload Logo & Preview Mini",
        description = "Atur detail di tab Elemen, upload Logo di tab Header, palet di tab Warna, dan stempel/QR di tab Footer. Preview mini di bawah bisa digeser kiri–kanan.",
        target = EditorIntroTarget.INSPECTOR_PANEL
    ),
    EditorIntroStep(
        title = "Studio Tema & Simpan ke Cloud",
        description = "Pilih atau terapkan tema khusus untuk Mode Hasil Bumi & Mode Toko lewat sub-tab Studio Tema, lalu ketuk Simpan agar sinkron ke semua perangkat.",
        target = EditorIntroTarget.SUBTAB_AND_SAVE
    )
)

private enum class DesignStudioSubTab(val label: String, val icon: ImageVector) {
    EDITOR("Editor Kanvas", Icons.Filled.DashboardCustomize),
    THEMES("Studio Tema", Icons.Filled.Palette)
}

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
 * Organized into 2 clean sub-tabs:
 * - Editor Kanvas: Live interactive 3-zone X/Y canvas (with drag, direct XY resize, double-tap to edit),
 *   4-tab property inspector with [Kembali ke Preview], and a horizontally draggable floating small preview.
 * - Studio Tema: Dual-mode active preset slots, built-in & Cloud preset gallery, save/duplicate/delete.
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

    LaunchedEffect(Unit) {
        appViewModel.refreshReceiptPresets()
    }

    var studioSubTabIndex by rememberSaveable { mutableIntStateOf(0) }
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

    // Scroll & floating small preview tracking (Portrait/Phone editor)
    val editorScrollState = rememberScrollState()
    var canvasBottomPx by remember { mutableIntStateOf(0) }
    var inspectorTopPx by remember { mutableIntStateOf(0) }
    var smallPreviewFocusMode by rememberSaveable { mutableStateOf(true) }
    var smallPreviewMinimized by rememberSaveable { mutableStateOf(false) }

    // First-time Spotlight Basic Introduction Tour (persisted in SharedPreferences, replayable anytime)
    val studioPrefs = remember(context) {
        context.applicationContext.getSharedPreferences(RECEIPT_STUDIO_PREFS, Context.MODE_PRIVATE)
    }
    var showIntroTour by rememberSaveable {
        mutableStateOf(!studioPrefs.getBoolean(KEY_HAS_SEEN_EDITOR_INTRO, false))
    }
    var introStepIndex by rememberSaveable { mutableIntStateOf(0) }

    var rootBoundsInWindow by remember { mutableStateOf(Rect.Zero) }
    var subTabBoundsInWindow by remember { mutableStateOf(Rect.Zero) }
    var compactThemeBarBoundsInWindow by remember { mutableStateOf(Rect.Zero) }
    var toolbarBoundsInWindow by remember { mutableStateOf(Rect.Zero) }
    var canvasSheetBoundsInWindow by remember { mutableStateOf(Rect.Zero) }
    var inspectorBoundsInWindow by remember { mutableStateOf(Rect.Zero) }

    fun finishIntroTour() {
        showIntroTour = false
        studioPrefs.edit().putBoolean(KEY_HAS_SEEN_EDITOR_INTRO, true).apply()
    }

    fun replayIntroTour() {
        studioSubTabIndex = DesignStudioSubTab.EDITOR.ordinal
        val defaultEl = editingPreset.config.elements
            .firstOrNull { it.visible && it.id == "party_name" }?.id
            ?: editingPreset.config.elements.firstOrNull { it.visible }?.id
        if (defaultEl != null) selectedElementId = defaultEl
        introStepIndex = 0
        showIntroTour = true
    }

    LaunchedEffect(showIntroTour, introStepIndex, studioSubTabIndex, adaptive.isNavigationRailVisible) {
        if (!showIntroTour || studioSubTabIndex != DesignStudioSubTab.EDITOR.ordinal) return@LaunchedEffect
        val step = editorIntroSteps.getOrNull(introStepIndex) ?: return@LaunchedEffect
        if (step.target == EditorIntroTarget.SELECTED_ELEMENT_DRAG || step.target == EditorIntroTarget.SELECTED_ELEMENT_RESIZE) {
            if (selectedElementId == null || editingPreset.config.elements.none { it.id == selectedElementId && it.visible }) {
                selectedElementId = editingPreset.config.elements.firstOrNull { it.visible && it.id == "party_name" }?.id
                    ?: editingPreset.config.elements.firstOrNull { it.visible }?.id
            }
        }
        if (!adaptive.isNavigationRailVisible) {
            when (step.target) {
                EditorIntroTarget.INSPECTOR_PANEL -> {
                    editorScrollState.animateScrollTo((inspectorTopPx - 12).coerceAtLeast(0))
                }
                else -> {
                    editorScrollState.animateScrollTo(0)
                }
            }
        }
    }

    // Shared WYSIWYG receipt render (reused by Main Canvas, Floating Small Preview, and Studio Tema Preview)
    val payload = remember(sampleMode, businessProfile, manyItemsSimulation) {
        ReceiptDocumentPayload.samplePayload(
            mode = sampleMode,
            profile = businessProfile,
            manyItemsSimulation = manyItemsSimulation
        )
    }

    val rendered = remember(editingPreset, payload) {
        ReceiptCanvasRenderer.render(
            payload = payload,
            preset = editingPreset,
            showEmptyImagePlaceholders = true
        )
    }

    val imageBitmap = remember(rendered.bitmap) {
        rendered.bitmap.asImageBitmap()
    }

    DisposableEffect(rendered.bitmap) {
        onDispose {
            if (!rendered.bitmap.isRecycled) {
                rendered.bitmap.recycle()
            }
        }
    }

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
                        feedbackMessage = "Logo Header berhasil dimuat. Ketuk Simpan untuk sinkron Cloud."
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
                        feedbackMessage = "Gambar/Stempel Footer berhasil dimuat. Ketuk Simpan untuk sinkron Cloud."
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

    fun quickSaveCurrentPreset() {
        val keepHB = matchesPresetId(editingPreset, activeHasilBumiId)
        val keepStore = matchesPresetId(editingPreset, activeStoreId)
        saveAndOrActivate(forHasilBumi = keepHB, forStore = keepStore)
    }

    val scrollToEditInspector: (String) -> Unit = { hitId ->
        selectedElementId = hitId
        inspectorTabIndex = InspectorTab.ELEMENTS.ordinal
        if (!adaptive.isNavigationRailVisible) {
            scope.launch {
                val targetY = (inspectorTopPx - 12).coerceAtLeast(0)
                editorScrollState.animateScrollTo(targetY)
            }
        }
    }

    val scrollBackToPreview: () -> Unit = {
        scope.launch {
            editorScrollState.animateScrollTo(0)
        }
    }

    val canvasSection: @Composable (Modifier) -> Unit = { mod ->
        ReceiptCanvasStage(
            preset = editingPreset,
            rendered = rendered,
            imageBitmap = imageBitmap,
            sampleMode = sampleMode,
            manyItemsSimulation = manyItemsSimulation,
            selectedElementId = selectedElementId,
            snapToGrid = snapToGrid,
            canUndo = undoStack.isNotEmpty(),
            onSampleModeChange = { sampleMode = it },
            onToggleManyItems = { manyItemsSimulation = !manyItemsSimulation },
            onSelectElement = { selectedElementId = it },
            onDoubleTapElement = scrollToEditInspector,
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
            onResizeElement = { elementId, newX, newWidth, newScale ->
                updateEditing(
                    recordUndo = false,
                    transform = { prev ->
                        prev.copy(
                            config = prev.config.copy(
                                elements = prev.config.elements.map { el ->
                                    if (el.id == elementId) {
                                        el.copy(
                                            xPercent = newX,
                                            widthPercent = newWidth,
                                            scale = newScale
                                        )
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
            onToolbarBoundsChanged = { toolbarBoundsInWindow = it },
            onCanvasSheetBoundsChanged = { canvasSheetBoundsInWindow = it },
            modifier = mod
        )
    }

    val inspectorSection: @Composable (Modifier, Boolean) -> Unit = { mod, showBackToPreview ->
        val selectedEl = editingPreset.config.elements.firstOrNull { it.id == selectedElementId }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = mod
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header bar with selected element indicator + [Kembali ke Preview] shortcut
                if (showBackToPreview) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Opsi Edit Nota",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (selectedEl != null) {
                                Text(
                                    text = "Terpilih: ${selectedEl.type.displayName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = scrollBackToPreview,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .testTag("receipt_back_to_preview_top")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ArrowUpward,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Kembali ke Preview", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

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

                if (showBackToPreview) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                    ) {
                        OutlinedButton(
                            onClick = scrollBackToPreview,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .testTag("receipt_back_to_preview_bottom")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ArrowUpward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Kembali ke Preview", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    val themeStudioSection: @Composable (Modifier) -> Unit = { mod ->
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
            onSaveOnly = { quickSaveCurrentPreset() },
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
            },
            modifier = mod
        )
    }

    val currentSubTab = DesignStudioSubTab.entries.getOrElse(studioSubTabIndex) { DesignStudioSubTab.EDITOR }

    // Root container allows the interactive Spotlight Basic Intro Overlay to cover sub-tabs & canvas cleanly
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootBoundsInWindow = it.unclippedBounds() }
    ) {
        // Top-level Sub-Tabs inside Desain Nota: [Editor Kanvas] | [Studio Tema]
        Column(modifier = Modifier.fillMaxSize()) {
            SecondaryTabRow(
                selectedTabIndex = studioSubTabIndex,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.onGloballyPositioned { subTabBoundsInWindow = it.unclippedBounds() }
            ) {
                DesignStudioSubTab.entries.forEachIndexed { idx, subTab ->
                    val showUnsavedDot = subTab == DesignStudioSubTab.THEMES && hasUnsavedChanges
                    Tab(
                        selected = studioSubTabIndex == idx,
                        onClick = { studioSubTabIndex = idx },
                        modifier = Modifier
                            .heightIn(min = 46.dp)
                            .testTag("receipt_subtab_${subTab.name.lowercase()}"),
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(subTab.icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (showUnsavedDot) "${subTab.label} •" else subTab.label,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (studioSubTabIndex == idx) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    )
                }
            }

            when (currentSubTab) {
                DesignStudioSubTab.EDITOR -> {
                    if (adaptive.isNavigationRailVisible) {
                        // Responsive Split Studio on Tablets / Landscape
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
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { compactThemeBarBoundsInWindow = it.unclippedBounds() }
                                ) {
                                    CompactEditorThemeBar(
                                        presetName = editingPreset.name,
                                        hasUnsavedChanges = hasUnsavedChanges,
                                        isSaving = isSaving || isEncodingImage,
                                        feedbackMessage = feedbackMessage,
                                        onQuickSave = { quickSaveCurrentPreset() },
                                        onOpenStudioTema = { studioSubTabIndex = DesignStudioSubTab.THEMES.ordinal }
                                    )
                                }
                                canvasSection(Modifier.fillMaxWidth())
                                Spacer(Modifier.height(24.dp))
                            }
                            Column(
                                modifier = Modifier
                                    .weight(0.50f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { inspectorBoundsInWindow = it.unclippedBounds() }
                                ) {
                                    inspectorSection(Modifier.fillMaxWidth(), false)
                                }
                                RepeatIntroFooterButton(onClick = { replayIntroTour() })
                                Spacer(Modifier.height(24.dp))
                            }
                        }
                    } else {
                        // Phone Portrait Flow + Floating Horizontally Draggable Small Preview at Bottom
                        val isMainCanvasOutOfView by remember {
                            derivedStateOf {
                                canvasBottomPx > 0 && editorScrollState.value > (canvasBottomPx - 140).coerceAtLeast(180)
                            }
                        }

                        Box(modifier = Modifier.fillMaxSize()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(editorScrollState)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { compactThemeBarBoundsInWindow = it.unclippedBounds() }
                                ) {
                                    CompactEditorThemeBar(
                                        presetName = editingPreset.name,
                                        hasUnsavedChanges = hasUnsavedChanges,
                                        isSaving = isSaving || isEncodingImage,
                                        feedbackMessage = feedbackMessage,
                                        onQuickSave = { quickSaveCurrentPreset() },
                                        onOpenStudioTema = { studioSubTabIndex = DesignStudioSubTab.THEMES.ordinal }
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { coords ->
                                            canvasBottomPx = (coords.positionInParent().y + coords.size.height).roundToInt()
                                        }
                                ) {
                                    canvasSection(Modifier.fillMaxWidth())
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { coords ->
                                            inspectorTopPx = coords.positionInParent().y.roundToInt()
                                            inspectorBoundsInWindow = coords.unclippedBounds()
                                        }
                                ) {
                                    inspectorSection(Modifier.fillMaxWidth(), true)
                                }

                                // Bottom button to replay the basic editor spotlight introduction anytime
                                RepeatIntroFooterButton(onClick = { replayIntroTour() })

                                // Bottom clearance so scrolled options never hide behind the floating small preview
                                Spacer(Modifier.height(176.dp))
                            }

                            androidx.compose.animation.AnimatedVisibility(
                                visible = isMainCanvasOutOfView && !showIntroTour,
                                enter = slideInVertically { it } + fadeIn(),
                                exit = slideOutVertically { it } + fadeOut(),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                            ) {
                                FloatingSmallReceiptPreview(
                                    rendered = rendered,
                                    imageBitmap = imageBitmap,
                                    selectedElementId = selectedElementId,
                                    selectedElementLabel = editingPreset.config.elements
                                        .firstOrNull { it.id == selectedElementId }
                                        ?.type?.tokenTag,
                                    focusOnSelected = smallPreviewFocusMode,
                                    minimized = smallPreviewMinimized,
                                    onToggleFocusMode = { smallPreviewFocusMode = !smallPreviewFocusMode },
                                    onToggleMinimized = { smallPreviewMinimized = !smallPreviewMinimized },
                                    onBackToPreview = scrollBackToPreview
                                )
                            }
                        }
                    }
                }

                DesignStudioSubTab.THEMES -> {
                    if (adaptive.isNavigationRailVisible) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(0.55f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                themeStudioSection(Modifier.fillMaxWidth())
                                RepeatIntroFooterButton(onClick = { replayIntroTour() })
                                Spacer(Modifier.height(24.dp))
                            }
                            Column(
                                modifier = Modifier
                                    .weight(0.45f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StudioTemaPreviewCard(
                                    presetName = editingPreset.name,
                                    rendered = rendered,
                                    imageBitmap = imageBitmap,
                                    onOpenEditor = { studioSubTabIndex = DesignStudioSubTab.EDITOR.ordinal }
                                )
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
                            themeStudioSection(Modifier.fillMaxWidth())
                            StudioTemaPreviewCard(
                                presetName = editingPreset.name,
                                rendered = rendered,
                                imageBitmap = imageBitmap,
                                onOpenEditor = { studioSubTabIndex = DesignStudioSubTab.EDITOR.ordinal }
                            )
                            RepeatIntroFooterButton(onClick = { replayIntroTour() })
                            Spacer(Modifier.height(28.dp))
                        }
                    }
                }
            }
        }

        // First-time (and replayable) Interactive Spotlight Basic Introduction Overlay
        if (showIntroTour && currentSubTab == DesignStudioSubTab.EDITOR && !rootBoundsInWindow.isEmpty) {
            val activeStep = editorIntroSteps.getOrElse(introStepIndex) { editorIntroSteps.first() }
            val rawTargetWindowRect: Rect = when (activeStep.target) {
                EditorIntroTarget.SELECTED_ELEMENT_DRAG,
                EditorIntroTarget.SELECTED_ELEMENT_RESIZE -> {
                    val selDocRect = selectedElementId?.let { rendered.elementBounds[it] }
                    if (selDocRect != null && !canvasSheetBoundsInWindow.isEmpty) {
                        val sx = canvasSheetBoundsInWindow.width / rendered.widthPx
                        val sy = canvasSheetBoundsInWindow.height / rendered.totalHeightPx
                        val pad = if (activeStep.target == EditorIntroTarget.SELECTED_ELEMENT_RESIZE) 28f else 18f
                        Rect(
                            left = canvasSheetBoundsInWindow.left + selDocRect.left * sx - pad,
                            top = canvasSheetBoundsInWindow.top + selDocRect.top * sy - pad,
                            right = canvasSheetBoundsInWindow.left + selDocRect.right * sx + pad,
                            bottom = canvasSheetBoundsInWindow.top + selDocRect.bottom * sy + pad
                        )
                    } else {
                        canvasSheetBoundsInWindow
                    }
                }
                EditorIntroTarget.TOOLBAR_AND_DOUBLE_TAP -> toolbarBoundsInWindow
                EditorIntroTarget.INSPECTOR_PANEL -> {
                    val maxHighlightH = (rootBoundsInWindow.height * 0.44f).coerceAtLeast(260f)
                    if (!inspectorBoundsInWindow.isEmpty) {
                        Rect(
                            left = inspectorBoundsInWindow.left,
                            top = inspectorBoundsInWindow.top,
                            right = inspectorBoundsInWindow.right,
                            bottom = minOf(inspectorBoundsInWindow.bottom, inspectorBoundsInWindow.top + maxHighlightH)
                        )
                    } else {
                        Rect.Zero
                    }
                }
                EditorIntroTarget.SUBTAB_AND_SAVE -> {
                    when {
                        !subTabBoundsInWindow.isEmpty && !compactThemeBarBoundsInWindow.isEmpty -> Rect(
                            left = minOf(subTabBoundsInWindow.left, compactThemeBarBoundsInWindow.left),
                            top = minOf(subTabBoundsInWindow.top, compactThemeBarBoundsInWindow.top),
                            right = maxOf(subTabBoundsInWindow.right, compactThemeBarBoundsInWindow.right),
                            bottom = maxOf(subTabBoundsInWindow.bottom, compactThemeBarBoundsInWindow.bottom)
                        )
                        !subTabBoundsInWindow.isEmpty -> subTabBoundsInWindow
                        else -> compactThemeBarBoundsInWindow
                    }
                }
            }

            val localSpotlightRect = if (!rawTargetWindowRect.isEmpty) {
                val rootW = rootBoundsInWindow.width.coerceAtLeast(1f)
                val rootH = rootBoundsInWindow.height.coerceAtLeast(1f)
                val l = (rawTargetWindowRect.left - rootBoundsInWindow.left).coerceIn(6f, rootW - 24f)
                val t = (rawTargetWindowRect.top - rootBoundsInWindow.top).coerceIn(6f, rootH - 24f)
                val r = (rawTargetWindowRect.right - rootBoundsInWindow.left).coerceIn(l + 24f, rootW - 6f)
                val b = (rawTargetWindowRect.bottom - rootBoundsInWindow.top).coerceIn(t + 24f, rootH - 6f)
                Rect(l, t, r, b)
            } else null

            EditorIntroSpotlightOverlay(
                stepIndex = introStepIndex,
                totalSteps = editorIntroSteps.size,
                step = activeStep,
                spotlightRect = localSpotlightRect,
                onSkip = { finishIntroTour() },
                onPrevious = { if (introStepIndex > 0) introStepIndex -= 1 },
                onNext = {
                    if (introStepIndex < editorIntroSteps.lastIndex) {
                        introStepIndex += 1
                    } else {
                        finishIntroTour()
                    }
                }
            )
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

/**
 * Slim status & quick-save bar displayed inside the Editor Kanvas sub-tab so the user always sees
 * which theme preset is being edited and can save or jump to Studio Tema in 1 tap.
 */
@Composable
private fun CompactEditorThemeBar(
    presetName: String,
    hasUnsavedChanges: Boolean,
    isSaving: Boolean,
    feedbackMessage: String?,
    onQuickSave: () -> Unit,
    onOpenStudioTema: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (hasUnsavedChanges) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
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
                        imageVector = Icons.Filled.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = presetName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (hasUnsavedChanges) "Ada perubahan belum disimpan" else "Tema aktif tersinkron",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.5.sp,
                            color = if (hasUnsavedChanges) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasUnsavedChanges) {
                        Button(
                            onClick = onQuickSave,
                            enabled = !isSaving,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 34.dp)
                                .testTag("receipt_editor_quick_save")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Simpan", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenStudioTema,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 34.dp)
                    ) {
                        Text("Tema", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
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

/**
 * Horizontally draggable floating small preview docked at the bottom edge of the screen.
 * Appears automatically when the large preview is scrolled out of view so the user can inspect
 * live changes while editing options below—and slide the card left/right out of the way of buttons.
 */
@Composable
private fun FloatingSmallReceiptPreview(
    rendered: RenderedReceiptResult,
    imageBitmap: ImageBitmap,
    selectedElementId: String?,
    selectedElementLabel: String?,
    focusOnSelected: Boolean,
    minimized: Boolean,
    onToggleFocusMode: () -> Unit,
    onToggleMinimized: () -> Unit,
    onBackToPreview: () -> Unit
) {
    val density = LocalDensity.current
    val cardWidthDp = if (minimized) 152.dp else 192.dp
    var containerWidthPx by remember { mutableFloatStateOf(0f) }
    val cardWidthPx = with(density) { cardWidthDp.toPx() }
    val maxDragX = (containerWidthPx - cardWidthPx).coerceAtLeast(0f)

    // Default anchored to bottom-right so left-side form labels stay unobstructed, freely draggable left/right
    var offsetXPx by remember { mutableFloatStateOf(Float.NaN) }
    LaunchedEffect(maxDragX) {
        if (containerWidthPx > 0f) {
            offsetXPx = if (offsetXPx.isNaN()) maxDragX else offsetXPx.coerceIn(0f, maxDragX)
        }
    }
    val clampedX = if (offsetXPx.isNaN()) maxDragX else offsetXPx.coerceIn(0f, maxDragX)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .onSizeChanged { containerWidthPx = it.width.toFloat() }
    ) {

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
            modifier = Modifier
                .offset { IntOffset(clampedX.roundToInt(), 0) }
                .width(cardWidthDp)
                .shadow(10.dp, RoundedCornerShape(14.dp))
                .testTag("receipt_floating_small_preview")
                .pointerInput(maxDragX) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val base = if (offsetXPx.isNaN()) maxDragX else offsetXPx
                        offsetXPx = (base + dragAmount).coerceIn(0f, maxDragX)
                    }
                }
        ) {
            if (minimized) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onToggleMinimized)
                            .padding(vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DragIndicator,
                            contentDescription = "Geser kiri atau kanan",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Icon(
                            imageVector = Icons.Filled.Visibility,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Preview",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(
                        onClick = onBackToPreview,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = "Kembali ke Preview",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    // Draggable mini header bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DragIndicator,
                                contentDescription = "Geser kiri kanan",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = selectedElementLabel ?: "Preview Mini",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onToggleFocusMode,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    imageVector = if (focusOnSelected) Icons.Filled.FitScreen else Icons.Filled.CenterFocusStrong,
                                    contentDescription = if (focusOnSelected) "Lihat Penuh" else "Fokus Elemen",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            IconButton(
                                onClick = onBackToPreview,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ArrowUpward,
                                    contentDescription = "Kembali ke Preview",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            IconButton(
                                onClick = onToggleMinimized,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloseFullscreen,
                                    contentDescription = "Perkecil Preview",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    // Live cropped or full mini receipt viewport (zero extra bitmap allocation)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(114.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White)
                            .clickable(onClick = onBackToPreview)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val bmpW = imageBitmap.width.coerceAtLeast(1)
                            val bmpH = imageBitmap.height.coerceAtLeast(1)
                            val rScale = rendered.renderScale.coerceAtLeast(0.01f)
                            val selDocRect = selectedElementId?.let { rendered.elementBounds[it] }

                            val srcLeft: Int
                            val srcTop: Int
                            val srcW: Int
                            val srcH: Int

                            if (focusOnSelected && selDocRect != null) {
                                // Show full receipt width centered vertically around the selected element
                                val desiredSrcW = bmpW
                                val viewAspect = (size.height / size.width.coerceAtLeast(1f)).coerceIn(0.35f, 1.5f)
                                val desiredSrcH = (desiredSrcW * viewAspect).roundToInt().coerceIn(120, bmpH)
                                val centerBmpY = (selDocRect.centerY() * rScale).roundToInt()
                                srcLeft = 0
                                srcW = desiredSrcW
                                srcH = desiredSrcH
                                srcTop = (centerBmpY - desiredSrcH / 2).coerceIn(0, (bmpH - desiredSrcH).coerceAtLeast(0))
                            } else {
                                srcLeft = 0
                                srcTop = 0
                                srcW = bmpW
                                srcH = bmpH
                            }

                            val scaleFit = minOf(
                                size.width / srcW.toFloat(),
                                size.height / srcH.toFloat()
                            )
                            val dstW = (srcW * scaleFit).roundToInt().coerceAtLeast(1)
                            val dstH = (srcH * scaleFit).roundToInt().coerceAtLeast(1)
                            val dstLeft = ((size.width - dstW) / 2f).roundToInt()
                            val dstTop = ((size.height - dstH) / 2f).roundToInt()

                            drawImage(
                                image = imageBitmap,
                                srcOffset = IntOffset(srcLeft, srcTop),
                                srcSize = IntSize(srcW, srcH),
                                dstOffset = IntOffset(dstLeft, dstTop),
                                dstSize = IntSize(dstW, dstH)
                            )

                            // Highlight selected element box inside mini preview
                            if (selDocRect != null) {
                                val selBmpL = selDocRect.left * rScale
                                val selBmpT = selDocRect.top * rScale
                                val selBmpW = selDocRect.width() * rScale
                                val selBmpH = selDocRect.height() * rScale

                                val drawL = dstLeft + (selBmpL - srcLeft) * scaleFit
                                val drawT = dstTop + (selBmpT - srcTop) * scaleFit
                                val drawW = selBmpW * scaleFit
                                val drawH = selBmpH * scaleFit

                                drawRoundRect(
                                    color = Color(0xFF0284C7),
                                    topLeft = Offset(drawL, drawT),
                                    size = Size(drawW, drawH),
                                    cornerRadius = CornerRadius(4f, 4f),
                                    style = Stroke(width = 2.5f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Live preview card displayed inside the Studio Tema sub-tab so the user can immediately inspect
 * how a selected theme looks before jumping into Editor Kanvas.
 */
@Composable
private fun StudioTemaPreviewCard(
    presetName: String,
    rendered: RenderedReceiptResult,
    imageBitmap: ImageBitmap,
    onOpenEditor: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pratinjau Tema",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = presetName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Button(
                    onClick = onOpenEditor,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 38.dp)
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Edit di Kanvas", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .padding(10.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                val aspectRatio = (rendered.widthPx / rendered.totalHeightPx).coerceIn(0.25f, 1.25f)
                Image(
                    bitmap = imageBitmap,
                    contentDescription = "Pratinjau Tema Nota",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .widthIn(max = 320.dp)
                        .heightIn(max = 460.dp)
                        .fillMaxWidth()
                        .aspectRatio(aspectRatio)
                        .shadow(4.dp, RoundedCornerShape(6.dp))
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onOpenEditor)
                )
            }
        }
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
    onRequestDelete: (ReceiptDesignPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val isEditingActiveHB = matchesPresetId(editingPreset, activeHasilBumiId)
    val isEditingActiveStore = matchesPresetId(editingPreset, activeStoreId)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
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
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Simpan Perubahan",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                        }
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
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            modifier = modifier.heightIn(min = 44.dp)
        ) {
            Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            modifier = modifier.heightIn(min = 44.dp)
        ) {
            Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Bottom footer button placed at the very bottom of the editor so users can replay
 * the highlighted basic introduction tour anytime.
 */
@Composable
private fun RepeatIntroFooterButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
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
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = "Panduan Dasar Desain Nota",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Lihat ulang sorotan cara geser, resize XY & edit",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            OutlinedButton(
                onClick = onClick,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .testTag("receipt_repeat_intro_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Replay,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text("Ulangi Panduan", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun LayoutCoordinates.unclippedBounds(): Rect {
    val pos = positionInWindow()
    return Rect(pos.x, pos.y, pos.x + size.width.toFloat(), pos.y + size.height.toFloat())
}

/**
 * Full-screen interactive spotlight walkthrough overlay that dims the background,
 * punches a clear glowing highlight cutout over the active editor UI region, and
 * positions a concise instruction card without obstructing the spotlighted region.
 */
@Composable
private fun EditorIntroSpotlightOverlay(
    stepIndex: Int,
    totalSteps: Int,
    step: EditorIntroStep,
    spotlightRect: Rect?,
    onSkip: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    var overlayHeightPx by remember { mutableFloatStateOf(0f) }
    val placeCardAtTop = spotlightRect != null &&
        overlayHeightPx > 0f &&
        spotlightRect.center.y > overlayHeightPx * 0.50f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { overlayHeightPx = it.height.toFloat() }
            .testTag("receipt_intro_spotlight_overlay")
            .pointerInput(Unit) {
                detectTapGestures { /* Intercept stray touches while intro walkthrough is active */ }
            }
    ) {
        // Dimmed scrim with transparent spotlight cutout and glowing highlight frame
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        ) {
            drawRect(color = Color.Black.copy(alpha = 0.72f))

            if (spotlightRect != null) {
                val radius = CornerRadius(24f, 24f)
                val topLeft = Offset(spotlightRect.left, spotlightRect.top)
                val rectSize = Size(spotlightRect.width, spotlightRect.height)

                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = topLeft,
                    size = rectSize,
                    cornerRadius = radius,
                    blendMode = BlendMode.Clear
                )
                drawRoundRect(
                    color = Color(0xFFF59E0B).copy(alpha = 0.35f),
                    topLeft = Offset(topLeft.x - 4f, topLeft.y - 4f),
                    size = Size(rectSize.width + 8f, rectSize.height + 8f),
                    cornerRadius = CornerRadius(28f, 28f),
                    style = Stroke(width = 8f)
                )
                drawRoundRect(
                    color = Color(0xFFFBBF24),
                    topLeft = topLeft,
                    size = rectSize,
                    cornerRadius = radius,
                    style = Stroke(width = 3.5f)
                )
            }
        }

        // Floating Tooltip Instruction Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.5.dp, Color(0xFFFBBF24)),
            modifier = Modifier
                .align(if (placeCardAtTop) Alignment.TopCenter else Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 18.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .shadow(14.dp, RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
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
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Panduan Dasar • ${stepIndex + 1} / $totalSteps",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF59E0B)
                        )
                    }
                    TextButton(
                        onClick = onSkip,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("receipt_intro_skip_button")
                    ) {
                        Text("Lewati", fontSize = 12.sp)
                    }
                }

                Text(
                    text = step.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = step.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 19.sp
                )

                // Step progress dots
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(totalSteps) { idx ->
                        val active = idx == stepIndex
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (active) 20.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) Color(0xFFF59E0B)
                                    else MaterialTheme.colorScheme.outlineVariant
                                )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (stepIndex > 0) {
                        OutlinedButton(
                            onClick = onPrevious,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.heightIn(min = 40.dp)
                        ) {
                            Text("Sebelumnya", fontSize = 12.5.sp)
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    Button(
                        onClick = onNext,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("receipt_intro_next_button")
                    ) {
                        Text(
                            text = if (stepIndex == totalSteps - 1) "Mulai Edit" else "Lanjut",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
