package com.pranaflow.abhyas.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val QuietPrecisionColorScheme = darkColorScheme(
    primary = AbhyasColors.AccentSandalwood,
    onPrimary = AbhyasColors.OnCtaAlabaster,
    primaryContainer = AbhyasColors.CtaAlabaster,
    onPrimaryContainer = AbhyasColors.OnCtaAlabaster,
    secondary = AbhyasColors.BreathExhale,
    onSecondary = AbhyasColors.OnCtaAlabaster,
    secondaryContainer = AbhyasColors.SurfaceElevated,
    onSecondaryContainer = AbhyasColors.InkPrimary,
    tertiary = AbhyasColors.BreathHold,
    onTertiary = AbhyasColors.OnCtaAlabaster,
    background = AbhyasColors.Canvas,
    onBackground = AbhyasColors.InkPrimary,
    surface = AbhyasColors.Canvas,
    onSurface = AbhyasColors.InkPrimary,
    surfaceVariant = AbhyasColors.SurfaceElevated,
    onSurfaceVariant = AbhyasColors.InkSecondary,
    surfaceContainerLowest = AbhyasColors.PlayerCanvas,
    surfaceContainerLow = AbhyasColors.SurfaceCard,
    surfaceContainer = AbhyasColors.SurfaceCard,
    surfaceContainerHigh = AbhyasColors.SurfaceElevated,
    surfaceContainerHighest = AbhyasColors.SurfacePillActive,
    outline = AbhyasColors.InkMuted,
    outlineVariant = AbhyasColors.HairlineStrong,
    error = AbhyasColors.Error,
    errorContainer = AbhyasColors.ErrorContainer,
)

@Composable
fun QuietPrecisionTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = QuietPrecisionColorScheme,
        typography = AbhyasTypography,
        content = content,
    )
}
