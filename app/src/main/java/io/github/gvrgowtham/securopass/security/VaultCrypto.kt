package io.github.gvrgowtham.securopass.security

import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure AES-256-GCM cryptographic primitives used for both per-entry payload encryption
 * and whole-vault opaque Google Drive backup blobs.
 *
 * Wire format:
 *   [1 byte version (0x01)][12 byte random IV][ciphertext + 16 byte GCM auth tag]
 */
object VaultCrypto {
    const val KEY_SIZE_BYTES = 32
    private const val IV_SIZE_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val FORMAT_VERSION: Byte = 0x01
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private val secureRandom = SecureRandom()

    fun generateDek(): ByteArray = ByteArray(KEY_SIZE_BYTES).also { secureRandom.nextBytes(it) }

    fun encrypt(
        plaintext: ByteArray,
        dek: ByteArray,
        associatedData: ByteArray? = null
    ): ByteArray {
        require(dek.size == KEY_SIZE_BYTES) { "DEK must be exactly $KEY_SIZE_BYTES bytes" }
        val iv = ByteArray(IV_SIZE_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val keySpec = SecretKeySpec(dek, "AES")
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
        if (associatedData != null && associatedData.isNotEmpty()) {
            cipher.updateAAD(associatedData)
        }
        val ciphertext = cipher.doFinal(plaintext)

        val output = ByteArray(1 + IV_SIZE_BYTES + ciphertext.size)
        output[0] = FORMAT_VERSION
        System.arraycopy(iv, 0, output, 1, IV_SIZE_BYTES)
        System.arraycopy(ciphertext, 0, output, 1 + IV_SIZE_BYTES, ciphertext.size)
        return output
    }

    fun decrypt(
        blob: ByteArray,
        dek: ByteArray,
        associatedData: ByteArray? = null
    ): ByteArray {
        require(dek.size == KEY_SIZE_BYTES) { "DEK must be exactly $KEY_SIZE_BYTES bytes" }
        val minSize = 1 + IV_SIZE_BYTES + (GCM_TAG_BITS / 8)
        if (blob.size < minSize) {
            throw GeneralSecurityException("Encrypted blob is truncated or corrupt")
        }
        val version = blob[0]
        if (version != FORMAT_VERSION) {
            throw GeneralSecurityException("Unsupported encrypted blob version: $version")
        }
        val iv = blob.copyOfRange(1, 1 + IV_SIZE_BYTES)
        val ciphertext = blob.copyOfRange(1 + IV_SIZE_BYTES, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val keySpec = SecretKeySpec(dek, "AES")
        cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
        if (associatedData != null && associatedData.isNotEmpty()) {
            cipher.updateAAD(associatedData)
        }
        return cipher.doFinal(ciphertext)
    }

    fun wipe(bytes: ByteArray?) {
        if (bytes != null) {
            Arrays.fill(bytes, 0.toByte())
        }
    }
}
