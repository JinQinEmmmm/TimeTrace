package com.timetrace.storage.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF3D6BFF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8EEFF),
    onPrimaryContainer = Color(0xFF1B2F7A),
    secondary = Color(0xFF16A36A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2F6EC),
    onSecondaryContainer = Color(0xFF0F5A3C),
    background = Color(0xFFF4F6FB),
    onBackground = Color(0xFF111827),
    surface = Color.White,
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFEEF2F8),
    onSurfaceVariant = Color(0xFF5B6678),
    outline = Color(0xFFDDE3EE),
    error = Color(0xFFE5484D),
    onError = Color.White,
    errorContainer = Color(0xFFFDE8E8),
    onErrorContainer = Color(0xFFB42318)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7C9BFF),
    onPrimary = Color(0xFF0B1533),
    primaryContainer = Color(0xFF233566),
    onPrimaryContainer = Color(0xFFDCE6FF),
    secondary = Color(0xFF4CC38A),
    onSecondary = Color(0xFF06281A),
    secondaryContainer = Color(0xFF12382A),
    onSecondaryContainer = Color(0xFFC7F2DD),
    background = Color(0xFF0E131B),
    onBackground = Color(0xFFE6EAF2),
    surface = Color(0xFF161C26),
    onSurface = Color(0xFFE6EAF2),
    surfaceVariant = Color(0xFF1E2633),
    onSurfaceVariant = Color(0xFFA3AEC2),
    outline = Color(0xFF2A3444),
    error = Color(0xFFFF6B6E),
    onError = Color(0xFF3A0A0B),
    errorContainer = Color(0xFF4A1B1D),
    onErrorContainer = Color(0xFFFFDAD8)
)

@Composable
fun TimeTraceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
