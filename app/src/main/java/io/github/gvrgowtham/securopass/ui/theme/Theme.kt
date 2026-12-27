package io.github.gvrgowtham.securopass.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val SecuroEmerald = Color(0xFF16A34A)
val SecuroAmber = Color(0xFFD97706)
val SecuroCrimson = Color(0xFFDC2626)

@Immutable
data class SecuroExtendedColors(
    val border: Color,
    val divider: Color,
    val inputFill: Color,
    val emeraldSoft: Color,
    val emeraldText: Color,
    val amberSoft: Color,
    val amberText: Color,
    val crimsonSoft: Color,
    val avatarBackgrounds: List<Color>,
    val avatarForegrounds: List<Color>
)

private val LightExtendedColors = SecuroExtendedColors(
    border = Color(0xFFE6E8E4),
    divider = Color(0xFFECEEEB),
    inputFill = Color(0xFFEEF0EC),
    emeraldSoft = Color(0xFFE6F6EC),
    emeraldText = Color(0xFF15803D),
    amberSoft = Color(0xFFFEF3C7),
    amberText = Color(0xFFB45309),
    crimsonSoft = Color(0xFFFEE2E2),
    avatarBackgrounds = listOf(
        Color(0xFFE6F4F1), // soft teal
        Color(0xFFEAF2FA), // soft slate blue
        Color(0xFFF3EFE6), // soft sand
        Color(0xFFECF4EA), // soft sage
        Color(0xFFF5ECEC), // soft rose clay
        Color(0xFFECEEF6)  // soft mist
    ),
    avatarForegrounds = listOf(
        Color(0xFF0F766E),
        Color(0xFF1D4ED8),
        Color(0xFF92400E),
        Color(0xFF15803D),
        Color(0xFF9F1239),
        Color(0xFF374151)
    )
)

private val DarkExtendedColors = SecuroExtendedColors(
    border = Color(0xFF262B29),
    divider = Color(0xFF232826),
    inputFill = Color(0xFF1E2220),
    emeraldSoft = Color(0xFF11291B),
    emeraldText = Color(0xFF4ADE80),
    amberSoft = Color(0xFF2D220D),
    amberText = Color(0xFFFBBF24),
    crimsonSoft = Color(0xFF2E1414),
    avatarBackgrounds = listOf(
        Color(0xFF132D2A),
        Color(0xFF172536),
        Color(0xFF2B2418),
        Color(0xFF152A1D),
        Color(0xFF2D191E),
        Color(0xFF22252A)
    ),
    avatarForegrounds = listOf(
        Color(0xFF5EEAD4),
        Color(0xFF93C5FD),
        Color(0xFFFCD34D),
        Color(0xFF86EFAC),
        Color(0xFFFDA4AF),
        Color(0xFFD1D5DB)
    )
)

val LocalSecuroColors = staticCompositionLocalOf { LightExtendedColors }

private val SecuroLightScheme = lightColorScheme(
    primary = Color(0xFF0F766E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6F4F1),
    onPrimaryContainer = Color(0xFF0B5D56),
    secondary = Color(0xFF334155),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE8ECEB),
    onSecondaryContainer = Color(0xFF1E293B),
    background = Color(0xFFF6F7F5),
    onBackground = Color(0xFF111413),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111413),
    surfaceVariant = Color(0xFFEEF0EC),
    onSurfaceVariant = Color(0xFF5A625F),
    outline = Color(0xFFD7DCD7),
    outlineVariant = Color(0xFFE6E8E4),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF)
)

private val SecuroDarkScheme = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF052E2B),
    primaryContainer = Color(0xFF122D2A),
    onPrimaryContainer = Color(0xFF99F6E4),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = Color(0xFF1E2220),
    onSecondaryContainer = Color(0xFFE2E8F0),
    background = Color(0xFF0D0F0E),
    onBackground = Color(0xFFF1F3F2),
    surface = Color(0xFF161918),
    onSurface = Color(0xFFF1F3F2),
    surfaceVariant = Color(0xFF1E2220),
    onSurfaceVariant = Color(0xFF9AA39F),
    outline = Color(0xFF313835),
    outlineVariant = Color(0xFF262B29),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

private val SecuroTypography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.25).sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.6.sp
    )
)

@Composable
fun SecuroPassTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SecuroDarkScheme else SecuroLightScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalSecuroColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SecuroTypography,
            content = content
        )
    }
}
