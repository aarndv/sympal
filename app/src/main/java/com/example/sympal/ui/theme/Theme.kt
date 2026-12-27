package com.example.sympal.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SymPalColorScheme = lightColorScheme(
    primary = SymPalTeal,
    onPrimary = Color.White,
    primaryContainer = SymPalTealSoft,
    onPrimaryContainer = SymPalTealDeep,
    secondary = SymPalAmber,
    onSecondary = Color.White,
    secondaryContainer = SymPalAmberSoft,
    onSecondaryContainer = SymPalInk,
    tertiary = SymPalMuted,
    onTertiary = Color.White,
    background = SymPalBackground,
    onBackground = SymPalInk,
    surface = SymPalCard,
    onSurface = SymPalInk,
    surfaceVariant = SymPalTealSoft,
    onSurfaceVariant = SymPalMuted,
    surfaceContainerLowest = SymPalCard,
    surfaceContainerLow = SymPalCard,
    surfaceContainer = SymPalBackground,
    surfaceContainerHigh = SymPalTealSoft,
    surfaceContainerHighest = SymPalBorder,
    outline = SymPalMuted,
    outlineVariant = SymPalBorder
)

@Composable
fun SympalTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SymPalColorScheme,
        typography = Typography,
        content = content
    )
}
