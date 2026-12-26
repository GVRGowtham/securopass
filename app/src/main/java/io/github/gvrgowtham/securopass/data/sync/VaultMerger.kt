package io.github.gvrgowtham.securopass.data.sync

import io.github.gvrgowtham.securopass.data.local.VaultEntryEntity
import io.github.gvrgowtham.securopass.data.model.VaultBackupRecord
import java.util.Base64

/**
 * Conflict-free Last-Write-Wins (LWW) merger with soft-delete tombstone support.
 * Ensures offline edits made on this device are never blindly overwritten when
 * merging with a Google Drive backup snapshot.
 */
object VaultMerger {

    fun toBackupRecord(entity: VaultEntryEntity): VaultBackupRecord = VaultBackupRecord(
        id = entity.id,
        title = entity.title,
        category = entity.category,
        websiteDomain = entity.websiteDomain,
        appPackageName = entity.appPackageName,
        encryptedPayloadBase64 = Base64.getEncoder().encodeToString(entity.encryptedPayload),
        isFavorite = entity.isFavorite,
        createdAtEpochMs = entity.createdAtEpochMs,
        updatedAtEpochMs = entity.updatedAtEpochMs,
        deletedAtEpochMs = entity.deletedAtEpochMs
    )

    fun toEntity(record: VaultBackupRecord): VaultEntryEntity = VaultEntryEntity(
        id = record.id,
        title = record.title,
        category = record.category,
        websiteDomain = record.websiteDomain,
        appPackageName = record.appPackageName,
        encryptedPayload = Base64.getDecoder().decode(record.encryptedPayloadBase64),
        isFavorite = record.isFavorite,
        createdAtEpochMs = record.createdAtEpochMs,
        updatedAtEpochMs = record.updatedAtEpochMs,
        deletedAtEpochMs = record.deletedAtEpochMs
    )

    fun merge(
        local: List<VaultEntryEntity>,
        remote: List<VaultBackupRecord>
    ): List<VaultEntryEntity> {
        val merged = linkedMapOf<String, VaultEntryEntity>()
        for (item in local) {
            merged[item.id] = item
        }
        for (remoteRecord in remote) {
            val remoteEntity = toEntity(remoteRecord)
            val existing = merged[remoteEntity.id]
            if (existing == null || remoteEntity.updatedAtEpochMs > existing.updatedAtEpochMs) {
                merged[remoteEntity.id] = remoteEntity
            }
        }
        return merged.values.toList()
    }
}
