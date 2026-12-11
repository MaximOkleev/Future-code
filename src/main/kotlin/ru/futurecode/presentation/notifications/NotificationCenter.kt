package ru.futurecode.presentation.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import ru.futurecode.notifications.ReminderEntry
import ru.futurecode.notifications.ReminderState
import ru.futurecode.presentation.components.EmptyState
import ru.futurecode.presentation.components.UtilityGlyph
import ru.futurecode.presentation.components.UtilityGlyphTile
import ru.futurecode.presentation.components.formatDeadline

@Composable
@Suppress("FunctionName")
fun NotificationCenter(
    entries: List<ReminderEntry>,
    now: Instant,
    zone: ZoneId,
    loading: Boolean,
    error: String?,
    onClose: () -> Unit,
    onRefresh: () -> Unit,
    onActions: (ReminderEntry) -> Unit,
    onOpenGoal: (Long) -> Unit,
) {
    var filter by remember { mutableStateOf(0) }
    val colors = MaterialTheme.colorScheme
    val visible = entries.filter {
        when (filter) {
            1 -> it.state == ReminderState.PENDING
            2 -> it.state == ReminderState.SNOOZED
            3 -> it.state !in listOf(ReminderState.PENDING, ReminderState.SNOOZED, ReminderState.UPCOMING)
            else -> true
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = colors.surfaceContainer,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                UtilityGlyphTile(UtilityGlyph.BELL, colors.primary)
                Column {
                    Text("Центр уведомлений", fontWeight = FontWeight.SemiBold)
                    Text("Ожидают: ${entries.count { it.state == ReminderState.PENDING }} · Отложено: ${entries.count { it.state == ReminderState.SNOOZED }}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Все", "Ожидают", "Отложены", "История").forEachIndexed { index, label ->
                        if (filter == index) {
                            androidx.compose.material3.Button(onClick = { filter = index }) { Text(label) }
                        } else {
                            OutlinedButton(onClick = { filter = index }) { Text(label) }
                        }
                    }
                }
                if (error != null) {
                    Text(error, color = colors.error)
                    TextButton(onClick = onRefresh) { Text("Повторить") }
                }
                if (loading) Text("Обновление…", color = colors.onSurfaceVariant)
                if (visible.isEmpty()) {
                    if (!loading && error == null) EmptyState("Здесь пока пусто", "Подходящие напоминания появятся здесь.")
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 350.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visible, key = { it.reminder.id }) { entry ->
                            val reminder = entry.reminder
                            val overdue = entry.state == ReminderState.PENDING && reminder.deadlineSnapshot < now
                            val accent = when {
                                overdue -> colors.error
                                entry.state == ReminderState.PENDING -> colors.primary
                                entry.state == ReminderState.SNOOZED -> colors.secondary
                                entry.state == ReminderState.COMPLETED -> colors.tertiary
                                else -> colors.onSurfaceVariant
                            }
                            Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow)) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(if (overdue) "Просрочено" else entry.state.label, color = accent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    Text(reminder.task.title, fontWeight = FontWeight.SemiBold)
                                    Text(reminder.goalTitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                    Text("Срок: ${formatDeadline(reminder.deadlineSnapshot, zone)}", color = accent, style = MaterialTheme.typography.bodySmall)
                                    if (entry.state == ReminderState.SNOOZED) entry.snoozedUntil?.let {
                                        Text("Повтор: ${formatDeadline(it, zone)}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (entry.state == ReminderState.DISMISSED) entry.dismissedAt?.let {
                                        Text("Закрыто: ${formatDeadline(it, zone)}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (entry.state == ReminderState.PENDING) {
                                        TextButton(onClick = { onActions(entry) }) { Text("Действия ›") }
                                    } else {
                                        TextButton(onClick = { onOpenGoal(reminder.task.goalId) }) { Text("Открыть цель ›") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Закрыть") } },
        dismissButton = { TextButton(onClick = onRefresh) { Text("Обновить") } },
    )
}
