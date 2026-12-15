package com.example.util

import android.content.Context
import com.example.domain.ThousandRoundingMode

enum class DefaultStartupView(
    val key: String,
    val title: String,
    val subtitle: String
) {
    HASIL_BUMI(
        key = "hasil_bumi",
        title = "Mode Timbang Hasil Bumi",
        subtitle = "Langsung buka Beranda Timbangan, Nota 30/300 & Buku Besar"
    ),
    TOKO(
        key = "toko",
        title = "Mode Jualan Toko (POS)",
        subtitle = "Langsung buka Beranda Kasir Toko, Beli Stok & Buku Stok"
    ),
    DUAL_VIEW_TABLET(
        key = "dual_view_tablet",
        title = "Dual-View (Khusus Tablet)",
        subtitle = "Layar ganda Hasil Bumi + Toko di Tablet; otomatis Hasil Bumi di HP"
    );

    companion object {
        fun fromKey(raw: String?): DefaultStartupView {
            return entries.firstOrNull { it.key == raw } ?: DUAL_VIEW_TABLET
        }
    }
}

/**
 * Stores lightweight local device preferences (Default View on launch, preferred rounding mode,
 * and per-UID Admin PIN gate state).
 */
class AppPreferencesStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getDefaultStartupView(): DefaultStartupView {
        return DefaultStartupView.fromKey(prefs.getString(KEY_DEFAULT_STARTUP_VIEW, null))
    }

    fun setDefaultStartupView(view: DefaultStartupView) {
        prefs.edit().putString(KEY_DEFAULT_STARTUP_VIEW, view.key).apply()
    }

    fun getPreferredRoundingMode(): ThousandRoundingMode {
        val raw = prefs.getString(KEY_PREFERRED_ROUNDING_MODE, null)
        return ThousandRoundingMode.entries.firstOrNull { it.name == raw } ?: ThousandRoundingMode.DOWN
    }

    fun savePreferredRoundingMode(mode: ThousandRoundingMode) {
        prefs.edit().putString(KEY_PREFERRED_ROUNDING_MODE, mode.name).apply()
    }

    fun isAdminSessionVerified(uid: String): Boolean {
        if (uid.isBlank()) return false
        return prefs.getString(KEY_VERIFIED_ADMIN_UID, null) == uid
    }

    fun markAdminSessionVerified(uid: String) {
        if (uid.isBlank()) return
        prefs.edit().putString(KEY_VERIFIED_ADMIN_UID, uid).apply()
    }

    fun clearAdminSessionVerification() {
        prefs.edit().remove(KEY_VERIFIED_ADMIN_UID).apply()
    }

    private fun normalizeKeyPart(raw: String): String =
        raw.trim().lowercase(java.util.Locale("id", "ID"))
            .replace(Regex("\\s+"), " ")

    fun saveLastCashCommodityPrice(
        commodityName: String,
        pricePerKg: Double,
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        val norm = normalizeKeyPart(commodityName)
        if (norm.isEmpty() || pricePerKg <= 0.5) return
        prefs.edit()
            .putString("${KEY_LAST_CASH_PRICE_PREFIX}$norm", pricePerKg.toString())
            .putLong("${KEY_LAST_CASH_PRICE_TIME_PREFIX}$norm", timestampMillis)
            .apply()
    }

    fun getLastCashCommodityPrice(commodityName: String): Pair<Double, Long>? {
        val norm = normalizeKeyPart(commodityName)
        if (norm.isEmpty()) return null
        val price = prefs.getString("${KEY_LAST_CASH_PRICE_PREFIX}$norm", null)
            ?.toDoubleOrNull()
            ?.takeIf { it > 0.5 } ?: return null
        val ts = prefs.getLong("${KEY_LAST_CASH_PRICE_TIME_PREFIX}$norm", 0L)
        return price to ts
    }

    fun getAcknowledgedCashPriceForCustomer(sellerName: String, commodityName: String): Double? {
        val normSeller = normalizeKeyPart(sellerName)
        val normCommodity = normalizeKeyPart(commodityName)
        if (normSeller.isEmpty() || normCommodity.isEmpty()) return null
        return prefs.getString("${KEY_ACK_PRICE_PREFIX}${normSeller}||${normCommodity}", null)
            ?.toDoubleOrNull()
            ?.takeIf { it > 0.5 }
    }

    fun markCashPriceAcknowledgedForCustomer(
        sellerName: String,
        commodityName: String,
        cashPricePerKg: Double
    ) {
        val normSeller = normalizeKeyPart(sellerName)
        val normCommodity = normalizeKeyPart(commodityName)
        if (normSeller.isEmpty() || normCommodity.isEmpty() || cashPricePerKg <= 0.5) return
        prefs.edit()
            .putString("${KEY_ACK_PRICE_PREFIX}${normSeller}||${normCommodity}", cashPricePerKg.toString())
            .apply()
    }

    fun getCachedActiveReceiptPreset(): com.example.data.model.ReceiptDesignPreset? {
        val raw = prefs.getString(KEY_ACTIVE_RECEIPT_PRESET_JSON, null)
        return com.example.data.model.ReceiptDesignPreset.fromCacheJsonString(raw)
    }

    fun saveCachedActiveReceiptPreset(preset: com.example.data.model.ReceiptDesignPreset) {
        prefs.edit()
            .putString(KEY_ACTIVE_RECEIPT_PRESET_JSON, preset.toCacheJsonString())
            .apply()
    }

    fun getCachedActiveStoreReceiptPreset(): com.example.data.model.ReceiptDesignPreset? {
        val raw = prefs.getString(KEY_ACTIVE_STORE_RECEIPT_PRESET_JSON, null)
        return com.example.data.model.ReceiptDesignPreset.fromCacheJsonString(raw)
    }

    fun saveCachedActiveStoreReceiptPreset(preset: com.example.data.model.ReceiptDesignPreset) {
        prefs.edit()
            .putString(KEY_ACTIVE_STORE_RECEIPT_PRESET_JSON, preset.toCacheJsonString())
            .apply()
    }

    fun getCachedWorkspaceLayoutConfig(): com.example.data.model.WorkspaceLayoutConfig {
        val raw = prefs.getString(KEY_ACTIVE_WORKSPACE_LAYOUT_JSON, null)
        return com.example.data.model.WorkspaceLayoutConfig.fromJsonString(raw)
    }

    fun saveCachedWorkspaceLayoutConfig(config: com.example.data.model.WorkspaceLayoutConfig) {
        prefs.edit()
            .putString(KEY_ACTIVE_WORKSPACE_LAYOUT_JSON, config.toJsonString())
            .apply()
    }

    fun getCachedActiveLayoutSlotId(): String {
        return prefs.getString(KEY_ACTIVE_LAYOUT_SLOT_ID, null)
            ?.takeIf { it.isNotBlank() }
            ?: com.example.data.model.LayoutPresetSlots.DEFAULT_ID
    }

    fun saveCachedActiveLayoutSlotId(slotId: String) {
        prefs.edit()
            .putString(KEY_ACTIVE_LAYOUT_SLOT_ID, slotId.ifBlank { com.example.data.model.LayoutPresetSlots.DEFAULT_ID })
            .apply()
    }

    fun getSeenAddOnWidgetIds(): Set<String> {
        return prefs.getStringSet(KEY_SEEN_ADDON_WIDGET_IDS, emptySet())?.toSet() ?: emptySet()
    }

    fun markAddOnWidgetSeen(widgetId: String) {
        if (widgetId.isBlank()) return
        val updated = getSeenAddOnWidgetIds().toMutableSet().apply { add(widgetId) }
        prefs.edit().putStringSet(KEY_SEEN_ADDON_WIDGET_IDS, updated).apply()
    }

    fun markAllAddOnWidgetsSeen(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val updated = getSeenAddOnWidgetIds().toMutableSet().apply { addAll(ids) }
        prefs.edit().putStringSet(KEY_SEEN_ADDON_WIDGET_IDS, updated).apply()
    }

    companion object {
        private const val PREFS_NAME = "bukubesar_general_prefs"
        private const val KEY_DEFAULT_STARTUP_VIEW = "default_startup_view"
        private const val KEY_PREFERRED_ROUNDING_MODE = "preferred_rounding_mode"
        private const val KEY_VERIFIED_ADMIN_UID = "verified_admin_session_uid"
        private const val KEY_LAST_CASH_PRICE_PREFIX = "last_cash_price_"
        private const val KEY_LAST_CASH_PRICE_TIME_PREFIX = "last_cash_price_ts_"
        private const val KEY_ACK_PRICE_PREFIX = "ack_cash_price_"
        private const val KEY_ACTIVE_RECEIPT_PRESET_JSON = "active_receipt_preset_json"
        private const val KEY_ACTIVE_STORE_RECEIPT_PRESET_JSON = "active_store_receipt_preset_json"
        private const val KEY_ACTIVE_WORKSPACE_LAYOUT_JSON = "active_workspace_layout_json"
        private const val KEY_ACTIVE_LAYOUT_SLOT_ID = "active_layout_slot_id"
        private const val KEY_SEEN_ADDON_WIDGET_IDS = "seen_addon_widget_ids"
    }
}
