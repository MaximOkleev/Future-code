package ru.futurecode.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
@Suppress("FunctionName")
internal fun AchievementDialog(goalTitle: String, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var entered by remember(goalTitle) { mutableStateOf(false) }
    LaunchedEffect(goalTitle) { entered = true }
    val scale by animateFloatAsState(if (entered) 1f else 0.8f, tween(280), label = "Achievement icon")
    AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.widthIn(max = 460.dp),
        containerColor = colors.surfaceContainer,
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
                        .size(64.dp).background(colors.tertiary.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    UtilityGlyphIcon(UtilityGlyph.CHECK, colors.tertiary, Modifier.size(40.dp))
                }
                Text("Цель достигнута. Отличная работа!", style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, color = colors.onSurface)
                Text(goalTitle, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                    color = colors.onSurfaceVariant)
                Text("100%", style = MaterialTheme.typography.displaySmall, color = colors.tertiary, fontWeight = FontWeight.Bold)
                FutureProgressTrack(100, colors.tertiary, Modifier.fillMaxWidth())
                Text("Все этапы завершены. Результат сохранён в истории достижений.",
                    color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        },
        confirmButton = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Button(onClick = onClose) { Text("Продолжить") }
            }
        },
    )
}
