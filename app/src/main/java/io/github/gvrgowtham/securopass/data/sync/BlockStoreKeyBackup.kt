package io.github.gvrgowtham.securopass.data.sync

import android.content.Context
import com.google.android.gms.auth.blockstore.Blockstore
import com.google.android.gms.auth.blockstore.BlockstoreClient
import com.google.android.gms.auth.blockstore.DeleteBytesRequest
import com.google.android.gms.auth.blockstore.RetrieveBytesRequest
import com.google.android.gms.auth.blockstore.StoreBytesData
import io.github.gvrgowtham.securopass.security.VaultCrypto
import kotlinx.coroutines.tasks.await

enum class E2eeKeyBackupStatus {
    /** Device has screen lock + Android E2EE cloud backup enabled — DEK is safely backed up. */
    PROTECTED_CLOUD_E2EE,
    /** Block Store available locally, but cloud E2EE is unavailable (enable screen lock & Google Backup). */
    LOCAL_ONLY_ACTION_NEEDED,
    /** Google Play services Block Store could not be reached. */
    UNAVAILABLE
}

/**
 * Stores and retrieves the random 256-bit vault DEK via Android Block Store with
 * end-to-end cloud encryption protected by the user's device screen lock (PIN/pattern/password).
 *
 * Implements Guardrail #1: exposes [checkE2eeStatus] so Settings displays a clear warning
 * whenever E2EE cloud key backup is inactive.
 */
class BlockStoreKeyBackup(context: Context) {

    private val client: BlockstoreClient = Blockstore.getClient(context.applicationContext)

    suspend fun checkE2eeStatus(): E2eeKeyBackupStatus = try {
        val e2eeAvailable = client.isEndToEndEncryptionAvailable.await()
        if (e2eeAvailable) {
            E2eeKeyBackupStatus.PROTECTED_CLOUD_E2EE
        } else {
            E2eeKeyBackupStatus.LOCAL_ONLY_ACTION_NEEDED
        }
    } catch (_: Exception) {
        E2eeKeyBackupStatus.UNAVAILABLE
    }

    /**
     * Saves the 256-bit DEK to Block Store with cloud E2EE backup enabled when supported.
     * Returns true if stored with cloud E2EE backup, false if stored locally only.
     */
    suspend fun saveDek(dek: ByteArray): Result<Boolean> = runCatching {
        require(dek.size == VaultCrypto.KEY_SIZE_BYTES) { "Invalid DEK length" }
        val e2eeAvailable = runCatching { client.isEndToEndEncryptionAvailable.await() }.getOrDefault(false)
        val request = StoreBytesData.Builder()
            .setKey(DEK_BLOCKSTORE_KEY)
            .setBytes(dek)
            .setShouldBackupToCloud(e2eeAvailable)
            .build()
        client.storeBytes(request).await()
        e2eeAvailable
    }

    /**
     * Attempts to retrieve a previously backed-up 256-bit DEK (e.g. after restoring onto a new phone).
     */
    suspend fun retrieveDek(): Result<ByteArray?> = runCatching {
        val request = RetrieveBytesRequest.Builder()
            .setKeys(listOf(DEK_BLOCKSTORE_KEY))
            .build()
        val response = client.retrieveBytes(request).await()
        val data = response.blockstoreDataMap[DEK_BLOCKSTORE_KEY]?.bytes
        if (data != null && data.size == VaultCrypto.KEY_SIZE_BYTES) {
            data
        } else {
            null
        }
    }

    suspend fun clearDek(): Result<Boolean> = runCatching {
        val request = DeleteBytesRequest.Builder()
            .setKeys(listOf(DEK_BLOCKSTORE_KEY))
            .build()
        client.deleteBytes(request).await()
    }

    companion object {
        private const val DEK_BLOCKSTORE_KEY = "io.github.gvrgowtham.securopass.dek.v1"
    }
}
