package com.example.util

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Cryptographic helper for hashing and verifying the Admin PIN using PBKDF2-HMAC-SHA256
 * with per-account random salt and constant-time comparison. Never stores plaintext PINs.
 */
object PinSecurityHelper {

    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 65_536
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16

    /** 4 to 8 alphanumeric characters (digits 0-9, lowercase a-z, uppercase A-Z) for Admin PINs. */
    fun isValidNewAdminPinFormat(pin: String): Boolean {
        return pin.length in 4..8 && pin.all { it.isAsciiAlphaNumeric() }
    }

    /** Validates both legacy 4..6 digit PINs and new 4..8 alphanumeric PINs. */
    fun isValidPinFormat(pin: String): Boolean {
        return pin.length in 4..8 && pin.all { it.isAsciiAlphaNumeric() }
    }

    fun sanitizePinInput(raw: String): String {
        return raw.filter { it.isAsciiAlphaNumeric() }.take(8)
    }

    private fun Char.isAsciiAlphaNumeric(): Boolean {
        return this in '0'..'9' || this in 'a'..'z' || this in 'A'..'Z'
    }

    fun generateSaltHex(): String {
        val bytes = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(bytes)
        return bytes.toHexString()
    }

    fun hashPin(pin: String, saltHex: String): String {
        val saltBytes = saltHex.hexToBytes()
        val spec = PBEKeySpec(pin.toCharArray(), saltBytes, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(ALGORITHM)
            val hashBytes = factory.generateSecret(spec).encoded
            hashBytes.toHexString()
        } finally {
            spec.clearPassword()
        }
    }

    fun verifyPin(pin: String, saltHex: String, expectedHashHex: String): Boolean {
        if (!isValidPinFormat(pin) || saltHex.isBlank() || expectedHashHex.isBlank()) return false
        return runCatching {
            val computed = hashPin(pin, saltHex).hexToBytes()
            val expected = expectedHashHex.hexToBytes()
            MessageDigest.isEqual(computed, expected)
        }.getOrDefault(false)
    }

    fun normalizeEmailKey(email: String): String {
        return email.trim().lowercase(java.util.Locale.US)
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
        return digest.toHexString()
    }

    /**
     * Deterministic salted SHA-256 hash used exclusively for server-side Firestore Rules
     * verification during personal-email Staff pairing (`security/pinVerifier`).
     */
    fun computeTeamPairingHash(saltHex: String, pin: String): String {
        return sha256Hex("${saltHex.trim()}:${pin.trim()}")
    }

    private fun ByteArray.toHexString(): String {
        val sb = StringBuilder(size * 2)
        for (b in this) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }

    private fun String.hexToBytes(): ByteArray {
        val clean = trim()
        require(clean.length % 2 == 0) { "Invalid hex string length" }
        val result = ByteArray(clean.length / 2)
        for (i in result.indices) {
            val hi = Character.digit(clean[i * 2], 16)
            val lo = Character.digit(clean[i * 2 + 1], 16)
            require(hi >= 0 && lo >= 0) { "Invalid hex character" }
            result[i] = ((hi shl 4) + lo).toByte()
        }
        return result
    }
}
