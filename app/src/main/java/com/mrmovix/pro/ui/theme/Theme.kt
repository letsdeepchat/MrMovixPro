package com.mrmovix.pro.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Standard = darkColorScheme(
    primary = Color(0xFFFF6B3D),
    onPrimary = Color.White,
    secondary = Color(0xFFFFC145),
    background = Color(0xFF0E0F13),
    surface = Color(0xFF16181E),
    surfaceVariant = Color(0xFF23262E),
    onBackground = Color(0xFFECECEC),
    onSurface = Color(0xFFECECEC),
)

private val Kids = lightColorScheme(
    primary = Color(0xFF2E7DD7),
    onPrimary = Color.White,
    secondary = Color(0xFFFFB300),
    background = Color(0xFFF3F8FF),
    surface = Color.White,
    surfaceVariant = Color(0xFFE2ECFA),
)

@Composable
fun MrMovixTheme(kids: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (kids) Kids else Standard, typography = Typography(), content = content)
}
