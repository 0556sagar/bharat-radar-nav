package com.bharatradarnav.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF155EEF), onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE7FF), onPrimaryContainer = Color(0xFF001A43),
    secondary = Color(0xFF007E87), onSecondary = Color.White,
    tertiary = Color(0xFFE09A24),
    background = Color(0xFFF5F7FB), onBackground = Color(0xFF171C26),
    surface = Color.White, onSurface = Color(0xFF171C26),
    surfaceVariant = Color(0xFFE9EDF5), onSurfaceVariant = Color(0xFF454D5C),
    error = Color(0xFFBA1A1A), onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFAFC6FF), onPrimary = Color(0xFF002D69),
    primaryContainer = Color(0xFF15458E), onPrimaryContainer = Color(0xFFDCE7FF),
    secondary = Color(0xFF80D5D8), onSecondary = Color(0xFF003738),
    tertiary = Color(0xFFFFBD66),
    background = Color(0xFF0A1020), onBackground = Color(0xFFE8ECF5),
    surface = Color(0xFF111A2B), onSurface = Color(0xFFE8ECF5),
    surfaceVariant = Color(0xFF273247), onSurfaceVariant = Color(0xFFC2CAD9),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005)
)

@Composable
fun BharatRadarNavTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
