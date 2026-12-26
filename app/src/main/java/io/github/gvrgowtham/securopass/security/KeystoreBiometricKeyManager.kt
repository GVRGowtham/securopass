package io.github.gvrgowtham.securopass.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Manages the hardware-backed Android Keystore AES-256-GCM wrapping key that seals the
 * random 256-bit vault DEK on device.
 *
 * Security properties:
 * - Key material never leaves the Android Keystore / TEE / StrongBox.
 * - Requires fresh strong biometric authentication (0-second validity window) whenever
 *   unwrapping or wrapping the DEK via [androidx.biometric.BiometricPrompt.CryptoObject].
 * - Provides a non-biometric fallback wrapper ONLY when no biometric hardware is enrolled,
 *   still backed by Android Keystore hardware isolation.
 */
class KeystoreBiometricKeyManager {

    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    fun ensureBiometricKeyExists(): SecretKey {
        val existing = keyStore.getKey(BIOMETRIC_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            BIOMETRIC_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(false)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(
                0,
                KeyProperties.AUTH_BIOMETRIC_STRONG
            )
        } else {
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(-1)
        }

        keyGenerator.init(builder.build())
        return keyGenerator.generateKey()
    }

    fun deleteBiometricKey() {
        if (keyStore.containsAlias(BIOMETRIC_KEY_ALIAS)) {
            keyStore.deleteEntry(BIOMETRIC_KEY_ALIAS)
        }
    }

    /**
     * Prepares a [Cipher] in ENCRYPT_MODE bound to the biometric Keystore key.
     * Pass this inside [androidx.biometric.BiometricPrompt.CryptoObject].
     */
    fun createEncryptCipher(): Cipher {
        return try {
            val key = ensureBiometricKeyExists()
            Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.ENCRYPT_MODE, key)
            }
        } catch (e: KeyPermanentlyInvalidatedException) {
            deleteBiometricKey()
            val key = ensureBiometricKeyExists()
            Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.ENCRYPT_MODE, key)
            }
        }
    }

    /**
     * Prepares a [Cipher] in DECRYPT_MODE bound to the biometric Keystore key and stored IV.
     * Pass this inside [androidx.biometric.BiometricPrompt.CryptoObject].
     */
    fun createDecryptCipher(wrappedBlob: ByteArray): Cipher {
        require(wrappedBlob.size > IV_SIZE_BYTES + 16) { "Wrapped DEK blob is invalid" }
        val iv = wrappedBlob.copyOfRange(0, IV_SIZE_BYTES)
        val key = ensureBiometricKeyExists()
        return Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        }
    }

    /**
     * Encrypts [dek] using an authenticated [Cipher] returned by BiometricPrompt.
     * Output format: [12-byte IV][ciphertext + GCM tag].
     */
    fun wrapDekWithAuthenticatedCipher(dek: ByteArray, authenticatedCipher: Cipher): ByteArray {
        val iv = authenticatedCipher.iv
        require(iv.size == IV_SIZE_BYTES) { "Unexpected GCM IV length: ${iv.size}" }
        val ciphertext = authenticatedCipher.doFinal(dek)
        return ByteArray(iv.size + ciphertext.size).apply {
            System.arraycopy(iv, 0, this, 0, iv.size)
            System.arraycopy(ciphertext, 0, this, iv.size, ciphertext.size)
        }
    }

    /**
     * Decrypts [wrappedBlob] using an authenticated [Cipher] returned by BiometricPrompt.
     */
    fun unwrapDekWithAuthenticatedCipher(
        wrappedBlob: ByteArray,
        authenticatedCipher: Cipher
    ): ByteArray {
        val ciphertext = wrappedBlob.copyOfRange(IV_SIZE_BYTES, wrappedBlob.size)
        return authenticatedCipher.doFinal(ciphertext)
    }

    /**
     * Hardware-backed Keystore wrapper that does not require biometrics (used only on devices
     * without enrolled biometrics, e.g. PIN-only phones or emulators, after device-credential auth).
     */
    fun wrapDekWithDeviceKey(dek: ByteArray): ByteArray {
        val key = ensureDeviceFallbackKeyExists()
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.ENCRYPT_MODE, key)
        }
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(dek)
        return ByteArray(iv.size + ciphertext.size).apply {
            System.arraycopy(iv, 0, this, 0, iv.size)
            System.arraycopy(ciphertext, 0, this, iv.size, ciphertext.size)
        }
    }

    fun unwrapDekWithDeviceKey(wrappedBlob: ByteArray): ByteArray {
        val iv = wrappedBlob.copyOfRange(0, IV_SIZE_BYTES)
        val ciphertext = wrappedBlob.copyOfRange(IV_SIZE_BYTES, wrappedBlob.size)
        val key = ensureDeviceFallbackKeyExists()
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        }
        return cipher.doFinal(ciphertext)
    }

    private fun ensureDeviceFallbackKeyExists(): SecretKey {
        val existing = keyStore.getKey(DEVICE_FALLBACK_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            DEVICE_FALLBACK_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val BIOMETRIC_KEY_ALIAS = "securopass_bio_wrapper_v1"
        private const val DEVICE_FALLBACK_KEY_ALIAS = "securopass_device_wrapper_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE_BYTES = 12
        private const val GCM_TAG_BITS = 128
    }
}
