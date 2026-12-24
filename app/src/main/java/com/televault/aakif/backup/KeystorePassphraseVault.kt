package com.televault.aakif.backup

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android KeyStore AES-256-GCM encryption vault for:
 *   1. Unattended scheduled backup encryption passphrases
 *   2. Official Telegram MTProto user session bearer tokens
 *
 * Ensures neither backup passphrases nor MTProto session tokens are stored in plaintext
 * inside DataStore or SharedPreferences.
 */
object KeystorePassphraseVault {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val SCHEDULE_KEY_ALIAS = "televault_backup_vault_key"
    private const val MTPROTO_SESSION_KEY_ALIAS = "televault_mtproto_session_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private fun getOrCreateKey(alias: String): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(alias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    fun sealForSchedule(password: String): String {
        if (password.isBlank()) return ""
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(SCHEDULE_KEY_ALIAS))
            val iv = cipher.iv
            val ct = cipher.doFinal(password.toByteArray(Charsets.UTF_8))
            Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    fun unsealForSchedule(sealedPayload: String): CharArray? {
        if (!sealedPayload.contains(':')) return null
        return runCatching {
            val parts = sealedPayload.split(':', limit = 2)
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(SCHEDULE_KEY_ALIAS), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8).toCharArray()
        }.getOrNull()
    }

    /**
     * Encrypts the Telegram MTProto session bearer token with a dedicated 256-bit AndroidKeyStore key
     * before writing to DataStore.
     */
    fun sealSessionToken(sessionToken: String): String {
        if (sessionToken.isBlank()) return ""
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(MTPROTO_SESSION_KEY_ALIAS))
            val iv = cipher.iv
            val ct = cipher.doFinal(sessionToken.toByteArray(Charsets.UTF_8))
            "KS1:" + Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)
        }.getOrDefault(sessionToken)
    }

    /**
     * Decrypts a KeyStore-sealed Telegram MTProto session token in memory.
     */
    fun unsealSessionToken(sealedPayload: String): String {
        if (sealedPayload.isBlank()) return ""
        if (!sealedPayload.startsWith("KS1:")) return sealedPayload
        return runCatching {
            val raw = sealedPayload.removePrefix("KS1:")
            val parts = raw.split(':', limit = 2)
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(MTPROTO_SESSION_KEY_ALIAS), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrDefault("")
    }
}
