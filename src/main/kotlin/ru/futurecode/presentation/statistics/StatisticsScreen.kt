package ru.futurecode.presentation.statistics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import java.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import ru.futurecode.domain.model.ReportGroup
import ru.futurecode.domain.service.Outcome
import ru.futurecode.domain.service.StatisticsService
import ru.futurecode.presentation.components.EmptyState
import ru.futurecode.presentation.components.GoalProgress
import ru.futurecode.presentation.components.SelectField
import ru.futurecode.presentation.components.formatDeadline

@Composable
fun StatisticsScreen(service: StatisticsService, clock: Clock, changes: Flow<Unit>) {
    var groups by remember(service) { mutableStateOf<List<ReportGroup>>(emptyList()) }
    var loading by remember(service) { mutableStateOf(true) }
    var error by remember(service) { mutableStateOf<String?>(null) }
    var selectedGoalId by remember { mutableStateOf<Long?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun refresh() {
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

    LaunchedEffect(service, changes) {
        changes.onStart { emit(Unit) }.collectLatest { refresh() }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            "Динамика достижения целей",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        SelectField(
            label = "Цель",
            options = listOf<Long?>(null) + groups.map { it.goal.id },
            selected = selectedGoalId,
            onSelect = { selectedGoalId = it },
            optionLabel = { id -> groups.firstOrNull { it.goal.id == id }?.goal?.title ?: "Все активные цели" },
            modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(checkNotNull(error), Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { scope.launch { refresh() } }) { Text("Повторить") }
            }
        }
        if (loading && groups.isEmpty()) {
            CircularProgressIndicator()
        } else if (groups.isEmpty() && error == null) {
            EmptyState("Активных целей пока нет", "Активируйте цель, чтобы увидеть её этапы и прогресс.")
        } else {
            val visible = groups.filter { selectedGoalId == null || it.goal.id == selectedGoalId }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(visible, key = { it.goal.id }) { group -> ReportCard(group, clock) }
            }
        }
    }
}

@Composable
private fun ReportCard(group: ReportGroup, clock: Clock) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                group.goal.title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text("Срок цели — ${formatDeadline(group.goal.deadline, clock.zone)}")
            GoalProgress(group.progress, Modifier.fillMaxWidth())
            if (group.tasks.isEmpty()) {
                Text("Этапы пока не добавлены.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            group.tasks.forEach { task ->
                val current = task.id == group.currentTaskId
                val label = when {
                    task.completed -> "Выполнено"
                    current -> "Текущий этап"
                    else -> "Будущий этап"
                }
                val color = if (task.completed) Color.Gray else MaterialTheme.colorScheme.onSurface
                val weight = if (current) FontWeight.Bold else FontWeight.Normal
                val decoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        task.title,
                        color = color,
                        fontWeight = weight,
                        textDecoration = decoration,
                    )
                    Text(
                        "$label · ${formatDeadline(task.deadline, clock.zone)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = color,
                        fontWeight = weight,
                        textDecoration = decoration,
                    )
                }
            }
        }
    }
}
