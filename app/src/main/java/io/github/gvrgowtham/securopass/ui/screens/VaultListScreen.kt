package io.github.gvrgowtham.securopass.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.gvrgowtham.securopass.data.local.DriveSyncState
import io.github.gvrgowtham.securopass.data.local.UserSettings
import io.github.gvrgowtham.securopass.data.model.VaultCategory
import io.github.gvrgowtham.securopass.data.model.VaultEntrySummary
import io.github.gvrgowtham.securopass.security.UnlockSessionState
import io.github.gvrgowtham.securopass.ui.VaultListUiState
import io.github.gvrgowtham.securopass.ui.components.EntryAvatar
import io.github.gvrgowtham.securopass.ui.components.InsetDivider
import io.github.gvrgowtham.securopass.ui.components.InsetGroupCard
import io.github.gvrgowtham.securopass.ui.components.SectionLabel
import io.github.gvrgowtham.securopass.ui.theme.LocalSecuroColors
import io.github.gvrgowtham.securopass.ui.theme.SecuroAmber
import io.github.gvrgowtham.securopass.ui.theme.SecuroCrimson
import io.github.gvrgowtham.securopass.ui.theme.SecuroEmerald

@Composable
fun VaultListScreen(
    uiState: VaultListUiState,
    settings: UserSettings,
    sessionState: UnlockSessionState,
    isAutofillEnabled: Boolean,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (VaultCategory?) -> Unit,
    onEntryClick: (VaultEntrySummary) -> Unit,
    onQuickCopyClick: (VaultEntrySummary) -> Unit,
    onAddClick: () -> Unit,
    onLockNow: () -> Unit,
    onOpenSettings: () -> Unit,
    onEnableAutofill: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalSecuroColors.current
    var nudgeDismissed by remember { mutableStateOf(false) }

    val favorites = remember(uiState.entries) { uiState.entries.filter { it.isFavorite } }
    val regular = remember(uiState.entries) { uiState.entries.filterNot { it.isFavorite } }
    val hasAnyItems = uiState.entries.isNotEmpty() || uiState.searchQuery.isNotBlank() || uiState.selectedCategory != null

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Minimal clean top header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Passwords",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )

            // Subtle Drive sync status dot (taps open Settings)
            val syncDotColor = when (settings.driveSyncState) {
                DriveSyncState.SYNCED -> SecuroEmerald
                DriveSyncState.SYNCING, DriveSyncState.PENDING_OFFLINE -> SecuroAmber
                DriveSyncState.ERROR -> SecuroCrimson
                else -> MaterialTheme.colorScheme.outline
            }
            Surface(
                onClick = onOpenSettings,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, ext.border)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(syncDotColor)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when (settings.driveSyncState) {
                            DriveSyncState.SYNCED -> "Backed up"
                            DriveSyncState.SYNCING -> "Syncing"
                            DriveSyncState.PENDING_OFFLINE -> "Queued"
                            DriveSyncState.ERROR -> "Sync error"
                            DriveSyncState.IDLE -> "Drive on"
                            DriveSyncState.NOT_CONNECTED -> "Offline"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (sessionState is UnlockSessionState.Unlocked) {
                Spacer(Modifier.width(8.dp))
                Surface(
                    onClick = onLockNow,
                    shape = CircleShape,
                    color = ext.emeraldSoft
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LockOpen,
                            contentDescription = "Lock vault",
                            tint = ext.emeraldText,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = formatCountdown(sessionState.remainingSeconds),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = ext.emeraldText
                        )
                    }
                }
            }
        }

        // Filled pill search bar (Apple/Google Passwords aesthetic)
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = ext.inputFill,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .height(46.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (uiState.searchQuery.isEmpty()) {
                        Text(
                            text = "Search passwords",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    BasicTextField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchChange("") },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Category pills (only shown when vault has entries or active filter)
        if (hasAnyItems) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    CategoryPill(
                        label = "All",
                        selected = uiState.selectedCategory == null,
                        onClick = { onSelectCategory(null) }
                    )
                }
                items(VaultCategory.entries) { category ->
                    CategoryPill(
                        label = category.displayName,
                        selected = uiState.selectedCategory == category,
                        onClick = {
                            onSelectCategory(
                                if (uiState.selectedCategory == category) null else category
                            )
                        }
                    )
                }
            }
        }

        if (uiState.entries.isEmpty()) {
            EmptyVaultView(
                isFiltered = uiState.searchQuery.isNotBlank() || uiState.selectedCategory != null,
                onAddClick = onAddClick,
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                modifier = Modifier.weight(1f)
            ) {
                // Compact setup nudge when Drive or Autofill isn't configured yet
                val showDriveNudge = !settings.driveConnected
                val showAutofillNudge = !isAutofillEnabled
                if (!nudgeDismissed && (showDriveNudge || showAutofillNudge)) {
                    item(key = "setup_nudge") {
                        SetupNudgeBanner(
                            showDrive = showDriveNudge,
                            showAutofill = showAutofillNudge,
                            onSetupDrive = onOpenSettings,
                            onSetupAutofill = onEnableAutofill,
                            onDismiss = { nudgeDismissed = true }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }

                if (favorites.isNotEmpty()) {
                    item(key = "fav_header") {
                        SectionLabel("Favorites", modifier = Modifier.padding(start = 0.dp))
                    }
                    item(key = "fav_card") {
                        InsetGroupCard {
                            favorites.forEachIndexed { index, entry ->
                                PasswordListRow(
                                    entry = entry,
                                    isUnlocked = sessionState is UnlockSessionState.Unlocked,
                                    onClick = { onEntryClick(entry) },
                                    onQuickCopy = { onQuickCopyClick(entry) }
                                )
                                if (index < favorites.lastIndex) {
                                    InsetDivider(startIndent = 70.dp)
                                }
                            }
                        }
                    }
                }

                if (regular.isNotEmpty()) {
                    item(key = "all_header") {
                        SectionLabel(
                            text = if (favorites.isNotEmpty()) "All Passwords" else "${regular.size} Saved",
                            modifier = Modifier.padding(start = 0.dp)
                        )
                    }
                    item(key = "all_card") {
                        InsetGroupCard {
                            regular.forEachIndexed { index, entry ->
                                PasswordListRow(
                                    entry = entry,
                                    isUnlocked = sessionState is UnlockSessionState.Unlocked,
                                    onClick = { onEntryClick(entry) },
                                    onQuickCopy = { onQuickCopyClick(entry) }
                                )
                                if (index < regular.lastIndex) {
                                    InsetDivider(startIndent = 70.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val ext = LocalSecuroColors.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        },
        shape = RoundedCornerShape(999.dp),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = ext.border,
            selectedBorderColor = MaterialTheme.colorScheme.primary
        ),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surface,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    )
}

@Composable
private fun PasswordListRow(
    entry: VaultEntrySummary,
    isUnlocked: Boolean,
    onClick: () -> Unit,
    onQuickCopy: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EntryAvatar(title = entry.title, size = 42.dp)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            val subtitle = entry.websiteDomain.ifBlank {
                entry.appPackageName.ifBlank { entry.category.displayName }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isUnlocked) {
            IconButton(
                onClick = onQuickCopy,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = "Quick copy password",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            Icon(
                imageVector = Icons.Outlined.Fingerprint,
                contentDescription = "Tap to unlock",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(4.dp))
        }
    }
}

@Composable
private fun SetupNudgeBanner(
    showDrive: Boolean,
    showAutofill: Boolean,
    onSetupDrive: () -> Unit,
    onSetupAutofill: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalSecuroColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, ext.border),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { if (showDrive) onSetupDrive() else onSetupAutofill() }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (showDrive) Icons.Rounded.CloudUpload else Icons.Rounded.AutoFixHigh,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (showDrive) "Turn on Google Drive backup" else "Turn on Android Autofill",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (showDrive) {
                        "Auto-save encrypted backups to your own Drive"
                    } else {
                        "Fill logins in one tap across apps & Chrome"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Dismiss",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyVaultView(
    isFiltered: Boolean,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 36.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isFiltered) Icons.Outlined.Search else Icons.Rounded.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = if (isFiltered) "No matches found" else "No passwords yet",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (isFiltered) {
                    "Try a different search or clear your filter."
                } else {
                    "Passwords stay encrypted on your phone and unlock with your fingerprint."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!isFiltered) {
                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = onAddClick,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add your first password")
                }
            }
        }
    }
}

private fun formatCountdown(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    return "%d:%02d".format(safe / 60, safe % 60)
}
