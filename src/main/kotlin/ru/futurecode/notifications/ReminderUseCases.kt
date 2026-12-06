package ru.futurecode.notifications

import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import ru.futurecode.data.ReminderPersistence
import ru.futurecode.data.SqliteStore
import ru.futurecode.domain.model.TaskDraft
import ru.futurecode.domain.service.ErrorCode
import ru.futurecode.domain.service.Outcome
import ru.futurecode.domain.service.ReminderService
import ru.futurecode.domain.service.TaskService

class ReminderUseCases(
    private val store: SqliteStore,
    private val tasks: TaskService,
    private val clock: Clock,
) : ReminderService {
    private val persistence = ReminderPersistence(store)

    override suspend fun due(now: Instant) = safely {
        val minutes = store.setting(REMINDER_MINUTES)?.toLongOrNull()?.takeIf { it in 1..10080 } ?: 60L
        Outcome.Success(persistence.findDue(now, Duration.ofMinutes(minutes)))
    }

    override suspend fun dismiss(id: Long): Outcome<Unit> = safely {
        if (persistence.dismiss(id, clock.instant())) {
            Outcome.Success(Unit)
        } else {
            Outcome.Failure(ErrorCode.NOT_FOUND, "Напоминание уже удалено.")
        }
    }

    override suspend fun reschedule(taskId: Long, deadline: Instant) = safely {
        val task = store.read { this.tasks.find(taskId) }
        if (task == null) {
            Outcome.Failure(ErrorCode.NOT_FOUND, "Задача не найдена.")
        } else {
            tasks.update(taskId, TaskDraft(task.title, task.description, deadline))
        }
    }

    override suspend fun complete(taskId: Long) = tasks.setCompleted(taskId, true)

    private suspend fun <T> safely(block: suspend () -> Outcome<T>): Outcome<T> = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        Outcome.Failure(ErrorCode.STORAGE_ERROR, "Не удалось обработать напоминание.")
    }

    companion object {
        const val REMINDER_MINUTES = "reminder_minutes"
    }
}
