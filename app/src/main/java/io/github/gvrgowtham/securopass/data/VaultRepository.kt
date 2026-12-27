package io.github.gvrgowtham.securopass.data

import android.content.Context
import io.github.gvrgowtham.securopass.data.local.AppPreferences
import io.github.gvrgowtham.securopass.data.local.DriveSyncState
import io.github.gvrgowtham.securopass.data.local.VaultEntryDao
import io.github.gvrgowtham.securopass.data.local.VaultEntryEntity
import io.github.gvrgowtham.securopass.data.model.LoginIdType
import io.github.gvrgowtham.securopass.data.model.PasswordHistoryPolicy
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
import io.github.gvrgowtham.securopass.data.transfer.CsvCredentialRow
import io.github.gvrgowtham.securopass.data.transfer.CsvDuplicateStrategy
import io.github.gvrgowtham.securopass.data.transfer.CsvImportSummary
import io.github.gvrgowtham.securopass.data.transfer.PasswordCsvCodec
import io.github.gvrgowtham.securopass.security.OpaqueVaultCodec
import io.github.gvrgowtham.securopass.security.VaultCrypto
import io.github.gvrgowtham.securopass.security.VaultHealthAnalyzer
import io.github.gvrgowtham.securopass.security.VaultHealthReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Thrown when an existing encrypted vault blob in Google Drive cannot be decrypted with this
 * device's DEK (e.g. switching phones without Block Store E2EE or switching signing keys).
 */
class DriveBackupKeyMismatchException(
    cause: Throwable? = null
) : Exception("Cloud backup was encrypted with a different device key.", cause)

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
        val existingDecrypted = existing?.let { runCatching { decryptEntity(it, dek) }.getOrNull() }
        val normalizedDomain = normalizeDomain(websiteDomain.ifBlank { url })

        val historyResult = PasswordHistoryPolicy.applyChange(
            previousPassword = existingDecrypted?.password,
            newPassword = password,
            previousHistory = existingDecrypted?.passwordHistory.orEmpty(),
            previousChangedAtEpochMs = existingDecrypted?.passwordChangedAtEpochMs ?: 0L,
            fallbackChangedAtEpochMs = existing?.updatedAtEpochMs ?: now,
            nowEpochMs = now
        )

        val payload = VaultSecretPayload(
            username = username.trim(),
            password = password,
            url = url.trim(),
            notes = notes.trim(),
            loginIdType = if (username.isBlank()) "" else loginIdType.name,
            passwordChangedAtEpochMs = historyResult.passwordChangedAtEpochMs,
            passwordHistory = historyResult.history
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
     * Batch-imports parsed CSV credentials using [strategy] (SKIP or OVERWRITE) when a matching
     * (site/app + login ID) entry already exists, then triggers a single encrypted Drive backup.
     */
    suspend fun importCsvEntries(
        rows: List<CsvCredentialRow>,
        strategy: CsvDuplicateStrategy,
        dek: ByteArray
    ): CsvImportSummary = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existingEntities = dao.getActiveEntries()
        val existingByKey = LinkedHashMap<String, VaultEntryEntity>(existingEntities.size)
        val existingDecryptedById = HashMap<String, VaultEntryDecrypted>(existingEntities.size)
        val preexistingIds = HashSet<String>(existingEntities.size)

        for (entity in existingEntities) {
            preexistingIds += entity.id
            val decrypted = runCatching { decryptEntity(entity, dek) }.getOrNull() ?: continue
            existingDecryptedById[entity.id] = decrypted
            val key = PasswordCsvCodec.duplicateKey(
                title = decrypted.title,
                websiteDomain = decrypted.websiteDomain,
                appPackageName = decrypted.appPackageName,
                username = decrypted.username
            )
            existingByKey.putIfAbsent(key, entity)
        }

        val pendingUpserts = LinkedHashMap<String, VaultEntryEntity>()
        val overwrittenExistingIds = HashSet<String>()
        var added = 0
        var skipped = 0

        for (row in rows) {
            val key = PasswordCsvCodec.duplicateKey(
                title = row.title,
                websiteDomain = row.websiteDomain,
                appPackageName = row.appPackageName,
                username = row.username
            )
            val existing = existingByKey[key]
            if (existing != null && strategy == CsvDuplicateStrategy.SKIP) {
                skipped++
                continue
            }

            val entryId = existing?.id ?: UUID.randomUUID().toString()
            val prevDecrypted = existing?.let { existingDecryptedById[it.id] }
            val historyResult = PasswordHistoryPolicy.applyChange(
                previousPassword = prevDecrypted?.password,
                newPassword = row.password,
                previousHistory = prevDecrypted?.passwordHistory.orEmpty(),
                previousChangedAtEpochMs = prevDecrypted?.passwordChangedAtEpochMs ?: 0L,
                fallbackChangedAtEpochMs = existing?.updatedAtEpochMs ?: now,
                nowEpochMs = now
            )

            val payload = VaultSecretPayload(
                username = row.username.trim(),
                password = row.password,
                url = row.url.trim(),
                notes = row.notes.trim(),
                loginIdType = if (row.username.isBlank()) "" else row.loginIdType.name,
                passwordChangedAtEpochMs = historyResult.passwordChangedAtEpochMs,
                passwordHistory = historyResult.history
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
                title = row.title.trim(),
                category = row.category.name,
                websiteDomain = normalizeDomain(row.websiteDomain),
                appPackageName = row.appPackageName.trim(),
                encryptedPayload = encryptedPayload,
                isFavorite = existing?.isFavorite ?: false,
                createdAtEpochMs = existing?.createdAtEpochMs ?: now,
                updatedAtEpochMs = now,
                deletedAtEpochMs = null
            )

            if (existing == null) {
                added++
            } else if (existing.id in preexistingIds) {
                overwrittenExistingIds += existing.id
            }

            existingByKey[key] = entity
            pendingUpserts[entryId] = entity
        }

        if (pendingUpserts.isNotEmpty()) {
            dao.upsertAll(pendingUpserts.values.toList())
            stageOpaqueBackupAndEnqueueSync(dek)
        }

        CsvImportSummary(
            added = added,
            overwritten = overwrittenExistingIds.size,
            skippedDuplicates = skipped
        )
    }

    /**
     * Runs a 100% offline password health audit (weak, reused, and old passwords) over all active
     * vault entries transiently in memory and returns a password-free [VaultHealthReport].
     */
    suspend fun analyzeVaultHealth(
        dek: ByteArray,
        nowEpochMs: Long = System.currentTimeMillis()
    ): VaultHealthReport = withContext(Dispatchers.IO) {
        val decrypted = dao.getActiveEntries().mapNotNull { entity ->
            runCatching { decryptEntity(entity, dek) }.getOrNull()
        }
        VaultHealthAnalyzer.analyze(decrypted, nowEpochMs)
    }

    /**
     * Decrypts all active vault entries transiently in memory and serializes them into a
     * Google/Chrome-compatible RFC-4180 CSV string.
     */
    suspend fun exportAllToCsv(dek: ByteArray): Pair<String, Int> = withContext(Dispatchers.IO) {
        val decrypted = dao.getActiveEntries().mapNotNull { entity ->
            runCatching { decryptEntity(entity, dek) }.getOrNull()
        }
        PasswordCsvCodec.exportToCsv(decrypted) to decrypted.size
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

            val remoteSnapshot = try {
                OpaqueVaultCodec.decodeFromOpaqueBlob(remoteBlob, dek)
            } catch (e: javax.crypto.AEADBadTagException) {
                throw DriveBackupKeyMismatchException(e)
            } catch (e: java.security.GeneralSecurityException) {
                if (e.message?.contains("BAD_DECRYPT", ignoreCase = true) == true) {
                    throw DriveBackupKeyMismatchException(e)
                }
                throw e
            }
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
            val friendlyMsg = if (error is DriveBackupKeyMismatchException) {
                "Cloud backup was encrypted with a different device key."
            } else {
                error.localizedMessage ?: "Restore failed"
            }
            preferences.setDriveSyncStatus(
                state = DriveSyncState.ERROR,
                errorMessage = friendlyMsg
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

    /**
     * Explicit user recovery path after [DriveBackupKeyMismatchException]: replaces the
     * unreadable remote blob with a fresh encrypted snapshot from this device and connects Drive.
     */
    suspend fun replaceCloudBackupAndConnect(accessToken: String, dek: ByteArray): Result<Unit> =
        withContext(Dispatchers.IO) {
            backupNow(accessToken, dek).onSuccess {
                preferences.setDriveConnected(true)
                preferences.setDriveSyncStatus(
                    state = DriveSyncState.SYNCED,
                    syncedAtEpochMs = System.currentTimeMillis()
                )
            }
        }

    /**
     * Disconnects Google Drive syncing on this device without deleting the existing Drive backup.
     */
    suspend fun disconnectDrive() = withContext(Dispatchers.IO) {
        VaultSyncWorker.cancelPending(context)
        preferences.setDriveConnected(false)
    }

    /**
     * Permanently deletes the encrypted backup file from Google Drive `appDataFolder`,
     * cancels pending uploads, and disconnects Drive backup while keeping all local passwords safe.
     */
    suspend fun deleteCloudBackup(accessToken: String): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                VaultSyncWorker.cancelPending(context)
                val deleted = driveClient.deleteVaultFile(accessToken)
                backupStorage.clear()
                preferences.setDriveConnected(false)
                deleted
            }.onFailure { error ->
                preferences.setDriveSyncStatus(
                    state = DriveSyncState.ERROR,
                    errorMessage = error.localizedMessage ?: "Failed to delete cloud backup"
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
        val effectiveChangedAt = if (payload.passwordChangedAtEpochMs > 0L) {
            payload.passwordChangedAtEpochMs
        } else {
            entity.updatedAtEpochMs
        }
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
            updatedAtEpochMs = entity.updatedAtEpochMs,
            passwordChangedAtEpochMs = effectiveChangedAt,
            passwordHistory = payload.passwordHistory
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
