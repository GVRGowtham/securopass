package io.github.gvrgowtham.securopass

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.gvrgowtham.securopass.autofill.SecuroAutofillService
import io.github.gvrgowtham.securopass.data.sync.DriveAuthResult
import io.github.gvrgowtham.securopass.security.TransferKeyQrCodec
import io.github.gvrgowtham.securopass.security.VaultCrypto
import io.github.gvrgowtham.securopass.ui.EditorPrefill
import io.github.gvrgowtham.securopass.ui.SecuroViewModel
import io.github.gvrgowtham.securopass.ui.screens.EntryDetailScreen
import io.github.gvrgowtham.securopass.ui.screens.EntryEditorScreen
import io.github.gvrgowtham.securopass.ui.screens.SettingsScreen
import io.github.gvrgowtham.securopass.ui.screens.VaultListScreen
import io.github.gvrgowtham.securopass.ui.theme.SecuroPassTheme
import kotlinx.coroutines.launch

private object Routes {
    const val LIST = "list"
    const val DETAIL = "detail"
    const val EDITOR = "editor"
    const val SETTINGS = "settings"
}

private enum class PendingDriveAction { CONNECT, BACKUP, RESTORE }

class MainActivity : FragmentActivity() {

    private var pendingAutofillPrefill by mutableStateOf<EditorPrefill?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Block screenshots and hide screen contents in Android Recents switcher
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        extractAutofillPrefill(intent)

        val container = (application as SecuroPassApp).container

        setContent {
            SecuroPassTheme {
                val vm: SecuroViewModel = viewModel(factory = SecuroViewModel.factory(container))
                val navController = rememberNavController()
                val snackbarHostState = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()

                val listUiState by vm.listUiState.collectAsStateWithLifecycle()
                val settings by vm.settings.collectAsStateWithLifecycle()
                val sessionState by vm.sessionState.collectAsStateWithLifecycle()
                val activeEntry by vm.activeDecryptedEntry.collectAsStateWithLifecycle()
                val e2eeStatus by vm.e2eeStatus.collectAsStateWithLifecycle()
                val transferKeyPayload by vm.transferKeyPayload.collectAsStateWithLifecycle()

                var editingExisting by remember { mutableStateOf(false) }
                var pendingDriveAction by remember { mutableStateOf<PendingDriveAction?>(null) }

                fun executeDriveAction(action: PendingDriveAction, accessToken: String) {
                    container.keyCoordinator.requireUnlockedDek(
                        activity = this@MainActivity,
                        scope = scope,
                        title = "Verify fingerprint for Drive sync",
                        subtitle = "Required to encrypt or decrypt your opaque Drive backup",
                        onUnlocked = { dek ->
                            when (action) {
                                PendingDriveAction.CONNECT -> vm.onDriveAuthorized(accessToken, dek)
                                PendingDriveAction.BACKUP -> vm.backupNow(accessToken, dek)
                                PendingDriveAction.RESTORE -> vm.restoreFromDrive(accessToken, dek)
                            }
                        },
                        onError = { vm.emitMessage(it) }
                    )
                }

                val driveResolutionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    val action = pendingDriveAction
                    pendingDriveAction = null
                    if (result.resultCode == Activity.RESULT_OK && action != null) {
                        val token = container.driveAuthManager.extractTokenFromActivityResult(result.data)
                        if (!token.isNullOrBlank()) {
                            executeDriveAction(action, token)
                        } else {
                            vm.emitMessage("Could not obtain Google Drive access token")
                        }
                    } else {
                        vm.emitMessage("Google Drive authorization canceled")
                    }
                }

                fun launchDriveFlow(action: PendingDriveAction) {
                    scope.launch {
                        when (val auth = vm.authorizeDrive()) {
                            is DriveAuthResult.Authorized -> executeDriveAction(action, auth.accessToken)
                            is DriveAuthResult.ResolutionRequired -> {
                                pendingDriveAction = action
                                driveResolutionLauncher.launch(
                                    IntentSenderRequest.Builder(auth.pendingIntent.intentSender).build()
                                )
                            }
                            is DriveAuthResult.Failed -> vm.emitMessage(auth.message)
                        }
                    }
                }

                LaunchedEffect(Unit) {
                    vm.messages.collect { message ->
                        snackbarHostState.showSnackbar(message)
                    }
                }

                // If Android Autofill sent a Save-on-submit intent while locked, open Editor directly
                LaunchedEffect(pendingAutofillPrefill) {
                    if (pendingAutofillPrefill != null) {
                        editingExisting = false
                        navController.navigate(Routes.EDITOR)
                    }
                }

                // Pop detail screen automatically if the 5-minute session expires
                LaunchedEffect(activeEntry) {
                    if (activeEntry == null && navController.currentDestination?.route == Routes.DETAIL) {
                        navController.popBackStack()
                    }
                }

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) }
                ) { outerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = outerPadding.calculateBottomPadding())
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = Routes.LIST
                        ) {
                            composable(Routes.LIST) {
                                VaultListScreen(
                                    uiState = listUiState,
                                    settings = settings,
                                    sessionState = sessionState,
                                    onSearchChange = vm::updateSearchQuery,
                                    onSelectCategory = vm::selectCategory,
                                    onEntryClick = { summary ->
                                        container.keyCoordinator.requireUnlockedDek(
                                            activity = this@MainActivity,
                                            scope = scope,
                                            title = "Unlock ${summary.title}",
                                            subtitle = "Fingerprint stays unlocked for your session window",
                                            onUnlocked = { dek ->
                                                val decrypted = vm.loadDecryptedEntry(summary.id, dek)
                                                if (decrypted != null) {
                                                    navController.navigate(Routes.DETAIL)
                                                } else {
                                                    vm.emitMessage("Entry no longer exists")
                                                }
                                            },
                                            onError = { vm.emitMessage(it) }
                                        )
                                    },
                                    onToggleFavorite = vm::toggleFavorite,
                                    onAddClick = {
                                        editingExisting = false
                                        pendingAutofillPrefill = null
                                        navController.navigate(Routes.EDITOR)
                                    },
                                    onLockNow = vm::lockNow,
                                    onOpenSettings = { navController.navigate(Routes.SETTINGS) }
                                )
                            }

                            composable(Routes.DETAIL) {
                                val entry = activeEntry
                                if (entry != null) {
                                    EntryDetailScreen(
                                        entry = entry,
                                        onBack = {
                                            vm.clearActiveDecryptedEntry()
                                            navController.popBackStack()
                                        },
                                        onEdit = {
                                            editingExisting = true
                                            navController.navigate(Routes.EDITOR)
                                        },
                                        onDelete = {
                                            container.keyCoordinator.requireUnlockedDek(
                                                activity = this@MainActivity,
                                                scope = scope,
                                                title = "Confirm delete",
                                                subtitle = "Verify fingerprint to delete and update Drive backup",
                                                onUnlocked = { dek ->
                                                    vm.deleteEntry(entry.id, dek)
                                                    navController.popBackStack()
                                                },
                                                onError = { vm.emitMessage(it) }
                                            )
                                        },
                                        onCopy = vm::copySecret,
                                        onLockNow = {
                                            vm.lockNow()
                                            navController.popBackStack()
                                        }
                                    )
                                }
                            }

                            composable(Routes.EDITOR) {
                                EntryEditorScreen(
                                    existing = if (editingExisting) activeEntry else null,
                                    prefill = if (!editingExisting) pendingAutofillPrefill else null,
                                    onBack = {
                                        pendingAutofillPrefill = null
                                        navController.popBackStack()
                                    },
                                    onSave = { id, title, category, username, password, url, domain, pkg, notes, fav ->
                                        container.keyCoordinator.requireUnlockedDek(
                                            activity = this@MainActivity,
                                            scope = scope,
                                            title = "Save to SecuroPass",
                                            subtitle = "Verify fingerprint to encrypt and back up",
                                            onUnlocked = { dek ->
                                                vm.saveEntry(
                                                    dek = dek,
                                                    id = id,
                                                    title = title,
                                                    category = category,
                                                    username = username,
                                                    password = password,
                                                    url = url,
                                                    websiteDomain = domain,
                                                    appPackageName = pkg,
                                                    notes = notes,
                                                    isFavorite = fav
                                                )
                                                pendingAutofillPrefill = null
                                                navController.popBackStack()
                                            },
                                            onError = { vm.emitMessage(it) }
                                        )
                                    }
                                )
                            }

                            composable(Routes.SETTINGS) {
                                SettingsScreen(
                                    settings = settings,
                                    e2eeStatus = e2eeStatus,
                                    transferKeyPayload = transferKeyPayload,
                                    onBack = { navController.popBackStack() },
                                    onRefreshE2eeStatus = vm::refreshE2eeStatus,
                                    onConnectDrive = { launchDriveFlow(PendingDriveAction.CONNECT) },
                                    onDisconnectDrive = vm::disconnectDrive,
                                    onBackupNow = { launchDriveFlow(PendingDriveAction.BACKUP) },
                                    onRestoreFromDrive = { launchDriveFlow(PendingDriveAction.RESTORE) },
                                    onShowTransferKeyQr = {
                                        container.keyCoordinator.requireUnlockedDek(
                                            activity = this@MainActivity,
                                            scope = scope,
                                            title = "Reveal Transfer Key QR",
                                            subtitle = "Verify fingerprint to display your vault key QR",
                                            onUnlocked = { dek -> vm.revealTransferKey(dek) },
                                            onError = { vm.emitMessage(it) }
                                        )
                                    },
                                    onDismissTransferKeyQr = vm::dismissTransferKey,
                                    onImportTransferKeyPayload = { payload ->
                                        TransferKeyQrCodec.decode(payload).fold(
                                            onSuccess = { importedDek ->
                                                container.keyCoordinator.importTransferKeyDek(
                                                    activity = this@MainActivity,
                                                    scope = scope,
                                                    importedDek = importedDek,
                                                    onImported = { _ ->
                                                        VaultCrypto.wipe(importedDek)
                                                        vm.refreshE2eeStatus()
                                                        vm.emitMessage("Transfer key imported! Tap Restore to pull your Drive backup.")
                                                    },
                                                    onError = { err ->
                                                        VaultCrypto.wipe(importedDek)
                                                        vm.emitMessage(err)
                                                    }
                                                )
                                            },
                                            onFailure = { err ->
                                                vm.emitMessage("Invalid Transfer Key QR: ${err.localizedMessage}")
                                            }
                                        )
                                    },
                                    onCopyTransferKey = { uri -> vm.copySecret("Transfer Key", uri) },
                                    onSelectUnlockTimeout = vm::setUnlockTimeout,
                                    onSelectClipboardClear = vm::setClipboardClearSeconds
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractAutofillPrefill(intent)
    }

    private fun extractAutofillPrefill(intent: Intent?) {
        if (intent == null) return
        val password = intent.getStringExtra(SecuroAutofillService.EXTRA_PREFILL_PASSWORD)
        if (!password.isNullOrBlank()) {
            pendingAutofillPrefill = EditorPrefill(
                title = intent.getStringExtra(SecuroAutofillService.EXTRA_PREFILL_TITLE).orEmpty(),
                username = intent.getStringExtra(SecuroAutofillService.EXTRA_PREFILL_USERNAME).orEmpty(),
                password = password,
                domain = intent.getStringExtra(SecuroAutofillService.EXTRA_PREFILL_DOMAIN).orEmpty(),
                appPackageName = intent.getStringExtra(SecuroAutofillService.EXTRA_PREFILL_PACKAGE).orEmpty()
            )
            intent.removeExtra(SecuroAutofillService.EXTRA_PREFILL_PASSWORD)
        }
    }
}
