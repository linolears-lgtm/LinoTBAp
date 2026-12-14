package com.example.ui.screens.receiptdesign

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ReceiptCanvasElement
import com.example.data.model.ReceiptDesignConfig
import com.example.data.model.ReceiptDesignPreset
import com.example.data.model.ReceiptSectionZone
import com.example.data.model.ReceiptThemeMode
import com.example.util.ReceiptSampleMode
import com.example.util.RenderedReceiptResult
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class CanvasDragMode {
    MOVE,
    RESIZE_LEFT,
    RESIZE_RIGHT,
    RESIZE_BOTTOM,
    RESIZE_TOP_LEFT,
    RESIZE_TOP_RIGHT,
    RESIZE_BOTTOM_LEFT,
    RESIZE_BOTTOM_RIGHT
}

/**
 * Interactive WYSIWYG 3-Zone (HEADER / MIDDLE Auto-Expand / FOOTER Auto-Push) X/Y Receipt Canvas
 * with tap selection, double-tap jump to edit inspector, cross-zone free-form drag placement,
 * direct X/Y edge & corner resize handles, magnetic snap guides, live sample switching
 * (Hasil Bumi & Mode Toko), many-item elastic stress-test toggle, Undo, and Auto-Tidy.
 */
@Composable
fun ReceiptCanvasStage(
    preset: ReceiptDesignPreset,
    rendered: RenderedReceiptResult,
    imageBitmap: ImageBitmap,
    sampleMode: ReceiptSampleMode,
    manyItemsSimulation: Boolean,
    selectedElementId: String?,
    snapToGrid: Boolean,
    canUndo: Boolean,
    onSampleModeChange: (ReceiptSampleMode) -> Unit,
    onToggleManyItems: () -> Unit,
    onSelectElement: (String?) -> Unit,
    onDoubleTapElement: (String) -> Unit,
    onDragStartSnapshot: () -> Unit,
    onMoveElement: (elementId: String, newZone: ReceiptSectionZone, newXPercent: Float, newYUnits: Float) -> Unit,
    onResizeElement: (elementId: String, newXPercent: Float, newWidthPercent: Float, newScale: Float) -> Unit,
    onToggleSnap: () -> Unit,
    onUndo: () -> Unit,
    onAutoTidy: () -> Unit,
    onToolbarBoundsChanged: (Rect) -> Unit = {},
    onCanvasSheetBoundsChanged: (Rect) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    // Cached native Paint objects for crisp zone boundary pill badges on the editor overlay
    val zonePillBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    }
    val zonePillTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    var activeGuideX by remember { mutableStateOf<Float?>(null) }
    var activeGuideGlobalY by remember { mutableStateOf<Float?>(null) }
    var draggingElementId by remember { mutableStateOf<String?>(null) }
    var activeDragMode by remember { mutableStateOf<CanvasDragMode?>(null) }
    var dragAccumulatedX by remember { mutableFloatStateOf(0f) }
    var dragAccumulatedY by remember { mutableFloatStateOf(0f) }
    var dragStartXPercent by remember { mutableFloatStateOf(0f) }
    var dragStartWidthPercent by remember { mutableFloatStateOf(0.5f) }
    var dragStartScale by remember { mutableFloatStateOf(1f) }
    var dragStartGlobalTopY by remember { mutableFloatStateOf(0f) }
    var dragStartRectHeightDoc by remember { mutableFloatStateOf(50f) }
    var lastDraggedZone by remember { mutableStateOf<ReceiptSectionZone?>(null) }

    val latestPreset by rememberUpdatedState(preset)
    val latestRendered by rememberUpdatedState(rendered)
    val latestSnap by rememberUpdatedState(snapToGrid)
    val latestSelectedId by rememberUpdatedState(selectedElementId)
    val latestOnSelectElement by rememberUpdatedState(onSelectElement)
    val latestOnDoubleTapElement by rememberUpdatedState(onDoubleTapElement)
    val latestOnDragStartSnapshot by rememberUpdatedState(onDragStartSnapshot)
    val latestOnMoveElement by rememberUpdatedState(onMoveElement)
    val latestOnResizeElement by rememberUpdatedState(onResizeElement)

    val selectedElement = preset.config.elements.firstOrNull { it.id == selectedElementId }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Sample Receipt Type Switcher (Hasil Bumi + Mode Toko)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReceiptSampleMode.entries.forEach { mode ->
                val isStoreSample = mode.themeMode == ReceiptThemeMode.STORE
                FilterChip(
                    selected = sampleMode == mode,
                    onClick = { onSampleModeChange(mode) },
                    leadingIcon = if (isStoreSample) {
                        {
                            Icon(
                                imageVector = Icons.Filled.Storefront,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    } else null,
                    label = { Text(mode.label, fontSize = 11.5.sp) },
                    modifier = Modifier.testTag("receipt_sample_${mode.name.lowercase()}")
                )
            }
        }

        // 3-Zone Legend & Elastic Many-Items Stress-Test Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
            ) {
                ZoneLegendBadge(label = "1. HEADER", color = Color(0xFF2563EB))
                ZoneLegendBadge(label = "2. MIDDLE (Melar ↓)", color = Color(0xFF059669))
                ZoneLegendBadge(label = "3. FOOTER (Auto ↓)", color = Color(0xFFD97706))
            }

            FilterChip(
                selected = manyItemsSimulation,
                onClick = onToggleManyItems,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.UnfoldMore,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                },
                label = {
                    Text(
                        text = if (manyItemsSimulation) "Banyak Barang ✓" else "Tes Banyak Barang",
                        fontSize = 11.sp
                    )
                },
                modifier = Modifier
                    .padding(start = 6.dp)
                    .testTag("receipt_many_items_toggle")
            )
        }

        // Studio Action Toolbar
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { onToolbarBoundsChanged(it.unclippedWindowRect()) }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenWith,
                        contentDescription = null,
                        tint = if (activeDragMode != null && activeDragMode != CanvasDragMode.MOVE) {
                            Color(0xFFD97706)
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    val hintText = when {
                        selectedElement != null && activeDragMode != null && activeDragMode != CanvasDragMode.MOVE -> {
                            val wPct = (selectedElement.widthPercent * 100).roundToInt()
                            val sc = String.format(Locale.US, "%.2fx", selectedElement.scale)
                            "Resize ${selectedElement.type.tokenTag} • W:${wPct}% • S:$sc"
                        }
                        selectedElement != null -> {
                            val wPct = (selectedElement.widthPercent * 100).roundToInt()
                            "[${selectedElement.zone.label.uppercase()}] ${selectedElement.type.tokenTag} W:${wPct}% • 2x tap: Edit"
                        }
                        else -> "Ketuk elemen • Tarik tepi/sudut: Resize • 2x tap: Edit"
                    }
                    Text(
                        text = hintText,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = if (selectedElement != null) FontFamily.Monospace else FontFamily.Default,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onUndo,
                        enabled = canUndo,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("receipt_studio_undo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Urungkan",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleSnap,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("receipt_studio_snap_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GridOn,
                            contentDescription = "Snap Grid",
                            tint = if (snapToGrid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onAutoTidy,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("receipt_studio_autotidy_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoFixHigh,
                            contentDescription = "Rapikan Otomatis",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Workbench Canvas Backdrop with Interactive 3-Zone Receipt Sheet
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                val maxCanvasW = maxWidth.coerceAtMost(420.dp)
                val aspectRatio = (rendered.widthPx / rendered.totalHeightPx).coerceIn(0.08f, 1.25f)
                val targetHeightDp = maxCanvasW / aspectRatio
                val canvasWidthPx = with(density) { maxCanvasW.toPx() }
                val canvasHeightPx = with(density) { targetHeightDp.toPx() }
                val scaleX = canvasWidthPx / rendered.widthPx
                val scaleY = canvasHeightPx / rendered.totalHeightPx
                val cornerTouchRadiusPx = with(density) { 22.dp.toPx() }
                val edgeTouchRadiusPx = with(density) { 18.dp.toPx() }

                Box(
                    modifier = Modifier
                        .width(maxCanvasW)
                        .height(targetHeightDp)
                        .onGloballyPositioned { onCanvasSheetBoundsChanged(it.unclippedWindowRect()) }
                        .shadow(8.dp, RoundedCornerShape(8.dp))
                        .clip(RoundedCornerShape(8.dp))
                        .testTag("receipt_interactive_canvas")
                        .pointerInput(scaleX, scaleY) {
                            detectTapGestures(
                                onTap = { offset ->
                                    val docX = offset.x / scaleX
                                    val docY = offset.y / scaleY
                                    val hitId = hitTestElement(
                                        docX = docX,
                                        docY = docY,
                                        elements = latestPreset.config.elements,
                                        bounds = latestRendered.elementBounds
                                    )
                                    latestOnSelectElement(hitId)
                                },
                                onDoubleTap = { offset ->
                                    val docX = offset.x / scaleX
                                    val docY = offset.y / scaleY
                                    val hitId = hitTestElement(
                                        docX = docX,
                                        docY = docY,
                                        elements = latestPreset.config.elements,
                                        bounds = latestRendered.elementBounds
                                    )
                                    if (hitId != null) {
                                        latestOnSelectElement(hitId)
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        latestOnDoubleTapElement(hitId)
                                    }
                                }
                            )
                        }
                        .pointerInput(scaleX, scaleY) {
                            detectDragGestures(
                                onDragStart = { startOffset ->
                                    val docX = startOffset.x / scaleX
                                    val docY = startOffset.y / scaleY

                                    // 1. Check direct resize handles on the currently selected element first
                                    val currentSelId = latestSelectedId
                                    val selRect = currentSelId?.let { latestRendered.elementBounds[it] }
                                    val selEl = currentSelId?.let { id ->
                                        latestPreset.config.elements.firstOrNull { it.id == id && it.visible }
                                    }
                                    val hitResizeHandle = if (selEl != null && selRect != null) {
                                        hitTestResizeHandle(
                                            touchPx = startOffset,
                                            docRect = selRect,
                                            scaleX = scaleX,
                                            scaleY = scaleY,
                                            cornerRadiusPx = cornerTouchRadiusPx,
                                            edgeRadiusPx = edgeTouchRadiusPx
                                        )
                                    } else null

                                    if (selEl != null && selRect != null && hitResizeHandle != null) {
                                        latestOnDragStartSnapshot()
                                        draggingElementId = selEl.id
                                        activeDragMode = hitResizeHandle
                                        dragStartXPercent = selEl.xPercent
                                        dragStartWidthPercent = selEl.widthPercent
                                        dragStartScale = selEl.scale
                                        dragStartGlobalTopY = selRect.top
                                        dragStartRectHeightDoc = selRect.height().coerceAtLeast(36f)
                                        lastDraggedZone = selEl.zone
                                        dragAccumulatedX = 0f
                                        dragAccumulatedY = 0f
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } else {
                                        // 2. Fall back to element move drag
                                        val hitId = hitTestElement(
                                            docX = docX,
                                            docY = docY,
                                            elements = latestPreset.config.elements,
                                            bounds = latestRendered.elementBounds
                                        ) ?: currentSelId
                                        val targetEl = latestPreset.config.elements.firstOrNull { it.id == hitId }
                                        if (targetEl != null) {
                                            latestOnSelectElement(targetEl.id)
                                            latestOnDragStartSnapshot()
                                            draggingElementId = targetEl.id
                                            activeDragMode = CanvasDragMode.MOVE
                                            dragStartXPercent = targetEl.xPercent
                                            dragStartWidthPercent = targetEl.widthPercent
                                            dragStartScale = targetEl.scale
                                            dragStartGlobalTopY = latestRendered.elementBounds[targetEl.id]?.top
                                                ?: (zoneOriginY(targetEl.zone, latestRendered.headerBoundaryY, latestRendered.footerBoundaryY) + targetEl.yUnits)
                                            dragStartRectHeightDoc = (latestRendered.elementBounds[targetEl.id]?.height() ?: 50f).coerceAtLeast(36f)
                                            lastDraggedZone = targetEl.zone
                                            dragAccumulatedX = 0f
                                            dragAccumulatedY = 0f
                                        }
                                    }
                                },
                                onDragEnd = {
                                    draggingElementId = null
                                    activeDragMode = null
                                    activeGuideX = null
                                    activeGuideGlobalY = null
                                    lastDraggedZone = null
                                },
                                onDragCancel = {
                                    draggingElementId = null
                                    activeDragMode = null
                                    activeGuideX = null
                                    activeGuideGlobalY = null
                                    lastDraggedZone = null
                                },
                                onDrag = { change, dragAmount ->
                                    val id = draggingElementId ?: return@detectDragGestures
                                    val mode = activeDragMode ?: return@detectDragGestures
                                    val targetEl = latestPreset.config.elements.firstOrNull { it.id == id }
                                        ?: return@detectDragGestures
                                    change.consume()

                                    dragAccumulatedX += dragAmount.x / scaleX
                                    dragAccumulatedY += dragAmount.y / scaleY

                                    if (mode == CanvasDragMode.MOVE) {
                                        val hBound = latestRendered.headerBoundaryY
                                        val fBound = latestRendered.footerBoundaryY

                                        val rawXPercent = (dragStartXPercent + dragAccumulatedX / ReceiptDesignConfig.REFERENCE_WIDTH_PX)
                                            .coerceIn(0f, (1f - targetEl.widthPercent).coerceAtLeast(0.02f))
                                        val newGlobalTopY = (dragStartGlobalTopY + dragAccumulatedY).coerceAtLeast(0f)

                                        // Determine which of the 3 zones the dragged top edge falls into
                                        val (targetZone, rawLocalY) = when {
                                            newGlobalTopY < hBound - 8f -> {
                                                ReceiptSectionZone.HEADER to newGlobalTopY.coerceIn(0f, (hBound - 24f).coerceAtLeast(16f))
                                            }
                                            newGlobalTopY < fBound - 8f -> {
                                                ReceiptSectionZone.MIDDLE to (newGlobalTopY - (hBound + 12f)).coerceIn(0f, 2200f)
                                            }
                                            else -> {
                                                ReceiptSectionZone.FOOTER to (newGlobalTopY - (fBound + 12f)).coerceIn(0f, 1800f)
                                            }
                                        }

                                        var snappedX = rawXPercent
                                        var snappedLocalY = rawLocalY
                                        var guideX: Float? = null
                                        var guideGlobalY: Float? = null

                                        if (latestSnap) {
                                            val centerX = rawXPercent + targetEl.widthPercent / 2f
                                            when {
                                                abs(centerX - 0.50f) < 0.025f -> {
                                                    snappedX = (0.50f - targetEl.widthPercent / 2f).coerceIn(0f, 0.94f)
                                                    guideX = 0.50f
                                                }
                                                abs(rawXPercent - 0.04f) < 0.02f -> {
                                                    snappedX = 0.04f
                                                    guideX = 0.04f
                                                }
                                                abs((rawXPercent + targetEl.widthPercent) - 0.96f) < 0.02f -> {
                                                    snappedX = (0.96f - targetEl.widthPercent).coerceIn(0f, 0.94f)
                                                    guideX = 0.96f
                                                }
                                                else -> {
                                                    snappedX = ((rawXPercent * 50f).roundToInt() / 50f)
                                                        .coerceIn(0f, (1f - targetEl.widthPercent).coerceAtLeast(0.02f))
                                                }
                                            }
                                            snappedLocalY = ((rawLocalY / 10f).roundToInt() * 10f).coerceAtLeast(0f)

                                            // Snap to horizontal alignment with sibling elements inside the same zone
                                            latestPreset.config.elements
                                                .filter { it.visible && it.id != id && it.zone == targetZone }
                                                .firstOrNull { abs(it.yUnits - rawLocalY) < 12f }
                                                ?.let { sibling ->
                                                    snappedLocalY = sibling.yUnits
                                                    guideGlobalY = latestRendered.elementBounds[sibling.id]?.top
                                                        ?: (zoneOriginY(targetZone, hBound, fBound) + sibling.yUnits)
                                                }
                                        }

                                        if (lastDraggedZone != null && lastDraggedZone != targetZone) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        } else if ((guideX != null && activeGuideX == null) || (guideGlobalY != null && activeGuideGlobalY == null)) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        lastDraggedZone = targetZone
                                        activeGuideX = guideX
                                        activeGuideGlobalY = guideGlobalY

                                        latestOnMoveElement(id, targetZone, snappedX, snappedLocalY)
                                    } else {
                                        // Direct X / Y / XY Corner Resizing
                                        val deltaXPercent = dragAccumulatedX / ReceiptDesignConfig.REFERENCE_WIDTH_PX
                                        val minW = 0.12f
                                        var newX = dragStartXPercent
                                        var newWidth = dragStartWidthPercent
                                        var newScale = dragStartScale
                                        var guideX: Float? = null

                                        val adjustsLeft = mode == CanvasDragMode.RESIZE_LEFT ||
                                            mode == CanvasDragMode.RESIZE_TOP_LEFT ||
                                            mode == CanvasDragMode.RESIZE_BOTTOM_LEFT
                                        val adjustsRight = mode == CanvasDragMode.RESIZE_RIGHT ||
                                            mode == CanvasDragMode.RESIZE_TOP_RIGHT ||
                                            mode == CanvasDragMode.RESIZE_BOTTOM_RIGHT
                                        val adjustsVertical = mode == CanvasDragMode.RESIZE_BOTTOM ||
                                            mode == CanvasDragMode.RESIZE_TOP_LEFT ||
                                            mode == CanvasDragMode.RESIZE_TOP_RIGHT ||
                                            mode == CanvasDragMode.RESIZE_BOTTOM_LEFT ||
                                            mode == CanvasDragMode.RESIZE_BOTTOM_RIGHT
                                        val isTopHandle = mode == CanvasDragMode.RESIZE_TOP_LEFT ||
                                            mode == CanvasDragMode.RESIZE_TOP_RIGHT

                                        if (adjustsRight) {
                                            val rawRight = (dragStartXPercent + dragStartWidthPercent + deltaXPercent)
                                                .coerceIn(dragStartXPercent + minW, 1.0f)
                                            val snappedRight = if (latestSnap) {
                                                when {
                                                    abs(rawRight - 0.96f) < 0.022f -> {
                                                        guideX = 0.96f
                                                        0.96f
                                                    }
                                                    abs(rawRight - 0.50f) < 0.022f -> {
                                                        guideX = 0.50f
                                                        0.50f
                                                    }
                                                    else -> ((rawRight * 50f).roundToInt() / 50f)
                                                        .coerceIn(dragStartXPercent + minW, 1.0f)
                                                }
                                            } else rawRight
                                            newX = dragStartXPercent
                                            newWidth = (snappedRight - newX).coerceIn(minW, 1.0f - newX)
                                        } else if (adjustsLeft) {
                                            val fixedRight = (dragStartXPercent + dragStartWidthPercent).coerceIn(minW, 1.0f)
                                            val rawLeft = (dragStartXPercent + deltaXPercent)
                                                .coerceIn(0f, (fixedRight - minW).coerceAtLeast(0f))
                                            val snappedLeft = if (latestSnap) {
                                                when {
                                                    abs(rawLeft - 0.04f) < 0.022f -> {
                                                        guideX = 0.04f
                                                        0.04f
                                                    }
                                                    abs(rawLeft - 0.50f) < 0.022f -> {
                                                        guideX = 0.50f
                                                        0.50f
                                                    }
                                                    else -> ((rawLeft * 50f).roundToInt() / 50f)
                                                        .coerceIn(0f, (fixedRight - minW).coerceAtLeast(0f))
                                                }
                                            } else rawLeft
                                            newX = snappedLeft
                                            newWidth = (fixedRight - newX).coerceIn(minW, 1.0f - newX)
                                        }

                                        if (adjustsVertical) {
                                            val signedDeltaY = if (isTopHandle) -dragAccumulatedY else dragAccumulatedY
                                            val heightRatio = ((dragStartRectHeightDoc + signedDeltaY) / dragStartRectHeightDoc)
                                                .coerceIn(0.35f, 3.0f)
                                            val rawScale = (dragStartScale * heightRatio).coerceIn(0.6f, 2.2f)
                                            newScale = if (latestSnap) {
                                                ((rawScale * 20f).roundToInt() / 20f).coerceIn(0.6f, 2.2f)
                                            } else {
                                                rawScale
                                            }
                                        }

                                        if (guideX != null && activeGuideX == null) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        activeGuideX = guideX
                                        activeGuideGlobalY = null

                                        latestOnResizeElement(id, newX, newWidth, newScale)
                                    }
                                }
                            )
                        }
                ) {
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = "Preview Kanvas Nota",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Interactive 3-Zone Boundary Guides, Selection Bounding Boxes, Resize Handles & Snap Guides
                    // (Editor overlay only — never burned into exported PNGs!)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val sx = size.width / rendered.widthPx
                        val sy = size.height / rendered.totalHeightPx

                        val headerY = (rendered.headerBoundaryY * sy).coerceIn(0f, size.height)
                        val footerY = (rendered.footerBoundaryY * sy).coerceIn(headerY, size.height)

                        // Left-edge zone accent rails (5px wide) so users instantly see Header / Middle / Footer span
                        val railW = 5f
                        drawRect(
                            color = Color(0xFF2563EB).copy(alpha = 0.75f),
                            topLeft = Offset(0f, 0f),
                            size = Size(railW, headerY)
                        )
                        drawRect(
                            color = Color(0xFF059669).copy(alpha = 0.75f),
                            topLeft = Offset(0f, headerY),
                            size = Size(railW, (footerY - headerY).coerceAtLeast(0f))
                        )
                        drawRect(
                            color = Color(0xFFD97706).copy(alpha = 0.75f),
                            topLeft = Offset(0f, footerY),
                            size = Size(railW, (size.height - footerY).coerceAtLeast(0f))
                        )

                        // Subtle dashed outline for all visible elements
                        val subtleDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        rendered.elementBounds.forEach { (id, rect) ->
                            val isSelected = id == selectedElementId
                            val left = rect.left * sx
                            val top = rect.top * sy
                            val w = rect.width() * sx
                            val h = rect.height() * sy

                            if (isSelected) {
                                val isResizingThis = draggingElementId == id &&
                                    activeDragMode != null &&
                                    activeDragMode != CanvasDragMode.MOVE
                                val frameColor = if (isResizingThis) Color(0xFFD97706) else Color(0xFF0284C7)

                                drawRoundRect(
                                    color = frameColor.copy(alpha = 0.12f),
                                    topLeft = Offset(left, top),
                                    size = Size(w, h),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                                drawRoundRect(
                                    color = frameColor,
                                    topLeft = Offset(left, top),
                                    size = Size(w, h),
                                    cornerRadius = CornerRadius(6f, 6f),
                                    style = Stroke(width = 3.5f)
                                )

                                // 4 Corner XY Resize Handles
                                val cornerHandles = listOf(
                                    CanvasDragMode.RESIZE_TOP_LEFT to Offset(left, top),
                                    CanvasDragMode.RESIZE_TOP_RIGHT to Offset(left + w, top),
                                    CanvasDragMode.RESIZE_BOTTOM_LEFT to Offset(left, top + h),
                                    CanvasDragMode.RESIZE_BOTTOM_RIGHT to Offset(left + w, top + h)
                                )
                                cornerHandles.forEach { (handleMode, corner) ->
                                    val active = activeDragMode == handleMode && draggingElementId == id
                                    val handleR = if (active) 9.5f else 7f
                                    drawCircle(color = Color.White, radius = handleR + 2.5f, center = corner)
                                    drawCircle(
                                        color = if (active) Color(0xFFD97706) else Color(0xFF0284C7),
                                        radius = handleR,
                                        center = corner
                                    )
                                }

                                // Left & Right Edge X-Resize Pill Handles
                                val vPillH = (h * 0.42f).coerceIn(10f, 26f)
                                val vPillW = 6f
                                listOf(
                                    CanvasDragMode.RESIZE_LEFT to Offset(left, top + h / 2f),
                                    CanvasDragMode.RESIZE_RIGHT to Offset(left + w, top + h / 2f)
                                ).forEach { (handleMode, center) ->
                                    val active = activeDragMode == handleMode && draggingElementId == id
                                    val pw = if (active) vPillW + 2.5f else vPillW
                                    val ph = if (active) vPillH + 4f else vPillH
                                    drawRoundRect(
                                        color = Color.White,
                                        topLeft = Offset(center.x - pw / 2f - 2f, center.y - ph / 2f - 2f),
                                        size = Size(pw + 4f, ph + 4f),
                                        cornerRadius = CornerRadius(pw, pw)
                                    )
                                    drawRoundRect(
                                        color = if (active) Color(0xFFD97706) else Color(0xFF0284C7),
                                        topLeft = Offset(center.x - pw / 2f, center.y - ph / 2f),
                                        size = Size(pw, ph),
                                        cornerRadius = CornerRadius(pw, pw)
                                    )
                                }

                                // Bottom Edge Y-Scale Pill Handle
                                val hPillW = (w * 0.36f).coerceIn(14f, 32f)
                                val hPillH = 6f
                                val botCenter = Offset(left + w / 2f, top + h)
                                val botActive = activeDragMode == CanvasDragMode.RESIZE_BOTTOM && draggingElementId == id
                                val bw = if (botActive) hPillW + 5f else hPillW
                                val bh = if (botActive) hPillH + 2.5f else hPillH
                                drawRoundRect(
                                    color = Color.White,
                                    topLeft = Offset(botCenter.x - bw / 2f - 2f, botCenter.y - bh / 2f - 2f),
                                    size = Size(bw + 4f, bh + 4f),
                                    cornerRadius = CornerRadius(bh, bh)
                                )
                                drawRoundRect(
                                    color = if (botActive) Color(0xFFD97706) else Color(0xFF0284C7),
                                    topLeft = Offset(botCenter.x - bw / 2f, botCenter.y - bh / 2f),
                                    size = Size(bw, bh),
                                    cornerRadius = CornerRadius(bh, bh)
                                )
                            } else {
                                drawRect(
                                    color = Color(0xFF64748B).copy(alpha = 0.25f),
                                    topLeft = Offset(left, top),
                                    size = Size(w, h),
                                    style = Stroke(width = 1.2f, pathEffect = subtleDash)
                                )
                            }
                        }

                        // Explicit 3-Zone Boundary Dashed Lines & Pill Badges
                        val zoneDash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                        drawLine(
                            color = Color(0xFF059669).copy(alpha = 0.85f),
                            start = Offset(0f, headerY),
                            end = Offset(size.width, headerY),
                            strokeWidth = 2.6f,
                            pathEffect = zoneDash
                        )
                        drawLine(
                            color = Color(0xFFD97706).copy(alpha = 0.85f),
                            start = Offset(0f, footerY),
                            end = Offset(size.width, footerY),
                            strokeWidth = 2.6f,
                            pathEffect = zoneDash
                        )

                        drawIntoCanvas { canvas ->
                            val nc = canvas.nativeCanvas
                            zonePillTextPaint.textSize = (size.width * 0.028f).coerceIn(18f, 26f)

                            fun drawZonePill(label: String, centerY: Float, bgColorInt: Int, alignRight: Boolean = false) {
                                val textW = zonePillTextPaint.measureText(label)
                                val padH = 16f
                                val pillH = zonePillTextPaint.textSize + 12f
                                val pillW = textW + padH * 2f
                                val pillLeft = if (alignRight) {
                                    (size.width - pillW - 10f).coerceAtLeast(10f)
                                } else {
                                    (size.width - pillW) / 2f
                                }
                                val pillTop = (centerY - pillH / 2f).coerceIn(4f, (size.height - pillH - 4f).coerceAtLeast(4f))
                                val pillRect = RectF(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH)
                                zonePillBgPaint.color = bgColorInt
                                nc.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, zonePillBgPaint)
                                val fm = zonePillTextPaint.fontMetrics
                                val baseline = pillRect.centerY() - (fm.ascent + fm.descent) / 2f
                                nc.drawText(label, pillRect.centerX(), baseline, zonePillTextPaint)
                            }

                            drawZonePill(
                                label = "HEADER",
                                centerY = 18f,
                                bgColorInt = android.graphics.Color.argb(215, 37, 99, 235),
                                alignRight = true
                            )
                            drawZonePill(
                                label = "▼ BATAS MIDDLE (Melar Otomatis ↓)",
                                centerY = headerY,
                                bgColorInt = android.graphics.Color.argb(228, 5, 150, 105)
                            )
                            drawZonePill(
                                label = "▼ BATAS FOOTER (Terdorong Otomatis ↓)",
                                centerY = footerY,
                                bgColorInt = android.graphics.Color.argb(228, 217, 119, 6)
                            )
                        }

                        // Magnetic Snap Guides
                        val guideDash = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                        activeGuideX?.let { gx ->
                            val px = gx * size.width
                            drawLine(
                                color = Color(0xFFF59E0B),
                                start = Offset(px, 0f),
                                end = Offset(px, size.height),
                                strokeWidth = 2.5f,
                                pathEffect = guideDash
                            )
                        }
                        activeGuideGlobalY?.let { gy ->
                            val py = gy * sy
                            drawLine(
                                color = Color(0xFFF59E0B),
                                start = Offset(0f, py),
                                end = Offset(size.width, py),
                                strokeWidth = 2.5f,
                                pathEffect = guideDash
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoneLegendBadge(label: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}

private fun zoneOriginY(zone: ReceiptSectionZone, headerBoundaryY: Float, footerBoundaryY: Float): Float =
    when (zone) {
        ReceiptSectionZone.HEADER -> 0f
        ReceiptSectionZone.MIDDLE -> headerBoundaryY + 12f
        ReceiptSectionZone.FOOTER -> footerBoundaryY + 12f
    }

/**
 * Checks whether a touch position (in canvas screen pixels) hits one of the 7 resize handles
 * (4 corners for XY resize, Left/Right midpoints for X resize, Bottom midpoint for Y scale).
 */
private fun hitTestResizeHandle(
    touchPx: Offset,
    docRect: RectF,
    scaleX: Float,
    scaleY: Float,
    cornerRadiusPx: Float,
    edgeRadiusPx: Float
): CanvasDragMode? {
    val left = docRect.left * scaleX
    val top = docRect.top * scaleY
    val right = docRect.right * scaleX
    val bottom = docRect.bottom * scaleY
    val midX = (left + right) / 2f
    val midY = (top + bottom) / 2f

    // 1. Check 4 corner handles first
    val corners = listOf(
        CanvasDragMode.RESIZE_TOP_LEFT to Offset(left, top),
        CanvasDragMode.RESIZE_TOP_RIGHT to Offset(right, top),
        CanvasDragMode.RESIZE_BOTTOM_LEFT to Offset(left, bottom),
        CanvasDragMode.RESIZE_BOTTOM_RIGHT to Offset(right, bottom)
    )
    var bestCorner: CanvasDragMode? = null
    var bestCornerDist = cornerRadiusPx
    for ((mode, pt) in corners) {
        val d = hypot(touchPx.x - pt.x, touchPx.y - pt.y)
        if (d <= bestCornerDist) {
            bestCornerDist = d
            bestCorner = mode
        }
    }
    if (bestCorner != null) return bestCorner

    // 2. Check Left / Right / Bottom edge midpoints (avoid stealing dead-center move drag on tiny elements)
    val distFromCenter = hypot(touchPx.x - midX, touchPx.y - midY)
    val edges = listOf(
        CanvasDragMode.RESIZE_LEFT to Offset(left, midY),
        CanvasDragMode.RESIZE_RIGHT to Offset(right, midY),
        CanvasDragMode.RESIZE_BOTTOM to Offset(midX, bottom)
    )
    var bestEdge: CanvasDragMode? = null
    var bestEdgeDist = edgeRadiusPx
    for ((mode, pt) in edges) {
        val d = hypot(touchPx.x - pt.x, touchPx.y - pt.y)
        if (d <= bestEdgeDist && d < distFromCenter) {
            bestEdgeDist = d
            bestEdge = mode
        }
    }
    return bestEdge
}

private fun LayoutCoordinates.unclippedWindowRect(): Rect {
    val pos = positionInWindow()
    return Rect(pos.x, pos.y, pos.x + size.width.toFloat(), pos.y + size.height.toFloat())
}

private fun hitTestElement(
    docX: Float,
    docY: Float,
    elements: List<ReceiptCanvasElement>,
    bounds: Map<String, RectF>
): String? {
    val candidates = elements
        .filter { it.visible }
        .sortedByDescending { it.zOrder }
    for (el in candidates) {
        val rect = bounds[el.id] ?: continue
        val expanded = RectF(rect.left - 10f, rect.top - 10f, rect.right + 10f, rect.bottom + 10f)
        if (expanded.contains(docX, docY)) {
            return el.id
        }
    }
    return null
}
