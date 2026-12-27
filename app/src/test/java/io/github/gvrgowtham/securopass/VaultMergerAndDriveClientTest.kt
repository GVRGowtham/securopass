package io.github.gvrgowtham.securopass

import io.github.gvrgowtham.securopass.data.local.VaultEntryEntity
import io.github.gvrgowtham.securopass.data.model.VaultBackupRecord
import io.github.gvrgowtham.securopass.data.sync.DriveAppDataClient
import io.github.gvrgowtham.securopass.data.sync.VaultMerger
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.util.Base64

class VaultMergerAndDriveClientTest {

    @Test
    fun merge_keepsNewestRecordAndPreservesOfflineAdditionsAndTombstones() {
        val local = listOf(
            VaultEntryEntity(
                id = "shared",
                title = "Newer Local Title",
                category = "LOGIN",
                websiteDomain = "example.com",
                appPackageName = "",
                encryptedPayload = byteArrayOf(1, 2, 3),
                isFavorite = true,
                createdAtEpochMs = 100L,
                updatedAtEpochMs = 500L
            ),
            VaultEntryEntity(
                id = "offline-only",
                title = "Added Offline",
                category = "WORK",
                websiteDomain = "corp.local",
                appPackageName = "",
                encryptedPayload = byteArrayOf(9, 9),
                isFavorite = false,
                createdAtEpochMs = 300L,
                updatedAtEpochMs = 300L
            )
        )

        val remote = listOf(
            VaultBackupRecord(
                id = "shared",
                title = "Stale Remote Title",
                category = "LOGIN",
                websiteDomain = "example.com",
                appPackageName = "",
                encryptedPayloadBase64 = Base64.getEncoder().encodeToString(byteArrayOf(7, 7)),
                isFavorite = false,
                createdAtEpochMs = 100L,
                updatedAtEpochMs = 200L
            ),
            VaultBackupRecord(
                id = "remote-deleted",
                title = "Old Account",
                category = "OTHER",
                websiteDomain = "",
                appPackageName = "",
                encryptedPayloadBase64 = Base64.getEncoder().encodeToString(byteArrayOf(4)),
                isFavorite = false,
                createdAtEpochMs = 100L,
                updatedAtEpochMs = 600L,
                deletedAtEpochMs = 600L
            )
        )

        val merged = VaultMerger.merge(local, remote).associateBy { it.id }
        assertEquals(3, merged.size)
        assertEquals("Newer Local Title", merged["shared"]?.title)
        assertNotNull(merged["offline-only"])
        assertEquals(600L, merged["remote-deleted"]?.deletedAtEpochMs)
    }

    @Test
    fun driveClient_createsAndDownloadsOpaqueBlobInAppDataFolder() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val client = DriveAppDataClient(baseApiUrl = server.url("").toString().trimEnd('/'))
            val opaquePayload = byteArrayOf(0x01, 0x0A, 0x55, 0x7F, 0x42)

            // 1. findVaultFile returns empty list -> createNewBlob multipart upload
            server.enqueue(MockResponse().setBody("""{"files":[]}"""))
            server.enqueue(
                MockResponse().setBody("""{"id":"file-123","name":"securopass_vault.bin","size":"5"}""")
            )
            val created = client.uploadOpaqueBlob("fake-token", opaquePayload)
            assertEquals("file-123", created.id)

            val listReq = server.takeRequest()
            assertEquals("Bearer fake-token", listReq.getHeader("Authorization"))
            assertEquals(true, listReq.path?.contains("spaces=appDataFolder"))

            val uploadReq = server.takeRequest()
            assertEquals("POST", uploadReq.method)
            assertEquals(true, uploadReq.path?.contains("uploadType=multipart"))

            // 2. downloadOpaqueBlob finds file-123 and fetches raw bytes
            server.enqueue(
                MockResponse().setBody("""{"files":[{"id":"file-123","name":"securopass_vault.bin"}]}""")
            )
            server.enqueue(
                MockResponse().setBody(okio.Buffer().write(opaquePayload))
            )
            val downloaded = client.downloadOpaqueBlob("fake-token")
            assertArrayEquals(opaquePayload, downloaded)

            // 3. deleteVaultFile deletes existing file-123
            server.enqueue(
                MockResponse().setBody("""{"files":[{"id":"file-123","name":"securopass_vault.bin"}]}""")
            )
            server.enqueue(MockResponse().setResponseCode(204))
            assertEquals(true, client.deleteVaultFile("fake-token"))

            // Drain download list + download media + delete list requests, then verify DELETE request
            server.takeRequest()
            server.takeRequest()
            server.takeRequest()
            val deleteReq = server.takeRequest()
            assertEquals("DELETE", deleteReq.method)
            assertEquals("/drive/v3/files/file-123", deleteReq.path)

            // 4. deleteVaultFile returns false when no remote file exists
            server.enqueue(MockResponse().setBody("""{"files":[]}"""))
            assertEquals(false, client.deleteVaultFile("fake-token"))
        } finally {
            server.shutdown()
        }
    }
}
