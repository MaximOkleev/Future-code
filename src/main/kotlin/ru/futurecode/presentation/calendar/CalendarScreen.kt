package ru.futurecode.presentation.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.onStart
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.service.GoalService
import ru.futurecode.domain.service.Outcome
import ru.futurecode.domain.service.TaskService
import ru.futurecode.presentation.components.FutureGlyph
import ru.futurecode.presentation.components.FutureGlyphTile

private data class CalendarDeadline(
    val goalId: Long,
    val goalTitle: String,
    val title: String,
    val deadline: Instant,
    val isGoal: Boolean,
    val completed: Boolean,
    val cancelled: Boolean,
)

private enum class DeadlineKind { TASK, GOAL, OVERDUE, COMPLETED, CANCELLED }

private fun CalendarDeadline.kind(now: Instant): DeadlineKind = when {
    cancelled -> DeadlineKind.CANCELLED
    completed -> DeadlineKind.COMPLETED
    deadline < now -> DeadlineKind.OVERDUE
    isGoal -> DeadlineKind.GOAL
    else -> DeadlineKind.TASK
}

@Composable
private fun DeadlineKind.tint(): Color {
    val colors = MaterialTheme.colorScheme
    return when (this) {
        DeadlineKind.TASK -> colors.primary
        DeadlineKind.GOAL -> colors.secondary
        DeadlineKind.OVERDUE -> colors.error
        DeadlineKind.COMPLETED -> colors.tertiary
        DeadlineKind.CANCELLED -> colors.outline
    }
}

private val russian = Locale.forLanguageTag("ru-RU")
private val monthFormat = DateTimeFormatter.ofPattern("LLLL uuuu", russian)
private val dateFormat = DateTimeFormatter.ofPattern("d MMMM uuuu", russian)
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", russian)

@Composable
@Suppress("FunctionName")
fun CalendarScreen(
    goalService: GoalService,
    taskService: TaskService,
    clock: Clock,
    changes: Flow<Unit>,
    onOpenGoal: (Long) -> Unit,
) {
    var now by remember(clock) { mutableStateOf(clock.instant()) }
    val today = now.atZone(clock.zone).toLocalDate()
    var month by remember(clock) { mutableStateOf(YearMonth.from(today)) }
    var selected by remember(clock) { mutableStateOf(today) }
    var includeClosed by remember { mutableStateOf(false) }
    var deadlines by remember { mutableStateOf<List<CalendarDeadline>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var revision by remember { mutableStateOf(0) }

    LaunchedEffect(clock) {
        while (true) {
            now = clock.instant()
            delay(30.seconds)
        }
    }

    LaunchedEffect(goalService, taskService, changes, revision) {
        changes.onStart { emit(Unit) }.collectLatest {
            loading = true
            error = null
            val loaded = mutableListOf<CalendarDeadline>()
            when (val result = goalService.list()) {
                is Outcome.Failure -> error = result.message
                is Outcome.Success -> for (goal in result.value) {
                    loaded.add(CalendarDeadline(goal.id, goal.title, goal.title, goal.deadline,
                        true, goal.status == GoalStatus.COMPLETED, goal.status == GoalStatus.CANCELLED))
                    when (val tasks = taskService.list(goal.id)) {
                        is Outcome.Failure -> {
                            error = tasks.message
                            break
                        }
                        is Outcome.Success -> loaded.addAll(tasks.value.map { task ->
                            CalendarDeadline(goal.id, goal.title, task.title, task.deadline,
                                false, task.completed, goal.status == GoalStatus.CANCELLED)
                        })
                    }
                }
            }
            if (error == null) deadlines = loaded
            loading = false
        }
    }

    val visible = deadlines.filter { includeClosed || (!it.completed && !it.cancelled) }
    val grouped = visible.groupBy { it.deadline.atZone(clock.zone).toLocalDate() }
    val monthCount = visible.count { YearMonth.from(it.deadline.atZone(clock.zone)) == month }
    val selectedDeadlines = grouped[selected].orEmpty().sortedBy(CalendarDeadline::deadline)
    val colors = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Планирование", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text("Сроки целей и этапов в одном календаре", style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant)
        }
        if (error != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${error.orEmpty()}${if (deadlines.isNotEmpty()) " Показаны последние загруженные данные." else ""}",
                    Modifier.weight(1f), color = colors.error)
                TextButton(onClick = { revision++ }) { Text("Повторить") }
            }
        }
        if (loading && deadlines.isEmpty()) CircularProgressIndicator()
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 700.dp) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top) {
                    MonthCard(month, selected, today, grouped, now, monthCount, includeClosed,
                        onIncludeClosed = { includeClosed = it },
                        onMonth = { month = it; selected = it.atDay(1) },
                        onToday = { month = YearMonth.from(today); selected = today },
                        onSelect = { selected = it }, modifier = Modifier.weight(1.7f))
                    EventsCard(selected, selectedDeadlines, now, clock, loading, error != null,
                        onOpenGoal, Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MonthCard(month, selected, today, grouped, now, monthCount, includeClosed,
                        onIncludeClosed = { includeClosed = it },
                        onMonth = { month = it; selected = it.atDay(1) },
                        onToday = { month = YearMonth.from(today); selected = today },
                        onSelect = { selected = it }, modifier = Modifier.fillMaxWidth())
                    EventsCard(selected, selectedDeadlines, now, clock, loading, error != null,
                        onOpenGoal, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
@Suppress("FunctionName")
private fun MonthCard(
    month: YearMonth,
    selected: LocalDate,
    today: LocalDate,
    grouped: Map<LocalDate, List<CalendarDeadline>>,
    now: Instant,
    monthCount: Int,
    includeClosed: Boolean,
    onIncludeClosed: (Boolean) -> Unit,
    onMonth: (YearMonth) -> Unit,
    onToday: () -> Unit,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Card(modifier, colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(onClick = { onMonth(month.minusMonths(1)) },
                    modifier = Modifier.semantics { contentDescription = "Предыдущий месяц" },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)) { Text("‹") }
                Text(monthFormat.format(month).replaceFirstChar(Char::titlecase), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center)
                OutlinedButton(onClick = { onMonth(month.plusMonths(1)) },
                    modifier = Modifier.semantics { contentDescription = "Следующий месяц" },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)) { Text("›") }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Событий за месяц: $monthCount", Modifier.weight(1f),
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onToday) { Text("Сегодня") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach { day ->
                    Text(day, Modifier.weight(1f), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                }
            }
            val offset = month.atDay(1).dayOfWeek.value - 1
            val weeks = (offset + month.lengthOfMonth() + 6) / 7
            repeat(weeks) { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(7) { weekday ->
                        val number = week * 7 + weekday - offset + 1
                        if (number !in 1..month.lengthOfMonth()) {
                            Box(Modifier.weight(1f).height(64.dp))
                        } else {
                            val date = month.atDay(number)
                            DayCell(date, date == selected, date == today, grouped[date].orEmpty(), now,
                                onClick = { onSelect(date) }, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CalendarLegend(DeadlineKind.TASK, "Этапы")
                    CalendarLegend(DeadlineKind.GOAL, "Цели")
                    CalendarLegend(DeadlineKind.OVERDUE, "Просрочено")
                }
                if (includeClosed) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CalendarLegend(DeadlineKind.COMPLETED, "Выполнено")
                        CalendarLegend(DeadlineKind.CANCELLED, "Отменено")
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = includeClosed, onCheckedChange = onIncludeClosed)
                Text("Показывать выполненное и отменённое", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
@Suppress("FunctionName")
private fun DayCell(
    date: LocalDate,
    chosen: Boolean,
    today: Boolean,
    events: List<CalendarDeadline>,
    now: Instant,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val kinds = events.map { it.kind(now) }.distinct().sortedBy { it.ordinal }
    val description = "${dateFormat.format(date)}. Событий: ${events.size}." +
        (if (today) " Сегодня." else "") + (if (chosen) " Выбрано." else "")
    Card(onClick = onClick, modifier = modifier.height(64.dp).semantics { contentDescription = description },
        shape = MaterialTheme.shapes.small,
        border = if (today || chosen) BorderStroke(1.dp, colors.primary) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (chosen) colors.primaryContainer else colors.surfaceContainerLow,
            contentColor = if (chosen) colors.onPrimaryContainer else colors.onSurface)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (chosen || today) FontWeight.Bold else FontWeight.Medium)
            if (events.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    kinds.take(3).forEach { kind ->
                        Box(Modifier.size(5.dp).background(kind.tint(), CircleShape))
                    }
                }
                Text(events.size.toString(), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
@Suppress("FunctionName")
private fun CalendarLegend(kind: DeadlineKind, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(7.dp).background(kind.tint(), CircleShape))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
@Suppress("FunctionName")
private fun EventsCard(
    selected: LocalDate,
    events: List<CalendarDeadline>,
    now: Instant,
    clock: Clock,
    loading: Boolean,
    hasError: Boolean,
    onOpenGoal: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Card(modifier, colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                FutureGlyphTile(FutureGlyph.CALENDAR, colors.primary)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("События дня", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(dateFormat.format(selected), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
            Text("Всего: ${events.size}", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            HorizontalDivider(color = colors.outlineVariant)
            if (events.isEmpty() && !loading && !hasError) {
                Text("На этот день ничего не запланировано", fontWeight = FontWeight.Medium)
                Text("Выберите другую дату или добавьте этап в разделе «Цели».",
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            events.forEach { item ->
                val kind = item.kind(now)
                val accent = kind.tint()
                val label = when (kind) {
                    DeadlineKind.TASK -> "Этап цели"
                    DeadlineKind.GOAL -> "Срок цели"
                    DeadlineKind.OVERDUE -> if (item.isGoal) "Цель просрочена" else "Этап просрочен"
                    DeadlineKind.COMPLETED -> "Выполнено"
                    DeadlineKind.CANCELLED -> "Отменено"
                }
                Card(onClick = { onOpenGoal(item.goalId) }, modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHigh)) {
                    Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(Modifier.size(7.dp).background(accent, CircleShape))
                            Text(label, Modifier.weight(1f), color = accent, style = MaterialTheme.typography.labelSmall)
                            Text(timeFormat.format(item.deadline.atZone(clock.zone)),
                                style = MaterialTheme.typography.labelMedium)
                        }
                        Text(item.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        if (!item.isGoal) Text(item.goalTitle, style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant)
                        Text("Открыть цель ›", color = colors.primary, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
