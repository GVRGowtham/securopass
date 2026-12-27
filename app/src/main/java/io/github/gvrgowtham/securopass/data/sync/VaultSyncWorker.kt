package io.github.gvrgowtham.securopass.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.gvrgowtham.securopass.SecuroPassApp
import io.github.gvrgowtham.securopass.data.local.DriveSyncState
import java.util.concurrent.TimeUnit

/**
 * Background WorkManager worker triggered on every vault mutation.
 * Uploads the pre-encrypted opaque `vault.bin` blob to Google Drive's hidden `appDataFolder`.
 * When offline, WorkManager automatically waits until connectivity is restored.
 */
class VaultSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as SecuroPassApp).container
        val prefs = container.preferences
        val settings = prefs.getSettings()
        if (!settings.driveConnected) {
            return Result.success()
        }

        val blob = container.backupStorage.readOpaqueBlob() ?: return Result.success()
        val accessToken = container.driveAuthManager.getAccessTokenSilently()
        if (accessToken.isNullOrBlank()) {
            prefs.setDriveSyncStatus(
                state = DriveSyncState.ERROR,
                errorMessage = "Google Drive sign-in expired. Reconnect in Settings."
            )
            return Result.failure()
        }

        prefs.setDriveSyncStatus(DriveSyncState.SYNCING)
        return try {
            container.driveClient.uploadOpaqueBlob(accessToken, blob)
            prefs.setDriveSyncStatus(
                state = DriveSyncState.SYNCED,
                syncedAtEpochMs = System.currentTimeMillis()
            )
            Result.success()
        } catch (e: Exception) {
            prefs.setDriveSyncStatus(
                state = DriveSyncState.ERROR,
                errorMessage = e.localizedMessage ?: "Upload failed; will retry."
            )
            if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "securopass_drive_backup_sync"
        private const val MAX_RETRIES = 4

        fun enqueueImmediate(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<VaultSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }

        fun cancelPending(context: Context) {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
