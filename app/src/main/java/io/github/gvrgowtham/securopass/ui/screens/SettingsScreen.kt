package io.github.gvrgowtham.securopass.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPasteOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.gvrgowtham.securopass.BuildConfig
import io.github.gvrgowtham.securopass.data.local.DriveSyncState
import io.github.gvrgowtham.securopass.data.local.UserSettings
import io.github.gvrgowtham.securopass.data.sync.E2eeKeyBackupStatus
import io.github.gvrgowtham.securopass.data.transfer.CsvDuplicateStrategy
import io.github.gvrgowtham.securopass.data.transfer.CsvImportSummary
import io.github.gvrgowtham.securopass.data.transfer.CsvParseResult
import io.github.gvrgowtham.securopass.security.QrBitmapGenerator
import io.github.gvrgowtham.securopass.security.UnlockSessionManager
import io.github.gvrgowtham.securopass.security.UnlockSessionState
import io.github.gvrgowtham.securopass.ui.components.ActiveUnlockSessionBanner
import io.github.gvrgowtham.securopass.ui.components.InsetDivider
import io.github.gvrgowtham.securopass.ui.components.InsetGroupCard
import io.github.gvrgowtham.securopass.ui.components.SectionLabel
import io.github.gvrgowtham.securopass.ui.components.StatusPill
import io.github.gvrgowtham.securopass.ui.theme.LocalSecuroColors
import io.github.gvrgowtham.securopass.ui.theme.SecuroAmber
import io.github.gvrgowtham.securopass.ui.theme.SecuroCrimson
import io.github.gvrgowtham.securopass.ui.theme.SecuroEmerald
import java.text.DateFormat
import java.util.Date

data class PendingCsvImportUi(
    val uri: Uri,
    val fileName: String,
    val parsed: CsvParseResult
)

data class CompletedCsvImportUi(
    val uri: Uri,
    val fileName: String,
    val summary: CsvImportSummary,
    val csvDeleted: Boolean = false
)

private enum class SettingsSheet {
    DRIVE_ACTIONS,
    CLOUD_KEY_INFO,
    TRANSFER_QR_ACTIONS,
    TIMEOUT_PICKER,
    CLIPBOARD_PICKER,
    IMPORT_CSV,
    EXPORT_CSV,
    HOW_IT_WORKS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    sessionState: UnlockSessionState,
    e2eeStatus: E2eeKeyBackupStatus,
    isAutofillEnabled: Boolean,
    vaultEntryCount: Int,
    transferKeyPayload: String?,
    driveKeyMismatchPending: Boolean,
    pendingCsvImport: PendingCsvImportUi?,
    completedCsvImport: CompletedCsvImportUi?,
    onConnectDrive: () -> Unit,
    onDisconnectDrive: () -> Unit,
    onDeleteCloudBackup: () -> Unit,
    onBackupNow: () -> Unit,
    onRestoreFromDrive: () -> Unit,
    onReplaceCloudBackup: () -> Unit,
    onDismissDriveKeyMismatch: () -> Unit,
    onShowTransferKeyQr: () -> Unit,
    onDismissTransferKeyQr: () -> Unit,
    onImportTransferKeyPayload: (String) -> Unit,
    onCopyTransferKey: (String) -> Unit,
    onPickCsvFile: () -> Unit,
    onConfirmCsvImport: (PendingCsvImportUi, CsvDuplicateStrategy) -> Unit,
    onDeleteImportedCsv: (Uri) -> Unit,
    onResetCsvImportState: () -> Unit,
    onExportCsv: () -> Unit,
    onSelectUnlockTimeout: (Long) -> Unit,
    onSelectClipboardClear: (Int) -> Unit,
    onLockNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LocalSecuroColors.current
    var activeSheet by remember { mutableStateOf<SettingsSheet?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showDeleteCloudConfirm by remember { mutableStateOf(false) }
    var duplicateStrategy by remember(pendingCsvImport?.uri) {
        mutableStateOf(CsvDuplicateStrategy.SKIP)
    }

    if (driveKeyMismatchPending) {
        AlertDialog(
            onDismissRequest = onDismissDriveKeyMismatch,
            title = { Text("Different encryption key on Drive") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Your Google Drive already contains an encrypted SecuroPass backup from another device or install. Auto-backup is paused so your existing cloud backup isn't overwritten.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Scan your Transfer Key QR from your previous phone to decrypt and restore it, or replace the cloud backup to start fresh with this device's key.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissDriveKeyMismatch()
                        showImportDialog = true
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Import Transfer Key QR")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = onDismissDriveKeyMismatch) {
                        Text("Cancel")
                    }
                    TextButton(
                        onClick = {
                            onDismissDriveKeyMismatch()
                            onReplaceCloudBackup()
                        }
                    ) {
                        Text("Replace backup", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        )
    }

    if (showDeleteCloudConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteCloudConfirm = false },
            title = { Text("Delete cloud backup?") },
            text = {
                Text(
                    text = "This permanently deletes your encrypted backup file (securopass_vault.bin) from Google Drive and turns off Drive syncing. All passwords stored locally on this phone will remain untouched.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteCloudConfirm = false
                        onDeleteCloudBackup()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Delete backup")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteCloudConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Transfer Key QR Display Dialog (biometric-gated)
    if (transferKeyPayload != null) {
        val qrBitmap = remember(transferKeyPayload) {
            QrBitmapGenerator.generate(transferKeyPayload, 560)
        }
        AlertDialog(
            onDismissRequest = onDismissTransferKeyQr,
            title = { Text("Transfer Key QR") },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Scan this on your new phone to move your encryption key manually. Keep it private.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "SecuroPass Transfer Key QR",
                        modifier = Modifier
                            .size(216.dp)
                            .background(Color.White, RoundedCornerShape(14.dp))
                            .padding(8.dp)
                    )
                    settings.keyFingerprintHex?.let { fp ->
                        Text(
                            text = "Key ID · $fp",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = { onCopyTransferKey(transferKeyPayload) }) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Key URI")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissTransferKeyQr) { Text("Done") }
            }
        )
    }

    if (showImportDialog) {
        ImportTransferKeyDialog(
            onDismiss = { showImportDialog = false },
            onPayloadCaptured = { payload ->
                showImportDialog = false
                onImportTransferKeyPayload(payload)
            }
        )
    }

    // Action / Picker Bottom Sheets
    activeSheet?.let { sheet ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                if (sheet == SettingsSheet.IMPORT_CSV) {
                    onResetCsvImportState()
                }
                activeSheet = null
            },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (sheet) {
                    SettingsSheet.DRIVE_ACTIONS -> {
                        Text("Google Drive Backup", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Encrypted vault backups are stored inside your own Google Drive's hidden appDataFolder. SecuroPass can never see your regular Drive files.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (settings.lastSyncError != null) {
                            Text(
                                text = settings.lastSyncError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        if (!settings.driveConnected) {
                            Button(
                                onClick = {
                                    activeSheet = null
                                    onConnectDrive()
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Connect Google Drive")
                            }
                        } else {
                            Button(
                                onClick = {
                                    activeSheet = null
                                    onBackupNow()
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Back up now")
                            }
                            OutlinedButton(
                                onClick = {
                                    activeSheet = null
                                    onRestoreFromDrive()
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Restore & merge from Drive")
                            }
                            OutlinedButton(
                                onClick = {
                                    activeSheet = null
                                    onDisconnectDrive()
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("Disconnect Google Drive")
                            }
                            Text(
                                text = "Disconnect pauses syncing on this phone while keeping your encrypted backup in Google Drive.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = {
                                    activeSheet = null
                                    showDeleteCloudConfirm = true
                                },
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Delete cloud backup from Drive", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    SettingsSheet.CLOUD_KEY_INFO -> {
                        Text("Cloud Key Protection", style = MaterialTheme.typography.titleLarge)
                        val body = when (e2eeStatus) {
                            E2eeKeyBackupStatus.PROTECTED_CLOUD_E2EE ->
                                "Active. Your 256-bit vault key is backed up end-to-end encrypted via Android Block Store under your phone's lock screen—no master password to remember when switching phones."
                            E2eeKeyBackupStatus.LOCAL_ONLY_ACTION_NEEDED ->
                                "Action needed. Turn on both a device Screen Lock (PIN, pattern, or password) and Android Google Backup so your encryption key survives losing your phone."
                            E2eeKeyBackupStatus.UNAVAILABLE ->
                                "Android Block Store E2EE isn't available on this device. Use Transfer Key QR to safely move your key to a new phone."
                        }
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (e2eeStatus != E2eeKeyBackupStatus.PROTECTED_CLOUD_E2EE) {
                            Button(
                                onClick = {
                                    activeSheet = null
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_PRIVACY_SETTINGS))
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("Open Android Backup Settings")
                            }
                        }
                    }

                    SettingsSheet.TRANSFER_QR_ACTIONS -> {
                        Text("Transfer Key QR", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Optional offline fallback to move your encryption key directly between devices—even without Android OS cloud restore.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                activeSheet = null
                                onShowTransferKeyQr()
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Show my Transfer Key QR")
                        }
                        OutlinedButton(
                            onClick = {
                                activeSheet = null
                                showImportDialog = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Scan Transfer Key QR")
                        }
                    }

                    SettingsSheet.TIMEOUT_PICKER -> {
                        Text("Auto-lock after fingerprint", style = MaterialTheme.typography.titleLarge)
                        InsetGroupCard {
                            val options = listOf(
                                "Every time" to UnlockSessionManager.TIMEOUT_IMMEDIATE_MS,
                                "1 minute" to UnlockSessionManager.TIMEOUT_1_MIN_MS,
                                "5 minutes" to UnlockSessionManager.DEFAULT_TIMEOUT_MS,
                                "15 minutes" to UnlockSessionManager.TIMEOUT_15_MIN_MS
                            )
                            options.forEachIndexed { idx, (label, ms) ->
                                PickerRow(
                                    label = label,
                                    selected = settings.unlockTimeoutMs == ms,
                                    onClick = {
                                        onSelectUnlockTimeout(ms)
                                        activeSheet = null
                                    }
                                )
                                if (idx < options.lastIndex) InsetDivider()
                            }
                        }
                    }

                    SettingsSheet.CLIPBOARD_PICKER -> {
                        Text("Clear copied passwords", style = MaterialTheme.typography.titleLarge)
                        InsetGroupCard {
                            val options = listOf(15, 30, 60)
                            options.forEachIndexed { idx, sec ->
                                PickerRow(
                                    label = "After $sec seconds",
                                    selected = settings.clipboardClearSeconds == sec,
                                    onClick = {
                                        onSelectClipboardClear(sec)
                                        activeSheet = null
                                    }
                                )
                                if (idx < options.lastIndex) InsetDivider()
                            }
                        }
                    }

                    SettingsSheet.IMPORT_CSV -> {
                        when {
                            completedCsvImport != null -> {
                                val done = completedCsvImport
                                val summary = done.summary
                                Text("Import complete", style = MaterialTheme.typography.titleLarge)

                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = ext.emeraldSoft,
                                    border = BorderStroke(1.dp, ext.emeraldText.copy(alpha = 0.22f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        val parts = buildList {
                                            if (summary.added > 0) add("${summary.added} added")
                                            if (summary.overwritten > 0) add("${summary.overwritten} overwritten")
                                            if (summary.skippedDuplicates > 0) add("${summary.skippedDuplicates} skipped")
                                        }.ifEmpty { listOf("No new passwords imported") }
                                        Text(
                                            text = parts.joinToString(" · "),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ext.emeraldText
                                        )
                                        Text(
                                            text = if (settings.driveConnected) {
                                                "Encrypted locally and queued for Google Drive backup."
                                            } else {
                                                "Encrypted and saved locally on your device."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ext.emeraldText.copy(alpha = 0.85f)
                                        )
                                    }
                                }

                                if (!done.csvDeleted) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        color = ext.amberSoft,
                                        border = BorderStroke(1.dp, ext.amberText.copy(alpha = 0.24f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.WarningAmber,
                                                contentDescription = null,
                                                tint = ext.amberText,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(
                                                    text = "Delete your plaintext CSV",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = ext.amberText
                                                )
                                                Text(
                                                    text = "\"${done.fileName}\" stores your passwords in plain text. Delete it now so no other app can read it.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = ext.amberText.copy(alpha = 0.9f)
                                                )
                                            }
                                        }
                                    }
                                    Button(
                                        onClick = { onDeleteImportedCsv(done.uri) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error,
                                            contentColor = MaterialTheme.colorScheme.onError
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth().height(48.dp)
                                    ) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Delete CSV file now")
                                    }
                                } else {
                                    Text(
                                        text = "Plaintext CSV deleted from your device.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = ext.emeraldText,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        onResetCsvImportState()
                                        activeSheet = null
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text("Done")
                                }
                            }

                            pendingCsvImport != null -> {
                                val pending = pendingCsvImport
                                val count = pending.parsed.entries.size
                                Text("Review CSV import", style = MaterialTheme.typography.titleLarge)

                                InsetGroupCard {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "$count ${if (count == 1) "password" else "passwords"} found",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            StatusPill(
                                                text = pending.parsed.source.label,
                                                backgroundColor = ext.emeraldSoft,
                                                contentColor = ext.emeraldText
                                            )
                                        }
                                        Text(
                                            text = buildString {
                                                append("File: ${pending.fileName}")
                                                if (pending.parsed.skippedInvalidRows > 0) {
                                                    append(" · ${pending.parsed.skippedInvalidRows} blank/non-login rows ignored")
                                                }
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        val sampleTitles = pending.parsed.entries
                                            .take(4)
                                            .map { it.title }
                                            .joinToString(", ")
                                        if (sampleTitles.isNotBlank()) {
                                            val suffix = if (count > 4) " + ${count - 4} more" else ""
                                            Text(
                                                text = "Includes: $sampleTitles$suffix",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = "If a password already exists",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                InsetGroupCard {
                                    DuplicateStrategyRow(
                                        title = "Skip duplicates",
                                        subtitle = "Keep your existing SecuroPass entry",
                                        selected = duplicateStrategy == CsvDuplicateStrategy.SKIP,
                                        onClick = { duplicateStrategy = CsvDuplicateStrategy.SKIP }
                                    )
                                    InsetDivider()
                                    DuplicateStrategyRow(
                                        title = "Overwrite duplicates",
                                        subtitle = "Replace existing matching site/app + login",
                                        selected = duplicateStrategy == CsvDuplicateStrategy.OVERWRITE,
                                        onClick = { duplicateStrategy = CsvDuplicateStrategy.OVERWRITE }
                                    )
                                }

                                Button(
                                    onClick = { onConfirmCsvImport(pending, duplicateStrategy) },
                                    enabled = count > 0,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Import $count ${if (count == 1) "password" else "passwords"}")
                                }
                                TextButton(
                                    onClick = {
                                        onResetCsvImportState()
                                        onPickCsvFile()
                                    },
                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                ) {
                                    Text("Choose a different file")
                                }
                            }

                            else -> {
                                Text("Import passwords (CSV)", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = "Move passwords from Google Password Manager, Chrome, Apple Passwords, or Bitwarden. Parsed 100% locally in memory.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                InsetGroupCard {
                                    ExplainerRow(
                                        "1. Export from Google / Chrome",
                                        "Open Chrome → Settings → Google Password Manager → Settings → Export passwords."
                                    )
                                    InsetDivider()
                                    ExplainerRow(
                                        "2. Pick the saved .csv file",
                                        "SecuroPass auto-detects Android app packages, domains, emails, and phone numbers."
                                    )
                                    InsetDivider()
                                    ExplainerRow(
                                        "3. Delete the CSV after import",
                                        "You'll get a 1-tap option to delete the plaintext file right after importing."
                                    )
                                }
                                Button(
                                    onClick = onPickCsvFile,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Choose CSV file")
                                }
                            }
                        }
                    }

                    SettingsSheet.EXPORT_CSV -> {
                        Text("Export passwords (CSV)", style = MaterialTheme.typography.titleLarge)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = ext.amberSoft,
                            border = BorderStroke(1.dp, ext.amberText.copy(alpha = 0.24f))
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = ext.amberText,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = "Unencrypted plaintext file",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ext.amberText
                                    )
                                    Text(
                                        text = "Anyone with access to the exported CSV can read your passwords. Import it into your next manager and delete the file immediately.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.amberText.copy(alpha = 0.9f)
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (vaultEntryCount > 0) {
                                "Exports $vaultEntryCount ${if (vaultEntryCount == 1) "password" else "passwords"} in standard Google / Chrome CSV format (name, url, username, password, note)."
                            } else {
                                "Your vault doesn't have any passwords to export yet."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                activeSheet = null
                                onExportCsv()
                            },
                            enabled = vaultEntryCount > 0,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Verify fingerprint & export")
                        }
                    }

                    SettingsSheet.HOW_IT_WORKS -> {
                        Text("How SecuroPass protects you", style = MaterialTheme.typography.titleLarge)
                        InsetGroupCard {
                            ExplainerRow("On-device AES-256-GCM", "Every login, password, and note is encrypted locally with a random 256-bit key.")
                            InsetDivider()
                            ExplainerRow("Hardware biometric lock", "Your key is sealed inside Android Keystore and unlocks with your fingerprint, locking automatically when your screen turns off.")
                            InsetDivider()
                            ExplainerRow("Opaque Google Drive backup", "Each save queues a 4 KiB-padded binary blob to your own Drive hidden appDataFolder. No SecuroPass servers exist.")
                            InsetDivider()
                            ExplainerRow("Screen & clipboard safety", "Screenshots are blocked (FLAG_SECURE) and copied secrets auto-clear from your clipboard.")
                        }
                    }
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 96.dp)
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp)
        )

        ActiveUnlockSessionBanner(
            sessionState = sessionState,
            onLockNow = onLockNow,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)
        )

        // BACKUP & SYNC
        SectionLabel("Backup & Sync")
        InsetGroupCard(modifier = Modifier.padding(horizontal = 16.dp)) {
            val (drivePillText, drivePillBg, drivePillFg, driveDot) = when (settings.driveSyncState) {
                DriveSyncState.SYNCED -> Quad("Backed up", ext.emeraldSoft, ext.emeraldText, SecuroEmerald)
                DriveSyncState.SYNCING -> Quad("Syncing", ext.amberSoft, ext.amberText, SecuroAmber)
                DriveSyncState.PENDING_OFFLINE -> Quad("Queued", ext.amberSoft, ext.amberText, SecuroAmber)
                DriveSyncState.ERROR -> Quad("Error", ext.crimsonSoft, SecuroCrimson, SecuroCrimson)
                DriveSyncState.IDLE -> Quad("Connected", ext.emeraldSoft, ext.emeraldText, SecuroEmerald)
                DriveSyncState.NOT_CONNECTED -> Quad("Off", ext.inputFill, MaterialTheme.colorScheme.onSurfaceVariant, null)
            }
            val driveSubtitle = if (settings.driveConnected && settings.lastSyncedEpochMs > 0L) {
                "Last sync · ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(settings.lastSyncedEpochMs))}"
            } else if (settings.driveConnected) {
                "Hidden appDataFolder"
            } else {
                "Store encrypted backups in your Drive"
            }

            SettingsRow(
                icon = Icons.Outlined.Cloud,
                title = "Google Drive Backup",
                subtitle = driveSubtitle,
                trailing = {
                    StatusPill(
                        text = drivePillText,
                        backgroundColor = drivePillBg,
                        contentColor = drivePillFg,
                        dotColor = driveDot
                    )
                },
                onClick = { activeSheet = SettingsSheet.DRIVE_ACTIONS }
            )
            InsetDivider(startIndent = 56.dp)

            val (keyPillText, keyPillBg, keyPillFg, keyDot) = when (e2eeStatus) {
                E2eeKeyBackupStatus.PROTECTED_CLOUD_E2EE ->
                    Quad("Protected", ext.emeraldSoft, ext.emeraldText, SecuroEmerald)
                E2eeKeyBackupStatus.LOCAL_ONLY_ACTION_NEEDED ->
                    Quad("Needs setup", ext.amberSoft, ext.amberText, SecuroAmber)
                E2eeKeyBackupStatus.UNAVAILABLE ->
                    Quad("Local only", ext.inputFill, MaterialTheme.colorScheme.onSurfaceVariant, null)
            }
            SettingsRow(
                icon = Icons.Outlined.Key,
                title = "Cloud Key Backup",
                subtitle = "Device-lock E2EE recovery",
                trailing = {
                    StatusPill(
                        text = keyPillText,
                        backgroundColor = keyPillBg,
                        contentColor = keyPillFg,
                        dotColor = keyDot
                    )
                },
                onClick = { activeSheet = SettingsSheet.CLOUD_KEY_INFO }
            )
            InsetDivider(startIndent = 56.dp)

            SettingsRow(
                icon = Icons.Outlined.QrCode2,
                title = "Transfer Key QR",
                subtitle = settings.keyFingerprintHex?.let { "Key ID · $it" } ?: "Move key manually between phones",
                onClick = { activeSheet = SettingsSheet.TRANSFER_QR_ACTIONS }
            )
        }

        // SECURITY
        SectionLabel("Security")
        InsetGroupCard(modifier = Modifier.padding(horizontal = 16.dp)) {
            val timeoutLabel = when (settings.unlockTimeoutMs) {
                UnlockSessionManager.TIMEOUT_IMMEDIATE_MS -> "Every time"
                UnlockSessionManager.TIMEOUT_1_MIN_MS -> "1 min"
                UnlockSessionManager.TIMEOUT_15_MIN_MS -> "15 min"
                else -> "5 min"
            }
            SettingsRow(
                icon = Icons.Outlined.Timer,
                title = "Auto-lock",
                subtitle = "Keep unlocked after fingerprint",
                trailing = {
                    Text(
                        text = timeoutLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                onClick = { activeSheet = SettingsSheet.TIMEOUT_PICKER }
            )
            InsetDivider(startIndent = 56.dp)

            SettingsRow(
                icon = Icons.Outlined.ContentPasteOff,
                title = "Clear clipboard",
                subtitle = "Wipe copied passwords automatically",
                trailing = {
                    Text(
                        text = "${settings.clipboardClearSeconds}s",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                onClick = { activeSheet = SettingsSheet.CLIPBOARD_PICKER }
            )
        }

        // AUTOFILL
        SectionLabel("Autofill")
        InsetGroupCard(modifier = Modifier.padding(horizontal = 16.dp)) {
            SettingsRow(
                icon = Icons.Outlined.AutoFixHigh,
                title = "Android Autofill",
                subtitle = "Fill passwords in apps & browsers",
                trailing = {
                    StatusPill(
                        text = if (isAutofillEnabled) "Active" else "Off",
                        backgroundColor = if (isAutofillEnabled) ext.emeraldSoft else ext.inputFill,
                        contentColor = if (isAutofillEnabled) ext.emeraldText else MaterialTheme.colorScheme.onSurfaceVariant,
                        dotColor = if (isAutofillEnabled) SecuroEmerald else null
                    )
                },
                onClick = {
                    val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    runCatching { context.startActivity(intent) }
                }
            )
        }

        // IMPORT & EXPORT
        SectionLabel("Import & Export")
        InsetGroupCard(modifier = Modifier.padding(horizontal = 16.dp)) {
            SettingsRow(
                icon = Icons.Outlined.FileDownload,
                title = "Import passwords (CSV)",
                subtitle = "From Google, Chrome, Apple, or Bitwarden",
                onClick = {
                    onResetCsvImportState()
                    activeSheet = SettingsSheet.IMPORT_CSV
                }
            )
            InsetDivider(startIndent = 56.dp)
            SettingsRow(
                icon = Icons.Outlined.FileUpload,
                title = "Export passwords (CSV)",
                subtitle = "Save a standard unencrypted CSV copy",
                onClick = { activeSheet = SettingsSheet.EXPORT_CSV }
            )
        }

        // ABOUT
        SectionLabel("About")
        InsetGroupCard(modifier = Modifier.padding(horizontal = 16.dp)) {
            SettingsRow(
                icon = Icons.Outlined.Shield,
                title = "How SecuroPass protects you",
                subtitle = "Encryption, biometrics & zero-server backup",
                onClick = { activeSheet = SettingsSheet.HOW_IT_WORKS }
            )
            InsetDivider(startIndent = 56.dp)
            SettingsRow(
                icon = Icons.Outlined.Info,
                title = "SecuroPass v${BuildConfig.VERSION_NAME}",
                subtitle = "Open Source · GNU GPL-3.0 · Zero telemetry",
                showChevron = false,
                onClick = {}
            )
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailing: (@Composable () -> Unit)? = null,
    showChevron: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = showChevron, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(LocalSecuroColors.current.inputFill),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
        if (showChevron) {
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun PickerRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun DuplicateStrategyRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ExplainerRow(title: String, detail: String) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(2.dp))
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
