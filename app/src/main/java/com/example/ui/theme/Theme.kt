package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ShidenDarkColorScheme = darkColorScheme(
    primary = ShidenViolet,
    onPrimary = ShidenOnViolet,
    primaryContainer = ShidenVioletContainer,
    onPrimaryContainer = ShidenTextPrimary,
    secondary = ShidenCyan,
    onSecondary = ShidenOnCyan,
    secondaryContainer = ShidenCyanContainer,
    onSecondaryContainer = ShidenTextPrimary,
    tertiary = ShidenAmber,
    onTertiary = ShidenBg,
    tertiaryContainer = ShidenAmberContainer,
    onTertiaryContainer = ShidenAmber,
    background = ShidenBg,
    onBackground = ShidenTextPrimary,
    surface = ShidenSurfaceLowest,
    onSurface = ShidenTextPrimary,
    surfaceVariant = ShidenSurface,
    onSurfaceVariant = ShidenTextSecondary,
    surfaceContainerLowest = ShidenSurfaceLowest,
    surfaceContainerLow = ShidenSurfaceLow,
    surfaceContainer = ShidenSurface,
    surfaceContainerHigh = ShidenSurfaceHigh,
    surfaceContainerHighest = ShidenSurfaceHighest,
    outline = ShidenOutline,
    outlineVariant = ShidenOutlineVariant,
    error = ShidenRose,
    onError = ShidenBg,
    errorContainer = ShidenRoseContainer,
    onErrorContainer = ShidenRose,
)

private val ShidenShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun ShidenTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ShidenDarkColorScheme,
        typography = ShidenTypography,
        shapes = ShidenShapes,
        content = content,
    )
}
