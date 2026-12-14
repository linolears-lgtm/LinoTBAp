package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONArray
import org.json.JSONObject

enum class ReceiptHeaderStyle(val label: String, val subtitle: String) {
    SOLID_BANNER("Banner Penuh", "Blok warna solid penuh dengan garis aksen bawah"),
    GRADIENT_MODERN("Gradien Modern", "Transisi 2 warna elegan di bagian atas nota"),
    CURVED_WAVE("Lengkung Bawah", "Banner atas dengan lengkungan modern"),
    MINIMAL_LINE("Garis Minimalis", "Latar kertas bersih dengan garis tegas"),
    SPLIT_BRAND("Split Kiri-Kanan", "Logo dan identitas usaha sejajar rapi"),
    FRAMED_CARD("Kartu Berbingkai", "Kotak header berbingkai warna aksen");

    companion object {
        fun fromRaw(raw: String?): ReceiptHeaderStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SOLID_BANNER
    }
}

enum class ReceiptFooterStyle(val label: String) {
    PLAIN("Polos"),
    TINTED_BAND("Blok Berwarna"),
    TOP_DIVIDER("Garis Pemisah"),
    FRAMED_BOX("Kotak Berbingkai");

    companion object {
        fun fromRaw(raw: String?): ReceiptFooterStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TINTED_BAND
    }
}

enum class ReceiptElementAlign(val label: String) {
    LEFT("Kiri"),
    CENTER("Tengah"),
    RIGHT("Kanan");

    companion object {
        fun fromRaw(raw: String?): ReceiptElementAlign =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LEFT
    }
}

enum class ReceiptThemeMode(val label: String, val shortLabel: String) {
    HASIL_BUMI("Mode Hasil Bumi", "Hasil Bumi"),
    STORE("Mode Toko", "Mode Toko")
}

enum class ReceiptSectionZone(
    val label: String,
    val canvasBadge: String,
    val description: String
) {
    HEADER(
        label = "Header",
        canvasBadge = "ZONA HEADER (Atas Tetap)",
        description = "Identitas usaha, logo, dan judul nota"
    ),
    MIDDLE(
        label = "Middle",
        canvasBadge = "ZONA MIDDLE (Melar Otomatis ↓)",
        description = "Info transaksi & daftar barang — memanjang ke bawah sesuai jumlah item"
    ),
    FOOTER(
        label = "Footer",
        canvasBadge = "ZONA FOOTER (Terdorong Otomatis ↓)",
        description = "Subtotal, total akhir, riwayat bayar, saldo, catatan & stempel/QR"
    );

    companion object {
        fun fromRaw(raw: String?): ReceiptSectionZone? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }
}

enum class ReceiptElementType(
    val displayName: String,
    val tokenTag: String,
    val isDynamicHeight: Boolean = false,
    val defaultZone: ReceiptSectionZone = ReceiptSectionZone.MIDDLE
) {
    HEADER_LOGO("Logo Header", "[Logo]", false, ReceiptSectionZone.HEADER),
    BUSINESS_NAME("Nama Usaha", "[Nama Usaha]", false, ReceiptSectionZone.HEADER),
    BUSINESS_CONTACT("Alamat & Telp", "[Alamat/Telp]", false, ReceiptSectionZone.HEADER),
    RECEIPT_TITLE("Judul Nota", "[Judul Nota]", false, ReceiptSectionZone.HEADER),
    PARTY_NAME("Nama Penjual / Pelanggan", "[Nama]", false, ReceiptSectionZone.MIDDLE),
    DATE_TIME("Tanggal & Waktu", "[Tanggal & Waktu]", false, ReceiptSectionZone.MIDDLE),
    COMMODITY_INFO("Barang / No. Nota", "[Barang/No]", false, ReceiptSectionZone.MIDDLE),
    ITEMS_GRID("Rincian Timbangan / Item", "[Rincian Item]", true, ReceiptSectionZone.MIDDLE),
    SUMMARY_SUBTOTAL("Ringkasan & Subtotal", "[Subtotal]", true, ReceiptSectionZone.FOOTER),
    GRAND_TOTAL("Total Akhir", "[Total Akhir]", false, ReceiptSectionZone.FOOTER),
    PAYMENT_HISTORY("Riwayat Pembayaran", "[History Pembayaran]", true, ReceiptSectionZone.FOOTER),
    PARTY_BALANCE("Saldo Pihak", "[Saldo]", false, ReceiptSectionZone.FOOTER),
    FOOTER_NOTE("Catatan Footer", "[Catatan Footer]", false, ReceiptSectionZone.FOOTER),
    FOOTER_IMAGE("Gambar / Stempel / QR", "[Gambar Footer]", false, ReceiptSectionZone.FOOTER),
    CUSTOM_TEXT("Teks Tambahan", "[Teks Bebas]", false, ReceiptSectionZone.MIDDLE);

    companion object {
        fun fromRaw(raw: String?): ReceiptElementType? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }
}

/**
 * A free-form draggable element placed inside one of 3 explicit vertical receipt zones:
 * HEADER (fixed height), MIDDLE (auto-expanding downward for any item/weighing count),
 * or FOOTER (automatically pushed below MIDDLE so it never collides with long item lists).
 *
 * Horizontal position & width are normalized (0f..1f); yUnits is zone-local vertical offset.
 */
data class ReceiptCanvasElement(
    val id: String,
    val type: ReceiptElementType,
    val xPercent: Float,
    val yUnits: Float,
    val widthPercent: Float,
    val scale: Float = 1.0f,
    val visible: Boolean = true,
    val alignment: ReceiptElementAlign = ReceiptElementAlign.LEFT,
    val bold: Boolean = false,
    val customLabel: String = "",
    val textColorHex: String = "",
    val bgColorHex: String = "",
    val showBorder: Boolean = false,
    val zOrder: Int = 0,
    val zone: ReceiptSectionZone = type.defaultZone
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("type", type.name)
        put("zone", zone.name)
        put("xPercent", xPercent.toDouble())
        put("yUnits", yUnits.toDouble())
        put("widthPercent", widthPercent.toDouble())
        put("scale", scale.toDouble())
        put("visible", visible)
        put("alignment", alignment.name)
        put("bold", bold)
        put("customLabel", customLabel)
        put("textColorHex", textColorHex)
        put("bgColorHex", bgColorHex)
        put("showBorder", showBorder)
        put("zOrder", zOrder)
    }

    companion object {
        fun fromJson(obj: JSONObject, configVersion: Int = 2, headerHeight: Float = 220f): ReceiptCanvasElement? {
            val type = ReceiptElementType.fromRaw(obj.optString("type")) ?: return null
            val id = obj.optString("id").ifBlank { type.name.lowercase() }
            val explicitZone = ReceiptSectionZone.fromRaw(obj.optString("zone"))
            val rawY = obj.optDouble("yUnits", 20.0).toFloat()

            val resolvedZone: ReceiptSectionZone
            val localY: Float
            if (configVersion >= 2 && explicitZone != null) {
                resolvedZone = explicitZone
                localY = rawY.coerceIn(0f, 1600f)
            } else {
                // Backward-compatible migration from legacy v1 absolute coordinates
                resolvedZone = explicitZone ?: type.defaultZone
                localY = when (resolvedZone) {
                    ReceiptSectionZone.HEADER -> rawY.coerceIn(0f, (headerHeight - 20f).coerceAtLeast(40f))
                    ReceiptSectionZone.MIDDLE -> (rawY - headerHeight).coerceIn(12f, 900f)
                    ReceiptSectionZone.FOOTER -> (rawY - 620f).coerceIn(14f, 1200f)
                }
            }

            return ReceiptCanvasElement(
                id = id,
                type = type,
                xPercent = obj.optDouble("xPercent", 0.04).toFloat().coerceIn(0f, 0.94f),
                yUnits = localY,
                widthPercent = obj.optDouble("widthPercent", 0.92).toFloat().coerceIn(0.10f, 1.0f),
                scale = obj.optDouble("scale", 1.0).toFloat().coerceIn(0.6f, 2.2f),
                visible = obj.optBoolean("visible", true),
                alignment = ReceiptElementAlign.fromRaw(obj.optString("alignment")),
                bold = obj.optBoolean("bold", false),
                customLabel = obj.optString("customLabel", "").take(120),
                textColorHex = obj.optString("textColorHex", "").take(9),
                bgColorHex = obj.optString("bgColorHex", "").take(9),
                showBorder = obj.optBoolean("showBorder", false),
                zOrder = obj.optInt("zOrder", 0),
                zone = resolvedZone
            )
        }
    }
}

data class ReceiptDesignConfig(
    val paperBgHex: String = "#FAFAF7",
    val primaryHex: String = "#0F3D2E",
    val secondaryHex: String = "#1F5E48",
    val accentHex: String = "#F4B840",
    val textPrimaryHex: String = "#111827",
    val textSecondaryHex: String = "#4B5563",
    val dividerHex: String = "#9CA3AF",
    val tableBgHex: String = "#F1F5F3",
    val tableBorderHex: String = "#C2D0C8",
    val headerStyle: ReceiptHeaderStyle = ReceiptHeaderStyle.SOLID_BANNER,
    val headerHeightUnits: Float = 220f,
    val headerBgHex: String = "#0F3D2E",
    val headerBgEndHex: String = "#1D6B52",
    val headerTextHex: String = "#FFFFFF",
    val headerSubtextHex: String = "#D1FAE5",
    val accentStripHex: String = "#F4B840",
    val footerStyle: ReceiptFooterStyle = ReceiptFooterStyle.TINTED_BAND,
    val footerBgHex: String = "#F1F5F3",
    val footerTextHex: String = "#374151",
    val footerNoteText: String = "Terima kasih atas kerja samanya.",
    val footerImageOpacity: Float = 0.92f,
    val elements: List<ReceiptCanvasElement> = defaultCanvasElements()
) {
    fun toJsonString(): String {
        val root = JSONObject().apply {
            put("v", 2)
            put("paperBgHex", paperBgHex)
            put("primaryHex", primaryHex)
            put("secondaryHex", secondaryHex)
            put("accentHex", accentHex)
            put("textPrimaryHex", textPrimaryHex)
            put("textSecondaryHex", textSecondaryHex)
            put("dividerHex", dividerHex)
            put("tableBgHex", tableBgHex)
            put("tableBorderHex", tableBorderHex)
            put("headerStyle", headerStyle.name)
            put("headerHeightUnits", headerHeightUnits.toDouble())
            put("headerBgHex", headerBgHex)
            put("headerBgEndHex", headerBgEndHex)
            put("headerTextHex", headerTextHex)
            put("headerSubtextHex", headerSubtextHex)
            put("accentStripHex", accentStripHex)
            put("footerStyle", footerStyle.name)
            put("footerBgHex", footerBgHex)
            put("footerTextHex", footerTextHex)
            put("footerNoteText", footerNoteText.take(240))
            put("footerImageOpacity", footerImageOpacity.toDouble())
            val arr = JSONArray()
            elements.take(24).forEach { arr.put(it.toJson()) }
            put("elements", arr)
        }
        return root.toString()
    }

    companion object {
        const val REFERENCE_WIDTH_PX = 920f
        const val REFERENCE_HEIGHT_UNITS = 1400f

        fun fromJsonString(raw: String?): ReceiptDesignConfig {
            if (raw.isNullOrBlank()) return ReceiptDesignConfig()
            return try {
                val obj = JSONObject(raw)
                val version = obj.optInt("v", 1)
                val parsedHeaderHeight = obj.optDouble("headerHeightUnits", 220.0).toFloat().coerceIn(130f, 340f)
                val arr = obj.optJSONArray("elements")
                val parsedElements = buildList {
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val itemObj = arr.optJSONObject(i) ?: continue
                            ReceiptCanvasElement.fromJson(itemObj, version, parsedHeaderHeight)?.let { add(it) }
                        }
                    }
                }.ifEmpty { defaultCanvasElements() }

                ReceiptDesignConfig(
                    paperBgHex = sanitizeHex(obj.optString("paperBgHex"), "#FAFAF7"),
                    primaryHex = sanitizeHex(obj.optString("primaryHex"), "#0F3D2E"),
                    secondaryHex = sanitizeHex(obj.optString("secondaryHex"), "#1F5E48"),
                    accentHex = sanitizeHex(obj.optString("accentHex"), "#F4B840"),
                    textPrimaryHex = sanitizeHex(obj.optString("textPrimaryHex"), "#111827"),
                    textSecondaryHex = sanitizeHex(obj.optString("textSecondaryHex"), "#4B5563"),
                    dividerHex = sanitizeHex(obj.optString("dividerHex"), "#9CA3AF"),
                    tableBgHex = sanitizeHex(obj.optString("tableBgHex"), "#F1F5F3"),
                    tableBorderHex = sanitizeHex(obj.optString("tableBorderHex"), "#C2D0C8"),
                    headerStyle = ReceiptHeaderStyle.fromRaw(obj.optString("headerStyle")),
                    headerHeightUnits = obj.optDouble("headerHeightUnits", 220.0).toFloat().coerceIn(130f, 340f),
                    headerBgHex = sanitizeHex(obj.optString("headerBgHex"), "#0F3D2E"),
                    headerBgEndHex = sanitizeHex(obj.optString("headerBgEndHex"), "#1D6B52"),
                    headerTextHex = sanitizeHex(obj.optString("headerTextHex"), "#FFFFFF"),
                    headerSubtextHex = sanitizeHex(obj.optString("headerSubtextHex"), "#D1FAE5"),
                    accentStripHex = sanitizeHex(obj.optString("accentStripHex"), "#F4B840"),
                    footerStyle = ReceiptFooterStyle.fromRaw(obj.optString("footerStyle")),
                    footerBgHex = sanitizeHex(obj.optString("footerBgHex"), "#F1F5F3"),
                    footerTextHex = sanitizeHex(obj.optString("footerTextHex"), "#374151"),
                    footerNoteText = obj.optString("footerNoteText", "Terima kasih atas kerja samanya.").take(240),
                    footerImageOpacity = obj.optDouble("footerImageOpacity", 0.92).toFloat().coerceIn(0.15f, 1.0f),
                    elements = parsedElements
                )
            } catch (_: Exception) {
                ReceiptDesignConfig()
            }
        }

        fun sanitizeHex(raw: String?, fallback: String): String {
            val cleaned = raw?.trim().orEmpty()
            return if (cleaned.matches(Regex("^#([A-Fa-f0-9]{6}|[A-Fa-f0-9]{8})$"))) {
                cleaned.uppercase()
            } else {
                fallback
            }
        }

        /**
         * Ready-to-use default 3-zone layout (zero-config, crisp out-of-the-box for both Hasil Bumi & Toko):
         * - HEADER: Logo, Business Name, Address/Phone, Receipt Title
         * - MIDDLE (Auto-Expand ↓): Party Name, Date/Time, Commodity/Order No, Items/Weights Grid
         * - FOOTER (Auto-Pushed ↓): Summary/Subtotal, Grand Total, Payment History, Balance, Footer Note, Stamp/QR
         */
        fun defaultCanvasElements(): List<ReceiptCanvasElement> = listOf(
            // === ZONE 1: HEADER ===
            ReceiptCanvasElement(
                id = "header_logo",
                type = ReceiptElementType.HEADER_LOGO,
                zone = ReceiptSectionZone.HEADER,
                xPercent = 0.04f,
                yUnits = 34f,
                widthPercent = 0.16f,
                scale = 1.0f,
                visible = true,
                alignment = ReceiptElementAlign.LEFT,
                zOrder = 2
            ),
            ReceiptCanvasElement(
                id = "business_name",
                type = ReceiptElementType.BUSINESS_NAME,
                zone = ReceiptSectionZone.HEADER,
                xPercent = 0.06f,
                yUnits = 34f,
                widthPercent = 0.88f,
                scale = 1.0f,
                visible = true,
                alignment = ReceiptElementAlign.CENTER,
                bold = true,
                zOrder = 3
            ),
            ReceiptCanvasElement(
                id = "business_contact",
                type = ReceiptElementType.BUSINESS_CONTACT,
                zone = ReceiptSectionZone.HEADER,
                xPercent = 0.08f,
                yUnits = 94f,
                widthPercent = 0.84f,
                scale = 0.95f,
                visible = true,
                alignment = ReceiptElementAlign.CENTER,
                zOrder = 3
            ),
            ReceiptCanvasElement(
                id = "receipt_title",
                type = ReceiptElementType.RECEIPT_TITLE,
                zone = ReceiptSectionZone.HEADER,
                xPercent = 0.18f,
                yUnits = 156f,
                widthPercent = 0.64f,
                scale = 0.95f,
                visible = true,
                alignment = ReceiptElementAlign.CENTER,
                bold = true,
                zOrder = 3
            ),
            // === ZONE 2: MIDDLE (Auto-Expand ↓) ===
            ReceiptCanvasElement(
                id = "party_name",
                type = ReceiptElementType.PARTY_NAME,
                zone = ReceiptSectionZone.MIDDLE,
                xPercent = 0.04f,
                yUnits = 22f,
                widthPercent = 0.50f,
                scale = 1.0f,
                visible = true,
                alignment = ReceiptElementAlign.LEFT,
                bold = true,
                customLabel = "Nama",
                zOrder = 4
            ),
            ReceiptCanvasElement(
                id = "date_time",
                type = ReceiptElementType.DATE_TIME,
                zone = ReceiptSectionZone.MIDDLE,
                xPercent = 0.54f,
                yUnits = 22f,
                widthPercent = 0.42f,
                scale = 0.95f,
                visible = true,
                alignment = ReceiptElementAlign.RIGHT,
                bold = true,
                customLabel = "Tanggal",
                zOrder = 4
            ),
            ReceiptCanvasElement(
                id = "commodity_info",
                type = ReceiptElementType.COMMODITY_INFO,
                zone = ReceiptSectionZone.MIDDLE,
                xPercent = 0.04f,
                yUnits = 84f,
                widthPercent = 0.92f,
                scale = 1.0f,
                visible = true,
                alignment = ReceiptElementAlign.LEFT,
                bold = true,
                customLabel = "Barang",
                zOrder = 4
            ),
            ReceiptCanvasElement(
                id = "items_grid",
                type = ReceiptElementType.ITEMS_GRID,
                zone = ReceiptSectionZone.MIDDLE,
                xPercent = 0.04f,
                yUnits = 148f,
                widthPercent = 0.92f,
                scale = 1.0f,
                visible = true,
                alignment = ReceiptElementAlign.LEFT,
                showBorder = true,
                zOrder = 5
            ),
            // === ZONE 3: FOOTER (Auto-Pushed below Middle ↓) ===
            ReceiptCanvasElement(
                id = "summary_subtotal",
                type = ReceiptElementType.SUMMARY_SUBTOTAL,
                zone = ReceiptSectionZone.FOOTER,
                xPercent = 0.04f,
                yUnits = 20f,
                widthPercent = 0.92f,
                scale = 1.0f,
                visible = true,
                alignment = ReceiptElementAlign.LEFT,
                customLabel = "Ringkasan",
                zOrder = 6
            ),
            ReceiptCanvasElement(
                id = "grand_total",
                type = ReceiptElementType.GRAND_TOTAL,
                zone = ReceiptSectionZone.FOOTER,
                xPercent = 0.04f,
                yUnits = 216f,
                widthPercent = 0.92f,
                scale = 1.05f,
                visible = true,
                alignment = ReceiptElementAlign.CENTER,
                bold = true,
                customLabel = "TOTAL AKHIR",
                showBorder = true,
                zOrder = 7
            ),
            ReceiptCanvasElement(
                id = "payment_history",
                type = ReceiptElementType.PAYMENT_HISTORY,
                zone = ReceiptSectionZone.FOOTER,
                xPercent = 0.04f,
                yUnits = 320f,
                widthPercent = 0.92f,
                scale = 0.95f,
                visible = true,
                alignment = ReceiptElementAlign.LEFT,
                customLabel = "Riwayat Pembayaran",
                zOrder = 8
            ),
            ReceiptCanvasElement(
                id = "party_balance",
                type = ReceiptElementType.PARTY_BALANCE,
                zone = ReceiptSectionZone.FOOTER,
                xPercent = 0.04f,
                yUnits = 475f,
                widthPercent = 0.92f,
                scale = 0.95f,
                visible = true,
                alignment = ReceiptElementAlign.LEFT,
                bold = true,
                showBorder = true,
                zOrder = 9
            ),
            ReceiptCanvasElement(
                id = "footer_note",
                type = ReceiptElementType.FOOTER_NOTE,
                zone = ReceiptSectionZone.FOOTER,
                xPercent = 0.04f,
                yUnits = 585f,
                widthPercent = 0.66f,
                scale = 0.95f,
                visible = true,
                alignment = ReceiptElementAlign.LEFT,
                zOrder = 10
            ),
            ReceiptCanvasElement(
                id = "footer_image",
                type = ReceiptElementType.FOOTER_IMAGE,
                zone = ReceiptSectionZone.FOOTER,
                xPercent = 0.72f,
                yUnits = 565f,
                widthPercent = 0.24f,
                scale = 1.0f,
                visible = true,
                alignment = ReceiptElementAlign.RIGHT,
                zOrder = 11
            )
        )

        fun autoTidyElements(current: List<ReceiptCanvasElement>, headerHeight: Float): List<ReceiptCanvasElement> {
            val defaultsByType = defaultCanvasElements().associateBy { it.type }
            return current.map { el ->
                val ref = defaultsByType[el.type]
                if (ref != null) {
                    val targetY = if (ref.zone == ReceiptSectionZone.HEADER) {
                        ref.yUnits.coerceAtMost((headerHeight - 40f).coerceAtLeast(20f))
                    } else {
                        ref.yUnits
                    }
                    el.copy(
                        zone = ref.zone,
                        xPercent = ref.xPercent,
                        yUnits = targetY,
                        widthPercent = ref.widthPercent,
                        alignment = ref.alignment
                    )
                } else {
                    el.copy(xPercent = 0.04f, widthPercent = 0.92f)
                }
            }
        }
    }
}

/**
 * Firestore document representation stored under /users/{userId}/receiptTemplates/{templateId}.
 * Strictly matches firestore.rules (no 'id' written into map, no 'is'-prefixed Boolean fields).
 */
@Keep
@IgnoreExtraProperties
data class ReceiptTemplateDocument(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val builtInKey: String = "",
    val configJson: String = "",
    val headerLogoBase64: String = "",
    val footerImageBase64: String = "",
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Resolved UI & rendering model representing either a built-in starter preset or a Cloud-saved preset.
 */
data class ReceiptDesignPreset(
    val id: String,
    val name: String,
    val builtInKey: String = "",
    val config: ReceiptDesignConfig = ReceiptDesignConfig(),
    val headerLogoBase64: String = "",
    val footerImageBase64: String = "",
    val sortOrder: Int = 0,
    val cloudSaved: Boolean = false,
    val createdAt: Timestamp? = null
) {
    fun toCacheJsonString(): String = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("builtInKey", builtInKey)
        put("configJson", config.toJsonString())
        put("headerLogoBase64", headerLogoBase64)
        put("footerImageBase64", footerImageBase64)
        put("sortOrder", sortOrder)
        put("cloudSaved", cloudSaved)
    }.toString()

    companion object {
        fun fromDocument(doc: ReceiptTemplateDocument): ReceiptDesignPreset = ReceiptDesignPreset(
            id = doc.id,
            name = doc.name.ifBlank { "Tema Nota" },
            builtInKey = doc.builtInKey,
            config = ReceiptDesignConfig.fromJsonString(doc.configJson),
            headerLogoBase64 = doc.headerLogoBase64,
            footerImageBase64 = doc.footerImageBase64,
            sortOrder = doc.sortOrder.toInt(),
            cloudSaved = true,
            createdAt = doc.createdAt
        )

        fun fromCacheJsonString(raw: String?): ReceiptDesignPreset? {
            if (raw.isNullOrBlank()) return null
            return try {
                val obj = JSONObject(raw)
                ReceiptDesignPreset(
                    id = obj.optString("id", ReceiptBuiltInPresets.CLASSIC_GREEN_ID),
                    name = obj.optString("name", "Klasik Gudang Hijau"),
                    builtInKey = obj.optString("builtInKey", ""),
                    config = ReceiptDesignConfig.fromJsonString(obj.optString("configJson")),
                    headerLogoBase64 = obj.optString("headerLogoBase64", ""),
                    footerImageBase64 = obj.optString("footerImageBase64", ""),
                    sortOrder = obj.optInt("sortOrder", 0),
                    cloudSaved = obj.optBoolean("cloudSaved", false)
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

object ReceiptBuiltInPresets {
    const val CLASSIC_GREEN_ID = "builtin_classic_green"
    const val MODERN_BLUE_ID = "builtin_modern_blue"
    const val MINIMAL_MONO_ID = "builtin_minimal_mono"
    const val PREMIUM_GOLD_ID = "builtin_premium_gold"

    val defaultPreset: ReceiptDesignPreset by lazy { all().first() }
    val defaultStorePreset: ReceiptDesignPreset by lazy { all().first { it.id == MODERN_BLUE_ID } }

    fun all(): List<ReceiptDesignPreset> = listOf(
        ReceiptDesignPreset(
            id = CLASSIC_GREEN_ID,
            name = "Klasik Gudang Hijau",
            builtInKey = CLASSIC_GREEN_ID,
            sortOrder = 0,
            cloudSaved = false,
            config = ReceiptDesignConfig(
                paperBgHex = "#FAFAF7",
                primaryHex = "#0F3D2E",
                secondaryHex = "#1E5C47",
                accentHex = "#F4B840",
                textPrimaryHex = "#111827",
                textSecondaryHex = "#4B5563",
                dividerHex = "#9CA3AF",
                tableBgHex = "#F1F5F3",
                tableBorderHex = "#C2D0C8",
                headerStyle = ReceiptHeaderStyle.SOLID_BANNER,
                headerHeightUnits = 220f,
                headerBgHex = "#0F3D2E",
                headerBgEndHex = "#1B5E48",
                headerTextHex = "#FFFFFF",
                headerSubtextHex = "#D1FAE5",
                accentStripHex = "#F4B840",
                footerStyle = ReceiptFooterStyle.TINTED_BAND,
                footerBgHex = "#EFF6F2",
                footerTextHex = "#1F2937",
                footerNoteText = "Terima kasih atas kerja samanya.",
                elements = ReceiptDesignConfig.defaultCanvasElements()
            )
        ),
        ReceiptDesignPreset(
            id = MODERN_BLUE_ID,
            name = "Biru Modern Toko",
            builtInKey = MODERN_BLUE_ID,
            sortOrder = 1,
            cloudSaved = false,
            config = ReceiptDesignConfig(
                paperBgHex = "#FFFFFF",
                primaryHex = "#0284C7",
                secondaryHex = "#0F766E",
                accentHex = "#0EA5E9",
                textPrimaryHex = "#0F172A",
                textSecondaryHex = "#475569",
                dividerHex = "#CBD5E1",
                tableBgHex = "#F0F9FF",
                tableBorderHex = "#BAE6FD",
                headerStyle = ReceiptHeaderStyle.GRADIENT_MODERN,
                headerHeightUnits = 225f,
                headerBgHex = "#0369A1",
                headerBgEndHex = "#0D9488",
                headerTextHex = "#FFFFFF",
                headerSubtextHex = "#E0F2FE",
                accentStripHex = "#38BDF8",
                footerStyle = ReceiptFooterStyle.TOP_DIVIDER,
                footerBgHex = "#F0F9FF",
                footerTextHex = "#0F172A",
                footerNoteText = "Barang yang sudah diterima harap dicek kembali. Terima kasih.",
                elements = ReceiptDesignConfig.defaultCanvasElements()
            )
        ),
        ReceiptDesignPreset(
            id = MINIMAL_MONO_ID,
            name = "Minimalis Elegan",
            builtInKey = MINIMAL_MONO_ID,
            sortOrder = 2,
            cloudSaved = false,
            config = ReceiptDesignConfig(
                paperBgHex = "#FFFFFF",
                primaryHex = "#111827",
                secondaryHex = "#374151",
                accentHex = "#111827",
                textPrimaryHex = "#111827",
                textSecondaryHex = "#4B5563",
                dividerHex = "#D1D5DB",
                tableBgHex = "#F9FAFB",
                tableBorderHex = "#D1D5DB",
                headerStyle = ReceiptHeaderStyle.MINIMAL_LINE,
                headerHeightUnits = 210f,
                headerBgHex = "#FFFFFF",
                headerBgEndHex = "#F3F4F6",
                headerTextHex = "#111827",
                headerSubtextHex = "#4B5563",
                accentStripHex = "#111827",
                footerStyle = ReceiptFooterStyle.PLAIN,
                footerBgHex = "#F9FAFB",
                footerTextHex = "#374151",
                footerNoteText = "Simpan nota ini sebagai bukti transaksi yang sah.",
                elements = ReceiptDesignConfig.defaultCanvasElements()
            )
        ),
        ReceiptDesignPreset(
            id = PREMIUM_GOLD_ID,
            name = "Emas Premium",
            builtInKey = PREMIUM_GOLD_ID,
            sortOrder = 3,
            cloudSaved = false,
            config = ReceiptDesignConfig(
                paperBgHex = "#FFFDF7",
                primaryHex = "#1C1917",
                secondaryHex = "#44403C",
                accentHex = "#D97706",
                textPrimaryHex = "#1C1917",
                textSecondaryHex = "#57534E",
                dividerHex = "#D6D3D1",
                tableBgHex = "#FEF3C7",
                tableBorderHex = "#F59E0B",
                headerStyle = ReceiptHeaderStyle.CURVED_WAVE,
                headerHeightUnits = 235f,
                headerBgHex = "#1C1917",
                headerBgEndHex = "#3F3A36",
                headerTextHex = "#FDE68A",
                headerSubtextHex = "#F5F5F4",
                accentStripHex = "#D97706",
                footerStyle = ReceiptFooterStyle.FRAMED_BOX,
                footerBgHex = "#FEF9EE",
                footerTextHex = "#292524",
                footerNoteText = "Terima kasih telah bermitra bersama kami.",
                elements = ReceiptDesignConfig.defaultCanvasElements()
            )
        )
    )

    fun findById(id: String?): ReceiptDesignPreset? =
        all().firstOrNull { it.id == id || it.builtInKey == id }
}

data class ReceiptColorPalettePreset(
    val name: String,
    val paperBgHex: String,
    val primaryHex: String,
    val secondaryHex: String,
    val accentHex: String,
    val headerBgHex: String,
    val headerBgEndHex: String,
    val headerTextHex: String,
    val headerSubtextHex: String,
    val tableBgHex: String,
    val tableBorderHex: String,
    val footerBgHex: String,
    val footerTextHex: String
)

object ReceiptColorPalettes {
    val swatches: List<String> = listOf(
        "#0F3D2E", "#14532D", "#0369A1", "#1D4ED8", "#0F766E",
        "#7C2D12", "#991B1B", "#581C87", "#1C1917", "#111827",
        "#F4B840", "#D97706", "#38BDF8", "#10B981", "#E11D48",
        "#FAFAF7", "#FFFFFF", "#FFFDF7", "#F0F9FF", "#F1F5F3",
        "#FEF3C7", "#E2E8F0", "#475569", "#000000"
    )

    val curated: List<ReceiptColorPalettePreset> = listOf(
        ReceiptColorPalettePreset(
            name = "Zamrud Gudang",
            paperBgHex = "#FAFAF7",
            primaryHex = "#0F3D2E",
            secondaryHex = "#1B5E48",
            accentHex = "#F4B840",
            headerBgHex = "#0F3D2E",
            headerBgEndHex = "#1B5E48",
            headerTextHex = "#FFFFFF",
            headerSubtextHex = "#D1FAE5",
            tableBgHex = "#F1F5F3",
            tableBorderHex = "#C2D0C8",
            footerBgHex = "#EFF6F2",
            footerTextHex = "#1F2937"
        ),
        ReceiptColorPalettePreset(
            name = "Biru Samudra",
            paperBgHex = "#FFFFFF",
            primaryHex = "#0284C7",
            secondaryHex = "#0D9488",
            accentHex = "#38BDF8",
            headerBgHex = "#0369A1",
            headerBgEndHex = "#0D9488",
            headerTextHex = "#FFFFFF",
            headerSubtextHex = "#E0F2FE",
            tableBgHex = "#F0F9FF",
            tableBorderHex = "#BAE6FD",
            footerBgHex = "#F0F9FF",
            footerTextHex = "#0F172A"
        ),
        ReceiptColorPalettePreset(
            name = "Arang & Emas",
            paperBgHex = "#FFFDF7",
            primaryHex = "#1C1917",
            secondaryHex = "#44403C",
            accentHex = "#D97706",
            headerBgHex = "#1C1917",
            headerBgEndHex = "#3F3A36",
            headerTextHex = "#FDE68A",
            headerSubtextHex = "#F5F5F4",
            tableBgHex = "#FEF3C7",
            tableBorderHex = "#F59E0B",
            footerBgHex = "#FEF9EE",
            footerTextHex = "#292524"
        ),
        ReceiptColorPalettePreset(
            name = "Merah Bata Rempah",
            paperBgHex = "#FFFBF5",
            primaryHex = "#7C2D12",
            secondaryHex = "#B45309",
            accentHex = "#F59E0B",
            headerBgHex = "#7C2D12",
            headerBgEndHex = "#9A3412",
            headerTextHex = "#FFFFFF",
            headerSubtextHex = "#FFEDD5",
            tableBgHex = "#FFF7ED",
            tableBorderHex = "#FDBA74",
            footerBgHex = "#FFF7ED",
            footerTextHex = "#431407"
        ),
        ReceiptColorPalettePreset(
            name = "Kertas Putih Bersih",
            paperBgHex = "#FFFFFF",
            primaryHex = "#111827",
            secondaryHex = "#374151",
            accentHex = "#111827",
            headerBgHex = "#FFFFFF",
            headerBgEndHex = "#F3F4F6",
            headerTextHex = "#111827",
            headerSubtextHex = "#4B5563",
            tableBgHex = "#F9FAFB",
            tableBorderHex = "#D1D5DB",
            footerBgHex = "#F9FAFB",
            footerTextHex = "#374151"
        ),
        ReceiptColorPalettePreset(
            name = "Indigo Korporat",
            paperBgHex = "#F8FAFC",
            primaryHex = "#1E3A8A",
            secondaryHex = "#3730A3",
            accentHex = "#60A5FA",
            headerBgHex = "#1E3A8A",
            headerBgEndHex = "#312E81",
            headerTextHex = "#FFFFFF",
            headerSubtextHex = "#DBEAFE",
            tableBgHex = "#EFF6FF",
            tableBorderHex = "#BFDBFE",
            footerBgHex = "#EFF6FF",
            footerTextHex = "#1E293B"
        )
    )
}
