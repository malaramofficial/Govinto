package com.aistudio.govinto.vendor.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColors = lightColorScheme(
    primary = Navy,
    onPrimary = Cream,
    secondary = Gold,
    onSecondary = Navy,
    tertiary = NavyLight,
    background = Cream,
    surface = Cream
)

private val DarkColors = darkColorScheme(
    primary = Gold,
    onPrimary = Navy,
    secondary = Gold,
    onSecondary = Navy,
    tertiary = GoldLight,
    background = Navy,
    surface = NavyLight
)

@Composable
fun GoVintoVendorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
