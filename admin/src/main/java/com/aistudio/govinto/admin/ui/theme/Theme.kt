package com.aistudio.govinto.admin.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    secondary = SwooshOrange,
    onSecondary = DarkNavy,
    tertiary = BrandBlueLight,
    background = Color(0xFFF4F7FC),
    surface = Color.White
)

private val DarkColors = darkColorScheme(
    primary = BrandBlueLight,
    onPrimary = DarkNavy,
    secondary = SwooshOrange,
    onSecondary = DarkNavy,
    tertiary = BrandBlueDark,
    background = DarkNavy,
    surface = BrandBlueDark
)

@Composable
fun GoVintoAdminTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
