package io.github.gvrgowtham.securopass

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.view.autofill.AutofillManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.gvrgowtham.securopass.autofill.SecuroAutofillService
import io.github.gvrgowtham.securopass.data.sync.DriveAuthResult
import io.github.gvrgowtham.securopass.security.TransferKeyQrCodec
import io.github.gvrgowtham.securopass.security.VaultCrypto
import io.github.gvrgowtham.securopass.ui.EditorPrefill
import io.github.gvrgowtham.securopass.ui.SecuroViewModel
import io.github.gvrgowtham.securopass.ui.screens.EntryDetailSheet
import io.github.gvrgowtham.securopass.ui.screens.EntryEditorScreen
import io.github.gvrgowtham.securopass.ui.screens.SettingsScreen
import io.github.gvrgowtham.securopass.ui.screens.VaultListScreen
import io.github.gvrgowtham.securopass.ui.theme.SecuroPassTheme
import kotlinx.coroutines.launch

private enum class MainTab { PASSWORDS, SETTINGS }
private enum class PendingDriveAction { CONNECT, BACKUP, RESTORE }

class MainActivity : FragmentActivity() {

    private var pendingAutofillPrefill by mutableStateOf<EditorPrefill?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        extractAutofillPrefill(intent)

        val container = (application as SecuroPassApp).container

        setContent {
            SecuroPassTheme {
                val vm: SecuroViewModel = viewModel(factory = SecuroViewModel.factory(container))
                val snackbarHostState = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()
                val lifecycleOwner = LocalLifecycleOwner.current

                val listUiState by vm.listUiState.collectAsStateWithLifecycle()
                val settings by vm.settings.collectAsStateWithLifecycle()
                val sessionState by vm.sessionState.collectAsStateWithLifecycle()
                val activeEntry by vm.activeDecryptedEntry.collectAsStateWithLifecycle()
                val e2eeStatus by vm.e2eeStatus.collectAsStateWithLifecycle()
                val transferKeyPayload by vm.transferKeyPayload.collectAsStateWithLifecycle()

                var selectedTab by remember { mutableStateOf(MainTab.PASSWORDS) }
                var showEditor by remember { mutableStateOf(false) }
                var editingExisting by remember { mutableStateOf(false) }
                var pendingDriveAction by remember { mutableStateOf<PendingDriveAction?>(null) }

                val autofillManager = remember { getSystemService(AutofillManager::class.java) }
                var isAutofillEnabled by remember {
                    mutableStateOf(autofillManager?.hasEnabledAutofillServices() == true)
                }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            isAutofillEnabled = autofillManager?.hasEnabledAutofillServices() == true
                            vm.refreshE2eeStatus()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                fun executeDriveAction(action: PendingDriveAction, accessToken: String) {
                    container.keyCoordinator.requireUnlockedDek(
                        activity = this@MainActivity,
                        scope = scope,
                        title = "Verify fingerprint for Drive sync",
                        subtitle = "Required to encrypt or decrypt your Drive backup",
                        startSession = false,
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

                fun openSystemAutofillSettings() {
                    val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    runCatching { startActivity(intent) }
                }

                LaunchedEffect(Unit) {
                    vm.messages.collect { message ->
                        snackbarHostState.showSnackbar(message)
                    }
                }

                LaunchedEffect(pendingAutofillPrefill) {
                    if (pendingAutofillPrefill != null) {
                        editingExisting = false
                        showEditor = true
                    }
                }

                if (showEditor) {
                    EntryEditorScreen(
                        existing = if (editingExisting) activeEntry else null,
                        prefill = if (!editingExisting) pendingAutofillPrefill else null,
                        onBack = {
                            pendingAutofillPrefill = null
                            showEditor = false
                        },
                        onSave = { id, title, category, username, loginIdType, password, url, domain, pkg, notes, fav ->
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
                                        loginIdType = loginIdType,
                                        password = password,
                                        url = url,
                                        websiteDomain = domain,
                                        appPackageName = pkg,
                                        notes = notes,
                                        isFavorite = fav
                                    )
                                    pendingAutofillPrefill = null
                                    showEditor = false
                                },
                                onError = { vm.emitMessage(it) }
                            )
                        }
                    )
                } else {
                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        floatingActionButton = {
                            if (selectedTab == MainTab.PASSWORDS && listUiState.entries.isNotEmpty()) {
                                ExtendedFloatingActionButton(
                                    onClick = {
                                        editingExisting = false
                                        pendingAutofillPrefill = null
                                        showEditor = true
                                    },
                                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                                    text = { Text("Add", fontWeight = FontWeight.SemiBold) },
                                    shape = RoundedCornerShape(16.dp),
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        },
                        bottomBar = {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp
                            ) {
                                NavigationBarItem(
                                    selected = selectedTab == MainTab.PASSWORDS,
                                    onClick = { selectedTab = MainTab.PASSWORDS },
                                    icon = {
                                        Icon(
                                            imageVector = if (selectedTab == MainTab.PASSWORDS) Icons.Rounded.Key else Icons.Outlined.Key,
                                            contentDescription = "Passwords"
                                        )
                                    },
                                    label = { Text("Passwords") },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    )
                                )
                                NavigationBarItem(
                                    selected = selectedTab == MainTab.SETTINGS,
                                    onClick = { selectedTab = MainTab.SETTINGS },
                                    icon = {
                                        Icon(
                                            imageVector = if (selectedTab == MainTab.SETTINGS) Icons.Rounded.Tune else Icons.Outlined.Tune,
                                            contentDescription = "Settings"
                                        )
                                    },
                                    label = { Text("Settings") },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    )
                                )
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            when (selectedTab) {
                                MainTab.PASSWORDS -> VaultListScreen(
                                    uiState = listUiState,
                                    settings = settings,
                                    sessionState = sessionState,
                                    isAutofillEnabled = isAutofillEnabled,
                                    onSearchChange = vm::updateSearchQuery,
                                    onSelectCategory = vm::selectCategory,
                                    onEntryClick = { summary ->
                                        container.keyCoordinator.requireUnlockedDek(
                                            activity = this@MainActivity,
                                            scope = scope,
                                            title = "Unlock ${summary.title}",
                                            subtitle = "Verify fingerprint to view credentials",
                                            onUnlocked = { dek ->
                                                val decrypted = vm.loadDecryptedEntry(summary.id, dek)
                                                if (decrypted == null) {
                                                    vm.emitMessage("Entry no longer exists")
                                                }
                                            },
                                            onError = { vm.emitMessage(it) }
                                        )
                                    },
                                    onQuickCopyClick = { summary ->
                                        container.keyCoordinator.requireUnlockedDek(
                                            activity = this@MainActivity,
                                            scope = scope,
                                            title = "Copy ${summary.title}",
                                            subtitle = "Verify fingerprint to copy password",
                                            onUnlocked = { dek ->
                                                vm.quickCopyPassword(summary.id, dek)
                                            },
                                            onError = { vm.emitMessage(it) }
                                        )
                                    },
                                    onAddClick = {
                                        editingExisting = false
                                        pendingAutofillPrefill = null
                                        showEditor = true
                                    },
                                    onLockNow = vm::lockNow,
                                    onOpenSettings = { selectedTab = MainTab.SETTINGS },
                                    onEnableAutofill = ::openSystemAutofillSettings
                                )

                                MainTab.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    sessionState = sessionState,
                                    e2eeStatus = e2eeStatus,
                                    isAutofillEnabled = isAutofillEnabled,
                                    transferKeyPayload = transferKeyPayload,
                                    onConnectDrive = { launchDriveFlow(PendingDriveAction.CONNECT) },
                                    onDisconnectDrive = vm::disconnectDrive,
                                    onBackupNow = { launchDriveFlow(PendingDriveAction.BACKUP) },
                                    onRestoreFromDrive = { launchDriveFlow(PendingDriveAction.RESTORE) },
                                    onShowTransferKeyQr = {
                                        container.keyCoordinator.requireUnlockedDek(
                                            activity = this@MainActivity,
                                            scope = scope,
                                            title = "Reveal Transfer Key QR",
                                            subtitle = "Verify fingerprint to display your key QR",
                                            startSession = false,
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
                                                        vm.emitMessage("Key imported! Tap Google Drive → Restore to pull your backup.")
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
                                    onSelectClipboardClear = vm::setClipboardClearSeconds,
                                    onLockNow = vm::lockNow
                                )
                            }
                        }

                        // Modal Bottom Sheet for viewing & copying a decrypted password
                        val entry = activeEntry
                        if (entry != null && selectedTab == MainTab.PASSWORDS) {
                            EntryDetailSheet(
                                entry = entry,
                                onDismiss = vm::clearActiveDecryptedEntry,
                                onEdit = {
                                    editingExisting = true
                                    showEditor = true
                                },
                                onDelete = {
                                    container.keyCoordinator.requireUnlockedDek(
                                        activity = this@MainActivity,
                                        scope = scope,
                                        title = "Confirm delete",
                                        subtitle = "Verify fingerprint to delete password",
                                        onUnlocked = { dek -> vm.deleteEntry(entry.id, dek) },
                                        onError = { vm.emitMessage(it) }
                                    )
                                },
                                onToggleFavorite = { vm.toggleFavoriteById(entry.id, !entry.isFavorite) },
                                onCopy = vm::copySecret
                            )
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
