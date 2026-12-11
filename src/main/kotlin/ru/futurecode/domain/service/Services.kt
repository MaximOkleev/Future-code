package ru.futurecode.domain.service

import java.time.Instant
import ru.futurecode.domain.model.Goal
import ru.futurecode.domain.model.GoalDetails
import ru.futurecode.domain.model.GoalDraft
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.Reminder
import ru.futurecode.domain.model.ReportGroup
import ru.futurecode.domain.model.Task
import ru.futurecode.domain.model.TaskDraft

sealed interface Outcome<out T> {
    data class Success<T>(val value: T) : Outcome<T>
    data class Failure(val code: ErrorCode, val message: String) : Outcome<Nothing>
}

enum class ErrorCode {
    NOT_FOUND, INVALID_TITLE, INVALID_DEADLINE, INVALID_SEQUENCE, INVALID_STATUS, CONFLICT, STORAGE_ERROR,
}

interface GoalService {
    suspend fun list(): Outcome<List<Goal>>
    suspend fun listDetails(): Outcome<List<GoalDetails>> {
        val all = when (val result = list()) {
            is Outcome.Success -> result.value
            is Outcome.Failure -> return result
        }
        val details = mutableListOf<GoalDetails>()
        for (goal in all) {
            when (val result = get(goal.id)) {
                is Outcome.Success -> details += result.value
                is Outcome.Failure -> return result
            }
        }
        return Outcome.Success(details)
    }
    suspend fun get(id: Long): Outcome<GoalDetails>
    suspend fun create(draft: GoalDraft, status: GoalStatus = GoalStatus.CREATED): Outcome<Goal>
    suspend fun update(id: Long, draft: GoalDraft, status: GoalStatus? = null): Outcome<Goal>
    suspend fun delete(id: Long): Outcome<Unit>
    suspend fun copy(id: Long, newDeadline: Instant): Outcome<GoalDetails>
    suspend fun changeStatus(id: Long, status: GoalStatus): Outcome<GoalDetails>
}

data class CompletionResult(val task: Task, val goalStatus: GoalStatus, val goalJustCompleted: Boolean)

interface TaskService {
    suspend fun list(goalId: Long): Outcome<List<Task>>
    suspend fun create(goalId: Long, draft: TaskDraft): Outcome<Task>
    suspend fun update(id: Long, draft: TaskDraft): Outcome<Task>
    suspend fun reschedule(id: Long, deadline: Instant): Outcome<Task>
    suspend fun delete(id: Long): Outcome<Unit>
    suspend fun copy(id: Long, draft: TaskDraft): Outcome<Task>
    suspend fun setCompleted(id: Long, completed: Boolean): Outcome<CompletionResult>
}

interface StatisticsService {
    suspend fun report(goalId: Long? = null): Outcome<List<ReportGroup>>
}

interface ReminderService {
    suspend fun due(now: Instant): Outcome<List<Reminder>>
    suspend fun dismiss(id: Long): Outcome<Unit>
    suspend fun reschedule(taskId: Long, deadline: Instant): Outcome<Task>
    suspend fun complete(taskId: Long): Outcome<CompletionResult>
}
