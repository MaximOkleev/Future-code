package ru.futurecode.notifications

import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import ru.futurecode.data.ReminderPersistence
import ru.futurecode.data.SqliteStore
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

    private suspend fun lead(): Duration = Duration.ofMinutes(store.setting(REMINDER_MINUTES)?.toLongOrNull()?.takeIf { it in 1..10080 } ?: 60L)

    override suspend fun due(now: Instant) = safely {
        Outcome.Success(persistence.findDue(now, lead()))
    }

    suspend fun center(now: Instant) = safely {
        Outcome.Success(persistence.synchronize(now, lead()))
    }

    suspend fun snooze(id: Long, minutes: Long): Outcome<Unit> = safely {
        if (minutes !in listOf(5L, 15L, 30L, 60L)) {
            Outcome.Failure(ErrorCode.INVALID_DEADLINE, "Выберите допустимый интервал.")
        } else {
            val now = clock.instant()
            if (persistence.snooze(id, now, now.plusSeconds(minutes * 60))) Outcome.Success(Unit)
            else Outcome.Failure(ErrorCode.CONFLICT, "Напоминание больше не актуально.")
        }
    }

    override suspend fun dismiss(id: Long): Outcome<Unit> = safely {
        if (persistence.dismiss(id, clock.instant())) Outcome.Success(Unit)
        else Outcome.Failure(ErrorCode.NOT_FOUND, "Напоминание уже удалено.")
    }

    override suspend fun reschedule(taskId: Long, deadline: Instant) = tasks.reschedule(taskId, deadline)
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
