package com.example.ui.screens.layoutstudio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.model.AppWidgetRegistry
import com.example.data.model.WidgetHostTarget
import com.example.data.model.WidgetPlacementSpec
import com.example.data.model.WidgetSizeScale
import com.example.data.model.WidgetSpan
import com.example.data.model.WorkspaceLayoutConfig

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LayoutDashboardEditorPanel(
    draftConfig: WorkspaceLayoutConfig,
    onConfigChanged: (WorkspaceLayoutConfig) -> Unit,
    onSelectedHostChanged: (WidgetHostTarget) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedHost by remember { mutableStateOf(WidgetHostTarget.DASHBOARD_HASIL_BUMI) }
    LaunchedEffect(selectedHost) { onSelectedHostChanged(selectedHost) }
    val hostWidgets = remember(draftConfig, selectedHost) {
        draftConfig.widgetsForHost(selectedHost)
    }
    var selectedWidgetId by remember(selectedHost) {
        mutableStateOf(hostWidgets.firstOrNull()?.widgetId.orEmpty())
    }

    LaunchedEffect(hostWidgets) {
        if (hostWidgets.none { it.widgetId == selectedWidgetId }) {
            selectedWidgetId = hostWidgets.firstOrNull()?.widgetId.orEmpty()
        }
    }

    val visibleWidgets = remember(hostWidgets) { hostWidgets.filter { it.visible } }
    val hiddenWidgets = remember(hostWidgets) { hostWidgets.filter { !it.visible } }
    val gridRows = remember(visibleWidgets) { WorkspaceLayoutConfig.chunkIntoGridRows(visibleWidgets) }
    val selectedSpec = hostWidgets.firstOrNull { it.widgetId == selectedWidgetId }
    val selectedMeta = selectedSpec?.let { AppWidgetRegistry.find(it.widgetId) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Mode switcher: Dashboard Hasil Bumi vs Dashboard Mode Toko
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                WidgetHostTarget.DASHBOARD_HASIL_BUMI to "Dashboard Hasil Bumi",
                WidgetHostTarget.DASHBOARD_STORE to "Dashboard Mode Toko"
            ).forEach { (host, label) ->
                val isSelected = selectedHost == host
                FilterChip(
                    selected = isSelected,
                    onClick = { selectedHost = host },
                    label = {
                        Text(
                            text = label,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("layout_host_${host.name.lowercase()}")
                )
            }
        }

        // Selected Widget Inspector Card
        if (selectedSpec != null && selectedMeta != null) {
            val idxInHost = hostWidgets.indexOfFirst { it.widgetId == selectedSpec.widgetId }
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (selectedMeta.isAddOnDiscovery) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = "Widget Tambahan",
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = selectedMeta.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${selectedMeta.categoryLabel} • Urutan #${idxInHost + 1} dari ${hostWidgets.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (selectedMeta.lockedVisible) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Lock,
                                            contentDescription = "Wajib tampil",
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = "Wajib",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = if (selectedSpec.visible) "Tampil" else "Sembunyi",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Switch(
                                    checked = selectedSpec.visible,
                                    onCheckedChange = { vis ->
                                        onConfigChanged(
                                            draftConfig.withWidgetUpdated(selectedSpec.widgetId) {
                                                it.copy(visible = vis)
                                            }
                                        )
                                    },
                                    modifier = Modifier.testTag("layout_widget_visible_switch")
                                )
                            }
                        }
                    }

                    // Reorder buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onConfigChanged(
                                    draftConfig.moveWidgetInHost(selectedSpec.widgetId, selectedHost, -1)
                                )
                            },
                            enabled = idxInHost > 0,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("layout_widget_move_up")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ArrowUpward,
                                contentDescription = "Pindah ke atas",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Pindah Naik")
                        }
                        OutlinedButton(
                            onClick = {
                                onConfigChanged(
                                    draftConfig.moveWidgetInHost(selectedSpec.widgetId, selectedHost, 1)
                                )
                            },
                            enabled = idxInHost in 0 until hostWidgets.lastIndex,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("layout_widget_move_down")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ArrowDownward,
                                contentDescription = "Pindah ke bawah",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Pindah Turun")
                        }
                    }

                    // Width Span selector
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Lebar Widget (Grid)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            WidgetSpan.entries.forEach { span ->
                                FilterChip(
                                    selected = selectedSpec.span == span,
                                    onClick = {
                                        onConfigChanged(
                                            draftConfig.withWidgetUpdated(selectedSpec.widgetId) {
                                                it.copy(span = span)
                                            }
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = span.shortLabel,
                                            maxLines = 1
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("layout_span_${span.name.lowercase()}")
                                )
                            }
                        }
                    }

                    // Size Scale selector
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Skala Ukuran Tombol & Teks",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            WidgetSizeScale.entries.forEach { scale ->
                                FilterChip(
                                    selected = selectedSpec.sizeScale == scale,
                                    onClick = {
                                        onConfigChanged(
                                            draftConfig.withWidgetUpdated(selectedSpec.widgetId) {
                                                it.copy(sizeScale = scale)
                                            }
                                        )
                                    },
                                    label = { Text(scale.shortLabel) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("layout_scale_${scale.name.lowercase()}")
                                )
                            }
                        }
                    }

                    // If this is an Add-On widget, allow quick relocation right here too
                    if (selectedMeta.isAddOnDiscovery) {
                        HorizontalDivider()
                        Text(
                            text = "Pindahkan Lokasi Widget Tambahan:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            selectedMeta.supportedHosts.forEach { target ->
                                FilterChip(
                                    selected = selectedSpec.hostTarget == target,
                                    onClick = {
                                        onConfigChanged(
                                            draftConfig.placeAddOnWidget(selectedSpec.widgetId, target)
                                        )
                                    },
                                    label = { Text(target.shortLabel) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Interactive Live 6-unit Mini Grid Preview
        Text(
            text = "Pratinjau Susunan Grid (Ketuk kotak untuk memilih & atur)",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold
        )

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (gridRows.isEmpty()) {
                    Text(
                        text = "Semua widget disembunyikan. Aktifkan kembali dari daftar di bawah.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                } else {
                    gridRows.forEach { rowWidgets ->
                        val rowUnits = rowWidgets.sumOf { it.span.units }.coerceAtLeast(1)
                        val emptyUnits = (6 - rowUnits).coerceAtLeast(0)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowWidgets.forEach { spec ->
                                val meta = AppWidgetRegistry.find(spec.widgetId)
                                val isSel = spec.widgetId == selectedWidgetId
                                val tileHeight = (48f * spec.sizeScale.factor).dp
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSel) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else if (meta?.isAddOnDiscovery == true) {
                                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                    },
                                    border = BorderStroke(
                                        width = if (isSel) 2.dp else 1.dp,
                                        color = if (isSel) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        }
                                    ),
                                    modifier = Modifier
                                        .weight(spec.span.units.toFloat())
                                        .heightIn(min = tileHeight)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { selectedWidgetId = spec.widgetId }
                                        .testTag("layout_grid_tile_${spec.widgetId}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = meta?.title ?: spec.widgetId,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.SemiBold,
                                            color = if (isSel) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${spec.span.shortLabel} • ${spec.sizeScale.shortLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            if (emptyUnits > 0) {
                                Box(
                                    modifier = Modifier
                                        .weight(emptyUnits.toFloat())
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f))
                                )
                            }
                        }
                    }
                }
            }
        }

        // Hidden widgets tray so user can restore them with 1 tap
        if (hiddenWidgets.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VisibilityOff,
                            contentDescription = "Widget disembunyikan",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Widget Disembunyikan (${hiddenWidgets.size}) — ketuk untuk tampilkan lagi",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        hiddenWidgets.forEach { spec ->
                            val meta = AppWidgetRegistry.find(spec.widgetId)
                            FilterChip(
                                selected = false,
                                onClick = {
                                    onConfigChanged(
                                        draftConfig.withWidgetUpdated(spec.widgetId) { it.copy(visible = true) }
                                    )
                                    selectedWidgetId = spec.widgetId
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Visibility,
                                        contentDescription = "Tampilkan kembali",
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(meta?.title ?: spec.widgetId) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
