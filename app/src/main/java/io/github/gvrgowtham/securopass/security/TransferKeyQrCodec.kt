package io.github.gvrgowtham.securopass.security

import java.security.MessageDigest
import java.util.Base64

/**
 * Guardrail #2: Encodes and decodes the 256-bit DEK for optional QR-based manual device transfer.
 *
 * Format: securopass://key/v1/<base64url-no-pad>#<8-hex-sha256-checksum>
 * Checksum catches typos/corrupted scans before attempting vault decryption.
 */
object TransferKeyQrCodec {
    private const val PREFIX = "securopass://key/v1/"
    private const val CHECKSUM_HEX_LEN = 8

    fun encode(dek: ByteArray): String {
        require(dek.size == VaultCrypto.KEY_SIZE_BYTES) {
            "DEK must be ${VaultCrypto.KEY_SIZE_BYTES} bytes"
        }
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(dek)
        val checksum = checksumHex(dek)
        return "$PREFIX$encoded#$checksum"
    }

    fun decode(payload: String): Result<ByteArray> = runCatching {
        val trimmed = payload.trim()
        require(trimmed.startsWith(PREFIX)) { "Unrecognized SecuroPass transfer key format" }
        val body = trimmed.removePrefix(PREFIX)
        val parts = body.split('#')
        require(parts.size == 2) { "Missing integrity checksum in transfer key" }
        val (encodedKey, providedChecksum) = parts
        val dek = Base64.getUrlDecoder().decode(encodedKey)
        require(dek.size == VaultCrypto.KEY_SIZE_BYTES) { "Invalid key length" }
        val expectedChecksum = checksumHex(dek)
        require(MessageDigest.isEqual(
            providedChecksum.lowercase().toByteArray(Charsets.UTF_8),
            expectedChecksum.toByteArray(Charsets.UTF_8)
        )) { "Transfer key checksum mismatch" }
        dek
    }

    fun fingerprintHex(dek: ByteArray): String = checksumHex(dek).uppercase()

    private fun checksumHex(dek: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(dek)
        return digest.take(CHECKSUM_HEX_LEN / 2).joinToString("") { "%02x".format(it) }
    }
}
