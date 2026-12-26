package io.github.gvrgowtham.securopass.security

import io.github.gvrgowtham.securopass.data.model.VaultBackupSnapshot
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom

/**
 * Encodes an entire [VaultBackupSnapshot] into an unreadable, unformatted, length-padded
 * AES-256-GCM binary blob suitable for Google Drive appDataFolder storage.
 *
 * Inner plaintext frame before encryption:
 *   [4-byte big-endian payload length][UTF-8 JSON snapshot][random padding to 4 KiB multiple]
 *
 * Padding hides exact entry counts and minor edits from anyone observing file metadata size.
 */
object OpaqueVaultCodec {
    private const val BLOCK_SIZE_BYTES = 4096
    private val BLOB_AAD = "securopass:opaque-drive-blob:v1".toByteArray(Charsets.UTF_8)
    private val secureRandom = SecureRandom()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeToOpaqueBlob(snapshot: VaultBackupSnapshot, dek: ByteArray): ByteArray {
        val payloadBytes = json.encodeToString(snapshot).toByteArray(Charsets.UTF_8)
        val rawLength = 4 + payloadBytes.size
        val paddedLength = ((rawLength + BLOCK_SIZE_BYTES - 1) / BLOCK_SIZE_BYTES) * BLOCK_SIZE_BYTES
        val frame = ByteArray(paddedLength)
        try {
            ByteBuffer.wrap(frame, 0, 4).putInt(payloadBytes.size)
            System.arraycopy(payloadBytes, 0, frame, 4, payloadBytes.size)
            val paddingSize = paddedLength - rawLength
            if (paddingSize > 0) {
                val randomPad = ByteArray(paddingSize)
                secureRandom.nextBytes(randomPad)
                System.arraycopy(randomPad, 0, frame, rawLength, paddingSize)
            }
            return VaultCrypto.encrypt(frame, dek, BLOB_AAD)
        } finally {
            VaultCrypto.wipe(payloadBytes)
            VaultCrypto.wipe(frame)
        }
    }

    fun decodeFromOpaqueBlob(opaqueBlob: ByteArray, dek: ByteArray): VaultBackupSnapshot {
        val frame = VaultCrypto.decrypt(opaqueBlob, dek, BLOB_AAD)
        try {
            if (frame.size < 4) {
                throw GeneralSecurityException("Decrypted vault frame is too small")
            }
            val payloadLength = ByteBuffer.wrap(frame, 0, 4).int
            if (payloadLength < 0 || payloadLength > frame.size - 4) {
                throw GeneralSecurityException("Invalid vault frame length: $payloadLength")
            }
            val payloadBytes = frame.copyOfRange(4, 4 + payloadLength)
            try {
                val jsonText = payloadBytes.toString(Charsets.UTF_8)
                return json.decodeFromString<VaultBackupSnapshot>(jsonText)
            } finally {
                VaultCrypto.wipe(payloadBytes)
            }
        } finally {
            VaultCrypto.wipe(frame)
        }
    }
}
