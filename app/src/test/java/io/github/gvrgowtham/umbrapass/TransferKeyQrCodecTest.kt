package io.github.gvrgowtham.umbrapass

import io.github.gvrgowtham.umbrapass.security.TransferKeyQrCodec
import io.github.gvrgowtham.umbrapass.security.VaultCrypto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferKeyQrCodecTest {

    @Test
    fun encodeAndDecode_roundTripsValidDek() {
        val dek = VaultCrypto.generateDek()
        val uri = TransferKeyQrCodec.encode(dek)

        assertTrue(uri.startsWith("umbrapass://key/v1/"))
        val decoded = TransferKeyQrCodec.decode(uri).getOrThrow()
        assertArrayEquals(dek, decoded)
    }

    @Test
    fun decode_rejectsCorruptedChecksumOrPrefix() {
        val dek = VaultCrypto.generateDek()
        val uri = TransferKeyQrCodec.encode(dek)
        val badChecksum = uri.dropLast(1) + if (uri.last() == 'a') 'b' else 'a'

        assertTrue(TransferKeyQrCodec.decode(badChecksum).isFailure)
        assertTrue(TransferKeyQrCodec.decode("https://example.com/not-a-key").isFailure)
    }
}
