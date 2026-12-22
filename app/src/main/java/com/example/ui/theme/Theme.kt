package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class StatusColors(
    val ok: Color,
    val okContainer: Color,
    val warn: Color,
    val warnContainer: Color,
    val critical: Color,
    val criticalContainer: Color,
    val accentBlue: Color,
    val accentRed: Color,
    val diagnostic: Color
)

private val DarkStatusColors = StatusColors(
    ok = StatusGreen,
    okContainer = StatusGreenContainer,
    warn = StatusAmber,
    warnContainer = StatusAmberContainer,
    critical = StatusRed,
    criticalContainer = StatusRedContainer,
    accentBlue = MotorsportBlue,
    accentRed = MotorsportMRed,
    diagnostic = DiagnosticViolet
)

private val LightStatusColors = StatusColors(
    ok = Color(0xFF15803D),
    okContainer = Color(0xFFDCFCE7),
    warn = Color(0xFFB45309),
    warnContainer = Color(0xFFFEF3C7),
    critical = Color(0xFFB91C1C),
    criticalContainer = Color(0xFFFEE2E2),
    accentBlue = MotorsportBlue,
    accentRed = Color(0xFFC81E2B),
    diagnostic = Color(0xFF4F46E5)
)

val LocalStatusColors = staticCompositionLocalOf { DarkStatusColors }

private val BimmerDarkColorScheme = darkColorScheme(
    primary = MotorsportCyan,
    onPrimary = Color(0xFF041428),
    primaryContainer = MotorsportCyanDeep,
    onPrimaryContainer = Color(0xFFD6E9FF),
    secondary = MotorsportMRed,
    onSecondary = Color.White,
    secondaryContainer = MotorsportMRedDeep,
    onSecondaryContainer = Color(0xFFFFD8DC),
    tertiary = DiagnosticViolet,
    onTertiary = Color(0xFF0F1033),
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = SlateSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = AnodizedContainer,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateSurfaceLow,
    surfaceContainer = SlateSurface,
    surfaceContainerHigh = AnodizedContainer,
    surfaceContainerHighest = AnodizedContainerHigh,
    outline = AnodizedOutline,
    outlineVariant = AnodizedOutlineSubtle,
    error = StatusRed,
    onError = Color.White,
    errorContainer = StatusRedContainer,
    onErrorContainer = Color(0xFFFFD9DC)
)

private val BimmerLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = Color(0xFFD7E8FF),
    onPrimaryContainer = Color(0xFF002752),
    secondary = Color(0xFFC81E2B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDDE0),
    onSecondaryContainer = Color(0xFF4D0008),
    tertiary = Color(0xFF4F46E5),
    onTertiary = Color.White,
    background = LightBg,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightContainer,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceLow,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightContainer,
    surfaceContainerHighest = LightContainerHigh,
    outline = LightOutline,
    outlineVariant = LightOutlineSubtle,
    error = Color(0xFFB91C1C),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF450A0A)
)

enum class ThemeMode { DARK, LIGHT, SYSTEM }

@Composable
fun BimmerFlashTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDark) BimmerDarkColorScheme else BimmerLightColorScheme
    val statusColors = if (useDark) DarkStatusColors else LightStatusColors

    CompositionLocalProvider(LocalStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BimmerTypography,
            shapes = BimmerShapes,
            content = content
        )
    }
}

object BimmerTheme {
    val status: StatusColors
        @Composable get() = LocalStatusColors.current
}
