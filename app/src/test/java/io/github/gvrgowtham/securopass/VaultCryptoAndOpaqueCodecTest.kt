package io.github.gvrgowtham.securopass

import io.github.gvrgowtham.securopass.data.model.VaultBackupRecord
import io.github.gvrgowtham.securopass.data.model.VaultBackupSnapshot
import io.github.gvrgowtham.securopass.security.OpaqueVaultCodec
import io.github.gvrgowtham.securopass.security.VaultCrypto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.security.GeneralSecurityException

class VaultCryptoAndOpaqueCodecTest {

    @Test
    fun encryptDecryptRoundTrip_succeedsWithAad() {
        val dek = VaultCrypto.generateDek()
        val plaintext = "s3cr3t-p@ssword-123".toByteArray(Charsets.UTF_8)
        val aad = "entry-uuid-42".toByteArray(Charsets.UTF_8)

        val encrypted = VaultCrypto.encrypt(plaintext, dek, aad)
        val decrypted = VaultCrypto.decrypt(encrypted, dek, aad)

        assertArrayEquals(plaintext, decrypted)
        assertFalse(encrypted.toString(Charsets.UTF_8).contains("s3cr3t"))
    }

    @Test
    fun decrypt_failsWhenCiphertextTamperedOrWrongKey() {
        val dek = VaultCrypto.generateDek()
        val wrongDek = VaultCrypto.generateDek()
        val encrypted = VaultCrypto.encrypt("hello".toByteArray(), dek)

        try {
            VaultCrypto.decrypt(encrypted, wrongDek)
            fail("Expected GeneralSecurityException with wrong DEK")
        } catch (_: GeneralSecurityException) {
            // expected
        }

        val tampered = encrypted.copyOf()
        tampered[tampered.lastIndex] = (tampered.last().toInt() xor 0xFF).toByte()
        try {
            VaultCrypto.decrypt(tampered, dek)
            fail("Expected GeneralSecurityException with tampered ciphertext")
        } catch (_: GeneralSecurityException) {
            // expected
        }
    }

    @Test
    fun opaqueVaultCodec_producesUnreadablePaddedBinaryBlobAndRoundTrips() {
        val dek = VaultCrypto.generateDek()
        val snapshot = VaultBackupSnapshot(
            schemaVersion = 1,
            exportedAtEpochMs = 1_700_000_000_000L,
            records = listOf(
                VaultBackupRecord(
                    id = "rec-1",
                    title = "MySecretBank",
                    category = "BANKING",
                    websiteDomain = "secretbank.example.com",
                    appPackageName = "com.example.secretbank",
                    encryptedPayloadBase64 = "ZmFrZQ==",
                    isFavorite = true,
                    createdAtEpochMs = 1_700_000_000_000L,
                    updatedAtEpochMs = 1_700_000_000_000L
                )
            )
        )

        val blob = OpaqueVaultCodec.encodeToOpaqueBlob(snapshot, dek)
        val rawAsString = blob.toString(Charsets.ISO_8859_1)

        // Opaque blob must leak zero titles, domains, or JSON structure
        assertFalse(rawAsString.contains("MySecretBank"))
        assertFalse(rawAsString.contains("secretbank.example.com"))
        assertFalse(rawAsString.contains("schemaVersion"))
        // Outer envelope overhead is 1 (version) + 12 (IV) + 16 (GCM tag) = 29 bytes over 4 KiB padded frame
        assertEquals(0, (blob.size - 29) % 4096)
        assertTrue(blob.size >= 4096 + 29)

        val restored = OpaqueVaultCodec.decodeFromOpaqueBlob(blob, dek)
        assertEquals(snapshot, restored)
    }

    @Test
    fun wipe_zeroesBufferAndHandlesNullOrEmpty() {
        val secret = byteArrayOf(1, 2, 3, 42, -1, 127)
        VaultCrypto.wipe(secret)
        assertArrayEquals(ByteArray(secret.size), secret)

        VaultCrypto.wipe(ByteArray(0))
        VaultCrypto.wipe(null)
    }
}
