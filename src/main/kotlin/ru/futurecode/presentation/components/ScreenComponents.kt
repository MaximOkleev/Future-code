package ru.futurecode.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ru.futurecode.domain.model.GoalStatus

val GoalStatus.label: String
    get() = when (this) {
        GoalStatus.CREATED -> "Создана"
        GoalStatus.ACTIVE -> "Активна"
        GoalStatus.COMPLETED -> "Завершена"
        GoalStatus.CANCELLED -> "Отменена"
    }

@Composable
@Suppress("FunctionName")
fun StatusLabel(status: GoalStatus, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (status) {
        GoalStatus.CREATED -> colors.surfaceVariant to colors.onSurfaceVariant
        GoalStatus.ACTIVE -> colors.primaryContainer to colors.onPrimaryContainer
        GoalStatus.COMPLETED -> colors.tertiaryContainer to colors.onTertiaryContainer
        GoalStatus.CANCELLED -> colors.errorContainer to colors.onErrorContainer
    }
    Surface(modifier = modifier, shape = MaterialTheme.shapes.small, color = container, contentColor = content) {
        Text(text = status.label, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
@Suppress("FunctionName")
fun EmptyState(title: String, description: String, modifier: Modifier = Modifier, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Box(modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            if (actionLabel != null && onAction != null) Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
@Suppress("FunctionName")
internal fun RetryErrorRow(message: String, onRetry: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
        OutlinedButton(onClick = onRetry) { Text("Повторить") }
    }
}
