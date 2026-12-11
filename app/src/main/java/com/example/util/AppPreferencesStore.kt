package com.example.util

import android.content.Context
import android.content.SharedPreferences
import com.example.domain.ThousandRoundingMode

/**
 * Device-local user preferences such as preferred thousand rounding mode and dismissed update banner.
 */
class AppPreferencesStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * Returns previously selected thousand rounding mode ([ThousandRoundingMode.DOWN] or
     * [ThousandRoundingMode.UP]), or null if the user has not chosen a preference yet.
     */
    fun getPreferredRoundingMode(): ThousandRoundingMode? {
        val raw = prefs.getString(KEY_PREFERRED_ROUNDING_MODE, null) ?: return null
        return when (raw) {
            ThousandRoundingMode.DOWN.name -> ThousandRoundingMode.DOWN
            ThousandRoundingMode.UP.name -> ThousandRoundingMode.UP
            else -> null
        }
    }

    /**
     * Persists [ThousandRoundingMode.DOWN] or [ThousandRoundingMode.UP] as the default for future notes.
     */
    fun savePreferredRoundingMode(mode: ThousandRoundingMode) {
        if (mode == ThousandRoundingMode.DOWN || mode == ThousandRoundingMode.UP) {
            prefs.edit()
                .putString(KEY_PREFERRED_ROUNDING_MODE, mode.name)
                .apply()
        }
    }

    fun getDismissedUpdateVersionCode(): Int {
        return prefs.getInt(KEY_DISMISSED_UPDATE_VERSION_CODE, 0)
    }

    fun setDismissedUpdateVersionCode(versionCode: Int) {
        prefs.edit()
            .putInt(KEY_DISMISSED_UPDATE_VERSION_CODE, versionCode)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "nota_timbang_app_prefs"
        private const val KEY_PREFERRED_ROUNDING_MODE = "preferred_rounding_mode"
        private const val KEY_DISMISSED_UPDATE_VERSION_CODE = "dismissed_update_version_code"
    }
}
