package ru.futurecode.presentation.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import ru.futurecode.presentation.components.GoalProgress
import ru.futurecode.presentation.components.formatDeadline

@Composable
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
    LaunchedEffect(changes, revision) {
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
            history = if (error == null) loaded.sortedByDescending { it.goal.completedAt ?: Instant.MIN } else emptyList()
            loading = false
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (loading && history.isEmpty()) CircularProgressIndicator()
        if (error != null) {
            Text(checkNotNull(error), color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = { revision++ }) { Text("Повторить") }
        }
        if (!loading && error == null && history.isEmpty()) {
            EmptyState("Достижения впереди", "Завершённые цели и пройденные этапы сохранятся здесь.")
        }
        if (history.isNotEmpty()) {
            Text(
                "Достигнуто целей · ${history.size}     Выполнено этапов · ${history.sumOf { it.tasks.count(Task::completed) }}",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        history.forEach { details ->
            val goal = details.goal
            Card(onClick = { onOpenGoal(goal.id) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(goal.title, style = MaterialTheme.typography.titleLarge)
                    if (goal.description.isNotBlank()) Text(goal.description)
                    Text("Начало пути · ${formatDeadline(goal.createdAt, clock.zone)}")
                    Text(
                        goal.completedAt?.let { "Цель достигнута · ${formatDeadline(it, clock.zone)}" }
                            ?: "Дата завершения не указана",
                    )
                    GoalProgress(details.progress, Modifier.fillMaxWidth())
                    HorizontalDivider()
                    details.tasks.forEach { task ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(task.position.toString(), color = MaterialTheme.colorScheme.primary)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(task.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    task.completedAt?.let { "Выполнено · ${formatDeadline(it, clock.zone)}" }
                                        ?: if (task.completed) "Выполнено, дата не указана" else "Этап не выполнен",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text("Плановый срок · ${formatDeadline(task.deadline, clock.zone)}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
