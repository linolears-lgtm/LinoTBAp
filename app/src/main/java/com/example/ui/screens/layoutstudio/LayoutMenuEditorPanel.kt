package com.example.ui.screens.layoutstudio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.LayoutDensity
import com.example.data.model.MenuFieldRegistry
import com.example.data.model.MenuFieldSpec
import com.example.data.model.MenuLayoutScope
import com.example.data.model.MenuLayoutSpec
import com.example.data.model.WorkspaceLayoutConfig
import kotlin.math.roundToInt

private enum class MenuEditorSectionTab(val label: String) {
    FIELDS("Kolom & Elemen"),
    DEFAULTS("Pilihan Default"),
    SCALE("Ukuran & Skala")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LayoutMenuEditorPanel(
    draftConfig: WorkspaceLayoutConfig,
    selectedScope: MenuLayoutScope,
    onSelectedScopeChanged: (MenuLayoutScope) -> Unit,
    onConfigChanged: (WorkspaceLayoutConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val spec = draftConfig.menuSpec(selectedScope)
    val (wA, wB, wC) = spec.normalizedWeights()
    var activeSectionTab by rememberSaveable { mutableIntStateOf(0) }
    var expandedFieldId by remember(selectedScope) {
        mutableStateOf(spec.orderedFields().firstOrNull()?.fieldId.orEmpty())
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Pilih Menu / Layar yang Ingin Dikustomisasi",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MenuLayoutScope.entries.forEach { scope ->
                val selected = selectedScope == scope
                FilterChip(
                    selected = selected,
                    onClick = { onSelectedScopeChanged(scope) },
                    label = {
                        Column(modifier = Modifier.padding(vertical = 2.dp)) {
                            Text(
                                text = scope.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                            Text(
                                text = scope.modeBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("layout_menu_scope_${scope.name.lowercase()}")
                )
            }
        }

        // Menu Header Summary + Quick Actions
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedScope.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = selectedScope.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = {
                            onConfigChanged(
                                draftConfig.withMenuUpdated(selectedScope) {
                                    MenuLayoutSpec(scope = selectedScope)
                                }
                            )
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RestartAlt,
                            contentDescription = "Reset menu ini",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset")
                    }
                }

                // Instant 1-tap side-by-side layout preset for Nota Eceran & Nota Timbang
                if (selectedScope == MenuLayoutScope.NOTA_ECERAN) {
                    OutlinedButton(
                        onClick = {
                            onConfigChanged(
                                draftConfig.withMenuUpdated(MenuLayoutScope.NOTA_ECERAN) { cur ->
                                    cur
                                        .withFieldUpdated(MenuFieldRegistry.EC_SELLER_NAME) {
                                            it.copy(widthPercent = 0.50f, sameRowAsPrev = false)
                                        }
                                        .withFieldUpdated(MenuFieldRegistry.EC_COMMODITY) {
                                            it.copy(widthPercent = 0.50f, sameRowAsPrev = true)
                                        }
                                        .withFieldUpdated(MenuFieldRegistry.EC_PRICE_PER_KG) {
                                            it.copy(widthPercent = 0.48f, sameRowAsPrev = false)
                                        }
                                        .withFieldUpdated(MenuFieldRegistry.EC_ROUNDING) {
                                            it.copy(widthPercent = 0.52f, sameRowAsPrev = true)
                                        }
                                }
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("layout_eceran_compact_side_by_side_preset")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Terapkan Susunan Ringkas (Penjual+Barang & Harga+Pembulatan Sejajar)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2
                        )
                    }
                }

                // Sub-tabs inside Selected Menu Editor
                SecondaryTabRow(
                    selectedTabIndex = activeSectionTab,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                ) {
                    MenuEditorSectionTab.entries.forEachIndexed { idx, tab ->
                        Tab(
                            selected = activeSectionTab == idx,
                            onClick = { activeSectionTab = idx },
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .testTag("layout_menu_inner_tab_${tab.name.lowercase()}"),
                            text = {
                                Text(
                                    text = tab.label,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (activeSectionTab == idx) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }

                when (MenuEditorSectionTab.entries.getOrElse(activeSectionTab) { MenuEditorSectionTab.FIELDS }) {
                    MenuEditorSectionTab.FIELDS -> {
                        val orderedFields = remember(spec) { spec.orderedFields() }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Ketuk tiap kolom untuk atur posisi berdampingan, lebar %, sembunyikan, atau ubah teks label.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            orderedFields.forEachIndexed { idx, field ->
                                val meta = MenuFieldRegistry.findField(field.fieldId) ?: return@forEachIndexed
                                val isExpanded = expandedFieldId == field.fieldId
                                val canInline = idx > 0 && meta.supportsInline

                                MenuFieldCustomizationCard(
                                    index = idx,
                                    totalCount = orderedFields.size,
                                    field = field,
                                    defaultLabel = meta.defaultLabel,
                                    defaultSecondaryLabel = meta.defaultSecondaryLabel,
                                    sectionLabel = meta.sectionLabel,
                                    supportsHide = meta.supportsHide,
                                    supportsHideLabel = meta.supportsHideLabel,
                                    supportsRename = meta.supportsRename,
                                    canInline = canInline,
                                    expanded = isExpanded,
                                    onToggleExpand = {
                                        expandedFieldId = if (isExpanded) "" else field.fieldId
                                    },
                                    onMoveUp = {
                                        onConfigChanged(
                                            draftConfig.withMenuUpdated(selectedScope) {
                                                it.withFieldMoved(field.fieldId, -1)
                                            }
                                        )
                                    },
                                    onMoveDown = {
                                        onConfigChanged(
                                            draftConfig.withMenuUpdated(selectedScope) {
                                                it.withFieldMoved(field.fieldId, +1)
                                            }
                                        )
                                    },
                                    onUpdate = { transform ->
                                        onConfigChanged(
                                            draftConfig.withMenuUpdated(selectedScope) {
                                                it.withFieldUpdated(field.fieldId, transform)
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    }

                    MenuEditorSectionTab.DEFAULTS -> {
                        val choices = remember(selectedScope) { MenuFieldRegistry.choicesFor(selectedScope) }
                        if (choices.isEmpty()) {
                            Text(
                                text = "Tidak ada pilihan multi-choice khusus untuk menu ini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = "Atur pilihan multi-choice yang otomatis terpilih saat membuka ${selectedScope.title}:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                choices.forEach { choiceMeta ->
                                    val currentVal = spec.defaultChoice(choiceMeta.key)
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = choiceMeta.title,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = choiceMeta.subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                choiceMeta.options.forEach { opt ->
                                                    FilterChip(
                                                        selected = currentVal == opt.value,
                                                        onClick = {
                                                            onConfigChanged(
                                                                draftConfig.withMenuUpdated(selectedScope) {
                                                                    it.withDefaultChoice(choiceMeta.key, opt.value)
                                                                }
                                                            )
                                                        },
                                                        label = { Text(opt.label, fontSize = 12.sp) },
                                                        modifier = Modifier.testTag(
                                                            "layout_default_${choiceMeta.key}_${opt.value.lowercase()}"
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    MenuEditorSectionTab.SCALE -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // Live 3-Column Proportion Strip
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                    .padding(6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(wA)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                        .padding(horizontal = 8.dp, vertical = (8f * spec.paddingFactor).dp)
                                ) {
                                    Text(
                                        text = "${selectedScope.colALabel} ${(wA * 100).roundToInt()}%",
                                        fontSize = (11f * spec.safeFontScale).sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(wB)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.secondaryContainer)
                                        .padding(horizontal = 8.dp, vertical = (8f * spec.paddingFactor).dp)
                                ) {
                                    Text(
                                        text = "${selectedScope.colBLabel} ${(wB * 100).roundToInt()}%",
                                        fontSize = (11f * spec.safeFontScale).sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(wC)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.tertiaryContainer)
                                        .padding(horizontal = 8.dp, vertical = (8f * spec.paddingFactor).dp)
                                ) {
                                    Text(
                                        text = "${selectedScope.colCLabel} ${(wC * 100).roundToInt()}%",
                                        fontSize = (11f * spec.safeFontScale).sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (selectedScope.supportsGridColumns) {
                                Text(
                                    text = "Jumlah Kolom Grid (${spec.gridColumns} kolom)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    (selectedScope.minGridColumns..selectedScope.maxGridColumns).forEach { col ->
                                        FilterChip(
                                            selected = spec.gridColumns == col,
                                            onClick = {
                                                onConfigChanged(
                                                    draftConfig.withMenuUpdated(selectedScope) {
                                                        it.copy(gridColumns = col)
                                                    }
                                                )
                                            },
                                            label = { Text("$col Kol") },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 44.dp)
                                        )
                                    }
                                }
                                HorizontalDivider()
                            }

                            Text(
                                text = "Kerapatan Baris & Padding",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LayoutDensity.entries.forEach { den ->
                                    FilterChip(
                                        selected = spec.rowDensity == den,
                                        onClick = {
                                            onConfigChanged(
                                                draftConfig.withMenuUpdated(selectedScope) {
                                                    it.copy(rowDensity = den)
                                                }
                                            )
                                        },
                                        label = { Text(den.label) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 44.dp)
                                    )
                                }
                            }

                            HorizontalDivider()

                            LayoutSliderRow(
                                label = "Skala Ukuran Teks & Angka",
                                valueText = "${(spec.safeFontScale * 100).roundToInt()}%",
                                value = spec.safeFontScale,
                                valueRange = 0.85f..1.30f,
                                onValueChange = { v ->
                                    onConfigChanged(
                                        draftConfig.withMenuUpdated(selectedScope) { it.copy(fontScale = v) }
                                    )
                                }
                            )

                            LayoutSliderRow(
                                label = "Skala Ukuran Tombol & Input",
                                valueText = "${(spec.safeButtonScale * 100).roundToInt()}%",
                                value = spec.safeButtonScale,
                                valueRange = 0.85f..1.30f,
                                onValueChange = { v ->
                                    onConfigChanged(
                                        draftConfig.withMenuUpdated(selectedScope) { it.copy(buttonScale = v) }
                                    )
                                }
                            )

                            HorizontalDivider()

                            LayoutSliderRow(
                                label = "Kolom 1: ${selectedScope.colALabel}",
                                valueText = "${(wA * 100).roundToInt()}%",
                                value = spec.colWeightPrimary,
                                valueRange = 0.22f..0.68f,
                                onValueChange = { v ->
                                    onConfigChanged(
                                        draftConfig.withMenuUpdated(selectedScope) { it.copy(colWeightPrimary = v) }
                                    )
                                }
                            )

                            LayoutSliderRow(
                                label = "Kolom 2: ${selectedScope.colBLabel}",
                                valueText = "${(wB * 100).roundToInt()}%",
                                value = spec.colWeightSecondary,
                                valueRange = 0.14f..0.48f,
                                onValueChange = { v ->
                                    onConfigChanged(
                                        draftConfig.withMenuUpdated(selectedScope) { it.copy(colWeightSecondary = v) }
                                    )
                                }
                            )

                            LayoutSliderRow(
                                label = "Kolom 3: ${selectedScope.colCLabel}",
                                valueText = "${(wC * 100).roundToInt()}%",
                                value = spec.colWeightTertiary,
                                valueRange = 0.14f..0.48f,
                                onValueChange = { v ->
                                    onConfigChanged(
                                        draftConfig.withMenuUpdated(selectedScope) { it.copy(colWeightTertiary = v) }
                                    )
                                }
                            )

                            if (selectedScope.supportsSplitRatio) {
                                HorizontalDivider()
                                LayoutSliderRow(
                                    label = "Rasio Panel Kiri di Tablet (Split-Pane)",
                                    valueText = "${(spec.safeSplitRatio * 100).roundToInt()}% / ${((1f - spec.safeSplitRatio) * 100).roundToInt()}%",
                                    value = spec.safeSplitRatio,
                                    valueRange = 0.35f..0.65f,
                                    onValueChange = { v ->
                                        onConfigChanged(
                                            draftConfig.withMenuUpdated(selectedScope) { it.copy(splitPaneRatio = v) }
                                        )
                                    }
                                )
                            }

                            HorizontalDivider()

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Tampilkan Ringkasan di Atas",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (spec.summaryOnTop) {
                                            "Kartu ringkasan tampil di bagian atas daftar"
                                        } else {
                                            "Kartu ringkasan dipindah ke bagian bawah"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = spec.summaryOnTop,
                                    onCheckedChange = { top ->
                                        onConfigChanged(
                                            draftConfig.withMenuUpdated(selectedScope) { it.copy(summaryOnTop = top) }
                                        )
                                    },
                                    modifier = Modifier.testTag("layout_menu_summary_top_switch")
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
private fun MenuFieldCustomizationCard(
    index: Int,
    totalCount: Int,
    field: MenuFieldSpec,
    defaultLabel: String,
    defaultSecondaryLabel: String,
    sectionLabel: String,
    supportsHide: Boolean,
    supportsHideLabel: Boolean,
    supportsRename: Boolean,
    canInline: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onUpdate: ((MenuFieldSpec) -> MenuFieldSpec) -> Unit
) {
    val effectiveLabel = if (field.hideLabel) {
        "$defaultLabel (teks disembunyikan)"
    } else {
        field.customLabel.ifBlank { defaultLabel }
    }
    val statusBadges = buildList {
        add(sectionLabel)
        add("W:${(field.safeWidthPercent * 100).roundToInt()}%")
        if (field.sameRowAsPrev && canInline) add("↳ Sejajar")
        if (!field.visible) add("Disembunyikan")
        if (field.hideLabel) add("Tanpa Teks")
    }.joinToString(" • ")

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (!field.visible) {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        } else if (expanded) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (expanded) 1.5.dp else 1.dp,
            color = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("layout_field_card_${field.fieldId}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Compact summary header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (field.sameRowAsPrev && canInline) Icons.Filled.ViewColumn else Icons.Filled.Tune,
                    contentDescription = null,
                    tint = if (field.visible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = effectiveLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (field.visible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = statusBadges,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Quick reorder & visibility buttons
                IconButton(
                    onClick = onMoveUp,
                    enabled = index > 0,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Naikkan", modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = index < totalCount - 1,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Filled.ArrowDownward, contentDescription = "Turunkan", modifier = Modifier.size(16.dp))
                }
                if (supportsHide) {
                    IconButton(
                        onClick = { onUpdate { it.copy(visible = !it.visible) } },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = if (field.visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                            contentDescription = if (field.visible) "Sembunyikan" else "Tampilkan",
                            tint = if (field.visible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Expanded detailed controls (side-by-side, width %, hide label, custom text)
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (canInline) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Taruh Berdampingan (Samping Atas)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Gabung 1 baris dengan elemen tepat di atasnya",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = field.sameRowAsPrev,
                                onCheckedChange = { inline ->
                                    onUpdate { cur ->
                                        cur.copy(
                                            sameRowAsPrev = inline,
                                            widthPercent = if (inline && cur.widthPercent >= 0.90f) 0.50f else cur.widthPercent
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("layout_field_inline_${field.fieldId}")
                            )
                        }
                    }

                    // Width size presets + fine slider
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Ukuran Lebar Kolom (${(field.safeWidthPercent * 100).roundToInt()}%)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                0.35f to "Kecil (35%)",
                                0.50f to "½ Baris (50%)",
                                0.65f to "Sedang (65%)",
                                1.00f to "Penuh (100%)"
                            ).forEach { (pct, chipLabel) ->
                                FilterChip(
                                    selected = kotlin.math.abs(field.safeWidthPercent - pct) < 0.04f,
                                    onClick = { onUpdate { it.copy(widthPercent = pct) } },
                                    label = { Text(chipLabel, fontSize = 11.sp) }
                                )
                            }
                        }
                        Slider(
                            value = field.safeWidthPercent,
                            onValueChange = { v -> onUpdate { it.copy(widthPercent = v) } },
                            valueRange = 0.28f..1.0f
                        )
                    }

                    if (supportsHideLabel) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Sembunyikan Teks Label / Keterangan",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Hemat ruang tampilan dengan menyembunyikan teks judul/info",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = field.hideLabel,
                                onCheckedChange = { hl -> onUpdate { it.copy(hideLabel = hl) } },
                                modifier = Modifier.testTag("layout_field_hidelabel_${field.fieldId}")
                            )
                        }
                    }

                    if (supportsRename && !field.hideLabel) {
                        OutlinedTextField(
                            value = field.customLabel,
                            onValueChange = { txt -> onUpdate { it.copy(customLabel = txt.take(48)) } },
                            label = { Text("Ubah Teks Label (Bawaan: $defaultLabel)") },
                            placeholder = { Text(defaultLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("layout_field_rename_${field.fieldId}")
                        )

                        if (defaultSecondaryLabel.isNotBlank()) {
                            OutlinedTextField(
                                value = field.customSecondaryLabel,
                                onValueChange = { txt -> onUpdate { it.copy(customSecondaryLabel = txt.take(48)) } },
                                label = { Text("Ubah Teks Pilihan 2 (Bawaan: $defaultSecondaryLabel)") },
                                placeholder = { Text(defaultSecondaryLabel) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("layout_field_rename2_${field.fieldId}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LayoutSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange
        )
    }
}
