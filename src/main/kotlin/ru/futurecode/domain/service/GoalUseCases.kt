package ru.futurecode.domain.service

import java.time.Clock
import java.time.DateTimeException
import java.time.Duration
import java.time.Instant
import ru.futurecode.domain.model.GoalDraft
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.TaskDraft
import ru.futurecode.domain.repository.UnitOfWork

class GoalUseCases(unitOfWork: UnitOfWork, private val clock: Clock) : GoalService {
    private val transaction = DomainTransactions(unitOfWork)

    override suspend fun list() = transaction.read { goals.list().sortedBy { it.deadline } }

    override suspend fun listDetails() = transaction.read {
        val all = goals.list().sortedWith(compareBy({ it.deadline }, { it.id }))
        val stages = tasks.listForGoals(all.map { it.id }).groupBy { it.goalId }
        all.map { goal -> goal.details(stages[goal.id].orEmpty()) }
    }

    override suspend fun get(id: Long) = transaction.read { goal(id).details(tasks.list(id)) }

    override suspend fun create(draft: GoalDraft) = transaction.write {
        goals.insert(draft.copy(title = title(draft.title), deadline = draft.deadline.databasePrecision()), now())
    }

    override suspend fun update(id: Long, draft: GoalDraft) = transaction.write {
        val goal = goal(id)
        goal.requireEditable()
        val deadline = draft.deadline.databasePrecision()
        if (tasks.list(id).any { it.deadline > deadline }) {
            reject(ErrorCode.INVALID_DEADLINE, "Срок цели не может быть раньше срока любого из её этапов.")
        }
        goal.copy(title = title(draft.title), description = draft.description, deadline = deadline).also(goals::update)
    }

    override suspend fun delete(id: Long) = transaction.write {
        goal(id).requireEditable()
        goals.delete(id)
    }

    override suspend fun copy(id: Long, newDeadline: Instant) = transaction.write {
        val original = goal(id)
        val deadline = newDeadline.databasePrecision()
        val shift = Duration.between(original.deadline, deadline)
        val drafts = tasks.list(id).map { task ->
            val shifted = try {
                task.deadline.plus(shift).databasePrecision()
            } catch (_: DateTimeException) {
                reject(ErrorCode.INVALID_DEADLINE, "Сдвиг срока выходит за пределы поддерживаемых дат.")
            }
            task.position to TaskDraft(task.title, task.description, shifted)
        }
        val copy = goals.insert(GoalDraft(original.title, original.description, deadline), now())
        copy.details(drafts.map { (position, draft) -> tasks.insert(copy.id, draft, position) })
    }

    override suspend fun changeStatus(id: Long, status: GoalStatus) = transaction.write {
        val goal = goal(id)
        val stages = tasks.list(id)
        if (status == goal.status) return@write goal.details(stages)

        val updated = when (goal.status to status) {
            GoalStatus.CREATED to GoalStatus.ACTIVE,
            GoalStatus.CREATED to GoalStatus.CANCELLED,
            GoalStatus.ACTIVE to GoalStatus.CANCELLED,
            GoalStatus.CANCELLED to GoalStatus.ACTIVE -> goal.copy(status = status, completedAt = null)
            GoalStatus.ACTIVE to GoalStatus.COMPLETED -> {
                if (stages.isEmpty() || stages.any { !it.completed }) {
                    reject(ErrorCode.INVALID_STATUS, "Для завершения цели выполните все её этапы.")
                }
                goal.copy(status = status, completedAt = now())
            }
            GoalStatus.COMPLETED to GoalStatus.ACTIVE -> {
                val last = stages.lastOrNull { it.completed }
                if (last != null) tasks.update(last.copy(completed = false, completedAt = null))
                goal.copy(status = status, completedAt = null)
            }
            else -> reject(ErrorCode.INVALID_STATUS, "Этот переход между статусами недоступен.")
        }
        goals.update(updated)
        updated.details(tasks.list(id))
    }

    private fun now(): Instant = clock.instant().databasePrecision()
}
