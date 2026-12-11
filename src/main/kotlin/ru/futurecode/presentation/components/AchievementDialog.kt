package ru.futurecode.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
@Suppress("FunctionName")
internal fun AchievementDialog(onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = colors.surfaceContainer,
        title = { Text("Цель достигнута. Отличная работа!", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("100%", style = MaterialTheme.typography.displaySmall, color = colors.tertiary, fontWeight = FontWeight.Bold)
                FutureProgressTrack(100, colors.tertiary, Modifier.fillMaxWidth())
                Text("Все этапы завершены. Результат сохранён в истории достижений.", color = colors.onSurfaceVariant)
            }
        },
        confirmButton = { Button(onClick = onClose) { Text("Продолжить") } },
    )
}
