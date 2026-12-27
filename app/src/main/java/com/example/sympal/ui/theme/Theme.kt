package com.example.sympal.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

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
    inverseSurface = SymPalInk,
    inverseOnSurface = SymPalCard,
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
        shapes = Shapes(
            extraSmall = RoundedCornerShape(10.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(20.dp),
            extraLarge = RoundedCornerShape(28.dp)
        ),
        content = content
    )
}
