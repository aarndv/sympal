package com.example.sympal.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.sympal.R

val AlloFontFamily = FontFamily(
    Font(R.font.allo_regular, FontWeight.Normal),
    Font(R.font.allo_medium, FontWeight.Medium),
    Font(R.font.allo_semibold, FontWeight.SemiBold),
    Font(R.font.allo_bold, FontWeight.Bold)
)

private val BaseTypography = Typography()

val Typography = Typography(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = AlloFontFamily),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = AlloFontFamily),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = AlloFontFamily),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = AlloFontFamily),
    headlineMedium = TextStyle(
        fontFamily = AlloFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 29.sp,
        lineHeight = 33.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = AlloFontFamily),
    titleLarge = TextStyle(
        fontFamily = AlloFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontFamily = AlloFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 24.sp
    ),
    titleSmall = TextStyle(
        fontFamily = AlloFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = AlloFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = AlloFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = AlloFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = AlloFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    labelMedium = TextStyle(
        fontFamily = AlloFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = AlloFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp
    )
)
