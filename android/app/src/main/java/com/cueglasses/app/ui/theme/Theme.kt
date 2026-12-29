package com.cueglasses.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val CueDarkBackground = Color(0xFF0B0D10)
val CueDarkSurface = Color(0xFF161B22)
val CueDarkOnSurface = Color(0xFFF4F7FA)
val CueDarkOnSurfaceVariant = Color(0xFFD5DEE8)
val CueDarkPrimary = Color(0xFF7CDBD5)
val CueDarkOnPrimary = Color(0xFF042422)
val CueDarkOutline = Color(0xFF9AABBD)
val CueDarkError = Color(0xFFFFB4AB)
val CueDarkHome = Color(0xFF7DDEA0)

val CueLightBackground = Color(0xFFF5F7F8)
val CueLightSurface = Color(0xFFFFFFFF)
val CueLightOnSurface = Color(0xFF12171C)
val CueLightOnSurfaceVariant = Color(0xFF3A4654)
val CueLightPrimary = Color(0xFF0C6B66)
val CueLightOnPrimary = Color(0xFFFFFFFF)
val CueLightOutline = Color(0xFF5C6B7A)
val CueLightError = Color(0xFFB3261E)
val CueLightHome = Color(0xFF1B7A3A)

private val CueDark = darkColorScheme(
    primary = CueDarkPrimary,
    onPrimary = CueDarkOnPrimary,
    primaryContainer = Color(0xFF1B3F3C),
    onPrimaryContainer = CueDarkOnSurface,
    secondary = CueDarkOnSurfaceVariant,
    onSecondary = CueDarkBackground,
    background = CueDarkBackground,
    onBackground = CueDarkOnSurface,
    surface = CueDarkSurface,
    onSurface = CueDarkOnSurface,
    surfaceVariant = Color(0xFF222933),
    onSurfaceVariant = CueDarkOnSurfaceVariant,
    surfaceContainer = Color(0xFF1C232C),
    surfaceContainerHigh = Color(0xFF232B36),
    outline = CueDarkOutline,
    outlineVariant = Color(0xFF3A4552),
    error = CueDarkError,
    onError = Color(0xFF3B0907),
)

private val CueLight = lightColorScheme(
    primary = CueLightPrimary,
    onPrimary = CueLightOnPrimary,
    primaryContainer = Color(0xFFD4EFED),
    onPrimaryContainer = Color(0xFF062E2C),
    secondary = CueLightOnSurfaceVariant,
    onSecondary = CueLightOnPrimary,
    background = CueLightBackground,
    onBackground = CueLightOnSurface,
    surface = CueLightSurface,
    onSurface = CueLightOnSurface,
    surfaceVariant = Color(0xFFE4EAED),
    onSurfaceVariant = CueLightOnSurfaceVariant,
    surfaceContainer = Color(0xFFEEF2F4),
    surfaceContainerHigh = Color(0xFFE6EBEE),
    outline = CueLightOutline,
    outlineVariant = Color(0xFFC5CED6),
    error = CueLightError,
    onError = Color(0xFFFFFFFF),
)

@Composable
fun CueGlassesTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) CueDark else CueLight
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    MaterialTheme(
        colorScheme = colors,
        content = content,
    )
}
