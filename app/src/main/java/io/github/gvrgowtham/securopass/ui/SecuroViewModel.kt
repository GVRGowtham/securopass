package io.github.gvrgowtham.securopass.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.gvrgowtham.securopass.AppContainer
import io.github.gvrgowtham.securopass.data.DriveBackupKeyMismatchException
import io.github.gvrgowtham.securopass.data.local.DriveSyncState
import io.github.gvrgowtham.securopass.data.local.UserSettings
import io.github.gvrgowtham.securopass.data.model.LoginIdType
import io.github.gvrgowtham.securopass.data.model.VaultCategory
import io.github.gvrgowtham.securopass.data.model.VaultEntryDecrypted
import io.github.gvrgowtham.securopass.data.model.VaultEntrySummary
import io.github.gvrgowtham.securopass.data.sync.DriveAuthResult
import io.github.gvrgowtham.securopass.data.sync.E2eeKeyBackupStatus
import io.github.gvrgowtham.securopass.data.transfer.CsvCredentialRow
import io.github.gvrgowtham.securopass.data.transfer.CsvDuplicateStrategy
import io.github.gvrgowtham.securopass.data.transfer.CsvImportSummary
import io.github.gvrgowtham.securopass.security.TransferKeyQrCodec
import io.github.gvrgowtham.securopass.security.UnlockSessionState
import io.github.gvrgowtham.securopass.security.VaultCrypto
import io.github.gvrgowtham.securopass.security.VaultHealthReport
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class EditorPrefill(
    val title: String = "",
    val username: String = "",
    val password: String = "",
    val domain: String = "",
    val appPackageName: String = ""
)

data class VaultListUiState(
    val entries: List<VaultEntrySummary> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: VaultCategory? = null
)

class SecuroViewModel(private val container: AppContainer) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _selectedCategory = MutableStateFlow<VaultCategory?>(null)

    val listUiState: StateFlow<VaultListUiState> = combine(
        container.vaultRepository.observeSummaries(),
        _searchQuery,
        _selectedCategory
    ) { all, query, category ->
        val trimmed = query.trim().lowercase()
        val filtered = all.filter { entry ->
            val matchesCat = category == null || entry.category == category
            val matchesQuery = trimmed.isEmpty() ||
                entry.title.lowercase().contains(trimmed) ||
                entry.websiteDomain.lowercase().contains(trimmed) ||
                entry.appPackageName.lowercase().contains(trimmed)
            matchesCat && matchesQuery
        }
        VaultListUiState(
            entries = filtered,
            searchQuery = query,
            selectedCategory = category
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VaultListUiState())

    val totalEntryCount: StateFlow<Int> = container.vaultRepository.observeSummaries()
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val settings: StateFlow<UserSettings> = container.preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    val sessionState: StateFlow<UnlockSessionState> = container.sessionManager.state

    private val _activeDecryptedEntry = MutableStateFlow<VaultEntryDecrypted?>(null)
    val activeDecryptedEntry: StateFlow<VaultEntryDecrypted?> = _activeDecryptedEntry.asStateFlow()

    private val _healthReport = MutableStateFlow<VaultHealthReport?>(null)
    val healthReport: StateFlow<VaultHealthReport?> = _healthReport.asStateFlow()

    private val _e2eeStatus = MutableStateFlow(E2eeKeyBackupStatus.UNAVAILABLE)
    val e2eeStatus: StateFlow<E2eeKeyBackupStatus> = _e2eeStatus.asStateFlow()

    private val _transferKeyPayload = MutableStateFlow<String?>(null)
    val transferKeyPayload: StateFlow<String?> = _transferKeyPayload.asStateFlow()

    private val _driveKeyMismatchPending = MutableStateFlow(false)
    val driveKeyMismatchPending: StateFlow<Boolean> = _driveKeyMismatchPending.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    init {
        refreshE2eeStatus()
        // Automatically scrub any decrypted credential or audit report as soon as the session locks
        viewModelScope.launch {
            sessionState.collect { state ->
                if (state is UnlockSessionState.Locked) {
                    _activeDecryptedEntry.value = null
                    _healthReport.value = null
                    _transferKeyPayload.value = null
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategory(category: VaultCategory?) {
        _selectedCategory.value = category
    }

    fun refreshE2eeStatus() {
        viewModelScope.launch {
            _e2eeStatus.value = container.blockStoreKeyBackup.checkE2eeStatus()
        }
    }

    suspend fun runHealthCheck(dek: ByteArray): VaultHealthReport {
        val report = container.vaultRepository.analyzeVaultHealth(dek)
        _healthReport.value = report
        return report
    }

    suspend fun loadDecryptedEntry(id: String, dek: ByteArray): VaultEntryDecrypted? {
        val entry = container.vaultRepository.getDecryptedEntry(id, dek)
        _activeDecryptedEntry.value = entry
        return entry
    }

    fun clearActiveDecryptedEntry() {
        _activeDecryptedEntry.value = null
    }

    suspend fun quickCopyPassword(id: String, dek: ByteArray) {
        val entry = container.vaultRepository.getDecryptedEntry(id, dek)
        if (entry != null) {
            copySecret("${entry.title} password", entry.password)
        } else {
            emitMessage("Password not found")
        }
    }

    suspend fun saveEntry(
        dek: ByteArray,
        id: String?,
        title: String,
        category: VaultCategory,
        username: String,
        loginIdType: LoginIdType,
        password: String,
        url: String,
        websiteDomain: String,
        appPackageName: String,
        notes: String,
        isFavorite: Boolean
    ): String {
        val savedId = container.vaultRepository.saveEntry(
            dek = dek,
            id = id,
            title = title,
            category = category,
            username = username,
            loginIdType = loginIdType,
            password = password,
            url = url,
            websiteDomain = websiteDomain,
            appPackageName = appPackageName,
            notes = notes,
            isFavorite = isFavorite
        )
        if (id != null) {
            val refreshed = container.vaultRepository.getDecryptedEntry(savedId, dek)
            _activeDecryptedEntry.value = refreshed
        } else {
            _activeDecryptedEntry.value = null
        }
        if (_healthReport.value != null) {
            _healthReport.value = container.vaultRepository.analyzeVaultHealth(dek)
        }
        val backupMsg = if (settings.value.driveConnected) {
            "Saved · backing up to Drive"
        } else {
            "Saved to your device"
        }
        emitMessage(backupMsg)
        return savedId
    }

    suspend fun deleteEntry(id: String, dek: ByteArray) {
        container.vaultRepository.deleteEntry(id, dek)
        if (_activeDecryptedEntry.value?.id == id) {
            _activeDecryptedEntry.value = null
        }
        if (_healthReport.value != null) {
            _healthReport.value = container.vaultRepository.analyzeVaultHealth(dek)
        }
        emitMessage("Password deleted")
    }

    fun toggleFavorite(summary: VaultEntrySummary) {
        toggleFavoriteById(summary.id, !summary.isFavorite)
    }

    fun toggleFavoriteById(id: String, newFavorite: Boolean) {
        viewModelScope.launch {
            val activeDek = container.sessionManager.getActiveDekCopy()
            try {
                container.vaultRepository.toggleFavorite(
                    id = id,
                    isFavorite = newFavorite,
                    dek = activeDek
                )
                val current = _activeDecryptedEntry.value
                if (current != null && current.id == id) {
                    _activeDecryptedEntry.value = current.copy(isFavorite = newFavorite)
                }
            } finally {
                VaultCrypto.wipe(activeDek)
            }
        }
    }

    fun copySecret(label: String, value: String) {
        val clearSec = settings.value.clipboardClearSeconds
        container.clipboard.copySecret(label, value, clearSec)
        emitMessage("$label copied (auto-clears in ${clearSec}s)")
    }

    fun lockNow() {
        container.sessionManager.lockNow()
        _activeDecryptedEntry.value = null
        _healthReport.value = null
        _transferKeyPayload.value = null
        emitMessage("Vault locked")
    }

    fun setUnlockTimeout(timeoutMs: Long) {
        viewModelScope.launch {
            container.preferences.setUnlockTimeoutMs(timeoutMs)
            emitMessage("Unlock session timeout updated")
        }
    }

    fun setClipboardClearSeconds(seconds: Int) {
        viewModelScope.launch {
            container.preferences.setClipboardClearSeconds(seconds)
        }
    }

    fun revealTransferKey(dek: ByteArray) {
        _transferKeyPayload.value = TransferKeyQrCodec.encode(dek)
    }

    fun dismissTransferKey() {
        _transferKeyPayload.value = null
    }

    fun dismissDriveKeyMismatch() {
        _driveKeyMismatchPending.value = false
    }

    fun disconnectDrive() {
        viewModelScope.launch {
            container.vaultRepository.disconnectDrive()
            _driveKeyMismatchPending.value = false
            emitMessage("Google Drive disconnected (cloud backup kept)")
        }
    }

    suspend fun authorizeDrive(): DriveAuthResult =
        container.driveAuthManager.authorizeDriveAppData()

    suspend fun onDriveAuthorized(accessToken: String, dek: ByteArray) {
        val result = container.vaultRepository.restoreAndMergeFromDrive(accessToken, dek)
        result.fold(
            onSuccess = { count ->
                container.preferences.setDriveConnected(true)
                container.preferences.setDriveSyncStatus(
                    state = DriveSyncState.SYNCED,
                    syncedAtEpochMs = System.currentTimeMillis()
                )
                _driveKeyMismatchPending.value = false
                emitMessage(
                    if (count > 0) "Google Drive synced ($count passwords)" else "Google Drive connected & backed up"
                )
            },
            onFailure = { err ->
                if (err is DriveBackupKeyMismatchException) {
                    _driveKeyMismatchPending.value = true
                } else {
                    emitMessage("Drive sync issue: ${err.localizedMessage ?: "unknown error"}")
                }
            }
        )
    }

    suspend fun backupNow(accessToken: String, dek: ByteArray) {
        container.vaultRepository.backupNow(accessToken, dek).fold(
            onSuccess = { emitMessage("Encrypted backup uploaded to Google Drive") },
            onFailure = { emitMessage("Backup failed: ${it.localizedMessage ?: "unknown error"}") }
        )
    }

    suspend fun restoreFromDrive(accessToken: String, dek: ByteArray) {
        container.vaultRepository.restoreAndMergeFromDrive(accessToken, dek).fold(
            onSuccess = { count ->
                _driveKeyMismatchPending.value = false
                emitMessage("Restored & merged $count passwords from Drive")
            },
            onFailure = { err ->
                if (err is DriveBackupKeyMismatchException) {
                    _driveKeyMismatchPending.value = true
                } else {
                    emitMessage("Restore failed: ${err.localizedMessage ?: "unknown error"}")
                }
            }
        )
    }

    suspend fun replaceCloudBackupAndConnect(accessToken: String, dek: ByteArray) {
        container.vaultRepository.replaceCloudBackupAndConnect(accessToken, dek).fold(
            onSuccess = {
                _driveKeyMismatchPending.value = false
                emitMessage("Replaced cloud backup & connected Google Drive")
            },
            onFailure = { err ->
                emitMessage("Replace failed: ${err.localizedMessage ?: "unknown error"}")
            }
        )
    }

    suspend fun deleteCloudBackup(accessToken: String) {
        container.vaultRepository.deleteCloudBackup(accessToken).fold(
            onSuccess = { deleted ->
                _driveKeyMismatchPending.value = false
                emitMessage(
                    if (deleted) {
                        "Cloud backup deleted from Google Drive"
                    } else {
                        "No cloud backup found · Google Drive disconnected"
                    }
                )
            },
            onFailure = { err ->
                emitMessage("Could not delete cloud backup: ${err.localizedMessage ?: "unknown error"}")
            }
        )
    }

    suspend fun importCsvEntries(
        rows: List<CsvCredentialRow>,
        strategy: CsvDuplicateStrategy,
        dek: ByteArray
    ): Result<CsvImportSummary> = runCatching {
        container.vaultRepository.importCsvEntries(rows, strategy, dek)
    }.onFailure { err ->
        emitMessage("Import failed: ${err.localizedMessage ?: "unknown error"}")
    }

    suspend fun exportVaultToCsv(dek: ByteArray): Result<Pair<String, Int>> = runCatching {
        container.vaultRepository.exportAllToCsv(dek)
    }.onFailure { err ->
        emitMessage("Export failed: ${err.localizedMessage ?: "unknown error"}")
    }

    fun emitMessage(text: String) {
        _messages.tryEmit(text)
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SecuroViewModel(container) as T
            }
    }
}
