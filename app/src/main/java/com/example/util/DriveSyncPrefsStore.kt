package com.example.util

import android.content.Context
import android.content.SharedPreferences

data class DriveSyncConfig(
    val isConnected: Boolean = false,
    val autoSyncEnabled: Boolean = false,
    val folderId: String = "",
    val photosFolderId: String = "",
    val spreadsheetId: String = "",
    val spreadsheetUrl: String = "",
    val backupFileId: String = "",
    val lastSyncMillis: Long = 0L,
    val lastSyncSummary: String = ""
)

class DriveSyncPrefsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(userId: String): DriveSyncConfig {
        val p = prefix(userId)
        return DriveSyncConfig(
            isConnected = prefs.getBoolean("${p}connected", false),
            autoSyncEnabled = prefs.getBoolean("${p}auto_sync", false),
            folderId = prefs.getString("${p}folder_id", "").orEmpty(),
            photosFolderId = prefs.getString("${p}photos_folder_id", "").orEmpty(),
            spreadsheetId = prefs.getString("${p}sheet_id", "").orEmpty(),
            spreadsheetUrl = prefs.getString("${p}sheet_url", "").orEmpty(),
            backupFileId = prefs.getString("${p}backup_file_id", "").orEmpty(),
            lastSyncMillis = prefs.getLong("${p}last_sync", 0L),
            lastSyncSummary = prefs.getString("${p}last_summary", "").orEmpty()
        )
    }

    fun save(userId: String, config: DriveSyncConfig) {
        val p = prefix(userId)
        prefs.edit()
            .putBoolean("${p}connected", config.isConnected)
            .putBoolean("${p}auto_sync", config.autoSyncEnabled)
            .putString("${p}folder_id", config.folderId)
            .putString("${p}photos_folder_id", config.photosFolderId)
            .putString("${p}sheet_id", config.spreadsheetId)
            .putString("${p}sheet_url", config.spreadsheetUrl)
            .putString("${p}backup_file_id", config.backupFileId)
            .putLong("${p}last_sync", config.lastSyncMillis)
            .putString("${p}last_summary", config.lastSyncSummary)
            .apply()
    }

    fun clearConnection(userId: String) {
        val p = prefix(userId)
        prefs.edit()
            .putBoolean("${p}connected", false)
            .putBoolean("${p}auto_sync", false)
            .apply()
    }

    private fun prefix(userId: String): String = "drive_${userId}_"

    companion object {
        private const val PREFS_NAME = "nota_timbang_drive_sync"
    }
}
