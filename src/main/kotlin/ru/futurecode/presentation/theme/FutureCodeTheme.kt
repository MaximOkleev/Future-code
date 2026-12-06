package ru.futurecode.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class ThemeMode(val label: String) {
    SYSTEM("Как в системе"),
    LIGHT("Светлая"),
    DARK("Тёмная"),
}

private val lightColors = lightColorScheme(
    primary = Color(0xFF5746A1),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE7DFFF),
    onPrimaryContainer = Color(0xFF251556),
    secondary = Color(0xFF5C5670),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE7DFF8),
    onSecondaryContainer = Color(0xFF231E36),
    background = Color(0xFFFAF8FE),
    onBackground = Color(0xFF211E29),
    surface = Color(0xFFFAF8FE),
    onSurface = Color(0xFF211E29),
    surfaceContainerLow = Color(0xFFF4EFFA),
    surfaceContainer = Color(0xFFEFE9F5),
    surfaceVariant = Color(0xFFE8E1EF),
    onSurfaceVariant = Color(0xFF4A4455),
    outline = Color(0xFF777081),
    outlineVariant = Color(0xFFCBC3D4),
)

private val darkColors = darkColorScheme(
    primary = Color(0xFFCFC1FF),
    onPrimary = Color(0xFF32206A),
    primaryContainer = Color(0xFF46358A),
    onPrimaryContainer = Color(0xFFE8DFFF),
    secondary = Color(0xFFCDC3DF),
    onSecondary = Color(0xFF353049),
    secondaryContainer = Color(0xFF48405D),
    onSecondaryContainer = Color(0xFFEADFFB),
    background = Color(0xFF15131B),
    onBackground = Color(0xFFEAE3EF),
    surface = Color(0xFF15131B),
    onSurface = Color(0xFFEAE3EF),
    surfaceContainerLow = Color(0xFF1E1A25),
    surfaceContainer = Color(0xFF241F2D),
    surfaceVariant = Color(0xFF4A4456),
    onSurfaceVariant = Color(0xFFCDC4D5),
    outline = Color(0xFFA099AC),
    outlineVariant = Color(0xFF4A4456),
)

@Composable
fun FutureCodeTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val useDarkColors = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (useDarkColors) darkColors else lightColors,
        content = content,
    )
}
