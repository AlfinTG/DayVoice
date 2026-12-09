package com.dayvoice.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Key handling with the Android Keystore.
 *
 * Two things are protected here:
 * 1. The database passphrase. It is random, generated once, and wrapped with a
 *    non-exportable Keystore key before it is written to disk.
 * 2. The optional AI API key, which is stored encrypted in DataStore.
 *
 * The Keystore key never leaves the device. If the key is invalidated (for
 * example after a device reset), the encrypted data cannot be read again.
 */
class KeystoreCrypto(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * The random database passphrase, always the same bytes for one install.
     *
     * It is stored as Base64 text wrapped by the Keystore key. The text is
     * decoded on every launch so the passphrase is identical each time. A
     * mismatch here makes the encrypted database impossible to open.
     */
    @Synchronized
    fun databasePassphrase(): ByteArray {
        val stored = prefs.getString(KEY_DB_PASSPHRASE, null)
        if (stored != null) {
            val decoded = decrypt(stored)
            if (!decoded.isNullOrBlank()) {
                val bytes = runCatching { Base64.decode(decoded, Base64.NO_WRAP) }.getOrNull()
                if (bytes != null && bytes.isNotEmpty()) return bytes
            }
        }
        val fresh = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
        val raw = Base64.encodeToString(fresh, Base64.NO_WRAP)
        val wrapped = encrypt(raw)
        prefs.edit().putString(KEY_DB_PASSPHRASE, wrapped).commit()
        return fresh
    }

    fun encrypt(plain: String): String {
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (t: Throwable) {
            Log.e(TAG, "encrypt failed", t)
            throw IllegalStateException("Secure storage is not available on this device.", t)
        }
    }

    fun decrypt(encoded: String): String? {
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= IV_SIZE) return null
            val iv = combined.copyOfRange(0, IV_SIZE)
            val body = combined.copyOfRange(IV_SIZE, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(body), Charsets.UTF_8)
        } catch (t: Throwable) {
            Log.w(TAG, "decrypt failed: ${t.javaClass.simpleName}")
            null
        }
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val TAG = "KeystoreCrypto"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "dayvoice_master_key"
        const val PREFS_NAME = "dayvoice_secure"
        const val KEY_DB_PASSPHRASE = "db_passphrase_wrapped"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
        const val TAG_BITS = 128
    }
}
