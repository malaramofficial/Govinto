package com.aistudio.govinto.vendor.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    secondary = SwooshOrange,
    onSecondary = DarkNavy,
    tertiary = BrandBlueLight,
    background = Color.White,
    surface = Color.White
)

/**
 * Light theme is forced: several screens hardcode light surfaces and
 * DarkNavy text, so the system dark theme made the header unreadable.
 * Revisit only when every screen is theme-colour driven.
 */
@Composable
fun GoVintoVendorTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LightColors, content = content)
}
