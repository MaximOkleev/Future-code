package ru.futurecode.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.launch
import ru.futurecode.core.navigation.Navigator
import ru.futurecode.core.navigation.Screen
import ru.futurecode.data.SqliteStore
import ru.futurecode.data.BackupService
import ru.futurecode.data.DatabaseSession
import ru.futurecode.data.RestoreService
import ru.futurecode.data.defaultDatabasePath
import ru.futurecode.domain.model.Reminder
import ru.futurecode.domain.service.*
import ru.futurecode.notifications.ReminderUseCases
import ru.futurecode.notifications.ReminderEntry
import ru.futurecode.notifications.ReminderState
import ru.futurecode.extras.exportReportCsv
import ru.futurecode.presentation.components.*
import ru.futurecode.presentation.calendar.CalendarScreen
import ru.futurecode.presentation.history.HistoryScreen
import ru.futurecode.presentation.dashboard.DashboardScreen
import ru.futurecode.presentation.goals.GoalOpenRequest
import ru.futurecode.presentation.goals.GoalsScreen
import ru.futurecode.presentation.notifications.ReminderDialog
import ru.futurecode.presentation.notifications.NotificationCenter
import ru.futurecode.presentation.statistics.StatisticsScreen
import ru.futurecode.presentation.theme.FutureCodeTheme
import ru.futurecode.presentation.theme.ThemeMode

@Composable
@Suppress("FunctionName")
fun AppRoot(navigator: Navigator, clock: Clock) {
    var store by remember { mutableStateOf<SqliteStore?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var startupNotice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(retry) {
        error = null
        var opened: SqliteStore? = null
        var session: DatabaseSession? = null
        try {
            session = DatabaseSession.acquire(applicationDataPath())
            val restore = RestoreService(applicationDataPath(), clock)
            startupNotice = try {
                if (restore.applyPending()) "Данные восстановлены. Предыдущая база сохранена: ${restore.recovery.fileName}" else null
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { "Восстановление не выполнено. Проверьте копию и закройте другие экземпляры. В настройках можно отменить восстановление." }
            opened = SqliteStore.open(applicationDataPath(), clock)
            store = opened
            awaitCancellation()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = "Не удалось открыть данные. Проверьте доступ к папке, свободное место и не открыто ли приложение в другом окне."
        } finally {
            store = null
            session.use { opened?.close() }
        }
    }
    val ready = store
    if (ready != null) {
        ConnectedApp(ready, navigator, clock, startupNotice)
    } else {
        FutureCodeTheme {
            Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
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
@Suppress("FunctionName")
private fun ConnectedApp(store: SqliteStore, navigator: Navigator, clock: Clock, startupNotice: String?) {
    val goals = remember(store) { GoalUseCases(store, clock) }
    val tasks = remember(store) { TaskUseCases(store, clock) }
    val templates = remember(store) { GoalTemplateUseCases(store, clock) }
    val restore = remember(store) { RestoreService(applicationDataPath(), clock) }
    val modalGate = remember { ModalGate() }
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
    var choosingFile by remember { mutableStateOf(false) }
    var centerOpen by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<ReminderEntry>>(emptyList()) }
    var centerLoading by remember { mutableStateOf(true) }
    var centerError by remember { mutableStateOf<String?>(null) }
    var notificationNow by remember { mutableStateOf(clock.instant()) }
    val shown = remember(store) { mutableSetOf<Long>() }
    var restorePending by remember(store) { mutableStateOf(restore.isPending()) }
    var restoreCandidate by remember { mutableStateOf<Path?>(null) }
    var achievementTitle by remember { mutableStateOf<String?>(null) }
    val message: (String) -> Unit = { value -> scope.launch { snackbar.showSnackbar(value) } }
    val showAchievement: (String) -> Unit = { title ->
        notification?.let { shown.remove(it.id) }
        notification = null
        achievementTitle = title
    }
    LaunchedEffect(startupNotice) { startupNotice?.let { snackbar.showSnackbar(it) } }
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
        if (savingFile || choosingFile || pendingSave != null) return
        choosingFile = true
        scope.launch {
            try {
                val target = chooseSaveFile(
                    if (backup) "Сохранить резервную копию" else "Экспорт отчёта",
                    if (backup) "FutureCode-backup.sqlite3" else "Динамика достижения целей.csv",
                    if (backup) ".sqlite3" else ".csv",
                ) ?: return@launch
                ensureExportDestination(target, applicationDataPath())
                ensureExportDestination(target, restore.pending)
                ensureExportDestination(target, restore.recovery)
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
            finally { choosingFile = false }
        }
    }
    fun selectRestore() {
        if (savingFile || choosingFile || pendingSave != null || restoreCandidate != null || restorePending) return
        choosingFile = true
        scope.launch {
            try { restoreCandidate = chooseRestoreFile() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { message("Не удалось выбрать резервную копию.") }
            finally { choosingFile = false }
        }
    }
    fun stageRestore(path: Path) {
        if (savingFile) return
        savingFile = true
        scope.launch {
            try {
                restore.stage(path)
                restorePending = true
                message("Копия проверена. Перезапустите приложение для восстановления.")
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (invalid: IllegalArgumentException) { message(invalid.message ?: "Некорректная резервная копия.") }
            catch (_: Exception) { message("Не удалось подготовить восстановление. Проверьте, что это резервная копия FutureCode.") }
            finally { savingFile = false }
        }
    }
    fun cancelRestore() {
        if (savingFile) return
        savingFile = true
        scope.launch {
            try { restore.cancel(); restorePending = false; message("Восстановление отменено.") }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { message("Не удалось отменить восстановление.") }
            finally { savingFile = false }
        }
    }
    fun refresh() { poll++ }
    LaunchedEffect(modalGate.blocked, achievementTitle, request, restoreCandidate, choosingFile, savingFile) {
        if (!modalGate.blocked && achievementTitle == null && request == null && restoreCandidate == null && !choosingFile && !savingFile) refresh()
    }
    fun openCenter() {
        if (notificationBusy || reschedule != null || modalGate.blocked || achievementTitle != null || restoreCandidate != null || request != null || pendingSave != null || choosingFile || savingFile) return
        entries.filter { it.state == ReminderState.PENDING }.forEach { shown.add(it.reminder.id) }
        notification = null
        notificationError = null
        centerOpen = true
        refresh()
    }
    fun finishReminder() {
        notification = null
        notificationError = null
        refresh()
    }
    fun <T> runReminderAction(action: suspend () -> Outcome<T>, success: (T) -> Unit) {
        if (notificationBusy) return
        notificationBusy = true
        notificationError = null
        scope.launch {
            try {
                when (val result = action()) {
                    is Outcome.Success -> success(result.value)
                    is Outcome.Failure -> notificationError = result.message
                }
            } finally { notificationBusy = false }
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
    LaunchedEffect(store) {
        store.changes.collect { refresh() }
    }
    LaunchedEffect(reminders, poll) {
        try {
            while (true) {
                val now = clock.instant()
                when (val result = reminders.center(now)) {
                    is Outcome.Success -> {
                        entries = result.value
                        notificationNow = now
                        centerError = null
                        val due = entries.filter { it.state == ReminderState.PENDING }.map { it.reminder }
                        if (centerOpen) due.forEach { shown.add(it.id) }
                        if (!notificationBusy && reschedule == null) {
                            val old = notification
                            val retained = due.firstOrNull { it.id == old?.id }
                            val candidate = retained ?: if (old == null && !centerOpen && !choosingFile && pendingSave == null && !savingFile && !modalGate.blocked && achievementTitle == null && request == null && restoreCandidate == null) due.firstOrNull { it.id !in shown } else null
                            if (candidate?.id != old?.id) notificationError = null
                            notification = candidate
                            candidate?.let { shown.add(it.id) }
                        }
                    }
                    is Outcome.Failure -> centerError = result.message
                }
                centerLoading = false
                delay(30.seconds)
            }
        } finally { centerLoading = false }
    }
    CompositionLocalProvider(LocalModalGate provides modalGate) {
        AppShell(navigator, theme, snackbar, pendingNotifications = entries.count { it.state == ReminderState.PENDING }, onNotifications = ::openCenter) { screen ->
            when (screen) {
                Screen.DASHBOARD -> DashboardScreen(goals, tasks, clock, store.changes, openGoal)
                Screen.GOALS -> GoalsScreen(goals, tasks, clock, store.changes, request, {
                    if (request == it) request = null
                }, message, showAchievement, templates)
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
                }, ::refresh, { selectFile(false) }, { selectFile(true) }, savingFile || choosingFile || pendingSave != null || restoreCandidate != null, message, restorePending, ::selectRestore, ::cancelRestore)
            }
        }
    }
    restoreCandidate?.let { path ->
        FutureCodeTheme(theme) {
            ConfirmDialog("Восстановить данные?", "${path.fileName}\n\nПри следующем запуске текущие цели, задачи и настройки будут заменены данными из этой копии. Предыдущая база будет сохранена отдельно.", { restoreCandidate = null }, {
                restoreCandidate = null
                stageRestore(path)
            }, confirmLabel = "Подготовить восстановление", destructive = true)
        }
    }
    val achieved = achievementTitle
    if (achieved != null && !modalGate.blocked && notification == null && reschedule == null && !centerOpen && pendingSave == null && restoreCandidate == null && !choosingFile && !savingFile) {
        FutureCodeTheme(theme) { AchievementDialog(achieved) { achievementTitle = null } }
    }
    pendingSave?.let { request ->
        FutureCodeTheme(theme) {
            ConfirmDialog("Заменить файл?", request.path.toString(), { pendingSave = null }, {
                pendingSave = null
                saveFile(request)
            }, confirmLabel = "Заменить", destructive = true)
        }
    }
    if (centerOpen) {
        FutureCodeTheme(theme) {
            NotificationCenter(entries, notificationNow, clock.zone, centerLoading, centerError,
                onClose = { centerOpen = false },
                onRefresh = { centerLoading = true; refresh() },
                onActions = { entry ->
                    centerOpen = false
                    notificationError = null
                    notification = entry.reminder
                    shown.add(entry.reminder.id)
                },
                onOpenGoal = { goalId -> centerOpen = false; openGoal(goalId) },
            )
        }
    }
    val current = notification
    if (current != null && reschedule == null && !centerOpen && !modalGate.blocked && achievementTitle == null && restoreCandidate == null && pendingSave == null && !choosingFile && !savingFile) {
        FutureCodeTheme(theme) {
            ReminderDialog(
                reminder = current,
                zone = clock.zone,
                now = notificationNow,
                busy = notificationBusy,
                error = notificationError,
                onOpen = {
                    runReminderAction({ reminders.dismiss(current.id) }) {
                        request = GoalOpenRequest(current.task.goalId, current.task.id)
                        navigator.open(Screen.GOALS)
                        finishReminder()
                    }
                },
                onReschedule = { reschedule = current },
                onComplete = {
                    runReminderAction({ reminders.complete(current.task.id) }) { result ->
                        finishReminder()
                        if (result.goalJustCompleted) showAchievement(current.goalTitle)
                    }
                },
                onDismiss = { runReminderAction({ reminders.dismiss(current.id) }) { finishReminder() } },
                onSnooze = { minutes ->
                    runReminderAction({ reminders.snooze(current.id, minutes) }) {
                        shown.remove(current.id)
                        finishReminder()
                        message("Напоминание отложено на $minutes мин.")
                    }
                },
                onCenter = ::openCenter,
            )
        }
    }
    reschedule?.let { reminder ->
        FutureCodeTheme(theme) {
            RescheduleDialog(reminder.task.deadline, clock, onDismiss = { reschedule = null }, save = { deadline ->
                when (val result = reminders.reschedule(reminder.task.id, deadline)) {
                    is Outcome.Success -> {
                        reschedule = null
                        finishReminder()
                        null
                    }
                    is Outcome.Failure -> result.message
                }
            })
        }
    }
}

@Composable
@Suppress("FunctionName")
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
                    try { error = save(result.deadline) } finally { busy = false }
                }
            }
        }
    }, isSaving = busy, error = error) {
        DeadlineFields(input, { input = it; errors = null }, enabled = !busy, errors = errors, zone = clock.zone)
    }
}

private data class PendingSave(val path: Path, val save: suspend () -> Unit)

internal fun applicationDataPath(): Path = (System.getProperty("futurecode.dataDir") ?: System.getenv("FUTURECODE_DATA_DIR"))
    ?.takeIf(String::isNotBlank)
    ?.let { Path.of(it).resolve("future-code.sqlite3") } ?: defaultDatabasePath()
