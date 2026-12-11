package com.genggamdana.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = Navy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBE7F7),
    onPrimaryContainer = Navy,
    secondary = BlueMuted,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5EDF8),
    onSecondaryContainer = Navy,
    tertiary = FinanceColors.Income,
    onTertiary = Color.White,
    tertiaryContainer = FinanceColors.IncomeContainer,
    onTertiaryContainer = FinanceColors.Income,
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = Color(0xFFE8EEF6),
    onSurfaceVariant = LightMutedText,
    outline = Color(0xFF8B9AAF),
    outlineVariant = LightOutline,
    error = FinanceColors.Expense,
    onError = Color.White,
    errorContainer = FinanceColors.ExpenseContainer,
    onErrorContainer = FinanceColors.Expense
)

private val DarkColorScheme = darkColorScheme(
    primary = NavyLight,
    onPrimary = Navy,
    primaryContainer = NavySelected,
    onPrimaryContainer = DarkText,
    secondary = Color(0xFFB9CDE7),
    onSecondary = Navy,
    secondaryContainer = Color(0xFF30445E),
    onSecondaryContainer = DarkText,
    tertiary = Color(0xFF80DDB5),
    onTertiary = Color(0xFF003824),
    tertiaryContainer = Color(0xFF12563A),
    onTertiaryContainer = Color(0xFFB9F0D6),
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = Color(0xFF263A54),
    onSurfaceVariant = DarkMutedText,
    outline = Color(0xFF8395AC),
    outlineVariant = DarkOutline,
    error = Color(0xFFFFB3BF),
    onError = Color(0xFF65071D),
    errorContainer = Color(0xFF7B1930),
    onErrorContainer = Color(0xFFFFD9DE)
)

private val GenggamDanaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun GenggamDanaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = GenggamDanaTypography,
        shapes = GenggamDanaShapes,
        content = content
    )
}
