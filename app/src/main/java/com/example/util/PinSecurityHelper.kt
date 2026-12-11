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

    /** Strictly 4 digits for newly created or updated Admin PINs. */
    fun isValidNewAdminPinFormat(pin: String): Boolean {
        return pin.length == 4 && pin.all { it.isDigit() }
    }

    /** Backward-compatible check for verifying existing 4..6 digit Admin PIN hashes. */
    fun isValidPinFormat(pin: String): Boolean {
        return pin.length in 4..6 && pin.all { it.isDigit() }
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
