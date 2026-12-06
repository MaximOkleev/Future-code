package ru.futurecode.presentation.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import java.time.Clock
import java.time.temporal.ChronoUnit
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
import ru.futurecode.domain.service.GoalService
import ru.futurecode.domain.service.Outcome
import ru.futurecode.domain.service.TaskService
import ru.futurecode.presentation.components.ConfirmDialog
import ru.futurecode.presentation.components.EmptyState
import ru.futurecode.presentation.components.FormDialog
import ru.futurecode.presentation.components.FormField
import ru.futurecode.presentation.components.GoalProgress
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
fun GoalsScreen(
    goalService: GoalService,
    taskService: TaskService,
    clock: Clock,
    changes: Flow<Unit>,
    openRequest: GoalOpenRequest?,
    onRequestHandled: (GoalOpenRequest) -> Unit,
    onMessage: (String) -> Unit,
) {
    var goals by remember { mutableStateOf<List<Goal>>(emptyList()) }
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
    var copying by remember { mutableStateOf<Goal?>(null) }
    var confirmation by remember { mutableStateOf<Confirmation?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun edit(item: ItemEditor) {
        editorError = null
        editor = item
    }
    fun taskEditor(goalId: Long, task: Task? = null, copy: Boolean = false): ItemEditor {
        val lastDeadline = details?.tasks?.lastOrNull()?.deadline
        val deadline = if (copy || task == null) {
            lastDeadline?.plus(1, ChronoUnit.MINUTES) ?: clock.instant().plus(1, ChronoUnit.DAYS)
        } else task.deadline
        return ItemEditor(
            heading = if (copy) "Копирование задачи" else if (task == null) "Новая задача" else "Редактирование задачи",
            title = task?.title.orEmpty(),
            description = task?.description.orEmpty(),
            deadline = deadline,
        ) { name, description, due ->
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

    LaunchedEffect(changes, selectedId, revision) {
        changes.onStart { emit(Unit) }.collectLatest {
            loading = true
            val list = goalService.list()
            when (list) {
                is Outcome.Success -> {
                    goals = list.value
                    loadError = null
                }
                is Outcome.Failure -> loadError = list.message
            }
            val id = selectedId
            details = if (id == null) null else when (val result = goalService.get(id)) {
                is Outcome.Success -> result.value
                is Outcome.Failure -> {
                    loadError = result.message
                    null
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

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (selectedId != null) {
            TextButton(onClick = { selectedId = null; details = null }, enabled = !busy) { Text("← Все цели") }
        }
        if (loadError != null) {
            Text(checkNotNull(loadError), color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = { revision++ }) { Text("Повторить") }
        }
        if (loading && goals.isEmpty()) CircularProgressIndicator()
        val current = details
        if (selectedId == null) {
            Button(
                enabled = !busy,
                onClick = {
                    edit(ItemEditor("Новая цель", "", "", clock.instant().plus(7, ChronoUnit.DAYS)) { name, description, due ->
                        when (val result = goalService.create(GoalDraft(name, description, due))) {
                            is Outcome.Failure -> result.message
                            is Outcome.Success -> {
                                selectedId = result.value.id
                                null
                            }
                        }
                    })
                },
            ) { Text("Создать цель") }
            FormField(query, { query = it }, "Поиск целей", Modifier.fillMaxWidth())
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
                    (it.title.contains(query, ignoreCase = true) || it.description.contains(query, ignoreCase = true))
            }.let { if (ascending) it.sortedBy(Goal::deadline) else it.sortedByDescending(Goal::deadline) }
            if (!loading && filtered.isEmpty()) {
                EmptyState("Цели не найдены", "Создайте цель или измените поиск и фильтр.")
            }
            filtered.forEach { goal ->
                Card(onClick = { selectedId = goal.id }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(goal.title, style = MaterialTheme.typography.titleMedium)
                        StatusLabel(goal.status)
                        Text("Срок · ${formatDeadline(goal.deadline, clock.zone)}")
                    }
                }
            }
        } else if (current != null) {
            val goal = current.goal
            val cancelled = goal.status == GoalStatus.CANCELLED
            val closed = goal.status == GoalStatus.COMPLETED
            Text(goal.title, style = MaterialTheme.typography.headlineSmall)
            Text(goal.description.ifBlank { "Описание пока не добавлено." })
            Text("Срок · ${formatDeadline(goal.deadline, clock.zone)}")
            GoalProgress(current.progress, Modifier.fillMaxWidth())
            Text("Выполнено этапов ${current.tasks.count(Task::completed)} из ${current.tasks.size}")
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
                                cancelled -> "Восстановить цель и продолжить выполнение?"
                                closed && status == GoalStatus.ACTIVE -> "Открыть цель снова? Отметка последнего выполненного этапа будет снята."
                                else -> "Новый статус — ${status.label}."
                            },
                        ) {
                            when (val result = goalService.changeStatus(goal.id, status)) {
                                is Outcome.Failure -> result.message
                                is Outcome.Success -> {
                                    if (goal.status != GoalStatus.COMPLETED && result.value.goal.status == GoalStatus.COMPLETED) {
                                        onMessage("Цель достигнута. Отличная работа!")
                                    }
                                    null
                                }
                            }
                        }
                    }
                },
            )
            if (cancelled) Text("Для изменения цели и её этапов восстановите статус «Активна».")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = !busy && !cancelled,
                    onClick = {
                        edit(ItemEditor("Редактирование цели", goal.title, goal.description, goal.deadline) { name, description, due ->
                            goalService.update(goal.id, GoalDraft(name, description, due)).failure()
                        })
                    },
                ) { Text("Редактировать") }
                OutlinedButton(enabled = !busy, onClick = { copying = goal; editorError = null }) { Text("Копировать") }
                TextButton(
                    enabled = !busy && !cancelled,
                    onClick = {
                        confirmation = Confirmation(
                            title = "Удалить цель?",
                            message = "Будут удалены цель «${goal.title}» и все её задачи.",
                            destructive = true,
                        ) {
                            when (val result = goalService.delete(goal.id)) {
                                is Outcome.Failure -> result.message
                                is Outcome.Success -> { selectedId = null; details = null; null }
                            }
                        }
                    },
                ) { Text("Удалить") }
            }
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Этапы", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Button(enabled = !busy && !cancelled && !closed, onClick = { edit(taskEditor(goal.id)) }) { Text("Добавить задачу") }
            }
            if (closed) Text("Чтобы добавить или удалить этап, откройте цель снова через поле «Статус».")
            if (current.tasks.isEmpty()) EmptyState("Этапов пока нет", "Добавьте первую задачу для достижения цели.")
            current.tasks.forEach { task ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = task.completed,
                                modifier = Modifier.semantics { contentDescription = "Выполнено: ${task.title}" },
                                enabled = !busy && !cancelled,
                                onCheckedChange = { completed ->
                                    launchAction {
                                        when (val result = taskService.setCompleted(task.id, completed)) {
                                            is Outcome.Failure -> result.message
                                            is Outcome.Success -> {
                                                if (result.value.goalJustCompleted) onMessage("Цель достигнута. Отличная работа!")
                                                null
                                            }
                                        }
                                    }
                                },
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    task.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    textDecoration = if (task.completed) TextDecoration.LineThrough else null,
                                    color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                )
                                Text("Этап ${task.position} · ${formatDeadline(task.deadline, clock.zone)}")
                            }
                        }
                        if (task.description.isNotBlank()) Text(task.description)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(enabled = !busy && !cancelled, onClick = { edit(taskEditor(goal.id, task)) }) { Text("Редактировать") }
                            TextButton(enabled = !busy && !cancelled && !closed, onClick = { edit(taskEditor(goal.id, task, copy = true)) }) { Text("Копировать") }
                            TextButton(
                                enabled = !busy && !cancelled && !closed,
                                onClick = {
                                    confirmation = Confirmation("Удалить задачу?", "Удалить этап «${task.title}»?", destructive = true) {
                                        when (val deleted = taskService.delete(task.id)) {
                                            is Outcome.Failure -> deleted.message
                                            is Outcome.Success -> when (val latest = goalService.get(goal.id)) {
                                                is Outcome.Failure -> latest.message
                                                is Outcome.Success -> {
                                                    if (goal.status != GoalStatus.COMPLETED &&
                                                        latest.value.goal.status == GoalStatus.COMPLETED
                                                    ) {
                                                        onMessage("Цель достигнута. Отличная работа!")
                                                    }
                                                    null
                                                }
                                            }
                                        }
                                    }
                                },
                            ) { Text("Удалить") }
                        }
                    }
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
            onSave = { name, description, due ->
                if (!busy) {
                    busy = true
                    scope.launch {
                        try {
                            editorError = activeEditor.save(name, description, due)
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
            onDismiss = { copying = null },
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
private fun GoalCopyDialog(
    goal: Goal,
    clock: Clock,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onCopy: (java.time.Instant) -> Unit,
) {
    var input by remember(goal) { mutableStateOf(DeadlineInput.from(goal.deadline, clock.zone)) }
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
        Text("Копия «${goal.title}» получит статус «Создана». Отметки выполнения сбросятся, сроки этапов сдвинутся на разницу сроков целей.")
        DeadlineFields(input, { input = it }, enabled = !busy, errors = if (attempted) resolution as? DeadlineResolution.Invalid else null)
    }
}

private fun Outcome<*>.failure(): String? = (this as? Outcome.Failure)?.message
