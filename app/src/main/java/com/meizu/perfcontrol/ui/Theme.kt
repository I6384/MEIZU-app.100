package com.meizu.perfcontrol.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AccentBlue = Color(0xFF2F7CF6)
val AccentOrange = Color(0xFFE86A33)
val AccentRed = Color(0xFFE5484D)
val AccentGreen = Color(0xFF2EA043)

private val DarkColors = darkColorScheme(
    primary = AccentBlue,
    secondary = AccentOrange,
    tertiary = AccentGreen,
    error = AccentRed,
    background = Color(0xFF0E1014),
    surface = Color(0xFF191C22),
    surfaceVariant = Color(0xFF252A33),
    outlineVariant = Color(0xFF2D323D),
    onBackground = Color(0xFFF0F2F5),
    onSurface = Color(0xFFF0F2F5),
    onSurfaceVariant = Color(0xFF8E95A2)
)

private val LightColors = lightColorScheme(
    primary = AccentBlue,
    secondary = AccentOrange,
    tertiary = AccentGreen,
    error = AccentRed,
    background = Color(0xFFF5F6F8),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEDEFF3),
    outlineVariant = Color(0xFFE6E8EE),
    onBackground = Color(0xFF1A1D21),
    onSurface = Color(0xFF1A1D21),
    onSurfaceVariant = Color(0xFF8A9099)
)

@Composable
fun MeizuPerfTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
