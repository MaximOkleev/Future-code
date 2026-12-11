package ru.futurecode.presentation.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import ru.futurecode.domain.model.GoalDetails
import ru.futurecode.domain.model.Task

@Composable
@Suppress("FunctionName")
internal fun ActivityCard(details: List<GoalDetails>, now: Instant, zone: ZoneId) {
    val colors = MaterialTheme.colorScheme
    val today = now.atZone(zone).toLocalDate()
    val days = (6L downTo 0L).map { today.minusDays(it) }
    val counts = details.asSequence().flatMap { it.tasks }.filter(Task::completed).mapNotNull { it.completedAt }
        .filter { it <= now }.groupingBy { it.atZone(zone).toLocalDate() }.eachCount()
    val values = days.map { counts[it] ?: 0 }
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    val formatter = DateTimeFormatter.ofPattern("dd.MM", Locale.ROOT)
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Активность за 7 дней", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Выполнено этапов: ${values.sum()}", color = colors.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                days.forEachIndexed { index, day ->
                    val count = values[index]
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(count.toString(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Box(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(6.dp)).background(colors.surfaceContainerLow), contentAlignment = Alignment.BottomCenter) {
                            if (count > 0) Box(Modifier.fillMaxWidth().height((64f * count / max).dp).background(colors.tertiary))
                        }
                        Text(formatter.format(day), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                }
            }
            Text("По сохранённым датам выполнения существующих этапов.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}
