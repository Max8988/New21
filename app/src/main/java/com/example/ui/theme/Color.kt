package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val KickGreen = Color(0xFF4CAF50)
val KickGreenDark = Color(0xFF2E7D32)

val LiveRed = Color(0xFFFF3B30)
val NeonCyan = Color(0xFF00E5FF)
val NeonPurple = Color(0xFFD500F9)

val KickDarkBg: Color
    @Composable get() = MaterialTheme.colorScheme.background

val KickSurface: Color
    @Composable get() = MaterialTheme.colorScheme.surface

val KickSurfaceVariant: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceVariant

val KickContainerSecondary: Color
    @Composable get() = MaterialTheme.colorScheme.primaryContainer

val KickBorder: Color
    @Composable get() = MaterialTheme.colorScheme.outline

val TextPrimary: Color
    @Composable get() = MaterialTheme.colorScheme.onSurface

val TextSecondary: Color
    @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

val TextMuted: Color
    @Composable get() = MaterialTheme.colorScheme.outline
