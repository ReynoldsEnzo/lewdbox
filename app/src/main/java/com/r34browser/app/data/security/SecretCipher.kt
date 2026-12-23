package com.r34browser.app.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecretCipherException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

/**
 * Encrypts sensitive local secrets (API keys) at rest using an Android Keystore
 * hardware-backed AES-256-GCM key.
 *
 * Format: "enc:v1:<ivBase64>:<ciphertextBase64>"
 *
 * Security invariants:
 * - Fail-closed on encryption: never silently downgrades to plaintext if Keystore fails.
 * - Thread-safe key initialization with synchronized double-checked caching.
 * - Backward-compatible read path for legacy plaintext values (no "enc:v1:" prefix).
 */
object SecretCipher {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "lewdbox_secrets_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PREFIX = "enc:v1:"
    private const val TAG_LENGTH_BITS = 128
    private const val MIN_CIPHERTEXT_BYTES = TAG_LENGTH_BITS / 8

    internal interface KeyProvider {
        fun getOrCreateKey(): SecretKey
        fun invalidateCachedKey()
    }

    private object AndroidKeyStoreKeyProvider : KeyProvider {
        private val keyLock = Any()

        @Volatile
        private var cachedKey: SecretKey? = null

        override fun getOrCreateKey(): SecretKey {
            cachedKey?.let { return it }
            return synchronized(keyLock) {
                cachedKey?.let { return@synchronized it }
                val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
                val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
                val key = existing ?: run {
                    val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
                    val spec = KeyGenParameterSpec.Builder(
                        KEY_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build()
                    keyGen.init(spec)
                    keyGen.generateKey()
                }
                cachedKey = key
                key
            }
        }

        override fun invalidateCachedKey() {
            synchronized(keyLock) {
                cachedKey = null
            }
        }
    }

    @Volatile
    internal var keyProvider: KeyProvider = AndroidKeyStoreKeyProvider

    internal fun resetKeyProviderForTests() {
        keyProvider = AndroidKeyStoreKeyProvider
        AndroidKeyStoreKeyProvider.invalidateCachedKey()
    }

    fun isEncrypted(value: String): Boolean = value.trim().startsWith(PREFIX)

    /**
     * Encrypts [plaintext] using AES-256-GCM.
     * Returns "" for blank input. Throws [SecretCipherException] if Keystore encryption fails
     * so secrets are never silently persisted in plaintext.
     */
    fun encrypt(plaintext: String): String {
        val clean = plaintext.trim()
        if (clean.isEmpty()) return ""
        return try {
            val key = keyProvider.getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            if (iv == null || iv.isEmpty()) {
                throw SecretCipherException("Cipher produced an empty IV")
            }
            val encrypted = cipher.doFinal(clean.toByteArray(Charsets.UTF_8))
            val enc = Base64.getEncoder()
            "$PREFIX${enc.encodeToString(iv)}:${enc.encodeToString(encrypted)}"
        } catch (e: SecretCipherException) {
            keyProvider.invalidateCachedKey()
            throw e
        } catch (e: Throwable) {
            keyProvider.invalidateCachedKey()
            throw SecretCipherException("Unable to encrypt secret using Android Keystore", e)
        }
    }

    /**
     * Decrypts a stored secret.
     * Legacy plaintext values without the "enc:v1:" prefix are returned as-is.
     * Malformed, tampered, or undecryptable "enc:v1:" payloads fail closed and return "".
     */
    fun decrypt(stored: String): String {
        val clean = stored.trim()
        if (clean.isEmpty()) return ""
        if (!clean.startsWith(PREFIX)) return clean // Legacy plaintext
        return try {
            val payload = clean.removePrefix(PREFIX)
            val sep = payload.indexOf(':')
            if (sep <= 0 || sep >= payload.lastIndex) return ""
            val dec = Base64.getDecoder()
            val iv = dec.decode(payload.substring(0, sep))
            val ciphertext = dec.decode(payload.substring(sep + 1))
            if (iv.isEmpty() || ciphertext.size < MIN_CIPHERTEXT_BYTES) return ""
            val key = keyProvider.getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (_: Throwable) {
            keyProvider.invalidateCachedKey()
            ""
        }
    }
}
