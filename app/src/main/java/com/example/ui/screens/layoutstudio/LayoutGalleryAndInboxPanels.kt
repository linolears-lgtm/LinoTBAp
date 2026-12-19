package com.example.ui.screens.layoutstudio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppWidgetRegistry
import com.example.data.model.LayoutPresetSlots
import com.example.data.model.PublicLayoutPreset
import com.example.data.model.UserLayoutPreset
import com.example.data.model.WidgetHostTarget
import com.example.data.model.WorkspaceLayoutConfig

const val SYSTEM_INSTRUCTION_WIDGET_RULE = """Aturan Registrasi UI & Widget Baru (Tata Letak Dinamis):
Setiap kali membuat fitur UI baru, panel monitoring, atau widget baru (baik Mode Hasil Bumi maupun Mode Toko):
1. Daftarkan widget ke AppWidgetRegistry (WorkspaceLayoutModels.kt) dengan isAddOnDiscovery = true, defaultHost = WidgetHostTarget.UNPLACED, serta isi lengkap dataSourceFlow (sumber & alur data) dan displayedDataSummary (data yang ditampilkan).
2. Implementasikan tampilan kartunya di AddOnWidgetCardContent (WorkspaceLayoutUi.kt) mengikuti palet warna bawaan aplikasi (tanpa ubah palet warna) dan menghormati ukuran/span dari WidgetPlacementSpec.
3. Jangan hardcode posisi permanen di satu layar saja — biarkan sistem Notifikasi Widget Baru memberi tahu pengguna agar pengguna memilih sendiri lokasi penempatannya (Dashboard Hasil Bumi, Dashboard Mode Toko, Buku Besar, Riwayat, Buku Stok, atau Pelanggan).
4. Untuk setiap layar/tabel/grid baru, baca LocalWorkspaceLayout.current.menuSpec(scope) agar ukuran kolom, kepadatan baris, skala teks/tombol, dan rasio panel tablet otomatis mengikuti preset pengguna."""

private enum class GallerySortMode(val label: String) {
    POPULAR("Terpopuler"),
    MOST_CHANGES("Ubahan Terbanyak"),
    NEWEST("Terbaru")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LayoutNewWidgetsInboxPanel(
    draftConfig: WorkspaceLayoutConfig,
    unseenIds: Set<String>,
    onPlaceWidgetDirect: (widgetId: String, host: WidgetHostTarget) -> Unit,
    onDraftPlaceWidget: (WorkspaceLayoutConfig) -> Unit,
    onCopiedInstruction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var showSystemInstruction by remember { mutableStateOf(false) }
    val addOnWidgets = AppWidgetRegistry.addOnDiscoveryWidgets

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = "Info widget baru",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(22.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Widget Baru Siap Ditempatkan Bebas",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Setiap ada fitur atau widget baru dari developer, muncul notifikasi di sini lengkap dengan penjelasan alur datanya. Anda bebas memilih taruh di Dashboard atau Menu mana pun.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        addOnWidgets.forEach { meta ->
            val currentSpec = draftConfig.widgets.firstOrNull { it.widgetId == meta.id }
            val currentHost = currentSpec?.hostTarget ?: WidgetHostTarget.UNPLACED
            val isNew = unseenIds.contains(meta.id)

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    width = if (isNew) 1.5.dp else 1.dp,
                    color = if (isNew) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant
                ),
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
                                Icon(
                                    imageVector = Icons.Filled.Widgets,
                                    contentDescription = meta.title,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = meta.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = meta.categoryLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (currentHost == WidgetHostTarget.UNPLACED) {
                                MaterialTheme.colorScheme.surfaceVariant
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            }
                        ) {
                            Text(
                                text = if (currentHost == WidgetHostTarget.UNPLACED) "Belum dipasang" else currentHost.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (currentHost == WidgetHostTarget.UNPLACED) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Data flow explanation
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Alur Sumber Data:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = meta.dataSourceFlow,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "Data yang Ditampilkan:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = meta.displayedDataSummary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    Text(
                        text = "Pilih Lokasi Penempatan (Langsung Aktif):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        meta.supportedHosts.forEach { target ->
                            val selected = currentHost == target
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    onDraftPlaceWidget(draftConfig.placeAddOnWidget(meta.id, target))
                                    onPlaceWidgetDirect(meta.id, target)
                                },
                                label = { Text(target.shortLabel) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("addon_place_${meta.id}_${target.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        // Collapsible Ready-to-Paste System Instruction card for future developer/AI UI additions
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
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
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Aturan System Instruction (Widget Baru Otomatis)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Salin ke System Instruction agar setiap UI baru otomatis terdeteksi di sini",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = { showSystemInstruction = !showSystemInstruction },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = if (showSystemInstruction) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = "Buka atau tutup panduan"
                        )
                    }
                }

                if (showSystemInstruction) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Text(
                            text = SYSTEM_INSTRUCTION_WIDGET_RULE,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(SYSTEM_INSTRUCTION_WIDGET_RULE))
                            onCopiedInstruction()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("copy_system_instruction_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Salin System Instruction",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Salin Aturan System Instruction")
                    }
                }
            }
        }
    }
}

@Composable
fun LayoutCommunityGalleryPanel(
    communityPresets: List<PublicLayoutPreset>,
    userPresets: List<UserLayoutPreset>,
    onInstallPreset: (PublicLayoutPreset, String) -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    onRefresh: (() -> Unit)? = null
) {
    var sortMode by remember { mutableStateOf(GallerySortMode.POPULAR) }
    var pendingInstall by remember { mutableStateOf<Pair<PublicLayoutPreset, String>?>(null) }

    val sortedPresets = remember(communityPresets, sortMode) {
        when (sortMode) {
            GallerySortMode.POPULAR -> communityPresets.sortedWith(
                compareByDescending<PublicLayoutPreset> { it.installCount }
                    .thenByDescending { it.changeCount }
            )
            GallerySortMode.MOST_CHANGES -> communityPresets.sortedWith(
                compareByDescending<PublicLayoutPreset> { it.changeCount }
                    .thenByDescending { it.installCount }
            )
            GallerySortMode.NEWEST -> communityPresets.sortedByDescending {
                it.updatedAt?.toDate()?.time ?: 0L
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Public,
                    contentDescription = "Galeri Layout Komunitas",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Galeri Layout Komunitas (> 50 Ubahan)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Preset dengan lebih dari 50 perubahan susunan/ukuran otomatis tampil di sini tanpa menyertakan data usaha pribadi. Pasang langsung ke Slot 1 atau Slot 2 Anda.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (onRefresh != null) {
                    IconButton(
                        onClick = onRefresh,
                        enabled = !isLoading,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("gallery_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Muat ulang galeri",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GallerySortMode.entries.forEach { mode ->
                FilterChip(
                    selected = sortMode == mode,
                    onClick = { sortMode = mode },
                    label = { Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("gallery_sort_${mode.name.lowercase()}")
                )
            }
        }

        if (isLoading && sortedPresets.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    Text(
                        text = "Memuat Galeri Layout Komunitas...",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (sortedPresets.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "Belum Ada Preset Komunitas",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Jadilah yang pertama! Ubah lebih dari 50 pengaturan posisi/ukuran widget & kolom menu lalu simpan ke Slot 1 atau Slot 2 agar preset Anda otomatis tampil di sini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            sortedPresets.forEach { preset ->
                val parsed = remember(preset.layoutJson) { preset.parsedConfig() }
                val previewRows = remember(parsed) {
                    WorkspaceLayoutConfig.chunkIntoGridRows(
                        parsed.visibleWidgetsForHost(WidgetHostTarget.DASHBOARD_HASIL_BUMI)
                    ).take(4)
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = preset.name.ifBlank { "Preset Komunitas" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Oleh ${preset.authorLabel.ifBlank { "Pengguna" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "${preset.changeCount} ubahan",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = "${preset.installCount}x pasang",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        if (preset.summary.isNotBlank()) {
                            Text(
                                text = preset.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Miniature wireframe preview of the community preset grid
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                previewRows.forEach { row ->
                                    val units = row.sumOf { it.span.units }.coerceAtLeast(1)
                                    val rem = (6 - units).coerceAtLeast(0)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        row.forEach { spec ->
                                            Box(
                                                modifier = Modifier
                                                    .weight(spec.span.units.toFloat())
                                                    .height((14f * spec.sizeScale.factor).dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                                            )
                                        }
                                        if (rem > 0) {
                                            Spacer(modifier = Modifier.weight(rem.toFloat()))
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val exists = userPresets.any { it.slotId == LayoutPresetSlots.SLOT_1 }
                                    if (exists) {
                                        pendingInstall = preset to LayoutPresetSlots.SLOT_1
                                    } else {
                                        onInstallPreset(preset, LayoutPresetSlots.SLOT_1)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("gallery_install_slot1_${preset.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = "Pasang ke Slot 1",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Pasang Slot 1", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    val exists = userPresets.any { it.slotId == LayoutPresetSlots.SLOT_2 }
                                    if (exists) {
                                        pendingInstall = preset to LayoutPresetSlots.SLOT_2
                                    } else {
                                        onInstallPreset(preset, LayoutPresetSlots.SLOT_2)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("gallery_install_slot2_${preset.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = "Pasang ke Slot 2",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Pasang Slot 2", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    pendingInstall?.let { (preset, targetSlot) ->
        val existingName = userPresets.firstOrNull { it.slotId == targetSlot }?.name
            ?: LayoutPresetSlots.displaySlotLabel(targetSlot)
        AlertDialog(
            onDismissRequest = { pendingInstall = null },
            title = { Text("Timpa ${LayoutPresetSlots.displaySlotLabel(targetSlot)}?") },
            text = {
                Text(
                    "Slot ini sedang berisi preset \"$existingName\". Memasang \"${preset.name}\" akan mengganti isi slot tersebut dan langsung mengaktifkannya."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onInstallPreset(preset, targetSlot)
                        pendingInstall = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Ya, Pasang")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingInstall = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }
}
