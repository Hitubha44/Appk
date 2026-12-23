package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = ElectricBlueContainer,
    onPrimaryContainer = Color(0xFFB9D4FF),
    secondary = LuminousCyan,
    onSecondary = Color(0xFF002026),
    secondaryContainer = LuminousCyanContainer,
    onSecondaryContainer = Color(0xFF9AF3FF),
    tertiary = MintSignal,
    onTertiary = Color(0xFF002815),
    tertiaryContainer = MintSignalContainer,
    onTertiaryContainer = Color(0xFF99F7C8),
    background = NavyBackground,
    onBackground = DarkOnBackground,
    surface = NavySurface,
    onSurface = DarkOnBackground,
    surfaceVariant = NavySurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerHigh = NavySurfaceContainerHigh,
    surfaceContainer = NavySurface,
    surfaceContainerLow = NavyBackground,
    outline = NavyOutline,
    outlineVariant = NavyOutlineSubtle,
    error = CoralAlert,
    onError = Color.White,
    errorContainer = CoralAlertContainer,
    onErrorContainer = Color(0xFFFFB4BC)
)

private val LightColorScheme = lightColorScheme(
    primary = RoyalBlue,
    onPrimary = Color.White,
    primaryContainer = RoyalBlueContainer,
    onPrimaryContainer = Color(0xFF0B2F70),
    secondary = DeepCyan,
    onSecondary = Color.White,
    secondaryContainer = DeepCyanContainer,
    onSecondaryContainer = Color(0xFF003B46),
    tertiary = SignalGreen,
    onTertiary = Color.White,
    tertiaryContainer = SignalGreenContainer,
    onTertiaryContainer = Color(0xFF043D22),
    background = IceBackground,
    onBackground = LightOnBackground,
    surface = WhiteSurface,
    onSurface = LightOnBackground,
    surfaceVariant = FrostSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerHigh = FrostSurfaceContainerHigh,
    surfaceContainer = WhiteSurface,
    surfaceContainerLow = IceBackground,
    outline = LightOutline,
    outlineVariant = Color(0xFFE0E9F5),
    error = Color(0xFFD92D42),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E7),
    onErrorContainer = Color(0xFF6B0B17)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Immutable
data class MonitorStatusColors(
    val online: Color,
    val onlineContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val offline: Color,
    val offlineContainer: Color,
    val isDark: Boolean
)

val LocalStatusColors = staticCompositionLocalOf {
    MonitorStatusColors(
        online = MintSignal,
        onlineContainer = MintSignalContainer,
        warning = AmberWarning,
        warningContainer = AmberWarningContainer,
        offline = CoralAlert,
        offlineContainer = CoralAlertContainer,
        isDark = true
    )
}

@Composable
fun AIRemoteMonitorTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val statusColors = if (darkTheme) {
        MonitorStatusColors(
            online = MintSignal,
            onlineContainer = MintSignalContainer,
            warning = AmberWarning,
            warningContainer = AmberWarningContainer,
            offline = CoralAlert,
            offlineContainer = CoralAlertContainer,
            isDark = true
        )
    } else {
        MonitorStatusColors(
            online = SignalGreen,
            onlineContainer = SignalGreenContainer,
            warning = Color(0xFFB77400),
            warningContainer = Color(0xFFFFF0CF),
            offline = Color(0xFFD92D42),
            offlineContainer = Color(0xFFFFE4E7),
            isDark = false
        )
    }

    CompositionLocalProvider(LocalStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
