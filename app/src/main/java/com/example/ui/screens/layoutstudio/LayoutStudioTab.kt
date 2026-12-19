package com.example.ui.screens.layoutstudio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.LayoutPresetSlots
import com.example.data.model.MenuLayoutScope
import com.example.data.model.WidgetHostTarget
import com.example.data.model.WorkspaceLayoutConfig
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.viewmodel.AppViewModel

private enum class LayoutStudioSubTab(val label: String) {
    DASHBOARD("Dashboard"),
    MENUS("Semua Menu"),
    NEW_WIDGETS("Widget Baru"),
    GALLERY("Galeri Layout")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayoutStudioTab(
    appViewModel: AppViewModel,
    modifier: Modifier = Modifier
) {
    val adaptive = LocalAdaptiveLayout.current
    val userPresets by appViewModel.userLayoutPresets.collectAsStateWithLifecycle()
    val activeSlotId by appViewModel.activeLayoutPresetId.collectAsStateWithLifecycle()
    val activeConfig by appViewModel.activeLayoutConfig.collectAsStateWithLifecycle()
    val communityPresets by appViewModel.communityLayoutPresets.collectAsStateWithLifecycle()
    val isLoadingCommunityGallery by appViewModel.isLoadingCommunityGallery.collectAsStateWithLifecycle()
    val unseenAddOnWidgets by appViewModel.unseenAddOnWidgets.collectAsStateWithLifecycle()
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        appViewModel.refreshUserLayoutPresets()
    }

    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) }
    var activeDashboardHost by remember { mutableStateOf(WidgetHostTarget.DASHBOARD_HASIL_BUMI) }
    var activeMenuScope by remember { mutableStateOf(MenuLayoutScope.NOTA_ECERAN) }
    var showFloatingPreview by rememberSaveable { mutableStateOf(true) }
    var draftConfig by remember { mutableStateOf(activeConfig) }
    var hasLocalDraftChanges by remember { mutableStateOf(false) }
    var localNotice by remember { mutableStateOf<String?>(null) }

    var showSaveDialog by remember { mutableStateOf(false) }
    var showDeleteSlotDialog by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedSubTab) {
        if (LayoutStudioSubTab.entries[selectedSubTab] == LayoutStudioSubTab.GALLERY) {
            appViewModel.loadCommunityGalleryIfNeeded()
        }
    }

    LaunchedEffect(activeConfig, activeSlotId) {
        if (!hasLocalDraftChanges) {
            draftConfig = activeConfig
        }
    }

    val changeCount = remember(draftConfig) { draftConfig.computeChangeCount() }
    val qualifiesForGallery = changeCount >= WorkspaceLayoutConfig.COMMUNITY_PUBLISH_MIN_CHANGES
    val unseenIdSet = remember(unseenAddOnWidgets) { unseenAddOnWidgets.map { it.id }.toSet() }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = adaptive.maxContentWidth)
        ) {
            // Sub-tab selector
            SecondaryScrollableTabRow(
                selectedTabIndex = selectedSubTab,
                containerColor = MaterialTheme.colorScheme.surface,
                edgePadding = 12.dp
            ) {
                LayoutStudioSubTab.entries.forEachIndexed { idx, subTab ->
                    Tab(
                        selected = selectedSubTab == idx,
                        onClick = { selectedSubTab = idx },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("layout_subtab_${subTab.name.lowercase()}"),
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val icon = when (subTab) {
                                    LayoutStudioSubTab.DASHBOARD -> Icons.Filled.DashboardCustomize
                                    LayoutStudioSubTab.MENUS -> Icons.Filled.ViewColumn
                                    LayoutStudioSubTab.NEW_WIDGETS -> Icons.Filled.AutoAwesome
                                    LayoutStudioSubTab.GALLERY -> Icons.Filled.Public
                                }
                                if (subTab == LayoutStudioSubTab.NEW_WIDGETS && unseenAddOnWidgets.isNotEmpty()) {
                                    BadgedBox(
                                        badge = {
                                            Badge {
                                                Text("${unseenAddOnWidgets.size}")
                                            }
                                        }
                                    ) {
                                        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                } else {
                                    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Text(
                                    text = if (subTab == LayoutStudioSubTab.GALLERY && communityPresets.isNotEmpty()) {
                                        "${subTab.label} (${communityPresets.size})"
                                    } else {
                                        subTab.label
                                    },
                                    fontWeight = if (selectedSubTab == idx) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Local feedback banner
                if (!localNotice.isNullOrBlank()) {
                    item(key = "local_notice") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = localNotice.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { localNotice = null }) {
                                    Text("Tutup")
                                }
                            }
                        }
                    }
                }

                // Preset Slot Selector (Default + Strictly Max 2 Custom Slots) + >50 Gallery Progress
                item(key = "preset_slots_card") {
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
                                        text = "Slot Preset Tata Letak (Default + Maks. 2 Kustom)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Palet warna terkunci otomatis sesuai tema Hasil Bumi & Toko. Hanya ukuran & posisi yang diubah.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val slotIds = listOf(
                                    LayoutPresetSlots.DEFAULT_ID,
                                    LayoutPresetSlots.SLOT_1,
                                    LayoutPresetSlots.SLOT_2
                                )
                                slotIds.forEach { slotId ->
                                    val savedDoc = userPresets.firstOrNull { it.slotId == slotId }
                                    val isActive = activeSlotId == slotId
                                    val titleText = when (slotId) {
                                        LayoutPresetSlots.DEFAULT_ID -> "Default"
                                        else -> savedDoc?.name?.ifBlank {
                                            LayoutPresetSlots.displaySlotLabel(slotId)
                                        } ?: if (slotId == LayoutPresetSlots.SLOT_1) "Slot 1 (Kosong)" else "Slot 2 (Kosong)"
                                    }
                                    val subText = when (slotId) {
                                        LayoutPresetSlots.DEFAULT_ID -> "Bawaan"
                                        else -> if (savedDoc != null) {
                                            "${savedDoc.changeCount} ubahan"
                                        } else {
                                            "Siap simpan"
                                        }
                                    }
                                    Surface(
                                        onClick = {
                                            hasLocalDraftChanges = false
                                            if (slotId == LayoutPresetSlots.DEFAULT_ID) {
                                                draftConfig = WorkspaceLayoutConfig.defaultConfig()
                                                appViewModel.activateLayoutSlot(LayoutPresetSlots.DEFAULT_ID)
                                            } else if (savedDoc != null) {
                                                draftConfig = savedDoc.parsedConfig()
                                                appViewModel.activateLayoutSlot(slotId)
                                            } else {
                                                localNotice = "Slot ini masih kosong. Atur tata letak lalu tekan Simpan ke Slot."
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isActive) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                        },
                                        border = BorderStroke(
                                            width = if (isActive) 1.5.dp else 1.dp,
                                            color = if (isActive) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            }
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 64.dp)
                                            .testTag("layout_slot_card_$slotId")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = titleText,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (isActive) {
                                                    Icon(
                                                        imageVector = Icons.Filled.CheckCircle,
                                                        contentDescription = "Aktif",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = subText,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                                if (savedDoc != null) {
                                                    IconButton(
                                                        onClick = { showDeleteSlotDialog = slotId },
                                                        modifier = Modifier.size(28.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.DeleteOutline,
                                                            contentDescription = "Hapus preset",
                                                            tint = MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Community Gallery >50 Changes Progress Bar
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (qualifiesForGallery) {
                                            "Siap Otomatis Masuk Galeri Komunitas!"
                                        } else {
                                            "Progres Masuk Galeri Komunitas (>50 ubahan)"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (qualifiesForGallery) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    Text(
                                        text = "$changeCount / ${WorkspaceLayoutConfig.COMMUNITY_PUBLISH_MIN_CHANGES}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (qualifiesForGallery) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = {
                                        (changeCount.toFloat() / WorkspaceLayoutConfig.COMMUNITY_PUBLISH_MIN_CHANGES.toFloat())
                                            .coerceIn(0f, 1f)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                )
                            }
                        }
                    }
                }

                // Active sub-tab content
                item(key = "subtab_body_$selectedSubTab") {
                    when (LayoutStudioSubTab.entries[selectedSubTab]) {
                        LayoutStudioSubTab.DASHBOARD -> LayoutDashboardEditorPanel(
                            draftConfig = draftConfig,
                            onConfigChanged = { updated ->
                                draftConfig = updated
                                hasLocalDraftChanges = true
                            },
                            onSelectedHostChanged = { activeDashboardHost = it }
                        )
                        LayoutStudioSubTab.MENUS -> LayoutMenuEditorPanel(
                            draftConfig = draftConfig,
                            selectedScope = activeMenuScope,
                            onSelectedScopeChanged = { activeMenuScope = it },
                            onConfigChanged = { updated ->
                                draftConfig = updated
                                hasLocalDraftChanges = true
                            }
                        )
                        LayoutStudioSubTab.NEW_WIDGETS -> LayoutNewWidgetsInboxPanel(
                            draftConfig = draftConfig,
                            unseenIds = unseenIdSet,
                            onPlaceWidgetDirect = { widgetId, host ->
                                hasLocalDraftChanges = false
                                appViewModel.placeAddOnWidget(widgetId, host)
                            },
                            onDraftPlaceWidget = { updated ->
                                draftConfig = updated
                            },
                            onCopiedInstruction = {
                                localNotice = "Aturan System Instruction berhasil disalin ke clipboard!"
                            }
                        )
                        LayoutStudioSubTab.GALLERY -> LayoutCommunityGalleryPanel(
                            communityPresets = communityPresets,
                            userPresets = userPresets,
                            isLoading = isLoadingCommunityGallery,
                            onRefresh = { appViewModel.loadCommunityGalleryIfNeeded(force = true) },
                            onInstallPreset = { publicPreset, targetSlot ->
                                hasLocalDraftChanges = false
                                appViewModel.installCommunityLayoutPreset(
                                    publicPreset = publicPreset,
                                    targetSlotId = targetSlot,
                                    onComplete = {
                                        localNotice = "Preset \"${publicPreset.name}\" aktif di ${LayoutPresetSlots.displaySlotLabel(targetSlot)}."
                                    },
                                    onError = { err ->
                                        localNotice = err
                                    }
                                )
                            }
                        )
                    }
                }

                // Bottom breathing space so the last controls stay reachable above the floating preview
                item(key = "bottom_clearance") {
                    Spacer(modifier = Modifier.height(140.dp))
                }
            }

            // Bottom Save / Reset Action Bar for Dashboard & Menu editors
            if (selectedSubTab == LayoutStudioSubTab.DASHBOARD.ordinal ||
                selectedSubTab == LayoutStudioSubTab.MENUS.ordinal
            ) {
                Surface(
                    tonalElevation = 4.dp,
                    shadowElevation = 4.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showFloatingPreview = !showFloatingPreview },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("layout_toggle_floating_preview_button")
                        ) {
                            Icon(
                                imageVector = if (showFloatingPreview) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                contentDescription = "Tampilkan/Sembunyikan Preview Mini",
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                draftConfig = WorkspaceLayoutConfig.defaultConfig()
                                hasLocalDraftChanges = true
                                localNotice = "Pratinjau direset ke Default. Klik Simpan Preset atau pilih kartu Default di atas."
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("layout_reset_default_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RestartAlt,
                                contentDescription = "Reset ke default",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Reset")
                        }

                        Button(
                            onClick = { showSaveDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("layout_save_preset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Save,
                                contentDescription = "Simpan preset tata letak",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = if (hasLocalDraftChanges) {
                                    "Simpan ($changeCount ubahan)"
                                } else {
                                    "Simpan Preset"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Free 2D-draggable (up/down/left/right) Live Small Preview for Dashboard & Semua Menu
        if (showFloatingPreview &&
            (selectedSubTab == LayoutStudioSubTab.DASHBOARD.ordinal ||
                selectedSubTab == LayoutStudioSubTab.MENUS.ordinal)
        ) {
            LayoutFloatingPreviewOverlay(
                draftConfig = draftConfig,
                isMenuMode = selectedSubTab == LayoutStudioSubTab.MENUS.ordinal,
                activeDashboardHost = activeDashboardHost,
                activeMenuScope = activeMenuScope,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (showSaveDialog) {
        val defaultTargetSlot = if (LayoutPresetSlots.isCustomSlot(activeSlotId)) {
            activeSlotId
        } else {
            LayoutPresetSlots.SLOT_1
        }
        var targetSlot by remember { mutableStateOf(defaultTargetSlot) }
        val existingInSlot = userPresets.firstOrNull { it.slotId == targetSlot }
        var presetName by remember(targetSlot) {
            mutableStateOf(
                existingInSlot?.name?.ifBlank { LayoutPresetSlots.displaySlotLabel(targetSlot) }
                    ?: LayoutPresetSlots.displaySlotLabel(targetSlot)
            )
        }
        var authorLabel by remember {
            mutableStateOf(
                existingInSlot?.authorLabel?.ifBlank {
                    businessProfile.businessName.trim().take(24).ifBlank { "Pengguna" }
                } ?: businessProfile.businessName.trim().take(24).ifBlank { "Pengguna" }
            )
        }

        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Simpan Preset Tata Letak") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Pilih slot penyimpanan (maksimal 2 preset kustom per akun selain Default):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LayoutPresetSlots.customSlotIds.forEach { slot ->
                            FilterChip(
                                selected = targetSlot == slot,
                                onClick = { targetSlot = slot },
                                label = { Text(if (slot == LayoutPresetSlots.SLOT_1) "Slot 1" else "Slot 2") },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("save_dialog_$slot")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = presetName,
                        onValueChange = { if (it.length <= 60) presetName = it },
                        label = { Text("Nama Preset") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_dialog_preset_name")
                    )

                    OutlinedTextField(
                        value = authorLabel,
                        onValueChange = { if (it.length <= 40) authorLabel = it },
                        label = { Text("Nama Pembuat (untuk Galeri Komunitas)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_dialog_author_label")
                    )

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (qualifiesForGallery) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        }
                    ) {
                        Text(
                            text = if (qualifiesForGallery) {
                                "Total $changeCount perubahan (>50). Preset ini otomatis dibagikan ke Galeri Layout Komunitas (hanya susunan/ukuran, tanpa data pribadi usaha)."
                            } else {
                                "Total $changeCount perubahan. Tersimpan privat di akun Anda (butuh >50 perubahan untuk otomatis muncul di Galeri Komunitas)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        appViewModel.saveLayoutPreset(
                            slotId = targetSlot,
                            name = presetName.trim().ifBlank { LayoutPresetSlots.displaySlotLabel(targetSlot) },
                            authorLabel = authorLabel.trim().ifBlank { "Pengguna" },
                            config = draftConfig,
                            activate = true,
                            onComplete = { published ->
                                hasLocalDraftChanges = false
                                localNotice = if (published) {
                                    "Tersimpan di ${LayoutPresetSlots.displaySlotLabel(targetSlot)} & otomatis tampil di Galeri Komunitas!"
                                } else {
                                    "Tersimpan & langsung diterapkan (${LayoutPresetSlots.displaySlotLabel(targetSlot)})."
                                }
                            },
                            onError = { err -> localNotice = err }
                        )
                        showSaveDialog = false
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("save_dialog_confirm_button")
                ) {
                    Text("Simpan & Aktifkan")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSaveDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }

    showDeleteSlotDialog?.let { slotToDelete ->
        AlertDialog(
            onDismissRequest = { showDeleteSlotDialog = null },
            title = { Text("Hapus ${LayoutPresetSlots.displaySlotLabel(slotToDelete)}?") },
            text = {
                Text("Preset ini akan dihapus dari Cloud (dan dari Galeri Komunitas jika sebelumnya terpublikasi). Jika sedang aktif, tata letak otomatis kembali ke Default Bawaan.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        appViewModel.deleteLayoutPreset(slotToDelete) {
                            hasLocalDraftChanges = false
                            localNotice = "${LayoutPresetSlots.displaySlotLabel(slotToDelete)} dihapus."
                        }
                        showDeleteSlotDialog = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteSlotDialog = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }
}
