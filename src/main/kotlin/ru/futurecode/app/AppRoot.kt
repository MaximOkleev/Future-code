package ru.futurecode.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.nio.file.Path
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.futurecode.core.navigation.Navigator
import ru.futurecode.core.navigation.Screen
import ru.futurecode.data.SqliteStore
import ru.futurecode.data.BackupService
import ru.futurecode.data.defaultDatabasePath
import ru.futurecode.domain.model.Reminder
import ru.futurecode.domain.service.*
import ru.futurecode.notifications.ReminderUseCases
import ru.futurecode.extras.exportReportCsv
import ru.futurecode.presentation.components.*
import ru.futurecode.presentation.calendar.CalendarScreen
import ru.futurecode.presentation.history.HistoryScreen
import ru.futurecode.presentation.dashboard.DashboardScreen
import ru.futurecode.presentation.goals.GoalOpenRequest
import ru.futurecode.presentation.goals.GoalsScreen
import ru.futurecode.presentation.notifications.ReminderDialog
import ru.futurecode.presentation.statistics.StatisticsScreen
import ru.futurecode.presentation.theme.FutureCodeTheme
import ru.futurecode.presentation.theme.ThemeMode

@Composable
fun AppRoot(navigator: Navigator, clock: Clock) {
    var store by remember { mutableStateOf<SqliteStore?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(retry) {
        error = null
        var opened: SqliteStore? = null
        try {
            opened = SqliteStore.open(applicationDataPath(), clock)
            store = opened
            awaitCancellation()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = "Не удалось открыть данные приложения. Проверьте доступ к папке данных и свободное место."
        } finally {
            store = null
            opened?.close()
        }
    }

    val ready = store
    if (ready != null) {
        ConnectedApp(ready, navigator, clock)
    } else {
        FutureCodeTheme {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (error == null) {
                    CircularProgressIndicator()
                    Text("Открываем ваши цели…", Modifier.padding(16.dp))
                } else {
                    EmptyState("Данные недоступны", error!!, actionLabel = "Повторить", onAction = { retry++ })
                }
            }
        }
    }
}

@Composable
private fun ConnectedApp(store: SqliteStore, navigator: Navigator, clock: Clock) {
    val goals = remember(store) { GoalUseCases(store, clock) }
    val tasks = remember(store) { TaskUseCases(store, clock) }
    val statistics = remember(store) { StatisticsUseCases(store) }
    val reminders = remember(store) { ReminderUseCases(store, tasks, clock) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var theme by remember { mutableStateOf(ThemeMode.SYSTEM) }
    var request by remember { mutableStateOf<GoalOpenRequest?>(null) }
    var notification by remember { mutableStateOf<Reminder?>(null) }
    var notificationError by remember { mutableStateOf<String?>(null) }
    var notificationBusy by remember { mutableStateOf(false) }
    var reschedule by remember { mutableStateOf<Reminder?>(null) }
    var poll by remember { mutableIntStateOf(0) }
    var pendingSave by remember { mutableStateOf<PendingSave?>(null) }
    var savingFile by remember { mutableStateOf(false) }
    val message: (String) -> Unit = { scope.launch { snackbar.showSnackbar(it) } }
    val openGoal: (Long) -> Unit = {
        request = GoalOpenRequest(it)
        navigator.open(Screen.GOALS)
    }
    fun saveFile(request: PendingSave) {
        if (savingFile) return
        savingFile = true
        scope.launch {
            try {
                request.save()
                message("Файл сохранён: ${request.path}")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message("Не удалось сохранить файл. Проверьте путь, доступ и свободное место.")
            } finally { savingFile = false }
        }
    }
    fun selectFile(backup: Boolean) {
        if (savingFile) return
        scope.launch {
            try {
                val target = chooseSaveFile(
                    if (backup) "Сохранить резервную копию" else "Экспорт отчёта",
                    if (backup) "FutureCode-backup.sqlite3" else "Динамика достижения целей.csv",
                    if (backup) ".sqlite3" else ".csv",
                ) ?: return@launch
                ensureExportDestination(target, applicationDataPath())
                val save: suspend () -> Unit = if (backup) {
                    { BackupService(applicationDataPath()).save(target) }
                } else {
                    val result = statistics.report()
                    if (result is Outcome.Failure) { message(result.message); return@launch }
                    val groups = (result as Outcome.Success).value
                    val export: suspend () -> Unit = { exportReportCsv(groups, clock.zone, target) }
                    export
                }
                val request = PendingSave(target, save)
                if (Files.exists(target)) pendingSave = request else saveFile(request)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) { message("Не удалось подготовить сохранение. Выберите другой файл.") }
        }
    }
    LaunchedEffect(store) {
        try {
            val savedTheme = store.setting("theme")
            theme = ThemeMode.entries.find { it.name == savedTheme } ?: ThemeMode.SYSTEM
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { message("Не удалось прочитать тему. Используется системная тема.") }
    }
    LaunchedEffect(reminders, poll) {
        while (true) {
            when (val result = reminders.due(clock.instant())) {
                is Outcome.Success -> {
                    val previous = notification
                    notification = result.value.firstOrNull { it.id == previous?.id } ?: result.value.firstOrNull()
                }
                is Outcome.Failure -> message(result.message)
            }
            delay(30_000)
        }
    }
    AppShell(navigator, theme, snackbar) { screen ->
        when (screen) {
            Screen.DASHBOARD -> DashboardScreen(goals, tasks, clock, store.changes, openGoal)
            Screen.GOALS -> GoalsScreen(goals, tasks, clock, store.changes, request, {
                if (request == it) request = null
            }, message)
            Screen.STATISTICS -> StatisticsScreen(statistics, clock, store.changes)
            Screen.CALENDAR -> CalendarScreen(goals, tasks, clock, store.changes, openGoal)
            Screen.HISTORY -> HistoryScreen(goals, tasks, clock, store.changes, openGoal)
            Screen.SETTINGS -> HybridSettingsScreen(store, theme, { value ->
                scope.launch {
                    try {
                        store.setSetting("theme", value.name)
                        theme = value
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) { message("Не удалось сохранить тему.") }
                }
            }, { poll++ }, { selectFile(false) }, { selectFile(true) }, savingFile, message)
        }
    }
    pendingSave?.let { request ->
        FutureCodeTheme(theme) {
            ConfirmDialog("Заменить файл?", request.path.toString(), { pendingSave = null }, {
                pendingSave = null
                saveFile(request)
            }, confirmLabel = "Заменить", destructive = true)
        }
    }
    val current = notification
    if (current != null && reschedule == null) {
        FutureCodeTheme(theme) {
            ReminderDialog(
                reminder = current,
                zone = clock.zone,
                busy = notificationBusy,
                error = notificationError,
                onOpen = {
                    notificationBusy = true
                    scope.launch {
                        when (val result = reminders.dismiss(current.id)) {
                            is Outcome.Success -> {
                                request = GoalOpenRequest(current.task.goalId, current.task.id)
                                navigator.open(Screen.GOALS)
                                notification = null
                                notificationError = null
                                poll++
                            }
                            is Outcome.Failure -> notificationError = result.message
                        }
                        notificationBusy = false
                    }
                },
                onReschedule = { reschedule = current },
                onComplete = {
                    notificationBusy = true
                    scope.launch {
                        when (val result = reminders.complete(current.task.id)) {
                            is Outcome.Success -> {
                                notification = null
                                notificationError = null
                                poll++
                                if (result.value.goalJustCompleted) message("Цель достигнута. Отличная работа!")
                            }
                            is Outcome.Failure -> notificationError = result.message
                        }
                        notificationBusy = false
                    }
                },
                onDismiss = {
                    notificationBusy = true
                    scope.launch {
                        when (val result = reminders.dismiss(current.id)) {
                            is Outcome.Success -> {
                                notification = null
                                notificationError = null
                                poll++
                            }
                            is Outcome.Failure -> notificationError = result.message
                        }
                        notificationBusy = false
                    }
                },
            )
        }
    }
    reschedule?.let { reminder ->
        FutureCodeTheme(theme) {
            RescheduleDialog(
                reminder.task.deadline, clock,
                onDismiss = { reschedule = null },
                save = { deadline ->
                    when (val result = reminders.reschedule(reminder.task.id, deadline)) {
                        is Outcome.Success -> {
                            reschedule = null
                            notification = null
                            notificationError = null
                            poll++
                            null
                        }
                        is Outcome.Failure -> result.message
                    }
                },
            )
        }
    }
}

@Composable
private fun RescheduleDialog(deadline: Instant, clock: Clock, onDismiss: () -> Unit, save: suspend (Instant) -> String?) {
    var input by remember { mutableStateOf(DeadlineInput.from(deadline, clock.zone)) }
    var errors by remember { mutableStateOf<DeadlineResolution.Invalid?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    FormDialog("Перенести срок", onDismiss, {
        when (val result = input.resolve(clock.zone)) {
            is DeadlineResolution.Invalid -> errors = result
            is DeadlineResolution.Valid -> {
                busy = true
                scope.launch {
                    error = save(result.deadline)
                    busy = false
                }
            }
        }
    }, isSaving = busy, error = error) {
        DeadlineFields(input, { input = it; errors = null }, enabled = !busy, errors = errors)
    }
}

@Composable
private fun ReminderSettings(
    store: SqliteStore,
    theme: ThemeMode,
    onTheme: (ThemeMode) -> Unit,
    onReminderChanged: () -> Unit,
    onExport: () -> Unit,
    onBackup: () -> Unit,
    savingFile: Boolean,
    message: (String) -> Unit,
) {
    var minutes by remember { mutableStateOf(60L) }
    val choices = listOf(5L, 30L, 60L, 1440L, 10080L)
    val scope = rememberCoroutineScope()
    LaunchedEffect(store) {
        try {
            minutes = store.setting(ReminderUseCases.REMINDER_MINUTES)?.toLongOrNull()
                ?.takeIf { it in 1..10080 } ?: 60L
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { message("Не удалось прочитать интервал. Используется напоминание за час.") }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SelectField("Тема", ThemeMode.entries, theme, onTheme, { it.label })
        SelectField("Напоминать заранее", choices, minutes, { value ->
            scope.launch {
                try {
                    store.setSetting(ReminderUseCases.REMINDER_MINUTES, value.toString())
                    minutes = value
                    onReminderChanged()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) { message("Не удалось сохранить интервал напоминаний.") }
            }
        }, { when (it) { 5L -> "за 5 минут"; 30L -> "за 30 минут"; 60L -> "за час"; 1440L -> "за сутки"; 10080L -> "за неделю"; else -> "за $it мин." } })
        Text("Напоминания проверяются при запуске и каждые 30 секунд, пока приложение открыто.")
        OutlinedButton(onClick = onExport, enabled = !savingFile) { Text("Экспорт отчёта в CSV") }
        OutlinedButton(onClick = onBackup, enabled = !savingFile) { Text("Создать резервную копию") }
        Text("Папка данных: ${applicationDataPath().parent}")
    }
}

private data class PendingSave(val path: Path, val save: suspend () -> Unit)

internal fun applicationDataPath(): Path = (System.getProperty("futurecode.dataDir") ?: System.getenv("FUTURECODE_DATA_DIR"))
    ?.takeIf(String::isNotBlank)
    ?.let { Path.of(it).resolve("future-code.sqlite3") } ?: defaultDatabasePath()
