package com.example.resolver.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val ResolverTypography = Typography(
    displayLarge = TextStyle(
        fontSize = 34.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-1.3).sp,
        color = TextPrimary,
    ),
    headlineLarge = TextStyle(
        fontSize = 29.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.8).sp,
        color = TextPrimary,
    ),
    headlineMedium = TextStyle(
        fontSize = 23.sp,
        fontWeight = FontWeight.Bold,
        color = TextPrimary,
    ),
    titleLarge = TextStyle(
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        color = TextPrimary,
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        color = TextPrimary,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        color = TextPrimary,
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        color = TextSecondary,
    ),
    bodySmall = TextStyle(
        fontSize = 11.sp,
        color = TextMuted,
    ),
    labelSmall = TextStyle(
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp,
        color = TextMuted,
    ),
)
