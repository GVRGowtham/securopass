package io.github.gvrgowtham.securopass.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.gvrgowtham.securopass.security.HealthIssueKind
import io.github.gvrgowtham.securopass.security.PasswordStrength
import io.github.gvrgowtham.securopass.security.UnlockSessionState
import io.github.gvrgowtham.securopass.security.VaultHealthEntryIssue
import io.github.gvrgowtham.securopass.security.VaultHealthReport
import io.github.gvrgowtham.securopass.ui.components.ActiveUnlockSessionBanner
import io.github.gvrgowtham.securopass.ui.components.EntryAvatar
import io.github.gvrgowtham.securopass.ui.components.InsetDivider
import io.github.gvrgowtham.securopass.ui.components.InsetGroupCard
import io.github.gvrgowtham.securopass.ui.components.SectionLabel
import io.github.gvrgowtham.securopass.ui.theme.LocalSecuroColors
import io.github.gvrgowtham.securopass.ui.theme.SecuroAmber
import io.github.gvrgowtham.securopass.ui.theme.SecuroCrimson
import io.github.gvrgowtham.securopass.ui.theme.SecuroEmerald

@Composable
fun VaultHealthScreen(
    totalEntryCount: Int,
    report: VaultHealthReport?,
    sessionState: UnlockSessionState,
    onRunHealthCheck: () -> Unit,
    onFixEntryClick: (entryId: String, title: String) -> Unit,
    onAddClick: () -> Unit,
    onLockNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalSecuroColors.current
    var activeFilter by remember { mutableStateOf<HealthIssueKind?>(null) }

    BackHandler(enabled = activeFilter != null) {
        activeFilter = null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Health",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            Surface(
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
                            .background(SecuroEmerald)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "100% offline",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Contextual active-session bar
        ActiveUnlockSessionBanner(
            sessionState = sessionState,
            onLockNow = onLockNow,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
        )

        when {
            totalEntryCount == 0 -> {
                HealthEmptyState(
                    onAddClick = onAddClick,
                    modifier = Modifier.weight(1f)
                )
            }
            report == null -> {
                HealthLockedPrompt(
                    totalEntryCount = totalEntryCount,
                    isUnlocked = sessionState is UnlockSessionState.Unlocked,
                    onRunHealthCheck = onRunHealthCheck,
                    modifier = Modifier.weight(1f)
                )
            }
            else -> {
                val filteredEntries = remember(report, activeFilter) {
                    if (activeFilter == null) {
                        report.flaggedEntries
                    } else {
                        report.flaggedEntries.filter { activeFilter!! in it.issues }
                    }
                }

                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    item(key = "score_hero") {
                        HealthScoreCard(
                            report = report,
                            onRescan = onRunHealthCheck
                        )
                    }

                    item(key = "metric_tiles") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HealthMetricTile(
                                label = "Weak",
                                count = report.weakCount,
                                accentColor = if (report.weakCount > 0) SecuroCrimson else SecuroEmerald,
                                selected = activeFilter == HealthIssueKind.WEAK,
                                onClick = {
                                    activeFilter = if (activeFilter == HealthIssueKind.WEAK) null else HealthIssueKind.WEAK
                                },
                                modifier = Modifier.weight(1f)
                            )
                            HealthMetricTile(
                                label = "Reused",
                                count = report.reusedEntryCount,
                                accentColor = if (report.reusedEntryCount > 0) SecuroAmber else SecuroEmerald,
                                selected = activeFilter == HealthIssueKind.REUSED,
                                onClick = {
                                    activeFilter = if (activeFilter == HealthIssueKind.REUSED) null else HealthIssueKind.REUSED
                                },
                                modifier = Modifier.weight(1f)
                            )
                            HealthMetricTile(
                                label = "Old (180d+)",
                                count = report.oldCount,
                                accentColor = if (report.oldCount > 0) SecuroAmber else SecuroEmerald,
                                selected = activeFilter == HealthIssueKind.OLD,
                                onClick = {
                                    activeFilter = if (activeFilter == HealthIssueKind.OLD) null else HealthIssueKind.OLD
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (report.flaggedEntries.isEmpty()) {
                        item(key = "all_clear") {
                            InsetGroupCard {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = SecuroEmerald,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    Column {
                                        Text(
                                            text = "All clear",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "Every password in your vault is strong, unique, and up to date.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    } else if (filteredEntries.isEmpty()) {
                        item(key = "filter_clear") {
                            InsetGroupCard {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "No ${activeFilter?.label?.lowercase().orEmpty()} passwords found.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(onClick = { activeFilter = null }) {
                                        Text("Show all")
                                    }
                                }
                            }
                        }
                    } else {
                        item(key = "flagged_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val label = when (activeFilter) {
                                    HealthIssueKind.WEAK -> "Weak passwords (${filteredEntries.size})"
                                    HealthIssueKind.REUSED -> "Reused passwords (${filteredEntries.size})"
                                    HealthIssueKind.OLD -> "Old passwords (${filteredEntries.size})"
                                    null -> "Needs attention (${filteredEntries.size})"
                                }
                                SectionLabel(label, modifier = Modifier.padding(start = 0.dp))
                                if (activeFilter != null) {
                                    TextButton(onClick = { activeFilter = null }) {
                                        Text("Show all")
                                    }
                                }
                            }
                        }

                        item(key = "flagged_list") {
                            InsetGroupCard {
                                filteredEntries.forEachIndexed { index, issue ->
                                    FlaggedEntryRow(
                                        issue = issue,
                                        onClick = { onFixEntryClick(issue.entryId, issue.title) }
                                    )
                                    if (index < filteredEntries.lastIndex) {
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
}

@Composable
private fun HealthScoreCard(
    report: VaultHealthReport,
    onRescan: () -> Unit
) {
    val scoreColor = when {
        report.score >= 80 -> SecuroEmerald
        report.score >= 50 -> SecuroAmber
        else -> SecuroCrimson
    }
    val headline = when {
        report.flaggedEntries.isEmpty() -> "Vault looks strong"
        report.score >= 80 -> "Mostly healthy"
        report.score >= 50 -> "Room to improve"
        else -> "Needs attention"
    }
    val trackColor = LocalSecuroColors.current.inputFill

    InsetGroupCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(74.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = stroke
                    )
                    drawArc(
                        color = scoreColor,
                        startAngle = -90f,
                        sweepAngle = 360f * (report.score / 100f),
                        useCenter = false,
                        style = stroke
                    )
                }
                Text(
                    text = "${report.score}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scoreColor
                )
            }

            Spacer(Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${report.healthyCount} of ${report.totalEntries} passwords healthy",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Surface(
                    onClick = onRescan,
                    shape = RoundedCornerShape(999.dp),
                    color = LocalSecuroColors.current.inputFill
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Re-scan",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthMetricTile(
    label: String,
    count: Int,
    accentColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalSecuroColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else ext.border
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlaggedEntryRow(
    issue: VaultHealthEntryIssue,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EntryAvatar(title = issue.title, size = 42.dp)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = issue.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = issue.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (HealthIssueKind.WEAK in issue.issues) {
                    val weakLabel = if (issue.strength == PasswordStrength.WEAK) "Weak" else "Fair"
                    val weakColor = if (issue.strength == PasswordStrength.WEAK) SecuroCrimson else SecuroAmber
                    IssueBadge(text = weakLabel, color = weakColor)
                }
                if (HealthIssueKind.REUSED in issue.issues) {
                    IssueBadge(text = "Reused ×${issue.reusedCount}", color = SecuroAmber)
                }
                if (HealthIssueKind.OLD in issue.issues) {
                    IssueBadge(text = "Old · ${issue.ageDays}d", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "Update password",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun IssueBadge(
    text: String,
    color: Color
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun HealthLockedPrompt(
    totalEntryCount: Int,
    isUnlocked: Boolean,
    onRunHealthCheck: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = "Offline Password Health",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Audit your $totalEntryCount saved passwords locally for weak, reused, or older (180+ days) credentials. Nothing ever leaves your phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(22.dp))
            Button(
                onClick = onRunHealthCheck,
                shape = RoundedCornerShape(999.dp)
            ) {
                Icon(
                    imageVector = if (isUnlocked) Icons.Outlined.HealthAndSafety else Icons.Outlined.Fingerprint,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isUnlocked) "Run Health Check" else "Unlock & Run Health Check",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun HealthEmptyState(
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
                    imageVector = Icons.Outlined.HealthAndSafety,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = "No passwords to check yet",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Add your first login and come back here anytime to check strength, reuse, and age offline.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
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
