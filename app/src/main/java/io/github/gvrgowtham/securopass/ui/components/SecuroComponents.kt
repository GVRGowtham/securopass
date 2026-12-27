package io.github.gvrgowtham.securopass.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.gvrgowtham.securopass.security.UnlockSessionState
import io.github.gvrgowtham.securopass.ui.theme.LocalSecuroColors
import kotlin.math.abs

@Composable
fun ActiveUnlockSessionBanner(
    sessionState: UnlockSessionState,
    onLockNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalSecuroColors.current
    val isUnlocked = sessionState is UnlockSessionState.Unlocked
    var lastRemainingSeconds by remember { mutableLongStateOf(0L) }
    if (sessionState is UnlockSessionState.Unlocked) {
        lastRemainingSeconds = sessionState.remainingSeconds
    }

    AnimatedVisibility(
        visible = isUnlocked,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = ext.emeraldSoft,
            border = BorderStroke(1.dp, ext.emeraldText.copy(alpha = 0.22f))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(ext.emeraldText.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LockOpen,
                        contentDescription = null,
                        tint = ext.emeraldText,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(11.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Vault unlocked",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = ext.emeraldText
                    )
                    Text(
                        text = "Auto-locks in ${formatCountdownSeconds(lastRemainingSeconds)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.emeraldText.copy(alpha = 0.85f)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    onClick = onLockNow,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ext.emeraldText.copy(alpha = 0.28f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = ext.emeraldText,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Lock",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = ext.emeraldText
                        )
                    }
                }
            }
        }
    }
}

private fun formatCountdownSeconds(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    return "%d:%02d".format(safe / 60, safe % 60)
}

@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
    )
}

@Composable
fun InsetGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = LocalSecuroColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.border)
    ) {
        Column(content = content)
    }
}

@Composable
fun InsetDivider(startIndent: Dp = 16.dp) {
    val ext = LocalSecuroColors.current
    HorizontalDivider(
        modifier = Modifier.padding(start = startIndent),
        thickness = 0.75.dp,
        color = ext.divider
    )
}

@Composable
fun EntryAvatar(
    title: String,
    size: Dp = 42.dp,
    modifier: Modifier = Modifier
) {
    val ext = LocalSecuroColors.current
    val idx = abs(title.trim().lowercase().hashCode()) % ext.avatarBackgrounds.size
    val bg = ext.avatarBackgrounds[idx]
    val fg = ext.avatarForegrounds[idx]
    val initial = title.trim().firstOrNull()?.uppercase() ?: "?"

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = fg
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    backgroundColor: Color,
    contentColor: Color,
    dotColor: Color? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = backgroundColor
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    }
}
