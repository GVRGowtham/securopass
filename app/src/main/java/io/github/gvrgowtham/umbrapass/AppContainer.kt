package io.github.gvrgowtham.umbrapass

import android.content.Context
import io.github.gvrgowtham.umbrapass.data.VaultRepository
import io.github.gvrgowtham.umbrapass.data.local.AppPreferences
import io.github.gvrgowtham.umbrapass.data.local.UmbraDatabase
import io.github.gvrgowtham.umbrapass.data.sync.BlockStoreKeyBackup
import io.github.gvrgowtham.umbrapass.data.sync.DriveAppDataClient
import io.github.gvrgowtham.umbrapass.data.sync.DriveAuthManager
import io.github.gvrgowtham.umbrapass.data.sync.VaultBackupStorage
import io.github.gvrgowtham.umbrapass.security.KeystoreBiometricKeyManager
import io.github.gvrgowtham.umbrapass.security.SecureClipboard
import io.github.gvrgowtham.umbrapass.security.UnlockSessionManager
import io.github.gvrgowtham.umbrapass.security.VaultKeyCoordinator

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: UmbraDatabase = UmbraDatabase.build(appContext)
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
