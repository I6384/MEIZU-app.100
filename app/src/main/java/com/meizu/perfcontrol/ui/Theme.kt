package com.meizu.perfcontrol.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AccentBlue = Color(0xFF2F81F7)
val AccentOrange = Color(0xFFE07A2E)
val AccentRed = Color(0xFFE5484D)
val AccentGreen = Color(0xFF2EA043)

private val DarkColors = darkColorScheme(
    primary = AccentBlue,
    secondary = AccentOrange,
    tertiary = AccentGreen,
    error = AccentRed,
    background = Color(0xFF0D1117),
    surface = Color(0xFF161B22),
    surfaceVariant = Color(0xFF21262D),
    outlineVariant = Color(0xFF30363D),
    onBackground = Color(0xFFE6EDF3),
    onSurface = Color(0xFFE6EDF3),
    onSurfaceVariant = Color(0xFF8B949E)
)

private val LightColors = lightColorScheme(
    primary = AccentBlue,
    secondary = AccentOrange,
    tertiary = AccentGreen,
    error = AccentRed,
    background = Color(0xFFF6F8FA),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEAEEF2),
    outlineVariant = Color(0xFFD0D7DE),
    onBackground = Color(0xFF1F2328),
    onSurface = Color(0xFF1F2328),
    onSurfaceVariant = Color(0xFF59636E)
)

@Composable
fun MeizuPerfTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
