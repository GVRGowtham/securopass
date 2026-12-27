package io.github.gvrgowtham.securopass.data

import android.content.Context
import io.github.gvrgowtham.securopass.data.local.AppPreferences
import io.github.gvrgowtham.securopass.data.local.DriveSyncState
import io.github.gvrgowtham.securopass.data.local.VaultEntryDao
import io.github.gvrgowtham.securopass.data.local.VaultEntryEntity
import io.github.gvrgowtham.securopass.data.model.LoginIdType
import io.github.gvrgowtham.securopass.data.model.VaultBackupSnapshot
import io.github.gvrgowtham.securopass.data.model.VaultCategory
import io.github.gvrgowtham.securopass.data.model.VaultEntryDecrypted
import io.github.gvrgowtham.securopass.data.model.VaultEntrySummary
import io.github.gvrgowtham.securopass.data.model.VaultSecretPayload
import io.github.gvrgowtham.securopass.data.sync.BlockStoreKeyBackup
import io.github.gvrgowtham.securopass.data.sync.DriveAppDataClient
import io.github.gvrgowtham.securopass.data.sync.VaultBackupStorage
import io.github.gvrgowtham.securopass.data.sync.VaultMerger
import io.github.gvrgowtham.securopass.data.sync.VaultSyncWorker
import io.github.gvrgowtham.securopass.security.OpaqueVaultCodec
import io.github.gvrgowtham.securopass.security.VaultCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Single source of truth for offline-first credential storage and automatic opaque
 * Google Drive `appDataFolder` backup.
 */
class VaultRepository(
    private val context: Context,
    private val dao: VaultEntryDao,
    private val preferences: AppPreferences,
    private val backupStorage: VaultBackupStorage,
    private val driveClient: DriveAppDataClient,
    private val blockStoreKeyBackup: BlockStoreKeyBackup
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun observeSummaries(): Flow<List<VaultEntrySummary>> =
        dao.observeActiveEntries().map { list -> list.map { it.toSummary() } }

    suspend fun getAllSummaries(): List<VaultEntrySummary> = withContext(Dispatchers.IO) {
        dao.getActiveEntries().map { it.toSummary() }
    }

    suspend fun getDecryptedEntry(id: String, dek: ByteArray): VaultEntryDecrypted? =
        withContext(Dispatchers.IO) {
            val entity = dao.getById(id) ?: return@withContext null
            decryptEntity(entity, dek)
        }

    suspend fun saveEntry(
        dek: ByteArray,
        id: String? = null,
        title: String,
        category: VaultCategory,
        username: String,
        loginIdType: LoginIdType = LoginIdType.inferFromValue(username),
        password: String,
        url: String,
        websiteDomain: String,
        appPackageName: String,
        notes: String,
        isFavorite: Boolean
    ): String = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val entryId = id ?: UUID.randomUUID().toString()
        val existing = id?.let { dao.getById(it) }
        val normalizedDomain = normalizeDomain(websiteDomain.ifBlank { url })

        val payload = VaultSecretPayload(
            username = username.trim(),
            password = password,
            url = url.trim(),
            notes = notes.trim(),
            loginIdType = if (username.isBlank()) "" else loginIdType.name
        )
        val payloadBytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        val encryptedPayload = try {
            VaultCrypto.encrypt(
                plaintext = payloadBytes,
                dek = dek,
                associatedData = entryId.toByteArray(Charsets.UTF_8)
            )
        } finally {
            VaultCrypto.wipe(payloadBytes)
        }

        val entity = VaultEntryEntity(
            id = entryId,
            title = title.trim(),
            category = category.name,
            websiteDomain = normalizedDomain,
            appPackageName = appPackageName.trim(),
            encryptedPayload = encryptedPayload,
            isFavorite = isFavorite,
            createdAtEpochMs = existing?.createdAtEpochMs ?: now,
            updatedAtEpochMs = now,
            deletedAtEpochMs = null
        )
        dao.upsert(entity)
        stageOpaqueBackupAndEnqueueSync(dek)
        entryId
    }

    suspend fun deleteEntry(id: String, dek: ByteArray) = withContext(Dispatchers.IO) {
        dao.softDelete(id, System.currentTimeMillis())
        stageOpaqueBackupAndEnqueueSync(dek)
    }

    suspend fun toggleFavorite(id: String, isFavorite: Boolean, dek: ByteArray?) =
        withContext(Dispatchers.IO) {
            dao.setFavorite(id, isFavorite, System.currentTimeMillis())
            if (dek != null) {
                stageOpaqueBackupAndEnqueueSync(dek)
            }
        }

    /**
     * Rebuilds the opaque padded AES-256-GCM vault archive from all local records (including
     * tombstones), saves it atomically to no-backup storage, and schedules an immediate
     * WorkManager upload to Google Drive `appDataFolder`.
     */
    suspend fun stageOpaqueBackupAndEnqueueSync(dek: ByteArray) = withContext(Dispatchers.IO) {
        val allRecords = dao.getAllIncludingDeleted().map { VaultMerger.toBackupRecord(it) }
        val snapshot = VaultBackupSnapshot(
            schemaVersion = 1,
            exportedAtEpochMs = System.currentTimeMillis(),
            records = allRecords
        )
        val opaqueBlob = OpaqueVaultCodec.encodeToOpaqueBlob(snapshot, dek)
        backupStorage.writeOpaqueBlob(opaqueBlob)

        if (preferences.getSettings().driveConnected) {
            preferences.setDriveSyncStatus(DriveSyncState.PENDING_OFFLINE)
            VaultSyncWorker.enqueueImmediate(context)
        }
    }

    /**
     * Downloads the opaque vault blob from Google Drive `appDataFolder`, decrypts it using [dek],
     * merges it cleanly (Last-Write-Wins) with local Room entries, and re-stages an up-to-date backup.
     */
    suspend fun restoreAndMergeFromDrive(
        accessToken: String,
        dek: ByteArray
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            preferences.setDriveSyncStatus(DriveSyncState.SYNCING)
            val remoteBlob = driveClient.downloadOpaqueBlob(accessToken)
            if (remoteBlob == null) {
                // No remote backup yet — upload local vault now
                stageOpaqueBackupAndEnqueueSync(dek)
                preferences.setDriveSyncStatus(
                    state = DriveSyncState.SYNCED,
                    syncedAtEpochMs = System.currentTimeMillis()
                )
                return@runCatching 0
            }

            val remoteSnapshot = OpaqueVaultCodec.decodeFromOpaqueBlob(remoteBlob, dek)
            val localAll = dao.getAllIncludingDeleted()
            val merged = VaultMerger.merge(localAll, remoteSnapshot.records)
            dao.upsertAll(merged)

            // Re-upload merged snapshot so Drive reflects any offline local entries too
            val updatedSnapshot = VaultBackupSnapshot(
                schemaVersion = 1,
                exportedAtEpochMs = System.currentTimeMillis(),
                records = merged.map { VaultMerger.toBackupRecord(it) }
            )
            val mergedOpaque = OpaqueVaultCodec.encodeToOpaqueBlob(updatedSnapshot, dek)
            backupStorage.writeOpaqueBlob(mergedOpaque)
            driveClient.uploadOpaqueBlob(accessToken, mergedOpaque)

            preferences.setDriveSyncStatus(
                state = DriveSyncState.SYNCED,
                syncedAtEpochMs = System.currentTimeMillis()
            )
            merged.count { it.deletedAtEpochMs == null }
        }.onFailure { error ->
            preferences.setDriveSyncStatus(
                state = DriveSyncState.ERROR,
                errorMessage = error.localizedMessage ?: "Restore failed"
            )
        }
    }

    suspend fun backupNow(accessToken: String, dek: ByteArray): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                preferences.setDriveSyncStatus(DriveSyncState.SYNCING)
                val allRecords = dao.getAllIncludingDeleted().map { VaultMerger.toBackupRecord(it) }
                val snapshot = VaultBackupSnapshot(
                    schemaVersion = 1,
                    exportedAtEpochMs = System.currentTimeMillis(),
                    records = allRecords
                )
                val opaqueBlob = OpaqueVaultCodec.encodeToOpaqueBlob(snapshot, dek)
                backupStorage.writeOpaqueBlob(opaqueBlob)
                driveClient.uploadOpaqueBlob(accessToken, opaqueBlob)
                preferences.setDriveSyncStatus(
                    state = DriveSyncState.SYNCED,
                    syncedAtEpochMs = System.currentTimeMillis()
                )
            }.onFailure { error ->
                preferences.setDriveSyncStatus(
                    state = DriveSyncState.ERROR,
                    errorMessage = error.localizedMessage ?: "Backup failed"
                )
            }
        }

    suspend fun syncDekToBlockStore(dek: ByteArray): Result<Boolean> =
        blockStoreKeyBackup.saveDek(dek)

    private fun decryptEntity(entity: VaultEntryEntity, dek: ByteArray): VaultEntryDecrypted {
        val decryptedBytes = VaultCrypto.decrypt(
            blob = entity.encryptedPayload,
            dek = dek,
            associatedData = entity.id.toByteArray(Charsets.UTF_8)
        )
        val payload = try {
            json.decodeFromString<VaultSecretPayload>(decryptedBytes.toString(Charsets.UTF_8))
        } finally {
            VaultCrypto.wipe(decryptedBytes)
        }
        val resolvedLoginType = LoginIdType.fromNameOrNull(payload.loginIdType)
            ?: LoginIdType.inferFromValue(payload.username)
        return VaultEntryDecrypted(
            id = entity.id,
            title = entity.title,
            category = VaultCategory.fromName(entity.category),
            websiteDomain = entity.websiteDomain,
            appPackageName = entity.appPackageName,
            username = payload.username,
            loginIdType = resolvedLoginType,
            password = payload.password,
            url = payload.url,
            notes = payload.notes,
            isFavorite = entity.isFavorite,
            createdAtEpochMs = entity.createdAtEpochMs,
            updatedAtEpochMs = entity.updatedAtEpochMs
        )
    }

    companion object {
        fun normalizeDomain(raw: String): String {
            val trimmed = raw.trim().lowercase()
            if (trimmed.isEmpty()) return ""
            val withoutScheme = trimmed
                .removePrefix("https://")
                .removePrefix("http://")
            val host = withoutScheme.substringBefore('/').substringBefore(':').substringBefore('?')
            return host.removePrefix("www.")
        }
    }
}
