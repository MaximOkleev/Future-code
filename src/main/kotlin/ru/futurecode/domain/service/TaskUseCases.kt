package ru.futurecode.domain.service

import java.time.Clock
import java.time.Instant
import ru.futurecode.domain.model.Goal
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.Task
import ru.futurecode.domain.model.TaskDraft
import ru.futurecode.domain.repository.RepositoryTransaction
import ru.futurecode.domain.repository.UnitOfWork

class TaskUseCases(unitOfWork: UnitOfWork, private val clock: Clock) : TaskService {
    private val transaction = DomainTransactions(unitOfWork)

    override suspend fun list(goalId: Long) = transaction.read {
        goal(goalId)
        tasks.list(goalId)
    }

    override suspend fun create(goalId: Long, draft: TaskDraft) = transaction.write {
        append(goal(goalId), draft)
    }

    override suspend fun copy(id: Long, draft: TaskDraft) = transaction.write {
        append(goal(task(id).goalId), draft)
    }

    override suspend fun update(id: Long, draft: TaskDraft) = transaction.write {
        val stage = task(id)
        updateStage(stage, draft)
    }

    override suspend fun reschedule(id: Long, deadline: Instant) = transaction.write {
        val stage = task(id)
        if (stage.completed || !goal(stage.goalId).status.acceptsReminders) {
            reject(ErrorCode.INVALID_STATUS, "Напоминание больше не актуально. Измените срок в карточке цели.")
        }
        updateStage(stage, TaskDraft(stage.title, stage.description, deadline))
    }

    private fun RepositoryTransaction.updateStage(stage: Task, draft: TaskDraft): Task {
        val goal = goal(stage.goalId)
        val stages = tasks.list(goal.id)
        val index = stages.indexOfFirst { it.id == stage.id }
        val validated = validateDraft(goal, draft, stages.getOrNull(index - 1), stages.getOrNull(index + 1), stage.deadline)
        return stage.copy(title = validated.title, description = validated.description, deadline = validated.deadline)
            .also(tasks::update)
    }

    override suspend fun delete(id: Long) = transaction.write {
        val stage = task(id)
        val goal = goal(stage.goalId)
        tasks.delete(id)
        recalculate(goal, now())
        Unit
    }

    override suspend fun setCompleted(id: Long, completed: Boolean) = transaction.write {
        val stage = task(id)
        val goal = goal(stage.goalId)
        if (goal.status == GoalStatus.CANCELLED) {
            reject(ErrorCode.INVALID_STATUS, "Для выполнения этапа восстановите отменённую цель.")
        }
        if (stage.completed == completed) return@write CompletionResult(stage, goal.status, false)

        val stages = tasks.list(goal.id)
        if (completed && stages.any { it.position < stage.position && !it.completed }) {
            reject(ErrorCode.INVALID_SEQUENCE, "Сначала выполните предыдущие этапы.")
        }
        if (!completed && stages.any { it.position > stage.position && it.completed }) {
            reject(ErrorCode.INVALID_SEQUENCE, "Снять отметку можно только у последнего выполненного этапа.")
        }

        val timestamp = now()
        val updated = stage.copy(completed = completed, completedAt = timestamp.takeIf { completed })
        tasks.update(updated)
        val status = recalculate(goal, timestamp, activateCreated = completed).status
        CompletionResult(updated, status, goal.status != GoalStatus.COMPLETED && status == GoalStatus.COMPLETED)
    }

    private fun RepositoryTransaction.append(goal: Goal, draft: TaskDraft): Task {
        val last = tasks.list(goal.id).lastOrNull()
        val validated = validateDraft(goal, draft, last, null)
        val position = if (last == null) 1 else {
            if (last.position == Int.MAX_VALUE) reject(ErrorCode.CONFLICT, "Достигнут предел числа этапов.")
            last.position + 1
        }
        return tasks.insert(goal.id, validated, position).also { recalculate(goal, now()) }
    }

    private fun validateDraft(goal: Goal, draft: TaskDraft, previous: Task?, next: Task?, original: Instant? = null): TaskDraft {
        val name = title(draft.title)
        val unchanged = original == draft.deadline
        val deadline = if (unchanged) draft.deadline.databasePrecision() else draft.deadline.deadlinePrecision(clock.zone)
        if (deadline > goal.deadline) {
            reject(ErrorCode.INVALID_DEADLINE, "Срок этапа не может быть позже срока цели.")
        }
        if (previous != null && (deadline <= previous.deadline || (!unchanged && sameDeadlineMinute(deadline, previous.deadline, clock.zone)))) {
            reject(ErrorCode.INVALID_DEADLINE, "Срок этапа должен быть строго позже предыдущего и отличаться по минутам.")
        }
        if (next != null && (deadline >= next.deadline || (!unchanged && sameDeadlineMinute(deadline, next.deadline, clock.zone)))) {
            reject(ErrorCode.INVALID_DEADLINE, "Срок этапа должен быть строго раньше следующего и отличаться по минутам.")
        }
        return draft.copy(title = name, deadline = deadline)
    }

    private fun now(): Instant = clock.instant().databasePrecision()
}
