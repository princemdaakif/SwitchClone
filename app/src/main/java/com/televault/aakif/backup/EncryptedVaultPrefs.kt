package com.televault.aakif.backup

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed AndroidKeyStore-sealed SharedPreferences for small, persistent,
 * cross-logout credentials and flags:
 *   - `onboarding_completed`: ensures the intro walkthrough shows ONLY on the very first launch.
 *   - `vault_key_<telegramUserId>`: binds an account's AES-256 backup/vault key to their
 *     authenticated Telegram user ID so returning or re-logging into the SAME account never
 *     prompts for the Vault Password a second time.
 *
 * Kept separate from DataStore (`televault_prefs`) so signing out or resetting UI preferences
 * does NOT wipe the per-account vault key or replay the first-launch intro tour.
 */
object EncryptedVaultPrefs {

    private const val PREFS_NAME = "televault_encrypted_vault"
    private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
    private const val KEY_PREFIX_VAULT_KEY = "vault_key_"
    private const val KEY_PREFIX_RECOVERY_TYPE = "vault_type_"
    private const val KEY_LAST_TELEGRAM_USER_ID = "last_telegram_user_id"

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val VAULT_PREFS_KEY_ALIAS = "televault_account_vault_prefs_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(VAULT_PREFS_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(
                VAULT_PREFS_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    internal fun sanitizeAccountKeySuffix(telegramUserId: String): String {
        val trimmed = telegramUserId.trim()
        if (trimmed.isEmpty()) return ""
        return trimmed.replace(Regex("[^a-zA-Z0-9_-]"), "_")
    }

    internal fun vaultPrefKeyFor(telegramUserId: String): String =
        "$KEY_PREFIX_VAULT_KEY${sanitizeAccountKeySuffix(telegramUserId)}"

    fun deriveDeterministicAccountId(rawIdentifier: String): String {
        val normalized = rawIdentifier.trim().lowercase()
        if (normalized.isEmpty()) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        return "tg_" + digest.take(12).joinToString("") { "%02x".format(it) }
    }

    private fun sealBytes(plainBytes: ByteArray): String {
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val ct = cipher.doFinal(plainBytes)
            "KV1:" + Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    private fun unsealBytes(payload: String): ByteArray? {
        if (!payload.startsWith("KV1:")) return null
        val raw = payload.removePrefix("KV1:")
        val parts = raw.split(':', limit = 2)
        if (parts.size != 2) return null
        return runCatching {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            cipher.doFinal(ct)
        }.getOrNull()
    }

    fun isOnboardingCompleted(context: Context): Boolean {
        return prefs(context).getBoolean(KEY_ONBOARDING_COMPLETED, false)
    }

    fun setOnboardingCompleted(context: Context, completed: Boolean) {
        prefs(context).edit().putBoolean(KEY_ONBOARDING_COMPLETED, completed).apply()
    }

    fun saveLastTelegramUserId(context: Context, telegramUserId: String) {
        val sanitized = sanitizeAccountKeySuffix(telegramUserId)
        if (sanitized.isBlank()) return
        prefs(context).edit().putString(KEY_LAST_TELEGRAM_USER_ID, sanitized).apply()
    }

    fun getLastTelegramUserId(context: Context): String {
        return prefs(context).getString(KEY_LAST_TELEGRAM_USER_ID, "").orEmpty()
    }

    fun saveVaultKeyForAccount(
        context: Context,
        telegramUserId: String,
        passwordChars: CharArray,
        recoveryType: String = "PASSWORD"
    ): Boolean {
        val sanitizedId = sanitizeAccountKeySuffix(telegramUserId)
        if (sanitizedId.isBlank() || passwordChars.isEmpty()) return false
        val plainBytes = String(passwordChars).toByteArray(Charsets.UTF_8)
        val sealed = sealBytes(plainBytes)
        plainBytes.fill(0)
        if (sealed.isBlank()) return false
        prefs(context).edit()
            .putString("$KEY_PREFIX_VAULT_KEY$sanitizedId", sealed)
            .putString("$KEY_PREFIX_RECOVERY_TYPE$sanitizedId", recoveryType)
            .putString(KEY_LAST_TELEGRAM_USER_ID, sanitizedId)
            .apply()
        return true
    }

    fun hasVaultKeyForAccount(context: Context, telegramUserId: String): Boolean {
        val sanitizedId = sanitizeAccountKeySuffix(telegramUserId)
        if (sanitizedId.isBlank()) return false
        return !prefs(context).getString("$KEY_PREFIX_VAULT_KEY$sanitizedId", null).isNullOrBlank()
    }

    fun loadVaultKeyForAccount(context: Context, telegramUserId: String): CharArray? {
        val sanitizedId = sanitizeAccountKeySuffix(telegramUserId)
        if (sanitizedId.isBlank()) return null
        val sealed = prefs(context).getString("$KEY_PREFIX_VAULT_KEY$sanitizedId", null) ?: return null
        val plainBytes = unsealBytes(sealed) ?: return null
        val chars = String(plainBytes, Charsets.UTF_8).toCharArray()
        plainBytes.fill(0)
        return chars.takeIf { it.isNotEmpty() }
    }

    fun getRecoveryTypeForAccount(context: Context, telegramUserId: String): String {
        val sanitizedId = sanitizeAccountKeySuffix(telegramUserId)
        if (sanitizedId.isBlank()) return "PASSWORD"
        return prefs(context).getString("$KEY_PREFIX_RECOVERY_TYPE$sanitizedId", "PASSWORD") ?: "PASSWORD"
    }
}
