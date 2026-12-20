package com.screenlens.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Dark = darkColorScheme(
    primary = Color(0xFFB9B0FF),
    onPrimary = Color(0xFF241A8A),
    primaryContainer = Color(0xFF30267F),
    secondary = Color(0xFF6FE3D0),
    background = Color(0xFF0F0E17),
    surface = Color(0xFF0F0E17),
    surfaceContainerHigh = Color(0xFF1C1B29),
    error = Color(0xFFFF6B6B),
)

private val Light = lightColorScheme(
    primary = Color(0xFF5B4BFF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE3DFFF),
    secondary = Color(0xFF00A896),
    background = Color(0xFFFBFAFF),
    surface = Color(0xFFFBFAFF),
    surfaceContainerHigh = Color(0xFFEFEDFB),
    error = Color(0xFFD93636),
)

@Composable
fun ScreenLensTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
