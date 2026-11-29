package com.example.data.local

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Cryptographic & validation utilities for PROTON 2.0.
 * Never stores plaintext passwords or OTPs. Uses PBKDF2-HMAC-SHA256 with random 16-byte salts
 * and pure-Kotlin hex encoding (works identically across API 24–36 and local JVM unit tests).
 */
object SecurityCrypto {
    private const val ITERATIONS = 12_000
    private const val KEY_LENGTH_BITS = 256
    private val random = SecureRandom()

    fun generateSaltBase64(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return bytes.toHex()
    }

    fun hashPassword(password: String, saltHex: String): String {
        val salt = saltHex.hexToBytes()
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val hash = factory.generateSecret(spec).encoded
        return hash.toHex()
    }

    fun verifyPassword(password: String, saltHex: String, expectedHash: String): Boolean {
        val candidate = hashPassword(password, saltHex)
        return MessageDigest.isEqual(candidate.toByteArray(), expectedHash.toByteArray())
    }

    fun hashOtp(otp: String, saltHex: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$saltHex:$otp".toByteArray(Charsets.UTF_8))
        return bytes.toHex()
    }

    fun isValidEmail(email: String): Boolean {
        return Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$").matches(email.trim())
    }

    fun isValidIndianOrE164Phone(phone: String): Boolean {
        val clean = phone.replace(Regex("[\\s-]"), "")
        return Regex("^(\\+91)?[6-9][0-9]{9}$|^\\+[1-9][0-9]{7,14}$").matches(clean)
    }

    fun validatePasswordStrength(password: String): String? {
        if (password.length < 8) return "Password must be at least 8 characters."
        if (!password.any { it.isDigit() }) return "Password must contain at least one digit."
        if (!password.any { it.isUpperCase() }) return "Password must contain an uppercase letter."
        return null
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytes(): ByteArray {
        val clean = if (length % 2 == 0) this else "0$this"
        return ByteArray(clean.length / 2) { idx ->
            clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
    }
}
