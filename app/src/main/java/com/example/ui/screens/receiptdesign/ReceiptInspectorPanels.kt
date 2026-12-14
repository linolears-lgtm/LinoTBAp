package com.example.ui.screens.receiptdesign

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ReceiptCanvasElement
import com.example.data.model.ReceiptColorPalettes
import com.example.data.model.ReceiptDesignConfig
import com.example.data.model.ReceiptDesignPreset
import com.example.data.model.ReceiptElementAlign
import com.example.data.model.ReceiptElementType
import com.example.data.model.ReceiptFooterStyle
import com.example.data.model.ReceiptHeaderStyle
import com.example.data.model.ReceiptSectionZone
import com.example.util.ReceiptCanvasRenderer
import com.example.util.ReceiptImageHelper
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ElementsInspectorPanel(
    config: ReceiptDesignConfig,
    selectedElementId: String?,
    onSelectElement: (String) -> Unit,
    onUpdateElement: (ReceiptCanvasElement) -> Unit,
    onAddCustomText: () -> Unit,
    onDeleteCustomElement: (String) -> Unit
) {
    val selected = config.elements.firstOrNull { it.id == selectedElementId } ?: config.elements.firstOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Pilih Elemen Nota (${config.elements.count { it.visible }}/${config.elements.size} aktif)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            OutlinedButton(
                onClick = onAddCustomText,
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .testTag("receipt_add_custom_text_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Teks Bebas", fontSize = 12.sp)
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            config.elements.forEach { el ->
                val isSelected = el.id == selected?.id
                val zoneCode = when (el.zone) {
                    ReceiptSectionZone.HEADER -> "H"
                    ReceiptSectionZone.MIDDLE -> "M"
                    ReceiptSectionZone.FOOTER -> "F"
                }
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectElement(el.id) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (el.visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    label = { Text("$zoneCode·${el.type.tokenTag}", fontSize = 11.sp) },
                    modifier = Modifier.testTag("receipt_el_chip_${el.id}")
                )
            }
        }

        if (selected != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selected.type.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Zona: ${selected.zone.label} • X: ${(selected.xPercent * 100).roundToInt()}% • Y: ${selected.yUnits.roundToInt()} • Lebar: ${(selected.widthPercent * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (selected.type == ReceiptElementType.CUSTOM_TEXT) {
                                IconButton(
                                    onClick = { onDeleteCustomElement(selected.id) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = "Hapus Teks",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            Switch(
                                checked = selected.visible,
                                onCheckedChange = { onUpdateElement(selected.copy(visible = it)) },
                                modifier = Modifier.testTag("receipt_el_visible_switch")
                            )
                        }
                    }

                    // 3-Zone Selector (Header / Middle Auto-Expand / Footer Auto-Push)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Zona Penempatan Elemen",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ReceiptSectionZone.entries.forEach { z ->
                                val chipLabel = when (z) {
                                    ReceiptSectionZone.HEADER -> "Header"
                                    ReceiptSectionZone.MIDDLE -> "Middle (Melar ↓)"
                                    ReceiptSectionZone.FOOTER -> "Footer (Auto ↓)"
                                }
                                FilterChip(
                                    selected = selected.zone == z,
                                    onClick = {
                                        if (selected.zone != z) {
                                            val defaultY = when (z) {
                                                ReceiptSectionZone.HEADER -> 24f
                                                ReceiptSectionZone.MIDDLE -> 20f
                                                ReceiptSectionZone.FOOTER -> 18f
                                            }
                                            onUpdateElement(selected.copy(zone = z, yUnits = defaultY))
                                        }
                                    },
                                    label = { Text(chipLabel, fontSize = 11.sp) },
                                    modifier = Modifier.testTag("receipt_el_zone_${z.name.lowercase()}")
                                )
                            }
                        }
                        Text(
                            text = selected.zone.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Fine D-Pad Nudge Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Geser Presisi (Dalam Zona)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            NudgeButton(Icons.Filled.ChevronLeft, "Geser Kiri") {
                                onUpdateElement(selected.copy(xPercent = (selected.xPercent - 0.02f).coerceIn(0f, 0.94f)))
                            }
                            NudgeButton(Icons.Filled.ChevronRight, "Geser Kanan") {
                                onUpdateElement(selected.copy(xPercent = (selected.xPercent + 0.02f).coerceIn(0f, (1f - selected.widthPercent).coerceAtLeast(0.02f))))
                            }
                            NudgeButton(Icons.Filled.ArrowUpward, "Geser Atas") {
                                onUpdateElement(selected.copy(yUnits = (selected.yUnits - 12f).coerceIn(0f, 1800f)))
                            }
                            NudgeButton(Icons.Filled.ArrowDownward, "Geser Bawah") {
                                onUpdateElement(selected.copy(yUnits = (selected.yUnits + 12f).coerceIn(0f, 1800f)))
                            }
                        }
                    }

                    // Custom Label / Text Override
                    if (selected.type != ReceiptElementType.HEADER_LOGO && selected.type != ReceiptElementType.FOOTER_IMAGE) {
                        OutlinedTextField(
                            value = selected.customLabel,
                            onValueChange = { onUpdateElement(selected.copy(customLabel = it.take(120))) },
                            label = {
                                Text(
                                    if (selected.type == ReceiptElementType.CUSTOM_TEXT) "Isi Teks Bebas"
                                    else "Label Kustom (Opsional)"
                                )
                            },
                            singleLine = selected.type != ReceiptElementType.CUSTOM_TEXT,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("receipt_el_label_input")
                        )
                    }

                    // Alignment + Bold + Border Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                ReceiptElementAlign.LEFT to Icons.AutoMirrored.Filled.FormatAlignLeft,
                                ReceiptElementAlign.CENTER to Icons.Filled.FormatAlignCenter,
                                ReceiptElementAlign.RIGHT to Icons.AutoMirrored.Filled.FormatAlignRight
                            ).forEach { (align, icon) ->
                                FilterChip(
                                    selected = selected.alignment == align,
                                    onClick = { onUpdateElement(selected.copy(alignment = align)) },
                                    label = { Icon(icon, contentDescription = align.label, modifier = Modifier.size(16.dp)) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = selected.bold,
                                onClick = { onUpdateElement(selected.copy(bold = !selected.bold)) },
                                label = { Text("Tebal", fontWeight = FontWeight.Bold, fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = selected.showBorder,
                                onClick = { onUpdateElement(selected.copy(showBorder = !selected.showBorder)) },
                                label = { Text("Bingkai", fontSize = 11.sp) }
                            )
                        }
                    }

                    // Width & Scale Sliders
                    LabeledSlider(
                        label = "Lebar Kotak (${(selected.widthPercent * 100).roundToInt()}%)",
                        value = selected.widthPercent,
                        valueRange = 0.14f..0.96f,
                        onValueChange = { newW ->
                            val clampedX = selected.xPercent.coerceAtMost((1f - newW).coerceAtLeast(0f))
                            onUpdateElement(selected.copy(widthPercent = newW, xPercent = clampedX))
                        }
                    )
                    LabeledSlider(
                        label = "Ukuran / Skala (${(selected.scale * 100).roundToInt()}%)",
                        value = selected.scale,
                        valueRange = 0.65f..1.85f,
                        onValueChange = { onUpdateElement(selected.copy(scale = it)) }
                    )

                    // Per-element optional color overrides
                    ColorSwatchRow(
                        label = "Warna Teks Elemen (Kosong = Otomatis)",
                        selectedHex = selected.textColorHex,
                        allowClear = true,
                        onSelectHex = { onUpdateElement(selected.copy(textColorHex = it)) }
                    )
                    ColorSwatchRow(
                        label = "Warna Kotak / Highlight Elemen",
                        selectedHex = selected.bgColorHex,
                        allowClear = true,
                        onSelectHex = { onUpdateElement(selected.copy(bgColorHex = it)) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HeaderInspectorPanel(
    preset: ReceiptDesignPreset,
    onUpdateConfig: (ReceiptDesignConfig) -> Unit,
    onPickHeaderLogo: () -> Unit,
    onClearHeaderLogo: () -> Unit
) {
    val cfg = preset.config
    val logoBmp = remember(preset.headerLogoBase64) {
        ReceiptImageHelper.decodeBase64Cached(preset.headerLogoBase64)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Gaya Tampilan Header",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ReceiptHeaderStyle.entries.forEach { style ->
                FilterChip(
                    selected = cfg.headerStyle == style,
                    onClick = { onUpdateConfig(cfg.copy(headerStyle = style)) },
                    label = { Text(style.label, fontSize = 12.sp) },
                    modifier = Modifier.testTag("receipt_header_style_${style.name.lowercase()}")
                )
            }
        }

        LabeledSlider(
            label = "Tinggi Area Header (${cfg.headerHeightUnits.roundToInt()} px)",
            value = cfg.headerHeightUnits,
            valueRange = 140f..320f,
            onValueChange = { onUpdateConfig(cfg.copy(headerHeightUnits = it)) }
        )

        // Header Logo Picker Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (logoBmp != null) {
                        Image(
                            bitmap = logoBmp.asImageBitmap(),
                            contentDescription = "Logo Header",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(52.dp)
                        )
                    } else {
                        Icon(
                            Icons.Filled.Image,
                            contentDescription = "Belum ada logo",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Logo Usaha di Header",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Dukung PNG transparan, posisi bisa digeser bebas di kanvas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onPickHeaderLogo,
                            modifier = Modifier
                                .heightIn(min = 42.dp)
                                .testTag("receipt_pick_header_logo_button")
                        ) {
                            Text(if (logoBmp != null) "Ganti Logo" else "Pilih Logo", fontSize = 12.sp)
                        }
                        if (logoBmp != null) {
                            OutlinedButton(
                                onClick = onClearHeaderLogo,
                                modifier = Modifier
                                    .heightIn(min = 42.dp)
                                    .testTag("receipt_remove_header_logo_button")
                            ) {
                                Text("Hapus", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        ColorSwatchRow(
            label = "Warna Latar Header Utama",
            selectedHex = cfg.headerBgHex,
            onSelectHex = { onUpdateConfig(cfg.copy(headerBgHex = it, primaryHex = it)) }
        )
        ColorSwatchRow(
            label = "Warna Gradien Header 2",
            selectedHex = cfg.headerBgEndHex,
            onSelectHex = { onUpdateConfig(cfg.copy(headerBgEndHex = it, secondaryHex = it)) }
        )
        ColorSwatchRow(
            label = "Warna Garis Aksen Header",
            selectedHex = cfg.accentStripHex,
            onSelectHex = { onUpdateConfig(cfg.copy(accentStripHex = it, accentHex = it)) }
        )
        ColorSwatchRow(
            label = "Warna Teks Judul Header",
            selectedHex = cfg.headerTextHex,
            onSelectHex = { onUpdateConfig(cfg.copy(headerTextHex = it)) }
        )
        ColorSwatchRow(
            label = "Warna Subteks Header",
            selectedHex = cfg.headerSubtextHex,
            onSelectHex = { onUpdateConfig(cfg.copy(headerSubtextHex = it)) }
        )
    }
}

@Composable
fun ColorsInspectorPanel(
    config: ReceiptDesignConfig,
    onUpdateConfig: (ReceiptDesignConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Palet Warna Cepat",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReceiptColorPalettes.curated.forEach { pal ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        width = if (config.headerBgHex.equals(pal.headerBgHex, true) && config.paperBgHex.equals(pal.paperBgHex, true)) 2.dp else 1.dp,
                        color = if (config.headerBgHex.equals(pal.headerBgHex, true)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onUpdateConfig(
                                config.copy(
                                    paperBgHex = pal.paperBgHex,
                                    primaryHex = pal.primaryHex,
                                    secondaryHex = pal.secondaryHex,
                                    accentHex = pal.accentHex,
                                    headerBgHex = pal.headerBgHex,
                                    headerBgEndHex = pal.headerBgEndHex,
                                    headerTextHex = pal.headerTextHex,
                                    headerSubtextHex = pal.headerSubtextHex,
                                    accentStripHex = pal.accentHex,
                                    tableBgHex = pal.tableBgHex,
                                    tableBorderHex = pal.tableBorderHex,
                                    footerBgHex = pal.footerBgHex,
                                    footerTextHex = pal.footerTextHex
                                )
                            )
                        }
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(pal.headerBgHex, pal.accentHex, pal.paperBgHex, pal.tableBgHex).forEach { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(Color(ReceiptCanvasRenderer.parseColorSafe(hex, android.graphics.Color.GRAY)))
                                        .border(1.dp, Color.Black.copy(alpha = 0.25f), CircleShape)
                                )
                            }
                        }
                        Text(
                            text = pal.name,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        ColorSwatchRow(
            label = "Warna Latar Kertas Nota",
            selectedHex = config.paperBgHex,
            onSelectHex = { onUpdateConfig(config.copy(paperBgHex = it)) }
        )
        ColorSwatchRow(
            label = "Warna Utama & Kotak Total",
            selectedHex = config.primaryHex,
            onSelectHex = { onUpdateConfig(config.copy(primaryHex = it)) }
        )
        ColorSwatchRow(
            label = "Warna Aksen & Sorotan",
            selectedHex = config.accentHex,
            onSelectHex = { onUpdateConfig(config.copy(accentHex = it, accentStripHex = it)) }
        )
        ColorSwatchRow(
            label = "Warna Teks Utama",
            selectedHex = config.textPrimaryHex,
            onSelectHex = { onUpdateConfig(config.copy(textPrimaryHex = it)) }
        )
        ColorSwatchRow(
            label = "Warna Latar Kotak Timbangan",
            selectedHex = config.tableBgHex,
            onSelectHex = { onUpdateConfig(config.copy(tableBgHex = it)) }
        )
        ColorSwatchRow(
            label = "Warna Garis / Border Kotak",
            selectedHex = config.tableBorderHex,
            onSelectHex = { onUpdateConfig(config.copy(tableBorderHex = it, dividerHex = it)) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FooterInspectorPanel(
    preset: ReceiptDesignPreset,
    onUpdateConfig: (ReceiptDesignConfig) -> Unit,
    onPickFooterImage: () -> Unit,
    onClearFooterImage: () -> Unit
) {
    val cfg = preset.config
    val footerBmp = remember(preset.footerImageBase64) {
        ReceiptImageHelper.decodeBase64Cached(preset.footerImageBase64)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Gaya Area Footer",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ReceiptFooterStyle.entries.forEach { style ->
                FilterChip(
                    selected = cfg.footerStyle == style,
                    onClick = { onUpdateConfig(cfg.copy(footerStyle = style)) },
                    label = { Text(style.label, fontSize = 12.sp) },
                    modifier = Modifier.testTag("receipt_footer_style_${style.name.lowercase()}")
                )
            }
        }

        OutlinedTextField(
            value = cfg.footerNoteText,
            onValueChange = { onUpdateConfig(cfg.copy(footerNoteText = it.take(240))) },
            label = { Text("Teks Catatan Footer (Ucapan / Info Rekening)") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("receipt_footer_note_input")
        )

        // Footer Image / Stamp / QR Picker Card
        Surface(
            shape = RoundedCornerShape(14.dp),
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (footerBmp != null) {
                            Image(
                                bitmap = footerBmp.asImageBitmap(),
                                contentDescription = "Gambar Footer",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(56.dp)
                            )
                        } else {
                            Icon(
                                Icons.Filled.Image,
                                contentDescription = "Belum ada gambar footer",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Gambar / Stempel / QR Footer",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Pasang stempel lunas, tanda tangan, atau QR pembayaran & geser bebas di kanvas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onPickFooterImage,
                                modifier = Modifier
                                    .heightIn(min = 42.dp)
                                    .testTag("receipt_pick_footer_image_button")
                            ) {
                                Text(if (footerBmp != null) "Ganti Gambar" else "Pilih Gambar", fontSize = 12.sp)
                            }
                            if (footerBmp != null) {
                                OutlinedButton(
                                    onClick = onClearFooterImage,
                                    modifier = Modifier
                                        .heightIn(min = 42.dp)
                                        .testTag("receipt_remove_footer_image_button")
                                ) {
                                    Text("Hapus", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                LabeledSlider(
                    label = "Opasitas Gambar / Stempel (${(cfg.footerImageOpacity * 100).roundToInt()}%)",
                    value = cfg.footerImageOpacity,
                    valueRange = 0.15f..1.0f,
                    onValueChange = { onUpdateConfig(cfg.copy(footerImageOpacity = it)) }
                )
            }
        }

        ColorSwatchRow(
            label = "Warna Latar Footer",
            selectedHex = cfg.footerBgHex,
            onSelectHex = { onUpdateConfig(cfg.copy(footerBgHex = it)) }
        )
        ColorSwatchRow(
            label = "Warna Teks Footer",
            selectedHex = cfg.footerTextHex,
            onSelectHex = { onUpdateConfig(cfg.copy(footerTextHex = it)) }
        )
    }
}

@Composable
private fun NudgeButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ColorSwatchRow(
    label: String,
    selectedHex: String,
    allowClear: Boolean = false,
    onSelectHex: (String) -> Unit
) {
    var customHexDraft by remember(selectedHex) { mutableStateOf(selectedHex) }
    var showHexInput by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (selectedHex.isBlank()) "Otomatis" else selectedHex,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { showHexInput = !showHexInput }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (allowClear) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        width = if (selectedHex.isBlank()) 2.dp else 1.dp,
                        color = if (selectedHex.isBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable { onSelectHex("") }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("Auto", fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            ReceiptColorPalettes.swatches.forEach { hex ->
                val isChosen = selectedHex.equals(hex, ignoreCase = true)
                val colorInt = ReceiptCanvasRenderer.parseColorSafe(hex, android.graphics.Color.GRAY)
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(colorInt))
                        .border(
                            width = if (isChosen) 2.5.dp else 1.dp,
                            color = if (isChosen) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.28f),
                            shape = CircleShape
                        )
                        .clickable { onSelectHex(hex) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isChosen) {
                        val lum = (0.299 * android.graphics.Color.red(colorInt) + 0.587 * android.graphics.Color.green(colorInt) + 0.114 * android.graphics.Color.blue(colorInt)) / 255.0
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = "Terpilih",
                            tint = if (lum > 0.6) Color.Black else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        if (showHexInput) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = customHexDraft,
                    onValueChange = { customHexDraft = it.take(9).uppercase() },
                    label = { Text("Kode Warna Hex (mis. #1B5E20)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val sanitized = ReceiptDesignConfig.sanitizeHex(customHexDraft, "")
                        if (sanitized.isNotBlank()) {
                            onSelectHex(sanitized)
                            showHexInput = false
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Pakai")
                }
            }
        }
    }
}
