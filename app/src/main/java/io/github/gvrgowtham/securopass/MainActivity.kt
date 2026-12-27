package io.github.gvrgowtham.securopass

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.WindowManager
import android.view.autofill.AutofillManager
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.HealthAndSafety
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
import io.github.gvrgowtham.securopass.data.transfer.PasswordCsvCodec
import io.github.gvrgowtham.securopass.security.TransferKeyQrCodec
import io.github.gvrgowtham.securopass.security.VaultCrypto
import io.github.gvrgowtham.securopass.ui.EditorPrefill
import io.github.gvrgowtham.securopass.ui.MainTab
import io.github.gvrgowtham.securopass.ui.SecuroViewModel
import io.github.gvrgowtham.securopass.ui.TabNavigationStack
import io.github.gvrgowtham.securopass.ui.screens.CompletedCsvImportUi
import io.github.gvrgowtham.securopass.ui.screens.EntryDetailSheet
import io.github.gvrgowtham.securopass.ui.screens.EntryEditorScreen
import io.github.gvrgowtham.securopass.ui.screens.PendingCsvImportUi
import io.github.gvrgowtham.securopass.ui.screens.SettingsScreen
import io.github.gvrgowtham.securopass.ui.screens.VaultHealthScreen
import io.github.gvrgowtham.securopass.ui.screens.VaultListScreen
import io.github.gvrgowtham.securopass.ui.theme.SecuroPassTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class PendingDriveAction { CONNECT, BACKUP, RESTORE, REPLACE_CLOUD, DELETE_CLOUD }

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
                val totalEntryCount by vm.totalEntryCount.collectAsStateWithLifecycle()
                val settings by vm.settings.collectAsStateWithLifecycle()
                val sessionState by vm.sessionState.collectAsStateWithLifecycle()
                val activeEntry by vm.activeDecryptedEntry.collectAsStateWithLifecycle()
                val healthReport by vm.healthReport.collectAsStateWithLifecycle()
                val e2eeStatus by vm.e2eeStatus.collectAsStateWithLifecycle()
                val transferKeyPayload by vm.transferKeyPayload.collectAsStateWithLifecycle()
                val driveKeyMismatchPending by vm.driveKeyMismatchPending.collectAsStateWithLifecycle()

                var tabStack by remember { mutableStateOf(TabNavigationStack()) }
                val selectedTab = tabStack.current
                var showEditor by remember { mutableStateOf(false) }
                var editingExisting by remember { mutableStateOf(false) }
                var pendingDriveAction by remember { mutableStateOf<PendingDriveAction?>(null) }
                var pendingCsvImport by remember { mutableStateOf<PendingCsvImportUi?>(null) }
                var completedCsvImport by remember { mutableStateOf<CompletedCsvImportUi?>(null) }

                BackHandler(enabled = !showEditor && tabStack.canPopBack) {
                    tabStack = tabStack.popBack() ?: tabStack
                }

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
                    val (promptTitle, promptSub) = when (action) {
                        PendingDriveAction.DELETE_CLOUD ->
                            "Delete Drive cloud backup" to "Verify fingerprint to permanently delete your cloud backup"
                        PendingDriveAction.REPLACE_CLOUD ->
                            "Replace Drive cloud backup" to "Verify fingerprint to encrypt and overwrite cloud backup"
                        else ->
                            "Verify fingerprint for Drive sync" to "Required to encrypt or decrypt your Drive backup"
                    }
                    container.keyCoordinator.requireUnlockedDek(
                        activity = this@MainActivity,
                        scope = scope,
                        title = promptTitle,
                        subtitle = promptSub,
                        startSession = false,
                        onUnlocked = { dek ->
                            when (action) {
                                PendingDriveAction.CONNECT -> vm.onDriveAuthorized(accessToken, dek)
                                PendingDriveAction.BACKUP -> vm.backupNow(accessToken, dek)
                                PendingDriveAction.RESTORE -> vm.restoreFromDrive(accessToken, dek)
                                PendingDriveAction.REPLACE_CLOUD -> vm.replaceCloudBackupAndConnect(accessToken, dek)
                                PendingDriveAction.DELETE_CLOUD -> vm.deleteCloudBackup(accessToken)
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

                val csvImportLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri == null) return@rememberLauncherForActivityResult
                    scope.launch {
                        runCatching {
                            val fileName = resolveDisplayName(uri) ?: "passwords.csv"
                            val rawCsv = withContext(Dispatchers.IO) {
                                readBoundedText(uri, maxBytes = 10 * 1024 * 1024)
                            }
                            val parsed = withContext(Dispatchers.Default) {
                                PasswordCsvCodec.parseCsv(rawCsv)
                            }
                            if (parsed.entries.isEmpty()) {
                                error("No valid password rows found in \"$fileName\".")
                            }
                            completedCsvImport = null
                            pendingCsvImport = PendingCsvImportUi(
                                uri = uri,
                                fileName = fileName,
                                parsed = parsed
                            )
                        }.onFailure { err ->
                            vm.emitMessage(err.localizedMessage ?: "Could not read CSV file")
                        }
                    }
                }

                val csvExportLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("text/csv")
                ) { uri ->
                    if (uri == null) return@rememberLauncherForActivityResult
                    container.keyCoordinator.requireUnlockedDek(
                        activity = this@MainActivity,
                        scope = scope,
                        title = "Export passwords to CSV",
                        subtitle = "Verify fingerprint to export unencrypted CSV",
                        startSession = false,
                        onUnlocked = { dek ->
                            val result = vm.exportVaultToCsv(dek)
                            result.onSuccess { (csvContent, count) ->
                                runCatching {
                                    withContext(Dispatchers.IO) {
                                        contentResolver.openOutputStream(uri)?.use { out ->
                                            out.write(csvContent.toByteArray(Charsets.UTF_8))
                                        } ?: error("Unable to open destination file")
                                    }
                                    vm.emitMessage("Exported $count passwords to CSV — delete the file after moving")
                                }.onFailure { err ->
                                    runCatching { DocumentsContract.deleteDocument(contentResolver, uri) }
                                    vm.emitMessage("Export write failed: ${err.localizedMessage ?: "unknown error"}")
                                }
                            }.onFailure {
                                runCatching { DocumentsContract.deleteDocument(contentResolver, uri) }
                            }
                        },
                        onError = { err ->
                            runCatching { DocumentsContract.deleteDocument(contentResolver, uri) }
                            vm.emitMessage(err)
                        }
                    )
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
                            if (selectedTab == MainTab.HEALTH) {
                                vm.clearActiveDecryptedEntry()
                            }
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
                                    if (selectedTab == MainTab.HEALTH) {
                                        vm.clearActiveDecryptedEntry()
                                    }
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
                                    onClick = { tabStack = tabStack.navigateTo(MainTab.PASSWORDS) },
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
                                    selected = selectedTab == MainTab.HEALTH,
                                    onClick = { tabStack = tabStack.navigateTo(MainTab.HEALTH) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selectedTab == MainTab.HEALTH) Icons.Rounded.HealthAndSafety else Icons.Outlined.HealthAndSafety,
                                            contentDescription = "Health"
                                        )
                                    },
                                    label = { Text("Health") },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    )
                                )
                                NavigationBarItem(
                                    selected = selectedTab == MainTab.SETTINGS,
                                    onClick = { tabStack = tabStack.navigateTo(MainTab.SETTINGS) },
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
                                    onOpenSettings = { tabStack = tabStack.navigateTo(MainTab.SETTINGS) },
                                    onEnableAutofill = ::openSystemAutofillSettings
                                )

                                MainTab.HEALTH -> VaultHealthScreen(
                                    totalEntryCount = totalEntryCount,
                                    report = healthReport,
                                    sessionState = sessionState,
                                    onRunHealthCheck = {
                                        container.keyCoordinator.requireUnlockedDek(
                                            activity = this@MainActivity,
                                            scope = scope,
                                            title = "Run Password Health Check",
                                            subtitle = "Verify fingerprint to audit passwords locally",
                                            onUnlocked = { dek ->
                                                vm.runHealthCheck(dek)
                                            },
                                            onError = { vm.emitMessage(it) }
                                        )
                                    },
                                    onFixEntryClick = { entryId, entryTitle ->
                                        container.keyCoordinator.requireUnlockedDek(
                                            activity = this@MainActivity,
                                            scope = scope,
                                            title = "Update $entryTitle",
                                            subtitle = "Verify fingerprint to edit this password",
                                            onUnlocked = { dek ->
                                                val decrypted = vm.loadDecryptedEntry(entryId, dek)
                                                if (decrypted != null) {
                                                    editingExisting = true
                                                    pendingAutofillPrefill = null
                                                    showEditor = true
                                                } else {
                                                    vm.emitMessage("Entry no longer exists")
                                                }
                                            },
                                            onError = { vm.emitMessage(it) }
                                        )
                                    },
                                    onAddClick = {
                                        tabStack = tabStack.navigateTo(MainTab.PASSWORDS)
                                        editingExisting = false
                                        pendingAutofillPrefill = null
                                        showEditor = true
                                    },
                                    onLockNow = vm::lockNow
                                )

                                MainTab.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    sessionState = sessionState,
                                    e2eeStatus = e2eeStatus,
                                    isAutofillEnabled = isAutofillEnabled,
                                    vaultEntryCount = totalEntryCount,
                                    transferKeyPayload = transferKeyPayload,
                                    driveKeyMismatchPending = driveKeyMismatchPending,
                                    pendingCsvImport = pendingCsvImport,
                                    completedCsvImport = completedCsvImport,
                                    onConnectDrive = { launchDriveFlow(PendingDriveAction.CONNECT) },
                                    onDisconnectDrive = vm::disconnectDrive,
                                    onDeleteCloudBackup = { launchDriveFlow(PendingDriveAction.DELETE_CLOUD) },
                                    onBackupNow = { launchDriveFlow(PendingDriveAction.BACKUP) },
                                    onRestoreFromDrive = { launchDriveFlow(PendingDriveAction.RESTORE) },
                                    onReplaceCloudBackup = { launchDriveFlow(PendingDriveAction.REPLACE_CLOUD) },
                                    onDismissDriveKeyMismatch = vm::dismissDriveKeyMismatch,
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
                                    onPickCsvFile = {
                                        csvImportLauncher.launch(
                                            arrayOf(
                                                "text/csv",
                                                "text/comma-separated-values",
                                                "application/csv",
                                                "text/plain",
                                                "*/*"
                                            )
                                        )
                                    },
                                    onConfirmCsvImport = { pending, strategy ->
                                        container.keyCoordinator.requireUnlockedDek(
                                            activity = this@MainActivity,
                                            scope = scope,
                                            title = "Import ${pending.parsed.entries.size} passwords",
                                            subtitle = "Verify fingerprint to encrypt and save imported passwords",
                                            startSession = false,
                                            onUnlocked = { dek ->
                                                vm.importCsvEntries(pending.parsed.entries, strategy, dek)
                                                    .onSuccess { summary ->
                                                        pendingCsvImport = null
                                                        completedCsvImport = CompletedCsvImportUi(
                                                            uri = pending.uri,
                                                            fileName = pending.fileName,
                                                            summary = summary,
                                                            csvDeleted = false
                                                        )
                                                    }
                                            },
                                            onError = { vm.emitMessage(it) }
                                        )
                                    },
                                    onDeleteImportedCsv = { uri ->
                                        val deleted = runCatching {
                                            DocumentsContract.deleteDocument(contentResolver, uri)
                                        }.getOrDefault(false)
                                        if (deleted) {
                                            completedCsvImport = completedCsvImport?.copy(csvDeleted = true)
                                            vm.emitMessage("Plaintext CSV deleted")
                                        } else {
                                            vm.emitMessage("Please delete the CSV file manually from your Files / Downloads app")
                                        }
                                    },
                                    onResetCsvImportState = {
                                        pendingCsvImport = null
                                        completedCsvImport = null
                                    },
                                    onExportCsv = {
                                        val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                                        csvExportLauncher.launch("securopass-export-$dateStamp.csv")
                                    },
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

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    private fun readBoundedText(uri: Uri, maxBytes: Int): String {
        val stream = contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open the selected file.")
        return stream.use { input ->
            val buffer = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(chunk)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw IllegalArgumentException("Selected file is too large (max ${maxBytes / (1024 * 1024)} MB).")
                }
                buffer.write(chunk, 0, read)
            }
            buffer.toByteArray().toString(Charsets.UTF_8)
        }
    }
}
