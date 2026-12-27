package io.github.gvrgowtham.securopass.data.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

data class DriveBackupFileMetadata(
    val id: String,
    val name: String,
    val modifiedTime: String? = null,
    val sizeBytes: Long? = null
)

@Serializable
private data class DriveFileListResponse(
    val files: List<DriveFileItem> = emptyList()
)

@Serializable
private data class DriveFileItem(
    val id: String,
    val name: String = "",
    val modifiedTime: String? = null,
    val size: String? = null
)

/**
 * Minimal, dependency-light Google Drive REST API v3 client operating exclusively inside
 * the hidden `appDataFolder` space. Uploads and downloads strictly opaque binary blobs
 * (`application/octet-stream`).
 */
class DriveAppDataClient(
    private val baseApiUrl: String = "https://www.googleapis.com",
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun findVaultFile(accessToken: String): DriveBackupFileMetadata? =
        withContext(Dispatchers.IO) {
            val url = "$baseApiUrl/drive/v3/files" +
                "?spaces=appDataFolder" +
                "&q=name%3D'$VAULT_BLOB_NAME'+and+trashed%3Dfalse" +
                "&fields=files(id,name,modifiedTime,size)" +
                "&pageSize=1"

            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Drive list failed (HTTP ${response.code})")
                }
                val body = response.body?.string().orEmpty()
                val parsed = json.decodeFromString<DriveFileListResponse>(body)
                val first = parsed.files.firstOrNull() ?: return@withContext null
                DriveBackupFileMetadata(
                    id = first.id,
                    name = first.name,
                    modifiedTime = first.modifiedTime,
                    sizeBytes = first.size?.toLongOrNull()
                )
            }
        }

    suspend fun uploadOpaqueBlob(
        accessToken: String,
        opaqueBytes: ByteArray
    ): DriveBackupFileMetadata = withContext(Dispatchers.IO) {
        val existing = findVaultFile(accessToken)
        if (existing != null) {
            updateExistingBlob(accessToken, existing.id, opaqueBytes)
        } else {
            createNewBlob(accessToken, opaqueBytes)
        }
    }

    suspend fun downloadOpaqueBlob(accessToken: String): ByteArray? =
        withContext(Dispatchers.IO) {
            val existing = findVaultFile(accessToken) ?: return@withContext null
            val url = "$baseApiUrl/drive/v3/files/${existing.id}?alt=media"
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Drive download failed (HTTP ${response.code})")
                }
                response.body?.bytes()
                    ?: throw IOException("Empty response body from Drive download")
            }
        }

    /**
     * Permanently deletes the encrypted vault blob from the user's hidden Google Drive
     * `appDataFolder`. Returns true if a remote file was deleted, false if none existed.
     */
    suspend fun deleteVaultFile(accessToken: String): Boolean =
        withContext(Dispatchers.IO) {
            val existing = findVaultFile(accessToken) ?: return@withContext false
            val request = Request.Builder()
                .url("$baseApiUrl/drive/v3/files/${existing.id}")
                .header("Authorization", "Bearer $accessToken")
                .delete()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful || response.code == 404) {
                    true
                } else {
                    throw IOException("Drive delete failed (HTTP ${response.code})")
                }
            }
        }

    private fun createNewBlob(
        accessToken: String,
        opaqueBytes: ByteArray
    ): DriveBackupFileMetadata {
        val metadataJson = """{"name":"$VAULT_BLOB_NAME","parents":["appDataFolder"]}"""
        val multipartBody = MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(metadataJson.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .addPart(opaqueBytes.toRequestBody("application/octet-stream".toMediaType()))
            .build()

        val request = Request.Builder()
            .url("$baseApiUrl/upload/drive/v3/files?uploadType=multipart&fields=id,name,modifiedTime,size")
            .header("Authorization", "Bearer $accessToken")
            .post(multipartBody)
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Drive create failed (HTTP ${response.code})")
            }
            val parsed = json.decodeFromString<DriveFileItem>(response.body?.string().orEmpty())
            return DriveBackupFileMetadata(
                id = parsed.id,
                name = parsed.name,
                modifiedTime = parsed.modifiedTime,
                sizeBytes = parsed.size?.toLongOrNull()
            )
        }
    }

    private fun updateExistingBlob(
        accessToken: String,
        fileId: String,
        opaqueBytes: ByteArray
    ): DriveBackupFileMetadata {
        val request = Request.Builder()
            .url("$baseApiUrl/upload/drive/v3/files/$fileId?uploadType=media&fields=id,name,modifiedTime,size")
            .header("Authorization", "Bearer $accessToken")
            .patch(opaqueBytes.toRequestBody("application/octet-stream".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Drive update failed (HTTP ${response.code})")
            }
            val parsed = json.decodeFromString<DriveFileItem>(response.body?.string().orEmpty())
            return DriveBackupFileMetadata(
                id = parsed.id,
                name = parsed.name,
                modifiedTime = parsed.modifiedTime,
                sizeBytes = parsed.size?.toLongOrNull()
            )
        }
    }

    companion object {
        const val VAULT_BLOB_NAME = "securopass_vault.bin"
    }
}
