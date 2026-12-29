package com.offlineaicamera.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkCameraPalette = darkColorScheme(
    primary = Color(0xFFFFD54F),
    onPrimary = Color(0xFF1A1A1A),
    secondary = Color(0xFF69F0AE),
    onSecondary = Color(0xFF102016),
    background = Color(0xFF000000),
    surface = Color(0xFF121212),
    onBackground = Color(0xFFFFFFFF),
    onSurface = Color(0xFFF2F2F2)
)

@Composable
fun OfflineAICameraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkCameraPalette,
        content = content
    )
}
