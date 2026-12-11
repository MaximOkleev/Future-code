package ru.futurecode.presentation.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.onStart
import ru.futurecode.domain.model.GoalDetails
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.Task
import ru.futurecode.domain.service.GoalService
import ru.futurecode.domain.service.Outcome
import ru.futurecode.domain.service.TaskService
import ru.futurecode.domain.service.progressPercent
import ru.futurecode.presentation.components.EmptyState
import ru.futurecode.presentation.components.FutureGlyph
import ru.futurecode.presentation.components.FutureGlyphTile
import ru.futurecode.presentation.components.FutureProgressTrack
import ru.futurecode.presentation.components.StatusLabel
import ru.futurecode.presentation.components.formatDeadline

@Composable
@Suppress("FunctionName")
fun HistoryScreen(
    goalService: GoalService,
    taskService: TaskService,
    clock: Clock,
    changes: Flow<Unit>,
    onOpenGoal: (Long) -> Unit,
) {
    var history by remember { mutableStateOf<List<GoalDetails>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var revision by remember { mutableStateOf(0) }
    val expanded = remember { mutableStateMapOf<Long, Boolean>() }
    LaunchedEffect(goalService, taskService, changes, revision) {
        changes.onStart { emit(Unit) }.collectLatest {
            loading = true
            error = null
            val loaded = mutableListOf<GoalDetails>()
            when (val goals = goalService.list()) {
                is Outcome.Failure -> error = goals.message
                is Outcome.Success -> for (goal in goals.value.filter { it.status == GoalStatus.COMPLETED }) {
                    when (val tasks = taskService.list(goal.id)) {
                        is Outcome.Failure -> {
                            error = tasks.message
                            break
                        }
                        is Outcome.Success -> loaded.add(GoalDetails(goal, tasks.value, progressPercent(tasks.value)))
                    }
                }
            }
            if (error == null) {
                history = loaded.sortedWith(compareByDescending<GoalDetails> { it.goal.completedAt ?: Instant.MIN }.thenByDescending { it.goal.id })
                expanded.keys.toList().filter { id -> history.none { it.goal.id == id } }.forEach { expanded.remove(it) }
            }
            loading = false
        }
    }
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Ваши достижения", style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
                Text("Каждый завершённый этап — часть вашего пути", style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant)
            }
        }
        if (error != null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(error.orEmpty(), color = colors.error)
                    OutlinedButton(onClick = { revision++ }) { Text("Повторить") }
                }
            }
        }
        if (loading && history.isEmpty()) {
            item { CircularProgressIndicator() }
        }
        if (!loading && error == null) {
            item { HistorySummary(history) }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Завершённые цели", modifier = Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text("Всего: ${history.size}", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                }
            }
            if (history.isEmpty()) {
                item { EmptyState("Достижения впереди", "Завершите все этапы цели, и здесь появится история вашего успеха.") }
            }
            items(history, key = { it.goal.id }) { details ->
                val id = details.goal.id
                val isExpanded = expanded[id] ?: (id == history.firstOrNull()?.goal?.id)
                AchievementCard(details, clock, isExpanded,
                    onToggle = { expanded[id] = !isExpanded }, onOpen = { onOpenGoal(id) })
            }
        }
    }
}

@Composable
@Suppress("FunctionName")
private fun HistorySummary(history: List<GoalDetails>) {
    val colors = MaterialTheme.colorScheme
    val completedTasks = history.sumOf { it.tasks.count(Task::completed) }
    val onTime = history.count { details -> details.goal.completedAt?.let { it <= details.goal.deadline } == true }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 630.dp) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HistoryMetric("Достигнуто целей", history.size, FutureGlyph.SUCCESS, colors.tertiary, Modifier.weight(1f).fillMaxHeight())
                HistoryMetric("Выполнено этапов", completedTasks, FutureGlyph.TARGET, colors.primary, Modifier.weight(1f).fillMaxHeight())
                HistoryMetric("Завершено в срок", onTime, FutureGlyph.CALENDAR, colors.secondary, Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HistoryMetric("Достигнуто целей", history.size, FutureGlyph.SUCCESS, colors.tertiary, Modifier.fillMaxWidth())
                HistoryMetric("Выполнено этапов", completedTasks, FutureGlyph.TARGET, colors.primary, Modifier.fillMaxWidth())
                HistoryMetric("Завершено в срок", onTime, FutureGlyph.CALENDAR, colors.secondary, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
@Suppress("FunctionName")
private fun HistoryMetric(label: String, value: Int, glyph: FutureGlyph, accent: Color, modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            FutureGlyphTile(glyph, accent)
            Text(value.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = accent)
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
@Suppress("FunctionName")
private fun AchievementCard(details: GoalDetails, clock: Clock, expanded: Boolean, onToggle: () -> Unit, onOpen: () -> Unit) {
    val goal = details.goal
    val colors = MaterialTheme.colorScheme
    val completion = goal.completedAt
    val onTime = completion?.let { it <= goal.deadline }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FutureGlyphTile(FutureGlyph.SUCCESS, colors.tertiary)
                Text(goal.title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold)
                StatusLabel(goal.status)
            }
            if (goal.description.isNotBlank()) {
                Text(goal.description, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Начало: ${formatDeadline(goal.createdAt, clock.zone)}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Text(completion?.let { "Завершена: ${formatDeadline(it, clock.zone)}" } ?: "Дата завершения не указана",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Text("Срок: ${formatDeadline(goal.deadline, clock.zone)}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${details.tasks.count(Task::completed)} из ${details.tasks.size} этапов выполнено",
                    modifier = Modifier.weight(1f), color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                Text("${details.progress}%", color = colors.tertiary, style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold)
            }
            FutureProgressTrack(details.progress, colors.tertiary)
            if (onTime != null) {
                Text(if (onTime) "Цель достигнута в срок" else "Цель достигнута после срока",
                    color = if (onTime) colors.tertiary else colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium)
            }
            HorizontalDivider(color = colors.outlineVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onToggle) { Text(if (expanded) "⌃  Свернуть этапы (${details.tasks.size})" else "⌄  Показать этапы (${details.tasks.size})") }
                TextButton(onClick = onOpen) { Text("Открыть цель ›") }
            }
            if (expanded) {
                if (details.tasks.isEmpty()) {
                    Text("Этапы отсутствуют", color = colors.onSurfaceVariant)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        details.tasks.forEachIndexed { index, task ->
                            AchievementStage(task, clock, index == details.tasks.lastIndex)
                        }
                    }
                }
            }
        }
    }
}

@Composable
@Suppress("FunctionName")
private fun AchievementStage(task: Task, clock: Clock, last: Boolean) {
    val colors = MaterialTheme.colorScheme
    val accent = if (task.completed) colors.tertiary else colors.outline
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(28.dp).background(accent.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
                Text(if (task.completed) "✓" else task.position.toString(), color = accent, fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.labelLarge)
            }
            if (!last) Box(Modifier.width(2.dp).height(32.dp).background(colors.outlineVariant))
        }
        Column(Modifier.weight(1f).padding(top = 3.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(task.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(task.completedAt?.let { "Выполнено: ${formatDeadline(it, clock.zone)}" }
                ?: if (task.completed) "Выполнено, дата не указана" else "Не выполнено",
                color = if (task.completed) colors.tertiary else colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Text("Плановый срок: ${formatDeadline(task.deadline, clock.zone)}", color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
        }
    }
}
