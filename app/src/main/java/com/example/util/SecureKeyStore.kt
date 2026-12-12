package com.example.util

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.data.model.OwnerVoiceBaseline
import com.example.data.model.VoiceTeachingRule
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore (AES-256-GCM) secure storage for the user's BYOK Gemini API Key
 * and local preferences for Module 4 (Hands-Free Voice Assistant, Selective Lockout, Owner Voice
 * Baseline, and Teaching Rules).
 */
class SecureKeyStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveGeminiApiKey(rawKey: String, validated: Boolean) {
        val clean = rawKey.trim()
        if (clean.isEmpty()) {
            clearGeminiApiKey()
            return
        }
        val encrypted = encryptAesGcm(clean)
        prefs.edit()
            .putString(KEY_GEMINI_ENC, encrypted)
            .putBoolean(KEY_GEMINI_VALIDATED, validated)
            .apply()
    }

    /**
     * Saves the user's API key locally without running an online network check.
     * Clears stale model metadata so auto-discovery selects the best Flash model
     * once online, and keeps the Hands-Free Voice master switch locked until
     * an online connection test succeeds.
     */
    fun saveGeminiApiKeyOffline(rawKey: String) {
        val clean = rawKey.trim()
        if (clean.isEmpty()) {
            clearGeminiApiKey()
            return
        }
        val encrypted = encryptAesGcm(clean)
        prefs.edit()
            .putString(KEY_GEMINI_ENC, encrypted)
            .putBoolean(KEY_GEMINI_VALIDATED, false)
            .putBoolean(KEY_VOICE_ENABLED, false)
            .remove(KEY_GEMINI_MODEL)
            .remove(KEY_GEMINI_MODELS_LIST)
            .apply()
    }

    fun getGeminiApiKey(): String {
        val stored = prefs.getString(KEY_GEMINI_ENC, null) ?: return ""
        return decryptAesGcm(stored) ?: ""
    }

    fun hasSavedGeminiApiKey(): Boolean = getGeminiApiKey().isNotBlank()

    fun isGeminiKeyValidated(): Boolean =
        prefs.getBoolean(KEY_GEMINI_VALIDATED, false) && hasSavedGeminiApiKey()

    fun isGeminiKeySavedOffline(): Boolean =
        hasSavedGeminiApiKey() && !prefs.getBoolean(KEY_GEMINI_VALIDATED, false)

    fun clearGeminiApiKey() {
        prefs.edit()
            .remove(KEY_GEMINI_ENC)
            .remove(KEY_GEMINI_MODEL)
            .remove(KEY_GEMINI_MODELS_LIST)
            .putBoolean(KEY_GEMINI_VALIDATED, false)
            .putBoolean(KEY_VOICE_ENABLED, false)
            .apply()
    }

    fun saveSelectedGeminiModel(modelName: String) {
        val clean = modelName.trim().removePrefix("models/")
        if (clean.isEmpty()) {
            prefs.edit().remove(KEY_GEMINI_MODEL).apply()
        } else {
            prefs.edit().putString(KEY_GEMINI_MODEL, clean).apply()
        }
    }

    fun getSelectedGeminiModel(): String =
        prefs.getString(KEY_GEMINI_MODEL, "").orEmpty().trim()

    fun saveDiscoveredGeminiModels(models: List<String>) {
        val arr = JSONArray()
        models.map { it.trim().removePrefix("models/") }
            .filter { it.isNotBlank() }
            .distinct()
            .forEach { arr.put(it) }
        prefs.edit().putString(KEY_GEMINI_MODELS_LIST, arr.toString()).apply()
    }

    fun getDiscoveredGeminiModels(): List<String> {
        val raw = prefs.getString(KEY_GEMINI_MODELS_LIST, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val m = arr.optString(i).trim()
                    if (m.isNotEmpty()) add(m)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun isVoiceAssistantEnabled(): Boolean =
        prefs.getBoolean(KEY_VOICE_ENABLED, false) && isGeminiKeyValidated()

    fun setVoiceAssistantEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VOICE_ENABLED, enabled && isGeminiKeyValidated()).apply()
    }

    fun getLockedActionIds(): Set<String> =
        prefs.getStringSet(KEY_LOCKED_ACTIONS, emptySet()).orEmpty().toSet()

    fun setActionLocked(actionId: String, locked: Boolean) {
        val next = getLockedActionIds().toMutableSet()
        if (locked) next.add(actionId) else next.remove(actionId)
        prefs.edit().putStringSet(KEY_LOCKED_ACTIONS, next).apply()
    }

    fun saveOwnerVoiceBaseline(baseline: OwnerVoiceBaseline) {
        val obj = JSONObject().apply {
            put("calibratedAtMillis", baseline.calibratedAtMillis)
            put("avgPitchHz", baseline.avgPitchHz.toDouble())
            put("avgZcr", baseline.avgZcr.toDouble())
            put("calibratedActionCount", baseline.calibratedActionCount)
            put("spectralProfile", JSONArray(baseline.spectralProfile.map { it.toDouble() }))
        }
        prefs.edit().putString(KEY_OWNER_BASELINE, obj.toString()).apply()
    }

    fun getOwnerVoiceBaseline(): OwnerVoiceBaseline {
        val raw = prefs.getString(KEY_OWNER_BASELINE, null) ?: return OwnerVoiceBaseline()
        return runCatching {
            val obj = JSONObject(raw)
            val arr = obj.optJSONArray("spectralProfile")
            val profile = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) add(arr.optDouble(i, 0.0).toFloat())
                }
            }
            OwnerVoiceBaseline(
                calibratedAtMillis = obj.optLong("calibratedAtMillis", 0L),
                avgPitchHz = obj.optDouble("avgPitchHz", 0.0).toFloat(),
                avgZcr = obj.optDouble("avgZcr", 0.0).toFloat(),
                spectralProfile = profile,
                calibratedActionCount = obj.optInt("calibratedActionCount", 0)
            )
        }.getOrDefault(OwnerVoiceBaseline())
    }

    fun getTeachingRules(): List<VoiceTeachingRule> {
        val raw = prefs.getString(KEY_TEACHING_RULES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        VoiceTeachingRule(
                            id = o.optString("id"),
                            triggerPhrase = o.optString("triggerPhrase"),
                            instructionAction = o.optString("instructionAction"),
                            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveTeachingRules(rules: List<VoiceTeachingRule>) {
        val arr = JSONArray()
        rules.forEach { rule ->
            arr.put(
                JSONObject().apply {
                    put("id", rule.id)
                    put("triggerPhrase", rule.triggerPhrase)
                    put("instructionAction", rule.instructionAction)
                    put("createdAtMillis", rule.createdAtMillis)
                }
            )
        }
        prefs.edit().putString(KEY_TEACHING_RULES, arr.toString()).apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    private fun encryptAesGcm(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptAesGcm(encoded: String): String? = runCatching {
        val combined = Base64.decode(encoded, Base64.DEFAULT)
        if (combined.size <= GCM_IV_LENGTH) return null
        val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
        val cipherBytes = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }.getOrNull()

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "jubehasbum_byok_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128

        private const val PREFS_NAME = "jubehasbum_voice_secure_prefs"
        private const val KEY_GEMINI_ENC = "gemini_api_key_enc"
        private const val KEY_GEMINI_VALIDATED = "gemini_api_key_validated"
        private const val KEY_GEMINI_MODEL = "gemini_selected_model"
        private const val KEY_GEMINI_MODELS_LIST = "gemini_discovered_models_json"
        private const val KEY_VOICE_ENABLED = "voice_assistant_enabled"
        private const val KEY_LOCKED_ACTIONS = "voice_locked_action_ids"
        private const val KEY_OWNER_BASELINE = "voice_owner_baseline_json"
        private const val KEY_TEACHING_RULES = "voice_teaching_rules_json"
    }
}
