package ru.futurecode.presentation.statistics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.onStart
import ru.futurecode.domain.model.ReportGroup
import ru.futurecode.domain.model.Task
import ru.futurecode.domain.service.Outcome
import ru.futurecode.domain.service.StatisticsService
import ru.futurecode.presentation.components.EmptyState
import ru.futurecode.presentation.components.FutureProgressTrack
import ru.futurecode.presentation.components.SelectField
import ru.futurecode.presentation.components.formatDeadline

@Composable
@Suppress("FunctionName")
fun StatisticsScreen(service: StatisticsService, clock: Clock, changes: Flow<Unit>) {
    var groups by remember(service) { mutableStateOf<List<ReportGroup>>(emptyList()) }
    var loading by remember(service) { mutableStateOf(true) }
    var error by remember(service) { mutableStateOf<String?>(null) }
    var selectedGoalId by remember(service) { mutableStateOf<Long?>(null) }
    var revision by remember(service) { mutableStateOf(0) }

    LaunchedEffect(service, changes, revision) {
        changes.onStart { emit(Unit) }.collectLatest {
            loading = true
            when (val result = service.report()) {
                is Outcome.Success -> {
                    groups = result.value
                    if (selectedGoalId != null && groups.none { it.goal.id == selectedGoalId }) {
                        selectedGoalId = null
                    }
                    error = null
                }
                is Outcome.Failure -> error = result.message
            }
            loading = false
        }
    }

    val visible = groups.filter { selectedGoalId == null || it.goal.id == selectedGoalId }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "heading") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Динамика достижения целей", style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
                Text("Прогресс и этапы всех активных целей", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (error != null) {
            item(key = "error") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${error.orEmpty()}${if (groups.isNotEmpty()) " Показаны последние загруженные данные." else ""}",
                        Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { revision++ }) { Text("Повторить") }
                }
            }
        }
        if (loading && groups.isEmpty()) {
            item(key = "loading") { CircularProgressIndicator() }
        } else if (groups.isEmpty() && error == null) {
            item(key = "empty") { EmptyState("Активных целей пока нет", "Активируйте цель, чтобы увидеть её этапы и прогресс.") }
        } else if (groups.isNotEmpty()) {
            item(key = "summary") { StatisticsSummary(groups) }
            item(key = "filter") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Цели и этапы", modifier = Modifier.weight(1f).semantics { heading() },
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text("${visible.size} из ${groups.size}", color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge)
                    }
                    SelectField(
                        label = "Цель",
                        options = listOf<Long?>(null) + groups.map { it.goal.id },
                        selected = selectedGoalId,
                        onSelect = { selectedGoalId = it },
                        optionLabel = { id -> groups.firstOrNull { it.goal.id == id }?.goal?.title ?: "Все активные цели" },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            items(visible, key = { "goal-${it.goal.id}" }) { group -> ReportCard(group, clock) }
        }
    }
}

@Composable
@Suppress("FunctionName")
private fun StatisticsSummary(groups: List<ReportGroup>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Обзор всех активных целей", style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 700.dp) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CompletionCard(groups, Modifier.weight(1f).fillMaxHeight())
                    ComparisonCard(groups, Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CompletionCard(groups, Modifier.fillMaxWidth())
                    ComparisonCard(groups, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
@Suppress("FunctionName")
private fun CompletionCard(groups: List<ReportGroup>, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val total = groups.sumOf { it.tasks.size }
    val completed = groups.sumOf { it.tasks.count(Task::completed) }
    val remaining = total - completed
    val percent = if (total == 0) 0 else ((completed.toLong() * 100 + total / 2) / total).toInt()
    val fraction = if (total == 0) 0f else completed.toFloat() / total
    Card(modifier, colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Выполнение этапов", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = 11.dp.toPx()
                        val diameter = (minOf(size.width, size.height) - stroke).coerceAtLeast(0f)
                        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                        val bounds = Size(diameter, diameter)
                        drawArc(colors.outlineVariant, -90f, 360f, false, topLeft, bounds, style = Stroke(stroke))
                        if (fraction > 0f) {
                            drawArc(colors.tertiary, -90f, 360f * fraction, false, topLeft, bounds,
                                style = Stroke(stroke, cap = StrokeCap.Round))
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$percent%", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("выполнено", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatLegend("Выполнено", completed, colors.tertiary)
                    StatLegend("Осталось", remaining, colors.outline)
                    Text("Всего этапов: $total", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                }
            }
            Text("Активных целей: ${groups.size}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
@Suppress("FunctionName")
private fun StatLegend(label: String, count: Int, color: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Text(count.toString(), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
@Suppress("FunctionName")
private fun ComparisonCard(groups: List<ReportGroup>, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Card(modifier, colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Прогресс по целям", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            val sorted = groups.sortedByDescending { it.progress }
            sorted.take(4).forEach { group ->
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(group.goal.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall)
                        Text("${group.progress}%", color = colors.primary, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge)
                    }
                    FutureProgressTrack(group.progress, colors.primary)
                }
            }
            if (sorted.size > 4) Text("Ещё ${sorted.size - 4} целей в отчёте ниже",
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
@Suppress("FunctionName")
private fun ReportCard(group: ReportGroup, clock: Clock) {
    val colors = MaterialTheme.colorScheme
    val completedColor = if (colors.background.luminance() < 0.5f) Color(0xFFBAB7C3) else Color(0xFF625F69)
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(group.goal.title, Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("${group.progress}%", style = MaterialTheme.typography.headlineSmall,
                    color = colors.primary, fontWeight = FontWeight.Bold)
            }
            FutureProgressTrack(group.progress, colors.primary)
            Text("${group.tasks.count(Task::completed)} из ${group.tasks.size} этапов выполнено · Срок цели: ${formatDeadline(group.goal.deadline, clock.zone)}",
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            HorizontalDivider(color = colors.outlineVariant)
            if (group.tasks.isEmpty()) {
                Text("Этапы пока не добавлены.", color = colors.onSurfaceVariant)
            }
            group.tasks.forEach { task ->
                val current = task.id == group.currentTaskId && !task.completed
                val label = when {
                    task.completed -> "Выполнено"
                    current -> "Текущий этап"
                    else -> "Будущий этап"
                }
                val color = if (task.completed) completedColor else colors.onSurface
                val weight = if (current) FontWeight.Bold else FontWeight.Normal
                val decoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val marker = when {
                        task.completed -> colors.tertiary
                        current -> colors.primary
                        else -> colors.outline
                    }
                    Box(Modifier.size(25.dp).background(marker.copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center) {
                        Text(if (task.completed) "✓" else task.position.toString(), color = marker,
                            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(task.title, color = color, fontWeight = weight, textDecoration = decoration,
                            style = MaterialTheme.typography.bodyMedium)
                        Text("$label · Срок: ${formatDeadline(task.deadline, clock.zone)}", color = color,
                            fontWeight = weight, textDecoration = decoration, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
