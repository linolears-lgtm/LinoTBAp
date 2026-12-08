package com.example.util

import android.content.Context
import android.os.Build
import com.example.data.model.DeviceRole
import java.util.Locale
import java.util.UUID

/**
 * Provides a stable local device installation ID (compliant with Firestore document ID rules),
 * a human-readable default device name, and an offline fail-closed cache of the last known role.
 */
class DeviceIdentityStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun getOrCreateDeviceId(): String {
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank() && VALID_ID_REGEX.matches(existing)) {
            return existing
        }
        val generated = "dev_" + UUID.randomUUID().toString().replace("-", "").take(16)
        prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
        return generated
    }

    fun getDefaultDeviceName(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val combined = when {
            model.isBlank() && manufacturer.isBlank() -> "Perangkat Android"
            model.lowercase(Locale.ROOT).startsWith(manufacturer.lowercase(Locale.ROOT)) -> model
            else -> "$manufacturer $model"
        }
        return combined
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
            .trim()
            .take(80)
            .ifBlank { "Perangkat Android" }
    }

    fun getCachedRole(userId: String): DeviceRole? {
        val raw = prefs.getString("${KEY_ROLE_PREFIX}$userId", null) ?: return null
        return DeviceRole.fromRaw(raw)
    }

    fun setCachedRole(userId: String, role: DeviceRole) {
        prefs.edit().putString("${KEY_ROLE_PREFIX}$userId", role.name).apply()
    }

    fun getCachedPinEnabled(userId: String): Boolean {
        return prefs.getBoolean("${KEY_PIN_ENABLED_PREFIX}$userId", false)
    }

    fun setCachedPinEnabled(userId: String, enabled: Boolean) {
        prefs.edit().putBoolean("${KEY_PIN_ENABLED_PREFIX}$userId", enabled).apply()
    }

    companion object {
        private const val PREFS_NAME = "nota_timbang_device_identity"
        private const val KEY_DEVICE_ID = "local_device_id"
        private const val KEY_ROLE_PREFIX = "cached_role_"
        private const val KEY_PIN_ENABLED_PREFIX = "cached_pin_enabled_"
        private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{4,64}$")
    }
}
