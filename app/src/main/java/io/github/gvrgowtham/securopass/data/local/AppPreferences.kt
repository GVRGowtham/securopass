package io.github.gvrgowtham.securopass.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.gvrgowtham.securopass.security.UnlockSessionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Base64

private val Context.securoDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "securopass_prefs"
)

enum class DriveSyncState {
    NOT_CONNECTED,
    IDLE,
    PENDING_OFFLINE,
    SYNCING,
    SYNCED,
    ERROR
}

data class UserSettings(
    val unlockTimeoutMs: Long = UnlockSessionManager.DEFAULT_TIMEOUT_MS,
    val clipboardClearSeconds: Int = 30,
    val driveConnected: Boolean = false,
    val driveSyncState: DriveSyncState = DriveSyncState.NOT_CONNECTED,
    val lastSyncedEpochMs: Long = 0L,
    val lastSyncError: String? = null,
    val hasBiometricWrappedDek: Boolean = false,
    val usesDeviceFallbackWrap: Boolean = false,
    val keyFingerprintHex: String? = null
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val UNLOCK_TIMEOUT_MS = longPreferencesKey("unlock_timeout_ms")
        val CLIPBOARD_CLEAR_SECONDS = intPreferencesKey("clipboard_clear_seconds")
        val DRIVE_CONNECTED = booleanPreferencesKey("drive_connected")
        val DRIVE_SYNC_STATE = stringPreferencesKey("drive_sync_state")
        val LAST_SYNCED_EPOCH_MS = longPreferencesKey("last_synced_epoch_ms")
        val LAST_SYNC_ERROR = stringPreferencesKey("last_sync_error")
        val WRAPPED_DEK_B64 = stringPreferencesKey("wrapped_dek_b64")
        val USES_DEVICE_FALLBACK_WRAP = booleanPreferencesKey("uses_device_fallback_wrap")
        val KEY_FINGERPRINT_HEX = stringPreferencesKey("key_fingerprint_hex")
    }

    val settingsFlow: Flow<UserSettings> = context.securoDataStore.data.map { prefs ->
        val connected = prefs[Keys.DRIVE_CONNECTED] ?: false
        val syncStateName = prefs[Keys.DRIVE_SYNC_STATE]
        val syncState = syncStateName?.let {
            runCatching { DriveSyncState.valueOf(it) }.getOrNull()
        } ?: if (connected) DriveSyncState.IDLE else DriveSyncState.NOT_CONNECTED

        UserSettings(
            unlockTimeoutMs = prefs[Keys.UNLOCK_TIMEOUT_MS] ?: UnlockSessionManager.DEFAULT_TIMEOUT_MS,
            clipboardClearSeconds = prefs[Keys.CLIPBOARD_CLEAR_SECONDS] ?: 30,
            driveConnected = connected,
            driveSyncState = syncState,
            lastSyncedEpochMs = prefs[Keys.LAST_SYNCED_EPOCH_MS] ?: 0L,
            lastSyncError = prefs[Keys.LAST_SYNC_ERROR],
            hasBiometricWrappedDek = !prefs[Keys.WRAPPED_DEK_B64].isNullOrEmpty(),
            usesDeviceFallbackWrap = prefs[Keys.USES_DEVICE_FALLBACK_WRAP] ?: false,
            keyFingerprintHex = prefs[Keys.KEY_FINGERPRINT_HEX]
        )
    }

    suspend fun getSettings(): UserSettings = settingsFlow.first()

    suspend fun setUnlockTimeoutMs(timeoutMs: Long) {
        context.securoDataStore.edit { it[Keys.UNLOCK_TIMEOUT_MS] = timeoutMs }
    }

    suspend fun setClipboardClearSeconds(seconds: Int) {
        context.securoDataStore.edit { it[Keys.CLIPBOARD_CLEAR_SECONDS] = seconds }
    }

    suspend fun saveWrappedDek(
        wrappedDek: ByteArray,
        usesDeviceFallback: Boolean,
        keyFingerprintHex: String
    ) {
        val b64 = Base64.getEncoder().encodeToString(wrappedDek)
        context.securoDataStore.edit {
            it[Keys.WRAPPED_DEK_B64] = b64
            it[Keys.USES_DEVICE_FALLBACK_WRAP] = usesDeviceFallback
            it[Keys.KEY_FINGERPRINT_HEX] = keyFingerprintHex
        }
    }

    suspend fun getWrappedDek(): Pair<ByteArray, Boolean>? {
        val prefs = context.securoDataStore.data.first()
        val b64 = prefs[Keys.WRAPPED_DEK_B64] ?: return null
        val bytes = runCatching { Base64.getDecoder().decode(b64) }.getOrNull() ?: return null
        val fallback = prefs[Keys.USES_DEVICE_FALLBACK_WRAP] ?: false
        return bytes to fallback
    }

    suspend fun setDriveConnected(connected: Boolean) {
        context.securoDataStore.edit {
            it[Keys.DRIVE_CONNECTED] = connected
            it[Keys.DRIVE_SYNC_STATE] = if (connected) {
                DriveSyncState.IDLE.name
            } else {
                DriveSyncState.NOT_CONNECTED.name
            }
            if (!connected) {
                it.remove(Keys.LAST_SYNC_ERROR)
            }
        }
    }

    suspend fun setDriveSyncStatus(
        state: DriveSyncState,
        syncedAtEpochMs: Long? = null,
        errorMessage: String? = null
    ) {
        context.securoDataStore.edit {
            it[Keys.DRIVE_SYNC_STATE] = state.name
            if (syncedAtEpochMs != null) {
                it[Keys.LAST_SYNCED_EPOCH_MS] = syncedAtEpochMs
            }
            if (errorMessage != null) {
                it[Keys.LAST_SYNC_ERROR] = errorMessage
            } else {
                it.remove(Keys.LAST_SYNC_ERROR)
            }
        }
    }
}
