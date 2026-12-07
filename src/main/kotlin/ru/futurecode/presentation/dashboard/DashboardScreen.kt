package ru.futurecode.presentation.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.onStart
import ru.futurecode.domain.model.GoalDetails
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.Task
import ru.futurecode.domain.service.GoalService
import ru.futurecode.domain.service.Outcome
import ru.futurecode.domain.service.TaskService
import ru.futurecode.presentation.components.EmptyState
import ru.futurecode.presentation.components.FutureGlyph
import ru.futurecode.presentation.components.FutureGlyphTile
import ru.futurecode.presentation.components.FutureProgressTrack
import ru.futurecode.presentation.components.formatDeadline

private data class DashboardMetric(val label: String, val value: Int, val accent: Color, val glyph: FutureGlyph)
private data class DashboardStage(val goal: GoalDetails, val task: Task, val current: Boolean)

@Composable
fun DashboardScreen(
    goalService: GoalService,
    taskService: TaskService,
    clock: Clock,
    changes: Flow<Unit>,
    onOpenGoal: (Long) -> Unit,
) {
    var details by remember(goalService) { mutableStateOf<List<GoalDetails>>(emptyList()) }
    var loading by remember(goalService) { mutableStateOf(true) }
    var error by remember(goalService) { mutableStateOf<String?>(null) }
    var revision by remember { mutableStateOf(0) }
    var now by remember(clock) { mutableStateOf(clock.instant()) }

    LaunchedEffect(clock) {
        while (true) {
            now = clock.instant()
            delay(30_000)
        }
    }

    LaunchedEffect(goalService, changes, revision) {
        loading = true
        changes.onStart { emit(Unit) }.collectLatest {
            error = null
            when (val result = goalService.list()) {
                is Outcome.Failure -> error = result.message
                is Outcome.Success -> {
                    val loaded = mutableListOf<GoalDetails>()
                    for (goal in result.value) {
                        when (val item = goalService.get(goal.id)) {
                            is Outcome.Success -> loaded.add(item.value)
                            is Outcome.Failure -> error = item.message
                        }
                    }
                    if (error == null) details = loaded
                }
            }
            loading = false
        }
    }

    val active = details.filter { it.goal.status == GoalStatus.ACTIVE }.sortedBy { it.goal.deadline }
    val completed = details.count { it.goal.status == GoalStatus.COMPLETED }
    val stages = active.flatMap { group ->
        val pending = group.tasks.filterNot(Task::completed).sortedBy { it.position }
        pending.mapIndexed { index, task -> DashboardStage(group, task, index == 0) }
    }.sortedBy { it.task.deadline }
    val overdue = stages.count { it.task.deadline < now }
    val colors = MaterialTheme.colorScheme
    val metrics = listOf(
        DashboardMetric("Всего целей", details.size, colors.primary, FutureGlyph.TARGET),
        DashboardMetric("Активные", active.size, colors.secondary, FutureGlyph.ACTIVE),
        DashboardMetric("Достигнутые", completed, colors.tertiary, FutureGlyph.SUCCESS),
        DashboardMetric("Просрочено этапов", overdue, colors.error, FutureGlyph.ALERT),
    )

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val metricColumns = if (maxWidth >= 660.dp) 4 else 2
        val goalColumns = if (maxWidth >= 680.dp) 2 else 1
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (loading && details.isEmpty()) CircularProgressIndicator()
            error?.let { failure ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(failure, Modifier.weight(1f), color = colors.error)
                    OutlinedButton(onClick = { revision++ }) { Text("Повторить") }
                }
            }

            if (!loading || details.isNotEmpty()) {
                metrics.chunked(metricColumns).forEach { group ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        group.forEach { metric -> MetricCard(metric, Modifier.weight(1f).fillMaxHeight()) }
                    }
                }
            }

            SectionHeading("Активные цели", "${active.size} в работе")
            if (!loading && active.isEmpty() && error == null) {
                EmptyState("Активных целей пока нет", "Создайте и активируйте цель в разделе «Цели».")
            }
            active.chunked(goalColumns).forEach { group ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    group.forEach { details ->
                        ActiveGoalCard(details, clock, now, Modifier.weight(1f).fillMaxHeight()) { onOpenGoal(details.goal.id) }
                    }
                    repeat(goalColumns - group.size) { Spacer(Modifier.weight(1f)) }
                }
            }

            if (!loading || details.isNotEmpty()) ActivityCard(details, now, clock.zone)

            SectionHeading("Ближайшие этапы", "${stages.size} осталось")
            if (!loading && stages.isEmpty() && error == null) {
                EmptyState("Ближайших этапов нет", "Задачи активных целей появятся здесь.")
            }
            stages.take(5).forEach { stage ->
                StageCard(stage, clock, now) { onOpenGoal(stage.goal.goal.id) }
            }
        }
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MetricCard(metric: DashboardMetric, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.heightIn(min = 100.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FutureGlyphTile(metric.glyph, metric.accent)
            Text(metric.value.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = metric.accent)
            Text(metric.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ActiveGoalCard(details: GoalDetails, clock: Clock, now: Instant, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val goal = details.goal
    val completed = details.tasks.count(Task::completed)
    val next = details.tasks.filterNot(Task::completed).minByOrNull { it.position }
    Card(
        onClick = onClick,
        modifier = modifier.heightIn(min = 140.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FutureGlyphTile(FutureGlyph.GOAL, colors.primary)
                Text(goal.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${details.progress}%", style = MaterialTheme.typography.titleLarge, color = colors.primary, fontWeight = FontWeight.Bold)
            }
            Text("Срок: ${formatDeadline(goal.deadline, clock.zone)}", style = MaterialTheme.typography.bodySmall, color = if (goal.deadline < now) colors.error else colors.onSurfaceVariant)
            FutureProgressTrack(details.progress, colors.primary)
            Text("$completed из ${details.tasks.size} этапов выполнено", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Text(
                next?.let { "Следующий: ${it.title}" } ?: "Добавьте первый этап",
                style = MaterialTheme.typography.bodySmall,
                color = if (next != null && next.deadline < now) colors.error else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StageCard(stage: DashboardStage, clock: Clock, now: Instant, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val overdue = stage.task.deadline < now
    val accent = if (overdue) colors.error else if (stage.current) colors.primary else colors.onSurfaceVariant
    val status = when {
        overdue -> "Просрочено"
        stage.current -> "Текущий этап"
        else -> "Будущий этап"
    }
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.height(36.dp).width(4.dp).clip(RoundedCornerShape(50)).background(accent))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stage.task.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stage.goal.goal.title, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(status, style = MaterialTheme.typography.labelMedium, color = accent)
                Text(formatDeadline(stage.task.deadline, clock.zone), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}
