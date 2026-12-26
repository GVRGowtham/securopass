package io.github.gvrgowtham.securopass.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.autofill.AutofillManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.gvrgowtham.securopass.data.local.DriveSyncState
import io.github.gvrgowtham.securopass.data.local.UserSettings
import io.github.gvrgowtham.securopass.data.sync.E2eeKeyBackupStatus
import io.github.gvrgowtham.securopass.security.QrBitmapGenerator
import io.github.gvrgowtham.securopass.security.UnlockSessionManager
import io.github.gvrgowtham.securopass.ui.theme.SecuroAmber
import io.github.gvrgowtham.securopass.ui.theme.SecuroEmerald
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    e2eeStatus: E2eeKeyBackupStatus,
    transferKeyPayload: String?,
    onBack: () -> Unit,
    onRefreshE2eeStatus: () -> Unit,
    onConnectDrive: () -> Unit,
    onDisconnectDrive: () -> Unit,
    onBackupNow: () -> Unit,
    onRestoreFromDrive: () -> Unit,
    onShowTransferKeyQr: () -> Unit,
    onDismissTransferKeyQr: () -> Unit,
    onImportTransferKeyPayload: (String) -> Unit,
    onCopyTransferKey: (String) -> Unit,
    onSelectUnlockTimeout: (Long) -> Unit,
    onSelectClipboardClear: (Int) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showImportDialog by remember { mutableStateOf(false) }

    val autofillManager = remember { context.getSystemService(AutofillManager::class.java) }
    var isAutofillEnabled by remember {
        mutableStateOf(autofillManager?.hasEnabledAutofillServices() == true)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isAutofillEnabled = autofillManager?.hasEnabledAutofillServices() == true
                onRefreshE2eeStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (transferKeyPayload != null) {
        val qrBitmap = remember(transferKeyPayload) {
            QrBitmapGenerator.generate(transferKeyPayload, 560)
        }
        AlertDialog(
            onDismissRequest = onDismissTransferKeyQr,
            title = { Text("Emergency Transfer Key QR") },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Scan this QR on a new device to move your 256-bit vault key manually without relying on Android OS restore. Keep it private.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "SecuroPass Transfer Key QR",
                        modifier = Modifier
                            .size(220.dp)
                            .background(Color.White, RoundedCornerShape(12.dp))
                            .padding(8.dp)
                    )
                    settings.keyFingerprintHex?.let { fp ->
                        Text(
                            text = "Key Fingerprint: $fp",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace)
                        )
                    }
                    OutlinedButton(onClick = { onCopyTransferKey(transferKeyPayload) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings & Security") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Google Drive appDataFolder Backup Card
            SectionCard(title = "Google Drive App Backup", icon = Icons.Default.CloudDone) {
                Text(
                    text = "Every time you save a password, SecuroPass uploads an unreadable, 4 KiB-padded AES-256-GCM binary blob to your own Google Drive hidden appDataFolder. No SecuroPass servers exist.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))

                val statusText = when (settings.driveSyncState) {
                    DriveSyncState.NOT_CONNECTED -> "Not connected (offline-only mode)"
                    DriveSyncState.IDLE -> "Connected · Ready"
                    DriveSyncState.PENDING_OFFLINE -> "Queued · Will upload automatically when online"
                    DriveSyncState.SYNCING -> "Syncing opaque encrypted backup..."
                    DriveSyncState.SYNCED -> {
                        val formatted = if (settings.lastSyncedEpochMs > 0L) {
                            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                .format(Date(settings.lastSyncedEpochMs))
                        } else "just now"
                        "Backed up · $formatted"
                    }
                    DriveSyncState.ERROR -> settings.lastSyncError ?: "Sync error"
                }

                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = when (settings.driveSyncState) {
                        DriveSyncState.SYNCED -> SecuroEmerald
                        DriveSyncState.ERROR -> MaterialTheme.colorScheme.error
                        DriveSyncState.PENDING_OFFLINE, DriveSyncState.SYNCING -> SecuroAmber
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )

                Spacer(Modifier.height(12.dp))
                if (!settings.driveConnected) {
                    Button(onClick = onConnectDrive, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Connect Google Drive (appDataFolder)")
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = onBackupNow, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Backup")
                        }
                        OutlinedButton(onClick = onRestoreFromDrive, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restore")
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = onDisconnectDrive) {
                        Text("Disconnect Google Drive", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            // 2. Guardrail #1: Block Store E2EE Cloud Key Backup Status Card
            SectionCard(title = "Cloud Key Backup (Block Store E2EE)", icon = Icons.Default.Key) {
                val (badgeIcon, badgeColor, heading, detail) = when (e2eeStatus) {
                    E2eeKeyBackupStatus.PROTECTED_CLOUD_E2EE -> Quad(
                        Icons.Default.CheckCircle,
                        SecuroEmerald,
                        "End-to-end encrypted key backup active",
                        "Your 256-bit vault key is backed up via Android Block Store encrypted under your device screen lock. Switching phones restores access automatically with no master password."
                    )
                    E2eeKeyBackupStatus.LOCAL_ONLY_ACTION_NEEDED -> Quad(
                        Icons.Default.Warning,
                        SecuroAmber,
                        "Action needed: Cloud key backup inactive",
                        "Enable both a device Screen Lock (PIN/pattern/password) and Google Backup in Android Settings so your encryption key survives losing your phone."
                    )
                    E2eeKeyBackupStatus.UNAVAILABLE -> Quad(
                        Icons.Default.Warning,
                        SecuroAmber,
                        "Block Store E2EE unavailable on this device",
                        "Google Play Services E2EE key backup is unavailable here. Use the Emergency Transfer Key QR below to safely move your vault key."
                    )
                }

                Row(verticalAlignment = Alignment.Top) {
                    Icon(badgeIcon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(heading, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = badgeColor)
                        Spacer(Modifier.height(4.dp))
                        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                if (e2eeStatus != E2eeKeyBackupStatus.PROTECTED_CLOUD_E2EE) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_PRIVACY_SETTINGS))
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Android Backup Settings")
                    }
                }
            }

            // 3. Guardrail #2: Emergency Transfer Key QR Card
            SectionCard(title = "Emergency Transfer Key QR", icon = Icons.Default.QrCode2) {
                Text(
                    text = "Optional fallback: transfer your 256-bit vault key directly between devices via QR code—even without Android OS cloud restore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                settings.keyFingerprintHex?.let { fp ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Active Key ID: $fp",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onShowTransferKeyQr, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Show QR")
                    }
                    OutlinedButton(onClick = { showImportDialog = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Scan QR")
                    }
                }
            }

            // 4. Security & Android Autofill Card
            SectionCard(title = "Biometrics, Session & Autofill", icon = Icons.Default.Security) {
                Text(
                    text = "Unlock session window after fingerprint",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(6.dp))
                val timeoutChoices = listOf(
                    "Every time" to UnlockSessionManager.TIMEOUT_IMMEDIATE_MS,
                    "1 min" to UnlockSessionManager.TIMEOUT_1_MIN_MS,
                    "5 min" to UnlockSessionManager.DEFAULT_TIMEOUT_MS,
                    "15 min" to UnlockSessionManager.TIMEOUT_15_MIN_MS
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    timeoutChoices.forEach { (label, ms) ->
                        FilterChip(
                            selected = settings.unlockTimeoutMs == ms,
                            onClick = { onSelectUnlockTimeout(ms) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Auto-clear copied passwords from clipboard",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 60).forEach { sec ->
                        FilterChip(
                            selected = settings.clipboardClearSeconds == sec,
                            onClick = { onSelectClipboardClear(sec) },
                            label = { Text("${sec}s") }
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Android Autofill Service",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isAutofillEnabled) {
                                "Enabled — SecuroPass fills logins across apps & browsers"
                            } else {
                                "Disabled — Enable to autofill apps and Chrome/Firefox"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isAutofillEnabled) SecuroEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            runCatching { context.startActivity(intent) }
                        }
                    ) {
                        Text(if (isAutofillEnabled) "Manage" else "Enable")
                    }
                }
            }

            // 5. Open-source & Privacy Info
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "SecuroPass · Open Source (GPL-3.0)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Zero analytics, zero ads, zero proprietary servers. Screenshots are blocked via FLAG_SECURE and the vault automatically locks when your screen turns off.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
