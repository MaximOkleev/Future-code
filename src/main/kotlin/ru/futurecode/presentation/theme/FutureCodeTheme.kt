package ru.futurecode.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ThemeMode(val label: String) {
    SYSTEM("Как в системе"), LIGHT("Светлая"), DARK("Тёмная"),
}

private val lightColors = lightColorScheme(
    primary = Color(0xFF6840B9), onPrimary = Color.White,
    primaryContainer = Color(0xFFE9DFFF), onPrimaryContainer = Color(0xFF351477),
    secondary = Color(0xFF5754A8), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4E2FF), onSecondaryContainer = Color(0xFF2C286B),
    tertiary = Color(0xFF226E49), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD8F4E3), onTertiaryContainer = Color(0xFF145437),
    error = Color(0xFFAE354C), onError = Color.White,
    errorContainer = Color(0xFFFFE0E5), onErrorContainer = Color(0xFF851C35),
    background = Color(0xFFF7F5FC), onBackground = Color(0xFF201B30),
    surface = Color(0xFFFCFAFF), onSurface = Color(0xFF201B30),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0EDF8), surfaceContainer = Color(0xFFFAF8FF),
    surfaceContainerHigh = Color(0xFFEDE7F7), surfaceContainerHighest = Color(0xFFE7E0F2),
    surfaceVariant = Color(0xFFE8E1F2), onSurfaceVariant = Color(0xFF5F576F),
    outline = Color(0xFF82788F), outlineVariant = Color(0xFFD9D0E6),
)

private val darkColors = darkColorScheme(
    primary = Color(0xFFBE9CFF), onPrimary = Color(0xFF28114D),
    primaryContainer = Color(0xFF49308D), onPrimaryContainer = Color(0xFFF1E8FF),
    secondary = Color(0xFFAAA9FF), onSecondary = Color(0xFF25215D),
    secondaryContainer = Color(0xFF343064), onSecondaryContainer = Color(0xFFE4E2FF),
    tertiary = Color(0xFF83DBA7), onTertiary = Color(0xFF0F3822),
    tertiaryContainer = Color(0xFF23513A), onTertiaryContainer = Color(0xFFBEF4D1),
    error = Color(0xFFFF9DAF), onError = Color(0xFF58182B),
    errorContainer = Color(0xFF542535), onErrorContainer = Color(0xFFFFD6DE),
    background = Color(0xFF11101B), onBackground = Color(0xFFF1EDF8),
    surface = Color(0xFF151321), onSurface = Color(0xFFF1EDF8),
    surfaceContainerLowest = Color(0xFF0D0C16),
    surfaceContainerLow = Color(0xFF191727), surfaceContainer = Color(0xFF211D30),
    surfaceContainerHigh = Color(0xFF29243B), surfaceContainerHighest = Color(0xFF322B47),
    surfaceVariant = Color(0xFF383149), onSurfaceVariant = Color(0xFFC1B9D2),
    outline = Color(0xFF9185A8), outlineVariant = Color(0xFF3D354F),
)

private val futureShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp), small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

@Composable
@Suppress("FunctionName")
fun FutureCodeTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(colorScheme = if (dark) darkColors else lightColors, shapes = futureShapes, content = content)
}
