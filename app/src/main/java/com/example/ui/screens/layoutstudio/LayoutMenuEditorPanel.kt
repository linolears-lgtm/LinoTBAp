package com.example.ui.screens.layoutstudio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.data.model.MenuLayoutScope
import com.example.data.model.MenuLayoutSpec
import com.example.data.model.WorkspaceLayoutConfig
import kotlin.math.roundToInt

@Composable
fun LayoutMenuEditorPanel(
    draftConfig: WorkspaceLayoutConfig,
    onConfigChanged: (WorkspaceLayoutConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedScope by remember { mutableStateOf(MenuLayoutScope.NOTA_TIMBANG) }
    val spec = draftConfig.menuSpec(selectedScope)
    val (wA, wB, wC) = spec.normalizedWeights()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Pilih Menu / Layar yang Ingin Diatur Kolom & Skalanya",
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
                    onClick = { selectedScope = scope },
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

        // Live Proportion & Density Preview Card
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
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
                            style = MaterialTheme.typography.titleMedium,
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
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("layout_menu_reset_scope")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RestartAlt,
                            contentDescription = "Reset menu ini",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Reset")
                    }
                }

                // Live visual column bar + simulated row density
                val sampleSummaryBar: @Composable () -> Unit = {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Ringkasan Total • Posisi ${if (spec.summaryOnTop) "Atas" else "Bawah"}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                if (spec.summaryOnTop) sampleSummaryBar()

                // Column header preview
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                        .padding(horizontal = 8.dp, vertical = (6f * spec.paddingFactor).dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${selectedScope.colALabel} (${(wA * 100).roundToInt()}%)",
                        fontSize = (11f * spec.safeFontScale).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(wA)
                    )
                    Text(
                        text = "${selectedScope.colBLabel} (${(wB * 100).roundToInt()}%)",
                        fontSize = (11f * spec.safeFontScale).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(wB)
                    )
                    Text(
                        text = "${selectedScope.colCLabel} (${(wC * 100).roundToInt()}%)",
                        fontSize = (11f * spec.safeFontScale).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(wC)
                    )
                }

                // Grid column visual preview if applicable
                if (selectedScope.supportsGridColumns) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repeat(spec.gridColumns.coerceIn(1, 5)) { idx ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .weight(1f)
                                    .height((34f * spec.safeButtonScale).dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Kol ${idx + 1}",
                                        fontSize = (11f * spec.safeFontScale).sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                if (!spec.summaryOnTop) sampleSummaryBar()
            }
        }

        // Controls Card
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (selectedScope.supportsGridColumns) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Jumlah Kolom Grid (${spec.gridColumns} kolom)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            (selectedScope.minGridColumns..selectedScope.maxGridColumns).forEach { cols ->
                                FilterChip(
                                    selected = spec.gridColumns == cols,
                                    onClick = {
                                        onConfigChanged(
                                            draftConfig.withMenuUpdated(selectedScope) {
                                                it.copy(gridColumns = cols)
                                            }
                                        )
                                    },
                                    label = { Text("$cols Kol") },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("layout_menu_grid_col_$cols")
                                )
                            }
                        }
                    }
                }

                // Row Density
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Kepadatan Baris & Jarak Kartu",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LayoutDensity.entries.forEach { density ->
                            FilterChip(
                                selected = spec.rowDensity == density,
                                onClick = {
                                    onConfigChanged(
                                        draftConfig.withMenuUpdated(selectedScope) {
                                            it.copy(rowDensity = density)
                                        }
                                    )
                                },
                                label = { Text(density.label) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("layout_menu_density_${density.name.lowercase()}")
                            )
                        }
                    }
                }

                HorizontalDivider()

                // Font & Button scale sliders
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
                    label = "Skala Tinggi Tombol & Kartu Aksi",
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

                Text(
                    text = "Proporsi Lebar 3 Kolom Tabel / Baris",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )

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
