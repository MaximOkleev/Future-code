package ru.futurecode.presentation.goals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import ru.futurecode.domain.model.Goal
import ru.futurecode.domain.model.GoalDetails
import ru.futurecode.domain.model.GoalDraft
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.Task
import ru.futurecode.domain.model.TaskDraft
import ru.futurecode.domain.service.deadlinePrecision
import ru.futurecode.domain.service.GoalService
import ru.futurecode.domain.service.GoalTemplateUseCases
import ru.futurecode.domain.service.Outcome
import ru.futurecode.domain.service.TaskService
import ru.futurecode.presentation.components.ConfirmDialog
import ru.futurecode.presentation.components.EmptyState
import ru.futurecode.presentation.components.RetryErrorRow
import ru.futurecode.presentation.components.FutureGlyph
import ru.futurecode.presentation.components.FutureGlyphTile
import ru.futurecode.presentation.components.FutureProgressTrack
import ru.futurecode.presentation.components.FormDialog
import ru.futurecode.presentation.components.FormField
import ru.futurecode.presentation.components.SelectField
import ru.futurecode.presentation.components.StatusLabel
import ru.futurecode.presentation.components.DeadlineFields
import ru.futurecode.presentation.components.DeadlineInput
import ru.futurecode.presentation.components.DeadlineResolution
import ru.futurecode.presentation.components.formatDeadline
import ru.futurecode.presentation.components.label

data class GoalOpenRequest(val goalId: Long, val taskId: Long? = null)

private data class Confirmation(
    val title: String,
    val message: String,
    val destructive: Boolean = false,
    val action: suspend () -> String?,
)

@Composable
@Suppress("FunctionName")
fun GoalsScreen(
    goalService: GoalService,
    taskService: TaskService,
    clock: Clock,
    changes: Flow<Unit>,
    openRequest: GoalOpenRequest?,
    onRequestHandled: (GoalOpenRequest) -> Unit,
    onMessage: (String) -> Unit,
    onAchievement: (String) -> Unit,
    templates: GoalTemplateUseCases? = null,
) {
    var goals by remember { mutableStateOf<List<Goal>>(emptyList()) }
    var summaries by remember { mutableStateOf<Map<Long, GoalDetails>>(emptyMap()) }
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var details by remember { mutableStateOf<GoalDetails?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var revision by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<GoalStatus?>(null) }
    var ascending by remember { mutableStateOf(true) }
    var editor by remember { mutableStateOf<ItemEditor?>(null) }
    var editorError by remember { mutableStateOf<String?>(null) }
    var templateOpen by remember { mutableStateOf(false) }
    var templateError by remember { mutableStateOf<String?>(null) }
    var copying by remember { mutableStateOf<Goal?>(null) }
    var confirmation by remember { mutableStateOf<Confirmation?>(null) }
    var busy by remember { mutableStateOf(false) }
    var now by remember(clock) { mutableStateOf(clock.instant()) }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()

    LaunchedEffect(clock) {
        while (true) {
            now = clock.instant()
            delay(30.seconds)
        }
    }
    LaunchedEffect(selectedId) { scroll.scrollTo(0) }

    fun edit(item: ItemEditor) {
        editorError = null
        editor = item
    }
    fun taskEditor(goalId: Long, task: Task? = null, copy: Boolean = false): ItemEditor {
        val lastDeadline = details?.takeIf { it.goal.id == goalId }?.tasks?.lastOrNull()?.deadline
        val deadline = if (copy || task == null) {
            (lastDeadline?.plus(1, ChronoUnit.MINUTES) ?: clock.instant().plus(1, ChronoUnit.DAYS)).deadlinePrecision(clock.zone)
        } else task.deadline
        return ItemEditor(
            heading = if (copy) "Копирование задачи" else if (task == null) "Новая задача" else "Редактирование задачи",
            title = task?.title.orEmpty(),
            description = task?.description.orEmpty(),
            deadline = deadline,
        ) { name, description, due, _ ->
            val draft = TaskDraft(name, description, due)
            val result = when {
                task == null -> taskService.create(goalId, draft)
                copy -> taskService.copy(task.id, draft)
                else -> taskService.update(task.id, draft)
            }
            result.failure()
        }
    }
    fun launchAction(action: suspend () -> String?) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val failure = action()
                if (failure != null) onMessage(failure)
                revision++
            } finally {
                busy = false
            }
        }
    }
    fun createGoal() {
        edit(ItemEditor("Новая цель", "", "", clock.instant().plus(7, ChronoUnit.DAYS).deadlinePrecision(clock.zone), GoalStatus.CREATED) { name, description, due, status ->
            when (val result = goalService.create(GoalDraft(name, description, due), status ?: GoalStatus.CREATED)) {
                is Outcome.Failure -> result.message
                is Outcome.Success -> {
                    selectedId = result.value.id
                    null
                }
            }
        })
    }

    LaunchedEffect(goalService, changes, selectedId, revision) {
        changes.onStart { emit(Unit) }.collectLatest {
            loading = true
            loadError = null
            val id = selectedId
            if (id == null) {
                when (val result = goalService.listDetails()) {
                    is Outcome.Failure -> loadError = result.message
                    is Outcome.Success -> {
                        goals = result.value.map { it.goal }
                        summaries = result.value.associateBy { it.goal.id }
                    }
                }
            } else {
                details = when (val result = goalService.get(id)) {
                    is Outcome.Success -> result.value
                    is Outcome.Failure -> {
                        loadError = result.message
                        null
                    }
                }
            }
            loading = false
        }
    }
    LaunchedEffect(openRequest) {
        val request = openRequest ?: return@LaunchedEffect
        selectedId = request.goalId
        when (val result = goalService.get(request.goalId)) {
            is Outcome.Success -> {
                details = result.value
                val task = result.value.tasks.firstOrNull { it.id == request.taskId }
                if (task != null) edit(taskEditor(request.goalId, task))
            }
            is Outcome.Failure -> onMessage(result.message)
        }
        onRequestHandled(request)
    }

    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = if (maxWidth >= 680.dp) 2 else 1
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (selectedId != null) {
                TextButton(onClick = { selectedId = null; details = null }, enabled = !busy) { Text("← Все цели") }
            }
            loadError?.let { failure ->
                RetryErrorRow(failure) { revision++ }
            }
            val current = details?.takeIf { it.goal.id == selectedId }
            if (selectedId == null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Мои цели", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text("Всего: ${goals.size}  ·  Активных: ${goals.count { it.status == GoalStatus.ACTIVE }}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Button(enabled = !busy, onClick = { createGoal() }) { Text("+ Создать цель") }
                }
                if (templates != null) OutlinedButton(enabled = !busy, onClick = { templateError = null; templateOpen = true }) { Text("Создать из шаблона") }
                FormField(query, { query = it }, "Поиск целей и этапов", Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SelectField(
                        label = "Статус",
                        options = listOf(null) + GoalStatus.entries,
                        selected = statusFilter,
                        onSelect = { statusFilter = it },
                        optionLabel = { it?.label ?: "Все" },
                        modifier = Modifier.weight(1f),
                    )
                    SelectField(
                        label = "Срок",
                        options = listOf(true, false),
                        selected = ascending,
                        onSelect = { ascending = it },
                        optionLabel = { if (it) "Сначала ближайшие" else "Сначала дальние" },
                        modifier = Modifier.weight(1f),
                    )
                }
                val filtered = goals.filter {
                    (statusFilter == null || it.status == statusFilter) &&
                        (it.title.contains(query, ignoreCase = true) || it.description.contains(query, ignoreCase = true) ||
                            summaries[it.id]?.tasks?.any { task -> task.title.contains(query, ignoreCase = true) || task.description.contains(query, ignoreCase = true) } == true)
                }.let { if (ascending) it.sortedBy(Goal::deadline) else it.sortedByDescending(Goal::deadline) }
                Text("Найдено: ${filtered.size}", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                if (loading && goals.isEmpty()) CircularProgressIndicator()
                if (!loading && filtered.isEmpty() && loadError == null) {
                    EmptyState("Цели не найдены", "Создайте цель или измените поиск и фильтр.")
                }
                filtered.chunked(columns).forEach { group ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        group.forEach { goal ->
                            GoalListCard(goal, summaries[goal.id], clock, now, Modifier.weight(1f).fillMaxHeight()) {
                                if (!busy) selectedId = goal.id
                            }
                        }
                        repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else if (current != null) {
                val goal = current.goal
                val cancelled = goal.status == GoalStatus.CANCELLED
                val closed = goal.status == GoalStatus.COMPLETED
                val nextId = current.tasks.firstOrNull { !it.completed }?.id
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(goal.title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                            StatusLabel(goal.status)
                        }
                        Text(goal.description.ifBlank { "Описание пока не добавлено." }, style = MaterialTheme.typography.bodyMedium)
                        Text("Срок: ${formatDeadline(goal.deadline, clock.zone)}", color = if (goal.status.acceptsReminders && goal.deadline < now) colors.error else colors.onSurfaceVariant)
                        GoalProgressBlock(current, goalAccent(goal.status))
                        SelectField(
                            label = "Статус",
                            options = GoalStatus.entries,
                            selected = goal.status,
                            enabled = !busy,
                            optionLabel = { it.label },
                            onSelect = { status ->
                                if (status != goal.status) {
                                    confirmation = Confirmation(
                                        title = "Изменить статус цели?",
                                        message = when {
                                            cancelled && status == GoalStatus.ACTIVE -> "Восстановить цель и продолжить выполнение?"
                                            closed && status == GoalStatus.ACTIVE -> "Открыть цель снова? Отметка последнего выполненного этапа будет снята."
                                            else -> "Новый статус — ${status.label}."
                                        },
                                    ) {
                                        when (val result = goalService.changeStatus(goal.id, status)) {
                                            is Outcome.Failure -> result.message
                                            is Outcome.Success -> {
                                                if (goal.status != GoalStatus.COMPLETED && result.value.goal.status == GoalStatus.COMPLETED) {
                                                    onAchievement(goal.title)
                                                }
                                                null
                                            }
                                        }
                                    }
                                }
                            },
                        )
                        if (cancelled) Text("Данные можно редактировать. Для выполнения этапов восстановите цель.", style = MaterialTheme.typography.bodySmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(enabled = !busy, onClick = {
                                edit(ItemEditor("Редактирование цели", goal.title, goal.description, goal.deadline, goal.status) { name, description, due, status ->
                                    when (val result = goalService.update(goal.id, GoalDraft(name, description, due), status?.takeIf { it != goal.status })) {
                                        is Outcome.Failure -> result.message
                                        is Outcome.Success -> {
                                            if (goal.status != GoalStatus.COMPLETED && result.value.status == GoalStatus.COMPLETED) {
                                                onAchievement(result.value.title)
                                            }
                                            null
                                        }
                                    }
                                })
                            }) { Text("Редактировать") }
                            OutlinedButton(enabled = !busy, onClick = { copying = goal; editorError = null }) { Text("Копировать") }
                            TextButton(enabled = !busy, onClick = {
                                confirmation = Confirmation("Удалить цель?", "Будут удалены цель «${goal.title}» и все её задачи.", destructive = true) {
                                    when (val result = goalService.delete(goal.id)) {
                                        is Outcome.Failure -> result.message
                                        is Outcome.Success -> { selectedId = null; details = null; null }
                                    }
                                }
                            }) { Text("Удалить", color = if (!busy) colors.error else colors.onSurfaceVariant) }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Этапы достижения", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text("${current.tasks.count(Task::completed)} из ${current.tasks.size} выполнено", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Button(enabled = !busy, onClick = { edit(taskEditor(goal.id)) }) { Text("+ Добавить задачу") }
                }
                if (closed) Text("Добавление нового этапа возобновит цель, сохранив выполненные этапы.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                if (current.tasks.isEmpty()) EmptyState("Этапов пока нет", "Добавьте первую задачу для достижения цели.")
                Column(Modifier.fillMaxWidth()) {
                    current.tasks.forEachIndexed { index, task ->
                        TimelineStage(
                            task = task,
                            ordinal = index + 1,
                            first = index == 0,
                            last = index == current.tasks.lastIndex,
                            current = task.id == nextId && !cancelled,
                            overdue = !task.completed && goal.status.acceptsReminders && task.deadline < now,
                            cancelled = cancelled,
                            active = goal.status == GoalStatus.ACTIVE,
                            clock = clock,
                            canEdit = !busy,
                            canToggle = !busy && !cancelled,
                            onToggle = { completed ->
                                launchAction {
                                    when (val result = taskService.setCompleted(task.id, completed)) {
                                        is Outcome.Failure -> result.message
                                        is Outcome.Success -> {
                                            if (result.value.goalJustCompleted) onAchievement(goal.title)
                                            null
                                        }
                                    }
                                }
                            },
                            onEdit = { edit(taskEditor(goal.id, task)) },
                            onCopy = { edit(taskEditor(goal.id, task, copy = true)) },
                            onDelete = {
                                confirmation = Confirmation("Удалить задачу?", "Удалить этап «${task.title}»?", destructive = true) {
                                    when (val deleted = taskService.delete(task.id)) {
                                        is Outcome.Failure -> deleted.message
                                        is Outcome.Success -> when (val latest = goalService.get(goal.id)) {
                                            is Outcome.Failure -> latest.message
                                            is Outcome.Success -> {
                                                if (goal.status != GoalStatus.COMPLETED && latest.value.goal.status == GoalStatus.COMPLETED) {
                                                    onAchievement(goal.title)
                                                }
                                                null
                                            }
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            } else if (loading) {
                CircularProgressIndicator()
            }
        }
    }

    if (templateOpen && templates != null) {
        TemplateDialog(clock, busy, templateError, onDismiss = { if (!busy) templateOpen = false }) { template, name, due ->
            if (!busy) {
                busy = true
                scope.launch {
                    try {
                        when (val result = templates.create(template, name, due)) {
                            is Outcome.Success -> { templateOpen = false; selectedId = result.value.goal.id; revision++ }
                            is Outcome.Failure -> templateError = result.message
                        }
                    } finally { busy = false }
                }
            }
        }
    }
    val activeEditor = editor
    if (activeEditor != null) {
        ItemEditorDialog(
            editor = activeEditor,
            zone = clock.zone,
            saving = busy,
            error = editorError,
            onDismiss = { if (!busy) editor = null },
            onSave = { name, description, due, status ->
                if (!busy) {
                    busy = true
                    scope.launch {
                        try {
                            editorError = activeEditor.save(name, description, due, status)
                            if (editorError == null) { editor = null; revision++ }
                        } finally {
                            busy = false
                        }
                    }
                }
            },
        )
    }
    val copyGoal = copying
    if (copyGoal != null) {
        GoalCopyDialog(
            goal = copyGoal,
            clock = clock,
            busy = busy,
            error = editorError,
            onDismiss = { if (!busy) copying = null },
            onCopy = { deadline ->
                if (!busy) {
                    busy = true
                    scope.launch {
                        try {
                            when (val result = goalService.copy(copyGoal.id, deadline)) {
                                is Outcome.Failure -> editorError = result.message
                                is Outcome.Success -> { selectedId = result.value.goal.id; copying = null; revision++ }
                            }
                        } finally {
                            busy = false
                        }
                    }
                }
            },
        )
    }
    val requestedConfirmation = confirmation
    if (requestedConfirmation != null) {
        ConfirmDialog(
            title = requestedConfirmation.title,
            message = requestedConfirmation.message,
            destructive = requestedConfirmation.destructive,
            onDismiss = { confirmation = null },
            onConfirm = {
                confirmation = null
                launchAction(requestedConfirmation.action)
            },
        )
    }
}

@Composable
private fun goalAccent(status: GoalStatus): Color {
    val colors = MaterialTheme.colorScheme
    return when (status) {
        GoalStatus.CREATED -> colors.onSurfaceVariant
        GoalStatus.ACTIVE -> colors.primary
        GoalStatus.COMPLETED -> colors.tertiary
        GoalStatus.CANCELLED -> colors.error
    }
}

@Composable
@Suppress("FunctionName")
private fun GoalProgressBlock(details: GoalDetails, accent: Color) {
    val progress = details.progress.coerceIn(0, 100)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${details.tasks.count(Task::completed)} из ${details.tasks.size} этапов выполнено", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("$progress%", style = MaterialTheme.typography.titleLarge, color = accent, fontWeight = FontWeight.Bold)
        }
        FutureProgressTrack(progress, accent)
    }
}

@Composable
@Suppress("FunctionName")
private fun GoalListCard(goal: Goal, details: GoalDetails?, clock: Clock, now: Instant, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val accent = goalAccent(goal.status)
    val next = details?.tasks?.firstOrNull { !it.completed }
    val overdue = goal.status.acceptsReminders && goal.deadline < now
    Card(onClick = onClick, modifier = modifier.heightIn(min = 180.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusLabel(goal.status)
                Spacer(Modifier.weight(1f))
                Text("›", style = MaterialTheme.typography.titleLarge, color = colors.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                FutureGlyphTile(if (goal.status == GoalStatus.COMPLETED) FutureGlyph.SUCCESS else FutureGlyph.GOAL, accent)
                Text(goal.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (goal.description.isNotBlank()) {
                Text(goal.description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text("${if (overdue) "Просрочено: " else "Срок: "}${formatDeadline(goal.deadline, clock.zone)}", style = MaterialTheme.typography.bodySmall, color = if (overdue) colors.error else colors.onSurfaceVariant)
            if (details != null) {
                GoalProgressBlock(details, accent)
                val hint = when (goal.status) {
                    GoalStatus.COMPLETED -> "Все этапы завершены"
                    GoalStatus.CANCELLED -> "Выполнение отменено"
                    GoalStatus.CREATED -> "Активируйте цель, чтобы начать"
                    GoalStatus.ACTIVE -> next?.let { "Следующий: ${it.title}" } ?: "Добавьте первый этап"
                }
                Text(hint, style = MaterialTheme.typography.bodySmall, color = if (goal.status == GoalStatus.ACTIVE && next != null && next.deadline < now) colors.error else colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Text("Прогресс пока недоступен", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
@Suppress("FunctionName")
private fun TimelineStage(
    task: Task,
    ordinal: Int,
    first: Boolean,
    last: Boolean,
    current: Boolean,
    overdue: Boolean,
    cancelled: Boolean,
    active: Boolean,
    clock: Clock,
    canEdit: Boolean,
    canToggle: Boolean,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val accent = when {
        task.completed -> colors.tertiary
        overdue -> colors.error
        current -> colors.primary
        else -> colors.onSurfaceVariant
    }
    val line = colors.outlineVariant
    val markerBackground = when {
        task.completed -> colors.tertiaryContainer
        current -> colors.primaryContainer
        else -> colors.surfaceContainer
    }
    val status = when {
        task.completed -> "Выполнено"
        cancelled -> "Отменено"
        overdue && current -> "Текущий · Просрочено"
        overdue -> "Просрочено"
        current && active -> "Текущий этап"
        current -> "Первый этап"
        else -> "Будущий этап"
    }
    Row(
        Modifier.fillMaxWidth().drawBehind {
            val x = 16.dp.toPx()
            val y = 16.dp.toPx()
            val stroke = 2.dp.toPx()
            if (!first) drawLine(line, Offset(x, 0f), Offset(x, y), strokeWidth = stroke)
            if (!last) drawLine(line, Offset(x, y), Offset(x, size.height), strokeWidth = stroke)
        },
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(markerBackground), contentAlignment = Alignment.Center) {
            Text(if (task.completed) "✓" else ordinal.toString(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = when {
                task.completed -> colors.onTertiaryContainer
                current -> colors.onPrimaryContainer
                else -> colors.onSurfaceVariant
            })
        }
        Card(
            Modifier.weight(1f).padding(bottom = 10.dp),
            colors = CardDefaults.cardColors(containerColor = if (current) colors.surfaceContainer else colors.surfaceContainerLow),
        ) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = task.completed,
                        modifier = Modifier.semantics { contentDescription = "Выполнено: ${task.title}" },
                        enabled = canToggle,
                        onCheckedChange = onToggle,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(status, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = accent)
                        Text(task.title, style = MaterialTheme.typography.titleMedium, fontWeight = if (current) FontWeight.Bold else FontWeight.Medium, textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None, color = if (task.completed) colors.onSurfaceVariant else colors.onSurface)
                        Text("Срок: ${formatDeadline(task.deadline, clock.zone)}", style = MaterialTheme.typography.bodySmall, color = if (overdue) colors.error else colors.onSurfaceVariant)
                    }
                }
                if (task.description.isNotBlank()) Text(task.description, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(enabled = canEdit, onClick = onEdit) { Text("Редактировать") }
                    TextButton(enabled = canEdit, onClick = onCopy) { Text("Копировать") }
                    TextButton(enabled = canEdit, onClick = onDelete) { Text("Удалить", color = if (canEdit) colors.error else colors.onSurfaceVariant) }
                }
            }
        }
    }
}

@Composable
@Suppress("FunctionName")
private fun GoalCopyDialog(
    goal: Goal,
    clock: Clock,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onCopy: (Instant) -> Unit,
) {
    var input by remember(goal) { mutableStateOf(DeadlineInput.from(goal.deadline.deadlinePrecision(clock.zone), clock.zone)) }
    var attempted by remember(goal) { mutableStateOf(false) }
    val resolution = input.resolve(clock.zone)
    FormDialog(
        title = "Копирование цели",
        onDismiss = onDismiss,
        isSaving = busy,
        error = error,
        confirmLabel = "Создать копию",
        onConfirm = {
            attempted = true
            if (resolution is DeadlineResolution.Valid) onCopy(resolution.deadline)
        },
    ) {
        Text("Копия «${goal.title}» получит статус «Создана». Отметки выполнения сбросятся, сроки этапов сдвинутся на разницу сроков целей с точностью до минуты.")
        DeadlineFields(input, { input = it }, enabled = !busy, errors = if (attempted) resolution as? DeadlineResolution.Invalid else null, zone = clock.zone)
    }
}

private fun Outcome<*>.failure(): String? = (this as? Outcome.Failure)?.message
