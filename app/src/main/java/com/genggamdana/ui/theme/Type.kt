package com.genggamdana.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.genggamdana.R

@OptIn(ExperimentalTextApi::class)
private fun jakartaFont(weight: FontWeight) = Font(
    resId = R.font.plus_jakarta_sans,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

private val PlusJakartaSans = FontFamily(
    jakartaFont(FontWeight.Normal),
    jakartaFont(FontWeight.Medium),
    jakartaFont(FontWeight.SemiBold),
    jakartaFont(FontWeight.Bold)
)

private fun danaTextStyle(
    size: Int,
    lineHeight: Int,
    weight: FontWeight = FontWeight.Normal
) = TextStyle(
    fontFamily = PlusJakartaSans,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp
)

val GenggamDanaTypography = Typography(
    displayLarge = danaTextStyle(40, 50, FontWeight.Bold),
    displayMedium = danaTextStyle(34, 44, FontWeight.Bold),
    displaySmall = danaTextStyle(30, 38, FontWeight.Bold),
    headlineLarge = danaTextStyle(28, 36, FontWeight.Bold),
    headlineMedium = danaTextStyle(24, 32, FontWeight.Bold),
    headlineSmall = danaTextStyle(22, 30, FontWeight.SemiBold),
    titleLarge = danaTextStyle(20, 28, FontWeight.SemiBold),
    titleMedium = danaTextStyle(16, 24, FontWeight.SemiBold),
    titleSmall = danaTextStyle(14, 20, FontWeight.SemiBold),
    bodyLarge = danaTextStyle(16, 24),
    bodyMedium = danaTextStyle(14, 21),
    bodySmall = danaTextStyle(12, 18),
    labelLarge = danaTextStyle(14, 20, FontWeight.SemiBold),
    labelMedium = danaTextStyle(12, 18, FontWeight.Medium),
    labelSmall = danaTextStyle(10, 14, FontWeight.Medium)
)
