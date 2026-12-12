package com.topikmock.topik.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DaylightColorScheme = lightColorScheme(
    primary = AppColors.Primary,
    onPrimary = AppColors.OnPrimary,
    primaryContainer = AppColors.PrimaryBg,
    onPrimaryContainer = AppColors.PrimaryDark,
    secondary = AppColors.Teal,
    onSecondary = AppColors.OnPrimary,
    secondaryContainer = AppColors.TealBg,
    onSecondaryContainer = AppColors.Teal,
    tertiary = AppColors.Violet,
    tertiaryContainer = AppColors.VioletBg,
    background = AppColors.Background,
    onBackground = AppColors.TextPrimary,
    surface = AppColors.Surface,
    onSurface = AppColors.TextPrimary,
    surfaceVariant = AppColors.SurfaceAlt,
    onSurfaceVariant = AppColors.TextSecondary,
    outline = AppColors.BorderBright,
    outlineVariant = AppColors.Border,
    error = AppColors.Rose,
    errorContainer = AppColors.RoseBg
)

@Composable
fun TopikMockTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DaylightColorScheme,
        typography = AppTypography,
        content = content
    )
}
