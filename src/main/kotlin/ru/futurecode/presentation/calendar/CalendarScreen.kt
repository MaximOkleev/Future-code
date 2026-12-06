package ru.futurecode.presentation.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.onStart
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.service.GoalService
import ru.futurecode.domain.service.Outcome
import ru.futurecode.domain.service.TaskService
import ru.futurecode.presentation.components.EmptyState
import ru.futurecode.presentation.components.formatDeadline

private data class CalendarDeadline(
    val goalId: Long,
    val goalTitle: String,
    val title: String,
    val deadline: Instant,
    val isGoal: Boolean,
    val completed: Boolean,
    val cancelled: Boolean,
)

@Composable
fun CalendarScreen(
    goalService: GoalService,
    taskService: TaskService,
    clock: Clock,
    changes: Flow<Unit>,
    onOpenGoal: (Long) -> Unit,
) {
    val today = LocalDate.now(clock)
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var selected by remember { mutableStateOf(today) }
    var includeClosed by remember { mutableStateOf(false) }
    var deadlines by remember { mutableStateOf<List<CalendarDeadline>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var revision by remember { mutableStateOf(0) }
    LaunchedEffect(changes, revision) {
        changes.onStart { emit(Unit) }.collectLatest {
            loading = true
            error = null
            val loaded = mutableListOf<CalendarDeadline>()
            when (val result = goalService.list()) {
                is Outcome.Failure -> error = result.message
                is Outcome.Success -> for (goal in result.value) {
                    loaded.add(
                        CalendarDeadline(
                            goal.id, goal.title, goal.title, goal.deadline,
                            isGoal = true,
                            completed = goal.status == GoalStatus.COMPLETED,
                            cancelled = goal.status == GoalStatus.CANCELLED,
                        ),
                    )
                    when (val tasks = taskService.list(goal.id)) {
                        is Outcome.Failure -> {
                            error = tasks.message
                            break
                        }
                        is Outcome.Success -> loaded.addAll(tasks.value.map { task ->
                            CalendarDeadline(
                                goal.id, goal.title, task.title, task.deadline,
                                isGoal = false,
                                completed = task.completed,
                                cancelled = goal.status == GoalStatus.CANCELLED,
                            )
                        })
                    }
                }
            }
            deadlines = if (error == null) loaded else emptyList()
            loading = false
        }
    }

    val visible = deadlines.filter { includeClosed || (!it.completed && !it.cancelled) }
    val grouped = visible.groupBy { it.deadline.atZone(clock.zone).toLocalDate() }
    val monthFormat = remember { DateTimeFormatter.ofPattern("LLLL uuuu", Locale.forLanguageTag("ru-RU")) }
    val dateFormat = remember { DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.forLanguageTag("ru-RU")) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (error != null) {
            Text(checkNotNull(error), color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = { revision++ }) { Text("Повторить") }
        }
        if (loading) CircularProgressIndicator()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                modifier = Modifier.semantics { contentDescription = "Предыдущий месяц" },
                onClick = {
                    month = month.minusMonths(1)
                    selected = month.atDay(1)
                },
            ) { Text("←") }
            Text(
                monthFormat.format(month).replaceFirstChar(Char::titlecase),
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            OutlinedButton(
                modifier = Modifier.semantics { contentDescription = "Следующий месяц" },
                onClick = {
                    month = month.plusMonths(1)
                    selected = month.atDay(1)
                },
            ) { Text("→") }
            OutlinedButton(onClick = {
                month = YearMonth.from(today)
                selected = today
            }) { Text("Сегодня") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = includeClosed, onCheckedChange = { includeClosed = it })
            Text("Показывать выполненное и отменённое")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
            }
        }
        val offset = month.atDay(1).dayOfWeek.value - 1
        val weekCount = (offset + month.lengthOfMonth() + 6) / 7
        repeat(weekCount) { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(7) { weekday ->
                    val day = week * 7 + weekday - offset + 1
                    if (day !in 1..month.lengthOfMonth()) {
                        Column(Modifier.weight(1f)) {}
                    } else {
                        val date = month.atDay(day)
                        val count = grouped[date]?.size ?: 0
                        val chosen = date == selected
                        Card(
                            onClick = { selected = date },
                            modifier = Modifier.weight(1f).heightIn(min = 70.dp).semantics {
                                contentDescription = "${dateFormat.format(date)}. Сроков: $count"
                            },
                            colors = CardDefaults.cardColors(
                                containerColor = if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                contentColor = if (chosen) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            ),
                        ) {
                            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(day.toString(), style = MaterialTheme.typography.titleMedium)
                                if (date == today) Text("Сегодня", style = MaterialTheme.typography.labelSmall)
                                if (count > 0) Text("Сроков: $count", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
        Text(dateFormat.format(selected), style = MaterialTheme.typography.titleLarge)
        val selectedDeadlines = grouped[selected].orEmpty().sortedBy(CalendarDeadline::deadline)
        if (!loading && error == null && selectedDeadlines.isEmpty()) {
            EmptyState("Сроков на этот день нет", "Выберите другой день в календаре.")
        }
        selectedDeadlines.forEach { item ->
            Card(onClick = { onOpenGoal(item.goalId) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        when {
                            item.cancelled -> "Отменено"
                            item.completed -> "Выполнено"
                            item.isGoal -> "Срок цели"
                            else -> "Этап цели «${item.goalTitle}»"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(formatDeadline(item.deadline, clock.zone))
                }
            }
        }
    }
}
