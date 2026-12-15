package com.ideanotes.pro.cloud

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.InvalidAlgorithmParameterException
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface ApiKeyCipher {
    fun encrypt(plainText: String): String
    fun decrypt(storedValue: String): String?
    fun isEncrypted(storedValue: String): Boolean
}

class AesGcmApiKeyCipher(
    private val secretKeyProvider: () -> SecretKey
) : ApiKeyCipher {

    companion object {
        const val PREFIX = "enc:v1:"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_LENGTH_BYTES = 12
        private const val AUTH_TAG_LENGTH_BITS = 128
    }

    private val secureRandom = SecureRandom()

    override fun isEncrypted(storedValue: String): Boolean {
        return storedValue.startsWith(PREFIX)
    }

    override fun encrypt(plainText: String): String {
        val secretKey = secretKeyProvider()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val effectiveIv = try {
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(AUTH_TAG_LENGTH_BITS, iv))
            iv
        } catch (_: InvalidAlgorithmParameterException) {
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            cipher.iv
        }
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(effectiveIv.size + cipherBytes.size)
        System.arraycopy(effectiveIv, 0, combined, 0, effectiveIv.size)
        System.arraycopy(cipherBytes, 0, combined, effectiveIv.size, cipherBytes.size)
        return PREFIX + Base64.getEncoder().encodeToString(combined)
    }

    override fun decrypt(storedValue: String): String? {
        if (!isEncrypted(storedValue)) {
            return storedValue
        }
        return try {
            val encoded = storedValue.removePrefix(PREFIX)
            val combined = Base64.getDecoder().decode(encoded)
            if (combined.size <= IV_LENGTH_BYTES) {
                return null
            }
            val iv = combined.copyOfRange(0, IV_LENGTH_BYTES)
            val cipherBytes = combined.copyOfRange(IV_LENGTH_BYTES, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                secretKeyProvider(),
                GCMParameterSpec(AUTH_TAG_LENGTH_BITS, iv)
            )
            val plainBytes = cipher.doFinal(cipherBytes)
            String(plainBytes, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }
}

class AndroidKeystoreApiKeyCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : ApiKeyCipher {

    companion object {
        const val DEFAULT_KEY_ALIAS = "ideanotes_pro_api_key_v1"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_SIZE_BITS = 256
    }

    @Volatile
    private var cachedKey: SecretKey? = null

    private val delegate = AesGcmApiKeyCipher(::getOrCreateSecretKey)

    override fun isEncrypted(storedValue: String): Boolean {
        return delegate.isEncrypted(storedValue)
    }

    override fun encrypt(plainText: String): String {
        return try {
            delegate.encrypt(plainText)
        } catch (_: Throwable) {
            plainText
        }
    }

    override fun decrypt(storedValue: String): String? {
        if (!isEncrypted(storedValue)) {
            return storedValue
        }
        return try {
            delegate.decrypt(storedValue)
        } catch (_: Throwable) {
            null
        }
    }

    @Synchronized
    private fun getOrCreateSecretKey(): SecretKey {
        cachedKey?.let { return it }
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingKey = (keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existingKey != null) {
            cachedKey = existingKey
            return existingKey
        }
        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .setRandomizedEncryptionRequired(false)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey().also { cachedKey = it }
    }
}
