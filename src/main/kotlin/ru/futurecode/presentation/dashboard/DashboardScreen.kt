package ru.futurecode.presentation.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.Clock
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
import ru.futurecode.presentation.components.GoalProgress
import ru.futurecode.presentation.components.formatDeadline

@Composable
fun DashboardScreen(
    goalService: GoalService,
    taskService: TaskService,
    clock: Clock,
    changes: Flow<Unit>,
    onOpenGoal: (Long) -> Unit,
) {
    var details by remember { mutableStateOf<List<GoalDetails>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var revision by remember { mutableStateOf(0) }
    LaunchedEffect(changes, revision) {
        changes.onStart { emit(Unit) }.collectLatest {
            loading = true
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
                    details = loaded
                }
            }
            loading = false
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (loading && details.isEmpty()) CircularProgressIndicator()
        if (error != null) {
            Text(checkNotNull(error), color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = { revision++ }) { Text("Повторить") }
        }
        val active = details.filter { it.goal.status == GoalStatus.ACTIVE }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Всего целей · ${details.size}", style = MaterialTheme.typography.titleMedium)
            Text("Активных · ${active.size}", style = MaterialTheme.typography.titleMedium)
            Text("Достигнуто · ${details.count { it.goal.status == GoalStatus.COMPLETED }}", style = MaterialTheme.typography.titleMedium)
        }
        Text("Активные цели", style = MaterialTheme.typography.titleLarge)
        if (!loading && active.isEmpty()) EmptyState("Активных целей пока нет", "Создайте и активируйте цель в разделе «Цели».")
        active.forEach { goal ->
            Card(onClick = { onOpenGoal(goal.goal.id) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(goal.goal.title, style = MaterialTheme.typography.titleMedium)
                    Text("Срок · ${formatDeadline(goal.goal.deadline, clock.zone)}")
                    GoalProgress(goal.progress, Modifier.fillMaxWidth())
                }
            }
        }
        Text("Ближайшие этапы", style = MaterialTheme.typography.titleLarge)
        val upcoming = active.flatMap { group -> group.tasks.filterNot(Task::completed).map { group.goal to it } }
            .sortedBy { it.second.deadline }.take(5)
        if (!loading && upcoming.isEmpty()) EmptyState("Ближайших этапов нет", "Задачи активных целей появятся здесь.")
        upcoming.forEach { (goal, task) ->
            Card(onClick = { onOpenGoal(goal.id) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(task.title, style = MaterialTheme.typography.titleMedium)
                    Text(goal.title, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = "${if (task.deadline < clock.instant()) "Просрочено · " else ""}${formatDeadline(task.deadline, clock.zone)}",
                        color = if (task.deadline < clock.instant()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
