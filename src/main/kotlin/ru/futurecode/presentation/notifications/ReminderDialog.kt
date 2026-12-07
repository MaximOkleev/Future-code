package ru.futurecode.presentation.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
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
import ru.futurecode.domain.model.Reminder
import ru.futurecode.presentation.components.UtilityGlyph
import ru.futurecode.presentation.components.UtilityGlyphIcon
import ru.futurecode.presentation.components.UtilityGlyphTile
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
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        shape = RoundedCornerShape(20.dp),
        containerColor = colors.surfaceContainer,
        title = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                UtilityGlyphTile(UtilityGlyph.BELL, colors.primary)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Напоминание", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text("Приближается срок этапа", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 350.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(Modifier.fillMaxWidth(), color = colors.surfaceContainerLow, shape = RoundedCornerShape(12.dp)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(reminder.task.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                        Text("Цель: ${reminder.goalTitle}", color = colors.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            UtilityGlyphIcon(UtilityGlyph.CALENDAR, colors.primary)
                            Text("Срок: ${formatDeadline(reminder.task.deadline, zone)}", color = colors.onSurface)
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
                OutlinedButton(onClick = onReschedule, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        UtilityGlyphIcon(UtilityGlyph.CALENDAR, colors.primary)
                        Text("Перенести срок")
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
            TextButton(onClick = onDismiss, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    UtilityGlyphIcon(UtilityGlyph.CLOSE, colors.onSurfaceVariant)
                    Text("Закрыть", color = colors.onSurfaceVariant)
                }
            }
        },
    )
}
