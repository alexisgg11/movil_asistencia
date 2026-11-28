package com.example.movil_final.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private fun roboto(size: Int, height: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = FontFamily.SansSerif, fontSize = size.sp, lineHeight = height.sp, fontWeight = weight
)

val Typography = Typography(
    headlineLarge = roboto(41, 45, FontWeight.Bold),
    headlineMedium = roboto(29, 36, FontWeight(650)),
    headlineSmall = roboto(24, 31, FontWeight(650)),
    titleLarge = roboto(22, 28, FontWeight.SemiBold),
    titleMedium = roboto(18, 24, FontWeight(650)),
    titleSmall = roboto(16, 21, FontWeight(650)),
    bodyLarge = roboto(16, 22),
    bodyMedium = roboto(14, 20),
    bodySmall = roboto(12, 17),
    labelLarge = roboto(14, 20, FontWeight(620)),
    labelMedium = roboto(12, 16, FontWeight.Medium),
    labelSmall = roboto(11, 15)
)

