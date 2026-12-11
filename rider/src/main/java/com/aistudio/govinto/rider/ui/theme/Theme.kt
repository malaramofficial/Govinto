package com.aistudio.govinto.rider.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = BrandBlueLight,
    onPrimaryContainer = BrandBlueDeep,
    secondary = SwooshOrange,
    onSecondary = DarkNavy,
    secondaryContainer = SwooshOrangeLight,
    onSecondaryContainer = Color(0xFF7A4A00),
    tertiary = SuccessGreen,
    onTertiary = Color.White,
    tertiaryContainer = SuccessGreenLight,
    onTertiaryContainer = Color(0xFF0E4D24),
    error = NewOrderRed,
    onError = Color.White,
    errorContainer = NewOrderRedLight,
    onErrorContainer = Color(0xFF7A1610),
    background = AppBackground,
    onBackground = InkText,
    surface = CardSurface,
    onSurface = InkText,
    surfaceVariant = BrandBluePale,
    onSurfaceVariant = MutedText,
    outline = CardBorder,
    outlineVariant = CardBorder
)

private val RiderTypography = Typography(
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold)
)

/**
 * ALWAYS light, whatever the phone's dark-mode setting (same call as the
 * vendor app): the brand look is royal blue on white, and following the
 * system theme made the greeting/bottom-nav unreadable dark-on-dark on
 * Rohit's phone (2026-12-11 screenshot).
 */
@Composable
fun GoVintoRiderTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = RiderTypography,
        content = content
    )
}
