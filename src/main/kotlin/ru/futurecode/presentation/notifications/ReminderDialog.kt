package ru.futurecode.presentation.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.ZoneId
import java.time.Instant
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import ru.futurecode.domain.model.Reminder
import ru.futurecode.presentation.components.UtilityGlyph
import ru.futurecode.presentation.components.UtilityGlyphIcon
import ru.futurecode.presentation.components.UtilityGlyphTile
import ru.futurecode.presentation.components.formatDeadline

@Composable
@Suppress("FunctionName")
fun ReminderDialog(
    reminder: Reminder,
    onOpen: () -> Unit,
    onReschedule: () -> Unit,
    onComplete: () -> Unit,
    onDismiss: () -> Unit,
    busy: Boolean = false,
    error: String? = null,
    zone: ZoneId = ZoneId.systemDefault(),
    now: Instant = Instant.now(),
    onSnooze: ((Long) -> Unit)? = null,
    onCenter: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val overdue = reminder.task.deadline < now
    var snoozeMenu by remember(reminder.id) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        modifier = Modifier.widthIn(max = 480.dp),
        shape = RoundedCornerShape(20.dp),
        containerColor = colors.surfaceContainer,
        title = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                UtilityGlyphTile(UtilityGlyph.BELL, colors.primary)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Напоминание", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(if (overdue) "Срок этапа истёк" else "Приближается срок этапа", style = MaterialTheme.typography.bodySmall, color = if (overdue) colors.error else colors.onSurfaceVariant)
                }
            }
        },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(Modifier.fillMaxWidth(), color = colors.surfaceContainerLow, shape = RoundedCornerShape(12.dp)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(reminder.task.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                        Text("Цель: ${reminder.goalTitle}", color = colors.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            UtilityGlyphIcon(UtilityGlyph.CALENDAR, colors.primary)
                            Text("Срок: ${formatDeadline(reminder.task.deadline, zone)}", color = if (overdue) colors.error else colors.onSurface)
                        }
                    }
                }
                if (error != null) {
                    Text(error, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = colors.error)
                }
                Button(onClick = onOpen, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        UtilityGlyphIcon(UtilityGlyph.OPEN, colors.onPrimary)
                        Text("Открыть задачу")
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = onReschedule, enabled = !busy, modifier = Modifier.weight(1f)) {
                        Text("Перенести срок")
                    }
                    if (onSnooze != null) {
                        Box(Modifier.weight(1f)) {
                            OutlinedButton(onClick = { snoozeMenu = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                Text("Напомнить позже ▾")
                            }
                            DropdownMenu(expanded = snoozeMenu && !busy, onDismissRequest = { snoozeMenu = false }) {
                                listOf(5L, 15L, 30L, 60L).forEach { minutes ->
                                    DropdownMenuItem(text = { Text("Через $minutes мин.") }, onClick = {
                                        snoozeMenu = false
                                        onSnooze(minutes)
                                    })
                                }
                            }
                        }
                    }
                }
                OutlinedButton(onClick = onComplete, enabled = !busy, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        UtilityGlyphIcon(UtilityGlyph.CHECK, colors.primary)
                        Text(if (busy) "Сохранение…" else "Отметить выполненной")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    UtilityGlyphIcon(UtilityGlyph.CLOSE, colors.onSurfaceVariant, Modifier.size(16.dp))
                    Text("Закрыть", color = colors.onSurfaceVariant)
                }
            }
        },
        dismissButton = {
            if (onCenter != null) TextButton(onClick = onCenter, enabled = !busy) { Text("Все уведомления") }
        },
    )
}
