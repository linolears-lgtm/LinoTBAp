package com.example.ui.screens.receiptdesign

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.ExpandMore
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BusinessProfile
import com.example.data.model.ReceiptCanvasElement
import com.example.data.model.ReceiptDesignConfig
import com.example.data.model.ReceiptDesignPreset
import com.example.data.model.ReceiptSectionZone
import com.example.data.model.ReceiptThemeMode
import com.example.util.ReceiptCanvasRenderer
import com.example.util.ReceiptDocumentPayload
import com.example.util.ReceiptSampleMode
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Interactive WYSIWYG 3-Zone (HEADER / MIDDLE Auto-Expand / FOOTER Auto-Push) X/Y Receipt Canvas
 * with tap selection, cross-zone free-form drag placement, magnetic snap guides, live sample
 * switching (Hasil Bumi & Mode Toko), many-item elastic stress-test toggle, Undo, and Auto-Tidy.
 */
@Composable
fun ReceiptCanvasStage(
    preset: ReceiptDesignPreset,
    businessProfile: BusinessProfile,
    sampleMode: ReceiptSampleMode,
    manyItemsSimulation: Boolean,
    selectedElementId: String?,
    snapToGrid: Boolean,
    canUndo: Boolean,
    onSampleModeChange: (ReceiptSampleMode) -> Unit,
    onToggleManyItems: () -> Unit,
    onSelectElement: (String?) -> Unit,
    onDragStartSnapshot: () -> Unit,
    onMoveElement: (elementId: String, newZone: ReceiptSectionZone, newXPercent: Float, newYUnits: Float) -> Unit,
    onToggleSnap: () -> Unit,
    onUndo: () -> Unit,
    onAutoTidy: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val payload = remember(sampleMode, businessProfile, manyItemsSimulation) {
        ReceiptDocumentPayload.samplePayload(
            mode = sampleMode,
            profile = businessProfile,
            manyItemsSimulation = manyItemsSimulation
        )
    }

    val rendered = remember(preset, payload) {
        ReceiptCanvasRenderer.render(
            payload = payload,
            preset = preset,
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
    var dragAccumulatedX by remember { mutableFloatStateOf(0f) }
    var dragAccumulatedY by remember { mutableFloatStateOf(0f) }
    var dragStartXPercent by remember { mutableFloatStateOf(0f) }
    var dragStartGlobalTopY by remember { mutableFloatStateOf(0f) }
    var lastDraggedZone by remember { mutableStateOf<ReceiptSectionZone?>(null) }

    val latestPreset by rememberUpdatedState(preset)
    val latestRendered by rememberUpdatedState(rendered)
    val latestSnap by rememberUpdatedState(snapToGrid)
    val latestSelectedId by rememberUpdatedState(selectedElementId)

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
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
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
            modifier = Modifier.fillMaxWidth()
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
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    val hintText = if (selectedElement != null) {
                        "[${selectedElement.zone.label.uppercase()}] ${selectedElement.type.tokenTag} X:${(selectedElement.xPercent * 100).roundToInt()}% Y:${selectedElement.yUnits.roundToInt()}"
                    } else {
                        "Seret elemen bebas lintas Header / Middle / Footer"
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

                Box(
                    modifier = Modifier
                        .width(maxCanvasW)
                        .height(targetHeightDp)
                        .shadow(8.dp, RoundedCornerShape(8.dp))
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .testTag("receipt_interactive_canvas")
                        .pointerInput(scaleX, scaleY) {
                            detectTapGestures { offset ->
                                val docX = offset.x / scaleX
                                val docY = offset.y / scaleY
                                val hitId = hitTestElement(
                                    docX = docX,
                                    docY = docY,
                                    elements = latestPreset.config.elements,
                                    bounds = latestRendered.elementBounds
                                )
                                onSelectElement(hitId)
                            }
                        }
                        .pointerInput(scaleX, scaleY) {
                            detectDragGestures(
                                onDragStart = { startOffset ->
                                    val docX = startOffset.x / scaleX
                                    val docY = startOffset.y / scaleY
                                    val hitId = hitTestElement(
                                        docX = docX,
                                        docY = docY,
                                        elements = latestPreset.config.elements,
                                        bounds = latestRendered.elementBounds
                                    ) ?: latestSelectedId
                                    val targetEl = latestPreset.config.elements.firstOrNull { it.id == hitId }
                                    if (targetEl != null) {
                                        onSelectElement(targetEl.id)
                                        onDragStartSnapshot()
                                        draggingElementId = targetEl.id
                                        dragStartXPercent = targetEl.xPercent
                                        dragStartGlobalTopY = latestRendered.elementBounds[targetEl.id]?.top
                                            ?: (zoneOriginY(targetEl.zone, latestRendered.headerBoundaryY, latestRendered.footerBoundaryY) + targetEl.yUnits)
                                        lastDraggedZone = targetEl.zone
                                        dragAccumulatedX = 0f
                                        dragAccumulatedY = 0f
                                    }
                                },
                                onDragEnd = {
                                    draggingElementId = null
                                    activeGuideX = null
                                    activeGuideGlobalY = null
                                    lastDraggedZone = null
                                },
                                onDragCancel = {
                                    draggingElementId = null
                                    activeGuideX = null
                                    activeGuideGlobalY = null
                                    lastDraggedZone = null
                                },
                                onDrag = { change, dragAmount ->
                                    val id = draggingElementId ?: return@detectDragGestures
                                    val targetEl = latestPreset.config.elements.firstOrNull { it.id == id }
                                        ?: return@detectDragGestures
                                    change.consume()

                                    dragAccumulatedX += dragAmount.x / scaleX
                                    dragAccumulatedY += dragAmount.y / scaleY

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

                                    onMoveElement(id, targetZone, snappedX, snappedLocalY)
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

                    // Interactive 3-Zone Boundary Guides, Selection Bounding Boxes & Magnetic Snap Guides
                    // (Editor overlay only — never burned into exported PNGs!)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val sx = size.width / rendered.widthPx
                        val sy = size.height / rendered.totalHeightPx

                        val headerY = (rendered.headerBoundaryY * sy).coerceIn(0f, size.height)
                        val footerY = (rendered.footerBoundaryY * sy).coerceIn(headerY, size.height)

                        // Left-edge zone accent rails (3px wide) so users instantly see Header / Middle / Footer span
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
                                drawRoundRect(
                                    color = Color(0xFF0EA5E9).copy(alpha = 0.12f),
                                    topLeft = Offset(left, top),
                                    size = Size(w, h),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                                drawRoundRect(
                                    color = Color(0xFF0284C7),
                                    topLeft = Offset(left, top),
                                    size = Size(w, h),
                                    cornerRadius = CornerRadius(6f, 6f),
                                    style = Stroke(width = 3.5f)
                                )
                                val handleR = 6f
                                listOf(
                                    Offset(left, top),
                                    Offset(left + w, top),
                                    Offset(left, top + h),
                                    Offset(left + w, top + h)
                                ).forEach { corner ->
                                    drawCircle(color = Color.White, radius = handleR + 2f, center = corner)
                                    drawCircle(color = Color(0xFF0284C7), radius = handleR, center = corner)
                                }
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
