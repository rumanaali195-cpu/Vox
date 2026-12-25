package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val VoxForgeDarkColorScheme = darkColorScheme(
    primary = SignalCyan,
    onPrimary = OnSignalCyan,
    primaryContainer = SignalCyanDim,
    onPrimaryContainer = SignalCyan,
    secondary = StudioAmber,
    onSecondary = OnStudioAmber,
    secondaryContainer = StudioAmberDim,
    onSecondaryContainer = StudioAmber,
    tertiary = SignalEmerald,
    onTertiary = OnSignalEmerald,
    tertiaryContainer = SignalEmeraldDim,
    onTertiaryContainer = SignalEmerald,
    background = ObsidianBackground,
    onBackground = StudioTextPrimary,
    surface = StudioDeckLow,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioDeckSurface,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainerLowest = StudioDeckLowest,
    surfaceContainerLow = StudioDeckLow,
    surfaceContainer = StudioDeckSurface,
    surfaceContainerHigh = StudioDeckHigh,
    surfaceContainerHighest = StudioDeckHighest,
    outline = StudioOutline,
    outlineVariant = StudioOutlineVariant,
    error = BroadcastRed,
    onError = OnBroadcastRed,
    errorContainer = BroadcastRedDim,
    onErrorContainer = BroadcastRed
)

val VoxForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VoxForgeTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = VoxForgeDarkColorScheme,
        typography = VoxForgeTypography,
        shapes = VoxForgeShapes,
        content = content
    )
}
