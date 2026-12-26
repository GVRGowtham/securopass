package io.github.gvrgowtham.securopass

import android.content.Context
import io.github.gvrgowtham.securopass.data.VaultRepository
import io.github.gvrgowtham.securopass.data.local.AppPreferences
import io.github.gvrgowtham.securopass.data.local.SecuroDatabase
import io.github.gvrgowtham.securopass.data.sync.BlockStoreKeyBackup
import io.github.gvrgowtham.securopass.data.sync.DriveAppDataClient
import io.github.gvrgowtham.securopass.data.sync.DriveAuthManager
import io.github.gvrgowtham.securopass.data.sync.VaultBackupStorage
import io.github.gvrgowtham.securopass.security.KeystoreBiometricKeyManager
import io.github.gvrgowtham.securopass.security.SecureClipboard
import io.github.gvrgowtham.securopass.security.UnlockSessionManager
import io.github.gvrgowtham.securopass.security.VaultKeyCoordinator

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: SecuroDatabase = SecuroDatabase.build(appContext)
    val preferences: AppPreferences = AppPreferences(appContext)
    val keystoreManager: KeystoreBiometricKeyManager = KeystoreBiometricKeyManager()
    val blockStoreKeyBackup: BlockStoreKeyBackup = BlockStoreKeyBackup(appContext)
    val sessionManager: UnlockSessionManager = UnlockSessionManager()
    val clipboard: SecureClipboard = SecureClipboard(appContext)

    val driveAuthManager: DriveAuthManager = DriveAuthManager(appContext)
    val driveClient: DriveAppDataClient = DriveAppDataClient()
    val backupStorage: VaultBackupStorage = VaultBackupStorage(appContext)

    val keyCoordinator: VaultKeyCoordinator = VaultKeyCoordinator(
        appContext = appContext,
        preferences = preferences,
        keystoreManager = keystoreManager,
        blockStoreKeyBackup = blockStoreKeyBackup,
        sessionManager = sessionManager
    )

    val vaultRepository: VaultRepository = VaultRepository(
        context = appContext,
        dao = database.vaultEntryDao(),
        preferences = preferences,
        backupStorage = backupStorage,
        driveClient = driveClient,
        blockStoreKeyBackup = blockStoreKeyBackup
    )
}
