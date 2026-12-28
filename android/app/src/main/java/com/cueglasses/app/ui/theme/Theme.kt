package com.cueglasses.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val CueDark = darkColorScheme(
    primary = Color(0xFF7CDBD5),
    onPrimary = Color(0xFF06201E),
    background = Color(0xFF0B0D10),
    onBackground = Color(0xFFE8EDF2),
    surface = Color(0xFF14181E),
    onSurface = Color(0xFFE8EDF2),
    secondary = Color(0xFF8EA0B5),
    error = Color(0xFFFF8A80),
)

@Composable
fun CueGlassesTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CueDark,
        content = content,
    )
}
