package io.github.gvrgowtham.securopass.data.sync

import android.content.Context
import java.io.File

/**
 * Atomically persists the already-encrypted opaque vault blob in app-private no-backup storage
 * so [VaultSyncWorker] can upload it immediately or when connectivity returns without requiring
 * the DEK or biometric authentication in the background.
 */
class VaultBackupStorage(context: Context) {

    private val dir = File(context.noBackupFilesDir, "sync").apply { mkdirs() }
    private val blobFile = File(dir, "pending_vault.bin")
    private val tmpFile = File(dir, "pending_vault.bin.tmp")

    @Synchronized
    fun writeOpaqueBlob(bytes: ByteArray) {
        tmpFile.writeBytes(bytes)
        if (!tmpFile.renameTo(blobFile)) {
            blobFile.writeBytes(bytes)
            tmpFile.delete()
        }
    }

    @Synchronized
    fun readOpaqueBlob(): ByteArray? =
        if (blobFile.exists()) blobFile.readBytes() else null

    @Synchronized
    fun hasPendingBlob(): Boolean = blobFile.exists() && blobFile.length() > 0L

    @Synchronized
    fun clear() {
        blobFile.delete()
        tmpFile.delete()
    }
}
