package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = KickGreen,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF1B382B),
    onPrimaryContainer = Color(0xFF80FFAD),
    secondary = KickGreen,
    onSecondary = Color.Black,
    tertiary = NeonCyan,
    background = Color(0xFF0F1015),
    onBackground = Color(0xFFF3F4F8),
    surface = Color(0xFF181A20),
    onSurface = Color(0xFFF3F4F8),
    surfaceVariant = Color(0xFF22252E),
    onSurfaceVariant = Color(0xFFA0A5B5),
    outline = Color(0xFF383C4D),
    error = LiveRed
)

private val LightColorScheme = lightColorScheme(
    primary = KickGreenDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8F5E9),
    onPrimaryContainer = Color(0xFF1B5E20),
    secondary = KickGreen,
    onSecondary = Color.White,
    tertiary = NeonPurple,
    background = Color(0xFFF4F5F8),
    onBackground = Color(0xFF101828),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF101828),
    surfaceVariant = Color(0xFFEAECF0),
    onSurfaceVariant = Color(0xFF475467),
    outline = Color(0xFFD0D5DD),
    error = LiveRed
)

@Composable
fun MyApplicationTheme(
    appThemeMode: String = "DARK",
    content: @Composable () -> Unit
) {
    val darkTheme = when (appThemeMode) {
        "LIGHT" -> false
        "SYSTEM" -> isSystemInDarkTheme()
        else -> true
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
