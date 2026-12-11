package ru.futurecode.domain.service

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import ru.futurecode.domain.model.Goal
import ru.futurecode.domain.model.GoalDetails
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.Task
import ru.futurecode.domain.repository.RepositoryTransaction
import ru.futurecode.domain.repository.UnitOfWork

internal class DomainRejection(val code: ErrorCode, message: String) : RuntimeException(message)

internal fun reject(code: ErrorCode, message: String): Nothing = throw DomainRejection(code, message)

internal fun title(value: String): String = value.trim().ifEmpty {
    reject(ErrorCode.INVALID_TITLE, "Введите название.")
}

internal fun Instant.databasePrecision(): Instant {
    val value = truncatedTo(ChronoUnit.MILLIS)
    try {
        value.toEpochMilli()
    } catch (_: ArithmeticException) {
        reject(ErrorCode.INVALID_DEADLINE, "Дата находится за пределами поддерживаемого диапазона.")
    }
    return value
}

internal fun RepositoryTransaction.goal(id: Long): Goal =
    goals.find(id) ?: reject(ErrorCode.NOT_FOUND, "Цель не найдена.")

internal fun RepositoryTransaction.task(id: Long): Task =
    tasks.find(id) ?: reject(ErrorCode.NOT_FOUND, "Задача не найдена.")

internal fun Instant.deadlinePrecision(zone: ZoneId): Instant =
    databasePrecision().atZone(zone).truncatedTo(ChronoUnit.MINUTES).toInstant().databasePrecision()

internal fun sameDeadlineMinute(first: Instant, second: Instant, zone: ZoneId): Boolean =
    first.atZone(zone).toLocalDateTime().truncatedTo(ChronoUnit.MINUTES) ==
        second.atZone(zone).toLocalDateTime().truncatedTo(ChronoUnit.MINUTES)

fun progressPercent(tasks: List<Task>): Int {
    if (tasks.isEmpty()) return 0
    val count = tasks.count(Task::completed).toLong()
    return ((count * 100 + tasks.size / 2) / tasks.size).toInt()
}

internal fun Goal.details(tasks: List<Task>): GoalDetails = GoalDetails(this, tasks, progressPercent(tasks))

internal fun RepositoryTransaction.recalculate(goal: Goal, now: Instant, activateCreated: Boolean = false): Goal {
    val stages = tasks.list(goal.id)
    val allComplete = stages.isNotEmpty() && stages.all(Task::completed)
    val updated = when (goal.status) {
        GoalStatus.CREATED -> when {
            allComplete -> goal.copy(status = GoalStatus.COMPLETED, completedAt = now)
            activateCreated -> goal.copy(status = GoalStatus.ACTIVE)
            else -> goal
        }
        GoalStatus.ACTIVE -> if (allComplete) goal.copy(status = GoalStatus.COMPLETED, completedAt = now) else goal
        GoalStatus.COMPLETED -> if (!allComplete) goal.copy(status = GoalStatus.ACTIVE, completedAt = null) else goal
        GoalStatus.CANCELLED -> goal
    }
    if (updated != goal) goals.update(updated)
    return updated
}

internal class DomainTransactions(private val unitOfWork: UnitOfWork) {
    suspend fun <T> read(block: RepositoryTransaction.() -> T): Outcome<T> = outcome { unitOfWork.read(block) }

    suspend fun <T> write(block: RepositoryTransaction.() -> T): Outcome<T> = outcome { unitOfWork.write(block) }

    private suspend fun <T> outcome(action: suspend () -> T): Outcome<T> = try {
        Outcome.Success(action())
    } catch (failure: DomainRejection) {
        Outcome.Failure(failure.code, checkNotNull(failure.message))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        Outcome.Failure(ErrorCode.STORAGE_ERROR, "Не удалось выполнить операцию с данными.")
    }
}
