package com.example.movil_final.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val colors = lightColorScheme(
    primary = ActionBlue, onPrimary = Color.White,
    primaryContainer = PaleBlue, onPrimaryContainer = ActionBlue,
    secondary = Color(0xFF1263AC), onSecondary = Color.White,
    secondaryContainer = NavigationSelection, onSecondaryContainer = Navy,
    background = PageBackground, onBackground = Navy,
    surface = Color.White, onSurface = Navy,
    surfaceVariant = Color(0xFFF4F7FA), onSurfaceVariant = Muted,
    surfaceTint = Color.Transparent,
    surfaceContainer = Color.White, surfaceContainerLow = Color.White,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFF4F7FA),
    outline = Color(0xFF8795A6), outlineVariant = DividerBlue, error = Color(0xFFB3261E)
)
private val shapes = Shapes(
    extraSmall = RoundedCornerShape(7.dp), small = RoundedCornerShape(7.dp),
    medium = RoundedCornerShape(10.dp), large = RoundedCornerShape(14.dp), extraLarge = RoundedCornerShape(14.dp)
)

@Composable
fun AsistenciaQrTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = Typography, shapes = shapes, content = content)
}

