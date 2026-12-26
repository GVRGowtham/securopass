package io.github.gvrgowtham.securopass.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

val SecuroEmerald = Color(0xFF22C55E)
val SecuroAmber = Color(0xFFF59E0B)
val SecuroCrimson = Color(0xFFEF4444)

private val SecuroDarkScheme = darkColorScheme(
    primary = Color(0xFF8B9CFF),
    onPrimary = Color(0xFF0E1538),
    primaryContainer = Color(0xFF222C5E),
    onPrimaryContainer = Color(0xFFDEE3FF),
    secondary = Color(0xFF7DD3FC),
    onSecondary = Color(0xFF082F49),
    secondaryContainer = Color(0xFF173B56),
    onSecondaryContainer = Color(0xFFD9F3FF),
    background = Color(0xFF0B0E17),
    onBackground = Color(0xFFE7ECF8),
    surface = Color(0xFF111625),
    onSurface = Color(0xFFE7ECF8),
    surfaceVariant = Color(0xFF1B2236),
    onSurfaceVariant = Color(0xFF9EA9C4),
    outline = Color(0xFF313B57),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF3B0808)
)

private val SecuroLightScheme = lightColorScheme(
    primary = Color(0xFF3F51B5),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0E5FF),
    onPrimaryContainer = Color(0xFF121C52),
    secondary = Color(0xFF0284C7),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD8F2FF),
    onSecondaryContainer = Color(0xFF062C43),
    background = Color(0xFFF6F7FB),
    onBackground = Color(0xFF121624),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF121624),
    surfaceVariant = Color(0xFFEAEEF8),
    onSurfaceVariant = Color(0xFF4D5770),
    outline = Color(0xFFC5CCE0),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF)
)

@Composable
fun SecuroPassTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> SecuroDarkScheme
        else -> SecuroLightScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
