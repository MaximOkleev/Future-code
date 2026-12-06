package ru.futurecode.presentation.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import java.time.ZoneId
import ru.futurecode.domain.model.Reminder
import ru.futurecode.presentation.components.formatDeadline

@Composable
fun ReminderDialog(
    reminder: Reminder,
    onOpen: () -> Unit,
    onReschedule: () -> Unit,
    onComplete: () -> Unit,
    onDismiss: () -> Unit,
    busy: Boolean = false,
    error: String? = null,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Приближается срок выполнения") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(reminder.task.title, style = MaterialTheme.typography.titleMedium)
                Text("Цель «${reminder.goalTitle}»")
                Text("Срок ${formatDeadline(reminder.task.deadline, zone)}")
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onOpen, enabled = !busy) { Text("Открыть задачу") }
                TextButton(onClick = onReschedule, enabled = !busy) { Text("Перенести срок") }
            }
        },
        confirmButton = {
            Button(onClick = onComplete, enabled = !busy) {
                Text(if (busy) "Сохранение…" else "Отметить выполненной")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Закрыть") }
        },
    )
}
