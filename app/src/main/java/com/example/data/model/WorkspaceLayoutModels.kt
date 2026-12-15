package com.example.data.model

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/**
 * 6-unit responsive grid width span so 1-col (Full), 2-col (Half), and 3-col (Third) widgets
 * pack cleanly across both compact phones and wide tablets without overlap.
 */
enum class WidgetSpan(val units: Int, val label: String, val shortLabel: String) {
    FULL(6, "Penuh (1 Kolom)", "Penuh"),
    HALF(3, "Setengah (2 Kolom)", "½ Kol"),
    THIRD(2, "Sepertiga (3 Kolom)", "⅓ Kol");

    companion object {
        fun fromRaw(raw: String?): WidgetSpan =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FULL
    }
}

enum class WidgetSizeScale(val factor: Float, val label: String, val shortLabel: String) {
    COMPACT(0.86f, "Ringkas (85%)", "85%"),
    NORMAL(1.00f, "Normal (100%)", "100%"),
    LARGE(1.14f, "Besar (115%)", "115%"),
    XLARGE(1.28f, "Ekstra (130%)", "130%");

    companion object {
        fun fromRaw(raw: String?): WidgetSizeScale =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}

enum class LayoutDensity(val factor: Float, val label: String) {
    COMPACT(0.84f, "Rapat"),
    NORMAL(1.00f, "Normal"),
    SPACIOUS(1.22f, "Lega");

    companion object {
        fun fromRaw(raw: String?): LayoutDensity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}

enum class WidgetHostTarget(val label: String, val shortLabel: String) {
    DASHBOARD_HASIL_BUMI("Dashboard Hasil Bumi", "Dash. Hasil Bumi"),
    DASHBOARD_STORE("Dashboard Mode Toko", "Dash. Mode Toko"),
    MENU_BUKU_BESAR("Menu Buku Besar & Neraca", "Buku Besar"),
    MENU_RIWAYAT("Menu Riwayat Transaksi", "Riwayat"),
    MENU_STOCK_TOKO("Menu Buku Stok Toko", "Buku Stok"),
    MENU_CUSTOMERS("Menu Nasabah & Pelanggan", "Pelanggan"),
    UNPLACED("Daftar Widget (Belum Dipasang)", "Disimpan");

    companion object {
        fun fromRaw(raw: String?): WidgetHostTarget =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNPLACED
    }
}

enum class MenuLayoutScope(
    val title: String,
    val subtitle: String,
    val modeBadge: String,
    val supportsGridColumns: Boolean,
    val minGridColumns: Int,
    val maxGridColumns: Int,
    val defaultGridColumns: Int,
    val supportsSplitRatio: Boolean,
    val colALabel: String,
    val colBLabel: String,
    val colCLabel: String
) {
    NOTA_ECERAN(
        title = "Nota Eceran",
        subtitle = "Susunan kolom penjual/barang, label & hide mode nasabah, default pot %/kg, harga & pembulatan berdampingan",
        modeBadge = "Hasil Bumi",
        supportsGridColumns = false,
        minGridColumns = 1,
        maxGridColumns = 2,
        defaultGridColumns = 1,
        supportsSplitRatio = true,
        colALabel = "Nama Penjual / Harga",
        colBLabel = "Barang / Pembulatan",
        colCLabel = "Panel Pembayaran"
    ),
    NOTA_TIMBANG(
        title = "Nota Timbang (30 / 300)",
        subtitle = "Jumlah kolom kotak timbangan, susunan form dock, default potongan & pembulatan",
        modeBadge = "Hasil Bumi",
        supportsGridColumns = true,
        minGridColumns = 2,
        maxGridColumns = 5,
        defaultGridColumns = 3,
        supportsSplitRatio = true,
        colALabel = "No. Kotak",
        colBLabel = "Berat (Kg)",
        colCLabel = "Panel Ringkasan"
    ),
    STORE_POS(
        title = "Kasir Penjualan Toko (POS)",
        subtitle = "Kolom katalog barang, skala tombol bayar, teks nominal & rasio keranjang",
        modeBadge = "Mode Toko",
        supportsGridColumns = true,
        minGridColumns = 1,
        maxGridColumns = 4,
        defaultGridColumns = 2,
        supportsSplitRatio = true,
        colALabel = "Nama Produk",
        colBLabel = "Qty & Satuan",
        colCLabel = "Harga / Total"
    ),
    STORE_PURCHASING(
        title = "Beli Stok Supplier",
        subtitle = "Kepadatan daftar belanja stok, proporsi kolom & ukuran tombol aksi",
        modeBadge = "Mode Toko",
        supportsGridColumns = false,
        minGridColumns = 1,
        maxGridColumns = 2,
        defaultGridColumns = 1,
        supportsSplitRatio = true,
        colALabel = "Barang",
        colBLabel = "Qty Masuk",
        colCLabel = "Harga Beli"
    ),
    RIWAYAT_HB(
        title = "Riwayat Transaksi Hasil Bumi",
        subtitle = "Kepadatan daftar nota, lebar kolom Penjual / Berat / Total & ringkasan",
        modeBadge = "Hasil Bumi",
        supportsGridColumns = false,
        minGridColumns = 1,
        maxGridColumns = 2,
        defaultGridColumns = 1,
        supportsSplitRatio = true,
        colALabel = "Penjual / Barang",
        colBLabel = "Berat Netto",
        colCLabel = "Total Harga"
    ),
    STORE_HISTORY(
        title = "Riwayat Penjualan & Beli Toko",
        subtitle = "Kepadatan baris faktur, proporsi kolom & skala tombol cetak/WA",
        modeBadge = "Mode Toko",
        supportsGridColumns = false,
        minGridColumns = 1,
        maxGridColumns = 2,
        defaultGridColumns = 1,
        supportsSplitRatio = true,
        colALabel = "No. Nota / Pihak",
        colBLabel = "Item & Status",
        colCLabel = "Nominal"
    ),
    STORE_STOCK(
        title = "Buku Stok & Manufaktur Toko",
        subtitle = "Kolom kartu stok, proporsi kolom Barang / Sisa / Modal-Jual & kerapatan",
        modeBadge = "Mode Toko",
        supportsGridColumns = true,
        minGridColumns = 1,
        maxGridColumns = 3,
        defaultGridColumns = 1,
        supportsSplitRatio = false,
        colALabel = "Nama Produk",
        colBLabel = "Stok Sisa",
        colCLabel = "Harga / Nilai"
    ),
    BUKU_BESAR(
        title = "Buku Besar, Kas & Laba Rugi",
        subtitle = "Kolom kartu saldo, kepadatan tabel neraca & posisi ringkasan atas/bawah",
        modeBadge = "Gabungan",
        supportsGridColumns = true,
        minGridColumns = 1,
        maxGridColumns = 4,
        defaultGridColumns = 2,
        supportsSplitRatio = false,
        colALabel = "Akun / Pos",
        colBLabel = "Mutasi / Qty",
        colCLabel = "Saldo Akhir"
    ),
    CUSTOMERS_DEBT(
        title = "Nasabah, Pelanggan & Utang-Piutang",
        subtitle = "Kepadatan baris nasabah, lebar kolom Nama / Status / Saldo & panel detail",
        modeBadge = "Gabungan",
        supportsGridColumns = false,
        minGridColumns = 1,
        maxGridColumns = 2,
        defaultGridColumns = 1,
        supportsSplitRatio = true,
        colALabel = "Nama Pihak",
        colBLabel = "Kategori",
        colCLabel = "Saldo Utang/Piutang"
    ),
    REKAP_HISTORIS(
        title = "Rekap Historis & Analisis",
        subtitle = "Proporsi kolom tabel rekap periode, skala angka & posisi ringkasan",
        modeBadge = "Hasil Bumi",
        supportsGridColumns = false,
        minGridColumns = 1,
        maxGridColumns = 2,
        defaultGridColumns = 1,
        supportsSplitRatio = true,
        colALabel = "Periode / Komoditas",
        colBLabel = "Total Kg",
        colCLabel = "Total Rupiah"
    ),
    DRAFT_EXPENSE(
        title = "Antrean Draf, Pengeluaran & Lainnya",
        subtitle = "Kepadatan kartu review karyawan, buku pengeluaran, mutasi kas & intercom",
        modeBadge = "Gabungan",
        supportsGridColumns = false,
        minGridColumns = 1,
        maxGridColumns = 2,
        defaultGridColumns = 1,
        supportsSplitRatio = true,
        colALabel = "Keterangan",
        colBLabel = "Tanggal / Petugas",
        colCLabel = "Nominal / Kg"
    );

    companion object {
        fun fromRaw(raw: String?): MenuLayoutScope? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }
}

/**
 * Central widget metadata registered in [AppWidgetRegistry].
 * Any future developer-created UI/widget registers here with [isAddOnDiscovery] = true
 * so the app automatically notifies users and lets them place it anywhere.
 */
@Immutable
data class RegisteredWidgetMeta(
    val id: String,
    val title: String,
    val categoryLabel: String,
    val defaultHost: WidgetHostTarget,
    val defaultSpan: WidgetSpan = WidgetSpan.FULL,
    val defaultScale: WidgetSizeScale = WidgetSizeScale.NORMAL,
    val lockedVisible: Boolean = false,
    val isAddOnDiscovery: Boolean = false,
    val dataSourceFlow: String = "",
    val displayedDataSummary: String = "",
    val supportedHosts: List<WidgetHostTarget> = listOf(defaultHost)
)

/**
 * Per-widget placement & geometry state (NO color fields — app palette stays locked).
 */
@Immutable
data class WidgetPlacementSpec(
    val widgetId: String,
    val hostTarget: WidgetHostTarget,
    val orderIndex: Int,
    val span: WidgetSpan = WidgetSpan.FULL,
    val sizeScale: WidgetSizeScale = WidgetSizeScale.NORMAL,
    val visible: Boolean = true
)

/**
 * Metadata for an individually customizable form field, selector, or block inside a menu.
 * Allows users to hide/show, hide label text, rename label(s), resize width, reorder,
 * and place adjacent fields side-by-side in the same row.
 */
@Immutable
data class MenuFieldMeta(
    val id: String,
    val scope: MenuLayoutScope,
    val sectionLabel: String,
    val defaultLabel: String,
    val defaultSecondaryLabel: String = "",
    val supportsHide: Boolean = true,
    val supportsHideLabel: Boolean = true,
    val supportsRename: Boolean = true,
    val supportsInline: Boolean = true,
    val defaultWidthPercent: Float = 1.0f,
    val defaultSameRowAsPrev: Boolean = false,
    val defaultVisible: Boolean = true
)

/**
 * Saved user customization for a single field/control inside a menu.
 */
@Immutable
data class MenuFieldSpec(
    val fieldId: String,
    val visible: Boolean = true,
    val hideLabel: Boolean = false,
    val customLabel: String = "",
    val customSecondaryLabel: String = "",
    val widthPercent: Float = 1.0f,
    val orderIndex: Int = 0,
    val sameRowAsPrev: Boolean = false
) {
    val safeWidthPercent: Float get() = widthPercent.coerceIn(0.28f, 1.0f)
}

@Immutable
data class MenuDefaultOption(
    val value: String,
    val label: String
)

/**
 * Metadata for a configurable multi-choice default option inside a menu
 * (e.g., Pot. % vs Pot. Kg, Nasabah vs Cash Umum, Pembulatan Ribuan, etc.).
 */
@Immutable
data class MenuDefaultChoiceMeta(
    val key: String,
    val scope: MenuLayoutScope,
    val title: String,
    val subtitle: String,
    val options: List<MenuDefaultOption>,
    val defaultValue: String
)

/**
 * Centralized registry of customizable fields & multi-choice defaults for ALL menus.
 */
object MenuFieldRegistry {
    // --- Nota Eceran Field IDs ---
    const val EC_MODE_SELECTOR = "ec_mode_selector"
    const val EC_SELLER_NAME = "ec_seller_name"
    const val EC_COMMODITY = "ec_commodity"
    const val EC_WEIGHT_INPUT = "ec_weight_input"
    const val EC_PACKAGING_INPUT = "ec_packaging_input"
    const val EC_DEDUCTION = "ec_deduction"
    const val EC_WEIGHT_SUMMARY = "ec_weight_summary"
    const val EC_PRICE_PER_KG = "ec_price_per_kg"
    const val EC_ROUNDING = "ec_rounding"
    const val EC_EXTRA_ITEMS_BTN = "ec_extra_items_btn"
    const val EC_PAYMENT_SECTION = "ec_payment_section"

    // --- Nota Eceran Multi-Choice Default Keys ---
    const val EC_DEFAULT_MEMBER_MODE = "ec_default_member_mode"
    const val EC_DEFAULT_DEDUCTION = "ec_default_deduction"
    const val EC_DEFAULT_ROUNDING = "ec_default_rounding"

    // --- Nota Timbang (30/300) Field IDs & Default Keys ---
    const val NT_SELLER_NAME = "nt_seller_name"
    const val NT_COMMODITY = "nt_commodity"
    const val NT_SACK_DEDUCTION = "nt_sack_deduction"
    const val NT_DEDUCTION = "nt_deduction"
    const val NT_PRICE_PER_KG = "nt_price_per_kg"
    const val NT_ROUNDING = "nt_rounding"
    const val NT_PAYMENT_SECTION = "nt_payment_section"
    const val NT_DEFAULT_DEDUCTION = "nt_default_deduction"
    const val NT_DEFAULT_ROUNDING = "nt_default_rounding"

    // --- Store POS Field IDs & Default Keys ---
    const val POS_CUSTOMER = "pos_customer"
    const val POS_SEARCH = "pos_search"
    const val POS_CATEGORY = "pos_category"
    const val POS_DISCOUNT = "pos_discount"
    const val POS_ROUNDING = "pos_rounding"
    const val POS_DEFAULT_CUSTOMER = "pos_default_customer"
    const val POS_DEFAULT_PAYMENT = "pos_default_payment"

    // --- Store Purchasing ---
    const val PUR_SUPPLIER = "pur_supplier"
    const val PUR_SEARCH = "pur_search"
    const val PUR_QTY_PRICE = "pur_qty_price"
    const val PUR_DEFAULT_PAYMENT = "pur_default_payment"

    // --- Riwayat HB / Store History / Stock / Buku Besar / Customers / Rekap / Draft ---
    const val RHB_SEARCH = "rhb_search"
    const val RHB_FILTER = "rhb_filter"
    const val RHB_SUMMARY = "rhb_summary"
    const val RHB_DEFAULT_FILTER = "rhb_default_filter"

    const val SH_SEARCH = "sh_search"
    const val SH_FILTER = "sh_filter"
    const val SH_SUMMARY = "sh_summary"
    const val SH_DEFAULT_FILTER = "sh_default_filter"

    const val STK_SEARCH = "stk_search"
    const val STK_CATEGORY = "stk_category"
    const val STK_VALUATION = "stk_valuation"
    const val STK_DEFAULT_SORT = "stk_default_sort"

    const val BB_CASH_CARDS = "bb_cash_cards"
    const val BB_PROFIT_LOSS = "bb_profit_loss"
    const val BB_STOCK_PANEL = "bb_stock_panel"
    const val BB_DEFAULT_PERIOD = "bb_default_period"

    const val CUST_SEARCH = "cust_search"
    const val CUST_BALANCE_STRIP = "cust_balance_strip"
    const val CUST_DEFAULT_FILTER = "cust_default_filter"

    const val REK_PERIOD_CHIPS = "rek_period_chips"
    const val REK_CHART_SUMMARY = "rek_chart_summary"
    const val REK_DEFAULT_GROUP = "rek_default_group"

    const val DRF_FILTER_BAR = "drf_filter_bar"
    const val DRF_QUICK_ACTION = "drf_quick_action"
    const val DRF_DEFAULT_TAB = "drf_default_tab"

    val allFields: List<MenuFieldMeta> = listOf(
        // === NOTA ECERAN ===
        MenuFieldMeta(
            id = EC_MODE_SELECTOR,
            scope = MenuLayoutScope.NOTA_ECERAN,
            sectionLabel = "Data Transaksi",
            defaultLabel = "Nasabah / Langganan",
            defaultSecondaryLabel = "Cash Non-Langganan (Umum)",
            defaultWidthPercent = 1.0f,
            defaultSameRowAsPrev = false
        ),
        MenuFieldMeta(
            id = EC_SELLER_NAME,
            scope = MenuLayoutScope.NOTA_ECERAN,
            sectionLabel = "Data Transaksi",
            defaultLabel = "Nama Penjual",
            defaultWidthPercent = 1.0f,
            defaultSameRowAsPrev = false
        ),
        MenuFieldMeta(
            id = EC_COMMODITY,
            scope = MenuLayoutScope.NOTA_ECERAN,
            sectionLabel = "Data Transaksi",
            defaultLabel = "Jenis Barang",
            defaultWidthPercent = 1.0f,
            defaultSameRowAsPrev = false
        ),
        MenuFieldMeta(
            id = EC_WEIGHT_INPUT,
            scope = MenuLayoutScope.NOTA_ECERAN,
            sectionLabel = "Timbangan & Potongan",
            defaultLabel = "Berat (Kg)",
            supportsHide = false,
            defaultWidthPercent = 0.54f,
            defaultSameRowAsPrev = false
        ),
        MenuFieldMeta(
            id = EC_PACKAGING_INPUT,
            scope = MenuLayoutScope.NOTA_ECERAN,
            sectionLabel = "Timbangan & Potongan",
            defaultLabel = "Kemasan (Kg)",
            defaultWidthPercent = 0.46f,
            defaultSameRowAsPrev = true
        ),
        MenuFieldMeta(
            id = EC_DEDUCTION,
            scope = MenuLayoutScope.NOTA_ECERAN,
            sectionLabel = "Timbangan & Potongan",
            defaultLabel = "Pot. %",
            defaultSecondaryLabel = "Pot. Kg",
            defaultWidthPercent = 1.0f,
            defaultSameRowAsPrev = false
        ),
        MenuFieldMeta(
            id = EC_WEIGHT_SUMMARY,
            scope = MenuLayoutScope.NOTA_ECERAN,
            sectionLabel = "Timbangan & Potongan",
            defaultLabel = "Ringkasan Bruto / Netto",
            supportsRename = false,
            defaultWidthPercent = 1.0f,
            defaultSameRowAsPrev = false
        ),
        MenuFieldMeta(
            id = EC_PRICE_PER_KG,
            scope = MenuLayoutScope.NOTA_ECERAN,
            sectionLabel = "Harga & Pembulatan",
            defaultLabel = "Harga / Kilo (Rp)",
            supportsHide = false,
            defaultWidthPercent = 1.0f,
            defaultSameRowAsPrev = false
        ),
        MenuFieldMeta(
            id = EC_ROUNDING,
            scope = MenuLayoutScope.NOTA_ECERAN,
            sectionLabel = "Harga & Pembulatan",
            defaultLabel = "Pembulatan Ribuan",
            defaultWidthPercent = 1.0f,
            defaultSameRowAsPrev = false
        ),
        MenuFieldMeta(
            id = EC_EXTRA_ITEMS_BTN,
            scope = MenuLayoutScope.NOTA_ECERAN,
            sectionLabel = "Multi-Item",
            defaultLabel = "Tambah Timbang / Hasil Bumi Lain",
            defaultWidthPercent = 1.0f,
            defaultSameRowAsPrev = false
        ),
        MenuFieldMeta(
            id = EC_PAYMENT_SECTION,
            scope = MenuLayoutScope.NOTA_ECERAN,
            sectionLabel = "Pembayaran",
            defaultLabel = "Alur Pembayaran ke Penjual",
            supportsHide = false,
            defaultWidthPercent = 1.0f,
            defaultSameRowAsPrev = false
        ),

        // === NOTA TIMBANG (30 / 300) ===
        MenuFieldMeta(NT_SELLER_NAME, MenuLayoutScope.NOTA_TIMBANG, "Panel Atas", "Nama Penjual / Pembeli", defaultWidthPercent = 0.55f),
        MenuFieldMeta(NT_COMMODITY, MenuLayoutScope.NOTA_TIMBANG, "Panel Atas", "Jenis Barang", defaultWidthPercent = 0.45f, defaultSameRowAsPrev = true),
        MenuFieldMeta(NT_SACK_DEDUCTION, MenuLayoutScope.NOTA_TIMBANG, "Potongan", "Potongan Karung (Kg/krg)", defaultWidthPercent = 0.50f),
        MenuFieldMeta(NT_DEDUCTION, MenuLayoutScope.NOTA_TIMBANG, "Potongan", "Pot. %", defaultSecondaryLabel = "Pot. Kg", defaultWidthPercent = 0.50f, defaultSameRowAsPrev = true),
        MenuFieldMeta(NT_PRICE_PER_KG, MenuLayoutScope.NOTA_TIMBANG, "Harga & Pembulatan", "Harga / Kilo (Rp)", supportsHide = false, defaultWidthPercent = 1.0f),
        MenuFieldMeta(NT_ROUNDING, MenuLayoutScope.NOTA_TIMBANG, "Harga & Pembulatan", "Pembulatan Ribuan", defaultWidthPercent = 1.0f),
        MenuFieldMeta(NT_PAYMENT_SECTION, MenuLayoutScope.NOTA_TIMBANG, "Pembayaran", "Alur Pembayaran", supportsHide = false, defaultWidthPercent = 1.0f),

        // === KASIR TOKO (POS) ===
        MenuFieldMeta(POS_CUSTOMER, MenuLayoutScope.STORE_POS, "Pelanggan", "Pelanggan / Umum", defaultWidthPercent = 0.50f),
        MenuFieldMeta(POS_SEARCH, MenuLayoutScope.STORE_POS, "Pelanggan", "Cari Produk / Barcode", defaultWidthPercent = 0.50f, defaultSameRowAsPrev = true),
        MenuFieldMeta(POS_CATEGORY, MenuLayoutScope.STORE_POS, "Katalog", "Chip Kategori Produk", defaultWidthPercent = 1.0f),
        MenuFieldMeta(POS_DISCOUNT, MenuLayoutScope.STORE_POS, "Pembayaran", "Diskon / Potongan", defaultWidthPercent = 0.50f),
        MenuFieldMeta(POS_ROUNDING, MenuLayoutScope.STORE_POS, "Pembayaran", "Pembulatan Ribuan", defaultWidthPercent = 0.50f, defaultSameRowAsPrev = true),

        // === BELI STOK SUPPLIER ===
        MenuFieldMeta(PUR_SUPPLIER, MenuLayoutScope.STORE_PURCHASING, "Header Beli", "Nama Supplier", defaultWidthPercent = 0.50f),
        MenuFieldMeta(PUR_SEARCH, MenuLayoutScope.STORE_PURCHASING, "Header Beli", "Cari / Tambah Barang", defaultWidthPercent = 0.50f, defaultSameRowAsPrev = true),
        MenuFieldMeta(PUR_QTY_PRICE, MenuLayoutScope.STORE_PURCHASING, "Input Item", "Qty & Harga Beli", supportsHide = false, defaultWidthPercent = 1.0f),

        // === RIWAYAT HB ===
        MenuFieldMeta(RHB_SEARCH, MenuLayoutScope.RIWAYAT_HB, "Filter", "Cari Nama / Komoditas", defaultWidthPercent = 0.60f),
        MenuFieldMeta(RHB_FILTER, MenuLayoutScope.RIWAYAT_HB, "Filter", "Filter Status / Tanggal", defaultWidthPercent = 0.40f, defaultSameRowAsPrev = true),
        MenuFieldMeta(RHB_SUMMARY, MenuLayoutScope.RIWAYAT_HB, "Ringkasan", "Kartu Total Kg & Rupiah", defaultWidthPercent = 1.0f),

        // === RIWAYAT TOKO ===
        MenuFieldMeta(SH_SEARCH, MenuLayoutScope.STORE_HISTORY, "Filter", "Cari Faktur / Pelanggan", defaultWidthPercent = 0.60f),
        MenuFieldMeta(SH_FILTER, MenuLayoutScope.STORE_HISTORY, "Filter", "Filter Status Lunas", defaultWidthPercent = 0.40f, defaultSameRowAsPrev = true),
        MenuFieldMeta(SH_SUMMARY, MenuLayoutScope.STORE_HISTORY, "Ringkasan", "Kartu Ringkasan Omzet", defaultWidthPercent = 1.0f),

        // === BUKU STOK TOKO ===
        MenuFieldMeta(STK_SEARCH, MenuLayoutScope.STORE_STOCK, "Katalog", "Cari Barang", defaultWidthPercent = 0.55f),
        MenuFieldMeta(STK_CATEGORY, MenuLayoutScope.STORE_STOCK, "Katalog", "Filter Kategori", defaultWidthPercent = 0.45f, defaultSameRowAsPrev = true),
        MenuFieldMeta(STK_VALUATION, MenuLayoutScope.STORE_STOCK, "Ringkasan", "Kartu Nilai Aset Stok", defaultWidthPercent = 1.0f),

        // === BUKU BESAR ===
        MenuFieldMeta(BB_CASH_CARDS, MenuLayoutScope.BUKU_BESAR, "Neraca", "Kartu Saldo Kas & Bank", supportsHide = false, defaultWidthPercent = 1.0f),
        MenuFieldMeta(BB_PROFIT_LOSS, MenuLayoutScope.BUKU_BESAR, "Neraca", "Ringkasan Laba / Rugi", defaultWidthPercent = 1.0f),
        MenuFieldMeta(BB_STOCK_PANEL, MenuLayoutScope.BUKU_BESAR, "Stok", "Daftar Stok Komoditas", defaultWidthPercent = 1.0f),

        // === NASABAH & UTANG-PIUTANG ===
        MenuFieldMeta(CUST_SEARCH, MenuLayoutScope.CUSTOMERS_DEBT, "Daftar", "Cari Nasabah / Pelanggan", defaultWidthPercent = 1.0f),
        MenuFieldMeta(CUST_BALANCE_STRIP, MenuLayoutScope.CUSTOMERS_DEBT, "Ringkasan", "Strip Total Piutang & Utang", defaultWidthPercent = 1.0f),

        // === REKAP HISTORIS ===
        MenuFieldMeta(REK_PERIOD_CHIPS, MenuLayoutScope.REKAP_HISTORIS, "Filter", "Pilihan Rentang Periode", defaultWidthPercent = 1.0f),
        MenuFieldMeta(REK_CHART_SUMMARY, MenuLayoutScope.REKAP_HISTORIS, "Ringkasan", "Ringkasan Total Komoditas", defaultWidthPercent = 1.0f),

        // === ANTREAN DRAF & PENGELUARAN ===
        MenuFieldMeta(DRF_FILTER_BAR, MenuLayoutScope.DRAFT_EXPENSE, "Filter", "Filter Petugas / Kategori", defaultWidthPercent = 1.0f),
        MenuFieldMeta(DRF_QUICK_ACTION, MenuLayoutScope.DRAFT_EXPENSE, "Aksi", "Bar Aksi Cepat", defaultWidthPercent = 1.0f)
    )

    val allDefaultChoices: List<MenuDefaultChoiceMeta> = listOf(
        // === NOTA ECERAN ===
        MenuDefaultChoiceMeta(
            key = EC_DEFAULT_MEMBER_MODE,
            scope = MenuLayoutScope.NOTA_ECERAN,
            title = "Mode Transaksi Default",
            subtitle = "Pilihan awal saat membuka Nota Eceran baru",
            options = listOf(
                MenuDefaultOption("MEMBER", "Nasabah / Langganan"),
                MenuDefaultOption("CASH_UMUM", "Cash Non-Langganan")
            ),
            defaultValue = "MEMBER"
        ),
        MenuDefaultChoiceMeta(
            key = EC_DEFAULT_DEDUCTION,
            scope = MenuLayoutScope.NOTA_ECERAN,
            title = "Jenis Potongan Default",
            subtitle = "Pilihan awal antara Pot. % atau Pot. Kg",
            options = listOf(
                MenuDefaultOption("PERCENT", "Pot. %"),
                MenuDefaultOption("KG", "Pot. Kg")
            ),
            defaultValue = "PERCENT"
        ),
        MenuDefaultChoiceMeta(
            key = EC_DEFAULT_ROUNDING,
            scope = MenuLayoutScope.NOTA_ECERAN,
            title = "Pembulatan Ribuan Default",
            subtitle = "Pilihan awal pembulatan harga akhir nota",
            options = listOf(
                MenuDefaultOption("NONE", "Asli"),
                MenuDefaultOption("DOWN", "Bulat Bawah"),
                MenuDefaultOption("UP", "Bulat Atas")
            ),
            defaultValue = "NONE"
        ),

        // === NOTA TIMBANG (30 / 300) ===
        MenuDefaultChoiceMeta(
            key = NT_DEFAULT_DEDUCTION,
            scope = MenuLayoutScope.NOTA_TIMBANG,
            title = "Jenis Potongan Default (Nota 30/300)",
            subtitle = "Pilihan awal potongan tambahan di panel ringkasan",
            options = listOf(
                MenuDefaultOption("PERCENT", "Pot. %"),
                MenuDefaultOption("KG", "Pot. Kg")
            ),
            defaultValue = "PERCENT"
        ),
        MenuDefaultChoiceMeta(
            key = NT_DEFAULT_ROUNDING,
            scope = MenuLayoutScope.NOTA_TIMBANG,
            title = "Pembulatan Ribuan Default",
            subtitle = "Pilihan awal pembulatan ribuan di Nota 30/300",
            options = listOf(
                MenuDefaultOption("NONE", "Asli"),
                MenuDefaultOption("DOWN", "Bulat Bawah"),
                MenuDefaultOption("UP", "Bulat Atas")
            ),
            defaultValue = "NONE"
        ),

        // === KASIR TOKO (POS) ===
        MenuDefaultChoiceMeta(
            key = POS_DEFAULT_CUSTOMER,
            scope = MenuLayoutScope.STORE_POS,
            title = "Pelanggan Default",
            subtitle = "Otomatis pilih Pelanggan Umum atau Member",
            options = listOf(
                MenuDefaultOption("UMUM", "Umum / Cash"),
                MenuDefaultOption("MEMBER", "Pelanggan Terdaftar")
            ),
            defaultValue = "UMUM"
        ),
        MenuDefaultChoiceMeta(
            key = POS_DEFAULT_PAYMENT,
            scope = MenuLayoutScope.STORE_POS,
            title = "Pembayaran Default Kasir",
            subtitle = "Metode bayar awal saat checkout POS",
            options = listOf(
                MenuDefaultOption("CASH", "Tunai"),
                MenuDefaultOption("BANK", "Transfer Bank"),
                MenuDefaultOption("CREDIT", "Tempo / Utang")
            ),
            defaultValue = "CASH"
        ),

        // === BELI STOK ===
        MenuDefaultChoiceMeta(
            key = PUR_DEFAULT_PAYMENT,
            scope = MenuLayoutScope.STORE_PURCHASING,
            title = "Pembayaran Beli Stok Default",
            subtitle = "Metode bayar awal ke supplier",
            options = listOf(
                MenuDefaultOption("CASH", "Tunai"),
                MenuDefaultOption("BANK", "Transfer Bank"),
                MenuDefaultOption("CREDIT", "Tempo / Utang")
            ),
            defaultValue = "CASH"
        ),

        // === RIWAYAT & LAINNYA ===
        MenuDefaultChoiceMeta(
            key = RHB_DEFAULT_FILTER,
            scope = MenuLayoutScope.RIWAYAT_HB,
            title = "Filter Awal Riwayat Hasil Bumi",
            subtitle = "Tampilan awal daftar riwayat transaksi",
            options = listOf(
                MenuDefaultOption("ALL", "Semua"),
                MenuDefaultOption("BUY", "Pembelian"),
                MenuDefaultOption("SELL", "Penjualan"),
                MenuDefaultOption("UNPAID", "Belum Lunas")
            ),
            defaultValue = "ALL"
        ),
        MenuDefaultChoiceMeta(
            key = SH_DEFAULT_FILTER,
            scope = MenuLayoutScope.STORE_HISTORY,
            title = "Filter Awal Riwayat Toko",
            subtitle = "Filter status yang aktif saat menu dibuka",
            options = listOf(
                MenuDefaultOption("ALL", "Semua"),
                MenuDefaultOption("PAID", "Lunas"),
                MenuDefaultOption("UNPAID", "Belum Lunas")
            ),
            defaultValue = "ALL"
        ),
        MenuDefaultChoiceMeta(
            key = STK_DEFAULT_SORT,
            scope = MenuLayoutScope.STORE_STOCK,
            title = "Urutan Default Buku Stok",
            subtitle = "Cara mengurutkan barang saat membuka stok",
            options = listOf(
                MenuDefaultOption("NAME", "Nama A–Z"),
                MenuDefaultOption("LOW_STOCK", "Stok Menipis"),
                MenuDefaultOption("HIGH_VALUE", "Nilai Tertinggi")
            ),
            defaultValue = "NAME"
        ),
        MenuDefaultChoiceMeta(
            key = BB_DEFAULT_PERIOD,
            scope = MenuLayoutScope.BUKU_BESAR,
            title = "Periode Default Buku Besar",
            subtitle = "Rentang waktu awal mutasi & laba rugi",
            options = listOf(
                MenuDefaultOption("MONTH", "Bulan Ini"),
                MenuDefaultOption("WEEK", "7 Hari"),
                MenuDefaultOption("ALL", "Semua")
            ),
            defaultValue = "MONTH"
        ),
        MenuDefaultChoiceMeta(
            key = CUST_DEFAULT_FILTER,
            scope = MenuLayoutScope.CUSTOMERS_DEBT,
            title = "Filter Awal Nasabah",
            subtitle = "Daftar nasabah yang langsung ditampilkan",
            options = listOf(
                MenuDefaultOption("ALL", "Semua"),
                MenuDefaultOption("HAS_BALANCE", "Ada Saldo / Utang")
            ),
            defaultValue = "ALL"
        ),
        MenuDefaultChoiceMeta(
            key = REK_DEFAULT_GROUP,
            scope = MenuLayoutScope.REKAP_HISTORIS,
            title = "Pengelompokan Default Rekap",
            subtitle = "Tampilan ringkasan awal di Rekap Historis",
            options = listOf(
                MenuDefaultOption("COMMODITY", "Per Komoditas"),
                MenuDefaultOption("CUSTOMER", "Per Nasabah"),
                MenuDefaultOption("MONTH", "Per Bulan")
            ),
            defaultValue = "COMMODITY"
        ),
        MenuDefaultChoiceMeta(
            key = DRF_DEFAULT_TAB,
            scope = MenuLayoutScope.DRAFT_EXPENSE,
            title = "Filter Awal Antrean Draf",
            subtitle = "Jenis antrean yang terbuka pertama kali",
            options = listOf(
                MenuDefaultOption("ALL", "Semua Draf"),
                MenuDefaultOption("ECERAN", "Eceran"),
                MenuDefaultOption("TIMBANG", "Nota 30 / 300")
            ),
            defaultValue = "ALL"
        )
    )

    private val fieldsByScope: Map<MenuLayoutScope, List<MenuFieldMeta>> = allFields.groupBy { it.scope }
    private val fieldById: Map<String, MenuFieldMeta> = allFields.associateBy { it.id }
    private val choicesByScope: Map<MenuLayoutScope, List<MenuDefaultChoiceMeta>> = allDefaultChoices.groupBy { it.scope }
    private val choiceByKey: Map<String, MenuDefaultChoiceMeta> = allDefaultChoices.associateBy { it.key }

    fun fieldsFor(scope: MenuLayoutScope): List<MenuFieldMeta> = fieldsByScope[scope].orEmpty()
    fun findField(id: String): MenuFieldMeta? = fieldById[id]
    fun choicesFor(scope: MenuLayoutScope): List<MenuDefaultChoiceMeta> = choicesByScope[scope].orEmpty()
    fun findChoice(key: String): MenuDefaultChoiceMeta? = choiceByKey[key]

    fun defaultFieldSpecs(scope: MenuLayoutScope): List<MenuFieldSpec> =
        fieldsFor(scope).mapIndexed { idx, meta ->
            MenuFieldSpec(
                fieldId = meta.id,
                visible = meta.defaultVisible,
                hideLabel = false,
                customLabel = "",
                customSecondaryLabel = "",
                widthPercent = meta.defaultWidthPercent,
                orderIndex = idx,
                sameRowAsPrev = meta.defaultSameRowAsPrev
            )
        }

    fun defaultChoicesMap(scope: MenuLayoutScope): Map<String, String> =
        choicesFor(scope).associate { it.key to it.defaultValue }
}

/**
 * Per-menu geometry, column proportion, density, per-field customization & multi-choice defaults (NO color fields).
 */
@Immutable
data class MenuLayoutSpec(
    val scope: MenuLayoutScope,
    val gridColumns: Int = scope.defaultGridColumns,
    val rowDensity: LayoutDensity = LayoutDensity.NORMAL,
    val fontScale: Float = 1.00f,          // 0.85f .. 1.30f
    val buttonScale: Float = 1.00f,        // 0.85f .. 1.30f
    val colWeightPrimary: Float = 0.48f,   // 0.25f .. 0.65f
    val colWeightSecondary: Float = 0.24f, // 0.15f .. 0.45f
    val colWeightTertiary: Float = 0.28f,  // 0.15f .. 0.45f
    val splitPaneRatio: Float = 0.50f,     // 0.35f .. 0.65f (tablet 2-pane left share)
    val summaryOnTop: Boolean = true,
    val fieldSpecs: List<MenuFieldSpec> = MenuFieldRegistry.defaultFieldSpecs(scope),
    val defaultChoices: Map<String, String> = MenuFieldRegistry.defaultChoicesMap(scope)
) {
    fun normalizedWeights(): Triple<Float, Float, Float> {
        val a = colWeightPrimary.coerceIn(0.22f, 0.68f)
        val b = colWeightSecondary.coerceIn(0.14f, 0.48f)
        val c = colWeightTertiary.coerceIn(0.14f, 0.48f)
        val sum = (a + b + c).coerceAtLeast(0.1f)
        return Triple(a / sum, b / sum, c / sum)
    }

    fun orderedFields(): List<MenuFieldSpec> {
        val defaults = MenuFieldRegistry.defaultFieldSpecs(scope)
        val map = fieldSpecs.associateBy { it.fieldId }
        return defaults
            .map { def -> map[def.fieldId] ?: def }
            .sortedBy { it.orderIndex }
            .mapIndexed { idx, s -> s.copy(orderIndex = idx) }
    }

    fun fieldSpec(fieldId: String): MenuFieldSpec {
        val existing = fieldSpecs.firstOrNull { it.fieldId == fieldId }
        if (existing != null) return existing
        val meta = MenuFieldRegistry.findField(fieldId)
        return if (meta != null) {
            MenuFieldSpec(
                fieldId = meta.id,
                visible = meta.defaultVisible,
                widthPercent = meta.defaultWidthPercent,
                sameRowAsPrev = meta.defaultSameRowAsPrev
            )
        } else {
            MenuFieldSpec(fieldId = fieldId)
        }
    }

    fun isFieldVisible(fieldId: String): Boolean {
        val meta = MenuFieldRegistry.findField(fieldId)
        if (meta != null && !meta.supportsHide) return true
        return fieldSpec(fieldId).visible
    }

    fun resolvedLabel(fieldId: String, fallback: String? = null): String {
        val spec = fieldSpec(fieldId)
        if (spec.hideLabel) return ""
        val meta = MenuFieldRegistry.findField(fieldId)
        return spec.customLabel.trim().ifBlank { fallback ?: meta?.defaultLabel.orEmpty() }
    }

    fun resolvedSecondaryLabel(fieldId: String, fallback: String? = null): String {
        val spec = fieldSpec(fieldId)
        if (spec.hideLabel) return ""
        val meta = MenuFieldRegistry.findField(fieldId)
        return spec.customSecondaryLabel.trim().ifBlank { fallback ?: meta?.defaultSecondaryLabel.orEmpty() }
    }

    fun defaultChoice(key: String): String {
        val saved = defaultChoices[key]
        if (!saved.isNullOrBlank()) return saved
        return MenuFieldRegistry.findChoice(key)?.defaultValue.orEmpty()
    }

    /**
     * Groups visible ordered fields (optionally filtered to specific field IDs) into horizontal rows:
     * any field with [MenuFieldSpec.sameRowAsPrev] == true joins the preceding row (max 3 items/row).
     */
    fun groupFieldsIntoRows(allowedIds: Set<String>? = null): List<List<MenuFieldSpec>> {
        val visibleOrdered = orderedFields().filter { spec ->
            (allowedIds == null || spec.fieldId in allowedIds) && isFieldVisible(spec.fieldId)
        }
        val rows = mutableListOf<MutableList<MenuFieldSpec>>()
        visibleOrdered.forEach { spec ->
            val prevRow = rows.lastOrNull()
            if (spec.sameRowAsPrev && prevRow != null && prevRow.size < 3) {
                prevRow.add(spec)
            } else {
                rows.add(mutableListOf(spec))
            }
        }
        return rows
    }

    fun withFieldUpdated(fieldId: String, transform: (MenuFieldSpec) -> MenuFieldSpec): MenuLayoutSpec {
        val meta = MenuFieldRegistry.findField(fieldId)
        val merged = orderedFields().map { cur ->
            if (cur.fieldId == fieldId) {
                val next = transform(cur)
                next.copy(
                    visible = if (meta != null && !meta.supportsHide) true else next.visible,
                    widthPercent = next.widthPercent.coerceIn(0.28f, 1.0f),
                    customLabel = next.customLabel.take(48),
                    customSecondaryLabel = next.customSecondaryLabel.take(48)
                )
            } else {
                cur
            }
        }
        return copy(fieldSpecs = merged)
    }

    fun withFieldMoved(fieldId: String, delta: Int): MenuLayoutSpec {
        val list = orderedFields().toMutableList()
        val idx = list.indexOfFirst { it.fieldId == fieldId }
        if (idx < 0) return this
        val target = (idx + delta).coerceIn(0, list.lastIndex)
        if (target == idx) return this
        val item = list.removeAt(idx)
        list.add(target, item)
        val reindexed = list.mapIndexed { i, spec ->
            spec.copy(
                orderIndex = i,
                sameRowAsPrev = if (i == 0) false else spec.sameRowAsPrev
            )
        }
        return copy(fieldSpecs = reindexed)
    }

    fun withDefaultChoice(key: String, value: String): MenuLayoutSpec =
        copy(defaultChoices = defaultChoices + (key to value))

    val paddingFactor: Float get() = rowDensity.factor
    val safeFontScale: Float get() = fontScale.coerceIn(0.85f, 1.30f)
    val safeButtonScale: Float get() = buttonScale.coerceIn(0.85f, 1.30f)
    val safeSplitRatio: Float get() = splitPaneRatio.coerceIn(0.35f, 0.65f)
}

/**
 * Single centralized registry of all Dashboard widgets (Hasil Bumi + Mode Toko) and extensible
 * Add-On Discovery widgets. Future UI widgets only need 1 entry here!
 */
object AppWidgetRegistry {

    // --- Built-in Dashboard Hasil Bumi Widget IDs ---
    const val HB_SYNC_STATUS = "hb_sync_status"
    const val HB_WEIGHING_ONLY = "hb_weighing_only"
    const val HB_CASH_BANK = "hb_cash_bank"
    const val HB_CATAT_PENGELUARAN = "hb_catat_pengeluaran"
    const val HB_CATAT_PEMASUKAN = "hb_catat_pemasukan"
    const val HB_PIUTANG_UTANG = "hb_piutang_utang"
    const val HB_NOTA_30 = "hb_nota_30"
    const val HB_NOTA_ECERAN = "hb_nota_eceran"
    const val HB_NOTA_300 = "hb_nota_300"
    const val HB_REVIEW_KARYAWAN = "hb_review_karyawan"
    const val HB_LAPOR_JUALAN = "hb_lapor_jualan"
    const val HB_BUKU_BESAR = "hb_buku_besar"
    const val HB_RIWAYAT = "hb_riwayat"
    const val HB_CUSTOMER = "hb_customer"
    const val HB_REKAP_HISTORIS = "hb_rekap_historis"
    const val HB_ORDER_INTERCOM = "hb_order_intercom"
    const val HB_SETTINGS = "hb_settings"
    const val HB_JOIN_STAFF = "hb_join_staff"

    // --- Built-in Dashboard Mode Toko Widget IDs ---
    const val ST_CASH_CARD = "st_cash_card"
    const val ST_BANK_CARD = "st_bank_card"
    const val ST_RECEIVABLE_CARD = "st_receivable_card"
    const val ST_PAYABLE_CARD = "st_payable_card"
    const val ST_POS_CARD = "st_pos_card"
    const val ST_PURCHASE_CARD = "st_purchase_card"
    const val ST_SALES_HISTORY = "st_sales_history"
    const val ST_PURCHASE_HISTORY = "st_purchase_history"
    const val ST_REVIEW_STRIP = "st_review_strip"
    const val ST_STOCK_BOOK = "st_stock_book"
    const val ST_DEBT_BOOK = "st_debt_book"
    const val ST_CONTACTS = "st_contacts"
    const val ST_LEDGER_FINANCE = "st_ledger_finance"
    const val ST_NON_OPS = "st_non_ops"
    const val ST_GLOBAL_REPORT = "st_global_report"

    // --- Extensible Add-On Discovery Widget IDs (User chooses placement!) ---
    const val ADDON_HB_STOCK_MONITOR = "addon_hb_stock_monitor"

    val allWidgets: List<RegisteredWidgetMeta> = listOf(
        // Dashboard Hasil Bumi (18 core widgets)
        RegisteredWidgetMeta(HB_SYNC_STATUS, "Status Koneksi & Cloud Sync", "Status", WidgetHostTarget.DASHBOARD_HASIL_BUMI, WidgetSpan.FULL),
        RegisteredWidgetMeta(HB_WEIGHING_ONLY, "Sakelar Mode Timbang Saja", "Mode", WidgetHostTarget.DASHBOARD_HASIL_BUMI, WidgetSpan.FULL),
        RegisteredWidgetMeta(HB_CASH_BANK, "Saldo Kas Tunai & Kas Bank", "Keuangan", WidgetHostTarget.DASHBOARD_HASIL_BUMI, WidgetSpan.FULL),
        RegisteredWidgetMeta(HB_CATAT_PENGELUARAN, "Tombol Catat Pengeluaran", "Aksi Cepat", WidgetHostTarget.DASHBOARD_HASIL_BUMI, WidgetSpan.FULL),
        RegisteredWidgetMeta(HB_CATAT_PEMASUKAN, "Tombol Catat Pemasukan", "Aksi Cepat", WidgetHostTarget.DASHBOARD_HASIL_BUMI, WidgetSpan.FULL),
        RegisteredWidgetMeta(HB_PIUTANG_UTANG, "Ringkasan Total Piutang & Utang", "Keuangan", WidgetHostTarget.DASHBOARD_HASIL_BUMI, WidgetSpan.FULL),
        RegisteredWidgetMeta(HB_NOTA_30, "Kartu Nota 30", "Timbang", WidgetHostTarget.DASHBOARD_HASIL_BUMI, WidgetSpan.THIRD),
        RegisteredWidgetMeta(HB_NOTA_ECERAN, "Kartu Nota Eceran", "Timbang", WidgetHostTarget.DASHBOARD_HASIL_BUMI, WidgetSpan.THIRD),
        RegisteredWidgetMeta(HB_NOTA_300, "Kartu Nota 300", "Timbang", WidgetHostTarget.DASHBOARD_HASIL_BUMI, WidgetSpan.THIRD),
        RegisteredWidgetMeta(HB_REVIEW_KARYAWAN, "Strip Review Karyawan", "Tim", WidgetHostTarget.DASHBOARD_HASIL_BUMI, WidgetSpan.FULL),
        RegisteredWidgetMeta(HB_LAPOR_JUALAN, "Tombol Lapor Jualan", "Penjualan", WidgetHostTarget.DASHBOARD_HASIL_BUMI, WidgetSpan.FULL),
        RegisteredWidgetMeta(HB_BUKU_BESAR, "Menu Buku Besar & Neraca", "Navigasi", WidgetHostTarget.DASHBOARD_HASIL_BUMI, WidgetSpan.FULL),
        RegisteredWidgetMeta(HB_RIWAYAT, "Menu Riwayat Transaksi", "Navigasi", WidgetHostTarget.DASHBOARD_HASIL_BUMI, WidgetSpan.FULL),
        RegisteredWidgetMeta(HB_CUSTOMER, "Menu Catatan Customer", "Navigasi", WidgetHostTarget.DASHBOARD_HASIL_BUMI, WidgetSpan.HALF),
        RegisteredWidgetMeta(HB_REKAP_HISTORIS, "Menu Rekap Historis", "Navigasi", WidgetHostTarget.DASHBOARD_HASIL_BUMI, WidgetSpan.HALF),
        RegisteredWidgetMeta(HB_ORDER_INTERCOM, "Menu Order & Intercom", "Koordinasi", WidgetHostTarget.DASHBOARD_HASIL_BUMI, WidgetSpan.FULL),
        RegisteredWidgetMeta(HB_SETTINGS, "Menu Pengaturan", "Sistem", WidgetHostTarget.DASHBOARD_HASIL_BUMI, WidgetSpan.FULL, lockedVisible = true),
        RegisteredWidgetMeta(HB_JOIN_STAFF, "Kartu Gabung Sebagai Karyawan", "Tim", WidgetHostTarget.DASHBOARD_HASIL_BUMI, WidgetSpan.FULL),

        // Dashboard Mode Toko (15 core widgets)
        RegisteredWidgetMeta(ST_CASH_CARD, "Kartu Kas Tunai", "Keuangan", WidgetHostTarget.DASHBOARD_STORE, WidgetSpan.HALF),
        RegisteredWidgetMeta(ST_BANK_CARD, "Kartu Kas Bank", "Keuangan", WidgetHostTarget.DASHBOARD_STORE, WidgetSpan.HALF),
        RegisteredWidgetMeta(ST_RECEIVABLE_CARD, "Kartu Total Piutang", "Keuangan", WidgetHostTarget.DASHBOARD_STORE, WidgetSpan.HALF),
        RegisteredWidgetMeta(ST_PAYABLE_CARD, "Kartu Total Utang", "Keuangan", WidgetHostTarget.DASHBOARD_STORE, WidgetSpan.HALF),
        RegisteredWidgetMeta(ST_POS_CARD, "Tombol Kasir Penjualan", "Transaksi", WidgetHostTarget.DASHBOARD_STORE, WidgetSpan.HALF),
        RegisteredWidgetMeta(ST_PURCHASE_CARD, "Tombol Beli Stok", "Transaksi", WidgetHostTarget.DASHBOARD_STORE, WidgetSpan.HALF),
        RegisteredWidgetMeta(ST_SALES_HISTORY, "Tombol Riwayat Penjualan", "Riwayat", WidgetHostTarget.DASHBOARD_STORE, WidgetSpan.HALF),
        RegisteredWidgetMeta(ST_PURCHASE_HISTORY, "Tombol Riwayat Beli Stok", "Riwayat", WidgetHostTarget.DASHBOARD_STORE, WidgetSpan.HALF),
        RegisteredWidgetMeta(ST_REVIEW_STRIP, "Strip Review Penjualan Karyawan", "Tim", WidgetHostTarget.DASHBOARD_STORE, WidgetSpan.FULL),
        RegisteredWidgetMeta(ST_STOCK_BOOK, "Menu Buku Stok & Manufaktur", "Inventaris", WidgetHostTarget.DASHBOARD_STORE, WidgetSpan.FULL),
        RegisteredWidgetMeta(ST_DEBT_BOOK, "Menu Buku Utang & Piutang Terpadu", "Keuangan", WidgetHostTarget.DASHBOARD_STORE, WidgetSpan.FULL),
        RegisteredWidgetMeta(ST_CONTACTS, "Menu Pelanggan & Supplier Toko", "Kontak", WidgetHostTarget.DASHBOARD_STORE, WidgetSpan.FULL),
        RegisteredWidgetMeta(ST_LEDGER_FINANCE, "Tombol Laporan Kas", "Laporan", WidgetHostTarget.DASHBOARD_STORE, WidgetSpan.HALF),
        RegisteredWidgetMeta(ST_NON_OPS, "Tombol Non-Ops (CAPEX/Prive)", "Laporan", WidgetHostTarget.DASHBOARD_STORE, WidgetSpan.HALF),
        RegisteredWidgetMeta(ST_GLOBAL_REPORT, "Menu Laba Rugi & Neraca Usaha", "Laporan", WidgetHostTarget.DASHBOARD_STORE, WidgetSpan.FULL),

        // Extensible Add-On Discovery Widgets (Notified to user; user chooses where to place!)
        RegisteredWidgetMeta(
            id = ADDON_HB_STOCK_MONITOR,
            title = "Monitoring Stok Hasil Bumi",
            categoryLabel = "Widget Baru • Stok Gudang",
            defaultHost = WidgetHostTarget.UNPLACED,
            defaultSpan = WidgetSpan.FULL,
            defaultScale = WidgetSizeScale.NORMAL,
            isAddOnDiscovery = true,
            dataSourceFlow = "Diambil langsung secara real-time dari total berat bersih (Netto) Nota Pembelian Timbang dikurangi total penjualan (Lapor Jualan) dan penyesuaian susut komoditas di Buku Besar.",
            displayedDataSummary = "Menampilkan sisa stok bersih (kg) per komoditas hasil bumi, estimasi nilai modal stok berjalan (Rp), total jumlah komoditas aktif, serta peringatan stok rendah.",
            supportedHosts = listOf(
                WidgetHostTarget.DASHBOARD_HASIL_BUMI,
                WidgetHostTarget.DASHBOARD_STORE,
                WidgetHostTarget.MENU_BUKU_BESAR,
                WidgetHostTarget.MENU_RIWAYAT,
                WidgetHostTarget.MENU_STOCK_TOKO,
                WidgetHostTarget.MENU_CUSTOMERS,
                WidgetHostTarget.UNPLACED
            )
        )
    )

    private val byId: Map<String, RegisteredWidgetMeta> = allWidgets.associateBy { it.id }

    fun find(id: String): RegisteredWidgetMeta? = byId[id]

    val addOnDiscoveryWidgets: List<RegisteredWidgetMeta>
        get() = allWidgets.filter { it.isAddOnDiscovery }
}

/**
 * Full Workspace Layout Configuration (geometry, widget ordering, spans, scales, menu & table columns).
 * Strictly color-free so Hasil Bumi dark theme and Mode Toko daylight theme remain consistent.
 */
@Immutable
data class WorkspaceLayoutConfig(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val widgets: List<WidgetPlacementSpec> = defaultWidgets(),
    val menuLayouts: Map<MenuLayoutScope, MenuLayoutSpec> = defaultMenuLayouts()
) {
    fun widgetsForHost(host: WidgetHostTarget): List<WidgetPlacementSpec> =
        widgets
            .filter { it.hostTarget == host }
            .sortedBy { it.orderIndex }

    fun visibleWidgetsForHost(host: WidgetHostTarget): List<WidgetPlacementSpec> =
        widgets
            .filter { it.hostTarget == host && it.visible }
            .sortedBy { it.orderIndex }

    fun placedAddOnWidgetsForHost(host: WidgetHostTarget): List<WidgetPlacementSpec> =
        widgets
            .filter { spec ->
                spec.hostTarget == host &&
                    spec.visible &&
                    AppWidgetRegistry.find(spec.widgetId)?.isAddOnDiscovery == true
            }
            .sortedBy { it.orderIndex }

    fun menuSpec(scope: MenuLayoutScope): MenuLayoutSpec =
        menuLayouts[scope] ?: MenuLayoutSpec(scope = scope)

    fun withWidgetUpdated(widgetId: String, transform: (WidgetPlacementSpec) -> WidgetPlacementSpec): WorkspaceLayoutConfig {
        val meta = AppWidgetRegistry.find(widgetId)
        val exists = widgets.any { it.widgetId == widgetId }
        val updatedList = if (exists) {
            widgets.map { w ->
                if (w.widgetId == widgetId) {
                    val next = transform(w)
                    if (meta?.lockedVisible == true) next.copy(visible = true) else next
                } else w
            }
        } else {
            val base = WidgetPlacementSpec(
                widgetId = widgetId,
                hostTarget = meta?.defaultHost ?: WidgetHostTarget.UNPLACED,
                orderIndex = widgets.size,
                span = meta?.defaultSpan ?: WidgetSpan.FULL,
                sizeScale = meta?.defaultScale ?: WidgetSizeScale.NORMAL,
                visible = true
            )
            widgets + transform(base)
        }
        return copy(widgets = reindexPerHost(updatedList))
    }

    fun moveWidgetInHost(widgetId: String, host: WidgetHostTarget, delta: Int): WorkspaceLayoutConfig {
        val hostList = widgetsForHost(host).toMutableList()
        val idx = hostList.indexOfFirst { it.widgetId == widgetId }
        if (idx < 0) return this
        val targetIdx = (idx + delta).coerceIn(0, hostList.lastIndex)
        if (targetIdx == idx) return this
        val moved = hostList.removeAt(idx)
        hostList.add(targetIdx, moved)
        val reindexedHost = hostList.mapIndexed { i, spec -> spec.copy(orderIndex = i) }
        val others = widgets.filterNot { it.hostTarget == host }
        return copy(widgets = reindexPerHost(others + reindexedHost))
    }

    fun placeAddOnWidget(widgetId: String, newHost: WidgetHostTarget): WorkspaceLayoutConfig {
        val nextOrder = widgetsForHost(newHost).size
        return withWidgetUpdated(widgetId) { spec ->
            spec.copy(
                hostTarget = newHost,
                orderIndex = if (spec.hostTarget == newHost) spec.orderIndex else nextOrder,
                visible = newHost != WidgetHostTarget.UNPLACED
            )
        }
    }

    fun withMenuUpdated(scope: MenuLayoutScope, transform: (MenuLayoutSpec) -> MenuLayoutSpec): WorkspaceLayoutConfig {
        val current = menuSpec(scope)
        val next = transform(current).let { m ->
            m.copy(
                gridColumns = m.gridColumns.coerceIn(scope.minGridColumns, scope.maxGridColumns),
                fontScale = m.fontScale.coerceIn(0.85f, 1.30f),
                buttonScale = m.buttonScale.coerceIn(0.85f, 1.30f),
                colWeightPrimary = m.colWeightPrimary.coerceIn(0.22f, 0.68f),
                colWeightSecondary = m.colWeightSecondary.coerceIn(0.14f, 0.48f),
                colWeightTertiary = m.colWeightTertiary.coerceIn(0.14f, 0.48f),
                splitPaneRatio = m.splitPaneRatio.coerceIn(0.35f, 0.65f)
            )
        }
        return copy(menuLayouts = menuLayouts + (scope to next))
    }

    /**
     * Deterministic diff count vs built-in default layout.
     * Used to unlock automatic Community Layout Gallery publishing when changeCount > 50.
     */
    fun computeChangeCount(baseline: WorkspaceLayoutConfig = defaultConfig()): Int {
        var changes = 0
        val baseWidgets = baseline.widgets.associateBy { it.widgetId }
        val curWidgets = widgets.associateBy { it.widgetId }

        AppWidgetRegistry.allWidgets.forEach { meta ->
            val base = baseWidgets[meta.id]
            val cur = curWidgets[meta.id]
            if (base != null && cur != null) {
                if (cur.hostTarget != base.hostTarget) changes += 2
                if (cur.orderIndex != base.orderIndex) changes += 1
                if (cur.span != base.span) changes += 1
                if (cur.sizeScale != base.sizeScale) changes += 1
                if (cur.visible != base.visible) changes += 1
            } else if (base == null && cur != null && cur.hostTarget != WidgetHostTarget.UNPLACED) {
                changes += 2
            }
        }

        MenuLayoutScope.entries.forEach { scope ->
            val baseM = baseline.menuSpec(scope)
            val curM = menuSpec(scope)
            if (curM.gridColumns != baseM.gridColumns) changes += 1
            if (curM.rowDensity != baseM.rowDensity) changes += 1
            if (abs(curM.fontScale - baseM.fontScale) >= 0.02f) changes += 1
            if (abs(curM.buttonScale - baseM.buttonScale) >= 0.02f) changes += 1
            if (abs(curM.colWeightPrimary - baseM.colWeightPrimary) >= 0.02f) changes += 1
            if (abs(curM.colWeightSecondary - baseM.colWeightSecondary) >= 0.02f) changes += 1
            if (abs(curM.colWeightTertiary - baseM.colWeightTertiary) >= 0.02f) changes += 1
            if (abs(curM.splitPaneRatio - baseM.splitPaneRatio) >= 0.02f) changes += 1
            if (curM.summaryOnTop != baseM.summaryOnTop) changes += 1

            // Count per-field customizations (order, hide, rename, hide label, width, inline)
            val baseFields = baseM.orderedFields().associateBy { it.fieldId }
            curM.orderedFields().forEach { cf ->
                val bf = baseFields[cf.fieldId] ?: return@forEach
                if (cf.visible != bf.visible) changes += 1
                if (cf.hideLabel != bf.hideLabel) changes += 1
                if (cf.customLabel != bf.customLabel) changes += 1
                if (cf.customSecondaryLabel != bf.customSecondaryLabel) changes += 1
                if (abs(cf.widthPercent - bf.widthPercent) >= 0.03f) changes += 1
                if (cf.orderIndex != bf.orderIndex) changes += 1
                if (cf.sameRowAsPrev != bf.sameRowAsPrev) changes += 1
            }

            // Count multi-choice default overrides
            MenuFieldRegistry.choicesFor(scope).forEach { choiceMeta ->
                if (curM.defaultChoice(choiceMeta.key) != baseM.defaultChoice(choiceMeta.key)) {
                    changes += 1
                }
            }
        }

        return changes
    }

    fun buildAutoSummary(): String {
        val hbVisible = visibleWidgetsForHost(WidgetHostTarget.DASHBOARD_HASIL_BUMI).size
        val stVisible = visibleWidgetsForHost(WidgetHostTarget.DASHBOARD_STORE).size
        val notaCols = menuSpec(MenuLayoutScope.NOTA_TIMBANG).gridColumns
        val posCols = menuSpec(MenuLayoutScope.STORE_POS).gridColumns
        val densityLabel = menuSpec(MenuLayoutScope.RIWAYAT_HB).rowDensity.label
        return "HB $hbVisible widget • Toko $stVisible widget • Nota ${notaCols}kol • POS ${posCols}kol • Baris $densityLabel"
    }

    fun toJsonString(): String {
        val root = JSONObject()
        root.put("v", CURRENT_SCHEMA_VERSION)

        val wArr = JSONArray()
        widgets.forEach { w ->
            wArr.put(
                JSONObject().apply {
                    put("id", w.widgetId)
                    put("host", w.hostTarget.name)
                    put("ord", w.orderIndex)
                    put("span", w.span.name)
                    put("sc", w.sizeScale.name)
                    put("vis", w.visible)
                }
            )
        }
        root.put("w", wArr)

        val mObj = JSONObject()
        MenuLayoutScope.entries.forEach { scope ->
            val m = menuSpec(scope)
            mObj.put(
                scope.name,
                JSONObject().apply {
                    put("gc", m.gridColumns)
                    put("den", m.rowDensity.name)
                    put("fs", m.fontScale.toDouble())
                    put("bs", m.buttonScale.toDouble())
                    put("c1", m.colWeightPrimary.toDouble())
                    put("c2", m.colWeightSecondary.toDouble())
                    put("c3", m.colWeightTertiary.toDouble())
                    put("sp", m.splitPaneRatio.toDouble())
                    put("top", m.summaryOnTop)

                    val fArr = JSONArray()
                    m.orderedFields().forEach { f ->
                        fArr.put(
                            JSONObject().apply {
                                put("id", f.fieldId)
                                put("vis", f.visible)
                                put("hl", f.hideLabel)
                                if (f.customLabel.isNotBlank()) put("lbl", f.customLabel)
                                if (f.customSecondaryLabel.isNotBlank()) put("slbl", f.customSecondaryLabel)
                                put("w", f.safeWidthPercent.toDouble())
                                put("ord", f.orderIndex)
                                put("row", f.sameRowAsPrev)
                            }
                        )
                    }
                    put("f", fArr)

                    val dObj = JSONObject()
                    MenuFieldRegistry.choicesFor(scope).forEach { choiceMeta ->
                        dObj.put(choiceMeta.key, m.defaultChoice(choiceMeta.key))
                    }
                    put("d", dObj)
                }
            )
        }
        root.put("m", mObj)
        return root.toString()
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
        const val COMMUNITY_PUBLISH_MIN_CHANGES = 51 // strictly > 50

        fun defaultWidgets(): List<WidgetPlacementSpec> {
            val hostCounters = mutableMapOf<WidgetHostTarget, Int>()
            return AppWidgetRegistry.allWidgets.map { meta ->
                val idx = hostCounters[meta.defaultHost] ?: 0
                hostCounters[meta.defaultHost] = idx + 1
                WidgetPlacementSpec(
                    widgetId = meta.id,
                    hostTarget = meta.defaultHost,
                    orderIndex = idx,
                    span = meta.defaultSpan,
                    sizeScale = meta.defaultScale,
                    visible = !meta.isAddOnDiscovery
                )
            }
        }

        fun defaultMenuLayouts(): Map<MenuLayoutScope, MenuLayoutSpec> =
            MenuLayoutScope.entries.associateWith { MenuLayoutSpec(scope = it) }

        fun defaultConfig(): WorkspaceLayoutConfig = WorkspaceLayoutConfig()

        fun chunkIntoGridRows(widgets: List<WidgetPlacementSpec>): List<List<WidgetPlacementSpec>> {
            val rows = mutableListOf<List<WidgetPlacementSpec>>()
            var currentRow = mutableListOf<WidgetPlacementSpec>()
            var currentUnits = 0
            widgets.forEach { w ->
                val u = w.span.units.coerceIn(2, 6)
                if (currentRow.isNotEmpty() && currentUnits + u > 6) {
                    rows.add(currentRow)
                    currentRow = mutableListOf()
                    currentUnits = 0
                }
                currentRow.add(w)
                currentUnits += u
                if (currentUnits >= 6) {
                    rows.add(currentRow)
                    currentRow = mutableListOf()
                    currentUnits = 0
                }
            }
            if (currentRow.isNotEmpty()) rows.add(currentRow)
            return rows
        }

        private fun reindexPerHost(list: List<WidgetPlacementSpec>): List<WidgetPlacementSpec> {
            val grouped = list.groupBy { it.hostTarget }
            return grouped.values.flatMap { group ->
                group.sortedBy { it.orderIndex }.mapIndexed { i, spec -> spec.copy(orderIndex = i) }
            }
        }

        fun fromJsonString(raw: String?): WorkspaceLayoutConfig {
            if (raw.isNullOrBlank()) return defaultConfig()
            return try {
                val root = JSONObject(raw)
                val parsedWidgets = mutableMapOf<String, WidgetPlacementSpec>()
                val wArr = root.optJSONArray("w")
                if (wArr != null) {
                    for (i in 0 until wArr.length()) {
                        val obj = wArr.optJSONObject(i) ?: continue
                        val id = obj.optString("id").trim()
                        val meta = AppWidgetRegistry.find(id) ?: continue
                        val parsedHost = WidgetHostTarget.fromRaw(obj.optString("host", meta.defaultHost.name))
                        val safeHost = if (meta.isAddOnDiscovery) {
                            if (parsedHost in meta.supportedHosts) parsedHost else meta.defaultHost
                        } else {
                            meta.defaultHost
                        }
                        parsedWidgets[id] = WidgetPlacementSpec(
                            widgetId = id,
                            hostTarget = safeHost,
                            orderIndex = obj.optInt("ord", i).coerceAtLeast(0),
                            span = WidgetSpan.fromRaw(obj.optString("span", meta.defaultSpan.name)),
                            sizeScale = WidgetSizeScale.fromRaw(obj.optString("sc", meta.defaultScale.name)),
                            visible = if (meta.lockedVisible) true else obj.optBoolean("vis", !meta.isAddOnDiscovery)
                        )
                    }
                }
                // Merge any newly registered widgets that did not exist when this JSON was saved
                val mergedWidgets = defaultWidgets().map { def ->
                    parsedWidgets[def.widgetId] ?: def
                }

                val parsedMenus = defaultMenuLayouts().toMutableMap()
                val mObj = root.optJSONObject("m")
                if (mObj != null) {
                    MenuLayoutScope.entries.forEach { scope ->
                        val obj = mObj.optJSONObject(scope.name) ?: return@forEach

                        val parsedFieldMap = mutableMapOf<String, MenuFieldSpec>()
                        val fArr = obj.optJSONArray("f")
                        if (fArr != null) {
                            for (i in 0 until fArr.length()) {
                                val fObj = fArr.optJSONObject(i) ?: continue
                                val fId = fObj.optString("id").trim()
                                val fMeta = MenuFieldRegistry.findField(fId) ?: continue
                                if (fMeta.scope != scope) continue
                                parsedFieldMap[fId] = MenuFieldSpec(
                                    fieldId = fId,
                                    visible = if (!fMeta.supportsHide) true else fObj.optBoolean("vis", fMeta.defaultVisible),
                                    hideLabel = fObj.optBoolean("hl", false),
                                    customLabel = fObj.optString("lbl", "").take(48),
                                    customSecondaryLabel = fObj.optString("slbl", "").take(48),
                                    widthPercent = fObj.optDouble("w", fMeta.defaultWidthPercent.toDouble())
                                        .toFloat().coerceIn(0.28f, 1.0f),
                                    orderIndex = fObj.optInt("ord", i).coerceAtLeast(0),
                                    sameRowAsPrev = fObj.optBoolean("row", fMeta.defaultSameRowAsPrev)
                                )
                            }
                        }
                        val mergedFields = MenuFieldRegistry.defaultFieldSpecs(scope)
                            .map { def -> parsedFieldMap[def.fieldId] ?: def }
                            .sortedBy { it.orderIndex }
                            .mapIndexed { idx, s -> s.copy(orderIndex = idx) }

                        val parsedChoices = MenuFieldRegistry.defaultChoicesMap(scope).toMutableMap()
                        val dObj = obj.optJSONObject("d")
                        if (dObj != null) {
                            MenuFieldRegistry.choicesFor(scope).forEach { cMeta ->
                                val rawVal = dObj.optString(cMeta.key, "")
                                if (cMeta.options.any { it.value == rawVal }) {
                                    parsedChoices[cMeta.key] = rawVal
                                }
                            }
                        }

                        parsedMenus[scope] = MenuLayoutSpec(
                            scope = scope,
                            gridColumns = obj.optInt("gc", scope.defaultGridColumns)
                                .coerceIn(scope.minGridColumns, scope.maxGridColumns),
                            rowDensity = LayoutDensity.fromRaw(obj.optString("den")),
                            fontScale = obj.optDouble("fs", 1.0).toFloat().coerceIn(0.85f, 1.30f),
                            buttonScale = obj.optDouble("bs", 1.0).toFloat().coerceIn(0.85f, 1.30f),
                            colWeightPrimary = obj.optDouble("c1", 0.48).toFloat().coerceIn(0.22f, 0.68f),
                            colWeightSecondary = obj.optDouble("c2", 0.24).toFloat().coerceIn(0.14f, 0.48f),
                            colWeightTertiary = obj.optDouble("c3", 0.28).toFloat().coerceIn(0.14f, 0.48f),
                            splitPaneRatio = obj.optDouble("sp", 0.50).toFloat().coerceIn(0.35f, 0.65f),
                            summaryOnTop = obj.optBoolean("top", true),
                            fieldSpecs = mergedFields,
                            defaultChoices = parsedChoices
                        )
                    }
                }

                WorkspaceLayoutConfig(
                    schemaVersion = root.optInt("v", CURRENT_SCHEMA_VERSION),
                    widgets = reindexPerHost(mergedWidgets),
                    menuLayouts = parsedMenus
                )
            } catch (_: Exception) {
                defaultConfig()
            }
        }
    }
}

object LayoutPresetSlots {
    const val DEFAULT_ID = "default"
    const val SLOT_1 = "slot_1"
    const val SLOT_2 = "slot_2"

    val customSlotIds = listOf(SLOT_1, SLOT_2)

    fun isCustomSlot(slotId: String): Boolean = slotId == SLOT_1 || slotId == SLOT_2

    fun displaySlotLabel(slotId: String): String = when (slotId) {
        SLOT_1 -> "Preset Kustom 1"
        SLOT_2 -> "Preset Kustom 2"
        else -> "Default Bawaan"
    }
}

/**
 * Per-user Cloud Firestore custom layout preset (strictly max 2 slots: slot_1 & slot_2).
 */
@Keep
@IgnoreExtraProperties
data class UserLayoutPreset(
    @DocumentId val id: String = "",
    val userId: String = "",
    val slotId: String = LayoutPresetSlots.SLOT_1,
    val name: String = "Preset Kustom",
    val authorLabel: String = "",
    val layoutJson: String = "",
    val changeCount: Int = 0,
    val publishedToGallery: Boolean = false,
    val sourceGalleryId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedConfig(): WorkspaceLayoutConfig = WorkspaceLayoutConfig.fromJsonString(layoutJson)
}

/**
 * Sanitized public preset in the Community Layout Gallery (auto-published when changeCount > 50).
 * Strictly zero business/financial/contact PII.
 */
@Keep
@IgnoreExtraProperties
data class PublicLayoutPreset(
    @DocumentId val id: String = "",
    val authorUid: String = "",
    val slotId: String = LayoutPresetSlots.SLOT_1,
    val name: String = "",
    val authorLabel: String = "Pengguna",
    val summary: String = "",
    val layoutJson: String = "",
    val changeCount: Int = 0,
    val widgetCount: Int = 0,
    val menuCount: Int = MenuLayoutScope.entries.size,
    val installCount: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedConfig(): WorkspaceLayoutConfig = WorkspaceLayoutConfig.fromJsonString(layoutJson)
}
