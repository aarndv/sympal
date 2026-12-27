package com.example.sympal.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SymPalColorScheme = lightColorScheme(
    primary = SymPalOcean,
    onPrimary = Color.White,
    primaryContainer = SymPalAqua,
    onPrimaryContainer = SymPalOcean,
    secondary = SymPalTeal,
    onSecondary = Color.White,
    secondaryContainer = SymPalMint,
    onSecondaryContainer = SymPalInk,
    tertiary = SymPalAmber,
    onTertiary = Color.White,
    tertiaryContainer = SymPalAmberSoft,
    onTertiaryContainer = SymPalInk,
    background = SymPalBackground,
    onBackground = SymPalInk,
    surface = SymPalCard,
    onSurface = SymPalInk,
    surfaceVariant = SymPalAqua,
    onSurfaceVariant = SymPalMuted,
    surfaceContainerLowest = SymPalCard,
    surfaceContainerLow = SymPalCard,
    surfaceContainer = SymPalCloud,
    surfaceContainerHigh = SymPalAqua,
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
