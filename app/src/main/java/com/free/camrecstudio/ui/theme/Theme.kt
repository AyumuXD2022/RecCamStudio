package com.free.camrecstudio.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

// Esquema de color siempre oscuro, con los colores de CamRecStudio.
// No usamos "color dinámico" para que la app se vea igual en todos los teléfonos.
private val CamRecColorScheme = darkColorScheme(
    primary = RecordRed,
    onPrimary = TextPrimary,
    secondary = SelectionBlue,
    onSecondary = TextPrimary,
    background = Background,
    onBackground = TextPrimary,
    surface = Surface,
    onSurface = TextPrimary,
    surfaceVariant = Surface,
    onSurfaceVariant = TextSecondary,
    outline = Border,
)

@Composable
fun CamRecStudioTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CamRecColorScheme,
        typography = Typography,
        content = content
    )
}