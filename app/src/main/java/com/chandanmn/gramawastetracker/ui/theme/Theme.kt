package com.chandanmn.gramawastetracker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val GramaLightColors = lightColorScheme(
    primary = Color(0xFF0E7C66),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB9E6D3),
    onPrimaryContainer = Color(0xFF063F35),
    secondary = Color(0xFFE2A72E),
    onSecondary = Color(0xFF2B2107),
    secondaryContainer = Color(0xFFFFE6A6),
    onSecondaryContainer = Color(0xFF473300),
    tertiary = Color(0xFF2C6EA3),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD3E9FF),
    onTertiaryContainer = Color(0xFF062F4E),
    error = Color(0xFFD24A43),
    background = Color(0xFFF8FAF7),
    onBackground = Color(0xFF17211E),
    surface = Color.White,
    onSurface = Color(0xFF17211E),
    surfaceVariant = Color(0xFFE3ECE7),
    onSurfaceVariant = Color(0xFF42524C),
    outline = Color(0xFF7E9189)
)

@Composable
fun GramaWasteTrackerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GramaLightColors,
        content = content
    )
}

