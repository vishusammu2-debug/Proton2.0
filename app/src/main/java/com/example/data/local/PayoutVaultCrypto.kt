package com.example.data.local

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts sensitive customer payout destination metadata (bank account numbers, IFSC, UPI VPAs)
 * with an AndroidKeyStore hardware-backed AES-256-GCM key before storing in Room, and enforces
 * strict input validation & masking. Never requests or stores UPI PINs or banking OTPs.
 */
object PayoutVaultCrypto {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "proton_payout_vault_aes_gcm"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    private val IFSC_REGEX = Regex("^[A-Z]{4}0[A-Z0-9]{6}$")
    private val ACCOUNT_REGEX = Regex("^[0-9]{9,18}$")
    private val UPI_VPA_REGEX = Regex("^[a-zA-Z0-9._-]{2,256}@[a-zA-Z0-9]{2,64}$")

    private const val OWNER_SETTLEMENT_UPI = "9980536289-1@naviaxis"

    fun isValidAccountHolderName(name: String): Boolean {
        val clean = name.trim()
        return clean.length >= 2 && clean.all { it.isLetter() || it == ' ' || it == '.' }
    }

    fun isValidBankAccountNumber(accountNumber: String): Boolean {
        return ACCOUNT_REGEX.matches(accountNumber.replace(Regex("[\\s-]"), ""))
    }

    fun isValidIfsc(ifsc: String): Boolean {
        return IFSC_REGEX.matches(ifsc.trim().uppercase(Locale.US))
    }

    fun isValidUpiVpa(upiId: String): Boolean {
        return UPI_VPA_REGEX.matches(upiId.trim())
    }

    fun isValidMobileNumber(phone: String): Boolean {
        return SecurityCrypto.isValidIndianOrE164Phone(phone)
    }

    fun conflictsWithOwnerSettlement(upiId: String): Boolean {
        return upiId.trim().equals(OWNER_SETTLEMENT_UPI, ignoreCase = true)
    }

    fun maskAccountNumber(accountNumber: String): String {
        val digits = accountNumber.filter { it.isDigit() }
        if (digits.length <= 4) return "XXXX"
        val last4 = digits.takeLast(4)
        return "XXXX-XXXX-$last4"
    }

    fun maskUpiId(upiId: String): String {
        val trimmed = upiId.trim()
        val atIdx = trimmed.indexOf('@')
        if (atIdx <= 2) return "***${if (atIdx >= 0) trimmed.substring(atIdx) else ""}"
        val prefix = trimmed.take(2)
        val handle = trimmed.substring(atIdx)
        return "$prefix***$handle"
    }

    fun maskMobileNumber(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        if (digits.length < 4) return "XXXXXX"
        val last4 = digits.takeLast(4)
        val prefix = if (phone.trim().startsWith("+91")) "+91-" else ""
        return "${prefix}XXXXXX$last4"
    }

    fun encryptSensitiveField(plaintext: String): String {
        return try {
            val secretKey = getOrCreateAesKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + cipherBytes.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
            "KS_GCM:" + Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (_: Exception) {
            // Fallback for headless JVM tests without AndroidKeyStore: store SHA-256 non-reversible token, NEVER plaintext
            val salt = SecurityCrypto.generateSaltBase64()
            "SHA256_TOKEN:" + SecurityCrypto.hashOtp(plaintext, salt)
        }
    }

    fun decryptSensitiveField(stored: String): String? {
        if (!stored.startsWith("KS_GCM:")) return null
        return try {
            val combined = Base64.decode(stored.removePrefix("KS_GCM:"), Base64.NO_WRAP)
            if (combined.size < 14) return null
            val ivLen = combined[0].toInt() and 0xFF
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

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
}
