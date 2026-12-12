package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val LuminaDarkColorScheme = darkColorScheme(
    primary = AmberPro,
    onPrimary = ObsidianBg,
    primaryContainer = AmberProDim,
    onPrimaryContainer = AmberProBright,
    secondary = OpticalCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = OpticalCyanDim,
    onSecondaryContainer = OpticalCyan,
    tertiary = LevelGreen,
    onTertiary = ObsidianBg,
    error = SignalRed,
    onError = TextPrimary,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = OutlineSubtle
)

@Composable
fun LuminaProTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LuminaDarkColorScheme,
        typography = LuminaTypography,
        content = content
    )
}
