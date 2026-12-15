package com.example.ui.screens.layoutstudio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppWidgetRegistry
import com.example.data.model.MenuFieldRegistry
import com.example.data.model.MenuFieldSpec
import com.example.data.model.MenuLayoutScope
import com.example.data.model.MenuLayoutSpec
import com.example.data.model.WidgetHostTarget
import com.example.data.model.WorkspaceLayoutConfig
import kotlin.math.roundToInt

/**
 * Free 2D-draggable (up, down, left, right) floating live miniature preview overlay
 * for Pengaturan -> Tata Letak. Updates in real time as the user edits Dashboard widgets
 * or Menu fields/sizes/side-by-side layout/custom labels/default multi-choices.
 */
@Composable
fun LayoutFloatingPreviewOverlay(
    draftConfig: WorkspaceLayoutConfig,
    isMenuMode: Boolean,
    activeDashboardHost: WidgetHostTarget,
    activeMenuScope: MenuLayoutScope,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var minimized by rememberSaveable { mutableStateOf(false) }
    var enlarged by rememberSaveable { mutableStateOf(false) }

    var containerW by remember { mutableFloatStateOf(0f) }
    var containerH by remember { mutableFloatStateOf(0f) }
    var cardW by remember { mutableFloatStateOf(0f) }
    var cardH by remember { mutableFloatStateOf(0f) }

    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var hasInitializedPos by remember { mutableStateOf(false) }

    val edgePadPx = with(density) { 8.dp.toPx() }
    val bottomClearPx = with(density) { 78.dp.toPx() }
    val maxX = (containerW - cardW - edgePadPx).coerceAtLeast(edgePadPx)
    val maxY = (containerH - cardH - bottomClearPx).coerceAtLeast(edgePadPx)

    LaunchedEffect(containerW, containerH, cardW, cardH) {
        if (containerW > cardW + edgePadPx && containerH > cardH + bottomClearPx) {
            if (!hasInitializedPos) {
                offsetX = maxX
                offsetY = maxY
                hasInitializedPos = true
            } else {
                offsetX = offsetX.coerceIn(edgePadPx, maxX)
                offsetY = offsetY.coerceIn(edgePadPx, maxY)
            }
        }
    }

    val clampedX = if (!hasInitializedPos) maxX else offsetX.coerceIn(edgePadPx, maxX)
    val clampedY = if (!hasInitializedPos) maxY else offsetY.coerceIn(edgePadPx, maxY)

    val cardWidthDp = when {
        minimized -> 142.dp
        enlarged -> 252.dp
        else -> 196.dp
    }
    val viewportHeightDp = if (enlarged) 246.dp else 174.dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged {
                containerW = it.width.toFloat()
                containerH = it.height.toFloat()
            }
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)),
            modifier = Modifier
                .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                .width(cardWidthDp)
                .onSizeChanged {
                    cardW = it.width.toFloat()
                    cardH = it.height.toFloat()
                }
                .shadow(12.dp, RoundedCornerShape(14.dp))
                .testTag("layout_floating_2d_preview")
                .pointerInput(edgePadPx, maxX, maxY) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val curX = if (!hasInitializedPos) maxX else offsetX
                        val curY = if (!hasInitializedPos) maxY else offsetY
                        hasInitializedPos = true
                        offsetX = (curX + dragAmount.x).coerceIn(edgePadPx, maxX)
                        offsetY = (curY + dragAmount.y).coerceIn(edgePadPx, maxY)
                    }
                }
        ) {
            if (minimized) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { minimized = false }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenWith,
                        contentDescription = "Geser 4 arah",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Icon(
                        imageVector = Icons.Filled.Visibility,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Preview",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    // Header drag bar (4-way draggable)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.OpenWith,
                                contentDescription = "Geser atas bawah kiri kanan",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isMenuMode) activeMenuScope.title else activeDashboardHost.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { enlarged = !enlarged },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = if (enlarged) Icons.Filled.CloseFullscreen else Icons.Filled.OpenInFull,
                                    contentDescription = if (enlarged) "Perkecil ukuran" else "Perbesar ukuran",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            IconButton(
                                onClick = { minimized = true },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Visibility,
                                    contentDescription = "Lipat preview",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    // Live Miniature Viewport
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(viewportHeightDp)
                    ) {
                        if (isMenuMode) {
                            MiniMenuLivePreview(
                                spec = draftConfig.menuSpec(activeMenuScope),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(6.dp)
                            )
                        } else {
                            MiniDashboardLivePreview(
                                draftConfig = draftConfig,
                                host = activeDashboardHost,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniDashboardLivePreview(
    draftConfig: WorkspaceLayoutConfig,
    host: WidgetHostTarget,
    modifier: Modifier = Modifier
) {
    val visible = remember(draftConfig, host) {
        draftConfig.visibleWidgetsForHost(host)
    }
    val rows = remember(visible) {
        WorkspaceLayoutConfig.chunkIntoGridRows(visible)
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (rows.isEmpty()) {
            Text(
                text = "Semua widget disembunyikan",
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    row.forEach { w ->
                        val meta = AppWidgetRegistry.find(w.widgetId)
                        val h = (20f * w.sizeScale.factor).dp
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f),
                            border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .weight(w.span.units.toFloat())
                                .heightIn(min = h)
                        ) {
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = meta?.title ?: w.widgetId,
                                    fontSize = (7.5f * w.sizeScale.factor).coerceIn(6.5f, 10f).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MiniMenuLivePreview(
    spec: MenuLayoutSpec,
    modifier: Modifier = Modifier
) {
    val rows = remember(spec) { spec.groupFieldsIntoRows() }
    val gapDp = (4f * spec.paddingFactor).dp
    val fontFactor = spec.safeFontScale

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(gapDp)
    ) {
        // Show compact grid indicator for grid-based menus (Nota 30/300, POS, Buku Besar)
        if (spec.scope.supportsGridColumns) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                repeat(spec.gridColumns.coerceIn(1, 5)) { i ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height((16f * spec.paddingFactor).dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f))
                    ) {
                        Text(
                            text = "#${i + 1}",
                            fontSize = (7.5f * fontFactor).sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        // Dynamic rows reflecting order, hide/show, hideLabel, rename, widthPercent, sameRowAsPrev, and defaults!
        rows.forEach { rowFields ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                rowFields.forEach { field ->
                    val weight = if (rowFields.size == 1) {
                        // Single item on row: reflect narrowed widthPercent visually!
                        field.safeWidthPercent
                    } else {
                        field.safeWidthPercent
                    }
                    MiniMenuFieldBox(
                        spec = spec,
                        field = field,
                        fontFactor = fontFactor,
                        modifier = Modifier.weight(weight)
                    )
                }
                if (rowFields.size == 1 && rowFields.first().safeWidthPercent < 0.96f) {
                    val remaining = (1f - rowFields.first().safeWidthPercent).coerceAtLeast(0.05f)
                    Box(modifier = Modifier.weight(remaining))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MiniMenuFieldBox(
    spec: MenuLayoutSpec,
    field: MenuFieldSpec,
    fontFactor: Float,
    modifier: Modifier = Modifier
) {
    val label = spec.resolvedLabel(field.fieldId)
    val secondaryLabel = spec.resolvedSecondaryLabel(field.fieldId)
    val meta = MenuFieldRegistry.findField(field.fieldId)
    val isDualChip = field.fieldId == MenuFieldRegistry.EC_MODE_SELECTOR ||
        field.fieldId == MenuFieldRegistry.EC_DEDUCTION ||
        field.fieldId == MenuFieldRegistry.NT_DEDUCTION
    val isRounding = field.fieldId == MenuFieldRegistry.EC_ROUNDING ||
        field.fieldId == MenuFieldRegistry.NT_ROUNDING ||
        field.fieldId == MenuFieldRegistry.POS_ROUNDING

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 5.dp, vertical = (4f * spec.paddingFactor).dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            when {
                isDualChip -> {
                    val defaultVal = when (field.fieldId) {
                        MenuFieldRegistry.EC_MODE_SELECTOR -> spec.defaultChoice(MenuFieldRegistry.EC_DEFAULT_MEMBER_MODE)
                        MenuFieldRegistry.EC_DEDUCTION -> spec.defaultChoice(MenuFieldRegistry.EC_DEFAULT_DEDUCTION)
                        else -> spec.defaultChoice(MenuFieldRegistry.NT_DEFAULT_DEDUCTION)
                    }
                    val firstSelected = defaultVal == "MEMBER" || defaultVal == "PERCENT"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        MiniChoicePill(
                            text = if (field.hideLabel) "●" else label.ifBlank { meta?.defaultLabel.orEmpty() },
                            selected = firstSelected,
                            fontFactor = fontFactor,
                            modifier = Modifier.weight(1f)
                        )
                        MiniChoicePill(
                            text = if (field.hideLabel) "○" else secondaryLabel.ifBlank { meta?.defaultSecondaryLabel.orEmpty() },
                            selected = !firstSelected,
                            fontFactor = fontFactor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                isRounding -> {
                    val defRound = when (field.fieldId) {
                        MenuFieldRegistry.EC_ROUNDING -> spec.defaultChoice(MenuFieldRegistry.EC_DEFAULT_ROUNDING)
                        MenuFieldRegistry.NT_ROUNDING -> spec.defaultChoice(MenuFieldRegistry.NT_DEFAULT_ROUNDING)
                        else -> "NONE"
                    }
                    if (!field.hideLabel && label.isNotBlank()) {
                        Text(
                            text = label,
                            fontSize = (6.8f * fontFactor).sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        MiniChoicePill(text = "Asli", selected = defRound == "NONE", fontFactor = fontFactor)
                        MiniChoicePill(text = "↓Bwh", selected = defRound == "DOWN", fontFactor = fontFactor)
                        MiniChoicePill(text = "↑Ats", selected = defRound == "UP", fontFactor = fontFactor)
                    }
                }

                else -> {
                    if (!field.hideLabel && label.isNotBlank()) {
                        Text(
                            text = label,
                            fontSize = (7f * fontFactor).sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((11f * spec.safeButtonScale).dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniChoicePill(
    text: String,
    selected: Boolean,
    fontFactor: Float,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            fontSize = (6.8f * fontFactor).sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
