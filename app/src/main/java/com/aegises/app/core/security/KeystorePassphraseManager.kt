package com.aegises.app.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Generates and protects a 32-byte random SQLCipher database passphrase using an AES-256-GCM
 * hardware-backed key stored in the Android Keystore.
 *
 * The raw passphrase never hits plaintext storage and is zeroed after Room initialization.
 */
class KeystorePassphraseManager(private val context: Context) {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "aegises_room_master_key_v1"
        private const val PREFS_NAME = "aegises_keystore_wrap"
        private const val KEY_WRAPPED_CIPHERTEXT = "wrapped_db_key_ct"
        private const val KEY_WRAPPED_IV = "wrapped_db_key_iv"
        private const val PASSPHRASE_BYTES = 32
        private const val GCM_TAG_BITS = 128
    }

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    @Synchronized
    fun getOrCreateDatabasePassphrase(): ByteArray {
        val existingCt = prefs.getString(KEY_WRAPPED_CIPHERTEXT, null)
        val existingIv = prefs.getString(KEY_WRAPPED_IV, null)
        if (existingCt != null && existingIv != null) {
            return unwrap(
                Base64.decode(existingCt, Base64.NO_WRAP),
                Base64.decode(existingIv, Base64.NO_WRAP),
            )
        }

        val rawPassphrase = ByteArray(PASSPHRASE_BYTES)
        SecureRandom().nextBytes(rawPassphrase)
        val (ct, iv) = wrap(rawPassphrase)
        prefs.edit()
            .putString(KEY_WRAPPED_CIPHERTEXT, Base64.encodeToString(ct, Base64.NO_WRAP))
            .putString(KEY_WRAPPED_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
            .apply()
        return rawPassphrase
    }

    @Synchronized
    fun wipeKeyMaterial() {
        prefs.edit().clear().apply()
        try {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            if (ks.containsAlias(KEY_ALIAS)) {
                ks.deleteEntry(KEY_ALIAS)
            }
        } catch (_: Exception) {
            // Keystore cleanup best-effort
        }
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun wrap(plaintext: ByteArray): Pair<ByteArray, ByteArray> {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeystoreKey())
        val ct = cipher.doFinal(plaintext)
        return ct to cipher.iv
    }

    private fun unwrap(ciphertext: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeystoreKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }
}
