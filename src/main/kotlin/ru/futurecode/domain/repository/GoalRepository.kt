package ru.futurecode.domain.repository

import java.time.Instant
import kotlinx.coroutines.flow.Flow
import ru.futurecode.domain.model.Goal
import ru.futurecode.domain.model.GoalDraft
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.Task
import ru.futurecode.domain.model.TaskDraft

interface GoalRepository {
    fun list(): List<Goal>
    fun find(id: Long): Goal?
    fun insert(draft: GoalDraft, createdAt: Instant, status: GoalStatus = GoalStatus.CREATED): Goal
    fun update(goal: Goal)
    fun delete(id: Long)
}

interface TaskRepository {
    /** Возвращает этапы по возрастанию position. */
    fun list(goalId: Long): List<Task>
    fun listForGoals(goalIds: List<Long>): List<Task> = goalIds.distinct().flatMap { list(it) }
    fun find(id: Long): Task?
    fun insert(goalId: Long, draft: TaskDraft, position: Int): Task
    fun update(task: Task)
    fun delete(id: Long)
}

interface RepositoryTransaction {
    val goals: GoalRepository
    val tasks: TaskRepository
}

interface UnitOfWork {
    /** Сигнал обновления после успешной записи. Снимок читается через read. */
    val changes: Flow<Unit>

    suspend fun <T> read(block: RepositoryTransaction.() -> T): T

    /**
     * Выполняет чтение, проверки и изменения в одной транзакции вне UI-потока.
     * Исключение из блока откатывает изменения. Репозитории действуют внутри блока.
     */
    suspend fun <T> write(block: RepositoryTransaction.() -> T): T
}
